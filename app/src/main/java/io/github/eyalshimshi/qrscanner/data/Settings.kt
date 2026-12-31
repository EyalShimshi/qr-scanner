package io.github.eyalshimshi.qrscanner.data

import android.content.Context
import android.content.SharedPreferences
import io.github.eyalshimshi.qrscanner.backup.BackupSettings
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** The maps' own light or dark look (SPEC.md D-43); System follows the phone, whatever the app's theme. */
    val mapTheme: ThemeMode = ThemeMode.SYSTEM,
    val pureBlack: Boolean = false,
    val dynamicColor: Boolean = true,
    /** Seed of the app's colors when [dynamicColor] is off; null is Material's baseline purple. */
    val accentColor: Int? = null,
    val animations: Boolean = true,
    val vibrate: Boolean = true,
    val beep: Boolean = false,
    /** Keeps scanning after each code and saves every new one (SPEC-01 F-07). */
    val continuous: Boolean = false,
    /** Zoom by sliding along either side of the camera (SPEC.md D-35). */
    val edgeZoom: Boolean = true,
    /** The camera zooms in on a code that's too small to read (SPEC.md D-37). */
    val autoZoom: Boolean = true,
    /** Camera frames at 1920×1080; off once this phone read them too slowly (SPEC.md D-37). */
    val hdFrames: Boolean = true,
    val saveHistory: Boolean = true,
    /** Saves where each camera scan happened, with the history on the phone (SPEC.md D-38). */
    val scanPlaces: Boolean = false,
    /** Whether *Save where you scan?* was answered (asked once, SPEC.md D-38). */
    val placesAsked: Boolean = false,
    /** Asks GitHub once a day whether a newer build is out (SPEC.md D-29). */
    val updateChecks: Boolean = true,
    /** Whether the camera permission has been asked for once (to tell "denied" from "blocked"). */
    val cameraAsked: Boolean = false,
    /** The file kept up to date with a backup (SPEC.md D-40), as a content URI, and its name. */
    val backupUri: String? = null,
    val backupName: String? = null,
    /** When the backup file was last written, epoch ms (0: not yet). */
    val backupAt: Long = 0L,
    /** Why the last write failed ([io.github.eyalshimshi.qrscanner.backup.BackupProblem]), or null. */
    val backupProblem: String? = null,
    /** Puts a copy into Android's own backup (SPEC.md D-41). */
    val systemBackup: Boolean = false,
)

fun Context.qrScannerPreferences(): SharedPreferences =
    applicationContext.getSharedPreferences("qr_scanner", Context.MODE_PRIVATE)

/** Settings as a flow, from one preferences file (Shidur's pattern). */
class SettingsRepository(private val prefs: SharedPreferences) {

    private object Keys {
        const val THEME = "theme_mode"
        const val MAP_THEME = "map_theme"
        const val PURE_BLACK = "pure_black"
        const val DYNAMIC_COLOR = "dynamic_color"
        const val ACCENT_COLOR = "accent_color"
        const val ANIMATIONS = "animations"
        const val VIBRATE = "vibrate"
        const val BEEP = "beep"
        const val CONTINUOUS = "continuous"
        const val EDGE_ZOOM = "edge_zoom"
        const val AUTO_ZOOM = "auto_zoom"
        const val HD_FRAMES = "hd_frames"
        const val SAVE_HISTORY = "save_history"
        const val SCAN_PLACES = "scan_places"
        const val PLACES_ASKED = "places_asked"
        const val UPDATE_CHECKS = "update_checks"
        const val CAMERA_ASKED = "camera_asked"
        const val BACKUP_URI = "backup_uri"
        const val BACKUP_NAME = "backup_name"
        const val BACKUP_AT = "backup_at"
        const val BACKUP_PROBLEM = "backup_problem"
        const val BACKUP_FINGERPRINT = "backup_fingerprint"
        const val SYSTEM_BACKUP = "system_backup"
        const val MAP_LATITUDE = "map_latitude"
        const val MAP_LONGITUDE = "map_longitude"
        const val MAP_ZOOM = "map_zoom"
    }

    /** The settings now (SharedPreferences are cached in memory after the first read). */
    val current: AppSettings get() = read(prefs)

    val settings: Flow<AppSettings> = prefs.observe(::read).distinctUntilChanged()

