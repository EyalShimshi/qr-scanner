package io.github.eyalshimshi.qrscanner.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.PointF
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.map.MapStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import kotlin.math.min

/** The part of the world a map shows, in degrees (east of west, unless it spans the date line). */
data class MapArea(val north: Double, val south: Double, val west: Double, val east: Double) {
    fun contains(latitude: Double, longitude: Double): Boolean =
        latitude in south..north && if (west <= east) longitude in west..east else longitude >= west || longitude <= east
}

/**
 * Where a map looks (SPEC.md D-42), kept across rotation and the back stack ([Saver]). Reading
 * [latitude], [longitude], [zoom] or [moves] follows the camera, so overlays at map positions move
 * with it. Zoom levels are MapLibre's (512-dp tiles).
 */
@Stable
class VectorMapState(latitude: Double, longitude: Double, zoom: Double) {
    var latitude by mutableDoubleStateOf(latitude)
        private set
    var longitude by mutableDoubleStateOf(longitude)
        private set
    var zoom by mutableDoubleStateOf(zoom)
        private set

    /** Counts the camera's movements. */
    var moves by mutableIntStateOf(0)
        private set

    /** The map couldn't load (no connection). */
    var offline by mutableStateOf(false)
        internal set

    internal var map by mutableStateOf<MapLibreMap?>(null)
        private set

    internal var size = IntSize.Zero

    /** Whether the map is ready, so [cameraFor] and [screenPoint] have answers. */
    val ready: Boolean get() = map != null

    /** Moves the camera, gliding for [durationMs] when it's more than 0. */
    fun moveTo(latitude: Double, longitude: Double, zoom: Double = this.zoom, durationMs: Int = 0) {
        val m = map
        val clamped = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        if (m == null) {
            this.latitude = latitude
            this.longitude = longitude
            this.zoom = clamped
            return
        }
        val update = CameraUpdateFactory.newLatLngZoom(LatLng(latitude.coerceIn(-MAX_LATITUDE, MAX_LATITUDE), longitude), clamped)
        if (durationMs > 0) m.animateCamera(update, durationMs) else m.moveCamera(update)
    }

    fun zoomBy(delta: Double) {
        map?.animateCamera(CameraUpdateFactory.zoomBy(delta), ZOOM_MS)
    }

    /**
     * The center and zoom that show every one of [points] clear of [padding] (pixels: left, top,
     * right, bottom), no closer than [maxZoom]; null before the map is ready.
     */
    fun cameraFor(points: List<LatLng>, padding: IntArray, maxZoom: Double): Pair<LatLng, Double>? {
        val m = map ?: return null
        val first = points.firstOrNull() ?: return null
        if (points.all { it.latitude == first.latitude && it.longitude == first.longitude }) return first to maxZoom
        val camera = m.getCameraForLatLngBounds(LatLngBounds.Builder().includes(points).build(), padding) ?: return null
        val target = camera.target ?: return null
        return target to min(camera.zoom, maxZoom)
    }

    /** Where a place is on the map's view, in pixels; null before the map is ready. */
    fun screenPoint(latitude: Double, longitude: Double): Offset? {
        val m = map ?: return null
        val point = m.projection.toScreenLocation(LatLng(latitude, longitude))
        return Offset(point.x, point.y)
    }

    /** What the view shows, [margin] pixels beyond each edge; null before the map is ready. */
    fun area(margin: Float): MapArea? {
        val m = map ?: return null
        if (size == IntSize.Zero) return null
        val topLeft = m.projection.fromScreenLocation(PointF(-margin, -margin))
        val bottomRight = m.projection.fromScreenLocation(PointF(size.width + margin, size.height + margin))
        return MapArea(topLeft.latitude, bottomRight.latitude, topLeft.longitude, bottomRight.longitude)
    }

    internal fun attach(m: MapLibreMap) {
        m.setMinZoomPreference(MIN_ZOOM)
        m.setMaxZoomPreference(MAX_ZOOM)
        m.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(latitude.coerceIn(-MAX_LATITUDE, MAX_LATITUDE), longitude), zoom))
        m.addOnCameraMoveListener { follow(m) }
        m.addOnCameraIdleListener { follow(m) }
        map = m
        follow(m)
    }

    internal fun detach() {
        map = null
    }

    private fun follow(m: MapLibreMap) {
        val camera = m.cameraPosition
        camera.target?.let {
            latitude = it.latitude
            longitude = it.longitude
        }
        zoom = camera.zoom
        moves++
    }

    companion object {
        const val MIN_ZOOM = 1.0
        const val MAX_ZOOM = 19.0
        private const val MAX_LATITUDE = 85.0
        private const val ZOOM_MS = 250

        /** The whole world, before there's anything to show. */
        fun world() = VectorMapState(25.0, 15.0, MIN_ZOOM)

        val Saver = listSaver<VectorMapState, Double>(
            save = { listOf(it.latitude, it.longitude, it.zoom) },
            restore = { VectorMapState(it[0], it[1], it[2]) },
        )
    }
}

