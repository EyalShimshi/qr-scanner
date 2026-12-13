package io.github.eyalshimshi.qrscanner.create

import io.github.eyalshimshi.qrscanner.content.ProductCodes
import io.github.eyalshimshi.qrscanner.scan.BarcodeFormat

/** Why an input can't be made into a code; the editor shows a sentence for each. */
enum class InputError {
    REQUIRED,
    DIGITS_ONLY,
    WRONG_LENGTH,
    CHECK_DIGIT,
    UPCE_START,
    EVEN_DIGITS,
    PRINTABLE_ASCII,
    CODE39_CHARACTERS,
    CODABAR_CHARACTERS,
    CODABAR_GUARDS,
    TOO_LONG,
    LATITUDE,
    LONGITUDE,
    END_BEFORE_START,
    WIFI_PASSWORD_LENGTH,
    ISBN,
    GS1_FORMAT,
    GS1_VALUE,
    LATIN_ONLY,
    DATABAR_LIMITED_START,
    PZN_NUMBER,
}

/** [content] ready to encode, or the [error] for [field] (with [arg], e.g. the right check digit). */
data class InputCheck(val content: String?, val field: String? = null, val error: InputError? = null, val arg: String? = null) {
    val isValid: Boolean get() = content != null && error == null

    companion object {
        fun ok(content: String) = InputCheck(content)
        fun error(field: String, error: InputError, arg: String? = null) = InputCheck(null, field, error, arg)
        val EMPTY = InputCheck(null)
    }
}

/** Input rules for barcodes (SPEC-04 §4), matching what the writers accept. */
object BarcodeInput {

    private const val MAX_LINEAR = 80
    private const val CODE39_SET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ-. $/+%"
    private const val CODABAR_SET = "0123456789-$:/.+"

    /** GS1-128 holds up to 48 data characters (GS1 General Specifications 5.4.1). */
    private const val MAX_GS1_128 = 48

    /** The rules of [template]: its format's, or its own when it shares a format with another (ISBN, ITF-14…). */
    fun check(template: Template, raw: String): InputCheck = when (template) {
        Template.ISBN -> isbn(raw)
        Template.ITF_14 -> raw.trim().let { if (it.isEmpty()) InputCheck.EMPTY else gtin(it, 13) }
        Template.GS1_128 -> gs1(raw, MAX_GS1_128)
        Template.DATA_BAR_EXPANDED -> gs1(raw, null)
        Template.DATA_BAR, Template.DATA_BAR_LIMITED -> dataBar(raw, limited = template == Template.DATA_BAR_LIMITED)
        Template.TELEPEN -> printable(raw.trim(), TELEPEN_MAX)
        Template.CODE_32 -> code32(raw)
        Template.PZN -> pzn(raw)
        // Micro QR has no ECI, so readers guess the character set of anything but ASCII (often wrongly).
        Template.MICRO_QR -> when {
            raw.isEmpty() -> InputCheck.EMPTY
            raw.any { it.code !in 32..126 && it != '\n' } -> InputCheck.error(Field.CONTENT, InputError.PRINTABLE_ASCII)
            else -> InputCheck.ok(raw)
        }
        Template.MAXICODE -> when {
            raw.isEmpty() -> InputCheck.EMPTY
            raw.any { it.code > 255 || it.code < 32 && it != '\n' } -> InputCheck.error(Field.CONTENT, InputError.LATIN_ONLY)
            else -> InputCheck.ok(raw)
        }
        else -> check(template.format, raw)
    }

    fun check(format: BarcodeFormat, raw: String): InputCheck {
        val text = if (format.isLinear) raw.trim() else raw
        if (text.isEmpty()) return InputCheck.EMPTY
        return when (format) {
            BarcodeFormat.EAN_13 -> gtin(text, 12)
            BarcodeFormat.EAN_8 -> gtin(text, 7)
            BarcodeFormat.UPC_A -> gtin(text, 11)
            BarcodeFormat.UPC_E -> upcE(text)
            BarcodeFormat.CODE_128 -> when {
                text.any { it.code !in 32..126 } -> InputCheck.error(Field.CONTENT, InputError.PRINTABLE_ASCII)
                text.length > MAX_LINEAR -> InputCheck.error(Field.CONTENT, InputError.TOO_LONG, MAX_LINEAR.toString())
                else -> InputCheck.ok(text)
            }
            BarcodeFormat.CODE_39, BarcodeFormat.CODE_93 -> {
                val upper = text.uppercase()
                when {
                    upper.any { it !in CODE39_SET } -> InputCheck.error(Field.CONTENT, InputError.CODE39_CHARACTERS)
                    upper.length > MAX_LINEAR -> InputCheck.error(Field.CONTENT, InputError.TOO_LONG, MAX_LINEAR.toString())
                    else -> InputCheck.ok(upper)
                }
            }
            BarcodeFormat.CODE_39_FULL_ASCII -> when {
                text.any { it.code !in 32..126 } -> InputCheck.error(Field.CONTENT, InputError.PRINTABLE_ASCII)
                // Lowercase letters and most symbols take two of the symbol's 80 characters.
                CodeEncoder.code39FullAscii(text).length > MAX_LINEAR -> InputCheck.error(Field.CONTENT, InputError.TOO_LONG, MAX_LINEAR.toString())
                else -> InputCheck.ok(text)
            }
            BarcodeFormat.ITF -> when {
                text.any { it !in '0'..'9' } -> InputCheck.error(Field.CONTENT, InputError.DIGITS_ONLY)
                text.length % 2 != 0 -> InputCheck.error(Field.CONTENT, InputError.EVEN_DIGITS)
                text.length > MAX_LINEAR -> InputCheck.error(Field.CONTENT, InputError.TOO_LONG, MAX_LINEAR.toString())
                else -> InputCheck.ok(text)
            }
            BarcodeFormat.CODABAR -> codabar(text.uppercase())
            else -> InputCheck.ok(text)
        }
    }

