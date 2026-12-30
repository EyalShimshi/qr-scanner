package io.github.eyalshimshi.qrscanner.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.data.AppSettings
import io.github.eyalshimshi.qrscanner.ui.CameraRequest
import io.github.eyalshimshi.qrscanner.ui.LocalBottomBarPadding
import io.github.eyalshimshi.qrscanner.ui.MainViewModel
import io.github.eyalshimshi.qrscanner.ui.UiMessage
import io.github.eyalshimshi.qrscanner.ui.components.AppIcons
import io.github.eyalshimshi.qrscanner.ui.components.Presenter
import io.github.eyalshimshi.qrscanner.ui.components.SettingsIcon
import io.github.eyalshimshi.qrscanner.ui.components.findActivity
import io.github.eyalshimshi.qrscanner.ui.theme.LocalAnimationsEnabled
import java.util.Locale
import kotlin.math.abs

/** The scanner: the app's home (SPEC-02 §5.1). Everything visible on screen is scanned. */
@Composable
fun ScanScreen(
    viewModel: MainViewModel,
    settings: AppSettings,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    val context = LocalContext.current
    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    var granted by remember { mutableStateOf(hasCameraPermission(context)) }
    var blocked by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { result ->
        granted = result
        viewModel.settingsRepository.setCameraAsked()
        val activity = context.findActivity()
        blocked = !result && activity != null && !activity.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
    }
    // *Save where you scan?* (SPEC.md D-38): asked once, with Android's location dialog right after *Turn on*.
    val placesPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val allowed = result.values.any { it }
        viewModel.settingsRepository.setScanPlaces(allowed)
        if (!allowed) viewModel.showMessage(UiMessage(R.string.message_places_denied))
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.scanImage(uri)
    }
    val launchPicker: () -> Unit = {
        pickImage.launch(PickVisualMediaRequest(mediaType = ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    // The permission may change in the system settings while the app is away.
    LifecycleResumeEffect(Unit) {
        granted = hasCameraPermission(context)
        onPauseOrDispose { }
    }
    // First open: ask right away; scanning is why the app was opened.
    LaunchedEffect(Unit) {
        if (hasCamera && !granted && !settings.cameraAsked) permissionLauncher.launch(Manifest.permission.CAMERA)
    }
    val pickRequested by viewModel.pickImage.collectAsStateWithLifecycle()
    LaunchedEffect(pickRequested) {
        if (pickRequested) {
            viewModel.consumePickImage()
            launchPicker()
        }
    }

    val handle = remember { CameraHandle() }
    val codeBox by viewModel.codeBox.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()
    val imageBusy by viewModel.imageBusy.collectAsStateWithLifecycle()
    val updates by viewModel.updates.state.collectAsStateWithLifecycle()
    val hardToRead by viewModel.hardToRead.collectAsStateWithLifecycle()
    val bottomPadding = LocalBottomBarPadding.current
    val cameraOn = hasCamera && granted
    // Read once: a phone found too slow for 1920×1080 frames gets 1280×720 from the next camera start.
    val hdFrames = remember { settings.hdFrames }

    // The reading assist (SPEC.md D-37) focuses on, and zooms in on, codes the camera sees but can't read.
    LaunchedEffect(handle) {
        viewModel.cameraRequests.collect { request ->
            when (request) {
                is CameraRequest.Focus -> handle.focusAt(request.x, request.y)
                is CameraRequest.Zoom -> handle.setZoom(request.ratio)
            }
        }
    }
    LaunchedEffect(handle) {
        snapshotFlow { handle.zoomRatio to handle.maxZoom }.collect { (ratio, max) ->
            viewModel.onCameraZoom(ratio, max)
            // A zoom QR Scanner didn't ask for is a pinch.
            if (abs(ratio - handle.requestedZoom) > MANUAL_ZOOM_SLACK * ratio) viewModel.onManualZoom()
        }
    }

    // Edge Zoom (SPEC.md D-35) works between the top controls and the bottom ones.
    val edgeZoomState = remember { EdgeZoomState() }
    val view = LocalView.current
    val zoomHaptics = remember(view) { ZoomHaptics(view) }
    val density = LocalDensity.current
    val zoneTop = with(density) { (WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 64.dp).toPx() }
    var controlsTop by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    val zoneBottom = minOf(controlsTop - with(density) { 8.dp.toPx() }, Float.MAX_VALUE / 2)
    val zone by rememberUpdatedState(zoneTop..maxOf(zoneTop + 1f, zoneBottom))
    val edgeZoomOn = cameraOn && settings.edgeZoom
    val cameraLabel = stringResource(R.string.cd_camera)
    val zoomInLabel = stringResource(R.string.cd_zoom_in)
    val zoomOutLabel = stringResource(R.string.cd_zoom_out)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(if (edgeZoomOn) Modifier.edgeZoom(edgeZoomState, handle, zoomHaptics, { zone }, viewModel::onManualZoom) else Modifier),
    ) {
        if (cameraOn) {
            CameraPreview(
                handle = handle,
                analyzer = viewModel.analyzer,
                hdFrames = hdFrames,
                onBinding = viewModel::onCameraBinding,
                onStreaming = viewModel::onCameraStreaming,
                modifier = Modifier
                    .fillMaxSize()
                    // Pinch and Edge Zoom aren't available to screen readers; these actions are.
                    .semantics {
                        contentDescription = cameraLabel
                        customActions = listOf(
                            CustomAccessibilityAction(zoomInLabel) {
                                handle.zoomBy(ACCESSIBLE_ZOOM_STEP)
                                viewModel.onManualZoom()
                                true
                            },
                            CustomAccessibilityAction(zoomOutLabel) {
                                handle.zoomBy(1f / ACCESSIBLE_ZOOM_STEP)
                                viewModel.onManualZoom()
                                true
                            },
                        )
                    },
            )
            Viewfinder(codeBox = codeBox, handle = handle, bottomPadding = bottomPadding, modifier = Modifier.fillMaxSize())
            if (edgeZoomOn) EdgeZoomBulge(edgeZoomState, Modifier.fillMaxSize())
        } else {
            PermissionCard(
                hasCamera = hasCamera,
                blocked = blocked,
                onAllow = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onOpenSettings = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    context.startActivity(intent)
                },
                onScanImage = launchPicker,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            )
        }

        // Keeps the status bar and the controls readable over any picture.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 96.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent))),
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            if (cameraOn && handle.hasFlash) {
                FilledTonalIconToggleButton(
                    checked = handle.torchOn,
                    onCheckedChange = { handle.setTorch(it) },
                ) {
                    Icon(
                        imageVector = if (handle.torchOn) AppIcons.FlashOn else AppIcons.FlashOff,
                        contentDescription = stringResource(if (handle.torchOn) R.string.cd_flashlight_off else R.string.cd_flashlight_on),
                    )
                }
            }
            if (cameraOn) {
                FilledTonalIconToggleButton(
                    checked = settings.continuous,
                    onCheckedChange = { viewModel.setContinuous(it) },
                ) {
                    Icon(
                        imageVector = AppIcons.BurstMode,
                        contentDescription = stringResource(if (settings.continuous) R.string.cd_continuous_off else R.string.cd_continuous_on),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            OverlayButton(onClick = launchPicker) {
                Icon(AppIcons.PhotoLibrary, contentDescription = stringResource(R.string.cd_scan_image))
            }
            OverlayButton(onClick = onOpenSettings) {
                SettingsIcon(updateWaiting = updates.unseen)
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .onGloballyPositioned { controlsTop = it.positionInParent().y }
                .padding(bottom = bottomPadding + 16.dp)
                .padding(horizontal = 16.dp),
        ) {
            if (cameraOn && handle.zoomRatio > 1.05f) {
                OverlayPill(
                    onClick = {
                        handle.resetZoom()
                        viewModel.onManualZoom()
                    },
                ) {
                    Text(stringResource(R.string.scan_zoom, String.format(Locale.US, "%.1f", handle.zoomRatio)))
                }
            }
            if (cameraOn && settings.saveHistory && !settings.placesAsked) {
                PlacesPrompt(
                    onTurnOn = {
                        if (viewModel.places.allowed()) {
                            viewModel.settingsRepository.setScanPlaces(true)
                        } else {
                            placesPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }
                    },
                    onNotNow = viewModel.settingsRepository::setPlacesAsked,
                )
            }
            val latest = session.firstOrNull()
            when {
                imageBusy -> OverlayPill {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(12.dp))
                    Text(stringResource(R.string.scan_reading_image))
                }
                settings.continuous && latest != null -> SessionTray(
                    count = session.size,
                    latest = remember(latest.record.id) { Presenter.title(context, latest.content, latest.record.text) },
                    onOpen = onOpenHistory,
                    onDone = viewModel::endSession,
                )
                cameraOn -> OverlayPill {
                    val hint = when {
                        hardToRead -> R.string.scan_hint_hard
                        settings.continuous -> R.string.scan_hint_continuous
                        else -> R.string.scan_hint
                    }
                    Text(stringResource(hint))
                }
            }
        }
    }
}

/** A zoom further than this from the one QR Scanner asked for came from a pinch. */
private const val MANUAL_ZOOM_SLACK = 0.03f

/** Each screen-reader zoom action zooms in or out by this factor. */
private const val ACCESSIBLE_ZOOM_STEP = 1.5f

private fun hasCameraPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** A round 48 dp button that reads on any picture. */
@Composable
private fun OverlayButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        content = content,
    )
}

