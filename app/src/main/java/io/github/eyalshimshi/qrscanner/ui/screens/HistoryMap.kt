package io.github.eyalshimshi.qrscanner.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.map.MapCluster
import io.github.eyalshimshi.qrscanner.map.MapMarkers
import io.github.eyalshimshi.qrscanner.map.MapPoint
import io.github.eyalshimshi.qrscanner.map.MapState
import io.github.eyalshimshi.qrscanner.map.TileMath
import io.github.eyalshimshi.qrscanner.map.TileStore
import io.github.eyalshimshi.qrscanner.ui.HistoryItem
import io.github.eyalshimshi.qrscanner.ui.LocalBottomBarPadding
import io.github.eyalshimshi.qrscanner.ui.components.AppIcons
import io.github.eyalshimshi.qrscanner.ui.components.MapAttribution
import io.github.eyalshimshi.qrscanner.ui.components.MapButton
import io.github.eyalshimshi.qrscanner.ui.components.OsmMap
import io.github.eyalshimshi.qrscanner.ui.components.Presenter
import io.github.eyalshimshi.qrscanner.ui.components.StarButton
import io.github.eyalshimshi.qrscanner.ui.components.TypeIcon
import io.github.eyalshimshi.qrscanner.ui.theme.LocalAnimationsEnabled
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/** How close the map comes for one place: streets and buildings. */
private const val PLACE_ZOOM = 16.0

/** A group of scans is zoomed into no closer than this; closer still, they're at one spot and listed. */
private const val GROUP_ZOOM = 18.0

/** Markers closer than this on screen merge into one. */
private val MarkerCell = 48.dp

/**
 * History on a map (SPEC.md D-39): the [items] that have a place (camera scans saved with *Save where
 * you scan* on), as markers that merge where they'd overlap. A marker opens a card with its scan; a
 * group zooms in, or lists its scans when they're at one spot. When [fitKey] changes (the search or
 * the filter did), the map frames what's left; [focusId] centers on one scan, from its details.
 */
@Composable
fun HistoryMap(
    items: List<HistoryItem>,
    tiles: TileStore,
    dark: Boolean,
    fitKey: String,
    focusId: Long?,
    onFocusConsumed: () -> Unit,
    onOpenDetail: (Long) -> Unit,
    onStar: (Long, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val animations = LocalAnimationsEnabled.current
    val scope = rememberCoroutineScope()
    val located = remember(items) { items.filter { it.record.place != null } }
    val byId = remember(located) { located.associateBy { it.record.id } }
    val points = remember(located) {
        located.map { item ->
            val place = item.record.place!!
            MapPoint(item.record.id, TileMath.x(place.longitude), TileMath.y(place.latitude))
        }
    }
    val state = rememberSaveable(saver = MapState.Saver) { MapState.world() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var fittedFor by rememberSaveable { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<List<Long>>(emptyList()) }
    val padding = with(density) { 72.dp.toPx() }
    val cell = with(density) { MarkerCell.toPx().toDouble() }
    val markerHalf = with(density) { 24.dp.roundToPx() }

    /** Moves the map to [x], [y] (world coordinates) and [zoom], gliding unless motion is off. */
    fun fly(x: Double, y: Double, zoom: Double) {
        if (!animations) {
            state.moveTo(TileMath.latitude(y), TileMath.longitude(x), zoom)
            return
        }
        val startX = state.centerX
        val startY = state.centerY
        val startZoom = state.zoom
        // The shorter way around the world.
        var dx = (x - startX) % TileMath.TILE_SIZE
        if (dx > TileMath.TILE_SIZE / 2.0) dx -= TileMath.TILE_SIZE
        if (dx < -TileMath.TILE_SIZE / 2.0) dx += TileMath.TILE_SIZE
        scope.launch {
            animate(0f, 1f, animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing)) { t, _ ->
                state.moveTo(TileMath.latitude(startY + (y - startY) * t), TileMath.longitude(startX + dx * t), startZoom + (zoom - startZoom) * t)
            }
        }
    }

    fun showAll(animated: Boolean) {
        val fit = MapMarkers.fit(points, size.width, size.height, padding, state.minZoom, PLACE_ZOOM) ?: return
        if (animated) fly(fit.first, fit.second, fit.third) else state.moveTo(TileMath.latitude(fit.second), TileMath.longitude(fit.first), fit.third)
    }

    // Frames what the search and filter leave, the first time and whenever they change.
    LaunchedEffect(fitKey, size, points.isEmpty()) {
        if (size == IntSize.Zero || points.isEmpty() || fittedFor == fitKey) return@LaunchedEffect
        showAll(animated = false)
        fittedFor = fitKey
        selected = emptyList()
    }
    LaunchedEffect(focusId, size) {
        val id = focusId ?: return@LaunchedEffect
        if (size == IntSize.Zero) return@LaunchedEffect
        byId[id]?.record?.place?.let { place ->
            state.moveTo(place.latitude, place.longitude, maxOf(state.zoom, PLACE_ZOOM))
            selected = listOf(id)
            fittedFor = fitKey
        }
        onFocusConsumed()
    }

    val zoomStep by remember { derivedStateOf { (state.zoom * 4).roundToInt() } }
    val clusters = remember(points, zoomStep, cell) { MapMarkers.cluster(points, zoomStep / 4.0, cell) }

    fun screenX(x: Double): Float {
        var dx = (x - state.centerX) % TileMath.TILE_SIZE
        if (dx > TileMath.TILE_SIZE / 2.0) dx -= TileMath.TILE_SIZE
        if (dx < -TileMath.TILE_SIZE / 2.0) dx += TileMath.TILE_SIZE
        return (dx * TileMath.scale(state.zoom) + size.width / 2.0).toFloat()
    }

    fun screenY(y: Double): Float = ((y - state.centerY) * TileMath.scale(state.zoom) + size.height / 2.0).toFloat()

    // Only the markers on screen (and a little beyond) are composed; the list changes only as they come and go.
    val visible by remember(clusters) {
        derivedStateOf {
            val margin = markerHalf * 2f
            clusters.filter { cluster ->
                val sx = screenX(cluster.x)
                val sy = screenY(cluster.y)
                sx > -margin && sx < size.width + margin && sy > -margin && sy < size.height + margin
            }
        }
    }
    val shown = selected.mapNotNull { byId[it] }
    val mapLabel = stringResource(R.string.cd_history_map)

    Box(modifier.onSizeChanged { size = it }) {
        OsmMap(
            state = state,
            tiles = tiles,
            dark = dark,
            background = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = mapLabel },
            onTap = { selected = emptyList() },
        )
        for (cluster in visible) {
            key(cluster.ids.first()) {
                MapMarker(
                    cluster = cluster,
                    item = if (cluster.ids.size == 1) byId[cluster.ids.first()] else null,
                    selected = cluster.ids.any { it in selected },
                    onClick = {
                        if (cluster.ids.size == 1) {
                            selected = cluster.ids
                        } else {
                            val ids = cluster.ids.toHashSet()
                            val members = points.filter { it.id in ids }
                            val fit = MapMarkers.fit(members, size.width, size.height, padding, state.minZoom, GROUP_ZOOM)
                            if (fit != null && fit.third - state.zoom >= 1.0) fly(fit.first, fit.second, fit.third) else selected = cluster.ids
                        }
                    },
                    modifier = Modifier.offset { IntOffset(screenX(cluster.x).roundToInt() - markerHalf, screenY(cluster.y).roundToInt() - markerHalf) },
                )
            }
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp),
        ) {
            MapButton(onClick = { showAll(animated = true) }) {
                Icon(AppIcons.ZoomOutMap, contentDescription = stringResource(R.string.cd_show_all_places))
            }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = LocalBottomBarPadding.current + 8.dp),
        ) {
            if (shown.isNotEmpty()) {
                MapScanCard(shown = shown, onOpenDetail = onOpenDetail, onStar = onStar)
            }
            MapAttribution(offline = tiles.offline)
        }
    }
}

