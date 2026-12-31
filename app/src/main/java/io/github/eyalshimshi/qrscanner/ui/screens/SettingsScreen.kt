@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.eyalshimshi.qrscanner.ui.screens

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.Manifest
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.eyalshimshi.qrscanner.actions.ContentAction
import io.github.eyalshimshi.qrscanner.actions.Launcher
import io.github.eyalshimshi.qrscanner.actions.OpenLabel
import io.github.eyalshimshi.qrscanner.BuildConfig
import io.github.eyalshimshi.qrscanner.data.AppSettings
import io.github.eyalshimshi.qrscanner.data.ThemeMode
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.ScanTileService
import io.github.eyalshimshi.qrscanner.ui.components.AppIcons
import io.github.eyalshimshi.qrscanner.ui.components.formatSeconds
import io.github.eyalshimshi.qrscanner.ui.components.GroupShapes
import io.github.eyalshimshi.qrscanner.ui.components.MapStats
import io.github.eyalshimshi.qrscanner.ui.LICENSE_URL
import io.github.eyalshimshi.qrscanner.ui.LocalBottomBarPadding
import io.github.eyalshimshi.qrscanner.ui.MainViewModel
import io.github.eyalshimshi.qrscanner.ui.reportProblemUrl
import io.github.eyalshimshi.qrscanner.ui.REPOSITORY_URL
import io.github.eyalshimshi.qrscanner.ui.theme.ACCENT_PRESETS
import io.github.eyalshimshi.qrscanner.ui.theme.dynamicColorAvailable
import io.github.eyalshimshi.qrscanner.ui.UiMessage
import io.github.eyalshimshi.qrscanner.update.AppUpdates
import io.github.eyalshimshi.qrscanner.update.UpdateRules
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.saveable.rememberSaveable
import io.github.eyalshimshi.qrscanner.backup.BackupFile
import io.github.eyalshimshi.qrscanner.backup.BackupFormat
import io.github.eyalshimshi.qrscanner.backup.BackupProblem
import io.github.eyalshimshi.qrscanner.ui.components.isolate

