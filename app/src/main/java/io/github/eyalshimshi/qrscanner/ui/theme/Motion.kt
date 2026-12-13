package io.github.eyalshimshi.qrscanner.ui.theme

import android.animation.ValueAnimator
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.MotionDurationScale

/**
 * The speed of every animation in the app, Material's own included: Compose reads it as each one
 * runs. While the in-app *Animations* switch is off it is 0, so everything changes at once;
 * otherwise it is the system's animator duration scale (0 when the system's animations are off).
 * It takes the place of Compose's default scale, which follows only the system.
 */
class AppMotionScale(enabled: Boolean) : MotionDurationScale {

    @Volatile
    var enabled: Boolean = enabled

    override val scaleFactor: Float
        get() = if (enabled) ValueAnimator.getDurationScale() else 0f
}

/** Durations, short on purpose: scanning is a quick task (DESIGN-PHILOSOPHY §4). */
object Motion {
    /** A screen fading in. */
    const val ENTER_MS = 150

    /** A screen fading out, while the next one fades in. */
    const val EXIT_MS = 90

    fun enter(animations: Boolean): EnterTransition = if (animations) fadeIn(tween(ENTER_MS)) else EnterTransition.None

    fun exit(animations: Boolean): ExitTransition = if (animations) fadeOut(tween(EXIT_MS)) else ExitTransition.None
}
