@file:OptIn(ExperimentalFoundationApi::class)

package io.github.eyalshimshi.qrscanner.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.actions.ContentAction
import io.github.eyalshimshi.qrscanner.actions.Sharing
import io.github.eyalshimshi.qrscanner.content.ContentKind
import io.github.eyalshimshi.qrscanner.content.Csv
import io.github.eyalshimshi.qrscanner.data.AppSettings
import io.github.eyalshimshi.qrscanner.data.ScanSource
import io.github.eyalshimshi.qrscanner.ui.HistoryItem
import io.github.eyalshimshi.qrscanner.ui.LocalBottomBarPadding
import io.github.eyalshimshi.qrscanner.ui.MainViewModel
import io.github.eyalshimshi.qrscanner.ui.UiMessage
import io.github.eyalshimshi.qrscanner.ui.components.AppIcons
import io.github.eyalshimshi.qrscanner.ui.components.Presenter
import io.github.eyalshimshi.qrscanner.ui.components.TypeIcon
import io.github.eyalshimshi.qrscanner.ui.components.WarmMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import io.github.eyalshimshi.qrscanner.ui.theme.isMapDark

/** History filters (SPEC-01 F-21). */
enum class HistoryFilter(@StringRes val label: Int) {
    STARRED(R.string.filter_starred),
    LINKS(R.string.filter_links),
    WIFI(R.string.filter_wifi),
    CONTACTS(R.string.filter_contacts),
    PRODUCTS(R.string.filter_products),
    PAYMENTS(R.string.filter_payments),
    TEXT(R.string.filter_text),
    CREATED(R.string.filter_created),
    ;

    fun matches(item: HistoryItem): Boolean {
        val kind = item.content.kind
        return when (this) {
            STARRED -> item.record.starred
            LINKS -> kind == ContentKind.URL || kind == ContentKind.APP || kind == ContentKind.OTHER_LINK
            WIFI -> kind == ContentKind.WIFI || kind == ContentKind.WIFI_DEVICE
            CONTACTS -> kind == ContentKind.CONTACT || kind == ContentKind.PHONE || kind == ContentKind.EMAIL || kind == ContentKind.SMS
            PRODUCTS -> kind == ContentKind.PRODUCT || kind == ContentKind.GS1
            PAYMENTS -> kind == ContentKind.PAYMENT || kind == ContentKind.CRYPTO
            TEXT -> kind == ContentKind.TEXT
            CREATED -> item.record.source == ScanSource.CREATED
        }
    }
}

private sealed interface HistoryEntry {
    val key: String

    class Header(val label: String) : HistoryEntry {
        override val key get() = "header-$label"
    }

    class Item(val item: HistoryItem) : HistoryEntry {
        override val key get() = "item-${item.record.id}"
    }
}