    private fun read(p: SharedPreferences) = AppSettings(
        themeMode = p.getString(Keys.THEME, null).toEnum(ThemeMode.SYSTEM),
        mapTheme = p.getString(Keys.MAP_THEME, null).toEnum(ThemeMode.SYSTEM),
        pureBlack = p.getBoolean(Keys.PURE_BLACK, false),
        dynamicColor = p.getBoolean(Keys.DYNAMIC_COLOR, true),
        accentColor = if (p.contains(Keys.ACCENT_COLOR)) p.getInt(Keys.ACCENT_COLOR, 0) else null,
        animations = p.getBoolean(Keys.ANIMATIONS, true),
        vibrate = p.getBoolean(Keys.VIBRATE, true),
        beep = p.getBoolean(Keys.BEEP, false),
        continuous = p.getBoolean(Keys.CONTINUOUS, false),
        edgeZoom = p.getBoolean(Keys.EDGE_ZOOM, true),
        autoZoom = p.getBoolean(Keys.AUTO_ZOOM, true),
        hdFrames = p.getBoolean(Keys.HD_FRAMES, true),
        saveHistory = p.getBoolean(Keys.SAVE_HISTORY, true),
        scanPlaces = p.getBoolean(Keys.SCAN_PLACES, false),
        placesAsked = p.getBoolean(Keys.PLACES_ASKED, false),
        updateChecks = p.getBoolean(Keys.UPDATE_CHECKS, true),
        cameraAsked = p.getBoolean(Keys.CAMERA_ASKED, false),
        backupUri = p.getString(Keys.BACKUP_URI, null),
        backupName = p.getString(Keys.BACKUP_NAME, null),
        backupAt = p.getLong(Keys.BACKUP_AT, 0L),
        backupProblem = p.getString(Keys.BACKUP_PROBLEM, null),
        systemBackup = p.getBoolean(Keys.SYSTEM_BACKUP, false),
    )

    fun setThemeMode(value: ThemeMode) = putString(Keys.THEME, value.name)

    fun setMapTheme(value: ThemeMode) = putString(Keys.MAP_THEME, value.name)

    fun setPureBlack(value: Boolean) = putBoolean(Keys.PURE_BLACK, value)

    fun setDynamicColor(value: Boolean) = putBoolean(Keys.DYNAMIC_COLOR, value)

    /** Picks the app's accent color (null for the default one); this turns wallpaper colors off. */
    fun setAccentColor(value: Int?) {
        val editor = prefs.edit()
        if (value == null) editor.remove(Keys.ACCENT_COLOR) else editor.putInt(Keys.ACCENT_COLOR, value)
        editor.putBoolean(Keys.DYNAMIC_COLOR, false).apply()
    }

    fun setAnimations(value: Boolean) = putBoolean(Keys.ANIMATIONS, value)

    fun setVibrate(value: Boolean) = putBoolean(Keys.VIBRATE, value)

    fun setBeep(value: Boolean) = putBoolean(Keys.BEEP, value)

    fun setContinuous(value: Boolean) = putBoolean(Keys.CONTINUOUS, value)

    fun setEdgeZoom(value: Boolean) = putBoolean(Keys.EDGE_ZOOM, value)

    fun setAutoZoom(value: Boolean) = putBoolean(Keys.AUTO_ZOOM, value)

    fun setHdFrames(value: Boolean) = putBoolean(Keys.HD_FRAMES, value)

    fun setSaveHistory(value: Boolean) = putBoolean(Keys.SAVE_HISTORY, value)

    /** *Save where you scan?* was answered with *Not now*. */
    fun setPlacesAsked() = putBoolean(Keys.PLACES_ASKED, true)

    /** Turns *Save where you scan* on or off; either way, the question has been answered. */
    fun setScanPlaces(value: Boolean) {
        prefs.edit().putBoolean(Keys.SCAN_PLACES, value).putBoolean(Keys.PLACES_ASKED, true).apply()
    }

    fun setUpdateChecks(value: Boolean) = putBoolean(Keys.UPDATE_CHECKS, value)

    fun setCameraAsked() = putBoolean(Keys.CAMERA_ASKED, true)

    /** Keeps the backup in the file at [uri] (named [name]) from now on. */
    fun setBackupFile(uri: String, name: String) {
        prefs.edit()
            .putString(Keys.BACKUP_URI, uri)
            .putString(Keys.BACKUP_NAME, name)
            .remove(Keys.BACKUP_AT)
            .remove(Keys.BACKUP_PROBLEM)
            .remove(Keys.BACKUP_FINGERPRINT)
            .apply()
    }

    /** Stops keeping a backup file. */
    fun clearBackupFile() {
        prefs.edit()
            .remove(Keys.BACKUP_URI)
            .remove(Keys.BACKUP_NAME)
            .remove(Keys.BACKUP_AT)
            .remove(Keys.BACKUP_PROBLEM)
            .remove(Keys.BACKUP_FINGERPRINT)
            .apply()
    }

    /** The fingerprint of what the backup file last got ([io.github.eyalshimshi.qrscanner.backup.BackupFormat.fingerprint]). */
    fun backupFingerprint(): String? = prefs.getString(Keys.BACKUP_FINGERPRINT, null)

