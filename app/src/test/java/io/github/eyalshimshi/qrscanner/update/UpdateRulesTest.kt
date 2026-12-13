package io.github.eyalshimshi.qrscanner.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateRulesTest {

    private fun release(tag: String, name: String, asset: String, url: String = UpdateRules.DOWNLOAD_PREFIX + "$tag/$asset", size: Long = 9_800_000, draft: Boolean = false) = """
        {"tag_name": "$tag", "name": "$name", "draft": $draft, "prerelease": true,
         "html_url": "https://github.com/EyalShimshi/qr-scanner/releases/tag/$tag",
         "assets": [
           {"name": "mapping-1.zip", "size": 100, "browser_download_url": "${UpdateRules.DOWNLOAD_PREFIX}$tag/mapping-1.zip"},
           {"name": "$asset", "size": $size, "browser_download_url": "$url"}
         ]}
    """.trimIndent()

    @Test
    fun theNewestBuildWithItsApkWins() {
        val json = "[" + listOf(
            release("build-12", "QR Scanner 0.3.12", "qr-scanner-12.apk"),
            release("build-14", "QR Scanner 0.3.14", "qr-scanner-14.apk", draft = true),
            release("build-13", "QR Scanner 0.3.13", "qr-scanner-13.apk"),
            release("v1.0.0", "QR Scanner v1.0.0", "qr-scanner-v1.0.0.apk"),
        ).joinToString(",") + "]"
        val newest = UpdateRules.newest(json)!!
        assertEquals(13, newest.build)
        assertEquals("0.3.13", newest.versionName)
        assertEquals(UpdateRules.DOWNLOAD_PREFIX + "build-13/qr-scanner-13.apk", UpdateRules.downloadUrl(newest))
        assertTrue(UpdateRules.isNewer(newest, 12))
        assertFalse(UpdateRules.isNewer(newest, 13))
    }

    @Test
    fun onlyOurOwnFilesAreOffered() {
        // Another build's file, a file elsewhere, and an oversized one are all skipped.
        assertNull(UpdateRules.newest("[" + release("build-9", "QR Scanner 0.3.9", "qr-scanner-8.apk") + "]"))
        assertNull(UpdateRules.newest("[" + release("build-9", "QR Scanner 0.3.9", "qr-scanner-9.apk", url = "https://example.com/qr-scanner-9.apk") + "]"))
        assertNull(UpdateRules.newest("[" + release("build-9", "QR Scanner 0.3.9", "qr-scanner-9.apk", size = 200L * 1024 * 1024) + "]"))
        assertFalse(UpdateRules.isOurDownload(UpdateRules.DOWNLOAD_PREFIX + "../../evil/app.apk"))
        assertNull(UpdateRules.newest("not json"))
        assertNull(UpdateRules.newest("{\"message\": \"API rate limit exceeded\"}"))
    }

    @Test
    fun versionNames() {
        assertEquals("0.3.12", UpdateRules.versionName("QR Scanner 0.3.12", 12))
        assertEquals("build 7", UpdateRules.versionName(null, 7))
        assertEquals("build 7", UpdateRules.versionName("QR Scanner", 7))
        assertEquals(12, UpdateRules.buildNumber("build-12"))
        assertNull(UpdateRules.buildNumber("v1.0.0"))
    }

    @Test
    fun checksAreDailyAndWaitAfterAFailure() {
        val hour = 60L * 60 * 1000
        assertTrue(UpdateRules.dueForCheck(0L, 100 * hour))
        assertFalse(UpdateRules.dueForCheck(10 * hour, 20 * hour))
        assertTrue(UpdateRules.dueForCheck(10 * hour, 34 * hour))
        // The clock went back.
        assertTrue(UpdateRules.dueForCheck(50 * hour, 20 * hour))
        assertFalse(UpdateRules.dueForCheck(0L, 100 * hour, lastFailureMs = 100 * hour - hour / 2))
        assertTrue(UpdateRules.dueForCheck(0L, 100 * hour, lastFailureMs = 98 * hour))
    }
}
