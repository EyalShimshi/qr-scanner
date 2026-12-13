package io.github.eyalshimshi.qrscanner.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.eyalshimshi.qrscanner.map.MapState
import io.github.eyalshimshi.qrscanner.map.TileKey
import io.github.eyalshimshi.qrscanner.map.TileMath
import io.github.eyalshimshi.qrscanner.map.TileStore
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * OpenStreetMap's map, moved with one finger and zoomed with two or a double tap (SPEC.md D-31).
 * While a tile loads, a zoomed-in part of a tile above it stands in. On the dark theme the tiles are
 * inverted with their hues kept, so the map doesn't glare.
 */
@Composable
fun OsmMap(state: MapState, tiles: TileStore, dark: Boolean, background: Color, modifier: Modifier = Modifier) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(state, tiles) {
        snapshotFlow { state.visibleTiles(size.width, size.height) }
            .distinctUntilChanged()
            .collect { tiles.request(it) }
    }
    val filter = if (dark) DarkTiles else null
    Canvas(
        modifier
            .onSizeChanged {
                size = it
                state.viewHeight = it.height.toFloat()
            }
            .pointerInput(state) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    state.transform(centroid.x - size.width / 2f, centroid.y - size.height / 2f, pan.x, pan.y, zoom)
                }
            }
            .pointerInput(state) {
                detectTapGestures(
                    onDoubleTap = { point -> state.transform(point.x - size.width / 2f, point.y - size.height / 2f, 0f, 0f, 2f) },
                )
            },
    ) {
        // Read so that each arriving tile redraws the map.
        tiles.version
        drawRect(background)
        drawTiles(state, tiles, filter)
    }
}

private fun DrawScope.drawTiles(state: MapState, tiles: TileStore, filter: ColorFilter?) {
    val z = MapState.tileZoom(state.zoom)
    val scale = TileMath.scale(state.zoom)
    val left = state.centerX - size.width / 2.0 / scale
    val right = state.centerX + size.width / 2.0 / scale
    val top = state.centerY - size.height / 2.0 / scale
    val bottom = state.centerY + size.height / 2.0 / scale
    val last = (1 shl z) - 1
    for (ty in TileMath.tileIndex(top, z).coerceIn(0, last)..TileMath.tileIndex(bottom, z).coerceIn(0, last)) {
        for (tx in TileMath.tileIndex(left, z)..TileMath.tileIndex(right, z)) {
            // Each edge is rounded on its own, so neighboring tiles share their edge pixel exactly.
            val x0 = MapState.pixel((MapState.tileLeft(tx, z) - state.centerX) * scale + size.width / 2.0)
            val x1 = MapState.pixel((MapState.tileLeft(tx + 1, z) - state.centerX) * scale + size.width / 2.0)
            val y0 = MapState.pixel((MapState.tileLeft(ty, z) - state.centerY) * scale + size.height / 2.0)
            val y1 = MapState.pixel((MapState.tileLeft(ty + 1, z) - state.centerY) * scale + size.height / 2.0)
            drawTile(tiles, TileKey(z, TileMath.wrapTile(tx, z), ty), IntOffset(x0, y0), IntSize(x1 - x0, y1 - y0), filter)
        }
    }
}

private fun DrawScope.drawTile(tiles: TileStore, key: TileKey, offset: IntOffset, size: IntSize, filter: ColorFilter?) {
    tiles.cached(key)?.let { image ->
        drawImage(image, IntOffset.Zero, IntSize(image.width, image.height), offset, size, colorFilter = filter, filterQuality = FilterQuality.Low)
        return
    }
    // A part of a tile up to four zoom levels above, scaled up.
    for (up in 1..4) {
        val z = key.z - up
        if (z < 0) return
        val parent = tiles.cached(TileKey(z, key.x shr up, key.y shr up)) ?: continue
        val part = parent.width shr up
        if (part <= 0) return
        val source = IntOffset((key.x - ((key.x shr up) shl up)) * part, (key.y - ((key.y shr up) shl up)) * part)
        drawImage(parent, source, IntSize(part, part), offset, size, colorFilter = filter, filterQuality = FilterQuality.Low)
        return
    }
}

/** Inverts the tiles' brightness and turns their hues back (water stays blue), a little softened. */
private val DarkTiles = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            0.4592f, -1.144f, -0.1152f, 0f, 224f,
            -0.3408f, -0.344f, -0.1152f, 0f, 224f,
            -0.3408f, -1.144f, 0.6848f, 0f, 224f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
)
