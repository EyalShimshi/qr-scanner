package io.github.eyalshimshi.qrscanner.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.PointF
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.map.MapLoad
import io.github.eyalshimshi.qrscanner.map.MapNetwork
import io.github.eyalshimshi.qrscanner.map.MapStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.tile.TileOperation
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

    /** Tiles are still coming, or holes are being filled, after the map first showed. */
    var loading by mutableStateOf(false)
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
 * TextureView, so it fades, slides and clips with the rest of the UI. Overlays go in the same Box, at
 * [VectorMapState.screenPoint] positions, with `AbsoluteAlignment.TopLeft` and `absoluteOffset` (they
 * mustn't mirror in Hebrew).
 *
 * Until its streets have come in (at most [VEIL_MAX_MS]), a veil in the map's own ground color hides the
 * empty map and its tiles arriving one by one. Tiles that failed anyway are asked for again: the style
 * is set again with its sources named anew ([MapLoad], [MapStyles.renamed]).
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
    val look = mapLook(dark)
    var ground by remember { mutableStateOf(MapStyleCache.cached(look)?.background?.let { Color(it) } ?: look.guess) }
    val currentOnTap by rememberUpdatedState(onTap)
    val load = remember { MapLoad() }
    val run = remember { MapRun(SystemClock.elapsedRealtime()) }
    var shown by remember { mutableStateOf(false) }

    // Lifts the veil, and times it for Settings → Performance.
    fun show(now: Long) {
        if (shown) return
        shown = true
        MapStats.shown(now - run.createdAt)
    }
    var generation by remember { mutableIntStateOf(0) }
    val mapView = remember {
        MapNetwork.install(context)
        val options = MapLibreMapOptions.createFromAttributes(context).textureMode(true).foregroundLoadColor(ground.toArgb())
        MapView(context, options).apply { onCreate(null) }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        var resumed = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    mapView.onStart()
                    run.started = true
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
                    run.started = false
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (resumed) mapView.onPause()
            if (run.started) mapView.onStop()
            run.started = false
            mapView.onDestroy()
        }
    }

    DisposableEffect(mapView) {
        mapView.addOnDidFailLoadingMapListener {
            state.offline = true
            load.styleFailed()
        }
        mapView.addOnDidFinishLoadingStyleListener { state.offline = false }
        mapView.addOnTileActionListener { operation, x, y, z, wrap, overscaledZ, source ->
            val news = when (operation) {
                TileOperation.RequestedFromNetwork -> MapLoad.News.ASKED
                TileOperation.LoadFromNetwork, TileOperation.LoadFromCache -> MapLoad.News.CAME
                TileOperation.Error -> MapLoad.News.FAILED
                TileOperation.Cancelled -> MapLoad.News.CANCELLED
                else -> null
            }
            if (news != null) load.tile(news, MapLoad.id(source.orEmpty(), x, y, z, wrap, overscaledZ), SystemClock.elapsedRealtime())
            if (news == MapLoad.News.CAME) state.offline = false
        }
        mapView.addOnDidFinishRenderingMapListener { fully ->
            // MapLibre can call an empty map fully drawn before it has asked for a single tile.
            if (fully && load.loaded > 0) {
                load.drawn()
                val now = SystemClock.elapsedRealtime()
                show(now)
                if (load.whole(now)) run.reportWhole(now, load.loaded)
            }
        }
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
    LaunchedEffect(map, look, generation) {
        if (map == null) return@LaunchedEffect
        val prepared = MapStyleCache.get(context, look)
        prepared.background?.let { ground = Color(it) }
        val json = if (generation == 0) prepared.json else withContext(Dispatchers.Default) { MapStyles.renamed(prepared.json, generation) }
        load.start()
        run.styledAt = SystemClock.elapsedRealtime()
        map.setStyle(Style.Builder().fromJson(json))
    }

    // Watches the tiles: lifts the veil at the latest after VEIL_MAX_MS, shows that tiles are still
    // coming, and loads the map again while it has holes (2, 4, 8 s apart, then every 15 s).
    LaunchedEffect(map) {
        if (map == null) return@LaunchedEffect
        var streak = 0
        var waiting = 0
        while (true) {
            delay(WATCH_MS)
            val now = SystemClock.elapsedRealtime()
            if (!shown && now - run.createdAt >= VEIL_MAX_MS) show(now)
            val whole = load.whole(now)
            waiting = if (whole) 0 else waiting + 1
            state.loading = shown && waiting >= 2 && !state.offline
            if (whole) {
                streak = 0
                // Complete once it's drawn too, not only when its tiles are in.
                if (shown) run.reportWhole(now, load.loaded)
            } else if (run.started && load.broken(now) && now - run.styledAt >= MapLoad.pause(streak)) {
                streak++
                MapStats.reloaded(load.holes)
                generation++
            }
        }
    }

    val veil by animateFloatAsState(if (shown) 0f else 1f, animationSpec = tween(VEIL_FADE_MS), label = "map veil")
    var spinner by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SPINNER_AFTER_MS)
        spinner = true
    }

    Box(modifier.onSizeChanged { state.size = it }) {
        AndroidView(factory = { mapView }, modifier = Modifier.matchParentSize())
        if (veil > 0f) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = veil }
                    .background(ground),
            ) {
                if (spinner) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 3.dp,
                    )
                }
            }
        }
    }
}

