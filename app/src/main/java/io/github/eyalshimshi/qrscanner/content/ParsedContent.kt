package io.github.eyalshimshi.qrscanner.content

/** What a code's payload means (SPEC-04). Parsed from the stored text whenever it's shown. */
sealed interface ParsedContent {
    val kind: ContentKind
}

/** Families of content, for icons, labels and history filters. */
enum class ContentKind {
    URL, WIFI, CONTACT, EVENT, PHONE, SMS, EMAIL, LOCATION, OTP, PAYMENT, CRYPTO, APP, PASSKEY,
    WIFI_DEVICE, MATTER, PRODUCT, GS1, BOARDING_PASS, ID_CARD, HEALTH, OTHER_LINK, BINARY, TEXT,
}

data class TextContent(val text: String) : ParsedContent {
    override val kind get() = ContentKind.TEXT
}

data class BinaryContent(val hex: String) : ParsedContent {
    override val kind get() = ContentKind.BINARY
    val size: Int get() = hex.length / 2
}

data class UrlContent(val url: String, val report: UrlReport) : ParsedContent {
    override val kind get() = ContentKind.URL
}

/** A URI with another scheme (an app's own link, or one QR Scanner refuses to open). */
data class OtherUriContent(val uri: String, val scheme: String, val blocked: Boolean) : ParsedContent {
    override val kind get() = ContentKind.OTHER_LINK
}

enum class WifiSecurity { OPEN, WPA, WPA3, WEP, ENTERPRISE }

data class WifiContent(
    val ssid: String,
    val password: String?,
    val security: WifiSecurity,
    val hidden: Boolean,
    val eapMethod: String? = null,
    val identity: String? = null,
) : ParsedContent {
    override val kind get() = ContentKind.WIFI
}

data class ContactContent(
    val name: String?,
    val organization: String?,
    val title: String?,
    val phones: List<String>,
    val emails: List<String>,
    val addresses: List<String>,
    val urls: List<String>,
    val note: String?,
    val birthday: String?,
) : ParsedContent {
    override val kind get() = ContentKind.CONTACT
}

/** A time from a calendar code. All-day times are the UTC midnight of their date. */
data class EventTime(val epochMillis: Long, val allDay: Boolean)

data class EventContent(
    val summary: String?,
    val start: EventTime?,
    val end: EventTime?,
    val location: String?,
    val description: String?,
) : ParsedContent {
    override val kind get() = ContentKind.EVENT
}

data class PhoneContent(val number: String) : ParsedContent {
    override val kind get() = ContentKind.PHONE
}

data class SmsContent(val number: String, val body: String?) : ParsedContent {
    override val kind get() = ContentKind.SMS
}

data class EmailContent(
    val to: List<String>,
    val cc: List<String>,
    val bcc: List<String>,
    val subject: String?,
    val body: String?,
) : ParsedContent {
    override val kind get() = ContentKind.EMAIL
}

/** A place. [latitude]/[longitude] are null when the code is only a search ([query]). */
data class GeoContent(
    val latitude: Double?,
    val longitude: Double?,
    val label: String?,
    val query: String?,
) : ParsedContent {
    override val kind get() = ContentKind.LOCATION
}

/** An authenticator setup. The secret itself is never kept here, so it can't be shown by mistake. */
data class OtpContent(
    val type: String,
    val issuer: String?,
    val account: String?,
    val digits: Int?,
    val period: Int?,
    val isMigration: Boolean,
) : ParsedContent {
    override val kind get() = ContentKind.OTP
}

enum class PaymentScheme { SEPA, SWISS, UPI, EMV, PIX }

data class PaymentContent(
    val scheme: PaymentScheme,
    val payee: String?,
    val account: String?,
    val amount: String?,
    val currency: String?,
    val reference: String?,
    val message: String?,
    val city: String? = null,
    val bic: String? = null,
    /** For EMVCo codes: whether the CRC matched; null when the code has none. */
    val checksumOk: Boolean? = null,
) : ParsedContent {
    override val kind get() = ContentKind.PAYMENT
}

data class CryptoContent(
    val currency: String,
    val address: String,
    val amount: String?,
    val label: String?,
    val message: String?,
) : ParsedContent {
    override val kind get() = ContentKind.CRYPTO
}

data class AppContent(val packageName: String) : ParsedContent {
    override val kind get() = ContentKind.APP
}

data class PasskeyContent(val uri: String) : ParsedContent {
    override val kind get() = ContentKind.PASSKEY
}

/** A Wi-Fi Easy Connect (DPP) code that lets this phone add a device to its Wi-Fi. */
data class WifiDeviceContent(val uri: String, val name: String?) : ParsedContent {
    override val kind get() = ContentKind.WIFI_DEVICE
}

data class MatterContent(val payload: String) : ParsedContent {
    override val kind get() = ContentKind.MATTER
}

data class HealthContent(val payload: String) : ParsedContent {
    override val kind get() = ContentKind.HEALTH
}

enum class ProductType { EAN_13, EAN_8, UPC_A, UPC_E, ISBN, ISSN }

data class ProductContent(
    val code: String,
    val type: ProductType,
    val isbn10: String? = null,
    val issn: String? = null,
    val upcA: String? = null,
) : ParsedContent {
    override val kind get() = ContentKind.PRODUCT
}

data class Gs1Element(val ai: String, val value: String)

data class Gs1Content(val elements: List<Gs1Element>) : ParsedContent {
    override val kind get() = ContentKind.GS1

    val gtin: String? get() = elements.firstOrNull { it.ai == "01" || it.ai == "02" }?.value
}

data class BoardingPassContent(
    val passenger: String,
    val pnr: String,
    val from: String,
    val to: String,
    val carrier: String,
    val flight: String,
    val dayOfYear: Int?,
    val compartment: String?,
    val seat: String?,
    val legs: Int,
) : ParsedContent {
    override val kind get() = ContentKind.BOARDING_PASS
}

data class DriverLicenseContent(
    val firstName: String?,
    val lastName: String?,
    val number: String?,
    val birthDate: String?,
    val expiry: String?,
    val region: String?,
) : ParsedContent {
    override val kind get() = ContentKind.ID_CARD
}
