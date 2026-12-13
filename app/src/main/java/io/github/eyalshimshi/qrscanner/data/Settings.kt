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
    val saveHistory: Boolean = true,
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
        const val SAVE_HISTORY = "save_history"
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
        saveHistory = p.getBoolean(Keys.SAVE_HISTORY, true),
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

    fun setSaveHistory(value: Boolean) = putBoolean(Keys.SAVE_HISTORY, value)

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
