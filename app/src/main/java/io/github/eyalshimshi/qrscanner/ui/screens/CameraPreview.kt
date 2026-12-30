package io.github.eyalshimshi.qrscanner.ui.screens

import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.TorchState
import androidx.camera.core.ZoomState
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.camera.view.TapToFocusInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.eyalshimshi.qrscanner.scan.FrameAnalyzer
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** The camera's state for the controls drawn over the preview. */
@Stable
class CameraHandle {
    var streaming by mutableStateOf(false)
    var hasFlash by mutableStateOf(false)
    var torchOn by mutableStateOf(false)
    var zoomRatio by mutableFloatStateOf(1f)
    var minZoom by mutableFloatStateOf(1f)
    var maxZoom by mutableFloatStateOf(1f)
    var focusPoint by mutableStateOf<Offset?>(null)

    /** Counts focus starts (taps, or a code that's hard to read), so the focus ring replays each time. */
    var focusTaps by mutableIntStateOf(0)

    /** The zoom QR Scanner itself asked for last, to tell its own changes from a pinch. */
    var requestedZoom: Float = 1f
        private set

    internal var controller: LifecycleCameraController? = null
    internal var previewView: PreviewView? = null

    fun setTorch(on: Boolean) {
        controller?.enableTorch(on)
    }

    fun resetZoom() {
        setZoom(1f)
    }

    /** Zooms to [ratio], within what the camera can do. */
    fun setZoom(ratio: Float) {
        val controller = controller ?: return
        val target = ratio.coerceIn(minZoom, maxOf(minZoom, maxZoom))
        requestedZoom = target
        controller.setZoomRatio(target)
    }

    fun zoomBy(factor: Float) {
        setZoom(zoomRatio * factor)
    }

    /** Focuses and meters on a point of the preview (view pixels), as a tap does, and shows the ring. */
    fun focusAt(x: Float, y: Float) {
        val control = controller?.cameraControl ?: return
        val point = previewView?.meteringPointFactory?.createPoint(x, y) ?: return
        control.startFocusAndMetering(FocusMeteringAction.Builder(point).setAutoCancelDuration(FOCUS_HOLD_SECONDS, TimeUnit.SECONDS).build())
        focusPoint = Offset(x, y)
        focusTaps++
    }

    private companion object {
        const val FOCUS_HOLD_SECONDS = 3L
    }
}

/**
 * The live camera (SPEC-03 §4): preview and analysis, 16:9, analysis at about 1920×1080 ([hdFrames])
 * or 1280×720 on phones that read those too slowly (SPEC.md D-37). Bound to the navigation entry's
 * lifecycle, so leaving the Scan tab or the app stops the camera.
 */
@Composable
fun CameraPreview(
    handle: CameraHandle,
    analyzer: FrameAnalyzer,
    hdFrames: Boolean,
    onBinding: () -> Unit,
    onStreaming: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnBinding by rememberUpdatedState(onBinding)
    val currentOnStreaming by rememberUpdatedState(onStreaming)
    val controller = remember(context) {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            val aspect = AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
            previewResolutionSelector = ResolutionSelector.Builder().setAspectRatioStrategy(aspect).build()
            val frames = if (hdFrames) Size(1920, 1080) else Size(1280, 720)
            imageAnalysisResolutionSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(aspect)
                .setResolutionStrategy(ResolutionStrategy(frames, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                .build()
            imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
            isPinchToZoomEnabled = true
            isTapToFocusEnabled = true
        }
    }
    val previewView = remember(context) {
        PreviewView(context).apply {
            // A TextureView, so the preview fades and slides with the rest of the UI.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val executor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(controller, lifecycleOwner, analyzer) {
        handle.controller = controller
        handle.previewView = previewView
        currentOnBinding()
        controller.setImageAnalysisAnalyzer(executor, analyzer)
        previewView.setController(controller)
        controller.bindToLifecycle(lifecycleOwner)

        val torchObserver = Observer<Int> { state -> handle.torchOn = state == TorchState.ON }
        val zoomObserver = Observer<ZoomState> { state ->
            handle.zoomRatio = state.zoomRatio
            handle.minZoom = state.minZoomRatio
            handle.maxZoom = state.maxZoomRatio
        }
        val focusObserver = Observer<TapToFocusInfo> { info ->
            val point = info.tapPoint
            if (info.focusState == CameraController.TAP_TO_FOCUS_STARTED && point != null) {
                handle.focusPoint = Offset(point.x, point.y)
                handle.focusTaps++
            }
        }
        val streamObserver = Observer<PreviewView.StreamState> { state ->
            val streaming = state == PreviewView.StreamState.STREAMING
            handle.streaming = streaming
            if (streaming) {
                handle.hasFlash = controller.cameraInfo?.hasFlashUnit() == true
                currentOnStreaming()
            }
        }
        controller.torchState.observe(lifecycleOwner, torchObserver)
        controller.zoomState.observe(lifecycleOwner, zoomObserver)
        controller.tapToFocusInfoState.observe(lifecycleOwner, focusObserver)
        previewView.previewStreamState.observe(lifecycleOwner, streamObserver)

        onDispose {
            controller.torchState.removeObserver(torchObserver)
            controller.zoomState.removeObserver(zoomObserver)
            controller.tapToFocusInfoState.removeObserver(focusObserver)
            previewView.previewStreamState.removeObserver(streamObserver)
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            handle.controller = null
            handle.previewView = null
            handle.streaming = false
            handle.torchOn = false
        }
    }
    DisposableEffect(executor) {
        onDispose { executor.shutdown() }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier.onSizeChanged { size ->
            analyzer.viewWidth = size.width
            analyzer.viewHeight = size.height
        },
    )
}
