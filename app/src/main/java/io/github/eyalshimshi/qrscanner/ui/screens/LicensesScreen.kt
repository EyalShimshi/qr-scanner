package io.github.eyalshimshi.qrscanner.ui.screens

import androidx.annotation.RawRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.ui.LocalBottomBarPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class Library(val name: String, val copyright: String, val license: String)

/** What QR Scanner is built with (SPEC-05 §8). Names and licenses are shown as published, untranslated. */
private val LIBRARIES = listOf(
    Library("zxing-cpp (io.github.zxing-cpp:android)", "Copyright the zxing-cpp authors", "Apache License 2.0"),
    Library("ZXing (com.google.zxing:core)", "Copyright the ZXing authors", "Apache License 2.0, with NOTICE (below)"),
    Library("zint (ported in QR Scanner's MaxiCode, Micro QR, rMQR, MicroPDF417, DataBar and Telepen encoders)", "Copyright 2008-2026 Robin Stuart; 2006 Kentaro Fukuchi", "BSD 3-Clause License (below)"),
    Library("GS1 Barcode Syntax Dictionary", "Copyright 2021-2025 GS1 AISBL; 2020-2021 the BWIPP project and the Zint project", "Apache License 2.0"),
    Library("AndroidX: CameraX, Compose, Activity, Lifecycle, Navigation, Core", "Copyright The Android Open Source Project", "Apache License 2.0"),
    Library("libyuv (in CameraX)", "Copyright 2011 The LibYuv Project Authors", "BSD 3-Clause License (below)"),
    Library("Kotlin, kotlinx.coroutines, kotlinx.serialization", "Copyright JetBrains s.r.o. and contributors", "Apache License 2.0"),
    Library("Material Icons", "Copyright Google LLC", "Apache License 2.0"),
    Library("MapLibre Native (org.maplibre.gl:android-sdk-opengl)", "Copyright 2021 MapLibre contributors; 2018-2021 MapTiler.com; 2014-2020 Mapbox", "BSD 2-Clause License (below)"),
    Library("OkHttp, Okio, Timber (in MapLibre)", "Copyright Square, Inc.; Jake Wharton", "Apache License 2.0"),
    Library("OpenFreeMap's Liberty and Dark map styles (bundled)", "OpenFreeMap; OSM Liberty by Maputnik, from OSM Bright (OpenMapTiles, Mapbox Open Styles); Dark Matter by CARTO and OpenMapTiles", "Styles: MIT; their code BSD 3-Clause, their design CC BY 4.0 (below)"),
    Library("Map data and tiles", "© OpenStreetMap contributors; © OpenMapTiles; tiles by OpenFreeMap", "Open Database License (data); CC BY 4.0 (OpenMapTiles)"),
    Library("Noto Sans (map labels, from OpenFreeMap)", "Copyright Google LLC", "SIL Open Font License 1.1"),)

@Composable
fun LicensesScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        BackTopBar(title = stringResource(R.string.about_licenses), onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = LocalBottomBarPadding.current + 24.dp),
        ) {
            Text(stringResource(R.string.licenses_intro), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(16.dp))
            LIBRARIES.forEach { library ->
                Text(library.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(library.copyright, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(library.license, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
            }
            RawText(R.string.licenses_show_apache, R.raw.license_apache_2_0)
            RawText(R.string.licenses_show_notices, R.raw.notices)
        }
    }
}

/** A button that shows a bundled text file (read off the main thread). */
@Composable
private fun RawText(label: Int, @RawRes resource: Int) {
    val context = LocalContext.current
    var shown by rememberSaveable { mutableStateOf(false) }
    var text by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(shown) {
        if (shown && text == null) {
            text = withContext(Dispatchers.IO) {
                context.resources.openRawResource(resource).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
        }
    }
    TextButton(onClick = { shown = !shown }) { Text(stringResource(label)) }
    if (shown) {
        text?.let {
            SelectionContainer {
                Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
        }
    }
}