/** Settings, grouped by intent (DESIGN-PHILOSOPHY §8, SPEC-02 §5.7). */
@Composable
fun SettingsScreen(viewModel: MainViewModel, settings: AppSettings, onBack: () -> Unit, onOpenLicenses: () -> Unit) {
    val context = LocalContext.current
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val updates by viewModel.updates.state.collectAsStateWithLifecycle()
    val repository = viewModel.settingsRepository
    // *Save where you scan* needs location; it can be taken away in Android's settings at any time.
    var locationAllowed by remember { mutableStateOf(viewModel.places.allowed()) }
    LifecycleResumeEffect(Unit) {
        locationAllowed = viewModel.places.allowed()
        onPauseOrDispose { }
    }
    val placesPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        locationAllowed = viewModel.places.allowed()
        if (result.values.any { it }) {
            repository.setScanPlaces(true)
        } else {
            viewModel.showMessage(
                UiMessage(
                    R.string.message_places_denied,
                    action = R.string.action_open_settings,
                    onAction = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        runCatching { context.startActivity(intent) }
                    },
                ),
            )
        }
    }
    val askLocation = { placesPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
    // Backups (SPEC.md D-40): Android's file picker chooses where the backup goes, and which one to restore.
    val chooseBackupFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupFormat.MIME_TYPE)) { uri ->
        if (uri != null) viewModel.backups.choose(uri)
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.readBackup(uri)
    }
    val backupWriting by viewModel.backups.writingNow.collectAsStateWithLifecycle()
    val restoreOffer by viewModel.restoreOffer.collectAsStateWithLifecycle()
    val openLink: (String) -> Unit = { url -> runAction(context, viewModel, ContentAction.Open(url, OpenLabel.LINK, browsable = true)) }
    // Seen here: the dot on the settings buttons goes.
    LaunchedEffect(updates.available?.build) {
        updates.available?.let { viewModel.updates.seen(it.build) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        BackTopBar(title = stringResource(R.string.settings_title), onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = LocalBottomBarPadding.current + 24.dp),
        ) {
            updates.available?.let { release ->
                UpdateCard(
                    release = release,
                    onWhatsNew = { Launcher.openInBrowser(context, release.pageUrl) },
                    onUpdate = { Launcher.openInBrowser(context, UpdateRules.downloadUrl(release)) },
                )
            }
            SettingsGroup(R.string.settings_colors) {
                ThemeModeCard(title = R.string.settings_theme, selected = settings.themeMode, onSelect = repository::setThemeMode)
                ThemeModeCard(title = R.string.settings_map_theme, selected = settings.mapTheme, onSelect = repository::setMapTheme)
                if (dynamicColorAvailable) {
                    SwitchRow(R.string.settings_dynamic_color, R.string.settings_dynamic_color_summary, settings.dynamicColor, repository::setDynamicColor)
                }
                AccentCard(
                    selected = if (settings.dynamicColor && dynamicColorAvailable) null else settings.accentColor ?: ACCENT_PRESETS.first(),
                    onSelect = { repository.setAccentColor(it) },
                )
                SwitchRow(R.string.settings_pure_black, R.string.settings_pure_black_summary, settings.pureBlack, repository::setPureBlack)
            }
            SettingsGroup(R.string.settings_interface) {
                SwitchRow(R.string.settings_animations, R.string.settings_animations_summary, settings.animations, repository::setAnimations)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ClickRow(stringResource(R.string.settings_language), stringResource(R.string.settings_language_summary)) {
                        val intent = Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        runCatching { context.startActivity(intent) }
                    }
                    ClickRow(stringResource(R.string.settings_add_tile), stringResource(R.string.settings_add_tile_summary)) {
                        requestAddTile(context, viewModel)
                    }
                }
            }
            SettingsGroup(R.string.settings_scanning) {
                SwitchRow(R.string.settings_vibrate, R.string.settings_vibrate_summary, settings.vibrate, repository::setVibrate)
                SwitchRow(R.string.settings_beep, R.string.settings_beep_summary, settings.beep, repository::setBeep)
                SwitchRow(R.string.settings_continuous, R.string.settings_continuous_summary, settings.continuous, viewModel::setContinuous)
                SwitchRow(R.string.settings_edge_zoom, R.string.settings_edge_zoom_summary, settings.edgeZoom, repository::setEdgeZoom)
                SwitchRow(R.string.settings_auto_zoom, R.string.settings_auto_zoom_summary, settings.autoZoom, repository::setAutoZoom)
            }
            SettingsGroup(R.string.settings_history) {
                SwitchRow(R.string.settings_save_history, R.string.settings_save_history_summary, settings.saveHistory, repository::setSaveHistory)
                SwitchRow(
                    R.string.settings_places,
                    if (settings.scanPlaces && !locationAllowed) R.string.settings_places_summary_denied else R.string.settings_places_summary,
                    settings.scanPlaces,
                ) { on ->
                    when {
                        !on -> repository.setScanPlaces(false)
                        locationAllowed -> repository.setScanPlaces(true)
                        else -> askLocation()
                    }
                }
                if (settings.scanPlaces && !locationAllowed) {
                    ClickRow(stringResource(R.string.settings_places_allow), null) { askLocation() }
                }
                ClickRow(stringResource(R.string.settings_delete_places), stringResource(R.string.settings_delete_places_summary)) {
                    viewModel.clearPlaces()
                }
                ClickRow(stringResource(R.string.action_clear_history), stringResource(R.string.settings_clear_history_summary)) {
                    viewModel.clearHistory()
                }
            }
            SettingsGroup(R.string.settings_backup) {
                val backupName = settings.backupName ?: BackupFormat.FILE_NAME
                if (settings.backupUri == null) {
                    ClickRow(stringResource(R.string.settings_backup_file), stringResource(R.string.settings_backup_file_summary)) {
                        chooseBackupFile.launch(BackupFormat.FILE_NAME)
                    }
                } else {
                    val lost = settings.backupProblem == BackupProblem.NO_ACCESS.name || settings.backupProblem == BackupProblem.GONE.name
                    ClickRow(
                        title = stringResource(if (lost) R.string.settings_backup_choose_again else R.string.settings_backup_now),
                        summary = isolate(backupName) + " · " + backupStatus(settings, backupWriting),
                    ) {
                        if (lost) chooseBackupFile.launch(backupName) else viewModel.backups.backUpNow()
                    }
                    ClickRow(stringResource(R.string.settings_backup_stop), stringResource(R.string.settings_backup_stop_summary, isolate(backupName))) {
                        viewModel.backups.stop()
                    }
                }
                ClickRow(stringResource(R.string.settings_restore), stringResource(R.string.settings_restore_summary)) {
                    openBackup.launch(BACKUP_TYPES)
                }
                SwitchRow(R.string.settings_system_backup, R.string.settings_system_backup_summary, settings.systemBackup, repository::setSystemBackup)
            }
            SettingsGroup(R.string.settings_performance) {
                InfoRow(stringResource(R.string.perf_cold_start), seconds(stats.coldStartMs))
                InfoRow(stringResource(R.string.perf_camera_ready), seconds(stats.cameraReadyMs))
                InfoRow(stringResource(R.string.perf_decode), stats.decodeMs?.let { stringResource(R.string.value_milliseconds, it.toInt()) } ?: stringResource(R.string.value_not_measured))
                InfoRow(stringResource(R.string.perf_found_after), seconds(stats.foundAfterMs))
                val frameWidth = stats.frameWidth
                val frameHeight = stats.frameHeight
                InfoRow(
                    stringResource(R.string.perf_frames),
                    if (frameWidth != null && frameHeight != null) stringResource(R.string.value_frame_size, maxOf(frameWidth, frameHeight), minOf(frameWidth, frameHeight)) else stringResource(R.string.value_not_measured),
                )
                InfoRow(stringResource(R.string.perf_map_shown), seconds(MapStats.shownMs))
                InfoRow(stringResource(R.string.perf_map_whole), seconds(MapStats.wholeMs))
                InfoRow(
                    stringResource(R.string.perf_map_tiles),
                    if (MapStats.wholeMs != null || MapStats.reloads > 0) stringResource(R.string.value_map_tiles, MapStats.tiles, MapStats.reloads) else stringResource(R.string.value_not_measured),
                )
            }
            SettingsGroup(R.string.settings_about) {
                InfoRow(stringResource(R.string.about_version), "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                if (UpdateRules.SELF_UPDATE) {
                    SwitchRow(R.string.settings_update_auto, R.string.settings_update_auto_summary, settings.updateChecks) { on ->
                        repository.setUpdateChecks(on)
                        if (on) viewModel.updates.checkNow()
                    }
                    val release = updates.available
                    ClickRow(
                        title = if (release != null) stringResource(R.string.settings_update_to, release.versionName) else stringResource(R.string.settings_update_check),
                        summary = updateSummary(updates),
                    ) {
                        if (release != null) Launcher.openInBrowser(context, UpdateRules.downloadUrl(release)) else viewModel.updates.checkNow()
                    }
                }
                ClickRow(stringResource(R.string.about_source), REPOSITORY_URL) { openLink(REPOSITORY_URL) }
                ClickRow(stringResource(R.string.about_report), stringResource(R.string.about_report_summary)) { openLink(reportProblemUrl()) }
                ClickRow(stringResource(R.string.about_license), stringResource(R.string.about_license_summary)) { openLink(LICENSE_URL) }
                ClickRow(stringResource(R.string.about_licenses), stringResource(R.string.about_licenses_summary), onOpenLicenses)
            }
            Spacer(Modifier.height(16.dp))
            listOf(R.string.about_privacy, R.string.about_trademark).forEach { line ->
                Text(
                    text = stringResource(line),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
    }
    restoreOffer?.let { backup ->
        RestoreDialog(
            backup = backup,
            historyEmpty = viewModel.historyItems.value.isEmpty(),
            onRestore = viewModel::restoreBackup,
            onDismiss = viewModel::cancelRestore,
        )
    }
}

@Composable
private fun seconds(millis: Long?): String =
    if (millis == null) stringResource(R.string.value_not_measured) else stringResource(R.string.value_seconds, formatSeconds(millis))

/** How the backup file is doing, after its name. */
@Composable
private fun backupStatus(settings: AppSettings, writing: Boolean): String {
    val at = settings.backupAt
    val now = System.currentTimeMillis()
    return when {
        writing -> stringResource(R.string.backup_status_writing)
        settings.backupProblem == BackupProblem.NO_ACCESS.name -> stringResource(R.string.backup_status_no_access)
        settings.backupProblem == BackupProblem.GONE.name -> stringResource(R.string.backup_status_gone)
        settings.backupProblem != null -> stringResource(R.string.backup_status_failed)
        at <= 0L -> stringResource(R.string.backup_status_never)
        now - at < DateUtils.MINUTE_IN_MILLIS -> stringResource(R.string.backup_status_just_now)
        else -> stringResource(R.string.backup_status_done, DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS).toString())
    }
}

