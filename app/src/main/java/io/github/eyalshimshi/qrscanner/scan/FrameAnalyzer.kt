package io.github.eyalshimshi.qrscanner.scan

import android.graphics.Rect
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import zxingcpp.BarcodeReader
import kotlin.math.hypot

/**
 * One analysed frame: its codes (nearest the view's center first), how long reading took, a code
 * seen but not read ([unreadable], view pixels), and the frame's size.
 */
class FrameResult(
    val detections: List<Detection>,
    val decodeMs: Long,
    val unreadable: Box? = null,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
)

/**
 * Reads codes in camera frames (SPEC-03 §4). Only the part of the frame visible on screen is read,
 * and the codes' corners are mapped to view pixels. Runs on CameraX's analysis thread.
 *
 * Frames take turns at the ways of reading (SPEC.md D-37): every other frame the plain way, and in
 * between with small gaps closed or with the other threshold. When a frame holds a code that was found
 * but not read, the same frame is read again around it, closer, both ways.
 */
class FrameAnalyzer(
    private val reader: BarcodeReader,
    private val onFrame: (FrameResult) -> Unit,
) : ImageAnalysis.Analyzer {

    @Volatile var viewWidth: Int = 0

    @Volatile var viewHeight: Int = 0

    /** While a result is shown the analyzer skips frames, until the camera stops. */
    @Volatile var paused: Boolean = false

    private val options = ReadPass.entries.associateWith { ScanEngine.cameraOptions(it) }
    private var frames = 0

    override fun analyze(image: ImageProxy) {
        try {
            if (paused) return
            val width = image.width
            val height = image.height
            val rotation = image.imageInfo.rotationDegrees
            val viewW = viewWidth
            val viewH = viewHeight
            val crop = ViewMapping.visibleCrop(width, height, rotation, viewW, viewH)
            if (crop[2] - crop[0] < MIN_SIDE || crop[3] - crop[1] < MIN_SIDE) return
            image.setCropRect(Rect(crop[0], crop[1], crop[2], crop[3]))
            val started = SystemClock.elapsedRealtime()
            val pass = CAMERA_PASSES[frames++ % CAMERA_PASSES.size]
            val results = read(image, pass)
            var valid = results.filter { it.error == null }
            var used = crop
            var unreadable: FloatArray? = null
            if (valid.isEmpty()) {
                val failed = ScanEngine.unreadable(results).filter { isLargeEnough(it) }.maxByOrNull { ScanEngine.area(it) }
                if (failed != null) {
                    val corners = ScanEngine.corners(failed)
                    val region = ViewMapping.frameRegion(corners, crop, width, height, rotation, RETRY_MARGIN)
                    if (region[2] - region[0] >= MIN_SIDE && region[3] - region[1] >= MIN_SIDE) {
                        image.setCropRect(Rect(region[0], region[1], region[2], region[3]))
                        for (retry in ScanEngine.RETRY_PASSES) {
                            val again = read(image, retry).filter { it.error == null }
                            if (again.isNotEmpty()) {
                                valid = again
                                used = region
                                break
                            }
                        }
                    }
                    if (valid.isEmpty()) unreadable = corners
                }
            }
            val decodeMs = SystemClock.elapsedRealtime() - started
            val detections = valid.mapNotNull { result ->
                ScanEngine.toDetection(result, viewBox(ScanEngine.corners(result), used, width, height, rotation, viewW, viewH))
            }
            val centerX = viewW / 2f
            val centerY = viewH / 2f
            val sorted = detections.sortedBy { d -> d.box?.let { hypot(it.centerX - centerX, it.centerY - centerY) } ?: 0f }
            val unreadableBox = unreadable?.let { viewBox(it, crop, width, height, rotation, viewW, viewH) }
            onFrame(FrameResult(sorted, decodeMs, unreadableBox, width, height))
        } finally {
            image.close()
        }
    }

    private fun read(image: ImageProxy, pass: ReadPass): List<BarcodeReader.Result> {
        reader.options = options.getValue(pass)
        return try {
            reader.read(image)
        } catch (e: RuntimeException) {
            emptyList()
        }
    }

    /** The view-pixel bounding box of [corners] that zxing-cpp reported in the crop [from]. */
    private fun viewBox(corners: FloatArray, from: IntArray, width: Int, height: Int, rotation: Int, viewW: Int, viewH: Int): Box? {
        if (viewW <= 0 || viewH <= 0) return null
        val mapped = FloatArray(corners.size)
        for (i in corners.indices step 2) {
            val (x, y) = ViewMapping.toView(corners[i], corners[i + 1], from, width, height, rotation, viewW, viewH)
            mapped[i] = x
            mapped[i + 1] = y
        }
        return ViewMapping.bounds(mapped)
    }

    /** Tiny "codes" are mostly texture: only codes at least this many frame pixels across get a closer look. */
    private fun isLargeEnough(result: BarcodeReader.Result): Boolean {
        val box = ViewMapping.bounds(ScanEngine.corners(result)) ?: return false
        return box.width >= MIN_UNREADABLE_SIDE && box.height >= MIN_UNREADABLE_SIDE
    }

    private companion object {
        const val MIN_SIDE = 32
        const val MIN_UNREADABLE_SIDE = 24f
        const val RETRY_MARGIN = 0.25f

        /** The plain way every other frame; in between, gaps closed, then the other threshold. */
        val CAMERA_PASSES = arrayOf(ReadPass.PLAIN, ReadPass.DENOISE, ReadPass.PLAIN, ReadPass.GLOBAL)
    }
}