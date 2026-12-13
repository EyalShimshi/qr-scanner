package io.github.eyalshimshi.qrscanner.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapTest {

    @Test
    fun tilesMatchOpenStreetMapsNumbering() {
        // Tel Aviv at zoom 10 is tile 610/415 (the slippy-map formulas).
        assertEquals(610, TileMath.tileIndex(TileMath.x(34.78), 10))
        assertEquals(415, TileMath.tileIndex(TileMath.y(32.08), 10))
        assertEquals(0, TileMath.tileIndex(TileMath.x(-180.0), 3))
        assertEquals(7, TileMath.wrapTile(-1, 3))
        assertEquals(0, TileMath.wrapTile(8, 3))
    }

    @Test
    fun coordinatesGoThereAndBack() {
        assertEquals(32.08, TileMath.latitude(TileMath.y(32.08)), 1e-9)
        assertEquals(-122.42, TileMath.longitude(TileMath.x(-122.42)), 1e-9)
        // The map repeats east and west.
        assertEquals(170.0, TileMath.longitude(TileMath.x(-190.0)), 1e-9)
        assertEquals(TileMath.MAX_LATITUDE, TileMath.latitude(TileMath.y(89.0)), 1e-6)
    }

    @Test
    fun tilesAreKeptAtLeastAWeek() {
        val now = 1_000_000L
        val week = 7L * 24 * 60 * 60 * 1000
        assertEquals(now + week, TileMath.expiresAt(now, "max-age=3600", 0L))
        assertEquals(now + 30L * 24 * 60 * 60 * 1000, TileMath.expiresAt(now, "public, max-age=2592000", 0L))
        assertEquals(now + 9 * week, TileMath.expiresAt(now, null, now + 9 * week))
        assertEquals(now + week, TileMath.expiresAt(now, null, 0L))
    }

    @Test
    fun dragging() {
        val state = MapState(128.0, 128.0, 4.0)
        // Dragging the map 160 px right and down moves its center 10 world units up and left (2^4 px each).
        state.transform(0f, 0f, 160f, 160f, 1f)
        assertEquals(118.0, state.centerX, 1e-9)
        assertEquals(118.0, state.centerY, 1e-9)
    }

    @Test
    fun pinchingZoomsAroundTheFingers() {
        val state = MapState(100.0, 120.0, 5.0)
        val focusX = 300f
        val focusY = -200f
        val worldX = state.centerX + focusX / TileMath.scale(state.zoom)
        val worldY = state.centerY + focusY / TileMath.scale(state.zoom)
        state.transform(focusX, focusY, 0f, 0f, 2f)
        assertEquals(6.0, state.zoom, 1e-9)
        assertEquals(worldX, state.centerX + focusX / TileMath.scale(state.zoom), 1e-9)
        assertEquals(worldY, state.centerY + focusY / TileMath.scale(state.zoom), 1e-9)
    }

    @Test
    fun thePolesStayOffTheScreen() {
        val state = MapState(128.0, 1.0, 3.0)
        state.viewHeight = 800f
        assertEquals(800.0 / 2 / 8, state.centerY, 1e-9)
    }

    @Test
    fun zoomedOutTheWorldStillFillsTheViewsHeight() {
        val state = MapState.world()
        state.viewHeight = 2400f
        // 2400 px of map is the world 9.4 times 256 px tall: zoom log2(9.375).
        assertEquals(3.2288, state.zoom, 1e-3)
        state.transform(0f, 0f, 0f, 0f, 0.5f)
        assertEquals(3.2288, state.zoom, 1e-3)
        // The whole world fills the height exactly, so its middle is the equator.
        assertEquals(0.0, state.latitude, 1e-6)
    }

    @Test
    fun visibleTilesStartInTheMiddle() {
        val state = MapState(TileMath.x(34.78), TileMath.y(32.08), 10.0)
        val tiles = state.visibleTiles(1080, 2000)
        assertEquals(TileKey(10, 610, 415), tiles.first())
        assertTrue(tiles.size in 20..80)
        assertEquals(tiles.size, tiles.toSet().size)
    }
}
