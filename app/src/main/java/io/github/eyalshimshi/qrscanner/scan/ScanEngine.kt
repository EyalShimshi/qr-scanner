package io.github.eyalshimshi.qrscanner.scan

import android.graphics.Bitmap
import io.github.eyalshimshi.qrscanner.content.Fields
import zxingcpp.BarcodeReader
import kotlin.math.max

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
 * One way of reading a picture (SPEC.md D-37). zxing-cpp turns the grey picture into black and white
 * with a local threshold (PLAIN) or one threshold for the whole picture (GLOBAL, better for some
 * uneven prints), and can close small gaps first (DENOISE: dot-style or worn QR, Data Matrix, Aztec).
 */
enum class ReadPass { PLAIN, DENOISE, GLOBAL, DENOISE_GLOBAL }

/**
 * zxing-cpp readers (SPEC-03 §4). The camera's reader belongs to one analyzer thread; images and the
 * self-check of created codes share the others behind a lock. zxing-cpp's Kotlin options default to
 * false, unlike its C++ defaults, so every "try" is set here explicitly.
 */
class ScanEngine {

    private val lock = Any()

    private val imageReader by lazy { BarcodeReader(imageOptions(ReadPass.DENOISE)) }

    private val pureReader by lazy { BarcodeReader(BarcodeReader.Options(isPure = true, maxNumberOfSymbols = 1)) }

    /** A reader for one camera analyzer; the analyzer sets its pass for each frame. */
    fun newCameraReader(): BarcodeReader = BarcodeReader(cameraOptions(ReadPass.PLAIN))

    /** Loads the native library ahead of the first scan. */
    fun warmUp() {
        synchronized(lock) { pureReader }
    }

    /**
     * Every code in [bitmap] (ARGB_8888). When the first pass reads none, it tries harder (SPEC.md
     * D-37): the other threshold, then a closer, enlarged look at codes that were found but not read,
     * then the whole picture enlarged when it's small.
     */
    fun readImage(bitmap: Bitmap): List<Detection> = synchronized(lock) {
        val found = LinkedHashMap<String, Detection>()
        fun take(results: List<BarcodeReader.Result>) {
            for (result in results) toDetection(result)?.let { found.putIfAbsent(it.key, it) }
        }
        val first = read(imageReader, bitmap, ReadPass.DENOISE)
        take(first)
        if (found.isEmpty()) take(read(imageReader, bitmap, ReadPass.DENOISE_GLOBAL))
        if (found.isEmpty()) {
            for (failed in unreadable(first).sortedByDescending { area(it) }.take(MAX_CLOSER_LOOKS)) {
                val part = closerLook(bitmap, failed) ?: continue
                for (pass in RETRY_PASSES) {
                    take(read(imageReader, part, pass))
                    if (found.isNotEmpty()) break
                }
                if (found.isNotEmpty()) break
            }
        }
        if (found.isEmpty() && max(bitmap.width, bitmap.height) <= MAX_ENLARGED_SIDE) {
            val enlarged = Bitmap.createScaledBitmap(bitmap, bitmap.width * 2, bitmap.height * 2, true)
            for (pass in RETRY_PASSES) {
                take(read(imageReader, enlarged, pass))
                if (found.isNotEmpty()) break
            }
        }
        found.values.toList()
    }

    /** Reads a code QR Scanner drew itself: first as a perfect image, then the normal way. */
    fun readBack(bitmap: Bitmap): Detection? = synchronized(lock) {
        pureReader.read(bitmap).firstNotNullOfOrNull { toDetection(it) }
            ?: read(imageReader, bitmap, ReadPass.DENOISE).firstNotNullOfOrNull { toDetection(it) }
    }

    private fun read(reader: BarcodeReader, bitmap: Bitmap, pass: ReadPass): List<BarcodeReader.Result> {
        reader.options = imageOptions(pass)
        return reader.read(bitmap)
    }

    /** The part of [bitmap] around [failed], with a margin, enlarged twice when it's small; null if too small. */
    private fun closerLook(bitmap: Bitmap, failed: BarcodeReader.Result): Bitmap? {
        val box = ViewMapping.bounds(corners(failed)) ?: return null
        val growX = box.width * CLOSER_MARGIN
        val growY = box.height * CLOSER_MARGIN
        val left = (box.left - growX).toInt().coerceIn(0, bitmap.width)
        val top = (box.top - growY).toInt().coerceIn(0, bitmap.height)
        val right = (box.right + growX).toInt().coerceIn(left, bitmap.width)
        val bottom = (box.bottom + growY).toInt().coerceIn(top, bitmap.height)
        val width = right - left
        val height = bottom - top
        if (width < MIN_CLOSER_SIDE || height < MIN_CLOSER_SIDE) return null
        val part = Bitmap.createBitmap(bitmap, left, top, width, height)
        return if (max(width, height) < ENLARGE_BELOW) Bitmap.createScaledBitmap(part, width * 2, height * 2, true) else part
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

        /**
         * Codes in [results] that were found but not read: 2D symbols whose corners zxing-cpp located
         * (a linear code's failures are mostly stray stripes).
         */
        fun unreadable(results: List<BarcodeReader.Result>): List<BarcodeReader.Result> =
            results.filter { it.error != null && !BarcodeFormat.fromZxingCpp(it.format.name).isLinear }

        /** The area of [result]'s bounding box, in the reader's pixels. */
        fun area(result: BarcodeReader.Result): Float = ViewMapping.bounds(corners(result))?.let { it.width * it.height } ?: 0f

        /** Options for a camera frame read with [pass]: up to 8 codes, found-but-unread ones included. */
        fun cameraOptions(pass: ReadPass): BarcodeReader.Options = options(pass, CAMERA_SYMBOLS)

        /** Options for a picture read with [pass]. */
        fun imageOptions(pass: ReadPass): BarcodeReader.Options = options(pass, IMAGE_SYMBOLS)

        // Every "try" on: zxing-cpp's Kotlin options default to false, unlike its C++ defaults.
        private fun options(pass: ReadPass, maxSymbols: Int) = BarcodeReader.Options(
            tryHarder = true,
            tryRotate = true,
            tryInvert = true,
            tryDownscale = true,
            tryDenoise = pass == ReadPass.DENOISE || pass == ReadPass.DENOISE_GLOBAL,
            binarizer = if (pass == ReadPass.GLOBAL || pass == ReadPass.DENOISE_GLOBAL) BarcodeReader.Binarizer.GLOBAL_HISTOGRAM else BarcodeReader.Binarizer.LOCAL_AVERAGE,
            maxNumberOfSymbols = maxSymbols,
            // Codes found but not read come back too, so the scanner can look closer (FrameAnalyzer).
            returnErrors = true,
        )

        /** Codes found but not read count toward zxing-cpp's limit, so the camera's is above the 4 it shows. */
        private const val CAMERA_SYMBOLS = 8
        private const val IMAGE_SYMBOLS = 255

        /** A closer look at a code that wasn't read: both thresholds, with small gaps closed. */
        val RETRY_PASSES = listOf(ReadPass.DENOISE, ReadPass.DENOISE_GLOBAL)

        private const val MAX_CLOSER_LOOKS = 3
        private const val CLOSER_MARGIN = 0.25f
        private const val MIN_CLOSER_SIDE = 24
        private const val ENLARGE_BELOW = 900

        /** Pictures up to this size are read again at twice the size; 1200 px makes a 23 MB copy at most. */
        private const val MAX_ENLARGED_SIDE = 1200
    }
}
