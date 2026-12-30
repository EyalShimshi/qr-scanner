package io.github.eyalshimshi.qrscanner.ui

import android.app.Application
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.eyalshimshi.qrscanner.CrashReporter
import io.github.eyalshimshi.qrscanner.QrScannerApplication
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.content.ContentParser
import io.github.eyalshimshi.qrscanner.content.ParsedContent
import io.github.eyalshimshi.qrscanner.create.CodeEncoder
import io.github.eyalshimshi.qrscanner.create.CodeImage
import io.github.eyalshimshi.qrscanner.create.EncodeException
import io.github.eyalshimshi.qrscanner.create.Field
import io.github.eyalshimshi.qrscanner.create.PickedPlace
import io.github.eyalshimshi.qrscanner.create.Template
import io.github.eyalshimshi.qrscanner.data.AppSettings
import io.github.eyalshimshi.qrscanner.data.ScanRecord
import io.github.eyalshimshi.qrscanner.data.ScanSource
import io.github.eyalshimshi.qrscanner.data.SettingsRepository
import io.github.eyalshimshi.qrscanner.map.TileStore
import io.github.eyalshimshi.qrscanner.update.AppUpdates
import io.github.eyalshimshi.qrscanner.scan.BarcodeFormat
import io.github.eyalshimshi.qrscanner.scan.Box
import io.github.eyalshimshi.qrscanner.scan.Detection
import io.github.eyalshimshi.qrscanner.scan.FrameAnalyzer
import io.github.eyalshimshi.qrscanner.scan.FrameResult
import io.github.eyalshimshi.qrscanner.scan.ImageScanner
import io.github.eyalshimshi.qrscanner.scan.ReadingAssist
import io.github.eyalshimshi.qrscanner.scan.ScanGate
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong
import io.github.eyalshimshi.qrscanner.backup.BackupFile
import io.github.eyalshimshi.qrscanner.backup.BackupRead
import io.github.eyalshimshi.qrscanner.backup.Backups
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/** A code shown on the result screen. [saved] is false when history is off (no star). */
data class ShownResult(val record: ScanRecord, val content: ParsedContent, val saved: Boolean, val foundAfterMs: Long?)

/**
 * The result screen: one code from the camera, or every code found in an image. Each result gets a new
 * [id], so closing an old one can never close a newer one.
 */
data class ResultState(val id: Long, val results: List<ShownResult>, val selected: Int, val fromCamera: Boolean) {
    val current: ShownResult get() = results[selected.coerceIn(0, results.lastIndex)]
}

data class HistoryItem(val record: ScanRecord, val content: ParsedContent)

/** Settings → Performance (SPEC-01 F-44). */
data class ScanStats(
    val coldStartMs: Long? = null,
    val cameraReadyMs: Long? = null,
    val decodeMs: Long? = null,
    val foundAfterMs: Long? = null,
    /** The camera frames' size, as the analyzer gets them. */
    val frameWidth: Int? = null,
    val frameHeight: Int? = null,
)

/** What the reading assist asks of the camera (SPEC.md D-37). */
sealed interface CameraRequest {
    data class Focus(val x: Float, val y: Float) : CameraRequest

    data class Zoom(val ratio: Float) : CameraRequest
}

sealed interface NavRequest {
    data object Scan : NavRequest
    data object PickImage : NavRequest
    data object History : NavRequest
    data object Create : NavRequest
    data class Editor(val template: Template) : NavRequest
}

/** A snackbar: a message, and optionally an action such as Undo. */
class UiMessage(
    @StringRes val text: Int,
    val args: List<String> = emptyList(),
    @StringRes val action: Int? = null,
    val onAction: (() -> Unit)? = null,
    /** When set, the message is this plural form for [count] (formatted with it) instead of [text]. */
    @PluralsRes val plural: Int? = null,
    val count: Int = 0,
)

/** A code shown full screen at full brightness, for another device to scan. */
class FullScreenCode(val bitmap: Bitmap, val caption: String?)

