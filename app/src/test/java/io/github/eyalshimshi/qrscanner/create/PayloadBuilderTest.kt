package io.github.eyalshimshi.qrscanner.create

import io.github.eyalshimshi.qrscanner.content.ContactContent
import io.github.eyalshimshi.qrscanner.content.ContentParser
import io.github.eyalshimshi.qrscanner.content.EmailContent
import io.github.eyalshimshi.qrscanner.content.EventContent
import io.github.eyalshimshi.qrscanner.content.GeoContent
import io.github.eyalshimshi.qrscanner.content.ParsedContent
import io.github.eyalshimshi.qrscanner.content.PhoneContent
import io.github.eyalshimshi.qrscanner.content.SmsContent
import io.github.eyalshimshi.qrscanner.content.TextContent
import io.github.eyalshimshi.qrscanner.content.UrlContent
import io.github.eyalshimshi.qrscanner.content.WifiContent
import io.github.eyalshimshi.qrscanner.content.WifiSecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Every payload Create makes must read back as the same content (SPEC-04 §4). */
class PayloadBuilderTest {

    private val zone: ZoneId = ZoneId.of("Asia/Jerusalem")

    private inline fun <reified T : ParsedContent> roundTrip(template: Template, vararg values: Pair<String, String>): T {
        val check = PayloadBuilder.build(template, values.toMap(), zone)
        assertTrue("$template should be valid: $check", check.isValid)
        val parsed = ContentParser.parse(check.content!!, template.format, zone = zone)
        assertTrue("Expected ${T::class.simpleName} for \"${check.content}\" but got $parsed", parsed is T)
        return parsed as T
    }

    @Test
    fun textAndLink() {
        assertEquals(TextContent("Hello, world"), roundTrip<TextContent>(Template.TEXT, Field.TEXT to "Hello, world"))
        assertEquals("https://example.com/a", roundTrip<UrlContent>(Template.LINK, Field.URL to " example.com/a ").url)
        assertEquals("http://example.com", PayloadBuilder.link("http://example.com"))
    }

    @Test
    fun wifiKeepsSpecialCharacters() {
        val wifi = roundTrip<WifiContent>(
            Template.WIFI,
            Field.SSID to "My;Net, \"5G\"",
            Field.PASSWORD to "pa:ss\\word;1",
            Field.SECURITY to WifiSecurity.WPA3.name,
            Field.HIDDEN to "true",
        )
        assertEquals(WifiContent("My;Net, \"5G\"", "pa:ss\\word;1", WifiSecurity.WPA3, hidden = true), wifi)
    }

    @Test
    fun openWifiHasNoPassword() {
        val wifi = roundTrip<WifiContent>(Template.WIFI, Field.SSID to "Cafe", Field.SECURITY to WifiSecurity.OPEN.name, Field.PASSWORD to "x")
        assertEquals(WifiSecurity.OPEN, wifi.security)
        assertNull(wifi.password)
    }

    @Test
    fun wifiChecksThePassword() {
        val short = PayloadBuilder.build(Template.WIFI, mapOf(Field.SSID to "Net", Field.PASSWORD to "1234567"))
        assertEquals(InputError.WIFI_PASSWORD_LENGTH, short.error)
        assertEquals(Field.PASSWORD, short.field)
        val wep = PayloadBuilder.build(Template.WIFI, mapOf(Field.SSID to "Net", Field.SECURITY to WifiSecurity.WEP.name))
        assertEquals(InputError.REQUIRED, wep.error)
        assertNull(PayloadBuilder.build(Template.WIFI, emptyMap()).content)
    }

    @Test
    fun contact() {
        val contact = roundTrip<ContactContent>(
            Template.CONTACT,
            Field.FIRST_NAME to "Dana",
            Field.LAST_NAME to "Cohen",
            Field.PHONE to "+972 50 123 4567",
            Field.EMAIL to "dana@example.com",
            Field.COMPANY to "Acme; Sons, Inc.",
            Field.JOB_TITLE to "CEO",
            Field.ADDRESS to "1 Main St, Tel Aviv",
            Field.WEBSITE to "https://example.com",
            Field.NOTE to "Line 1\nLine 2",
        )
        assertEquals(
            ContactContent(
                name = "Dana Cohen",
                organization = "Acme; Sons, Inc.",
                title = "CEO",
                phones = listOf("+972 50 123 4567"),
                emails = listOf("dana@example.com"),
                addresses = listOf("1 Main St, Tel Aviv"),
                urls = listOf("https://example.com"),
                note = "Line 1\nLine 2",
                birthday = null,
            ),
            contact,
        )
    }

