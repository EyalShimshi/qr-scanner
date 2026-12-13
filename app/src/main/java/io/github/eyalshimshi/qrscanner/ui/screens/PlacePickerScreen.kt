package io.github.eyalshimshi.qrscanner.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.actions.DeviceLocation
import io.github.eyalshimshi.qrscanner.actions.FoundPlace
import io.github.eyalshimshi.qrscanner.actions.Places
import io.github.eyalshimshi.qrscanner.actions.hasPermission
import io.github.eyalshimshi.qrscanner.create.PickedPlace
import io.github.eyalshimshi.qrscanner.data.AppSettings
import io.github.eyalshimshi.qrscanner.map.MapState
import io.github.eyalshimshi.qrscanner.map.TileMath
import io.github.eyalshimshi.qrscanner.ui.MainViewModel
import io.github.eyalshimshi.qrscanner.ui.PlacePickerRoute
import io.github.eyalshimshi.qrscanner.ui.UiMessage
import io.github.eyalshimshi.qrscanner.ui.components.AppIcons
import io.github.eyalshimshi.qrscanner.ui.components.OsmMap
import io.github.eyalshimshi.qrscanner.ui.components.isolate
import io.github.eyalshimshi.qrscanner.ui.theme.isDarkTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.max

/** How close the map comes for a place: streets and house numbers. */
private const val PLACE_ZOOM = 17.0

/**
 * Choosing a place on a map for Create → Place (SPEC.md D-31): the map moves under a pin, a search
 * finds places by name, and *My location* jumps to the phone's location. *Use this place* gives the
 * pin's coordinates (and the place's name, when known) to the editor.
 */
