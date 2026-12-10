package io.github.eyalshimshi.qrscanner.create

import io.github.eyalshimshi.qrscanner.scan.BarcodeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BarcodeInputTest {

    private fun ok(format: BarcodeFormat, input: String): String? = BarcodeInput.check(format, input).content

    private fun error(format: BarcodeFormat, input: String): Pair<InputError?, String?> =
        BarcodeInput.check(format, input).let { it.error to it.arg }

    @Test
    fun retailCodesGetOrCheckTheirCheckDigit() {
        assertEquals("4006381333931", ok(BarcodeFormat.EAN_13, "400638133393"))
        assertEquals("4006381333931", ok(BarcodeFormat.EAN_13, " 4006381333931 "))
        assertEquals(InputError.CHECK_DIGIT to "1", error(BarcodeFormat.EAN_13, "4006381333932"))
        assertEquals(InputError.WRONG_LENGTH to "12", error(BarcodeFormat.EAN_13, "123"))
        assertEquals(InputError.DIGITS_ONLY to null, error(BarcodeFormat.EAN_13, "40063813339a"))
        assertEquals("96385074", ok(BarcodeFormat.EAN_8, "9638507"))
        assertEquals("036000291452", ok(BarcodeFormat.UPC_A, "03600029145"))
    }

    @Test
    fun upcE() {
        assertEquals("0123456", ok(BarcodeFormat.UPC_E, "0123456"))
        assertEquals("01234565", ok(BarcodeFormat.UPC_E, "01234565"))
        assertEquals(InputError.CHECK_DIGIT to "5", error(BarcodeFormat.UPC_E, "01234567"))
        assertEquals(InputError.UPCE_START to null, error(BarcodeFormat.UPC_E, "2123456"))
        assertEquals(InputError.WRONG_LENGTH to "7", error(BarcodeFormat.UPC_E, "012345"))
    }

    @Test
    fun textBarcodes() {
        assertEquals("HELLO-1", ok(BarcodeFormat.CODE_39, "hello-1"))
        assertEquals(InputError.CODE39_CHARACTERS to null, error(BarcodeFormat.CODE_39, "a_b"))
        assertEquals("Hello, world!", ok(BarcodeFormat.CODE_128, "Hello, world!"))
        assertEquals(InputError.PRINTABLE_ASCII to null, error(BarcodeFormat.CODE_128, "caf\u00e9"))
        assertEquals(InputError.TOO_LONG to "80", error(BarcodeFormat.CODE_128, "x".repeat(81)))
    }

    @Test
    fun itfAndCodabar() {
        assertEquals("12345678", ok(BarcodeFormat.ITF, "12345678"))
        assertEquals(InputError.EVEN_DIGITS to null, error(BarcodeFormat.ITF, "123"))
        assertEquals("A40156B", ok(BarcodeFormat.CODABAR, "a40156b"))
        assertEquals("40156", ok(BarcodeFormat.CODABAR, "40156"))
        assertEquals(InputError.CODABAR_GUARDS to null, error(BarcodeFormat.CODABAR, "A40156"))
        assertEquals(InputError.CODABAR_CHARACTERS to null, error(BarcodeFormat.CODABAR, "40X56"))
    }

    @Test
    fun twoDimensionalCodesTakeAnyText() {
        assertEquals("  spaces kept ", ok(BarcodeFormat.DATA_MATRIX, "  spaces kept "))
        assertNull(ok(BarcodeFormat.QR_CODE, ""))
    }
}
