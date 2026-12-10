package io.github.eyalshimshi.qrscanner.scan

import android.graphics.Bitmap
import io.github.eyalshimshi.qrscanner.content.Fields
import zxingcpp.BarcodeReader

/** A code found in a frame or an image. [box] is in view pixels for camera frames, else null. */
class Detection(
    val format: BarcodeFormat,
    val text: String,
    val bytesHex: String?,
    val isGs1: Boolean,
    val box: Box? = null,
) {
    /** Identifies the code for duplicate checks. */
    val key: String get() = format.name + "|" + text
}

/**
 * zxing-cpp readers (SPEC-03 §4). The camera's reader belongs to one analyzer thread; images and the
 * self-check of created codes share the others behind a lock. zxing-cpp's Kotlin options default to
 * false, unlike its C++ defaults, so every "try" is set here explicitly.
 */
class ScanEngine {

    private val lock = Any()

    private val imageReader by lazy {
        BarcodeReader(
            BarcodeReader.Options(
                tryHarder = true,
                tryRotate = true,
                tryInvert = true,
                tryDownscale = true,
                tryDenoise = true,
                maxNumberOfSymbols = 255,
            ),
        )
    }

    private val pureReader by lazy { BarcodeReader(BarcodeReader.Options(isPure = true, maxNumberOfSymbols = 1)) }

    /** A reader for one camera analyzer: every "try" on, up to 4 codes per frame. */
    fun newCameraReader(): BarcodeReader = BarcodeReader(
        BarcodeReader.Options(
            tryHarder = true,
            tryRotate = true,
            tryInvert = true,
            tryDownscale = true,
            maxNumberOfSymbols = 4,
        ),
    )

    /** Loads the native library ahead of the first scan. */
    fun warmUp() {
        synchronized(lock) { pureReader }
    }

    /** Every code in [bitmap] (ARGB_8888). */
    fun readImage(bitmap: Bitmap): List<Detection> = synchronized(lock) {
        imageReader.read(bitmap).mapNotNull { toDetection(it) }
    }

    /** Reads a code QR Scanner drew itself: first as a perfect image, then the normal way. */
    fun readBack(bitmap: Bitmap): Detection? = synchronized(lock) {
        pureReader.read(bitmap).firstNotNullOfOrNull { toDetection(it) }
            ?: imageReader.read(bitmap).firstNotNullOfOrNull { toDetection(it) }
    }

    companion object {
        /** The result as a [Detection], or null when zxing-cpp marks it invalid. */
        fun toDetection(result: BarcodeReader.Result, box: Box? = null): Detection? {
            if (result.error != null) return null
            val text = result.text ?: return null
            val binary = result.contentType == BarcodeReader.ContentType.BINARY
            return Detection(
                format = BarcodeFormat.fromZxingCpp(result.format.name),
                text = text,
                bytesHex = if (binary) result.bytes?.let { Fields.toHex(it) } else null,
                isGs1 = result.contentType == BarcodeReader.ContentType.GS1,
                box = box,
            )
        }

        /** The four corners of [result] as x0, y0 … x3, y3, in the reader's coordinates. */
        fun corners(result: BarcodeReader.Result): FloatArray {
            val p = result.position
            return floatArrayOf(
                p.topLeft.x.toFloat(), p.topLeft.y.toFloat(),
                p.topRight.x.toFloat(), p.topRight.y.toFloat(),
                p.bottomRight.x.toFloat(), p.bottomRight.y.toFloat(),
                p.bottomLeft.x.toFloat(), p.bottomLeft.y.toFloat(),
            )
        }
    }
}
