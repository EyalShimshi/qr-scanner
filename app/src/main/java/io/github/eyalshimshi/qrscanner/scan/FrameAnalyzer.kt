package io.github.eyalshimshi.qrscanner.scan

import android.graphics.Rect
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import zxingcpp.BarcodeReader
import kotlin.math.hypot

/** One analysed frame: its codes (nearest the view's center first) and how long decoding took. */
class FrameResult(val detections: List<Detection>, val decodeMs: Long)

/**
 * Reads codes in camera frames (SPEC-03 §4). Only the part of the frame visible on screen is read,
 * and the codes' corners are mapped to view pixels. Runs on CameraX's analysis thread.
 */
class FrameAnalyzer(
    private val reader: BarcodeReader,
    private val onFrame: (FrameResult) -> Unit,
) : ImageAnalysis.Analyzer {

    @Volatile var viewWidth: Int = 0

    @Volatile var viewHeight: Int = 0

    /** While a result card is open the analyzer skips frames, which saves battery. */
    @Volatile var paused: Boolean = false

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
            val results = try {
                reader.read(image)
            } catch (e: RuntimeException) {
                emptyList()
            }
            val decodeMs = SystemClock.elapsedRealtime() - started
            val detections = results.mapNotNull { result ->
                val box = if (viewW > 0 && viewH > 0) {
                    val corners = ScanEngine.corners(result)
                    val mapped = FloatArray(corners.size)
                    for (i in corners.indices step 2) {
                        val (x, y) = ViewMapping.toView(corners[i], corners[i + 1], crop, width, height, rotation, viewW, viewH)
                        mapped[i] = x
                        mapped[i + 1] = y
                    }
                    ViewMapping.bounds(mapped)
                } else {
                    null
                }
                ScanEngine.toDetection(result, box)
            }
            val centerX = viewW / 2f
            val centerY = viewH / 2f
            val sorted = detections.sortedBy { d -> d.box?.let { hypot(it.centerX - centerX, it.centerY - centerY) } ?: 0f }
            onFrame(FrameResult(sorted, decodeMs))
        } finally {
            image.close()
        }
    }

    private companion object {
        const val MIN_SIDE = 32
    }
}