@Composable
private fun OverlayPill(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val clickable = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .then(clickable),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            content()
        }
    }
}

/** Continuous mode's tray: how many codes this session saved, the latest one, and Done. */
@Composable
private fun SessionTray(count: Int, latest: String, onOpen: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val animations = LocalAnimationsEnabled.current
    val bump = remember { Animatable(1f) }
    LaunchedEffect(count) {
        if (animations && count > 1) {
            bump.snapTo(1.08f)
            bump.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium))
        }
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier
            .widthIn(max = 480.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onOpen),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = context.resources.getQuantityString(R.plurals.scan_session_count, count, count),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.graphicsLayer {
                        scaleX = bump.value
                        scaleY = bump.value
                    },
                )
                Text(latest, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = onDone) {
                Icon(AppIcons.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.action_done))
            }
        }
    }
}

/**
 * *Save where you scan?* (SPEC.md D-38), once, over the camera: what it does and that places stay on
 * the phone; *Turn on* brings Android's location dialog. Scanning goes on behind it.
 */
@Composable
private fun PlacesPrompt(onTurnOn: () -> Unit, onNotNow: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier
            .widthIn(max = 480.dp)
            .fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Place, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.places_prompt_title), style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.places_prompt_body), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 8.dp))
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onNotNow) { Text(stringResource(R.string.action_not_now)) }
                TextButton(onClick = onTurnOn) { Text(stringResource(R.string.action_turn_on)) }
            }
        }
    }
}