    fun setBackupDone(at: Long, fingerprint: String) {
        prefs.edit().putLong(Keys.BACKUP_AT, at).putString(Keys.BACKUP_FINGERPRINT, fingerprint).remove(Keys.BACKUP_PROBLEM).apply()
    }

    fun setBackupProblem(problem: String) = putString(Keys.BACKUP_PROBLEM, problem)

    fun setSystemBackup(value: Boolean) = putBoolean(Keys.SYSTEM_BACKUP, value)

    /** Turns *Save where you scan* off and has *Save where you scan?* asked again (a restore on a phone without location allowed). */
    fun askPlacesAgain() {
        prefs.edit().putBoolean(Keys.SCAN_PLACES, false).putBoolean(Keys.PLACES_ASKED, false).apply()
    }

    /** The settings a backup carries (SPEC-04 §6). */
    fun backupSettings(): BackupSettings {
        val s = current
        return BackupSettings(
            themeMode = s.themeMode.name,
            mapTheme = s.mapTheme.name,
            pureBlack = s.pureBlack,
            dynamicColor = s.dynamicColor,
            accentColor = s.accentColor,
            animations = s.animations,
            vibrate = s.vibrate,
            beep = s.beep,
            continuous = s.continuous,
            edgeZoom = s.edgeZoom,
            autoZoom = s.autoZoom,
            saveHistory = s.saveHistory,
            scanPlaces = s.scanPlaces,
            placesAsked = s.placesAsked,
            updateChecks = s.updateChecks,
        )
    }

    /** Takes a backup's settings; the ones it doesn't have stay as they are. */
    fun applyBackupSettings(b: BackupSettings) {
        val editor = prefs.edit()
        b.themeMode?.let { name -> enumValues<ThemeMode>().firstOrNull { it.name == name } }?.let { editor.putString(Keys.THEME, it.name) }
        b.mapTheme?.let { name -> enumValues<ThemeMode>().firstOrNull { it.name == name } }?.let { editor.putString(Keys.MAP_THEME, it.name) }
        b.pureBlack?.let { editor.putBoolean(Keys.PURE_BLACK, it) }
        b.dynamicColor?.let { editor.putBoolean(Keys.DYNAMIC_COLOR, it) }
        if (b.dynamicColor == false) {
            if (b.accentColor != null) editor.putInt(Keys.ACCENT_COLOR, b.accentColor) else editor.remove(Keys.ACCENT_COLOR)
        }
        b.animations?.let { editor.putBoolean(Keys.ANIMATIONS, it) }
        b.vibrate?.let { editor.putBoolean(Keys.VIBRATE, it) }
        b.beep?.let { editor.putBoolean(Keys.BEEP, it) }
        b.continuous?.let { editor.putBoolean(Keys.CONTINUOUS, it) }
        b.edgeZoom?.let { editor.putBoolean(Keys.EDGE_ZOOM, it) }
        b.autoZoom?.let { editor.putBoolean(Keys.AUTO_ZOOM, it) }
        b.saveHistory?.let { editor.putBoolean(Keys.SAVE_HISTORY, it) }
        b.scanPlaces?.let { editor.putBoolean(Keys.SCAN_PLACES, it) }
        b.placesAsked?.let { editor.putBoolean(Keys.PLACES_ASKED, it) }
        b.updateChecks?.let { editor.putBoolean(Keys.UPDATE_CHECKS, it) }
        editor.apply()
    }

    /** Where the place picker's map last looked (latitude, longitude, zoom), or null before the first time. */
    fun lastMapView(): Triple<Double, Double, Double>? {
        if (!prefs.contains(Keys.MAP_LATITUDE)) return null
        return Triple(
            prefs.getFloat(Keys.MAP_LATITUDE, 0f).toDouble(),
            prefs.getFloat(Keys.MAP_LONGITUDE, 0f).toDouble(),
            prefs.getFloat(Keys.MAP_ZOOM, 2f).toDouble(),
        )
    }

    fun setLastMapView(latitude: Double, longitude: Double, zoom: Double) {
        prefs.edit()
            .putFloat(Keys.MAP_LATITUDE, latitude.toFloat())
            .putFloat(Keys.MAP_LONGITUDE, longitude.toFloat())
            .putFloat(Keys.MAP_ZOOM, zoom.toFloat())
            .apply()
    }

    private fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    private fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }
}

/** Emits [read] right away and again after every change to these preferences. */
private fun <T> SharedPreferences.observe(read: (SharedPreferences) -> T): Flow<T> = callbackFlow {
    val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, _ -> trySend(read(prefs)) }
    registerOnSharedPreferenceChangeListener(listener)
    trySend(read(this@observe))
    awaitClose { unregisterOnSharedPreferenceChangeListener(listener) }
}.conflate()

private inline fun <reified T : Enum<T>> String?.toEnum(default: T): T =
    this?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default