@Composable
fun PlacePickerScreen(viewModel: MainViewModel, route: PlacePickerRoute, settings: AppSettings, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val repository = viewModel.settingsRepository
    val tiles = viewModel.tiles
    val start = remember(route) { startPoint(route) }
    // Nothing to start from: the first time, the map opens where the phone is (if location is allowed).
    var firstOpen by rememberSaveable { mutableStateOf(start == null && repository.lastMapView() == null) }
    val state = rememberSaveable(saver = MapState.Saver) {
        val last = repository.lastMapView()
        when {
            start != null -> MapState(TileMath.x(start.second), TileMath.y(start.first), PLACE_ZOOM)
            last != null -> MapState(TileMath.x(last.second), TileMath.y(last.first), last.third)
            else -> MapState.world()
        }
    }
    val searchable = remember { Places.available() }
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<FoundPlace>?>(null) }
    var searchFailed by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var placeName by remember { mutableStateOf<String?>(null) }
    // The map position a search result's name belongs to; moving the map names the new place.
    var namedAt by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var locating by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { repository.setLastMapView(state.latitude, state.longitude, state.zoom) }
    }

    // The first time, the map starts where the phone is, if location is already allowed.
    LaunchedEffect(Unit) {
        val allowed = context.hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) || context.hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (firstOpen && allowed) {
            DeviceLocation.lastKnown(context)?.let { state.moveTo(it.latitude, it.longitude, PLACE_ZOOM) }
        }
        firstOpen = false
    }

    // Names the place under the pin once the map has stopped for a moment.
    if (searchable) {
        LaunchedEffect(state) {
            snapshotFlow { state.centerX to state.centerY }.collectLatest { center ->
                if (center == namedAt) return@collectLatest
                placeName = null
                delay(NAME_DELAY_MS)
                placeName = Places.nameAt(context, state.latitude, state.longitude)
            }
        }
    }

    fun locate() {
        if (!DeviceLocation.isEnabled(context)) {
            viewModel.showMessage(
                UiMessage(R.string.message_location_off, action = R.string.action_turn_on, onAction = {
                    context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                }),
            )
            return
        }
        locating = true
        scope.launch {
            val known = DeviceLocation.lastKnown(context)
            if (known != null) state.moveTo(known.latitude, known.longitude, max(state.zoom, PLACE_ZOOM))
            val current = DeviceLocation.current(context)
            locating = false
            when {
                current != null -> state.moveTo(current.latitude, current.longitude, max(state.zoom, PLACE_ZOOM))
                known == null -> viewModel.showMessage(UiMessage(R.string.message_location_unavailable))
            }
        }
    }

    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { it }) {
            locate()
        } else {
            viewModel.showMessage(
                UiMessage(R.string.message_location_denied, action = R.string.action_open_settings, onAction = {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                }),
            )
        }
    }

    fun search() {
        val text = query.trim()
        if (text.isEmpty()) return
        focus.clearFocus()
        searching = true
        scope.launch {
            val found = Places.search(context, text)
            searching = false
            searchFailed = found == null
            results = found.orEmpty()
        }
    }

    Box(Modifier.fillMaxSize()) {
        OsmMap(
            state = state,
            tiles = tiles,
            dark = isDarkTheme(settings),
            background = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = context.getString(R.string.cd_map) },
        )
        // The pin's tip marks the map's center.
        Icon(
            imageVector = AppIcons.Place,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (-20).dp)
                .size(48.dp),
        )
        Box(
            Modifier
                .align(Alignment.Center)
                .size(6.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MapButton(onClick = onBack) {
                    Icon(AppIcons.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                }
                if (searchable) {
                    Spacer(Modifier.width(8.dp))
                    PlaceSearchField(
                        query = query,
                        onQueryChange = { query = it },
                        onSearch = ::search,
                        searching = searching,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            results?.let { found ->
                Spacer(Modifier.height(8.dp))
                SearchResults(
                    results = found,
                    failed = searchFailed,
                    onPick = { place ->
                        state.moveTo(place.latitude, place.longitude, PLACE_ZOOM)
                        placeName = place.name
                        namedAt = state.centerX to state.centerY
                        results = null
                    },
                    onClose = { results = null },
                )
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(end = 12.dp),
        ) {
            MapButton(onClick = { state.transform(0f, 0f, 0f, 0f, 2f) }) {
                Icon(AppIcons.Add, contentDescription = stringResource(R.string.cd_zoom_in))
            }
            MapButton(onClick = { state.transform(0f, 0f, 0f, 0f, 0.5f) }) {
                Icon(AppIcons.Remove, contentDescription = stringResource(R.string.cd_zoom_out))
            }
            MapButton(
                onClick = {
                    val allowed = context.hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) ||
                        context.hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                    if (allowed) {
                        locate()
                    } else {
                        locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    }
                },
            ) {
                if (locating) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(AppIcons.MyLocation, contentDescription = stringResource(R.string.cd_my_location))
                }
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 6.dp)) {
                // OpenStreetMap's license asks for this credit, visible on the map.
                Text(
                    text = stringResource(R.string.place_attribution),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                        .clickable {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(OSM_COPYRIGHT_URL)))
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
                if (tiles.offline) {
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
            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                ) {
                    Text(
                        text = placeName ?: stringResource(R.string.place_pin_hint),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = isolate(PickedPlace.format(state.latitude) + ", " + PickedPlace.format(state.longitude)),
                        style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            viewModel.pickPlace(PickedPlace(state.latitude, state.longitude, placeName))
                            onBack()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp),
                    ) {
                        Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.place_use), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun MapButton(onClick: () -> Unit, content: @Composable () -> Unit) {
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

@Composable
private fun PlaceSearchField(query: String, onQueryChange: (String) -> Unit, onSearch: () -> Unit, searching: Boolean, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 4.dp)) {
            Icon(AppIcons.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                val hint = stringResource(R.string.place_search_hint)
                if (query.isEmpty()) {
                    // The field below carries the hint for screen readers.
                    Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.clearAndSetSemantics { })
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface, textDirection = TextDirection.Content),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = hint },
                )
            }
            when {
                searching -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
                query.isNotEmpty() -> IconButton(onClick = { onQueryChange("") }) {
                    Icon(AppIcons.Close, contentDescription = stringResource(R.string.cd_clear_search))
                }
                else -> Spacer(Modifier.width(12.dp))
            }
        }
    }
}

@Composable
private fun SearchResults(results: List<FoundPlace>, failed: Boolean, onPick: (FoundPlace) -> Unit, onClose: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth(),
    ) {
        Column(Modifier.padding(vertical = 4.dp)) {
            if (failed || results.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 4.dp)) {
                    Text(
                        text = stringResource(if (failed) R.string.place_search_failed else R.string.place_no_results),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onClose) {
                        Icon(AppIcons.Close, contentDescription = stringResource(R.string.cd_close_results))
                    }
                }
            } else {
                results.forEachIndexed { index, place ->
                    if (index > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(place) }
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Icon(AppIcons.Place, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(place.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            place.detail?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The editor's coordinates (latitude, longitude), when it has valid ones. */
private fun startPoint(route: PlacePickerRoute): Pair<Double, Double>? {
    val latitude = route.latitude.trim().replace(',', '.').toDoubleOrNull() ?: return null
    val longitude = route.longitude.trim().replace(',', '.').toDoubleOrNull() ?: return null
    return if (latitude in -90.0..90.0 && longitude in -180.0..180.0) latitude to longitude else null
}

private const val NAME_DELAY_MS = 600L
private const val OSM_COPYRIGHT_URL = "https://www.openstreetmap.org/copyright"
