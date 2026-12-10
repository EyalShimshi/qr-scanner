package io.github.eyalshimshi.qrscanner.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * The vibration that says a code was found (SPEC-02 §7): one firm 80 ms pulse at full strength, far
 * stronger than a touch tick, so it's felt through a case. Android scales it with the user's vibration
 * settings, and the app's own *Vibrate* switch turns it off.
 */
class ScanHaptics(context: Context) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        context.getSystemService(Vibrator::class.java)
    }

    fun success() {
        val vibrator = vibrator?.takeIf { it.hasVibrator() } ?: return
        // Without amplitude control (older motors) the default amplitude is already full strength.
        val amplitude = if (vibrator.hasAmplitudeControl()) FULL_AMPLITUDE else VibrationEffect.DEFAULT_AMPLITUDE
        try {
            vibrator.vibrate(VibrationEffect.createOneShot(SUCCESS_MS, amplitude))
        } catch (e: RuntimeException) {
            // A vibrator that misbehaves must never interrupt a scan.
        }
    }

    private companion object {
        const val SUCCESS_MS = 80L
        const val FULL_AMPLITUDE = 255
    }
}
