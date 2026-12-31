package io.github.eyalshimshi.qrscanner.map

/**
 * What a map's tiles are doing, from MapLibre's news of each one (SPEC.md D-42): whether the map is
 * whole, still coming, or has holes to fill by loading it again. MapLibre counts a tile whose download
 * failed as done, so a map it calls fully drawn can have holes, and it never asks for that tile again
 * while the style stays. A tile that came from the phone's cache and then failed to be checked online
 * keeps its picture, so it isn't a hole. Pure, so it's unit-tested.
 */
class MapLoad {
    enum class News { ASKED, CAME, FAILED, CANCELLED }

    private val came = HashSet<String>()
    private val failed = HashSet<String>()

    /** Tiles asked of the network and not in yet, with when they were asked. */
    private val asked = HashMap<String, Long>()
    private var styleFailed = false

    /** Tiles that came since the style was (last) set. */
    var loaded = 0
        private set

    /** A style was set: what was heard before was of the last one. */
    fun start() {
        came.clear()
        failed.clear()
        asked.clear()
        styleFailed = false
        loaded = 0
    }

    fun tile(news: News, id: String, now: Long) {
        when (news) {
            News.ASKED -> asked[id] = now
            News.CAME -> {
                if (came.add(id)) loaded++
                failed -= id
                asked -= id
            }
            News.FAILED -> {
                asked -= id
                if (id !in came) failed += id
            }
            News.CANCELLED -> asked -= id
        }
    }

    /** The map couldn't load its style or a source's description (no connection, or a server error). */
    fun styleFailed() {
        styleFailed = true
    }

    /**
     * MapLibre drew the view fully: every tile it needs came or failed. Tiles still asked for aren't on
     * screen any more (MapLibre stops their downloads without a word when the view moves on).
     */
    fun drawn() {
        asked.clear()
    }

    val holes: Int get() = failed.size

    /**
     * Whether nothing is on its way. MapLibre says nothing of a tile it stops wanting (the camera moved
     * on), so one asked [IN_FLIGHT_MS] ago no longer counts.
     */
    fun settled(now: Long): Boolean = asked.values.none { now - it < IN_FLIGHT_MS }

    /** Whether the map should be loaded again: it has holes, or no style, and nothing more is coming. */
    fun broken(now: Long): Boolean = (failed.isNotEmpty() || styleFailed) && settled(now)

    /** Whether the map on screen is whole: tiles came, none failed, and none are on their way. */
    fun whole(now: Long): Boolean = loaded > 0 && failed.isEmpty() && !styleFailed && settled(now)

    companion object {
        /** Longer than the maps' HTTP client takes to give up on a tile ([MapRetry], its timeouts). */
        const val IN_FLIGHT_MS = 60_000L

        /** The wait before loading the map again after [tries] tries in a row: 2, 4 and 8 s, then every 15 s. */
        fun pause(tries: Int): Long = (2_000L shl tries.coerceIn(0, 3)).coerceAtMost(15_000L)

        /** A tile of one source: MapLibre's (overscaled) tile ID. */
        fun id(source: String, x: Int, y: Int, z: Int, wrap: Int, overscaledZ: Int): String = "$source/$overscaledZ/$wrap/$z/$x/$y"
    }
}
