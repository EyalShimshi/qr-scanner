package io.github.eyalshimshi.qrscanner.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapMarkersTest {

    private fun point(id: Long, latitude: Double, longitude: Double) = MapPoint(id, TileMath.x(longitude), TileMath.y(latitude))

    // Tel Aviv's Dizengoff Square, a spot 30 m away, and Jerusalem's old city, about 55 km away.
    private val dizengoff = point(1, 32.0779, 34.7740)
    private val nearby = point(2, 32.0781, 34.7743)
    private val jerusalem = point(3, 31.7767, 35.2345)

    @Test
    fun markersThatWouldOverlapMerge() {
        // Zoomed out, all three are within 48 px of each other; at street level, none are.
        val country = MapMarkers.cluster(listOf(dizengoff, nearby, jerusalem), zoom = 4.0, cellPixels = 48.0)
        assertEquals(1, country.size)
        assertEquals(listOf(1L, 2L, 3L), country[0].ids)
        val city = MapMarkers.cluster(listOf(dizengoff, nearby, jerusalem), zoom = 10.0, cellPixels = 48.0)
        assertEquals(listOf(listOf(1L, 2L), listOf(3L)), city.map { it.ids })
        val street = MapMarkers.cluster(listOf(dizengoff, nearby, jerusalem), zoom = 19.0, cellPixels = 48.0)
        assertEquals(3, street.size)
    }

    @Test
    fun aGroupSitsAtItsMembersAverage() {
        val group = MapMarkers.cluster(listOf(dizengoff, nearby), zoom = 12.0, cellPixels = 48.0).single()
        assertEquals((dizengoff.x + nearby.x) / 2, group.x, 1e-12)
        assertEquals((dizengoff.y + nearby.y) / 2, group.y, 1e-12)
    }

    @Test
    fun theViewFitsEveryPlace() {
        val points = listOf(dizengoff, jerusalem)
        val (x, y, zoom) = MapMarkers.fit(points, width = 1080, height = 1800, padding = 96f, minZoom = 2.0, maxZoom = 16.0)!!
        assertEquals((dizengoff.x + jerusalem.x) / 2, x, 1e-12)
        assertEquals((dizengoff.y + jerusalem.y) / 2, y, 1e-12)
        // At that zoom both places are inside the view, clear of the padding.
        val scale = TileMath.scale(zoom)
        for (p in points) {
            assertTrue(kotlin.math.abs(p.x - x) * scale <= 1080 / 2.0 - 96 + 1e-6)
            assertTrue(kotlin.math.abs(p.y - y) * scale <= 1800 / 2.0 - 96 + 1e-6)
        }
        // One place, or places at one spot, get the closest zoom allowed.
        assertEquals(16.0, MapMarkers.fit(listOf(dizengoff), 1080, 1800, 96f, 2.0, 16.0)!!.third, 0.0)
        assertNull(MapMarkers.fit(emptyList(), 1080, 1800, 96f, 2.0, 16.0))
    }
}
