package io.github.eyalshimshi.qrscanner.map

import org.junit.Assert.assertEquals
import org.junit.Test

class MapTest {

    @Test
    fun coordinatesGoThereAndBack() {
        assertEquals(32.08, TileMath.latitude(TileMath.y(32.08)), 1e-9)
        assertEquals(-122.42, TileMath.longitude(TileMath.x(-122.42)), 1e-9)
        // The map repeats east and west.
        assertEquals(170.0, TileMath.longitude(TileMath.x(-190.0)), 1e-9)
        assertEquals(TileMath.MAX_LATITUDE, TileMath.latitude(TileMath.y(89.0)), 1e-6)
    }

    @Test
    fun worldCoordinatesAreWebMercator() {
        // Tel Aviv: tile 610/415 at zoom 10 (the slippy-map formulas), so world units 152.5/103.75 or so.
        assertEquals(610, (TileMath.x(34.78) * 1024 / TileMath.TILE_SIZE).toInt())
        assertEquals(415, (TileMath.y(32.08) * 1024 / TileMath.TILE_SIZE).toInt())
        assertEquals(128.0, TileMath.y(0.0), 1e-9)
    }
}