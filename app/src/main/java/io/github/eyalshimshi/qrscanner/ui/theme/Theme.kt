package io.github.eyalshimshi.qrscanner.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import io.github.eyalshimshi.qrscanner.data.AppSettings
import io.github.eyalshimshi.qrscanner.data.ThemeMode

@Composable
fun isDarkTheme(settings: AppSettings): Boolean = when (settings.themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/** Whether the maps are dark (SPEC.md D-43): their own setting, with System following the phone. */
@Composable
fun isMapDark(settings: AppSettings): Boolean = when (settings.mapTheme) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/** Whether motion is on: the in-app switch and the system's animator scale (see [AppMotionScale]). */
val LocalAnimationsEnabled = staticCompositionLocalOf { true }

/** Wallpaper colors exist from Android 12. */
val dynamicColorAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Accent colors offered in Settings. The first one is Material's baseline purple (the default). */
val ACCENT_PRESETS: List<Int> = listOf(
    0xFF6750A4.toInt(),
    0xFF0061A4.toInt(),
    0xFF006A6A.toInt(),
    0xFF386A20.toInt(),
    0xFF8B5000.toInt(),
    0xFF9C4146.toInt(),
    0xFFB4236C.toInt(),
    0xFF0038B8.toInt(),
)

/**
 * Wallpaper colors when dynamic color is on (Android 12+); otherwise a scheme generated from the
 * chosen accent. Pure black keeps backgrounds black on OLED screens while accents stay colored.
 */
@Composable
fun QrScannerTheme(settings: AppSettings, animationsEnabled: Boolean, content: @Composable () -> Unit) {
    val dark = isDarkTheme(settings)
    val context = LocalContext.current
    val accent = settings.accentColor
    val base = when {
        settings.dynamicColor && dynamicColorAvailable && dark -> dynamicDarkColorScheme(context)
        settings.dynamicColor && dynamicColorAvailable -> dynamicLightColorScheme(context)
        accent != null && accent != ACCENT_PRESETS.first() -> remember(accent, dark) { SeedScheme.colorScheme(Color(accent), dark) }
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    val scheme = if (dark && settings.pureBlack) base.withPureBlack() else base
    CompositionLocalProvider(LocalAnimationsEnabled provides animationsEnabled) {
        MaterialTheme(colorScheme = scheme) {
            // Text and icons outside a Surface take this color; Compose's own default is black,
            // which disappears on the dark theme's backgrounds.
            CompositionLocalProvider(LocalContentColor provides scheme.onSurface, content = content)
        }
    }
}

fun ColorScheme.withPureBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0C),
    surfaceContainer = Color(0xFF111114),
    surfaceContainerHigh = Color(0xFF18181B),
    surfaceContainerHighest = Color(0xFF1F1F23),
)
