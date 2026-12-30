package io.github.eyalshimshi.qrscanner.scan

import kotlin.math.abs

/**
 * Help with a code the camera sees but can't read (SPEC.md D-37): zxing-cpp finds its corners but not
 * its data, so it's blurred, too small, worn or glared. While that lasts, the scanner says *Hold
 * steady*, focuses on the code, and zooms in when it's small near the middle of the view (up to
 * [maxAutoZoom], and never right after the user zoomed). Fed every analysed frame; pure, so it's
 * unit-tested.
 */
class ReadingAssist(
    private val maxAutoZoom: Float = 3f,
    private val hintAfterMs: Long = 700,
    private val focusAfterMs: Long = 250,
    private val focusEveryMs: Long = 2_500,
    private val zoomAfterMs: Long = 500,
    private val zoomEveryMs: Long = 1_500,
    private val pauseAfterManualZoomMs: Long = 4_000,
    private val forgetAfterMs: Long = 600,
) {

    /** What to do after a frame: show the hint, focus on a point (view pixels), zoom to a ratio. */
    data class Step(val hint: Boolean, val focusX: Float? = null, val focusY: Float? = null, val zoomTo: Float? = null)

    private var seenSince = NEVER
    private var lastSeen = NEVER
    private var lastFocus = NEVER
    private var lastZoom = NEVER

    /** Forgets everything: a new scanning session. */
    fun reset() {
        seenSince = NEVER
        lastSeen = NEVER
        lastFocus = NEVER
        lastZoom = NEVER
    }

    /**
     * The step after a frame in which [unreadable] (view pixels, or null) was seen but not read, in a
     * [viewWidth] × [viewHeight] view, at [zoom] of [maxZoom]. [manualZoomAt] is when the user last
     * zoomed; times are milliseconds on one clock.
     */
    fun onFrame(
        unreadable: Box?,
        viewWidth: Int,
        viewHeight: Int,
        zoom: Float,
        maxZoom: Float,
        autoZoom: Boolean,
        manualZoomAt: Long,
        now: Long,
    ): Step {
        if (unreadable == null) {
            if (seenSince != NEVER && now - lastSeen > forgetAfterMs) seenSince = NEVER
            return Step(hint = seenSince != NEVER && lastSeen - seenSince >= hintAfterMs)
        }
        if (seenSince == NEVER) seenSince = now
        lastSeen = now
        val seenFor = now - seenSince
        var focusX: Float? = null
        var focusY: Float? = null
        if (seenFor >= focusAfterMs && now - lastFocus >= focusEveryMs) {
            focusX = unreadable.centerX
            focusY = unreadable.centerY
            lastFocus = now
        }
        var zoomTo: Float? = null
        val ceiling = minOf(maxAutoZoom, maxZoom)
        if (autoZoom && seenFor >= zoomAfterMs && now - lastZoom >= zoomEveryMs && now - manualZoomAt >= pauseAfterManualZoomMs &&
            zoom < ceiling - ZOOM_SLACK && isSmallNearMiddle(unreadable, viewWidth, viewHeight)
        ) {
            val factor = (TARGET_SHARE * viewWidth / unreadable.width.coerceAtLeast(1f)).coerceIn(MIN_STEP, MAX_STEP)
            zoomTo = minOf(ceiling, zoom * factor)
            lastZoom = now
        }
        return Step(hint = seenFor >= hintAfterMs, focusX = focusX, focusY = focusY, zoomTo = zoomTo)
    }

    /** Small enough to gain from zooming, and near enough the middle to stay in view when zoomed. */
    private fun isSmallNearMiddle(box: Box, viewWidth: Int, viewHeight: Int): Boolean {
        if (viewWidth <= 0 || viewHeight <= 0) return false
        val small = box.width < SMALL_SHARE * viewWidth
        val nearMiddle = abs(box.centerX - viewWidth / 2f) <= MIDDLE_SHARE * viewWidth && abs(box.centerY - viewHeight / 2f) <= MIDDLE_SHARE * viewHeight
        return small && nearMiddle
    }

    private companion object {
        const val NEVER = Long.MIN_VALUE / 2

        /** A code narrower than this share of the view is worth zooming in on… */
        const val SMALL_SHARE = 0.22f

        /** …to make it about this wide, */
        const val TARGET_SHARE = 0.35f

        /** …by at least and at most these factors in one step. */
        const val MIN_STEP = 1.25f
        const val MAX_STEP = 2f

        /** The code's center must be within this share of the view's size from its middle. */
        const val MIDDLE_SHARE = 0.3f

        const val ZOOM_SLACK = 0.05f
    }
}
