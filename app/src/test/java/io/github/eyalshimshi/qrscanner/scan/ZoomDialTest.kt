package io.github.eyalshimshi.qrscanner.scan

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoomDialTest {

    private val dial = ZoomDial(1f, 8f)

    @Test
    fun theDialIsLogarithmic() {
        // 1× → 2× takes as much travel as 2× → 4× and 4× → 8×: a third of the dial each.
        assertEquals(0f, dial.position(1f), 1e-4f)
        assertEquals(1f / 3, dial.position(2f), 1e-4f)
        assertEquals(2f / 3, dial.position(4f), 1e-4f)
        assertEquals(1f, dial.position(8f), 1e-4f)
        for (ratio in listOf(1f, 1.5f, 2.7f, 8f)) assertEquals(ratio, dial.ratio(dial.position(ratio)), 1e-3f)
    }

    @Test
    fun dragsMoveTheDialByTheirShareOfTheZone() {
        // Up 300 px in a 900 px zone at sensitivity 1 turns a third of the dial: 1× → 2×.
        val up = dial.drag(0f, -300f, 900f, sensitivity = 1f)
        assertEquals(2f, dial.ratio(up), 1e-3f)
        // Down turns it back; with the direction flipped, down zooms in.
        assertEquals(0f, dial.drag(up, 300f, 900f, sensitivity = 1f), 1e-4f)
        assertEquals(2f, dial.ratio(dial.drag(0f, 300f, 900f, sensitivity = 1f, upZoomsIn = false)), 1e-3f)
    }

    @Test
    fun theDialStopsAtItsEndsAndTurnsBackAtOnce() {
        val end = dial.drag(0.9f, -2000f, 900f, sensitivity = 1f)
        assertEquals(1f, end, 0f)
        // Overshooting doesn't leave slack: the first move back already zooms out.
        assertTrue(dial.drag(end, 30f, 900f, sensitivity = 1f) < 1f)
        assertEquals(0f, dial.drag(0.1f, 5000f, 900f, sensitivity = 1f), 0f)
    }

    @Test
    fun aCameraThatCantZoomStaysPut() {
        val fixed = ZoomDial(1f, 1f)
        assertFalse(fixed.canZoom)
        assertEquals(0f, fixed.drag(0f, -500f, 900f, sensitivity = 1f), 0f)
        assertEquals(1f, fixed.ratio(0.7f), 0f)
    }

    @Test
    fun notchesFallOnEqualZoomSteps() {
        assertEquals(0, ZoomDial.notch(1f, 1.1f))
        assertEquals(1, ZoomDial.notch(1.1f, 1.1f))
        assertEquals(2, ZoomDial.notch(1.21f, 1.1f))
        assertEquals(-2, ZoomDial.notch(0.9f, 1.1f))
        // 1× → 2× passes 7 notches; 2× → 4× passes as many.
        assertEquals(7, ZoomDial.notch(2f, 1.1f) - ZoomDial.notch(1f, 1.1f))
        assertEquals(7, ZoomDial.notch(4f, 1.1f) - ZoomDial.notch(2f, 1.1f))
    }

    @Test
    fun lensStopsAreFeltWhenReachedOrPassed() {
        val stops = floatArrayOf(0.5f, 1f, 2f, 3f, 5f)
        assertEquals(1f, ZoomDial.stopCrossed(0.9f, 1.2f, stops))
        // Leaving a stop isn't crossing it.
        assertNull(ZoomDial.stopCrossed(1f, 1.2f, stops))
        assertEquals(2f, ZoomDial.stopCrossed(2.5f, 1.9f, stops))
        // A fast turn past two stops feels the one it ends nearest.
        assertEquals(3f, ZoomDial.stopCrossed(1.5f, 3.5f, stops))
        assertNull(ZoomDial.stopCrossed(1.5f, 1.5f, stops))
    }

    @Test
    fun onlyStopsInsideTheCamerasRangeCount() {
        assertArrayEquals(floatArrayOf(2f, 3f, 5f), dial.stopsWithin(floatArrayOf(0.5f, 1f, 2f, 3f, 5f, 10f)), 0f)
        assertArrayEquals(floatArrayOf(1f, 2f), ZoomDial(0.6f, 2.5f).stopsWithin(floatArrayOf(0.5f, 1f, 2f, 3f)), 0f)
    }
}
