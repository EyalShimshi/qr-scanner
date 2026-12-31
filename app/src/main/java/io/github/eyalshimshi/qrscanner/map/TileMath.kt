package io.github.eyalshimshi.qrscanner.map

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh

/**
 * Web Mercator, as map tiles use it. Positions are "world" coordinates: the whole map is one
 * [TILE_SIZE]-unit square, x growing east and y south; at zoom z each world unit is 2^z pixels (with
 * 256-pixel tiles: MapLibre's zoom z is this zoom z + 1, in dp). History's map groups markers with it.
 */
object TileMath {
    const val TILE_SIZE = 256

    /** The map is square: latitudes beyond this aren't drawn. */
    const val MAX_LATITUDE = 85.05112878

    fun x(longitude: Double): Double = (longitude + 180.0) / 360.0 * TILE_SIZE

    fun y(latitude: Double): Double {
        val s = sin(Math.toRadians(latitude.coerceIn(-MAX_LATITUDE, MAX_LATITUDE)))
        return (0.5 - ln((1 + s) / (1 - s)) / (4 * PI)) * TILE_SIZE
    }

    /** The longitude at world x, from −180 to 180 (the map repeats east and west). */
    fun longitude(x: Double): Double = wrapX(x) / TILE_SIZE * 360.0 - 180.0

    fun latitude(y: Double): Double = Math.toDegrees(atan(sinh(PI - 2.0 * PI * y / TILE_SIZE)))

    /** World x brought into 0 until [TILE_SIZE]. */
    fun wrapX(x: Double): Double {
        val wrapped = x % TILE_SIZE
        return if (wrapped < 0) wrapped + TILE_SIZE else wrapped
    }

    /** Screen pixels per world unit at [zoom]. */
    fun scale(zoom: Double): Double = 2.0.pow(zoom)
}
