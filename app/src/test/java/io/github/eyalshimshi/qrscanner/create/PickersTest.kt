package io.github.eyalshimshi.qrscanner.create

import io.github.eyalshimshi.qrscanner.content.WifiSecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The parts of Create's pickers that don't need Android: contacts, email completions, the current Wi-Fi network. */
class PickersTest {

    @Test
    fun aContactFillsEveryFieldAndClearsTheRest() {
        val contact = PickedContact(
            displayName = "Dana Ben David",
            givenName = "Dana",
            middleName = "R.",
            familyName = "Ben David",
            phones = listOf(PickedValue("03-555-1234"), PickedValue("050-123-4567", mobile = true)),
            emails = listOf(PickedValue("work@example.com"), PickedValue("dana@example.com", primary = true)),
            company = "Acme",
            jobTitle = "Engineer",
        )
        val fields = contact.toFields()
        assertEquals("Dana R.", fields[Field.FIRST_NAME])
        assertEquals("Ben David", fields[Field.LAST_NAME])
        // The main one wins, then a mobile number.
        assertEquals("050-123-4567", fields[Field.PHONE])
        assertEquals("dana@example.com", fields[Field.EMAIL])
        assertEquals("Acme", fields[Field.COMPANY])
        assertEquals("", fields[Field.ADDRESS])
        assertEquals("", fields[Field.NOTE])
    }

    @Test
    fun withoutNamePartsTheDisplayNameIsSplit() {
        assertEquals("Dana Ben", PickedContact(displayName = " Dana Ben  David ").toFields()[Field.FIRST_NAME])
        assertEquals("David", PickedContact(displayName = "Dana Ben David").toFields()[Field.LAST_NAME])
        assertEquals("Madonna", PickedContact(displayName = "Madonna").toFields()[Field.FIRST_NAME])
        // A company's own card isn't a person's name.
        val company = PickedContact(displayName = "Acme", company = "Acme").toFields()
        assertEquals("", company[Field.FIRST_NAME])
        assertEquals("Acme", company[Field.COMPANY])
    }

    @Test
    fun emailCompletionsFinishTheAddressBeingTyped() {
        val first = EmailDomains.complete("dana").first()
        assertEquals("@gmail.com", first.label)
        assertEquals("dana@gmail.com", first.text)
        assertEquals(listOf("dana@gmail.com", "dana@gmx.com"), EmailDomains.complete("dana@g").map { it.text })
        assertEquals(listOf("dana@walla.co.il"), EmailDomains.complete("dana@WAL").map { it.text })
        // Only the last of several recipients is completed.
        assertEquals("a@b.org, dana@outlook.com", EmailDomains.complete("a@b.org, dana@out").first().text)
    }

    @Test
    fun noCompletionsWhenThereIsNothingToFinish() {
        assertTrue(EmailDomains.complete("").isEmpty())
        assertTrue(EmailDomains.complete("@gm").isEmpty())
        assertTrue(EmailDomains.complete("dana@gmail.com").isEmpty())
        assertTrue(EmailDomains.complete("dana@company.org").isEmpty())
        assertTrue(EmailDomains.complete("two words").isEmpty())
        assertTrue(EmailDomains.complete("a@b@c").isEmpty())
    }

    @Test
    fun theNetworkNameComesInQuotes() {
        assertEquals("Home 5G", CurrentNetwork.ssid("\"Home 5G\""))
        assertNull(CurrentNetwork.ssid("<unknown ssid>"))
        assertNull(CurrentNetwork.ssid("e4b8ade69687"))
        assertNull(CurrentNetwork.ssid(null))
    }

    @Test
    fun securityFromScanResults() {
        assertEquals(WifiSecurity.WPA, CurrentNetwork.securityFromCapabilities("[WPA2-PSK-CCMP][RSN-PSK-CCMP][ESS]"))
        // WPA2/WPA3 transition networks take WPA, which every phone can join.
        assertEquals(WifiSecurity.WPA, CurrentNetwork.securityFromCapabilities("[RSN-PSK+SAE-CCMP][ESS]"))
        assertEquals(WifiSecurity.WPA3, CurrentNetwork.securityFromCapabilities("[RSN-SAE-CCMP][ESS][MFPR]"))
        assertEquals(WifiSecurity.WEP, CurrentNetwork.securityFromCapabilities("[WEP][ESS]"))
        assertEquals(WifiSecurity.OPEN, CurrentNetwork.securityFromCapabilities("[RSN-OWE-CCMP][ESS]"))
        assertEquals(WifiSecurity.OPEN, CurrentNetwork.securityFromCapabilities("[ESS]"))
        assertEquals(WifiSecurity.WPA3, CurrentNetwork.securityFromType(CurrentNetwork.SECURITY_TYPE_SAE))
        assertNull(CurrentNetwork.securityFromType(-1))
    }

    @Test
    fun aPlaceFromTheMap() {
        assertEquals("32.08", PickedPlace.format(32.080000))
        assertEquals("-0.123457", PickedPlace.format(-0.1234567))
        assertEquals("34", PickedPlace.format(34.0))
        val fields = PickedPlace(32.0853, 34.781768, " Dizengoff Square ").toFields()
        assertEquals("32.0853", fields[Field.LATITUDE])
        assertEquals("Dizengoff Square", fields[Field.LABEL])
        assertNull(PickedPlace(1.0, 2.0, null).toFields()[Field.LABEL])
    }
}
