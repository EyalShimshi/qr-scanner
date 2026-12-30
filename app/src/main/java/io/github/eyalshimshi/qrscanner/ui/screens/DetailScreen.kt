package io.github.eyalshimshi.qrscanner.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.eyalshimshi.qrscanner.actions.ContentAction
import io.github.eyalshimshi.qrscanner.actions.ContentActions
import io.github.eyalshimshi.qrscanner.content.GeoContent
import io.github.eyalshimshi.qrscanner.create.CodeEncoder
import io.github.eyalshimshi.qrscanner.create.PickedPlace
import io.github.eyalshimshi.qrscanner.data.ScanPlace
import io.github.eyalshimshi.qrscanner.data.ScanSource
import io.github.eyalshimshi.qrscanner.map.MapState
import io.github.eyalshimshi.qrscanner.map.TileMath
import io.github.eyalshimshi.qrscanner.map.TileStore
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.ui.components.AppIcons
import io.github.eyalshimshi.qrscanner.ui.components.CodeCard
import io.github.eyalshimshi.qrscanner.ui.components.isolate
import io.github.eyalshimshi.qrscanner.ui.components.MapAttribution
import io.github.eyalshimshi.qrscanner.ui.components.OsmMap
import io.github.eyalshimshi.qrscanner.ui.components.Presenter
import io.github.eyalshimshi.qrscanner.ui.components.ResultContent
import io.github.eyalshimshi.qrscanner.ui.FullScreenCode
import io.github.eyalshimshi.qrscanner.ui.LocalBottomBarPadding
import io.github.eyalshimshi.qrscanner.ui.MainViewModel
import io.github.eyalshimshi.qrscanner.ui.Rendered
import io.github.eyalshimshi.qrscanner.ui.theme.isDarkTheme
import java.text.DateFormat
import java.util.Date