    @Test
    fun hebrewContact() {
        val contact = roundTrip<ContactContent>(Template.CONTACT, Field.FIRST_NAME to "\u05D3\u05E0\u05D4", Field.LAST_NAME to "\u05DB\u05D4\u05DF")
        assertEquals("\u05D3\u05E0\u05D4 \u05DB\u05D4\u05DF", contact.name)
    }

    @Test
    fun email() {
        val email = roundTrip<EmailContent>(
            Template.EMAIL,
            Field.TO to "a@example.com; b@example.com",
            Field.SUBJECT to "Hi & welcome?",
            Field.BODY to "Line 1\nLine 2 = 100%",
        )
        assertEquals(listOf("a@example.com", "b@example.com"), email.to)
        assertEquals("Hi & welcome?", email.subject)
        assertEquals("Line 1\nLine 2 = 100%", email.body)
    }

    @Test
    fun phoneAndSms() {
        assertEquals(PhoneContent("+97250-123-4567"), roundTrip<PhoneContent>(Template.PHONE, Field.NUMBER to "+972 50-123-4567"))
        assertEquals(
            SmsContent("+15551234567", "Meet at 10:30?"),
            roundTrip<SmsContent>(Template.SMS, Field.NUMBER to "+1 555 123 4567", Field.MESSAGE to "Meet at 10:30?"),
        )
    }

    @Test
    fun place() {
        assertEquals(
            GeoContent(32.0853, 34.7818, "Dizengoff (Center) & more", null),
            roundTrip<GeoContent>(Template.PLACE, Field.LATITUDE to "32.0853", Field.LONGITUDE to "34,7818", Field.LABEL to "Dizengoff (Center) & more"),
        )
        assertEquals(GeoContent(-33.8568, 151.2153, null, null), roundTrip<GeoContent>(Template.PLACE, Field.LATITUDE to "-33.8568", Field.LONGITUDE to "151.2153"))
        val bad = PayloadBuilder.build(Template.PLACE, mapOf(Field.LATITUDE to "91", Field.LONGITUDE to "0"))
        assertEquals(InputError.LATITUDE, bad.error)
    }

    @Test
    fun timedEvent() {
        val start = Instant.parse("2026-03-10T16:00:00Z").toEpochMilli()
        val end = Instant.parse("2026-03-10T17:30:00Z").toEpochMilli()
        val event = roundTrip<EventContent>(
            Template.EVENT,
            Field.TITLE to "Launch; party, v2",
            Field.START to start.toString(),
            Field.END to end.toString(),
            Field.LOCATION to "Tel Aviv",
            Field.DESCRIPTION to "Bring\nfriends",
        )
        assertEquals("Launch; party, v2", event.summary)
        assertEquals(start, event.start?.epochMillis)
        assertEquals(end, event.end?.epochMillis)
        assertEquals("Tel Aviv", event.location)
        assertEquals("Bring\nfriends", event.description)
    }

    @Test
    fun allDayEventCoversItsDays() {
        val start = LocalDate.of(2026, 4, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = LocalDate.of(2026, 4, 2).atStartOfDay(zone).toInstant().toEpochMilli()
        val event = roundTrip<EventContent>(
            Template.EVENT,
            Field.TITLE to "Holiday",
            Field.START to start.toString(),
            Field.END to end.toString(),
            Field.ALL_DAY to "true",
        )
        assertTrue(event.start!!.allDay)
        assertEquals(LocalDate.of(2026, 4, 1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), event.start!!.epochMillis)
        // iCalendar's DTEND is exclusive: the day after the last day.
        assertEquals(LocalDate.of(2026, 4, 3).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), event.end!!.epochMillis)
    }

    @Test
    fun eventEndingBeforeItStartsIsAnError() {
        val check = PayloadBuilder.build(Template.EVENT, mapOf(Field.TITLE to "x", Field.START to "2000", Field.END to "1000"))
        assertEquals(InputError.END_BEFORE_START, check.error)
        assertEquals(Field.END, check.field)
    }

    @Test
    fun sharedTextPicksATemplate() {
        assertEquals(Template.LINK, Template.forSharedText(" https://example.com "))
        assertEquals(Template.LINK, Template.forSharedText("www.example.com"))
        assertEquals(Template.TEXT, Template.forSharedText("see https://example.com"))
    }
}
