package io.github.eyalshimshi.qrscanner.scan

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln

/**
 * Edge Zoom's dial (SPEC.md D-35). Zoom is a position from 0 to 1 on a logarithmic scale between the
 * camera's smallest and largest zoom, so 1× → 2× takes as much travel as 2× → 4×. A drag moves the
 * position by its share of the touch zone's height, from wherever the dial was: the finger never
 * snaps the zoom to where it is. Notches (felt as ticks) fall on equal zoom steps.
 */
class ZoomDial(minRatio: Float, maxRatio: Float) {

    val min: Float = minRatio.coerceAtLeast(MIN_RATIO)
    val max: Float = maxOf(min, maxRatio)
    private val span: Float = ln(max / min)

    /** False when the camera can't zoom (its smallest and largest zoom are the same). */
    val canZoom: Boolean get() = span > EPSILON

    /** Where [ratio] sits on the dial, from 0 (smallest zoom) to 1 (largest). */
    fun position(ratio: Float): Float =
        if (!canZoom) 0f else (ln(ratio.coerceIn(min, max) / min) / span).coerceIn(0f, 1f)

    /** The zoom at [position] on the dial. */
    fun ratio(position: Float): Float =
        if (!canZoom) min else (min * exp(span * position.coerceIn(0f, 1f))).coerceIn(min, max)

    /**
     * The dial's position after the finger moved [deltaY] pixels (down is positive) in a touch zone
     * [zoneHeight] pixels tall: dragging over the whole zone turns the dial by [sensitivity].
     * [upZoomsIn] sets the direction. The dial stops at its ends, and turns back at once on reversal.
     */
    fun drag(position: Float, deltaY: Float, zoneHeight: Float, sensitivity: Float, upZoomsIn: Boolean = true): Float {
        if (zoneHeight <= 0f || !canZoom) return position
        val sign = if (upZoomsIn) -1f else 1f
        return (position + sign * deltaY / zoneHeight * sensitivity).coerceIn(0f, 1f)
    }

    /** The lens stops this camera has: [stops] strictly inside its zoom range (its ends are stops anyway). */
    fun stopsWithin(stops: FloatArray): FloatArray = stops.filter { it > min + EPSILON && it < max - EPSILON }.toFloatArray()

    companion object {
        private const val MIN_RATIO = 0.01f
        private const val EPSILON = 1e-3f

        /** The notch [ratio] falls in, counting steps of [step] (1.1: every 10% of zoom) from 1×. */
        fun notch(ratio: Float, step: Float): Int = floor(ln(ratio) / ln(step) + 1e-4f).toInt()

        /**
         * The stop in [stops] that a turn from [from] to [to] reaches or passes, the one nearest [to]
         * (leaving a stop doesn't count), or null.
         */
        fun stopCrossed(from: Float, to: Float, stops: FloatArray): Float? {
            if (from == to) return null
            val crossed = stops.filter { stop -> if (to > from) stop > from && stop <= to else stop < from && stop >= to }
            return crossed.minByOrNull { abs(it - to) }
        }
    }
}