/** The result of drawing a code in the editor: the bitmap, whether it read back, or why it failed. */
class Rendered(val bitmap: Bitmap?, val checked: Boolean, val failure: String?)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as QrScannerApplication).container
    val settingsRepository: SettingsRepository = container.settings
    private val history = container.history
    private val engine = container.engine

    /** Where camera scans happen, when *Save where you scan* is on (SPEC.md D-38). */
    val places = container.places

    val settings: StateFlow<AppSettings> =
        settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, settingsRepository.current)

    val historyLoaded: StateFlow<Boolean> = history.loaded

    /** Parsed once per entry; the flow runs on one coroutine, so the cache needs no lock. */
    private val parsedCache = HashMap<Long, Pair<String, ParsedContent>>()

    val historyItems: StateFlow<List<HistoryItem>> = history.records
        .map { records ->
            val items = records.map { record ->
                val cached = parsedCache[record.id]
                val content = if (cached != null && cached.first == record.text) cached.second else parse(record).also { parsedCache[record.id] = record.text to it }
                HistoryItem(record, content)
            }
            val ids = records.mapTo(HashSet()) { it.id }
            parsedCache.keys.retainAll(ids)
            items
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun parse(record: ScanRecord): ParsedContent = ContentParser.parse(record.text, record.barcodeFormat, record.bytesHex)

    // --- Scanning -------------------------------------------------------------------------------

    private val gate = ScanGate()
    private val analyzerLazy = lazy { FrameAnalyzer(engine.newCameraReader(), ::onFrame) }

    /** The camera's analyzer; the Scan screen attaches it to the camera. */
    val analyzer: FrameAnalyzer by analyzerLazy

    /** The result being shown full screen; the camera is off while there is one. */
    private val _result = MutableStateFlow<ResultState?>(null)
    val result: StateFlow<ResultState?> = _result.asStateFlow()
    private val resultIds = AtomicLong(0)

    /** Where the code just found is on screen: the viewfinder corners spring to it. */
    private val _codeBox = MutableStateFlow<Box?>(null)
    val codeBox: StateFlow<Box?> = _codeBox.asStateFlow()

    /** Codes saved in this continuous-mode session, newest first. */
    private val _session = MutableStateFlow<List<ShownResult>>(emptyList())
    val session: StateFlow<List<ShownResult>> = _session.asStateFlow()

    private val _stats = MutableStateFlow(ScanStats())
    val stats: StateFlow<ScanStats> = _stats.asStateFlow()

    private val haptics = ScanHaptics(application)

    /** Help with codes seen but not read (SPEC.md D-37); fed on the analyzer thread. */
    private val assist = ReadingAssist()
    private val _hardToRead = MutableStateFlow(false)
    val hardToRead: StateFlow<Boolean> = _hardToRead.asStateFlow()
    private val _cameraRequests = MutableSharedFlow<CameraRequest>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val cameraRequests: SharedFlow<CameraRequest> = _cameraRequests.asSharedFlow()

    @Volatile private var zoomRatio = 1f

    @Volatile private var maxZoom = 1f

    @Volatile private var manualZoomAt = Long.MIN_VALUE / 2

    private val _imageBusy = MutableStateFlow(false)
    val imageBusy: StateFlow<Boolean> = _imageBusy.asStateFlow()

    private val scanStartedAt = AtomicLong(0)
    private var bindStartedAt = 0L
    private var coldStartMeasured = false
    private val decodeTimes = LongArray(30)
    private var decodeCount = 0
    private var toneGenerator: ToneGenerator? = null

    fun onCameraBinding() {
        bindStartedAt = SystemClock.elapsedRealtime()
    }

    fun onCameraStreaming() {
        val now = SystemClock.elapsedRealtime()
        scanStartedAt.set(now)
        synchronized(gate) { gate.onCameraStarted(now) }
        val ready = if (bindStartedAt > 0) now - bindStartedAt else null
        val cold = if (!coldStartMeasured) now - container.startedAt else null
        coldStartMeasured = true
        _stats.update { it.copy(cameraReadyMs = ready ?: it.cameraReadyMs, coldStartMs = cold ?: it.coldStartMs) }
        resetAssist()
    }

    /** The camera's zoom now, and the most it can do (for the reading assist). */
    fun onCameraZoom(ratio: Float, max: Float) {
        zoomRatio = ratio
        maxZoom = max
    }

    /** The user zoomed (pinch, Edge Zoom, the zoom pill): the assist doesn't zoom for a while. */
    fun onManualZoom() {
        manualZoomAt = SystemClock.elapsedRealtime()
    }

    private fun resetAssist() {
        synchronized(assist) { assist.reset() }
        _hardToRead.value = false
    }

    /** Called on the analyzer thread for every frame. */
    private fun onFrame(frame: FrameResult) {
        recordDecodeTime(frame.decodeMs, frame.frameWidth, frame.frameHeight)
        if (_result.value != null) return
        val continuous = settings.value.continuous
        val now = SystemClock.elapsedRealtime()
        val step = synchronized(assist) {
            assist.onFrame(frame.unreadable, analyzer.viewWidth, analyzer.viewHeight, zoomRatio, maxZoom, settings.value.autoZoom, manualZoomAt, now)
        }
        if (_hardToRead.value != step.hint) _hardToRead.value = step.hint
        if (step.focusX != null && step.focusY != null) _cameraRequests.tryEmit(CameraRequest.Focus(step.focusX, step.focusY))
        step.zoomTo?.let { _cameraRequests.tryEmit(CameraRequest.Zoom(it)) }
        val keys = frame.detections.map { it.key }
        val accepted = synchronized(gate) {
            if (continuous) gate.onContinuousFrame(keys, now) else gate.onFrame(keys, now)
        } ?: return
        val detection = frame.detections.firstOrNull { it.key == accepted } ?: return
        if (!continuous) analyzer.paused = true
        viewModelScope.launch { accept(detection, continuous, now) }
    }

    private fun recordDecodeTime(ms: Long, frameWidth: Int, frameHeight: Int) {
        var full = false
        val average = synchronized(decodeTimes) {
            decodeTimes[decodeCount % decodeTimes.size] = ms
            decodeCount++
            full = decodeCount >= decodeTimes.size
            if (decodeCount % 15 == 0) decodeTimes.take(minOf(decodeCount, decodeTimes.size)).average().toLong() else null
        } ?: return
        _stats.update { it.copy(decodeMs = average, frameWidth = frameWidth, frameHeight = frameHeight) }
        // Remember what worked (DESIGN-PHILOSOPHY §5): a phone that reads 1920×1080 frames too slowly
        // gets 1280×720 from the next camera start on.
        if (full && average > SLOW_FRAME_MS && maxOf(frameWidth, frameHeight) >= HD_SIDE && settings.value.hdFrames) {
            settingsRepository.setHdFrames(false)
        }
    }

    private fun accept(detection: Detection, continuous: Boolean, now: Long) {
        val startedAt = scanStartedAt.get()
        val foundAfter = if (startedAt > 0) (now - startedAt).coerceAtLeast(0) else null
        val shown = record(detection, ScanSource.CAMERA, foundAfter)
        if (settings.value.vibrate) haptics.success()
        if (settings.value.beep) beep()
        _stats.update { it.copy(foundAfterMs = foundAfter) }
        _codeBox.value = detection.box
        resetAssist()
        if (continuous) {
            _session.update { listOf(shown) + it }
            scanStartedAt.set(now)
            viewModelScope.launch {
                delay(CONTINUOUS_FLASH_MS)
                if (_result.value == null) _codeBox.value = null
            }
        } else {
            _result.value = ResultState(resultIds.incrementAndGet(), listOf(shown), 0, fromCamera = true)
        }
    }

    private fun record(detection: Detection, source: ScanSource, foundAfter: Long?): ShownResult {
        val save = settings.value.saveHistory
        val now = System.currentTimeMillis()
        val record = if (save) {
            history.add(detection.text, detection.format.name, source, detection.bytesHex).also { saved ->
                if (source == ScanSource.CAMERA && settings.value.scanPlaces) places.onCameraScan(saved.id)
            }
        } else {
            ScanRecord(id = -now, text = detection.text, format = detection.format.name, time = now, source = source, bytesHex = detection.bytesHex)
        }
        return ShownResult(record, parse(record), save, foundAfter)
    }

    fun selectResult(index: Int) {
        _result.update { it?.copy(selected = index) }
    }

    /**
     * Ends the result [id] (any result when null): the camera may take codes again, and the code just
     * shown is ignored until it leaves the view.
     */
    fun closeResult(id: Long? = null) {
        val state = _result.value ?: return
        if (id != null && state.id != id) return
        _result.value = null
        _codeBox.value = null
        val now = SystemClock.elapsedRealtime()
        if (state.fromCamera) synchronized(gate) { gate.onDismissed(now) }
        scanStartedAt.set(now)
        resetAssist()
        if (analyzerLazy.isInitialized()) analyzer.paused = false
    }

    fun setContinuous(enabled: Boolean) {
        settingsRepository.setContinuous(enabled)
        endSession()
    }

    fun endSession() {
        _session.value = emptyList()
        synchronized(gate) { gate.reset() }
        if (analyzerLazy.isInitialized() && _result.value == null) analyzer.paused = false
    }

    private fun beep() {
        try {
            val tone = toneGenerator ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, BEEP_VOLUME).also { toneGenerator = it }
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, BEEP_MS)
        } catch (e: RuntimeException) {
            // No audio right now; the vibration still tells the user.
        }
    }

    // --- Images ---------------------------------------------------------------------------------

    fun scanImage(uri: Uri) {
        viewModelScope.launch {
            _imageBusy.value = true
            val app = getApplication<Application>()
            val detections = withContext(Dispatchers.Default) {
                try {
                    ImageScanner.scan(app, uri, engine)
                } catch (e: IOException) {
                    null
                } catch (e: RuntimeException) {
                    null
                } catch (e: OutOfMemoryError) {
                    null
                }
            }
            _imageBusy.value = false
            // How it went, for the smoke test's log; never what was read.
            Log.i("QrScanner", if (detections == null) "An image couldn't be read" else "An image had ${detections.size} codes")
            when {
                detections == null -> showMessage(UiMessage(R.string.message_image_unreadable))
                detections.isEmpty() -> showMessage(UiMessage(R.string.message_image_no_code))
                else -> {
                    val results = detections.distinctBy { it.key }.map { record(it, ScanSource.IMAGE, null) }
                    _result.value = ResultState(resultIds.incrementAndGet(), results, 0, fromCamera = false)
                }
            }
        }
    }

    // --- History --------------------------------------------------------------------------------

    fun setStarred(id: Long, starred: Boolean) {
        if (id < 0) return
        history.setStarred(id, starred)
        _result.update { state ->
            state?.copy(results = state.results.map { if (it.record.id == id) it.copy(record = it.record.copy(starred = starred)) else it })
        }
    }

    fun delete(id: Long) {
        val removed = history.delete(id) ?: return
        showMessage(UiMessage(R.string.message_deleted, action = R.string.action_undo, onAction = { history.restore(listOf(removed)) }))
    }

    /** Removes every saved place, with Undo; the scans stay (SPEC.md D-38). */
    fun clearPlaces() {
        val removed = history.clearPlaces()
        if (removed.isEmpty()) return
        showMessage(UiMessage(R.string.message_places_deleted, action = R.string.action_undo, onAction = { history.restorePlaces(removed) }))
    }

    /** Removes one scan's place, with Undo. */
    fun removePlace(id: Long) {
        val place = historyItems.value.firstOrNull { it.record.id == id }?.record?.place ?: return
        history.setPlace(id, null)
        showMessage(UiMessage(R.string.message_place_removed, action = R.string.action_undo, onAction = { history.setPlace(id, place) }))
    }

    private val _mapFocus = MutableStateFlow<Long?>(null)

    /** A scan for History's map to show and select, asked for from its details. */
    val mapFocus: StateFlow<Long?> = _mapFocus.asStateFlow()

    fun showOnMap(id: Long) {
        _mapFocus.value = id
    }

    fun consumeMapFocus() {
        _mapFocus.value = null
    }

    fun clearHistory() {
        val old = history.clear()
        if (old.isEmpty()) return
        showMessage(UiMessage(R.string.message_history_cleared, action = R.string.action_undo, onAction = { history.restore(old) }))
    }

    // --- Create ---------------------------------------------------------------------------------

    /** Draws [payload] as [format] and reads it back with the scanner (SPEC-01 F-32). */
    suspend fun render(format: BarcodeFormat, payload: String): Rendered = withContext(Dispatchers.Default) {
        try {
            val bitmap = CodeImage.render(CodeEncoder.encode(payload, format), format)
            val read = try {
                engine.readBack(bitmap)
            } catch (e: RuntimeException) {
                null
            }
            Rendered(bitmap, read != null && CodeImage.matches(format, payload, read.text), null)
        } catch (e: EncodeException) {
            Rendered(null, false, e.message ?: "")
        } catch (e: RuntimeException) {
            Rendered(null, false, e.message ?: "")
        }
    }

    /** Keeps a created code in history (marked Created) once it's shared, saved or shown. */
    fun rememberCreated(payload: String, format: BarcodeFormat) {
        if (settings.value.saveHistory) history.add(payload, format.name, ScanSource.CREATED, null)
    }

    /** Values for the next editor that opens (text shared from another app). */
    var pendingEditorValues: Map<String, String>? = null

    /** The place picker's map pictures. */
    val tiles: TileStore get() = container.tiles

    /** The app's own updates (SPEC.md D-29). */
    val updates: AppUpdates get() = container.updates

    // --- Backups (SPEC.md D-40, D-41) -----------------------------------------------------------

    val backups: Backups get() = container.backups

    private val _restoreOffer = MutableStateFlow<BackupFile?>(null)

    /** A backup that was read for restoring, until the user restores it or cancels. */
    val restoreOffer: StateFlow<BackupFile?> = _restoreOffer.asStateFlow()

    fun readBackup(uri: Uri) {
        viewModelScope.launch {
            when (val read = backups.read(uri)) {
                is BackupRead.Read -> _restoreOffer.value = read.backup
                BackupRead.NotABackup -> showMessage(UiMessage(R.string.message_not_a_backup))
                BackupRead.Unreadable -> showMessage(UiMessage(R.string.message_backup_unreadable))
            }
        }
    }

    fun cancelRestore() {
        _restoreOffer.value = null
    }

    fun restoreBackup(withSettings: Boolean) {
        val backup = _restoreOffer.value ?: return
        _restoreOffer.value = null
        viewModelScope.launch {
            val added = backups.restore(backup, withSettings)
            showMessage(
                if (added > 0) {
                    UiMessage(R.string.message_backup_nothing_new, plural = R.plurals.message_backup_added, count = added)
                } else {
                    UiMessage(R.string.message_backup_nothing_new)
                },
            )
        }
    }

    /** A place chosen on the map, waiting for Create → Place to take it. */
    private val _pickedPlace = MutableStateFlow<PickedPlace?>(null)
    val pickedPlace: StateFlow<PickedPlace?> = _pickedPlace.asStateFlow()

    fun pickPlace(place: PickedPlace) {
        _pickedPlace.value = place
    }

    fun consumePickedPlace() {
        _pickedPlace.value = null
    }

    fun createFromText(text: String) {
        val template = Template.forSharedText(text)
        pendingEditorValues = mapOf((if (template == Template.LINK) Field.URL else Field.TEXT) to text.trim())
        navigate(NavRequest.Editor(template))
    }

    // --- Navigation and messages ----------------------------------------------------------------

    private val _navRequest = MutableStateFlow<NavRequest?>(null)
    val navRequest: StateFlow<NavRequest?> = _navRequest.asStateFlow()

    /** Shortcuts, the tile and other apps: they start something new, so a shown result ends first. */
    fun navigate(request: NavRequest) {
        closeResult()
        _navRequest.value = request
    }

    fun consumeNavRequest() {
        _navRequest.value = null
    }

    private val _pickImage = MutableStateFlow(false)
    val pickImage: StateFlow<Boolean> = _pickImage.asStateFlow()

    fun requestPickImage() {
        _pickImage.value = true
    }

    fun consumePickImage() {
        _pickImage.value = false
    }

    /** An image shared to or opened with QR Scanner. */
    fun scanImageFromOutside(uri: Uri) {
        navigate(NavRequest.Scan)
        scanImage(uri)
    }

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 8)
    val messages: SharedFlow<UiMessage> = _messages.asSharedFlow()

    fun showMessage(message: UiMessage) {
        _messages.tryEmit(message)
    }

    private val _fullScreen = MutableStateFlow<FullScreenCode?>(null)
    val fullScreen: StateFlow<FullScreenCode?> = _fullScreen.asStateFlow()

    fun showFullScreen(code: FullScreenCode) {
        _fullScreen.value = code
    }

    fun closeFullScreen() {
        _fullScreen.value = null
    }

    // --- Crash reports --------------------------------------------------------------------------

    private val _crashReport = MutableStateFlow<String?>(null)
    val crashReport: StateFlow<String?> = _crashReport.asStateFlow()

    init {
        val app = getApplication<Application>()
        viewModelScope.launch {
            _crashReport.value = withContext(Dispatchers.IO) { CrashReporter.lastReport(app) }
        }
        // What Android's own backup brought back (SPEC.md D-41) is told once the snackbar can show it.
        viewModelScope.launch {
            backups.systemRestored.filterNotNull().collect { added ->
                _messages.subscriptionCount.first { it > 0 }
                if (added > 0) _messages.emit(UiMessage(R.string.message_backup_nothing_new, plural = R.plurals.message_system_restored, count = added))
                backups.systemRestoreShown()
            }
        }
    }

    fun dismissCrashReport() {
        _crashReport.value = null
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) { CrashReporter.clear(app) }
    }

    override fun onCleared() {
        toneGenerator?.release()
        toneGenerator = null
        if (analyzerLazy.isInitialized()) analyzer.paused = true
    }

    private companion object {
        const val CONTINUOUS_FLASH_MS = 700L
        const val BEEP_VOLUME = 80
        const val BEEP_MS = 150

        /** Reading frames this slowly on average (most phones take well under 100 ms) means 1920×1080 is too much for the phone. */
        const val SLOW_FRAME_MS = 140L
        const val HD_SIDE = 1900
    }
}
