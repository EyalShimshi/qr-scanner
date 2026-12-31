package io.github.eyalshimshi.qrscanner.map

/**
 * When the maps ask again (SPEC.md D-42). MapLibre drops a tile whose download failed and doesn't ask
 * for it again while the style stays, so one broken download on mobile data leaves a hole for good.
 * The maps' HTTP client tries a request again first ([again], [pause]); holes that are left anyway are
 * filled by loading the map's tiles again ([MapLoad]). Pure, so it's unit-tested.
 */
object MapRetry {
    /** Tries per request, the first included. */
    const val ATTEMPTS = 3

    /**
     * Whether a request goes again after try [attempt] (from 1) ended with HTTP [code], or with no
     * answer at all (null: the connection failed, broke off or timed out). A server that's busy or
     * failing is asked again; a clear answer (a tile, or one that doesn't exist) is kept.
     */
    fun again(attempt: Int, code: Int?): Boolean =
        attempt < ATTEMPTS && (code == null || code == 408 || code == 429 || code in 500..599)

    /** The wait before try [attempt] + 1: 0.4 s, then 1.2 s. */
    fun pause(attempt: Int): Long = if (attempt <= 1) 400L else 1_200L
}
