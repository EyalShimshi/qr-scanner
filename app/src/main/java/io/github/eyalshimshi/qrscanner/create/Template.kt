package io.github.eyalshimshi.qrscanner.create

import io.github.eyalshimshi.qrscanner.scan.BarcodeFormat

/** Create's sections (SPEC-02 §5.5). */
enum class TemplateGroup { QR, MATRIX, RETAIL, INDUSTRIAL }

/**
 * What Create can make: QR templates for content types, and barcodes (SPEC-04 §4). A barcode
 * template may share its [format] with another and differ in its input rules (ISBN is EAN-13 that
 * takes ISBNs; ITF-14 is ITF for 14-digit GTINs; GS1-128 is Code 128 with GS1 data). [symbology] is
 * the name a barcode template goes by (the same in every language).
 */
enum class Template(val format: BarcodeFormat, val group: TemplateGroup, val symbology: String? = null) {
    TEXT(BarcodeFormat.QR_CODE, TemplateGroup.QR),
    LINK(BarcodeFormat.QR_CODE, TemplateGroup.QR),
    WIFI(BarcodeFormat.QR_CODE, TemplateGroup.QR),
    CONTACT(BarcodeFormat.QR_CODE, TemplateGroup.QR),
    EMAIL(BarcodeFormat.QR_CODE, TemplateGroup.QR),
    PHONE(BarcodeFormat.QR_CODE, TemplateGroup.QR),
    SMS(BarcodeFormat.QR_CODE, TemplateGroup.QR),
    PLACE(BarcodeFormat.QR_CODE, TemplateGroup.QR),
    EVENT(BarcodeFormat.QR_CODE, TemplateGroup.QR),
    DATA_MATRIX(BarcodeFormat.DATA_MATRIX, TemplateGroup.MATRIX, "Data Matrix"),
    AZTEC(BarcodeFormat.AZTEC, TemplateGroup.MATRIX, "Aztec"),
    PDF_417(BarcodeFormat.PDF_417, TemplateGroup.MATRIX, "PDF417"),
    MICRO_QR(BarcodeFormat.MICRO_QR_CODE, TemplateGroup.MATRIX, "Micro QR"),
    RMQR(BarcodeFormat.RMQR_CODE, TemplateGroup.MATRIX, "rMQR"),
    MICRO_PDF_417(BarcodeFormat.MICRO_PDF_417, TemplateGroup.MATRIX, "MicroPDF417"),
    MAXICODE(BarcodeFormat.MAXICODE, TemplateGroup.MATRIX, "MaxiCode"),
    EAN_13(BarcodeFormat.EAN_13, TemplateGroup.RETAIL, "EAN-13"),
    EAN_8(BarcodeFormat.EAN_8, TemplateGroup.RETAIL, "EAN-8"),
    UPC_A(BarcodeFormat.UPC_A, TemplateGroup.RETAIL, "UPC-A"),
    UPC_E(BarcodeFormat.UPC_E, TemplateGroup.RETAIL, "UPC-E"),
    ISBN(BarcodeFormat.EAN_13, TemplateGroup.RETAIL, "ISBN"),
    DATA_BAR(BarcodeFormat.DATA_BAR, TemplateGroup.RETAIL, "GS1 DataBar"),
    DATA_BAR_LIMITED(BarcodeFormat.DATA_BAR_LIMITED, TemplateGroup.RETAIL, "DataBar Limited"),
    DATA_BAR_EXPANDED(BarcodeFormat.DATA_BAR_EXPANDED, TemplateGroup.RETAIL, "DataBar Expanded"),
    CODE_128(BarcodeFormat.CODE_128, TemplateGroup.INDUSTRIAL, "Code 128"),
    GS1_128(BarcodeFormat.CODE_128, TemplateGroup.INDUSTRIAL, "GS1-128"),
    ITF(BarcodeFormat.ITF, TemplateGroup.INDUSTRIAL, "ITF"),
    ITF_14(BarcodeFormat.ITF, TemplateGroup.INDUSTRIAL, "ITF-14"),
    CODE_39(BarcodeFormat.CODE_39, TemplateGroup.INDUSTRIAL, "Code 39"),
    CODE_39_FULL_ASCII(BarcodeFormat.CODE_39_FULL_ASCII, TemplateGroup.INDUSTRIAL, "Code 39 Full ASCII"),
    CODE_93(BarcodeFormat.CODE_93, TemplateGroup.INDUSTRIAL, "Code 93"),
    CODABAR(BarcodeFormat.CODABAR, TemplateGroup.INDUSTRIAL, "Codabar"),
    TELEPEN(BarcodeFormat.TELEPEN, TemplateGroup.INDUSTRIAL, "Telepen"),
    CODE_32(BarcodeFormat.CODE_32, TemplateGroup.INDUSTRIAL, "Code 32"),
    PZN(BarcodeFormat.PZN, TemplateGroup.INDUSTRIAL, "PZN"),
    ;

    val isQrTemplate: Boolean get() = group == TemplateGroup.QR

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
