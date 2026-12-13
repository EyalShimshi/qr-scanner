package io.github.eyalshimshi.qrscanner.map

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/** A map tile: zoom, column, row. */
data class TileKey(val z: Int, val x: Int, val y: Int)

/**
 * OpenStreetMap's map pictures for the place picker (SPEC.md D-31), following its tile usage policy
 * (operations.osmfoundation.org/policies/tiles): the app's own User-Agent, tiles kept on the phone
 * for at least a week and checked again only after that, at most two downloads at a time, and only
 * tiles that are on the screen. Nothing else is sent.
 */
class TileStore(private val directory: File, private val userAgent: String, private val scope: CoroutineScope) {

    private val memory = object : LruCache<TileKey, ImageBitmap>(MEMORY_BYTES) {
        override fun sizeOf(key: TileKey, value: ImageBitmap): Int = value.width * value.height * 2
    }
    private val loading: MutableSet<TileKey> = ConcurrentHashMap.newKeySet()
    private val downloads = Semaphore(MAX_DOWNLOADS)

    /** What's on the screen now: a tile that scrolled away before its turn isn't downloaded. */
    @Volatile
    private var wanted: Set<TileKey> = emptySet()

    @Volatile
    private var pruned = false

    /** Goes up as tiles arrive, so the map draws them. */
    var version by mutableIntStateOf(0)
        private set

    /** The last download failed: the map says it needs a connection. */
    var offline by mutableStateOf(false)
        private set

    fun cached(key: TileKey): ImageBitmap? = memory.get(key)

    /** Loads the tiles in [keys] that aren't in memory: from the phone, else from OpenStreetMap. */
    fun request(keys: List<TileKey>) {
        wanted = keys.toHashSet()
        if (!pruned) {
            pruned = true
            scope.launch(Dispatchers.IO) { prune() }
        }
        for (key in keys) {
            if (memory.get(key) != null || !loading.add(key)) continue
            scope.launch(Dispatchers.IO) {
                try {
                    load(key)
                } finally {
                    loading.remove(key)
                }
            }
        }
    }

    private suspend fun load(key: TileKey) {
        val file = File(directory, "${key.z}/${key.x}/${key.y}.png")
        val meta = Meta.read(File(directory, "${key.z}/${key.x}/${key.y}.meta"))
        if (file.exists()) {
            decode(file.readBytes())?.let { put(key, it) }
            if (meta != null && meta.expires > System.currentTimeMillis()) return
        }
        downloads.withPermit {
            if (key in wanted) download(key, file, meta)
        }
    }

    private fun download(key: TileKey, file: File, meta: Meta?) {
        val connection = try {
            URL("https://tile.openstreetmap.org/${key.z}/${key.x}/${key.y}.png").openConnection() as HttpURLConnection
        } catch (e: IOException) {
            offline = true
            return
        }
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", userAgent)
            if (file.exists()) {
                meta?.etag?.let { connection.setRequestProperty("If-None-Match", it) }
                meta?.lastModified?.let { connection.setRequestProperty("If-Modified-Since", it) }
            }
            val now = System.currentTimeMillis()
            val expires = TileMath.expiresAt(now, connection.getHeaderField("Cache-Control"), connection.getHeaderFieldDate("Expires", 0L))
            when (connection.responseCode) {
                HttpURLConnection.HTTP_OK -> {
                    val bytes = connection.inputStream.use { it.readBytes() }
                    val image = if (bytes.size <= MAX_TILE_BYTES) decode(bytes) else null
                    if (image != null) {
                        file.parentFile?.mkdirs()
                        file.writeBytes(bytes)
                        Meta(expires, connection.getHeaderField("ETag"), connection.getHeaderField("Last-Modified"))
                            .write(File(directory, "${key.z}/${key.x}/${key.y}.meta"))
                        put(key, image)
                    }
                }
                HttpURLConnection.HTTP_NOT_MODIFIED -> meta?.copy(expires = expires)?.write(File(directory, "${key.z}/${key.x}/${key.y}.meta"))
            }
            offline = false
        } catch (e: IOException) {
            offline = true
        } finally {
            connection.disconnect()
        }
    }

    private fun put(key: TileKey, image: ImageBitmap) {
        memory.put(key, image)
        version++
    }

    private fun decode(bytes: ByteArray): ImageBitmap? {
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }

    /** Keeps the tiles on the phone under [MAX_DISK_BYTES], the oldest going first. */
    private fun prune() {
        val files = directory.walkTopDown().filter { it.isFile }.toList()
        var total = files.sumOf { it.length() }
        if (total <= MAX_DISK_BYTES) return
        for (file in files.sortedBy { it.lastModified() }) {
            if (total <= MAX_DISK_BYTES * 3 / 4) break
            total -= file.length()
            file.delete()
        }
    }

    /** When a tile has to be checked again, and the server's validators for that check. */
    private data class Meta(val expires: Long, val etag: String?, val lastModified: String?) {
        fun write(file: File) {
            try {
                file.parentFile?.mkdirs()
                file.writeText(listOf(expires.toString(), etag.orEmpty(), lastModified.orEmpty()).joinToString("\n"))
            } catch (e: IOException) {
                // The tile is simply downloaded again next time.
            }
        }

        companion object {
            fun read(file: File): Meta? = try {
                val lines = file.readLines()
                Meta(lines[0].toLong(), lines.getOrNull(1)?.takeIf { it.isNotEmpty() }, lines.getOrNull(2)?.takeIf { it.isNotEmpty() })
            } catch (e: Exception) {
                null
            }
        }
    }

    private companion object {
        const val MAX_DOWNLOADS = 2
        const val TIMEOUT_MS = 15_000
        const val MAX_TILE_BYTES = 512 * 1024
        const val MEMORY_BYTES = 24 * 1024 * 1024
        const val MAX_DISK_BYTES = 48L * 1024 * 1024
    }
}
