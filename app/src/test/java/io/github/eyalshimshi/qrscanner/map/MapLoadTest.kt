package io.github.eyalshimshi.qrscanner.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapLoadTest {

    @Test
    fun aFailedTileIsAHoleUntilItComes() {
        val load = MapLoad()
        load.start()
        load.tile(MapLoad.News.ASKED, "a", 0)
        load.tile(MapLoad.News.ASKED, "b", 0)
        load.tile(MapLoad.News.CAME, "a", 100)
        assertFalse("b is still coming", load.whole(200))
        load.tile(MapLoad.News.FAILED, "b", 300)
        assertEquals(1, load.holes)
        assertTrue(load.broken(300))
        assertFalse(load.whole(300))
        // Loaded again, it comes.
        load.start()
        load.tile(MapLoad.News.CAME, "a", 400)
        load.tile(MapLoad.News.CAME, "b", 400)
        assertTrue(load.whole(400))
        assertFalse(load.broken(400))
    }

    @Test
    fun aCachedTileThatFailsItsCheckOnlineKeepsItsPicture() {
        val load = MapLoad()
        load.tile(MapLoad.News.CAME, "a", 0)
        load.tile(MapLoad.News.ASKED, "a", 0)
        load.tile(MapLoad.News.FAILED, "a", 100)
        assertEquals(0, load.holes)
        assertTrue(load.whole(100))
    }

    @Test
    fun holesWaitForWhatsStillComing() {
        val load = MapLoad()
        load.tile(MapLoad.News.FAILED, "a", 0)
        load.tile(MapLoad.News.ASKED, "b", 0)
        assertFalse("b may still come", load.broken(1_000))
        // MapLibre says nothing of a tile it stopped wanting: after a while it no longer counts...
        assertTrue(load.broken(MapLoad.IN_FLIGHT_MS))
        // ...nor once MapLibre has drawn the view fully.
        load.tile(MapLoad.News.ASKED, "c", 2_000)
        assertFalse(load.broken(2_000))
        load.drawn()
        assertTrue(load.broken(2_000))
    }

    @Test
    fun aStyleThatCouldntLoadIsBrokenWithoutAnyTile() {
        val load = MapLoad()
        assertFalse(load.broken(0))
        load.styleFailed()
        assertTrue(load.broken(0))
        load.start()
        assertFalse(load.broken(0))
    }

    @Test
    fun loadsAgainLessAndLessOften() {
        assertEquals(listOf(2_000L, 4_000L, 8_000L, 15_000L, 15_000L), (0..4).map { MapLoad.pause(it) })
    }

    @Test
    fun requestsGoAgainOnlyWhenTheServerOrConnectionFailed() {
        assertTrue(MapRetry.again(1, null))
        assertTrue(MapRetry.again(1, 503))
        assertTrue(MapRetry.again(2, 429))
        assertFalse("a tile came", MapRetry.again(1, 200))
        assertFalse("a tile that doesn't exist", MapRetry.again(1, 404))
        assertFalse("the last try", MapRetry.again(MapRetry.ATTEMPTS, null))
    }
}
