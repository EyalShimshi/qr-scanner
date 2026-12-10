package io.github.eyalshimshi.qrscanner.content

import io.github.eyalshimshi.qrscanner.scan.BarcodeFormat

/** Retail barcodes: GTIN check digits, ISBN, ISSN and UPC-E (SPEC-04 §3). */
object ProductCodes {

    private fun isDigits(s: String) = s.isNotEmpty() && s.all { it in '0'..'9' }

    /** The GS1 check digit for [digits] (weights 3, 1, 3… from the right). */
    fun checkDigit(digits: String): Int {
        var sum = 0
        for (i in digits.indices) {
            val digit = digits[digits.length - 1 - i] - '0'
            sum += if (i % 2 == 0) digit * 3 else digit
        }
        return (10 - sum % 10) % 10
    }

    fun isValidGtin(code: String): Boolean =
        code.length >= 8 && isDigits(code) && checkDigit(code.dropLast(1)) == code.last() - '0'

    /** Expands an 8-digit UPC-E code to its 12-digit UPC-A form. */
    fun upcEToUpcA(upcE: String): String? {
        if (upcE.length != 8 || !isDigits(upcE)) return null
        val ns = upcE[0]
        val x = upcE.substring(1, 7)
        val check = upcE[7]
        val body = when (x[5]) {
            '0', '1', '2' -> "${x[0]}${x[1]}${x[5]}0000${x[2]}${x[3]}${x[4]}"
            '3' -> "${x[0]}${x[1]}${x[2]}00000${x[3]}${x[4]}"
            '4' -> "${x[0]}${x[1]}${x[2]}${x[3]}00000${x[4]}"
            else -> "${x[0]}${x[1]}${x[2]}${x[3]}${x[4]}0000${x[5]}"
        }
        return "$ns$body$check"
    }

    /** The ISBN-10 of a 978 ISBN-13, or null. */
    fun isbn10(isbn13: String): String? {
        if (isbn13.length != 13 || !isbn13.startsWith("978") || !isDigits(isbn13)) return null
        val core = isbn13.substring(3, 12)
        var sum = 0
        for (i in core.indices) sum += (10 - i) * (core[i] - '0')
        val check = (11 - sum % 11) % 11
        return core + if (check == 10) "X" else check.toString()
    }

    /** The ISSN (NNNN-NNNC) in a 977 EAN-13, or null. */
    fun issn(ean13: String): String? {
        if (ean13.length != 13 || !ean13.startsWith("977") || !isDigits(ean13)) return null
        val core = ean13.substring(3, 10)
        var sum = 0
        for (i in core.indices) sum += (8 - i) * (core[i] - '0')
        val check = (11 - sum % 11) % 11
        return core.substring(0, 4) + "-" + core.substring(4) + if (check == 10) "X" else check.toString()
    }

    fun parse(text: String, format: BarcodeFormat): ProductContent? {
        val code = text.trim()
        if (!isDigits(code)) return null
        return when (format) {
            BarcodeFormat.EAN_13 -> when {
                code.length != 13 -> null
                code.startsWith("978") || code.startsWith("979") -> ProductContent(code, ProductType.ISBN, isbn10 = isbn10(code))
                code.startsWith("977") -> ProductContent(code, ProductType.ISSN, issn = issn(code))
                else -> ProductContent(code, ProductType.EAN_13)
            }
            BarcodeFormat.EAN_8 -> if (code.length == 8) ProductContent(code, ProductType.EAN_8) else null
            BarcodeFormat.UPC_A -> if (code.length == 12) ProductContent(code, ProductType.UPC_A) else null
            BarcodeFormat.UPC_E -> if (code.length == 8) ProductContent(code, ProductType.UPC_E, upcA = upcEToUpcA(code)) else null
            else -> null
        }
    }
}
