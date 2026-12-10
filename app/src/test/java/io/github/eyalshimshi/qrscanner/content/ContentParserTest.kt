package io.github.eyalshimshi.qrscanner.content

import io.github.eyalshimshi.qrscanner.scan.BarcodeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class ContentParserTest {

    private inline fun <reified T : ParsedContent> parse(
        text: String,
        format: BarcodeFormat = BarcodeFormat.QR_CODE,
        isGs1: Boolean = false,
    ): T {
        val result = ContentParser.parse(text, format, isGs1 = isGs1, zone = ZoneOffset.UTC)
        assertTrue("Expected ${T::class.simpleName} for \"$text\" but got $result", result is T)
        return result as T
    }

    @Test
    fun wifi() {
        val wifi = parse<WifiContent>("WIFI:T:WPA;S:HomeNet;P:secret12;;")
        assertEquals(WifiContent("HomeNet", "secret12", WifiSecurity.WPA, hidden = false), wifi)
    }

    @Test
    fun wifiWithEscapesQuotesAndWpa3() {
        val wifi = parse<WifiContent>("""WIFI:S:"My\;Net";T:SAE;P:pa\:ss\\word;H:true;;""")
        assertEquals("My;Net", wifi.ssid)
        assertEquals("pa:ss\\word", wifi.password)
        assertEquals(WifiSecurity.WPA3, wifi.security)
        assertTrue(wifi.hidden)
    }

    @Test
    fun wifiOpenAndEnterprise() {
        assertEquals(WifiSecurity.OPEN, parse<WifiContent>("WIFI:T:nopass;S:Cafe;;").security)
        assertNull(parse<WifiContent>("WIFI:T:nopass;S:Cafe;P:ignored;;").password)
        val eap = parse<WifiContent>("WIFI:T:WPA2-EAP;S:Corp;E:PEAP;I:alice;P:pw;;")
        assertEquals(WifiSecurity.ENTERPRISE, eap.security)
        assertEquals("PEAP", eap.eapMethod)
        assertEquals("alice", eap.identity)
    }

    @Test
    fun wifiTransitionDisableMeansWpa3() {
        assertEquals(WifiSecurity.WPA3, parse<WifiContent>("WIFI:T:WPA;R:1;S:Net;P:password1;;").security)
    }

    @Test
    fun contacts() {
        val mecard = parse<ContactContent>("MECARD:N:Doe,John;TEL:+15551234567;EMAIL:john@example.com;;")
        assertEquals("John Doe", mecard.name)
        assertEquals(listOf("+15551234567"), mecard.phones)
        assertEquals(listOf("john@example.com"), mecard.emails)

        val vcard = parse<ContactContent>(
            "BEGIN:VCARD\r\nVERSION:3.0\r\nN:Cohen;Dana;;;\r\nFN:Dana Cohen\r\nORG:Acme\\, Inc.\r\n" +
                "TEL;TYPE=CELL:+972 50 123 4567\r\nEMAIL:dana@example.com\r\nNOTE:Line 1\\nLine 2\r\nEND:VCARD",
        )
        assertEquals("Dana Cohen", vcard.name)
        assertEquals("Acme, Inc.", vcard.organization)
        assertEquals(listOf("+972 50 123 4567"), vcard.phones)
        assertEquals("Line 1\nLine 2", vcard.note)
    }

    @Test
    fun vcardQuotedPrintable() {
        val vcard = parse<ContactContent>(
            "BEGIN:VCARD\nVERSION:2.1\nFN;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:=D7=93=D7=A0=D7=94\nEND:VCARD",
        )
        assertEquals("\u05D3\u05E0\u05D4", vcard.name)
    }

    @Test
    fun event() {
        val event = parse<EventContent>(
            "BEGIN:VEVENT\nSUMMARY:Launch\\, party\nDTSTART:20260310T180000Z\nDTEND:20260310T200000Z\nLOCATION:Tel Aviv\nEND:VEVENT",
        )
        assertEquals("Launch, party", event.summary)
        assertEquals(Instant.parse("2026-03-10T18:00:00Z").toEpochMilli(), event.start?.epochMillis)
        assertEquals(Instant.parse("2026-03-10T20:00:00Z").toEpochMilli(), event.end?.epochMillis)
        assertEquals("Tel Aviv", event.location)
    }

    @Test
    fun allDayEventWithoutEndLastsADay() {
        val event = parse<EventContent>("BEGIN:VCALENDAR\nBEGIN:VEVENT\nSUMMARY:Holiday\nDTSTART;VALUE=DATE:20260401\nEND:VEVENT\nEND:VCALENDAR")
        assertTrue(event.start!!.allDay)
        assertEquals(Instant.parse("2026-04-02T00:00:00Z").toEpochMilli(), event.end?.epochMillis)
    }

    @Test
    fun messages() {
        val email = parse<EmailContent>("mailto:a@example.com?subject=Hi%20there&body=See%20you&cc=b@example.com")
        assertEquals(listOf("a@example.com"), email.to)
        assertEquals(listOf("b@example.com"), email.cc)
        assertEquals("Hi there", email.subject)
        assertEquals("See you", email.body)

        val matmsg = parse<EmailContent>("MATMSG:TO:a@example.com;SUB:Hello;BODY:Text;;")
        assertEquals("Hello", matmsg.subject)

        assertEquals(SmsContent("+15551234567", "Hello: world"), parse<SmsContent>("SMSTO:+15551234567:Hello: world"))
        assertEquals(SmsContent("+15551234567", "Hi there"), parse<SmsContent>("sms:+15551234567?body=Hi%20there"))
        assertEquals(PhoneContent("+972501234567"), parse<PhoneContent>("tel:+972501234567"))
    }

    @Test
    fun places() {
        assertEquals(GeoContent(32.0853, 34.7818, null, null), parse<GeoContent>("geo:32.0853,34.7818"))
        assertEquals(GeoContent(32.0853, 34.7818, "Dizengoff Center", null), parse<GeoContent>("geo:0,0?q=32.0853,34.7818(Dizengoff%20Center)"))
        assertEquals(GeoContent(null, null, null, "Eiffel Tower"), parse<GeoContent>("geo:0,0?q=Eiffel+Tower"))
    }

    @Test
    fun authenticator() {
        val otp = parse<OtpContent>("otpauth://totp/GitHub:alice?secret=JBSWY3DPEHPK3PXP&issuer=GitHub&digits=6")
        assertEquals("totp", otp.type)
        assertEquals("GitHub", otp.issuer)
        assertEquals("alice", otp.account)
        assertEquals(6, otp.digits)
        assertTrue(parse<OtpContent>("otpauth-migration://offline?data=abc").isMigration)
    }

    @Test
    fun pixVectorFromTheCentralBankManual() {
        val pix = parse<PaymentContent>(
            "00020126580014br.gov.bcb.pix0136123e4567-e12b-12d1-a456-4266554400005204000053039865802BR" +
                "5913Fulano de Tal6008BRASILIA62070503***63041D3D",
        )
        assertEquals(PaymentScheme.PIX, pix.scheme)
        assertEquals("Fulano de Tal", pix.payee)
        assertEquals("123e4567-e12b-12d1-a456-426655440000", pix.account)
        assertEquals("BRL", pix.currency)
        assertEquals("BRASILIA", pix.city)
        assertNull(pix.reference)
        assertEquals(true, pix.checksumOk)
    }

    @Test
    fun emvWithBadChecksum() {
        val emv = parse<PaymentContent>(
            "00020126580014br.gov.bcb.pix0136123e4567-e12b-12d1-a456-4266554400005204000053039865802BR" +
                "5913Fulano de Tal6008BRASILIA62070503***63041D3E",
        )
        assertEquals(false, emv.checksumOk)
    }

    @Test
    fun crc16CcittFalse() {
        assertEquals("29B1", PaymentParsers.crc16("123456789"))
    }

    @Test
    fun sepaUpiAndCrypto() {
        val sepa = parse<PaymentContent>("BCD\n002\n1\nSCT\nBPOTBEB1\nRed Cross of Belgium\nBE72000000001616\nEUR1.50\n\n\nUrgency fund")
        assertEquals(PaymentScheme.SEPA, sepa.scheme)
        assertEquals("Red Cross of Belgium", sepa.payee)
        assertEquals("BE72000000001616", sepa.account)
        assertEquals("1.50", sepa.amount)
        assertEquals("EUR", sepa.currency)
        assertEquals("BPOTBEB1", sepa.bic)
        assertEquals("Urgency fund", sepa.message)

        val upi = parse<PaymentContent>("upi://pay?pa=shop@upi&pn=Shop%20Name&am=10.00")
        assertEquals(PaymentScheme.UPI, upi.scheme)
        assertEquals("Shop Name", upi.payee)
        assertEquals("shop@upi", upi.account)
        assertEquals("INR", upi.currency)

        val btc = parse<CryptoContent>("bitcoin:1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa?amount=0.01&label=Donation")
        assertEquals("Bitcoin", btc.currency)
        assertEquals("1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa", btc.address)
        assertEquals("0.01", btc.amount)
        assertEquals("Donation", btc.label)
    }

    @Test
    fun devicesAndCertificates() {
        parse<PasskeyContent>("FIDO:/1234567890123456")
        assertEquals("Lamp", parse<WifiDeviceContent>("DPP:I:Lamp;K:MDkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDIgACjhbG;;").name)
        parse<MatterContent>("MT:Y.K9042C00KA0648G00")
        parse<HealthContent>("HC1:NCFOXN%TS3DH3ZSUZK+.V0ETD%65NL-AH")
        assertEquals("com.example.app", parse<AppContent>("market://details?id=com.example.app").packageName)
    }

    @Test
    fun boardingPassFromTheIataExample() {
        val pass = parse<BoardingPassContent>("M1DESMARAIS/LUC       EABC123 YULFRAAC 0834 226F001A0025 100", BarcodeFormat.PDF_417)
        assertEquals("LUC DESMARAIS", pass.passenger)
        assertEquals("ABC123", pass.pnr)
        assertEquals("YUL", pass.from)
        assertEquals("FRA", pass.to)
        assertEquals("AC", pass.carrier)
        assertEquals("834", pass.flight)
        assertEquals(226, pass.dayOfYear)
        assertEquals("1A", pass.seat)
        assertEquals(1, pass.legs)
    }

    @Test
    fun driverLicense() {
        val license = parse<DriverLicenseContent>(
            "@\n\u001e\rANSI 636014040002DL00410278ZC03190008DLDAQD1234562\nDCSPUBLIC\nDACJOHN\nDBB01151990\nDBA01152030\nDAJCA\n",
            BarcodeFormat.PDF_417,
        )
        assertEquals("JOHN", license.firstName)
        assertEquals("PUBLIC", license.lastName)
        assertEquals("D1234562", license.number)
        assertEquals("1990-01-15", license.birthDate)
        assertEquals("2030-01-15", license.expiry)
        assertEquals("CA", license.region)
    }

    @Test
    fun gs1() {
        val hri = parse<Gs1Content>("(01)09506000134352(17)261231(10)AB12", BarcodeFormat.DATA_MATRIX)
        assertEquals(listOf(Gs1Element("01", "09506000134352"), Gs1Element("17", "261231"), Gs1Element("10", "AB12")), hri.elements)
        assertEquals("09506000134352", hri.gtin)

        val raw = parse<Gs1Content>("01095060001343521726123110AB12\u001D3103001250", BarcodeFormat.DATA_MATRIX, isGs1 = true)
        assertEquals(Gs1Element("3103", "001250"), raw.elements.last())
        assertEquals("1.250", Gs1Parser.formatDecimal("3103", "001250"))
        assertEquals("2026-12-31", Gs1Parser.formatDate("261231"))
        assertEquals("2026-12", Gs1Parser.formatDate("261200"))
    }

    @Test
    fun products() {
        val book = parse<ProductContent>("9780306406157", BarcodeFormat.EAN_13)
        assertEquals(ProductType.ISBN, book.type)
        assertEquals("0306406152", book.isbn10)
        assertEquals("0317-8471", parse<ProductContent>("9770317847001", BarcodeFormat.EAN_13).issn)
        assertEquals(ProductType.EAN_13, parse<ProductContent>("4006381333931", BarcodeFormat.EAN_13).type)
        assertEquals("012345000065", parse<ProductContent>("01234565", BarcodeFormat.UPC_E).upcA)
        assertTrue(ProductCodes.isValidGtin("4006381333931"))
        assertFalse(ProductCodes.isValidGtin("4006381333932"))
        // The same digits in a QR code are just text.
        parse<TextContent>("4006381333931", BarcodeFormat.QR_CODE)
    }

    @Test
    fun links() {
        val link = parse<UrlContent>("https://example.com/path?q=1")
        assertEquals("example.com", link.report.host)
        assertTrue(link.report.warnings.isEmpty())
        assertEquals("https://www.example.com", parse<UrlContent>("www.example.com").url)
        assertTrue(parse<OtherUriContent>("javascript:alert(1)").blocked)
        assertTrue(parse<OtherUriContent>("intent://scan/#Intent;scheme=zxing;end").blocked)
        assertFalse(parse<OtherUriContent>("spotify:track:4uLU6hMCjMI75M1A2tKUQC").blocked)
    }

    @Test
    fun textAndBinary() {
        assertEquals(TextContent("Hello world"), ContentParser.parse("Hello world"))
        assertEquals(TextContent("note: buy milk"), ContentParser.parse("note: buy milk"))
        assertEquals(BinaryContent("000102ff"), ContentParser.parse("\u0000\u0001\u0002\u00ff", bytesHex = "000102ff"))
        assertEquals(4, BinaryContent("000102ff").size)
    }
}
