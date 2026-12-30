package io.github.eyalshimshi.qrscanner.ui.screens

import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.scan.ZoomDial
import io.github.eyalshimshi.qrscanner.ui.theme.LocalAnimationsEnabled
import java.util.Locale
import kotlin.math.abs

/**
 * Edge Zoom's tuning (SPEC.md D-35), all in one place: the touch strips, the dial, the bulge, its
 * springs, and the haptic notches.
 */
object EdgeZoomConfig {
    /** Width of the invisible touch strip along each side of the camera. */
    val StripWidth = 40.dp

    /** Vertical travel before the dial turns. A sideways move first is left to Android (Back). */
    val ActivationDistance = 12.dp

    /** A drag over the whole touch zone's height turns this much of the dial (1 = from the smallest zoom to the largest). */
    const val Sensitivity = 1.25f

    /** Dragging up zooms in; false makes dragging down zoom in. */
    const val UpZoomsIn = true

    /** The dial ends here even when the camera zooms further: beyond it, codes only get blurrier. */
    const val MaxZoom = 10f

    /** One notch, felt as a light tick, every this factor of zoom (1.1: every 10%). */
    const val NotchStep = 1.1f

    /** Ticks never come closer than this, so a fast turn ticks instead of buzzing. */
    const val MinTickIntervalMs = 30L

    /** Lens stops, felt as a firmer tick, where the camera's range has them. */
    val LensStops = floatArrayOf(0.5f, 1f, 2f, 3f, 5f, 10f)

    /** How far the bulge reaches in while the dial turns, and while a touch is only resting on the edge. */
    val BulgeDepth = 28.dp
    val BulgePeekDepth = 8.dp

    /** Extra depth when dragging fast (at [FullStretchSpeed] pixels per millisecond and above). */
    val BulgeStretch = 8.dp
    const val FullStretchSpeed = 2.5f

    /** Half the bulge's height along the edge. */
    val BulgeHalfHeight = 96.dp

    /**
     * The bell's shape, from two cubic Béziers per side: the tail's control point runs this share of
     * the half height along the edge, and the crown's sits this share of it from the tip. With 0.54 and
     * 0.25 the curve is half as deep as the tip about 0.39 half-heights out, as a Gaussian with three
     * standard deviations to the tail.
     */
    const val BulgeTail = 0.54f
    const val BulgeCrown = 0.25f

    /** The bulge's spring: a slight overshoot, as spatial motion (DESIGN-PHILOSOPHY §4). */
    const val SpringDamping = 0.6f
    const val SpringStiffness = 600f

    /** The zoom readout sits this far inside the bulge's tip, and this far above the finger, clear of the thumb. */
    val ReadoutGap = 16.dp
    val ReadoutLift = 56.dp
}

enum class EdgeSide { LEFT, RIGHT }

/** What the bulge shows: the edge touched and where, whether the dial turns, and the zoom it's at. */
@Stable
class EdgeZoomState {
    var side by mutableStateOf<EdgeSide?>(null)
        internal set
    var y by mutableFloatStateOf(0f)
        internal set
    var touching by mutableStateOf(false)
        internal set
    var turning by mutableStateOf(false)
        internal set
    var ratio by mutableFloatStateOf(1f)
        internal set

    /** 0 to 1: how fast the finger moves, which stretches the bulge a little. */
    var stretch by mutableFloatStateOf(0f)
        internal set
}

/**
 * Edge Zoom's touch handling (SPEC.md D-35). It sits on the Scan screen's root, so it sees touches
 * before the camera preview does. A touch that starts in the strip along either side, inside the zone
 * [zone] returns (between the top and bottom controls, in pixels), turns the zoom dial once it has
 * moved [EdgeZoomConfig.ActivationDistance] up or down; from then on the preview gets none of it. Until
 * then nothing is taken: a tap still focuses, a second finger still pinches, and a sideways swipe stays
 * Android's Back gesture, which for its part lets go of any touch that starts moving vertically.
 */
