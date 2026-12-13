package io.github.eyalshimshi.qrscanner.map

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Where the place picker's map looks: its center in world coordinates ([TileMath]) and its zoom.
 * The pin sits at the center, so the center is the chosen place.
 */
@Stable
class MapState(centerX: Double, centerY: Double, zoom: Double) {

    var centerX by mutableDoubleStateOf(TileMath.wrapX(centerX))
        private set
    var centerY by mutableDoubleStateOf(centerY)
        private set
    var zoom by mutableDoubleStateOf(zoom.coerceIn(TileMath.MIN_ZOOM, TileMath.MAX_ZOOM))
        private set

    /** The map's height in pixels once it's laid out, so the poles stay off the screen. */
    var viewHeight: Float = 0f
        set(value) {
            field = value
            zoom = zoom.coerceIn(minZoom, TileMath.MAX_ZOOM)
            clampY()
        }

    /** The farthest out the map goes: the whole world, still as tall as the view (no empty bands). */
    val minZoom: Double
        get() = if (viewHeight > 0f) maxOf(TileMath.MIN_ZOOM, ln(viewHeight / TileMath.TILE_SIZE.toDouble()) / ln(2.0)) else TileMath.MIN_ZOOM

    val latitude: Double get() = TileMath.latitude(centerY)
    val longitude: Double get() = TileMath.longitude(centerX)

    fun moveTo(latitude: Double, longitude: Double, zoom: Double = this.zoom) {
        this.zoom = zoom.coerceIn(minZoom, TileMath.MAX_ZOOM)
        centerX = TileMath.wrapX(TileMath.x(longitude))
        centerY = TileMath.y(latitude)
        clampY()
    }

    /**
     * Follows two fingers (or one): the world point that was under the gesture's center
     * ([focusX] − [panX], [focusY] − [panY], relative to the map's center, in pixels) ends up under
     * its new center ([focusX], [focusY]), and the map zooms by [factor] around it.
     */
    fun transform(focusX: Float, focusY: Float, panX: Float, panY: Float, factor: Float) {
        val oldScale = TileMath.scale(zoom)
        val worldX = centerX + (focusX - panX) / oldScale
        val worldY = centerY + (focusY - panY) / oldScale
        if (factor > 0f && factor != 1f) zoom = (zoom + ln(factor.toDouble()) / ln(2.0)).coerceIn(minZoom, TileMath.MAX_ZOOM)
        val newScale = TileMath.scale(zoom)
        centerX = TileMath.wrapX(worldX - focusX / newScale)
        centerY = worldY - focusY / newScale
        clampY()
    }

    private fun clampY() {
        val half = viewHeight / 2.0 / TileMath.scale(zoom)
        val top = half
        val bottom = TileMath.TILE_SIZE - half
        centerY = if (top < bottom) centerY.coerceIn(top, bottom) else TileMath.TILE_SIZE / 2.0
    }

    /** The tiles covering a [width] × [height] pixel view at the zoom the map draws, the middle ones first. */
    fun visibleTiles(width: Int, height: Int): List<TileKey> {
        if (width <= 0 || height <= 0) return emptyList()
        val z = tileZoom(zoom)
        val scale = TileMath.scale(zoom)
        val left = centerX - width / 2.0 / scale
        val right = centerX + width / 2.0 / scale
        val top = centerY - height / 2.0 / scale
        val bottom = centerY + height / 2.0 / scale
        val last = (1 shl z) - 1
        val xs = TileMath.tileIndex(left, z)..TileMath.tileIndex(right, z)
        val ys = TileMath.tileIndex(top, z).coerceIn(0, last)..TileMath.tileIndex(bottom, z).coerceIn(0, last)
        val middleX = TileMath.tileIndex(centerX, z)
        val middleY = TileMath.tileIndex(centerY, z)
        val keys = ArrayList<TileKey>()
        for (y in ys) for (x in xs) keys += TileKey(z, TileMath.wrapTile(x, z), y)
        return keys.distinct().sortedBy { key ->
            val dx = abs(TileMath.wrapTile(key.x - middleX + (1 shl z) / 2, z) - (1 shl z) / 2)
            dx + abs(key.y - middleY)
        }
    }

    companion object {
        /** The whole zoom whose tiles are drawn: they're shown between 0.71 and 1.41 times their size. */
        fun tileZoom(zoom: Double): Int = zoom.roundToInt().coerceIn(0, TileMath.MAX_ZOOM.toInt())

        /** A view of the whole world, for when nothing better is known. */
        fun world(): MapState = MapState(TileMath.x(10.0), TileMath.y(25.0), TileMath.MIN_ZOOM)

        val Saver = listSaver<MapState, Double>(
            save = { listOf(it.centerX, it.centerY, it.zoom) },
            restore = { MapState(it[0], it[1], it[2]) },
        )

        /** The world coordinate of the left edge of tile column [x] at zoom [z]. */
        fun tileLeft(x: Int, z: Int): Double = x.toDouble() * TileMath.TILE_SIZE / (1 shl z)

        /** Rounds [value] down to whole pixels, so tiles meet without seams. */
        fun pixel(value: Double): Int = floor(value).toInt()
    }
}
