package io.github.eyalshimshi.qrscanner.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.map.MapCluster
import io.github.eyalshimshi.qrscanner.map.MapMarkers
import io.github.eyalshimshi.qrscanner.map.MapPoint
import io.github.eyalshimshi.qrscanner.map.TileMath
import io.github.eyalshimshi.qrscanner.ui.HistoryItem
import io.github.eyalshimshi.qrscanner.ui.components.AppIcons
import io.github.eyalshimshi.qrscanner.ui.components.MapAttribution
import io.github.eyalshimshi.qrscanner.ui.components.MapButton
import io.github.eyalshimshi.qrscanner.ui.components.Presenter
import io.github.eyalshimshi.qrscanner.ui.components.TypeIcon
import io.github.eyalshimshi.qrscanner.ui.components.VectorMap
import io.github.eyalshimshi.qrscanner.ui.components.VectorMapState
import io.github.eyalshimshi.qrscanner.ui.theme.LocalAnimationsEnabled
import org.maplibre.android.geometry.LatLng
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/** How close the map comes for one place: its streets (MapLibre zoom). */
private const val PLACE_ZOOM = 15.5

/** A group of scans is zoomed into no closer than this; closer still, they're at one spot and listed. */
private const val GROUP_ZOOM = 17.0

/** Markers closer than this on screen (dp) merge into one. */
private const val MARKER_CELL_DP = 48.0

private const val FLY_MS = 450

/**
 * History on a map (SPEC.md D-39, D-42): the [items] that have a place, as markers that merge where
 * they'd overlap. A marker opens a card with its scan; a group zooms in, or lists its scans when
 * they're at one spot. When [fitKey] changes (the search or the filter did), the map frames what's
 * left; [focusId] centers on one scan, from its details. [contentPadding] is what floats over the
 * map's edges: the search and filters on top, the navigation bar below.
 */
@Composable
fun HistoryMap(
    items: List<HistoryItem>,
    dark: Boolean,
    fitKey: String,
    focusId: Long?,
    onFocusConsumed: () -> Unit,
    onOpenDetail: (Long) -> Unit,
    onStar: (Long, Boolean) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val flyMs = if (LocalAnimationsEnabled.current) FLY_MS else 0
    val located = remember(items) { items.filter { it.record.place != null } }
    val byId = remember(located) { located.associateBy { it.record.id } }
    val points = remember(located) {
        located.map { item ->
            val place = item.record.place!!
            MapPoint(item.record.id, TileMath.x(place.longitude), TileMath.y(place.latitude))
        }
    }
    val state = rememberSaveable(saver = VectorMapState.Saver) { VectorMapState.world() }
    var fittedFor by rememberSaveable { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<List<Long>>(emptyList()) }
    val markerHalf = with(density) { 24.dp.roundToPx() }
    // Framing keeps the scans clear of the search on top, the card and bar below, and the sides.
    val framing = with(density) {
        intArrayOf(
            (contentPadding.calculateLeftPadding(layoutDirection) + 48.dp).roundToPx(),
            (contentPadding.calculateTopPadding() + 40.dp).roundToPx(),
            (contentPadding.calculateRightPadding(layoutDirection) + 48.dp).roundToPx(),
            (contentPadding.calculateBottomPadding() + 96.dp).roundToPx(),
        )
    }

    fun placeOf(id: Long): LatLng? = byId[id]?.record?.place?.let { LatLng(it.latitude, it.longitude) }

    fun frame(ids: List<Long>, maxZoom: Double): Pair<LatLng, Double>? = state.cameraFor(ids.mapNotNull { placeOf(it) }, framing, maxZoom)

    fun showAll(durationMs: Int) {
        val (target, zoom) = frame(located.map { it.record.id }, PLACE_ZOOM) ?: return
        state.moveTo(target.latitude, target.longitude, zoom, durationMs)
    }

    // Frames what the search and filter leave, the first time and whenever they change.
    val ready = state.ready
    LaunchedEffect(fitKey, ready, points.isEmpty()) {
        if (!ready || points.isEmpty() || fittedFor == fitKey) return@LaunchedEffect
        showAll(0)
        fittedFor = fitKey
        selected = emptyList()
    }
    LaunchedEffect(focusId, ready) {
        val id = focusId ?: return@LaunchedEffect
        if (!ready) return@LaunchedEffect
        placeOf(id)?.let { place ->
            state.moveTo(place.latitude, place.longitude, maxOf(state.zoom, PLACE_ZOOM))
            selected = listOf(id)
            fittedFor = fitKey
        }
        onFocusConsumed()
    }

    // MapLibre's zoom z shows a world unit (256-unit world) at 2^(z + 1) dp, so markers group in dp.
    val zoomStep by remember { derivedStateOf { (state.zoom * 4).roundToInt() } }
    val clusters = remember(points, zoomStep) { MapMarkers.cluster(points, zoomStep / 4.0 + 1.0, MARKER_CELL_DP) }
    // Only the markers on screen (and a little beyond) are composed; the list changes only as they come and go.
    val visible by remember(clusters) {
        derivedStateOf {
            state.moves
            val area = state.area(markerHalf * 2f) ?: return@derivedStateOf emptyList()
            clusters.filter { area.contains(TileMath.latitude(it.y), TileMath.longitude(it.x)) }
        }
    }
    val shown = selected.mapNotNull { byId[it] }
    val mapLabel = stringResource(R.string.cd_history_map)

    Box(modifier) {
        VectorMap(
            state = state,
            dark = dark,
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = mapLabel },
            onTap = { selected = emptyList() },
        )
        for (cluster in visible) {
            key(cluster.ids.first()) {
                val latitude = TileMath.latitude(cluster.y)
                val longitude = TileMath.longitude(cluster.x)
                MapMarker(
                    cluster = cluster,
                    item = if (cluster.ids.size == 1) byId[cluster.ids.first()] else null,
                    selected = cluster.ids.any { it in selected },
                    onClick = {
                        if (cluster.ids.size == 1) {
                            selected = cluster.ids
                        } else {
                            val camera = frame(cluster.ids, GROUP_ZOOM)
                            if (camera != null && camera.second - state.zoom >= 1.0) {
                                state.moveTo(camera.first.latitude, camera.first.longitude, camera.second, flyMs)
                            } else {
                                selected = cluster.ids
                            }
                        }
                    },
                    // Absolute: the map doesn't mirror in Hebrew, so its markers mustn't either. Both the
                    // corner they start from (TopStart is the right in Hebrew) and the offset.
                    modifier = Modifier
                        .align(AbsoluteAlignment.TopLeft)
                        .absoluteOffset {
                            state.moves
                            val point = state.screenPoint(latitude, longitude)
                            if (point == null) IntOffset(-10_000, -10_000) else IntOffset(point.x.roundToInt() - markerHalf, point.y.roundToInt() - markerHalf)
                        },
                )
            }
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = contentPadding.calculateTopPadding() + 12.dp, end = 12.dp),
        ) {
            MapButton(onClick = { showAll(flyMs) }) {
                Icon(AppIcons.ZoomOutMap, contentDescription = stringResource(R.string.cd_show_all_places))
            }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = contentPadding.calculateBottomPadding() + 8.dp),
        ) {
            if (shown.isNotEmpty()) {
                MapScanCard(shown = shown, onOpenDetail = onOpenDetail, onStar = onStar)
            }
            MapAttribution(offline = state.offline, loading = state.loading)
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