    /** EAN/UPC: [bodyLength] digits get their check digit; one more digit must be the right one. */
    private fun gtin(text: String, bodyLength: Int): InputCheck {
        if (text.any { it !in '0'..'9' }) return InputCheck.error(Field.CONTENT, InputError.DIGITS_ONLY)
        return when (text.length) {
            bodyLength -> InputCheck.ok(text + ProductCodes.checkDigit(text))
            bodyLength + 1 -> {
                val expected = ProductCodes.checkDigit(text.dropLast(1))
                if (expected == text.last() - '0') {
                    InputCheck.ok(text)
                } else {
                    InputCheck.error(Field.CONTENT, InputError.CHECK_DIGIT, expected.toString())
                }
            }
            else -> InputCheck.error(Field.CONTENT, InputError.WRONG_LENGTH, bodyLength.toString())
        }
    }

    private fun upcE(text: String): InputCheck {
        if (text.any { it !in '0'..'9' }) return InputCheck.error(Field.CONTENT, InputError.DIGITS_ONLY)
        if (text.length != 7 && text.length != 8) return InputCheck.error(Field.CONTENT, InputError.WRONG_LENGTH, "7")
        if (text[0] != '0' && text[0] != '1') return InputCheck.error(Field.CONTENT, InputError.UPCE_START)
        if (text.length == 8) {
            val upcA = ProductCodes.upcEToUpcA(text) ?: return InputCheck.error(Field.CONTENT, InputError.WRONG_LENGTH, "7")
            val expected = ProductCodes.checkDigit(upcA.dropLast(1))
            if (expected != text.last() - '0') return InputCheck.error(Field.CONTENT, InputError.CHECK_DIGIT, expected.toString())
        }
        return InputCheck.ok(text)
    }

    private fun codabar(text: String): InputCheck {
        val guards = "ABCD"
        val startsGuard = text.first() in guards
        val endsGuard = text.last() in guards
        if (startsGuard != endsGuard || (startsGuard && text.length < 3)) {
            return InputCheck.error(Field.CONTENT, InputError.CODABAR_GUARDS)
        }
        val body = if (startsGuard) text.substring(1, text.length - 1) else text
        return when {
            body.isEmpty() || body.any { it !in CODABAR_SET } -> InputCheck.error(Field.CONTENT, InputError.CODABAR_CHARACTERS)
            text.length > MAX_LINEAR -> InputCheck.error(Field.CONTENT, InputError.TOO_LONG, MAX_LINEAR.toString())
            else -> InputCheck.ok(text)
        }
    }

    /** Printable ASCII (letters, digits and keyboard symbols), up to [max] characters. */
    private fun printable(text: String, max: Int): InputCheck = when {
        text.isEmpty() -> InputCheck.EMPTY
        text.any { it.code !in 32..126 } -> InputCheck.error(Field.CONTENT, InputError.PRINTABLE_ASCII)
        text.length > max -> InputCheck.error(Field.CONTENT, InputError.TOO_LONG, max.toString())
        else -> InputCheck.ok(text)
    }

    /**
     * An ISBN-13 (978… or 979…, 12 digits get their check digit) or an ISBN-10, which becomes its
     * ISBN-13. Dashes and spaces are fine. The code is the EAN-13 books carry.
     */
    private fun isbn(raw: String): InputCheck {
        val text = raw.filterNot { it == '-' || it.isWhitespace() }.uppercase()
        if (text.isEmpty()) return InputCheck.EMPTY
        if (text.length == 10) {
            val body = text.take(9)
            if (!body.all { it in '0'..'9' } || !(text[9] in '0'..'9' || text[9] == 'X')) return InputCheck.error(Field.CONTENT, InputError.ISBN)
            val expected = isbn10Check(body)
            if (text[9] != expected) return InputCheck.error(Field.CONTENT, InputError.CHECK_DIGIT, expected.toString())
            val ean = "978$body"
            return InputCheck.ok(ean + ProductCodes.checkDigit(ean))
        }
        if ((text.length != 12 && text.length != 13) || !text.all { it in '0'..'9' } || !(text.startsWith("978") || text.startsWith("979"))) {
            return InputCheck.error(Field.CONTENT, InputError.ISBN)
        }
        return gtin(text, 12)
    }

