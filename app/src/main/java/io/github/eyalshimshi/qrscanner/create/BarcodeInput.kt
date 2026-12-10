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

/** Input rules for barcodes (SPEC-04 §4), matching what ZXing's writers accept. */
object BarcodeInput {

    private const val MAX_LINEAR = 80
    private const val CODE39_SET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ-. $/+%"
    private const val CODABAR_SET = "0123456789-$:/.+"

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
}
