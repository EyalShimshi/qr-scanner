package io.github.eyalshimshi.qrscanner.map

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh

/**
 * Web Mercator, as OpenStreetMap's tiles use it. Positions are "world" coordinates: the whole map is
 * one [TILE_SIZE]-pixel square at zoom 0, x growing east and y south; at zoom z each world unit is
 * 2^z screen pixels.
 */
object TileMath {
    const val TILE_SIZE = 256

    /** The map is square: latitudes beyond this aren't drawn. */
    const val MAX_LATITUDE = 85.05112878

    const val MIN_ZOOM = 2.0

    /** OpenStreetMap's standard tiles go to zoom 19. */
    const val MAX_ZOOM = 19.0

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

    /** The tile column or row holding world coordinate [world] at whole zoom [z]. */
    fun tileIndex(world: Double, z: Int): Int = floor(world * (1 shl z) / TILE_SIZE).toInt()

    /** Tile column [x] brought into the 2^[z] columns that exist. */
    fun wrapTile(x: Int, z: Int): Int {
        val n = 1 shl z
        return ((x % n) + n) % n
    }

    /** Tiles are kept at least this long: the tile policy's minimum when headers can't be read. */
    const val MIN_KEEP_MS = 7L * 24 * 60 * 60 * 1000

    /**
     * When a tile downloaded at [nowMs] has to be checked again: the server's max-age, else its
     * Expires date, but never sooner than a week, so OpenStreetMap's donated servers are asked less.
     */
    fun expiresAt(nowMs: Long, cacheControl: String?, expiresMs: Long): Long {
        val maxAge = cacheControl?.let { Regex("""max-age=(\d+)""").find(it)?.groupValues?.get(1)?.toLongOrNull() }
        val server = when {
            maxAge != null -> nowMs + maxAge * 1000
            expiresMs > 0 -> expiresMs
            else -> 0L
        }
        return maxOf(server, nowMs + MIN_KEEP_MS)
    }
}
