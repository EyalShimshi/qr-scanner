package io.github.eyalshimshi.qrscanner.backup

import io.github.eyalshimshi.qrscanner.data.ScanPlace
import io.github.eyalshimshi.qrscanner.data.ScanRecord
import io.github.eyalshimshi.qrscanner.data.ScanSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class BackupFormatTest {

    private val backup = BackupFile(
        createdAt = 1_767_000_000_000,
        appVersion = "0.4.16",
        settings = BackupSettings(themeMode = "DARK", dynamicColor = false, accentColor = 0xFF006A60.toInt(), scanPlaces = true),
        scans = listOf(
            ScanRecord(id = 2, text = "WIFI:T:WPA;S:Home \"Net\" {5G};P:x;;", format = "QR_CODE", time = 2, starred = true, place = ScanPlace(32.0779, 34.774, 12.5f)),
            ScanRecord(id = 1, text = "\u05E9\u05DC\u05D5\u05DD", format = "DATA_MATRIX", time = 1, source = ScanSource.IMAGE),
        ),
    )

    @Test
    fun aBackupReadsBackAsItWasWritten() {
        assertEquals(backup, BackupFormat.decode(BackupFormat.encode(backup)))
    }

    @Test
    fun whatsLeftAfterTheEndIsIgnored() {
        // A storage app that rewrites without cutting off the old end leaves part of a longer backup behind.
        val text = BackupFormat.encode(backup) + "\n,\"scans\":[{\"id\":9}]}}"
        assertEquals(backup, BackupFormat.decode(text))
        assertEquals(backup, BackupFormat.decode("\uFEFF  " + BackupFormat.encode(backup)))
    }

    @Test
    fun aHistoryFileRestoresToo() {
        val decoded = BackupFormat.decode("""{"version":1,"scans":[{"id":7,"text":"hi","time":7,"place":{"latitude":95.0,"longitude":1.0}}]}""")
        assertEquals("hi", decoded.scans.single().text)
        assertNull(decoded.scans.single().place)
        assertNull(decoded.settings)
    }

    @Test
    fun otherFilesAreNotBackups() {
        for (text in listOf("", "hello", "[1,2]", """{"name":"x"}""", """{"kind":"other-app","scans":[]}""", """{"kind":"qr-scanner-backup","scans":[{"id":1}]}""", "{\"kind\":")) {
            try {
                BackupFormat.decode(text)
                fail("Read as a backup: $text")
            } catch (e: NotABackupException) {
                // Expected.
            }
        }
    }

    @Test
    fun theFingerprintChangesOnlyWithWhatsInside() {
        val fingerprint = BackupFormat.fingerprint(backup)
        assertEquals(fingerprint, BackupFormat.fingerprint(backup.copy(createdAt = 5, appVersion = "0.4.99")))
        assertNotEquals(fingerprint, BackupFormat.fingerprint(backup.copy(scans = backup.scans.map { it.copy(starred = false) })))
        assertNotEquals(fingerprint, BackupFormat.fingerprint(backup.copy(settings = backup.settings?.copy(themeMode = "LIGHT"))))
    }
}