/** The longest the veil waits for the streets; then the map shows as it is. */
private const val VEIL_MAX_MS = 3_000L
private const val VEIL_FADE_MS = 180
private const val SPINNER_AFTER_MS = 400L
private const val WATCH_MS = 1_000L

/** A map's own bookkeeping, outside Compose's state. */
private class MapRun(val createdAt: Long) {
    /** The map's screen is seen (its lifecycle is started): only then is it loaded again. */
    var started = false
    var styledAt = 0L
    private var reported = false

    fun reportWhole(now: Long, tiles: Int) {
        if (reported) return
        reported = true
        MapStats.whole(now - createdAt, tiles)
    }
}

/** What a map looks like: its style, its labels' language, and the dark map's surface color. */
private data class MapLook(val dark: Boolean, val hebrew: Boolean, val surface: Int) {
    /** The map's ground before its style is prepared: the dark map's is close to its surface, the light map's is Liberty's. */
    val guess: Color get() = if (dark) Color(surface) else Color(LIBERTY_GROUND)
}

private const val LIBERTY_GROUND = 0xFFF8F4F0

@Composable
private fun mapLook(dark: Boolean): MapLook {
    val colors = MaterialTheme.colorScheme
    // The dark map sits on the app's surface; in a light app (Map theme: Dark), on the same tint's dark tone.
    val surface = (if (colors.surface.luminance() > 0.5f) colors.inverseSurface else colors.surfaceContainer).toArgb()
    val hebrew = LocalConfiguration.current.locales[0].language.let { it == "iw" || it == "he" }
    return MapLook(dark, hebrew, if (dark) surface else 0)
}

/** Prepared styles, kept while the app runs: preparing one reads and rewrites about 150 KB of JSON. */
private object MapStyleCache {
    class Prepared(val json: String, val background: Int?)

    private const val MAX = 4
    private val mutex = Mutex()
    private val prepared = HashMap<MapLook, Prepared>()

    fun cached(look: MapLook): Prepared? = synchronized(prepared) { prepared[look] }

    suspend fun get(context: Context, look: MapLook): Prepared = mutex.withLock {
        cached(look) ?: withContext(Dispatchers.Default) {
            val asset = readAsset(context, if (look.dark) MapStyles.DARK_ASSET else MapStyles.LIGHT_ASSET)
            val json = MapStyles.prepare(asset, look.hebrew, if (look.dark) look.surface else null)
            Prepared(json, MapStyles.background(json))
        }.also {
            synchronized(prepared) {
                if (prepared.size >= MAX) prepared.clear()
                prepared[look] = it
            }
        }
    }
}

private fun readAsset(context: Context, name: String): String =
    context.assets.open(name).bufferedReader(Charsets.UTF_8).use { it.readText() }

/**
 * Gets the maps ready before one opens (SPEC.md D-42): MapLibre set up and the style prepared, so a map
 * starts drawing at once. Nothing goes online.
 */
@Composable
fun WarmMap(dark: Boolean) {
    val context = LocalContext.current
    val look = mapLook(dark)
    LaunchedEffect(look) {
        MapNetwork.install(context)
        MapStyleCache.get(context, look)
    }
}

/**
 * The last map's timings, for Settings → Performance (SPEC-01 F-44): from opening it until it showed,
 * and until its tiles were all in; and how often maps were loaded again to fill holes.
 */
object MapStats {
    var shownMs by mutableStateOf<Long?>(null)
        private set
    var wholeMs by mutableStateOf<Long?>(null)
        private set
    var tiles by mutableIntStateOf(0)
        private set
    var reloads by mutableIntStateOf(0)
        private set

    internal fun shown(ms: Long) {
        shownMs = ms
        Log.i(MAP_LOG, "Map shown after $ms ms")
    }

    internal fun whole(ms: Long, tiles: Int) {
        wholeMs = ms
        this.tiles = tiles
        Log.i(MAP_LOG, "Map whole after $ms ms, $tiles tiles")
    }

    internal fun reloaded(holes: Int) {
        reloads++
        Log.i(MAP_LOG, "Loading the map again for $holes missing tiles")
    }
}

private const val MAP_LOG = "QrScannerMap"

/**
 * The map's credit, which OpenStreetMap's and OpenMapTiles' licenses ask to show on it; it opens
 * OpenStreetMap's copyright page. With [offline], it also says the map needs a connection; with
 * [loading], a small spinner says tiles are still coming.
 */
@Composable
fun MapAttribution(offline: Boolean, modifier: Modifier = Modifier, loading: Boolean = false) {
    val context = LocalContext.current
    val loadingLabel = stringResource(R.string.place_loading)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Text(
            text = stringResource(R.string.place_attribution),
            // Left to right in Hebrew too, so each © stays before its name.
            style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr),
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
        } else if (loading) {
            Spacer(Modifier.width(8.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                    .semantics { contentDescription = loadingLabel },
            ) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp)
            }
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
