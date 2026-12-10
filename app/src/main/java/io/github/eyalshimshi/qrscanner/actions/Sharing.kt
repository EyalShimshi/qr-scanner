package io.github.eyalshimshi.qrscanner.actions

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException

/** Sharing and saving files: created codes as PNG, history as CSV (SPEC-03 §6). */
object Sharing {

    private const val SHARED_DIR = "shared"

    private fun sharedFile(context: Context, name: String): File {
        val dir = File(context.cacheDir, SHARED_DIR)
        dir.mkdirs()
        return File(dir, name)
    }

    /** Writes [bitmap] as a PNG and opens the share sheet. Blocking I/O: call off the main thread, then [shareFile]. */
    fun writePng(context: Context, bitmap: Bitmap, name: String): File {
        val file = sharedFile(context, name)
        file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        return file
    }

    /** Writes UTF-8 [text] (with a BOM, so spreadsheet apps read Hebrew) to a shared file. Blocking. */
    fun writeText(context: Context, text: String, name: String): File {
        val file = sharedFile(context, name)
        file.outputStream().use { out ->
            out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            out.write(text.toByteArray(Charsets.UTF_8))
        }
        return file
    }

    fun shareFile(context: Context, file: File, mimeType: String): Outcome {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType(mimeType)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // The chooser shows a preview from the clip.
        send.clipData = ClipData.newRawUri("", uri)
        return Launcher.start(context, Intent.createChooser(send, null))
    }

    /** Saves [bitmap] to Pictures/QR Scanner (no permission needed on Android 10+). Blocking. */
    fun saveToGallery(context: Context, bitmap: Bitmap, displayName: String): Boolean {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/QR Scanner")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: return false
        return try {
            val stream = resolver.openOutputStream(uri) ?: throw IOException("No output stream")
            stream.use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } catch (e: IOException) {
            resolver.delete(uri, null, null)
            false
        } catch (e: IllegalStateException) {
            resolver.delete(uri, null, null)
            false
        }
    }
}