/** What a backup holds, and whether to take its settings too, before it's added (SPEC-02 §5.7). */
@Composable
private fun RestoreDialog(backup: BackupFile, historyEmpty: Boolean, onRestore: (withSettings: Boolean) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    // On a new phone (nothing in the history yet) the settings usually come along.
    var withSettings by rememberSaveable { mutableStateOf(historyEmpty) }
    val scans = backup.scans.size
    val places = backup.scans.count { it.place != null }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.restore_title)) },
        text = {
            Column {
                if (backup.createdAt > 0L) {
                    val time = DateUtils.formatDateTime(context, backup.createdAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME)
                    Text(stringResource(R.string.restore_from, time))
                }
                val counts = context.resources.getQuantityString(R.plurals.restore_scans, scans, scans)
                Text(if (places > 0) counts + " · " + context.resources.getQuantityString(R.plurals.restore_places, places, places) else counts)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.restore_body))
                if (backup.settings != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .toggleable(value = withSettings, role = Role.Checkbox, onValueChange = { withSettings = it })
                            .padding(vertical = 8.dp),
                    ) {
                        Checkbox(checked = withSettings, onCheckedChange = null)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.restore_settings), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onRestore(withSettings && backup.settings != null) }) { Text(stringResource(R.string.action_restore)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

/** What the restore picker offers: backups are JSON, though some storage apps call it something else. */
private val BACKUP_TYPES = arrayOf(BackupFormat.MIME_TYPE, "text/*", "application/octet-stream")

/** What the update row says under its title. */
@Composable
private fun updateSummary(state: AppUpdates.State): String = when {
    state.checking -> stringResource(R.string.settings_update_checking)
    state.available != null -> stringResource(R.string.update_body)
    state.checkFailed -> stringResource(R.string.settings_update_failed)
    state.checkedAt > 0L -> stringResource(
        R.string.settings_update_latest,
        DateUtils.getRelativeTimeSpanString(state.checkedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
    )
    else -> stringResource(R.string.settings_update_never)
}

/** A newer QR Scanner: *Update* opens its APK in the browser (SPEC.md D-29), *What's new* its release page. */
@Composable
private fun UpdateCard(release: UpdateRules.Release, onWhatsNew: () -> Unit, onUpdate: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(GroupShapes.Outer),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.SystemUpdate, contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.update_available, release.versionName),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.update_body), style = MaterialTheme.typography.bodyMedium)
            Row(
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            ) {
                TextButton(onClick = onWhatsNew) { Text(stringResource(R.string.update_whats_new)) }
                Spacer(Modifier.width(4.dp))
                Button(onClick = onUpdate) { Text(stringResource(R.string.update_now)) }
            }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun requestAddTile(context: Context, viewModel: MainViewModel) {
    val manager = context.getSystemService(StatusBarManager::class.java) ?: return
    manager.requestAddTileService(
        ComponentName(context, ScanTileService::class.java),
        context.getString(R.string.tile_label),
        android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_tile_scan),
        context.mainExecutor,
    ) { result ->
        val message = when (result) {
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> R.string.message_tile_added
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> R.string.message_tile_already_added
            else -> null
        }
        if (message != null) viewModel.showMessage(UiMessage(message))
    }
}

