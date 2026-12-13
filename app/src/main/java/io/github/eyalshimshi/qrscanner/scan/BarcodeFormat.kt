package io.github.eyalshimshi.qrscanner.scan

/**
 * The symbologies QR Scanner knows, under stable names that are stored in the history file
 * (SPEC-04 §5). [isLinear] codes are drawn as bars with the text below; [canCreate] ones can be made
 * in Create (SPEC.md D-32: every format the scanner can read back).
 */
enum class BarcodeFormat(val displayName: String, val isLinear: Boolean, val canCreate: Boolean) {
    QR_CODE("QR code", false, true),
    MICRO_QR_CODE("Micro QR code", false, true),
    RMQR_CODE("rMQR code", false, true),
    AZTEC("Aztec", false, true),
    DATA_MATRIX("Data Matrix", false, true),
    PDF_417("PDF417", false, true),
    MICRO_PDF_417("MicroPDF417", false, true),
    MAXICODE("MaxiCode", false, true),
    EAN_13("EAN-13", true, true),
    EAN_8("EAN-8", true, true),
    UPC_A("UPC-A", true, true),
    UPC_E("UPC-E", true, true),
    CODE_128("Code 128", true, true),
    CODE_39("Code 39", true, true),

    /** Code 39 whose pairs like "+A" stand for the characters it lacks, here "a" (ISO/IEC 16388). */
    CODE_39_FULL_ASCII("Code 39 Full ASCII", true, true),
    CODE_93("Code 93", true, true),
    CODABAR("Codabar", true, true),
    ITF("ITF", true, true),
    DATA_BAR("DataBar", true, true),
    DATA_BAR_EXPANDED("DataBar Expanded", true, true),
    DATA_BAR_LIMITED("DataBar Limited", true, true),
    DX_FILM_EDGE("DX Film Edge", true, false),
    TELEPEN("Telepen", true, true),

    /** Italian pharmacode: a Code 39 symbol holding a 9-digit number in base 32. */
    CODE_32("Code 32", true, true),

    /** German pharmacy number: a Code 39 symbol of "-" and 8 digits. */
    PZN("PZN", true, true),
    OTHER("Barcode", true, false),
    ;

    val isProductCode: Boolean get() = this == EAN_13 || this == EAN_8 || this == UPC_A || this == UPC_E

    companion object {
        fun fromName(name: String?): BarcodeFormat = entries.firstOrNull { it.name == name } ?: OTHER

        /**
         * Maps a zxing-cpp format name to ours. zxing-cpp 3 names families and their variants
         * (QR_CODE_MODEL_2, CODE_39_EXT…); matching by name keeps this independent of its enum.
         */
        fun fromZxingCpp(name: String): BarcodeFormat = when {
            name == "MICRO_QR_CODE" -> MICRO_QR_CODE
            name == "RMQR_CODE" -> RMQR_CODE
            name.startsWith("QR_CODE") -> QR_CODE
            name.startsWith("AZTEC") -> AZTEC
            name == "DATA_MATRIX" -> DATA_MATRIX
            name == "MICRO_PDF_417" -> MICRO_PDF_417
            name.endsWith("PDF_417") -> PDF_417
            name == "MAXI_CODE" -> MAXICODE
            name == "EAN_13" || name == "ISBN" || name == "EAN_UPC" -> EAN_13
            name == "EAN_8" -> EAN_8
            name == "UPC_A" -> UPC_A
            name == "UPC_E" -> UPC_E
            name == "CODE_32" -> CODE_32
            name == "PZN" -> PZN
            name == "CODE_39_EXT" -> CODE_39_FULL_ASCII
            name.startsWith("CODE_39") -> CODE_39
            name == "CODE_93" -> CODE_93
            name == "CODE_128" -> CODE_128
            name == "CODABAR" -> CODABAR
            name.startsWith("ITF") -> ITF
            name == "DATA_BAR_LTD" -> DATA_BAR_LIMITED
            name.startsWith("DATA_BAR_EXP") -> DATA_BAR_EXPANDED
            name.startsWith("DATA_BAR") -> DATA_BAR
            name == "DX_FILM_EDGE" -> DX_FILM_EDGE
            name.startsWith("TELEPEN") -> TELEPEN
            else -> OTHER
        }
    }
}
