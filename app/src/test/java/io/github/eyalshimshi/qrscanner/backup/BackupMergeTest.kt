package io.github.eyalshimshi.qrscanner.backup

import io.github.eyalshimshi.qrscanner.data.HistoryCodec
import io.github.eyalshimshi.qrscanner.data.ScanPlace
import io.github.eyalshimshi.qrscanner.data.ScanRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupMergeTest {

    private fun scan(id: Long, text: String, time: Long = id, starred: Boolean = false, place: ScanPlace? = null) =
        ScanRecord(id = id, text = text, format = "QR_CODE", time = time, starred = starred, place = place)

    private val here = ScanPlace(32.0779, 34.774, 12.5f)

    @Test
    fun newScansAreAddedAndKnownOnesAreNot() {
        val existing = listOf(scan(2, "b"), scan(1, "a"))
        val merged = BackupMerge.merge(existing, listOf(scan(1, "a"), scan(3, "c")))
        assertEquals(1, merged.added)
        assertEquals(listOf("c", "b", "a"), merged.records.map { it.text })
        // Restoring the same backup again adds nothing.
        assertEquals(0, BackupMerge.merge(merged.records, listOf(scan(1, "a"), scan(3, "c"))).added)
    }

    @Test
    fun aKnownScanTakesTheBackupsStarAndPlace() {
        val merged = BackupMerge.merge(listOf(scan(1, "a")), listOf(scan(1, "a", starred = true, place = here)))
        assertEquals(0, merged.added)
        assertTrue(merged.records.single().starred)
        assertEquals(here, merged.records.single().place)
        // A place already there stays.
        val elsewhere = ScanPlace(31.7767, 35.2345, 20f)
        assertEquals(elsewhere, BackupMerge.merge(listOf(scan(1, "a", place = elsewhere)), listOf(scan(1, "a", place = here))).records.single().place)
    }

    @Test
    fun aTakenIdIsReplaced() {
        // Another scan on another phone, made at another time, happened to get the same id.
        val merged = BackupMerge.merge(listOf(scan(5, "here", time = 5)), listOf(scan(5, "there", time = 4), scan(6, "next", time = 6)))
        assertEquals(2, merged.added)
        assertEquals(3, merged.records.map { it.id }.toSet().size)
        assertEquals(5L, merged.records.single { it.text == "here" }.id)
    }

    @Test
    fun theHistoryStaysWithinItsLimit() {
        val existing = (1..HistoryCodec.MAX_ENTRIES.toLong()).map { scan(it + 100, "s$it", time = it + 100) }.reversed()
        val incoming = listOf(scan(1, "old starred", starred = true), scan(2, "old"), scan(100_000, "new", time = 100_000))
        val merged = BackupMerge.merge(existing, incoming)
        assertEquals(HistoryCodec.MAX_ENTRIES, merged.records.size)
        val texts = merged.records.map { it.text }.toSet()
        assertTrue("new" in texts)
        assertTrue("old starred" in texts)
        // The oldest unstarred scans made room.
        assertFalse("old" in texts)
        assertFalse("s1" in texts)
        assertEquals(2, merged.added)
    }
}