/** A titled group of cards: large outer corners, small corners between its items. */
@Composable
private fun SettingsGroup(@StringRes title: Int, content: @Composable ColumnScope.() -> Unit) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GroupShapes.Outer)),
        verticalArrangement = Arrangement.spacedBy(GroupShapes.Gap),
        content = content,
    )
}

@Composable
private fun GroupCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(GroupShapes.Inner),
        color = MaterialTheme.colorScheme.surfaceContainer,
        content = content,
    )
}

@Composable
private fun SwitchRow(@StringRes title: Int, @StringRes summary: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    GroupCard {
        ListItem(
            headlineContent = { Text(stringResource(title)) },
            supportingContent = { Text(stringResource(summary)) },
            trailingContent = { Switch(checked = checked, onCheckedChange = null) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.toggleable(value = checked, onValueChange = onChange, role = Role.Switch),
        )
    }
}

@Composable
private fun ClickRow(title: String, summary: String?, onClick: () -> Unit) {
    GroupCard {
        ListItem(
            headlineContent = { Text(title) },
            supportingContent = if (summary != null) {
                { Text(summary) }
            } else {
                null
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.selectable(selected = false, onClick = onClick, role = Role.Button),
        )
    }
}

@Composable
private fun InfoRow(title: String, value: String) {
    GroupCard {
        ListItem(
            headlineContent = { Text(title) },
            trailingContent = {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}

@Composable
private fun ThemeModeCard(@StringRes title: Int, selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    GroupCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(12.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = selected == mode,
                        onClick = { onSelect(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = ThemeMode.entries.size),
                    ) {
                        Text(
                            stringResource(
                                when (mode) {
                                    ThemeMode.SYSTEM -> R.string.theme_system
                                    ThemeMode.LIGHT -> R.string.theme_light
                                    ThemeMode.DARK -> R.string.theme_dark
                                },
                            ),
                        )
                    }
                }
            }
        }
    }
}

/** Accent color swatches; [selected] is null while wallpaper colors are in use. */
@Composable
private fun AccentCard(selected: Int?, onSelect: (Int) -> Unit) {
    GroupCard {
        Column(modifier = Modifier.padding(vertical = 16.dp)) {
            Text(
                text = stringResource(R.string.settings_accent),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Text(
                text = stringResource(if (dynamicColorAvailable) R.string.settings_accent_summary else R.string.settings_accent_summary_no_dynamic),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ACCENT_PRESETS.forEachIndexed { index, color ->
                    AccentSwatch(
                        color = Color(color),
                        selected = selected == color,
                        label = stringResource(R.string.accent_option, index + 1),
                        onClick = { onSelect(color) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AccentSwatch(color: Color, selected: Boolean, label: String, onClick: () -> Unit) {
    val ring = if (selected) {
        Modifier
            .border(width = 3.dp, color = MaterialTheme.colorScheme.onSurface, shape = CircleShape)
            .padding(6.dp)
    } else {
        Modifier
    }
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label }
            .then(ring)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                imageVector = AppIcons.Check,
                contentDescription = null,
                tint = if (color.luminance() > 0.5f) Color.Black else Color.White,
            )
        }
    }
}

