package io.github.eyalshimshi.qrscanner.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlSafetyTest {

    private fun warnings(url: String) = UrlSafety.check(url).warnings

    @Test
    fun plainHttpsLinkIsQuiet() {
        val report = UrlSafety.check("https://www.example.com/a?b=c")
        assertTrue(report.warnings.isEmpty())
        assertEquals("www.example.com", report.host)
        assertNull(report.app)
    }

    @Test
    fun warnsAboutRiskyLinks() {
        assertEquals(listOf(UrlWarning.NOT_ENCRYPTED), warnings("http://example.com"))
        assertTrue(UrlWarning.NUMERIC_HOST in warnings("https://192.168.1.1/login"))
        assertTrue(UrlWarning.NUMERIC_HOST in warnings("https://2130706433/"))
        assertTrue(UrlWarning.NUMERIC_HOST in warnings("https://[::1]/"))
        assertEquals(listOf(UrlWarning.SHORTENER), warnings("https://bit.ly/3abc"))
        assertEquals(listOf(UrlWarning.UNUSUAL_PORT), warnings("https://example.com:8443/"))
        assertTrue(warnings("https://example.com:443/").isEmpty())
        assertEquals(listOf(UrlWarning.LONG), warnings("https://example.com/" + "a".repeat(300)))
    }

    @Test
    fun userInfoHidesTheRealHost() {
        val report = UrlSafety.check("https://paypal.com@evil.example/pay")
        assertEquals(listOf(UrlWarning.USER_INFO), report.warnings)
        assertEquals("evil.example", report.host)
    }

    @Test
    fun lookalikeLettersShowTheOtherForm() {
        val unicode = UrlSafety.check("https://\u0430pple.com/")
        assertTrue(UrlWarning.LOOKALIKE in unicode.warnings)
        assertEquals("xn--pple-43d.com", unicode.otherHost)

        val punycode = UrlSafety.check("https://xn--pple-43d.com/")
        assertTrue(UrlWarning.LOOKALIKE in punycode.warnings)
        assertEquals("\u0430pple.com", punycode.otherHost)
    }

    @Test
    fun hiddenCharactersAreRemoved() {
        val report = UrlSafety.check("https://exam\u200Bple.com/\u202Egpj.exe")
        assertEquals(listOf(UrlWarning.HIDDEN_CHARACTERS), report.warnings)
        assertEquals("https://example.com/gpj.exe", report.url)
    }

    @Test
    fun knowsAppsThatOpenTheirLinks() {
        assertEquals(KnownApp.WHATSAPP, UrlSafety.check("https://wa.me/972501234567").app)
        assertEquals(KnownApp.YOUTUBE, UrlSafety.check("https://www.youtube.com/watch?v=x").app)
        assertEquals(KnownApp.GOOGLE_MAPS, UrlSafety.check("https://maps.app.goo.gl/abc").app)
        assertNotNull(UrlSafety.check("https://play.google.com/store/apps/details?id=x").app)
        assertNull(UrlSafety.check("https://play.google.com/store/movies").app)
    }
}
