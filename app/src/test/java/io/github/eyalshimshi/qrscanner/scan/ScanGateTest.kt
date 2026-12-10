package io.github.eyalshimshi.qrscanner.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanGateTest {

    @Test
    fun showsOneCodeAtATime() {
        val gate = ScanGate()
        assertEquals("a", gate.onFrame(listOf("a", "b"), 0))
        assertTrue(gate.isShowing)
        assertNull(gate.onFrame(listOf("b"), 100))
    }

    @Test
    fun aClosedCodeWaitsUntilItLeavesTheView() {
        val gate = ScanGate(repeatAfterMs = 1_500)
        gate.onFrame(listOf("a"), 0)
        gate.onDismissed(1_000)
        assertFalse(gate.isShowing)
        // Still in view: ignored, however long it stays.
        assertNull(gate.onFrame(listOf("a"), 2_000))
        assertNull(gate.onFrame(listOf("a"), 5_000))
        // Out of view, but not for long enough.
        assertNull(gate.onFrame(emptyList(), 6_000))
        assertNull(gate.onFrame(listOf("a"), 6_400))
        // Out of view for 1.5 s since it was last seen: it counts as new again.
        assertNull(gate.onFrame(emptyList(), 7_000))
        assertNull(gate.onFrame(emptyList(), 7_900))
        assertEquals("a", gate.onFrame(listOf("a"), 8_000))
    }

    @Test
    fun anotherCodeShowsRightAway() {
        val gate = ScanGate()
        gate.onFrame(listOf("a"), 0)
        gate.onDismissed(100)
        assertEquals("b", gate.onFrame(listOf("a", "b"), 200))
    }

    @Test
    fun aClosedCodeWaitsForTheCameraToStartAgain() {
        val gate = ScanGate(repeatAfterMs = 1_500)
        gate.onFrame(listOf("a"), 0)
        gate.onDismissed(1_000)
        // The camera was off while the result showed; it takes 2 s to stream, and its first frames
        // are out of focus. The code is still in front of it.
        gate.onCameraStarted(3_000)
        assertNull(gate.onFrame(emptyList(), 3_100))
        assertNull(gate.onFrame(listOf("a"), 3_600))
        // Pointed away for 1.5 s while the camera runs: the code counts as new again.
        assertNull(gate.onFrame(emptyList(), 4_000))
        assertNull(gate.onFrame(emptyList(), 5_200))
        assertEquals("a", gate.onFrame(listOf("a"), 5_300))
    }

    @Test
    fun continuousModeTakesEachCodeOnce() {
        val gate = ScanGate(continuousIntervalMs = 500)
        assertEquals("a", gate.onContinuousFrame(listOf("a"), 0))
        // Too soon after the last one.
        assertNull(gate.onContinuousFrame(listOf("b"), 200))
        assertEquals("b", gate.onContinuousFrame(listOf("a", "b"), 600))
        assertNull(gate.onContinuousFrame(listOf("a", "b"), 2_000))
        gate.endSession()
        assertEquals("a", gate.onContinuousFrame(listOf("a"), 3_000))
    }

    @Test
    fun resetForgetsEverything() {
        val gate = ScanGate()
        gate.onFrame(listOf("a"), 0)
        gate.onDismissed(10)
        gate.reset()
        assertEquals("a", gate.onFrame(listOf("a"), 20))
    }
}