/** One history entry: the code drawn again, its meaning and actions, and its details (SPEC-02 §5.4). */
@Composable
fun DetailScreen(viewModel: MainViewModel, id: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val items by viewModel.historyItems.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val loaded by viewModel.historyLoaded.collectAsStateWithLifecycle()
    val item = items.firstOrNull { it.record.id == id }
    if (item == null) {
        // Deleted (or not there): go back once history is known.
        LaunchedEffect(loaded) { if (loaded) onBack() }
        return
    }
    val record = item.record
    val format = record.barcodeFormat
    val presentation = remember(record.id, record.text, item.content) { Presenter.present(context, item.content, record.text) }
    val actions = remember(item.content, record.text) { ContentActions.of(item.content, record.text) }
    val canDraw = CodeEncoder.canDraw(format)
    var rendered by remember(record.text, record.format) { mutableStateOf<Rendered?>(null) }
    LaunchedEffect(record.text, record.format) {
        if (canDraw) rendered = viewModel.render(format, record.text)
    }
    var showRaw by rememberSaveable { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    val formatName = formatLabel(format)
    val sourceLabel = stringResource(
        when (record.source) {
            ScanSource.CAMERA -> R.string.source_camera
            ScanSource.IMAGE -> R.string.source_image
            ScanSource.CREATED -> R.string.source_created
        },
    )
    val time = remember(record.time, locale) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(record.time)) }
    val caption = if (format.isLinear) record.text else null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        BackTopBar(
            title = stringResource(presentation.typeLabel),
            onBack = onBack,
            actions = {
                StarButton(starred = record.starred, onToggle = { viewModel.setStarred(record.id, !record.starred) })
                IconButton(onClick = { runAction(context, viewModel, ContentAction.Share(record.text)) }) {
                    Icon(AppIcons.Share, contentDescription = stringResource(R.string.action_share))
                }
                IconButton(
                    onClick = {
                        viewModel.delete(record.id)
                        onBack()
                    },
                ) {
                    Icon(AppIcons.Delete, contentDescription = stringResource(R.string.action_delete))
                }
            },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = LocalBottomBarPadding.current + 24.dp),
        ) {
            if (canDraw) {
                CodeCard(
                    bitmap = rendered?.bitmap,
                    caption = caption,
                    contentDescription = stringResource(R.string.cd_code_image, formatName),
                    onClick = rendered?.bitmap?.let { bitmap -> { viewModel.showFullScreen(FullScreenCode(bitmap, caption)) } },
                    modifier = Modifier
                        .widthIn(max = 360.dp)
                        .fillMaxWidth()
                        .align(Alignment.CenterHorizontally),
                )
                Spacer(Modifier.height(20.dp))
            }
            ResultContent(
                presentation = presentation,
                actions = actions,
                onAction = { action -> runAction(context, viewModel, action) },
                footer = stringResource(R.string.detail_meta, time, formatName, sourceLabel),
                titleMaxLines = 8,
            )
            record.place?.let { place ->
                Spacer(Modifier.height(20.dp))
                PlaceSection(
                    place = place,
                    tiles = viewModel.tiles,
                    dark = isDarkTheme(settings),
                    onShowOnMap = {
                        viewModel.showOnMap(record.id)
                        onBack()
                    },
                    onOpenInMaps = { runAction(context, viewModel, ContentAction.ShowOnMap(GeoContent(place.latitude, place.longitude, null, null))) },
                    onRemove = { viewModel.removePlace(record.id) },
                )
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { showRaw = !showRaw }) {
                Text(stringResource(if (showRaw) R.string.detail_hide_raw else R.string.detail_show_raw))
            }
            if (showRaw) {
                SelectionContainer {
                    Text(
                        text = record.bytesHex ?: record.text,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }
    }
}

/** How close the details' map comes: the street around the place. */
private const val DETAIL_ZOOM = 15.0

/** An accuracy this rough or worse is Android's approximate location. */
private const val APPROXIMATE_M = 1_000f

/**
 * Where a camera scan happened (SPEC.md D-38): a still map around the place (tap for History's map),
 * its coordinates and accuracy, *Open in maps*, and *Remove place*.
 */
@Composable
private fun PlaceSection(place: ScanPlace, tiles: TileStore, dark: Boolean, onShowOnMap: () -> Unit, onOpenInMaps: () -> Unit, onRemove: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    Text(stringResource(R.string.detail_place_title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.height(8.dp))
    val state = remember(place) { MapState(TileMath.x(place.longitude), TileMath.y(place.latitude), DETAIL_ZOOM) }
    val mapLabel = stringResource(R.string.action_show_on_history_map)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClickLabel = mapLabel, onClick = onShowOnMap),
    ) {
        OsmMap(
            state = state,
            tiles = tiles,
            dark = dark,
            background = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.fillMaxSize(),
            interactive = false,
        )
        // The pin's tip marks the place.
        Icon(
            imageVector = AppIcons.Place,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (-16).dp)
                .size(40.dp),
        )
        MapAttribution(
            offline = tiles.offline,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(6.dp),
        )
    }
    Spacer(Modifier.height(8.dp))
    val coordinates = isolate(PickedPlace.format(place.latitude) + ", " + PickedPlace.format(place.longitude))
    val accuracy = place.accuracy
    val detail = if (accuracy == null) {
        coordinates
    } else {
        val distance = if (accuracy < 1_000f) {
            stringResource(R.string.value_meters, (Math.round(accuracy / 5f) * 5).coerceAtLeast(5))
        } else {
            stringResource(R.string.value_kilometers, String.format(locale, "%.1f", accuracy / 1_000f))
        }
        stringResource(if (accuracy >= APPROXIMATE_M) R.string.detail_place_approximate else R.string.detail_place_within, coordinates, distance)
    }
    Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row {
        TextButton(onClick = onOpenInMaps) { Text(stringResource(R.string.action_open_in_maps)) }
        TextButton(onClick = onRemove) { Text(stringResource(R.string.action_remove_place)) }
    }
}
