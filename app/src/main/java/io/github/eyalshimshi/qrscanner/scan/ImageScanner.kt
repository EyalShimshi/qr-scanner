package io.github.eyalshimshi.qrscanner.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import kotlin.math.max

/** Reads every code in a picture: from the photo picker, Share or Open with (SPEC-03 §4). */
object ImageScanner {

    /** Longer sides are scaled down to this, which keeps memory near 26 MB for any photo. */
    private const val MAX_SIDE = 2560

    /** Decodes [uri] and reads its codes. Blocking: call off the main thread. Throws on unreadable images. */
    fun scan(context: Context, uri: Uri, engine: ScanEngine): List<Detection> {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            // zxing-cpp reads the pixels directly, so the bitmap must live in normal memory.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = false
            val longest = max(info.size.width, info.size.height)
            if (longest > MAX_SIDE) {
                val scale = MAX_SIDE.toFloat() / longest
                decoder.setTargetSize(max(1, (info.size.width * scale).toInt()), max(1, (info.size.height * scale).toInt()))
            }
        }
        // zxing-cpp reads RGBA_8888 (and ALPHA_8) only; wide-gamut photos may come as RGBA_F16.
        val bitmap = if (decoded.config == Bitmap.Config.ARGB_8888) decoded else decoded.copy(Bitmap.Config.ARGB_8888, false) ?: return emptyList()
        return engine.readImage(bitmap)
    }
}