/** A scan's marker (its type's icon), or a group's (how many), with a 48 dp touch target. */
@Composable
private fun MapMarker(cluster: MapCluster, item: HistoryItem?, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val presentation = item?.let { remember(it.record.id, it.record.text, it.content) { Presenter.present(context, it.content, it.record.text) } }
    val count = cluster.ids.size
    val label = if (presentation != null) {
        stringResource(presentation.typeLabel) + ": " + presentation.title
    } else {
        context.resources.getQuantityString(R.plurals.map_group, count, count)
    }
    val strong = selected || presentation == null
    val container = if (strong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer
    val content = if (strong) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(if (presentation == null) 40.dp else 36.dp)
                .shadow(3.dp, CircleShape)
                .background(container, CircleShape)
                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
        ) {
            if (presentation != null) {
                Icon(presentation.icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
            } else {
                Text(if (count > 99) "99+" else count.toString(), color = content, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** The tapped scan, or the scans at one spot, as rows that open their details. */
@Composable
private fun MapScanCard(shown: List<HistoryItem>, onOpenDetail: (Long) -> Unit, onStar: (Long, Boolean) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale) }
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 3.dp,
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth(),
    ) {
        LazyColumn(Modifier.heightIn(max = 280.dp)) {
            items(shown, key = { it.record.id }) { item ->
                MapScanRow(
                    item = item,
                    time = format.format(Date(item.record.time)),
                    onClick = { onOpenDetail(item.record.id) },
                    onStar = { onStar(item.record.id, !item.record.starred) },
                )
            }
        }
    }
}

@Composable
private fun MapScanRow(item: HistoryItem, time: String, onClick: () -> Unit, onStar: () -> Unit) {
    val context = LocalContext.current
    val presentation = remember(item.record.id, item.record.text, item.content) { Presenter.present(context, item.content, item.record.text) }
    ListItem(
        headlineContent = {
            Text(
                text = presentation.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge.copy(textDirection = if (presentation.titleLtr) TextDirection.Ltr else TextDirection.Content),
            )
        },
        supportingContent = { Text(stringResource(presentation.typeLabel) + " · " + time, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingContent = { TypeIcon(presentation.icon) },
        trailingContent = { StarButton(starred = item.record.starred, onToggle = onStar) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}