@Composable
fun HistoryScreen(
    viewModel: MainViewModel,
    settings: AppSettings,
    onOpenDetail: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onScan: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items by viewModel.historyItems.collectAsStateWithLifecycle()
    val loaded by viewModel.historyLoaded.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var filterName by rememberSaveable { mutableStateOf<String?>(null) }
    val filter = HistoryFilter.entries.firstOrNull { it.name == filterName }
    var menuOpen by remember { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    // History as a list or on a map (SPEC.md D-39); a scan's details can ask for the map.
    var showMap by rememberSaveable { mutableStateOf(false) }
    val mapFocus by viewModel.mapFocus.collectAsStateWithLifecycle()
    LaunchedEffect(mapFocus) { if (mapFocus != null) showMap = true }
    // With places to show, the map's style is prepared ahead, so the map draws at once (SPEC.md D-42).
    val anyPlace = remember(items) { items.any { it.record.place != null } }
    if (anyPlace) WarmMap(dark = isMapDark(settings))
    val placesPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) {
            viewModel.settingsRepository.setScanPlaces(true)
        } else {
            viewModel.showMessage(UiMessage(R.string.message_places_denied))
        }
    }
    val turnOnPlaces: () -> Unit = {
        if (viewModel.places.allowed()) {
            viewModel.settingsRepository.setScanPlaces(true)
        } else {
            placesPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    val filtered = remember(items, query, filter) {
        val q = query.trim()
        items.filter { item ->
            (filter == null || filter.matches(item)) &&
                (q.isEmpty() || item.record.text.contains(q, ignoreCase = true) || item.record.barcodeFormat.displayName.contains(q, ignoreCase = true))
        }
    }
    val today = remember { LocalDate.now() }
    val entries = remember(filtered, locale) {
        val zone = ZoneId.systemDefault()
        val dateFormat = DateFormat.getDateInstance(DateFormat.FULL, locale)
        val result = ArrayList<HistoryEntry>()
        var lastDay: LocalDate? = null
        for (item in filtered) {
            val day = Instant.ofEpochMilli(item.record.time).atZone(zone).toLocalDate()
            if (day != lastDay) {
                val label = when (day) {
                    today -> context.getString(R.string.history_today)
                    today.minusDays(1) -> context.getString(R.string.history_yesterday)
                    else -> dateFormat.format(Date(item.record.time))
                }
                result.add(HistoryEntry.Header(label))
                lastDay = day
            }
            result.add(HistoryEntry.Item(item))
        }
        result
    }
    val timeFormat = remember(locale) { DateFormat.getTimeInstance(DateFormat.SHORT, locale) }
    val bottomPadding = LocalBottomBarPadding.current
    val density = LocalDensity.current
    // On a map (SPEC.md D-39, D-42), History's map fills the screen and the search floats over it.
    val mapItems = remember(filtered, showMap) { if (showMap) filtered.filter { it.record.place != null } else emptyList() }
    val fullMap = loaded && mapItems.isNotEmpty()
    var screenTop by remember { mutableFloatStateOf(0f) }
    var headerBottom by remember { mutableFloatStateOf(0f) }
    val headerHeight = with(density) { (headerBottom - screenTop).coerceAtLeast(0f).toDp() }
    val floating = if (fullMap) Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape) else Modifier

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { screenTop = it.positionInWindow().y },
    ) {
    if (fullMap) {
        HistoryMap(
            items = mapItems,
            dark = isMapDark(settings),
            fitKey = query.trim() + "|" + filterName.orEmpty(),
            focusId = mapFocus,
            onFocusConsumed = viewModel::consumeMapFocus,
            onOpenDetail = onOpenDetail,
            onStar = { id, starred -> viewModel.setStarred(id, starred) },
            contentPadding = PaddingValues(top = headerHeight, bottom = bottomPadding),
            modifier = Modifier.fillMaxSize(),
        )
        // A soft fade behind the status bar and the search, so they read over any map.
        Box(
            Modifier
                .fillMaxWidth()
                .height(headerHeight + 24.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f), MaterialTheme.colorScheme.surface.copy(alpha = 0f)),
                    ),
                ),
        )
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Column(Modifier.onGloballyPositioned { headerBottom = it.positionInWindow().y + it.size.height }) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        ) {
            SearchPill(query = query, onQueryChange = { query = it }, modifier = Modifier.weight(1f))
            IconButton(onClick = { showMap = !showMap }, modifier = floating) {
                Icon(
                    imageVector = if (showMap) AppIcons.ListAlt else AppIcons.Map,
                    contentDescription = stringResource(if (showMap) R.string.history_show_list else R.string.history_show_map),
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = floating) {
                    Icon(AppIcons.MoreVert, contentDescription = stringResource(R.string.cd_more))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_export_csv)) },
                        leadingIcon = { Icon(AppIcons.Download, contentDescription = null) },
                        enabled = filtered.isNotEmpty(),
                        onClick = {
                            menuOpen = false
                            val export = filtered
                            scope.launch {
                                val file = withContext(Dispatchers.IO) {
                                    try {
                                        Sharing.writeText(context, csvOf(context, export), CSV_NAME)
                                    } catch (e: IOException) {
                                        null
                                    }
                                }
                                if (file != null) Sharing.shareFile(context, file, "text/csv")
                            }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_clear_history)) },
                        leadingIcon = { Icon(AppIcons.Delete, contentDescription = null) },
                        enabled = items.isNotEmpty(),
                        onClick = {
                            menuOpen = false
                            viewModel.clearHistory()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.cd_settings)) },
                        leadingIcon = { Icon(AppIcons.Settings, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onOpenSettings()
                        },
                    )
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            HistoryFilter.entries.forEach { option ->
                FilterChip(
                    selected = option == filter,
                    onClick = { filterName = if (option == filter) null else option.name },
                    label = { Text(stringResource(option.label)) },
                    colors = if (fullMap) FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) else FilterChipDefaults.filterChipColors(),
                    leadingIcon = if (option == HistoryFilter.STARRED) {
                        { Icon(AppIcons.Star, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else {
                        null
                    },
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        }

        when {
            !loaded -> Unit
            items.isEmpty() -> EmptyCard(
                title = stringResource(if (settings.saveHistory) R.string.history_empty_title else R.string.history_off_title),
                body = stringResource(if (settings.saveHistory) R.string.history_empty_body else R.string.history_off_body),
                action = stringResource(if (settings.saveHistory) R.string.action_scan_code else R.string.action_turn_on),
                onAction = if (settings.saveHistory) onScan else { { viewModel.settingsRepository.setSaveHistory(true) } },
            )
            showMap -> {
                when {
                    fullMap -> Unit
                    !settings.scanPlaces -> EmptyCard(
                        title = stringResource(R.string.history_map_off_title),
                        body = stringResource(R.string.history_map_off_body),
                        action = stringResource(R.string.action_turn_on),
                        onAction = turnOnPlaces,
                    )
                    items.any { it.record.place != null } -> EmptyCard(
                        title = stringResource(R.string.history_no_matches_title),
                        body = stringResource(R.string.history_map_no_matches),
                        action = stringResource(R.string.action_show_all),
                        onAction = {
                            query = ""
                            filterName = null
                        },
                    )
                    else -> EmptyCard(
                        title = stringResource(R.string.history_map_empty_title),
                        body = stringResource(R.string.history_map_empty_body),
                        action = stringResource(R.string.action_scan_code),
                        onAction = onScan,
                    )
                }
            }
            filtered.isEmpty() -> EmptyCard(
                title = stringResource(R.string.history_no_matches_title),
                body = if (query.isNotBlank()) stringResource(R.string.history_no_matches_query, query.trim()) else stringResource(R.string.history_no_matches_filter),
                action = stringResource(R.string.action_show_all),
                onAction = {
                    query = ""
                    filterName = null
                },
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(bottom = bottomPadding + 16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (!settings.saveHistory) {
                    item(key = "off-banner") {
                        HistoryOffBanner(onTurnOn = { viewModel.settingsRepository.setSaveHistory(true) })
                    }
                }
                items(entries, key = { it.key }, contentType = { if (it is HistoryEntry.Header) 0 else 1 }) { entry ->
                    when (entry) {
                        is HistoryEntry.Header -> Text(
                            text = entry.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
                        )
                        is HistoryEntry.Item -> HistoryRow(
                            item = entry.item,
                            time = timeFormat.format(Date(entry.item.record.time)),
                            onClick = { onOpenDetail(entry.item.record.id) },
                            onStar = { viewModel.setStarred(entry.item.record.id, !entry.item.record.starred) },
                            onCopy = { runAction(context, viewModel, ContentAction.Copy(entry.item.record.text)) },
                            onShare = { runAction(context, viewModel, ContentAction.Share(entry.item.record.text)) },
                            onDelete = { viewModel.delete(entry.item.record.id) },
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun SearchPill(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.heightIn(min = 56.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 4.dp)) {
            Icon(AppIcons.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                val hint = stringResource(R.string.history_search)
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = hint },
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(AppIcons.Close, contentDescription = stringResource(R.string.cd_clear_search))
                }
            } else {
                Spacer(Modifier.width(12.dp))
            }
        }
    }
}

@Composable
private fun HistoryRow(
    item: HistoryItem,
    time: String,
    onClick: () -> Unit,
    onStar: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val presentation = remember(item.record.id, item.record.text, item.content) { Presenter.present(context, item.content, item.record.text) }
    val typeLabel = stringResource(presentation.typeLabel)
    val created = item.record.source == ScanSource.CREATED
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        ListItem(
            headlineContent = {
                Text(
                    text = presentation.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        textDirection = if (presentation.titleLtr) TextDirection.Ltr else TextDirection.Content,
                    ),
                )
            },
            supportingContent = {
                val parts = listOfNotNull(typeLabel, if (created) stringResource(R.string.history_created) else null, time)
                Text(parts.joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            leadingContent = { TypeIcon(presentation.icon) },
            trailingContent = { StarButton(starred = item.record.starred, onToggle = onStar) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = { menuOpen = true }),
        )
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_copy)) },
                leadingIcon = { Icon(AppIcons.ContentCopy, contentDescription = null) },
                onClick = {
                    menuOpen = false
                    onCopy()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_share)) },
                leadingIcon = { Icon(AppIcons.Share, contentDescription = null) },
                onClick = {
                    menuOpen = false
                    onShare()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_delete)) },
                leadingIcon = { Icon(AppIcons.Delete, contentDescription = null) },
                onClick = {
                    menuOpen = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun HistoryOffBanner(onTurnOn: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)) {
            Text(stringResource(R.string.history_off_banner), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onTurnOn) { Text(stringResource(R.string.action_turn_on)) }
        }
    }
}