fun Modifier.edgeZoom(
    state: EdgeZoomState,
    handle: CameraHandle,
    haptics: ZoomHaptics,
    zone: () -> ClosedFloatingPointRange<Float>,
    onZoom: () -> Unit,
): Modifier = pointerInput(state, handle, haptics) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val strip = EdgeZoomConfig.StripWidth.toPx()
        val side = when {
            down.position.x <= strip -> EdgeSide.LEFT
            down.position.x >= size.width - strip -> EdgeSide.RIGHT
            else -> null
        }
        val range = zone()
        if (side == null || down.position.y < range.start || down.position.y > range.endInclusive) return@awaitEachGesture
        val activation = EdgeZoomConfig.ActivationDistance.toPx()
        val zoneHeight = (range.endInclusive - range.start).coerceAtLeast(1f)
        state.side = side
        state.y = down.position.y
        state.stretch = 0f
        state.touching = true
        var dial: ZoomDial? = null
        var position = 0f
        var lastY = down.position.y
        var lastTime = down.uptimeMillis
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    if (dial != null) change.consume()
                    break
                }
                val turning = dial
                if (turning == null) {
                    // Someone else took the touch, or a second finger came: a pinch, not Edge Zoom.
                    if (change.isConsumed || event.changes.count { it.pressed } > 1) break
                    val dx = abs(change.position.x - down.position.x)
                    val dy = abs(change.position.y - down.position.y)
                    if (dx > activation && dx >= dy) break
                    state.y = change.position.y
                    if (dy > activation && dy > dx) {
                        val engaged = ZoomDial(handle.minZoom, minOf(handle.maxZoom, EdgeZoomConfig.MaxZoom))
                        dial = engaged
                        position = engaged.position(handle.zoomRatio)
                        lastY = change.position.y
                        lastTime = change.uptimeMillis
                        state.ratio = engaged.ratio(position)
                        state.turning = true
                        haptics.engage(engaged, state.ratio)
                        onZoom()
                        event.changes.forEach { it.consume() }
                    }
                } else {
                    val deltaY = change.position.y - lastY
                    val elapsed = (change.uptimeMillis - lastTime).coerceAtLeast(1L)
                    val next = turning.drag(position, deltaY, zoneHeight, EdgeZoomConfig.Sensitivity, EdgeZoomConfig.UpZoomsIn)
                    val from = turning.ratio(position)
                    val to = turning.ratio(next)
                    position = next
                    lastY = change.position.y
                    lastTime = change.uptimeMillis
                    state.y = change.position.y
                    state.ratio = to
                    state.stretch = (abs(deltaY) / elapsed / EdgeZoomConfig.FullStretchSpeed).coerceIn(0f, 1f)
                    if (to != from) {
                        handle.setZoom(to)
                        haptics.turned(from, to)
                        onZoom()
                    }
                    event.changes.forEach { it.consume() }
                }
            }
        } finally {
            state.touching = false
            state.turning = false
            state.stretch = 0f
        }
    }
}

/**
 * The elastic bulge pulled in from the touched edge, following the finger: a Gaussian-like bell of two
 * cubic Béziers, mirrored for the right side. It peeks on touch, reaches in while the dial turns
 * (a little further when dragging fast) and springs back on release; the zoom readout shows beside it
 * only while the dial turns. Draws nothing and takes no touches otherwise.
 */
