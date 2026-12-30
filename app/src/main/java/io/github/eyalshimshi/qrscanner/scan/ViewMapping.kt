package io.github.eyalshimshi.qrscanner.scan

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** A rectangle in pixels: [left], [top] inclusive; [right], [bottom] exclusive. */
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

/**
 * Maps between camera frames and the preview on screen (SPEC-03 §4). The preview shows the frame
 * rotated upright and scaled to fill the view (PreviewView's FILL_CENTER), cropping what doesn't fit.
 * Frames are `width × height` before rotation; `rotation` is CameraX's rotationDegrees (clockwise).
 */
object ViewMapping {

    private fun normalized(rotation: Int): Int = ((rotation % 360) + 360) % 360

    fun rotatedSize(width: Int, height: Int, rotation: Int): Pair<Int, Int> =
        if (normalized(rotation) % 180 == 0) width to height else height to width

    /** Scale and offset that show a [rotatedWidth]×[rotatedHeight] frame in a [viewWidth]×[viewHeight] view. */
    private fun fill(rotatedWidth: Int, rotatedHeight: Int, viewWidth: Int, viewHeight: Int): Triple<Float, Float, Float> {
        val scale = max(viewWidth.toFloat() / rotatedWidth, viewHeight.toFloat() / rotatedHeight)
        return Triple(scale, (viewWidth - rotatedWidth * scale) / 2f, (viewHeight - rotatedHeight * scale) / 2f)
    }

    /** The part of the frame that is visible in the view, in the frame's own (unrotated) pixels. */
    fun visibleCrop(width: Int, height: Int, rotation: Int, viewWidth: Int, viewHeight: Int): IntArray {
        if (viewWidth <= 0 || viewHeight <= 0 || width <= 0 || height <= 0) return intArrayOf(0, 0, width, height)
        val (rw, rh) = rotatedSize(width, height, rotation)
        val (scale, dx, dy) = fill(rw, rh, viewWidth, viewHeight)
        val x0 = ((-dx) / scale).coerceIn(0f, rw.toFloat())
        val x1 = ((viewWidth - dx) / scale).coerceIn(0f, rw.toFloat())
        val y0 = ((-dy) / scale).coerceIn(0f, rh.toFloat())
        val y1 = ((viewHeight - dy) / scale).coerceIn(0f, rh.toFloat())
        val w = width.toFloat()
        val h = height.toFloat()
        // Rotated (x', y') ⇄ frame (x, y): 90° x' = h - y, y' = x; 180° x' = w - x, y' = h - y; 270° x' = y, y' = w - x.
        val box = when (normalized(rotation)) {
            90 -> Box(y0, h - x1, y1, h - x0)
            180 -> Box(w - x1, h - y1, w - x0, h - y0)
            270 -> Box(w - y1, x0, w - y0, x1)
            else -> Box(x0, y0, x1, y1)
        }
        val left = floor(box.left).toInt().coerceIn(0, width)
        val top = floor(box.top).toInt().coerceIn(0, height)
        val right = ceil(box.right).toInt().coerceIn(left, width)
        val bottom = ceil(box.bottom).toInt().coerceIn(top, height)
        return intArrayOf(left, top, right, bottom)
    }

    /**
     * Maps a point that zxing-cpp reports (relative to the crop [crop] = left, top, right, bottom,
     * after rotating it upright) to view coordinates.
     */
    fun toView(
        x: Float,
        y: Float,
        crop: IntArray,
        width: Int,
        height: Int,
        rotation: Int,
        viewWidth: Int,
        viewHeight: Int,
    ): Pair<Float, Float> {
        val cropWidth = crop[2] - crop[0]
        val cropHeight = crop[3] - crop[1]
        // Where the rotated crop starts inside the rotated frame.
        val (originX, originY) = when (normalized(rotation)) {
            90 -> (height - crop[1] - cropHeight) to crop[0]
            180 -> (width - crop[0] - cropWidth) to (height - crop[1] - cropHeight)
            270 -> crop[1] to (width - crop[0] - cropWidth)
            else -> crop[0] to crop[1]
        }
        val (rw, rh) = rotatedSize(width, height, rotation)
        val (scale, dx, dy) = fill(rw, rh, viewWidth, viewHeight)
        return ((x + originX) * scale + dx) to ((y + originY) * scale + dy)
    }

    /**
     * Maps a point that zxing-cpp reports (relative to the crop [crop], rotated upright) back to the
     * frame's own pixels, before rotation: the inverse of the rotation [toView] applies.
     */
    fun toFrame(x: Float, y: Float, crop: IntArray, width: Int, height: Int, rotation: Int): Pair<Float, Float> {
        val cropWidth = crop[2] - crop[0]
        val cropHeight = crop[3] - crop[1]
        val (originX, originY) = when (normalized(rotation)) {
            90 -> (height - crop[1] - cropHeight) to crop[0]
            180 -> (width - crop[0] - cropWidth) to (height - crop[1] - cropHeight)
            270 -> crop[1] to (width - crop[0] - cropWidth)
            else -> crop[0] to crop[1]
        }
        val rx = x + originX
        val ry = y + originY
        // Rotated (x', y') → frame (x, y): 90° x = y', y = h - x'; 180° x = w - x', y = h - y'; 270° x = w - y', y = x'.
        return when (normalized(rotation)) {
            90 -> ry to (height - rx)
            180 -> (width - rx) to (height - ry)
            270 -> (width - ry) to rx
            else -> rx to ry
        }
    }

    /**
     * The part of the frame around a code whose corners zxing-cpp reported as [corners] (x0, y0, x1,
     * y1…, relative to the rotated crop [crop]), grown by [margin] of its size on every side, in the
     * frame's own pixels (left, top, right, bottom): where to look at the code again.
     */
    fun frameRegion(corners: FloatArray, crop: IntArray, width: Int, height: Int, rotation: Int, margin: Float): IntArray {
        val points = FloatArray(corners.size)
        for (i in corners.indices step 2) {
            val (fx, fy) = toFrame(corners[i], corners[i + 1], crop, width, height, rotation)
            points[i] = fx
            points[i + 1] = fy
        }
        val box = bounds(points) ?: return intArrayOf(0, 0, width, height)
        val growX = box.width * margin
        val growY = box.height * margin
        val left = floor(box.left - growX).toInt().coerceIn(0, width)
        val top = floor(box.top - growY).toInt().coerceIn(0, height)
        val right = ceil(box.right + growX).toInt().coerceIn(left, width)
        val bottom = ceil(box.bottom + growY).toInt().coerceIn(top, height)
        return intArrayOf(left, top, right, bottom)
    }

    /** The bounding box of points given as x0, y0, x1, y1… */
    fun bounds(points: FloatArray): Box? {
        if (points.size < 2) return null
        var left = Float.MAX_VALUE
        var top = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE
        for (i in points.indices step 2) {
            left = min(left, points[i])
            right = max(right, points[i])
            top = min(top, points[i + 1])
            bottom = max(bottom, points[i + 1])
        }
        return Box(left, top, right, bottom)
    }
}
