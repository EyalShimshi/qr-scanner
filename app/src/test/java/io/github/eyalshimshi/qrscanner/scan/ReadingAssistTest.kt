package io.github.eyalshimshi.qrscanner.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingAssistTest {

    private val width = 1000
    private val height = 2000
    private val longAgo = Long.MIN_VALUE / 2

    /** A code [size] pixels wide centered at (x, y). */
    private fun code(size: Float, x: Float = width / 2f, y: Float = height / 2f) = Box(x - size / 2, y - size / 2, x + size / 2, y + size / 2)

    private fun ReadingAssist.frame(box: Box?, now: Long, zoom: Float = 1f, maxZoom: Float = 8f, autoZoom: Boolean = true, manualZoomAt: Long = longAgo) =
        onFrame(box, width, height, zoom, maxZoom, autoZoom, manualZoomAt, now)

    @Test
    fun aHardCodeGetsFocusThenTheHint() {
        val assist = ReadingAssist()
        val small = code(400f)
        assertFalse(assist.frame(small, now = 0).hint)
        val focus = assist.frame(small, now = 300)
        assertEquals(500f, focus.focusX!!, 0f)
        assertEquals(1000f, focus.focusY!!, 0f)
        assertFalse(focus.hint)
        // Focus again only after a while; the hint once the code has stayed unread.
        val later = assist.frame(small, now = 800)
        assertNull(later.focusX)
        assertTrue(later.hint)
        assertNotNull(assist.frame(small, now = 2_900).focusX)
    }

    @Test
    fun theHintGoesWhenTheCodeDoes() {
        val assist = ReadingAssist()
        assist.frame(code(400f), now = 0)
        assertTrue(assist.frame(code(400f), now = 800).hint)
        // A frame or two without it (motion blur) keeps the hint…
        assertTrue(assist.frame(null, now = 900).hint)
        // …but once it's gone for a while, it's forgotten.
        assertFalse(assist.frame(null, now = 1_500).hint)
        assertFalse(assist.frame(code(400f), now = 1_600).hint)
    }

    @Test
    fun aSmallCodeNearTheMiddleIsZoomedIn() {
        val assist = ReadingAssist()
        val small = code(100f)
        assertNull(assist.frame(small, now = 0).zoomTo)
        // 10% of the view wide: zoom to make it about 35%, at most twice in one step.
        assertEquals(2f, assist.frame(small, now = 600).zoomTo!!, 1e-4f)
        // Not again right away; then on to the 3× ceiling, never past it.
        assertNull(assist.frame(small, now = 1_000, zoom = 2f).zoomTo)
        assertEquals(3f, assist.frame(small, now = 2_200, zoom = 2f).zoomTo!!, 1e-4f)
        assertNull(assist.frame(small, now = 4_000, zoom = 3f).zoomTo)
    }

    @Test
    fun noZoomWhenItWouldntHelpOrTheUserZoomed() {
        val small = code(100f)
        // Turned off, a camera without zoom, a big code, a code near the edge, the user just zoomed.
        assertNull(ReadingAssist().run { frame(small, now = 0, autoZoom = false); frame(small, now = 600, autoZoom = false).zoomTo })
        assertNull(ReadingAssist().run { frame(small, now = 0, maxZoom = 1f); frame(small, now = 600, maxZoom = 1f).zoomTo })
        assertNull(ReadingAssist().run { frame(code(400f), now = 0); frame(code(400f), now = 600).zoomTo })
        assertNull(ReadingAssist().run { frame(code(100f, x = 60f), now = 0); frame(code(100f, x = 60f), now = 600).zoomTo })
        assertNull(ReadingAssist().run { frame(small, now = 0, manualZoomAt = -1_000); frame(small, now = 600, manualZoomAt = -1_000).zoomTo })
    }

    @Test
    fun resetStartsOver() {
        val assist = ReadingAssist()
        assist.frame(code(400f), now = 0)
        assertTrue(assist.frame(code(400f), now = 800).hint)
        assist.reset()
        assertFalse(assist.frame(code(400f), now = 900).hint)
    }
}