@Composable
fun EdgeZoomBulge(state: EdgeZoomState, modifier: Modifier = Modifier) {
    val animations = LocalAnimationsEnabled.current
    val density = LocalDensity.current
    val depth = remember { Animatable(0f) }
    val readout = remember { Animatable(0f) }
    val target = with(density) {
        when {
            state.turning -> (EdgeZoomConfig.BulgeDepth + EdgeZoomConfig.BulgeStretch * state.stretch).toPx()
            state.touching -> EdgeZoomConfig.BulgePeekDepth.toPx()
            else -> 0f
        }
    }
    LaunchedEffect(target, animations) {
        if (animations) {
            depth.animateTo(target, spring(dampingRatio = EdgeZoomConfig.SpringDamping, stiffness = EdgeZoomConfig.SpringStiffness))
        } else {
            depth.snapTo(target)
        }
    }
    LaunchedEffect(state.turning, animations) {
        val shown = if (state.turning) 1f else 0f
        if (animations) readout.animateTo(shown, tween(durationMillis = if (state.turning) 120 else 200)) else readout.snapTo(shown)
    }
    val fill = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
    val textColor = MaterialTheme.colorScheme.onSurface
    val textStyle = MaterialTheme.typography.titleSmall
    val measurer = rememberTextMeasurer()
    val label = stringResource(R.string.scan_zoom, String.format(Locale.US, "%.1f", state.ratio))
    Canvas(modifier) {
        val side = state.side ?: return@Canvas
        val d = depth.value
        if (d < 0.5f) return@Canvas
        val half = EdgeZoomConfig.BulgeHalfHeight.toPx()
        val edge = if (side == EdgeSide.LEFT) 0f else size.width
        val inward = if (side == EdgeSide.LEFT) 1f else -1f
        val center = state.y
        val tail = half * EdgeZoomConfig.BulgeTail
        val crown = half * EdgeZoomConfig.BulgeCrown
        val tip = edge + inward * d
        val bulge = Path().apply {
            moveTo(edge, center - half)
            cubicTo(edge, center - half + tail, tip, center - crown, tip, center)
            cubicTo(tip, center + crown, edge, center + half - tail, edge, center + half)
            close()
        }
        drawPath(bulge, fill)
        val alpha = readout.value
        if (alpha > 0.01f) {
            val text = measurer.measure(label, textStyle)
            val padX = 12.dp.toPx()
            val padY = 6.dp.toPx()
            val width = text.size.width + 2 * padX
            val height = text.size.height + 2 * padY
            val gap = EdgeZoomConfig.ReadoutGap.toPx()
            val left = if (side == EdgeSide.LEFT) d + gap else size.width - d - gap - width
            val top = (center - EdgeZoomConfig.ReadoutLift.toPx() - height / 2).coerceIn(0f, (size.height - height).coerceAtLeast(0f))
            drawRoundRect(fill.copy(alpha = fill.alpha * alpha), Offset(left, top), Size(width, height), CornerRadius(height / 2))
            drawText(text, textColor.copy(alpha = alpha), Offset(left + padX, top + padY))
        }
    }
}

/**
 * Edge Zoom's notched-dial feel (SPEC.md D-35): a light tick every [EdgeZoomConfig.NotchStep] of zoom,
 * a firmer one at lens stops and at the dial's ends, never closer together than
 * [EdgeZoomConfig.MinTickIntervalMs], so a fast turn ticks and never buzzes. Android's touch-feedback
 * setting applies.
 */
class ZoomHaptics(private val view: View) {

    private var notch = 0
    private var lastTick = 0L
    private var stops = FloatArray(0)
    private var min = 1f
    private var max = 1f

    /** The dial engaged at [ratio]. */
    fun engage(dial: ZoomDial, ratio: Float) {
        stops = dial.stopsWithin(EdgeZoomConfig.LensStops)
        min = dial.min
        max = dial.max
        notch = ZoomDial.notch(ratio, EdgeZoomConfig.NotchStep)
        perform(HapticFeedbackConstants.GESTURE_START)
        lastTick = SystemClock.uptimeMillis()
    }

    /** The dial turned from [from] to [to]. */
    fun turned(from: Float, to: Float) {
        val now = SystemClock.uptimeMillis()
        val next = ZoomDial.notch(to, EdgeZoomConfig.NotchStep)
        val notched = next != notch
        notch = next
        val firm = ZoomDial.stopCrossed(from, to, stops) != null || (to <= min && from > min) || (to >= max && from < max)
        if (firm && now - lastTick >= FIRM_GAP_MS) {
            perform(FIRM)
            lastTick = now
        } else if (notched && now - lastTick >= EdgeZoomConfig.MinTickIntervalMs) {
            perform(LIGHT)
            lastTick = now
        }
    }

    private fun perform(feedback: Int) {
        view.performHapticFeedback(feedback)
    }

    private companion object {
        /** A firm tick comes even right after a light one, only not twice in one frame. */
        const val FIRM_GAP_MS = 12L

        val LIGHT = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.CLOCK_TICK
        val FIRM = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CONTEXT_CLICK
    }
}
