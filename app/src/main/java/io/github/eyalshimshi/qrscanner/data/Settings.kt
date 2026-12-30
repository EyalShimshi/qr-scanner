package io.github.eyalshimshi.qrscanner.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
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
)

fun Context.qrScannerPreferences(): SharedPreferences =
    applicationContext.getSharedPreferences("qr_scanner", Context.MODE_PRIVATE)

/** Settings as a flow, from one preferences file (Shidur's pattern). */
class SettingsRepository(private val prefs: SharedPreferences) {

    private object Keys {
        const val THEME = "theme_mode"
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
        const val MAP_LATITUDE = "map_latitude"
        const val MAP_LONGITUDE = "map_longitude"
        const val MAP_ZOOM = "map_zoom"
    }

    /** The settings now (SharedPreferences are cached in memory after the first read). */
    val current: AppSettings get() = read(prefs)

    val settings: Flow<AppSettings> = prefs.observe(::read).distinctUntilChanged()

    private fun read(p: SharedPreferences) = AppSettings(
        themeMode = p.getString(Keys.THEME, null).toEnum(ThemeMode.SYSTEM),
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
    )

    fun setThemeMode(value: ThemeMode) = putString(Keys.THEME, value.name)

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