/** An invitation card for an empty list: what goes here, and the button that fills it (DESIGN-PHILOSOPHY §6). */
@Composable
fun EmptyCard(title: String, body: String, action: String?, onAction: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Column(Modifier.padding(24.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text(body, style = MaterialTheme.typography.bodyMedium)
                if (action != null) {
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onAction) { Text(action) }
                }
            }
        }
    }
}

private const val CSV_NAME = "qr-scanner-history.csv"

/** The entries as CSV: time, format, type, title, text, and where camera scans happened (SPEC-04 §5). */
private fun csvOf(context: android.content.Context, items: List<HistoryItem>): String {
    val zone = ZoneId.systemDefault()
    val time = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    val lines = ArrayList<String>(items.size + 1)
    lines.add(Csv.row(listOf("time", "format", "type", "title", "text", "latitude", "longitude")))
    for (item in items) {
        val presentation = Presenter.present(context, item.content, item.record.text)
        lines.add(
            Csv.row(
                listOf(
                    time.format(Instant.ofEpochMilli(item.record.time).atZone(zone)),
                    item.record.barcodeFormat.displayName,
                    context.getString(presentation.typeLabel),
                    presentation.title,
                    item.record.text,
                    item.record.place?.latitude?.toString().orEmpty(),
                    item.record.place?.longitude?.toString().orEmpty(),
                ),
            ),
        )
    }
    return lines.joinToString("\r\n")
}
