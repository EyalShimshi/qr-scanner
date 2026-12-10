package io.github.eyalshimshi.qrscanner.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryCodecTest {

    private fun record(id: Long, text: String, time: Long = id, source: ScanSource = ScanSource.CAMERA, starred: Boolean = false) =
        ScanRecord(id = id, text = text, format = "QR_CODE", time = time, source = source, starred = starred)

    @Test
    fun encodesAndDecodesNewestFirst() {
        val scans = listOf(
            record(1, "old"),
            ScanRecord(id = 3, text = "\u05E9\u05DC\u05D5\u05DD \"quoted\"\n", format = "DATA_MATRIX", time = 3, source = ScanSource.IMAGE, starred = true, bytesHex = "00ff"),
            record(2, "middle"),
        )
        val decoded = HistoryCodec.decode(HistoryCodec.encode(scans))
        assertEquals(listOf(3L, 2L, 1L), decoded.map { it.id })
        assertEquals(scans[1], decoded[0])
    }

    @Test
    fun readsOlderAndNewerFiles() {
        val decoded = HistoryCodec.decode(
            """{"version":2,"future":true,"scans":[{"id":5,"text":"hi","time":5,"format":"NEW_FORMAT","source":"SOMEWHERE","extra":1}]}""",
        )
        assertEquals("hi", decoded.single().text)
        assertEquals(ScanSource.CAMERA, decoded.single().source)
        assertEquals("OTHER", decoded.single().barcodeFormat.name)
    }

    @Test(expected = IllegalArgumentException::class)
    fun brokenFilesThrow() {
        HistoryCodec.decode("{\"scans\": [")
    }

    @Test
    fun rescanningTheNewestCodeMovesItUp() {
        val list = listOf(record(10, "a", time = 10_000))
        val (merged, entry) = HistoryCodec.add(list, record(20, "a", time = 40_000))
        assertEquals(1, merged.size)
        assertEquals(10L, entry.id)
        assertEquals(40_000L, entry.time)

        val (added, _) = HistoryCodec.add(list, record(20, "a", time = 10_000 + HistoryCodec.MERGE_WINDOW_MS + 1))
        assertEquals(2, added.size)

        val (fromImage, _) = HistoryCodec.add(list, record(20, "a", time = 20_000, source = ScanSource.IMAGE))
        assertEquals(2, fromImage.size)
    }

    @Test
    fun creatingTheSameCodeAgainReusesItsEntry() {
        val list = listOf(record(3, "x"), record(2, "made", source = ScanSource.CREATED, starred = true), record(1, "y"))
        val (result, entry) = HistoryCodec.add(list, record(4, "made", time = 4, source = ScanSource.CREATED))
        assertEquals(listOf(2L, 3L, 1L), result.map { it.id })
        assertTrue(entry.starred)
    }

    @Test
    fun aFullHistoryDropsTheOldestUnstarredEntry() {
        val full = (HistoryCodec.MAX_ENTRIES downTo 1).map { record(it.toLong(), "code $it", starred = it == 1) }
        val newest = record(HistoryCodec.MAX_ENTRIES + 1L, "new")
        val (result, entry) = HistoryCodec.add(full, newest)
        assertSame(newest, entry)
        assertEquals(HistoryCodec.MAX_ENTRIES, result.size)
        assertTrue(result.any { it.id == 1L })
        assertFalse(result.any { it.id == 2L })
    }
}
