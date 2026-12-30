package io.github.eyalshimshi.qrscanner.data

import android.util.AtomicFile
import android.util.Log
import io.github.eyalshimshi.qrscanner.backup.BackupMerge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import java.io.File
import java.io.IOException

/**
 * The scan history (SPEC-03 §7): one JSON file, loaded once in the background and held in memory.
 * Every change queues the whole list on a conflated channel that one coroutine writes atomically,
 * so bursts (continuous mode) cost one write. Nothing is written before the file has been read.
 */
class HistoryRepository(private val directory: File, scope: CoroutineScope) {

    private val file = AtomicFile(File(directory, FILE_NAME))
    private val writes = Channel<List<ScanRecord>>(Channel.CONFLATED)
    private val _records = MutableStateFlow<List<ScanRecord>>(emptyList())
    private val _loaded = MutableStateFlow(false)
    private var lastId = 0L

    /** Newest first. */
    val records: StateFlow<List<ScanRecord>> = _records.asStateFlow()
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            val stored = load()
            // Scans made while loading are kept, on top of the stored ones.
            _records.update { added -> (added + stored).distinctBy { it.id }.sortedByDescending { it.time } }
            _loaded.value = true
            writes.trySend(_records.value)
            for (snapshot in writes) save(snapshot)
        }
    }

    /** Adds a code and returns the entry that holds it (an existing one if it was just scanned). */
    fun add(text: String, format: String, source: ScanSource, bytesHex: String?, time: Long = System.currentTimeMillis()): ScanRecord {
        var result: ScanRecord? = null
        _records.update { list ->
            val record = ScanRecord(id = nextId(time), text = text, format = format, time = time, source = source, bytesHex = bytesHex)
            val (newList, kept) = HistoryCodec.add(list, record)
            result = kept
            newList
        }
        changed()
        return result ?: error("History update produced no entry")
    }

    fun setStarred(id: Long, starred: Boolean) {
        _records.update { list -> list.map { if (it.id == id) it.copy(starred = starred) else it } }
        changed()
    }

    /** Sets (or with null, removes) where entry [id] was scanned; nothing if it's gone. */
    fun setPlace(id: Long, place: ScanPlace?) {
        _records.update { list -> list.map { if (it.id == id) it.copy(place = place) else it } }
        changed()
    }

    /** Removes every entry's place and returns them by entry (for Undo). */
    fun clearPlaces(): Map<Long, ScanPlace> {
        var removed: Map<Long, ScanPlace> = emptyMap()
        _records.update { list ->
            removed = list.mapNotNull { record -> record.place?.let { record.id to it } }.toMap()
            list.map { if (it.place != null) it.copy(place = null) else it }
        }
        changed()
        return removed
    }

    /** Puts back places that [clearPlaces] removed, where the entries still exist. */
    fun restorePlaces(places: Map<Long, ScanPlace>) {
        _records.update { list -> list.map { record -> places[record.id]?.let { record.copy(place = it) } ?: record } }
        changed()
    }

    fun delete(id: Long): ScanRecord? {
        var removed: ScanRecord? = null
        _records.update { list ->
            removed = list.firstOrNull { it.id == id }
            list.filter { it.id != id }
        }
        changed()
        return removed
    }

    /**
     * Adds a backup's scans (SPEC-04 §6) and returns how many were new. Only after [loaded]: before
     * that, scans already in the file couldn't be recognized.
     */
    fun merge(incoming: List<ScanRecord>): Int {
        var added = 0
        _records.update { list ->
            val result = BackupMerge.merge(list, incoming)
            added = result.added
            result.records
        }
        _records.value.maxOfOrNull { it.id }?.let { highest -> synchronized(this) { lastId = maxOf(lastId, highest) } }
        changed()
        return added
    }

    fun restore(records: List<ScanRecord>) {
        _records.update { list -> (list + records).distinctBy { it.id }.sortedByDescending { it.time } }
        changed()
    }

    /** Clears everything and returns what was there (for Undo). */
    fun clear(): List<ScanRecord> {
        val old = _records.value
        _records.value = emptyList()
        changed()
        return old
    }

    private fun changed() {
        if (_loaded.value) writes.trySend(_records.value)
    }

    @Synchronized
    private fun nextId(time: Long): Long {
        lastId = maxOf(time, lastId + 1)
        return lastId
    }

    private fun load(): List<ScanRecord> {
        if (!file.baseFile.exists()) return emptyList()
        return try {
            val text = String(file.readFully(), Charsets.UTF_8)
            HistoryCodec.decode(text).also { list -> list.maxOfOrNull { it.id }?.let { synchronized(this) { lastId = maxOf(lastId, it) } } }
        } catch (e: IOException) {
            Log.w(TAG, "Can't read the history", e)
            emptyList()
        } catch (e: SerializationException) {
            keepBrokenFile(e)
        } catch (e: IllegalArgumentException) {
            keepBrokenFile(e)
        }
    }

    /** A history that can't be parsed is kept beside the new one, never deleted. */
    private fun keepBrokenFile(e: Exception): List<ScanRecord> {
        Log.w(TAG, "The history file is damaged; keeping a copy", e)
        file.baseFile.renameTo(File(directory, "history.broken-${System.currentTimeMillis()}.json"))
        return emptyList()
    }

    private fun save(snapshot: List<ScanRecord>) {
        var stream: java.io.FileOutputStream? = null
        try {
            stream = file.startWrite()
            stream.write(HistoryCodec.encode(snapshot).toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
        } catch (e: IOException) {
            Log.w(TAG, "Can't save the history", e)
            if (stream != null) file.failWrite(stream)
        }
    }

    companion object {
        /** In the app's files directory. */
        const val FILE_NAME = "history.json"
        private const val TAG = "QrScanner"
    }
}
