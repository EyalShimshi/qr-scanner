package io.github.eyalshimshi.qrscanner.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.scan.Box as CodeBox
import io.github.eyalshimshi.qrscanner.ui.components.AppIcons
import io.github.eyalshimshi.qrscanner.ui.theme.LocalAnimationsEnabled
import kotlin.math.max
import kotlin.math.min

/**
 * Four rounded corners marking where to aim. When a code is found they spring onto it; when its
 * result closes they start from the middle again (SPEC-02 §7). Also draws the tap-to-focus ring.
 */
@Composable
fun Viewfinder(codeBox: CodeBox?, handle: CameraHandle, bottomPadding: Dp, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val animations = LocalAnimationsEnabled.current
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 64.dp
    val found = codeBox != null
    val color = if (found) MaterialTheme.colorScheme.primary else Color.White
    val ring = remember { Animatable(1f) }
    LaunchedEffect(handle.focusTaps) {
        if (handle.focusTaps > 0) {
            ring.snapTo(0f)
            ring.animateTo(1f, tween(durationMillis = 650))
        }
    }
    BoxWithConstraints(modifier) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val top = with(density) { topInset.toPx() }
        val bottom = height - with(density) { (bottomPadding + 72.dp).toPx() }
        val side = min(width, (bottom - top).coerceAtLeast(0f)) * 0.7f
        val centerX = width / 2f
        val centerY = (top + bottom) / 2f
        val idle = Rect(centerX - side / 2f, centerY - side / 2f, centerX + side / 2f, centerY + side / 2f)
        val padding = with(density) { 12.dp.toPx() }
        val minSide = with(density) { 56.dp.toPx() }
        val target = if (codeBox != null) {
            val halfWidth = max(codeBox.width / 2f + padding, minSide / 2f)
            val halfHeight = max(codeBox.height / 2f + padding, minSide / 2f)
            Rect(codeBox.centerX - halfWidth, codeBox.centerY - halfHeight, codeBox.centerX + halfWidth, codeBox.centerY + halfHeight)
        } else {
            idle
        }
        val rect by animateRectAsState(
            targetValue = target,
            animationSpec = if (animations) spring<Rect>(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow) else snap<Rect>(),
            label = "viewfinder",
        )
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 4.dp.toPx()
            val arm = min(28.dp.toPx(), min(rect.width, rect.height) * 0.3f)
            fun corner(x: Float, y: Float, dx: Float, dy: Float) {
                drawLine(color = color, start = Offset(x, y + dy * arm), end = Offset(x, y), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(color = color, start = Offset(x, y), end = Offset(x + dx * arm, y), strokeWidth = stroke, cap = StrokeCap.Round)
            }
            corner(rect.left, rect.top, 1f, 1f)
            corner(rect.right, rect.top, -1f, 1f)
            corner(rect.left, rect.bottom, 1f, -1f)
            corner(rect.right, rect.bottom, -1f, -1f)

            val point = handle.focusPoint
            val progress = ring.value
            if (point != null && progress < 1f) {
                drawCircle(
                    color = Color.White.copy(alpha = 1f - progress),
                    radius = 36.dp.toPx() - 8.dp.toPx() * progress,
                    center = point,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
    }
}

/** Shown instead of the camera when it isn't allowed, or when the device has none (SPEC-02 §5.1). */
@Composable
fun PermissionCard(
    hasCamera: Boolean,
    blocked: Boolean,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
    onScanImage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.widthIn(max = 420.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
            ) {
                Icon(AppIcons.PhotoCamera, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(36.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(if (hasCamera) R.string.permission_title else R.string.no_camera_title),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(if (hasCamera) R.string.permission_body else R.string.no_camera_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            if (hasCamera) {
                Button(onClick = if (blocked) onOpenSettings else onAllow, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(if (blocked) R.string.action_open_settings else R.string.action_allow_camera))
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onScanImage, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.action_scan_image_instead))
                }
            } else {
                Button(onClick = onScanImage, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.action_scan_image))
                }
            }
        }
    }
}
