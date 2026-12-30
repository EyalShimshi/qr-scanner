package io.github.eyalshimshi.qrscanner.places

/** When a location reading is where a scan happened (SPEC.md D-38). Pure, so it's unit-tested. */
object PlaceRules {

    /** A reading at most this old (on Android's elapsed-time clock) is still where the phone is. */
    const val FRESH_MS = 60_000L

    /** With precise location allowed, a stored reading less exact than this asks Android for a new one. */
    const val GOOD_ACCURACY_M = 100f

    /** A scan waits at most this long for a new reading (Android itself gives up after about 30 s). */
    const val WAIT_MS = 40_000L

    /**
     * Whether a stored reading [ageMs] old, [accuracy] meters exact (null: unknown), can be a scan's
     * place at once. With only approximate location allowed ([precise] false), any fresh reading can.
     */
    fun usableAtOnce(ageMs: Long, accuracy: Float?, precise: Boolean): Boolean =
        ageMs in 0..FRESH_MS && (!precise || (accuracy != null && accuracy <= GOOD_ACCURACY_M))

    /** Whether a reading taken at [readingAt] is the place of a scan made at [scanAt] (milliseconds, one clock). */
    fun belongsTo(scanAt: Long, readingAt: Long): Boolean = readingAt - scanAt in -FRESH_MS..WAIT_MS
}
