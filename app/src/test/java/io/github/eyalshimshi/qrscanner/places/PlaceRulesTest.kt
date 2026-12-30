package io.github.eyalshimshi.qrscanner.places

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceRulesTest {

    @Test
    fun aRecentExactReadingIsTheScansPlaceAtOnce() {
        assertTrue(PlaceRules.usableAtOnce(ageMs = 5_000, accuracy = 12f, precise = true))
        // Too old, too rough, or of unknown accuracy: ask Android for a new reading.
        assertFalse(PlaceRules.usableAtOnce(ageMs = 90_000, accuracy = 12f, precise = true))
        assertFalse(PlaceRules.usableAtOnce(ageMs = 5_000, accuracy = 1_500f, precise = true))
        assertFalse(PlaceRules.usableAtOnce(ageMs = 5_000, accuracy = null, precise = true))
        // A reading from the future (a clock problem) isn't trusted.
        assertFalse(PlaceRules.usableAtOnce(ageMs = -1, accuracy = 12f, precise = true))
    }

    @Test
    fun approximateLocationIsAsExactAsItGets() {
        // With only approximate location allowed, Android rounds every reading to about 2 km.
        assertTrue(PlaceRules.usableAtOnce(ageMs = 5_000, accuracy = 2_000f, precise = false))
        assertFalse(PlaceRules.usableAtOnce(ageMs = 90_000, accuracy = 2_000f, precise = false))
    }

    @Test
    fun aNewReadingBelongsToTheScansWaitingForIt() {
        assertTrue(PlaceRules.belongsTo(scanAt = 100_000, readingAt = 104_000))
        // Taken a little before the scan (Android had it already), it still counts…
        assertTrue(PlaceRules.belongsTo(scanAt = 100_000, readingAt = 70_000))
        // …but not from long before, nor after the scan stopped waiting.
        assertFalse(PlaceRules.belongsTo(scanAt = 100_000, readingAt = 30_000))
        assertFalse(PlaceRules.belongsTo(scanAt = 100_000, readingAt = 150_000))
    }
}
