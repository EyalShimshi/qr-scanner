package io.github.eyalshimshi.qrscanner

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.eyalshimshi.qrscanner.ui.MainViewModel
import io.github.eyalshimshi.qrscanner.ui.NavRequest
import io.github.eyalshimshi.qrscanner.ui.QrScannerApp
import io.github.eyalshimshi.qrscanner.ui.components.systemAnimationsOff
import io.github.eyalshimshi.qrscanner.ui.theme.QrScannerTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val context = LocalContext.current
            val systemMotionOff = remember { context.systemAnimationsOff() }
            QrScannerTheme(settings, animationsEnabled = settings.animations && !systemMotionOff) {
                QrScannerApp(viewModel, settings)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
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