    /** ISBN-10's check character: weights 10 down to 2, mod 11, 10 written as X. */
    private fun isbn10Check(body: String): Char {
        var sum = 0
        for (i in body.indices) sum += (10 - i) * (body[i] - '0')
        val check = (11 - sum % 11) % 11
        return if (check == 10) 'X' else '0' + check
    }

    /** GS1 data as (AI)value…; [max] data characters (AIs and values) when the format limits it. */
    private fun gs1(raw: String, max: Int?): InputCheck {
        if (raw.isBlank()) return InputCheck.EMPTY
        val elements = Gs1Input.parse(raw) ?: return InputCheck.error(Field.CONTENT, InputError.GS1_FORMAT)
        Gs1Input.problem(elements)?.let { return InputCheck.error(Field.CONTENT, InputError.GS1_VALUE, it) }
        val length = Gs1Input.raw(elements).count { it != Gs1Input.FNC1 }
        if (max != null && length > max) return InputCheck.error(Field.CONTENT, InputError.TOO_LONG, max.toString())
        return InputCheck.ok(Gs1Input.hri(elements))
    }

    /**
     * A GTIN for DataBar: 13 digits get their check digit, 14 must have the right one; "(01)" in
     * front is fine. The code's text is "(01)" and the 14 digits, as scanners report it. DataBar
     * Limited takes only GTINs starting with 0 or 1.
     */
    private fun dataBar(raw: String, limited: Boolean): InputCheck {
        val text = raw.filterNot { it.isWhitespace() }.removePrefix("(01)")
        if (text.isEmpty()) return InputCheck.EMPTY
        val check = gtin(text, 13)
        val gtin = check.content ?: return check
        if (limited && gtin[0] != '0' && gtin[0] != '1') return InputCheck.error(Field.CONTENT, InputError.DATABAR_LIMITED_START)
        return InputCheck.ok("(01)$gtin")
    }

    /**
     * Code 32, the Italian pharmacode: 8 digits and a check digit (doubled-digit sums, as zxing-cpp's
     * Code 32 reader checks it); an "A" in front is fine. The code's text is "A" and the 9 digits.
     */
    private fun code32(raw: String): InputCheck {
        val text = raw.trim().uppercase().removePrefix("A")
        if (text.isEmpty()) return InputCheck.EMPTY
        if (text.any { it !in '0'..'9' }) return InputCheck.error(Field.CONTENT, InputError.DIGITS_ONLY)
        return when (text.length) {
            8 -> InputCheck.ok("A" + text + code32Check(text))
            9 -> {
                val expected = code32Check(text.take(8))
                if (expected == text.last() - '0') InputCheck.ok("A$text") else InputCheck.error(Field.CONTENT, InputError.CHECK_DIGIT, expected.toString())
            }
            else -> InputCheck.error(Field.CONTENT, InputError.WRONG_LENGTH, "8")
        }
    }

    internal fun code32Check(digits: String): Int {
        var sum = 0
        for (i in 0 until 8 step 2) {
            val doubled = 2 * (digits[i + 1] - '0')
            sum += (digits[i] - '0') + doubled % 10 + doubled / 10
        }
        return sum % 10
    }

    /**
     * PZN, the German pharmacy number: 7 digits and a check digit (weights 1 to 7, mod 11; numbers
     * whose check would be 10 aren't issued); "PZN" and "-" in front are fine. The code's text is "-"
     * and the 8 digits, the Code 39 data scanners read.
     */
    private fun pzn(raw: String): InputCheck {
        val text = raw.filterNot { it.isWhitespace() }.uppercase().removePrefix("PZN").removePrefix("-")
        if (text.isEmpty()) return InputCheck.EMPTY
        if (text.any { it !in '0'..'9' }) return InputCheck.error(Field.CONTENT, InputError.DIGITS_ONLY)
        if (text.length != 7 && text.length != 8) return InputCheck.error(Field.CONTENT, InputError.WRONG_LENGTH, "7")
        val expected = pznCheck(text.take(7)) ?: return InputCheck.error(Field.CONTENT, InputError.PZN_NUMBER)
        if (text.length == 8 && text.last() - '0' != expected) return InputCheck.error(Field.CONTENT, InputError.CHECK_DIGIT, expected.toString())
        return InputCheck.ok("-" + text.take(7) + expected)
    }

    private fun pznCheck(digits: String): Int? {
        var sum = 0
        for (i in 0 until 7) sum += (i + 1) * (digits[i] - '0')
        return (sum % 11).takeIf { it < 10 }
    }

    /** The most characters a Telepen symbol holds. */
    private const val TELEPEN_MAX = 69
}
