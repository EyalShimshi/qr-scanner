package io.github.eyalshimshi.qrscanner.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.Locale

/** Observes [this] LiveData as Compose state while the composable's lifecycle is started. */
@Composable
fun <T> LiveData<T>.observeAsStateOf(initial: T): State<T> {
    val owner = LocalLifecycleOwner.current
    val state = remember(this) { mutableStateOf(value ?: initial) }
    DisposableEffect(this, owner) {
        val observer = Observer<T> { state.value = it }
        observe(owner, observer)
        onDispose { removeObserver(observer) }
    }
    return state
}

fun Context.findActivity(): Activity? {
    var context: Context? = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

/** A firm tick when a code is found; it follows the system's touch-feedback setting. */
fun View.confirmHaptic() {
    performHapticFeedback(HapticFeedbackConstants.CONFIRM)
}

fun View.lightHaptic() {
    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
}

/** Whether the system has animations turned off (developer options or accessibility). */
fun Context.systemAnimationsOff(): Boolean =
    Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

/** A duration such as "0.42 s" (numbers in the Latin style in every language). */
fun formatSeconds(millis: Long): String = String.format(Locale.US, "%.2f", millis / 1000.0)

/** Wraps text that runs left-to-right (links, codes, numbers) so it keeps its order inside RTL sentences. */
fun isolate(text: String): String = "\u2068$text\u2069"
