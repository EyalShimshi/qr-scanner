@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.eyalshimshi.qrscanner.ui.screens

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.actions.ContentAction
import io.github.eyalshimshi.qrscanner.actions.Launcher
import io.github.eyalshimshi.qrscanner.actions.Outcome
import io.github.eyalshimshi.qrscanner.scan.BarcodeFormat
import io.github.eyalshimshi.qrscanner.ui.MainViewModel
import io.github.eyalshimshi.qrscanner.ui.UiMessage
import io.github.eyalshimshi.qrscanner.ui.components.AppIcons
import io.github.eyalshimshi.qrscanner.ui.components.lightHaptic
import io.github.eyalshimshi.qrscanner.ui.theme.LocalAnimationsEnabled

/** Runs [action] and tells the user what happened when it isn't obvious. */
fun runAction(context: Context, viewModel: MainViewModel, action: ContentAction) {
    when (Launcher.perform(context, action)) {
        Outcome.DONE -> Unit
        Outcome.COPIED -> if (!Launcher.systemConfirmsCopies) viewModel.showMessage(UiMessage(R.string.message_copied))
        Outcome.NO_APP -> viewModel.showMessage(UiMessage(R.string.message_no_app))
        Outcome.UNSUPPORTED -> viewModel.showMessage(UiMessage(R.string.message_easy_connect_unsupported))
        Outcome.WIFI_FALLBACK -> {
            val hasPassword = (action as? ContentAction.JoinWifi)?.wifi?.password != null
            viewModel.showMessage(UiMessage(if (hasPassword) R.string.message_wifi_password_copied else R.string.message_wifi_settings))
        }
    }
}

/** The format's name: QR codes and unknown ones are translated; symbology names aren't. */
@Composable
fun formatLabel(format: BarcodeFormat): String = when (format) {
    BarcodeFormat.QR_CODE -> stringResource(R.string.format_qr)
    BarcodeFormat.MICRO_QR_CODE -> stringResource(R.string.format_micro_qr)
    BarcodeFormat.RMQR_CODE -> stringResource(R.string.format_rmqr)
    BarcodeFormat.OTHER -> stringResource(R.string.format_other)
    else -> format.displayName
}

fun formatLabel(context: Context, format: BarcodeFormat): String = when (format) {
    BarcodeFormat.QR_CODE -> context.getString(R.string.format_qr)
    BarcodeFormat.MICRO_QR_CODE -> context.getString(R.string.format_micro_qr)
    BarcodeFormat.RMQR_CODE -> context.getString(R.string.format_rmqr)
    BarcodeFormat.OTHER -> context.getString(R.string.format_other)
    else -> format.displayName
}

/** A star that fills with a small spring "pop" and a light haptic (DESIGN-PHILOSOPHY §4). */
@Composable
fun StarButton(starred: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val view = LocalView.current
    val animations = LocalAnimationsEnabled.current
    val scale = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(starred) {
        if (first) {
            first = false
        } else if (starred && animations) {
            scale.snapTo(0.6f)
            scale.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium))
        }
    }
    IconButton(
        onClick = {
            view.lightHaptic()
            onToggle()
        },
        modifier = modifier,
    ) {
        Icon(
            imageVector = if (starred) AppIcons.Star else AppIcons.StarBorder,
            contentDescription = stringResource(if (starred) R.string.cd_unstar else R.string.cd_star),
            tint = if (starred) MaterialTheme.colorScheme.primary else LocalContentColor.current,
            modifier = Modifier.graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            },
        )
    }
}

/** A top app bar with a back arrow, for screens below the tabs. */
@Composable
fun BackTopBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(AppIcons.ArrowBack, contentDescription = stringResource(R.string.cd_back))
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
    )
}
