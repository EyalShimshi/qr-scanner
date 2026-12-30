package io.github.eyalshimshi.qrscanner

import android.app.Application
import android.os.SystemClock
import androidx.camera.lifecycle.ProcessCameraProvider
import io.github.eyalshimshi.qrscanner.backup.Backups
import io.github.eyalshimshi.qrscanner.data.HistoryRepository
import io.github.eyalshimshi.qrscanner.data.SettingsRepository
import io.github.eyalshimshi.qrscanner.data.qrScannerPreferences
import io.github.eyalshimshi.qrscanner.map.TileStore
import io.github.eyalshimshi.qrscanner.places.ScanPlaces
import io.github.eyalshimshi.qrscanner.scan.ScanEngine
import io.github.eyalshimshi.qrscanner.ui.REPOSITORY_URL
import io.github.eyalshimshi.qrscanner.update.AppUpdates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/** The app's long-lived objects, created once (no dependency-injection framework). */
class AppContainer(application: Application) {
    /** Work that outlives screens: saving history. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val settings = SettingsRepository(application.qrScannerPreferences())
    val history = HistoryRepository(application.filesDir, scope)
    val engine = ScanEngine()

    /** Gives camera scans their place, when *Save where you scan* is on (SPEC.md D-38). */
    val places = ScanPlaces(application, history, scope)

    /** The backup file and Android's backup (SPEC.md D-40, D-41). */
    val backups = Backups(application, history, settings, scope)

    /** The place picker's map pictures, created the first time the map opens. */
    val tiles: TileStore by lazy {
        TileStore(File(application.cacheDir, "map-tiles"), "QRScanner/${BuildConfig.VERSION_NAME} (+$REPOSITORY_URL)", scope)
    }

    /** The app's own updates (SPEC.md D-29); automatic checks follow the setting. */
    val updates: AppUpdates by lazy { AppUpdates(application, scope) { settings.current.updateChecks } }

    /** When the process started, for the cold-start timing in Settings → Performance. */
    val startedAt: Long = SystemClock.elapsedRealtime()
}

class QrScannerApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        container = AppContainer(this)
        // Anticipate the first scan (DESIGN-PHILOSOPHY §5): load the decoder and start CameraX's
        // initialization in the background, so the camera opens sooner. Neither opens the camera.
        container.scope.launch(Dispatchers.Default) { container.engine.warmUp() }
        ProcessCameraProvider.getInstance(this)
    }
}
