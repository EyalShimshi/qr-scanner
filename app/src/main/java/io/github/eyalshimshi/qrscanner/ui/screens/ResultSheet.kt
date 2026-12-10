@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.eyalshimshi.qrscanner.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.actions.ContentActions
import io.github.eyalshimshi.qrscanner.ui.MainViewModel
import io.github.eyalshimshi.qrscanner.ui.ResultSheetState
import io.github.eyalshimshi.qrscanner.ui.components.Presenter
import io.github.eyalshimshi.qrscanner.ui.components.ResultContent
import io.github.eyalshimshi.qrscanner.ui.components.formatSeconds

/** The card that slides up with a scan's result (SPEC-02 §5.2). Closing it resumes scanning. */
@Composable
fun ResultSheet(state: ResultSheetState, viewModel: MainViewModel) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val current = state.current
    val presentation = remember(current.record.id, current.record.text, current.content) {
        Presenter.present(context, current.content, current.record.text)
    }
    val actions = remember(current.content, current.record.text) { ContentActions.of(current.content, current.record.text) }
    val format = formatLabel(current.record.barcodeFormat)
    val footer = current.foundAfterMs?.let { stringResource(R.string.result_found_after, format, formatSeconds(it)) } ?: format

    ModalBottomSheet(
        onDismissRequest = viewModel::dismissSheet,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
        ) {
            if (state.results.size > 1) {
                Text(
                    text = context.resources.getQuantityString(R.plurals.result_codes_in_image, state.results.size, state.results.size),
                    style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    state.results.forEachIndexed { index, result ->
                        FilterChip(
                            selected = index == state.selected,
                            onClick = { viewModel.selectResult(index) },
                            label = {
                                Text(
                                    text = Presenter.title(context, result.content, result.record.text).take(CHIP_CHARS),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            ResultContent(
                presentation = presentation,
                actions = actions,
                onAction = { action -> runAction(context, viewModel, action) },
                trailing = if (current.saved) {
                    { StarButton(starred = current.record.starred, onToggle = { viewModel.setStarred(current.record.id, !current.record.starred) }) }
                } else {
                    null
                },
                footer = footer,
            )
        }
    }
}

private const val CHIP_CHARS = 24
