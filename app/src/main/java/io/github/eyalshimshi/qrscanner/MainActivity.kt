package io.github.eyalshimshi.qrscanner

import android.animation.ValueAnimator
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.eyalshimshi.qrscanner.ui.MainViewModel
import io.github.eyalshimshi.qrscanner.ui.NavRequest
import io.github.eyalshimshi.qrscanner.ui.QrScannerApp
import io.github.eyalshimshi.qrscanner.ui.theme.AppMotionScale
import io.github.eyalshimshi.qrscanner.ui.theme.QrScannerTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    // createLifecycleAwareWindowRecomposer was experimental in older Compose versions.
    @OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)
        // The composition's own recomposer, so the Animations switch reaches every animation,
        // Material's included (AppMotionScale).
        val motion = AppMotionScale(viewModel.settings.value.animations)
        val recomposer = window.decorView.createLifecycleAwareWindowRecomposer(motion, lifecycle)
        setContent(parent = recomposer) {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            SideEffect { motion.enabled = settings.animations }
            QrScannerTheme(settings, animationsEnabled = settings.animations && ValueAnimator.areAnimatorsEnabled()) {
                QrScannerApp(viewModel, settings)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        // Once a day at most (SPEC.md D-29).
        viewModel.updates.checkIfDue()
    }

    override fun onStop() {
        super.onStop()
        // Leaving the app keeps the backup file up to date (SPEC.md D-40), when something changed.
        if (!isChangingConfigurations) viewModel.backups.backUpIfChanged()
    }

    /** Launcher shortcuts, the Quick Settings tile, and text or images shared from other apps. */
    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            ACTION_SCAN -> viewModel.navigate(NavRequest.Scan)
            ACTION_SCAN_IMAGE -> viewModel.navigate(NavRequest.PickImage)
            ACTION_CREATE -> viewModel.navigate(NavRequest.Create)
            ACTION_HISTORY -> viewModel.navigate(NavRequest.History)
            Intent.ACTION_SEND -> {
                if (intent.type.orEmpty().startsWith("image/")) {
                    IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let { viewModel.scanImageFromOutside(it) }
                } else {
                    intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.takeIf { it.isNotBlank() }?.let { viewModel.createFromText(it) }
                }
            }
            Intent.ACTION_VIEW -> intent.data?.let { viewModel.scanImageFromOutside(it) }
        }
    }

    companion object {
        const val ACTION_SCAN = "io.github.eyalshimshi.qrscanner.action.SCAN"
        const val ACTION_SCAN_IMAGE = "io.github.eyalshimshi.qrscanner.action.SCAN_IMAGE"
        const val ACTION_CREATE = "io.github.eyalshimshi.qrscanner.action.CREATE"
        const val ACTION_HISTORY = "io.github.eyalshimshi.qrscanner.action.HISTORY"
    }
}
