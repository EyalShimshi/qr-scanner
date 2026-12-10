package io.github.eyalshimshi.qrscanner.create

import io.github.eyalshimshi.qrscanner.scan.BarcodeFormat

/** What Create can make: QR templates for content types, and plain barcodes (SPEC-04 §4). */
enum class Template(val format: BarcodeFormat, val isQrTemplate: Boolean) {
    TEXT(BarcodeFormat.QR_CODE, true),
    LINK(BarcodeFormat.QR_CODE, true),
    WIFI(BarcodeFormat.QR_CODE, true),
    CONTACT(BarcodeFormat.QR_CODE, true),
    EMAIL(BarcodeFormat.QR_CODE, true),
    PHONE(BarcodeFormat.QR_CODE, true),
    SMS(BarcodeFormat.QR_CODE, true),
    PLACE(BarcodeFormat.QR_CODE, true),
    EVENT(BarcodeFormat.QR_CODE, true),
    EAN_13(BarcodeFormat.EAN_13, false),
    EAN_8(BarcodeFormat.EAN_8, false),
    UPC_A(BarcodeFormat.UPC_A, false),
    UPC_E(BarcodeFormat.UPC_E, false),
    CODE_128(BarcodeFormat.CODE_128, false),
    CODE_39(BarcodeFormat.CODE_39, false),
    CODE_93(BarcodeFormat.CODE_93, false),
    ITF(BarcodeFormat.ITF, false),
    CODABAR(BarcodeFormat.CODABAR, false),
    DATA_MATRIX(BarcodeFormat.DATA_MATRIX, false),
    AZTEC(BarcodeFormat.AZTEC, false),
    PDF_417(BarcodeFormat.PDF_417, false),
    ;

    companion object {
        fun fromName(name: String?): Template = entries.firstOrNull { it.name == name } ?: TEXT

        /** The template for text shared from another app: a link, or plain text. */
        fun forSharedText(text: String): Template {
            val t = text.trim()
            val isLink = !t.any { it.isWhitespace() } &&
                (t.startsWith("http://", ignoreCase = true) || t.startsWith("https://", ignoreCase = true) || t.startsWith("www.", ignoreCase = true))
            return if (isLink) LINK else TEXT
        }
    }
}

/** The editor's field names; values are kept as strings ("true"/"false" for switches). */
object Field {
    const val TEXT = "text"
    const val URL = "url"
    const val SSID = "ssid"
    const val PASSWORD = "password"
    const val SECURITY = "security"
    const val HIDDEN = "hidden"
    const val FIRST_NAME = "firstName"
    const val LAST_NAME = "lastName"
    const val PHONE = "phone"
    const val EMAIL = "email"
    const val COMPANY = "company"
    const val JOB_TITLE = "jobTitle"
    const val ADDRESS = "address"
    const val WEBSITE = "website"
    const val NOTE = "note"
    const val TO = "to"
    const val SUBJECT = "subject"
    const val BODY = "body"
    const val NUMBER = "number"
    const val MESSAGE = "message"
    const val LATITUDE = "latitude"
    const val LONGITUDE = "longitude"
    const val LABEL = "label"
    const val TITLE = "title"
    const val START = "start"
    const val END = "end"
    const val ALL_DAY = "allDay"
    const val LOCATION = "location"
    const val DESCRIPTION = "description"
    const val CONTENT = "content"
}