/**
 * A map (SPEC.md D-42): MapLibre drawing OpenFreeMap's vector tiles with the bundled Liberty style,
 * or on [dark], the Dark style lifted toward the app's surface color; labels in the app's language.
 * [interactive] false makes it a still picture; [onTap] gets taps on the map itself. It draws in a
 * TextureView, so it fades, slides and clips with the rest of the UI. Overlays go in
 * the same Box, at [VectorMapState.screenPoint] positions, with `absoluteOffset` (they mustn't mirror
 * in Hebrew).
 */
@Composable
fun VectorMap(
    state: VectorMapState,
    dark: Boolean,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    onTap: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    // The dark map sits on the app's surface; in a light app (Map theme: Dark), on the same tint's dark tone.
    val surface = (if (colors.surface.luminance() > 0.5f) colors.inverseSurface else colors.surfaceContainer).toArgb()
    val loading = colors.surfaceContainerHighest.toArgb()
    val hebrew = LocalConfiguration.current.locales[0].language.let { it == "iw" || it == "he" }
    val currentOnTap by rememberUpdatedState(onTap)
    val mapView = remember {
        MapLibre.getInstance(context.applicationContext)
        val options = MapLibreMapOptions.createFromAttributes(context).textureMode(true).foregroundLoadColor(loading)
        MapView(context, options).apply { onCreate(null) }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        var started = false
        var resumed = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    mapView.onStart()
                    started = true
                }
                Lifecycle.Event.ON_RESUME -> {
                    mapView.onResume()
                    resumed = true
                }
                Lifecycle.Event.ON_PAUSE -> {
                    mapView.onPause()
                    resumed = false
                }
                Lifecycle.Event.ON_STOP -> {
                    mapView.onStop()
                    started = false
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (resumed) mapView.onPause()
            if (started) mapView.onStop()
            mapView.onDestroy()
        }
    }

    DisposableEffect(mapView) {
        mapView.addOnDidFailLoadingMapListener { state.offline = true }
        mapView.addOnDidFinishLoadingStyleListener { state.offline = false }
        mapView.getMapAsync { map ->
            map.uiSettings.apply {
                setRotateGesturesEnabled(false)
                setTiltGesturesEnabled(false)
                setCompassEnabled(false)
                setLogoEnabled(false)
                setAttributionEnabled(false)
                if (!interactive) {
                    setScrollGesturesEnabled(false)
                    setZoomGesturesEnabled(false)
                    setDoubleTapGesturesEnabled(false)
                    setQuickZoomGesturesEnabled(false)
                }
            }
            map.addOnMapClickListener {
                currentOnTap?.invoke()
                false
            }
            state.attach(map)
        }
        onDispose { state.detach() }
    }

    val map = state.map
    LaunchedEffect(map, dark, surface, hebrew) {
        if (map == null) return@LaunchedEffect
        val style = withContext(Dispatchers.Default) {
            MapStyles.prepare(readAsset(context, if (dark) MapStyles.DARK_ASSET else MapStyles.LIGHT_ASSET), hebrew, if (dark) surface else null)
        }
        map.setStyle(Style.Builder().fromJson(style))
    }

    AndroidView(factory = { mapView }, modifier = modifier.onSizeChanged { state.size = it })
}

private fun readAsset(context: Context, name: String): String =
    context.assets.open(name).bufferedReader(Charsets.UTF_8).use { it.readText() }

/**
 * The map's credit, which OpenStreetMap's and OpenMapTiles' licenses ask to show on it; it opens
 * OpenStreetMap's copyright page. With [offline], it also says the map needs a connection.
 */
@Composable
fun MapAttribution(offline: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Text(
            text = stringResource(R.string.place_attribution),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                .clickable { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(OSM_COPYRIGHT_URL))) } }
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
        if (offline) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.place_offline),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

/** A round 48 dp button over a map. */
@Composable
fun MapButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = Modifier.size(48.dp),
        content = content,
    )
}

private const val OSM_COPYRIGHT_URL = "https://www.openstreetmap.org/copyright"
