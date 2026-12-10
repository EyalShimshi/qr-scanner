package io.github.eyalshimshi.qrscanner.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.actions.ContentActions
import io.github.eyalshimshi.qrscanner.ui.LocalBottomBarPadding
import io.github.eyalshimshi.qrscanner.ui.MainViewModel
import io.github.eyalshimshi.qrscanner.ui.ResultState
import io.github.eyalshimshi.qrscanner.ui.components.AppIcons
import io.github.eyalshimshi.qrscanner.ui.components.Presenter
import io.github.eyalshimshi.qrscanner.ui.components.ResultContent
import io.github.eyalshimshi.qrscanner.ui.components.formatSeconds

/**
 * A scan's result, full screen (SPEC-02 §5.2). The camera is off while it shows; Back or *Scan again*
 * turns it on again. One code from the camera, or every code found in an image, with chips to switch.
 */
@Composable
fun ResultScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val state by viewModel.result.collectAsStateWithLifecycle()
    // The result ends as the screen starts sliding away; it stays on screen until it's gone.
    val last = remember { LastResult() }
    state?.let { last.value = it }
    // No result at all (the app was restarted on this screen): the app shell closes the screen.
    val result = state ?: last.value ?: return
    val current = result.current
    val presentation = remember(current.record.id, current.record.text, current.content) {
        Presenter.present(context, current.content, current.record.text)
    }
    val actions = remember(current.content, current.record.text) { ContentActions.of(current.content, current.record.text) }
    val format = formatLabel(current.record.barcodeFormat)
    val footer = current.foundAfterMs?.let { stringResource(R.string.result_found_after, format, formatSeconds(it)) } ?: format

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        BackTopBar(
            title = "",
            onBack = onBack,
            actions = {
                if (current.saved) {
                    StarButton(starred = current.record.starred, onToggle = { viewModel.setStarred(current.record.id, !current.record.starred) })
                }
            },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp, bottom = 24.dp),
        ) {
            if (result.results.size > 1) {
                Text(
                    text = context.resources.getQuantityString(R.plurals.result_codes_in_image, result.results.size, result.results.size),
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    result.results.forEachIndexed { index, shown ->
                        FilterChip(
                            selected = index == result.selected,
                            onClick = { viewModel.selectResult(index) },
                            label = {
                                Text(
                                    text = Presenter.title(context, shown.content, shown.record.text).take(CHIP_CHARS),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
            ResultContent(
                presentation = presentation,
                actions = actions,
                onAction = { action -> runAction(context, viewModel, action) },
                footer = footer,
                titleMaxLines = 8,
            )
        }
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = LocalBottomBarPadding.current + 16.dp)
                .heightIn(min = 56.dp),
        ) {
            Icon(AppIcons.QrCodeScanner, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.action_scan_again), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** The last result shown; a plain holder, written during composition without causing another one. */
private class LastResult {
    var value: ResultState? = null
}

private const val CHIP_CHARS = 24
