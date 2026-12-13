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

    private fun ok(template: Template, input: String): String? = BarcodeInput.check(template, input).content

    private fun error(template: Template, input: String): Pair<InputError?, String?> =
        BarcodeInput.check(template, input).let { it.error to it.arg }

    @Test
    fun isbnBecomesTheBooksEan13() {
        assertEquals("9780306406157", ok(Template.ISBN, "0-306-40615-2"))
        assertEquals("9780306406157", ok(Template.ISBN, "978-0-306-40615"))
        assertEquals(InputError.CHECK_DIGIT to "2", error(Template.ISBN, "0306406153"))
        assertEquals(InputError.ISBN to null, error(Template.ISBN, "4006381333931"))
    }

    @Test
    fun itf14TakesAGtin() {
        assertEquals("00012345678905", ok(Template.ITF_14, "0001234567890"))
        assertEquals(InputError.CHECK_DIGIT to "5", error(Template.ITF_14, "00012345678906"))
        assertEquals(InputError.WRONG_LENGTH to "13", error(Template.ITF_14, "12345678"))
    }

    @Test
    fun gs1DataIsCheckedAndWrittenTheWayScannersPrintIt() {
        assertEquals("(01)09501101530003(17)251231(10)AB12", ok(Template.GS1_128, " (01)0950110153 0003 (17)251231(10)AB12"))
        assertEquals(InputError.GS1_FORMAT to null, error(Template.GS1_128, "0109501101530003"))
        assertEquals(InputError.GS1_VALUE to "01", error(Template.GS1_128, "(01)09501101530004"))
        assertEquals(InputError.GS1_VALUE to "17", error(Template.GS1_128, "(17)2512"))
        assertEquals(InputError.GS1_VALUE to "999", error(Template.GS1_128, "(999)1"))
        assertEquals(InputError.TOO_LONG to "48", error(Template.GS1_128, "(10)" + "A".repeat(20) + "(21)" + "B".repeat(20) + "(01)09501101530003"))
        assertEquals("(01)98898765432106(3202)012345(15)991231", ok(Template.DATA_BAR_EXPANDED, "(01)98898765432106 (3202)012345 (15)991231"))
    }

    @Test
    fun gs1128SeparatesVariableLengthValues() {
        val elements = Gs1Input.parse("(10)AB12(01)09501101530003(17)251231(21)X")!!
        assertEquals("10AB12${Gs1Input.FNC1}010950110153000317251231" + "21X", Gs1Input.raw(elements))
    }

    @Test
    fun dataBarTakesAGtin() {
        assertEquals("(01)09501101530003", ok(Template.DATA_BAR, "0950110153000"))
        assertEquals("(01)09501101530003", ok(Template.DATA_BAR, "(01) 09501101530003"))
        assertEquals("(01)15012345678907", ok(Template.DATA_BAR_LIMITED, "1501234567890"))
        assertEquals(InputError.DATABAR_LIMITED_START to null, error(Template.DATA_BAR_LIMITED, "2501234567890"))
    }

    @Test
    fun pharmacyCodes() {
        assertEquals("A123456788", ok(Template.CODE_32, "12345678"))
        assertEquals("A123456788", ok(Template.CODE_32, "a123456788"))
        assertEquals(InputError.CHECK_DIGIT to "8", error(Template.CODE_32, "123456789"))
        assertEquals("-04585084", ok(Template.PZN, "PZN-0458508"))
        assertEquals("-04585084", ok(Template.PZN, "04585084"))
        assertEquals(InputError.CHECK_DIGIT to "4", error(Template.PZN, "04585085"))
        // 1·0 + 2·0 + 3·0 + 4·0 + 5·0 + 6·0 + 7·3 = 21 ≡ 10 (mod 11): never issued.
        assertEquals(InputError.PZN_NUMBER to null, error(Template.PZN, "0000003"))
    }

    @Test
    fun microQrTakesKeyboardTextRmqrAnyAndMaxiCodeLatin1() {
        assertEquals("Hi there!", ok(Template.MICRO_QR, "Hi there!"))
        // Micro QR has no ECI: readers guess the character set of other text, and "°" reads as Shift_JIS.
        assertEquals(InputError.PRINTABLE_ASCII to null, error(Template.MICRO_QR, "25\u00b0C"))
        assertEquals("\u05E9\u05DC\u05D5\u05DD", ok(Template.RMQR, "\u05E9\u05DC\u05D5\u05DD"))
        assertEquals("caf\u00e9 25\u00b0C", ok(Template.MAXICODE, "caf\u00e9 25\u00b0C"))
        assertEquals(InputError.LATIN_ONLY to null, error(Template.MAXICODE, "\uD83D\uDE00"))
    }

    @Test
    fun fullAsciiCode39TakesAnyPrintableText() {
        assertEquals("Hello, world!", ok(Template.CODE_39_FULL_ASCII, "Hello, world!"))
        assertEquals(InputError.PRINTABLE_ASCII to null, error(Template.CODE_39_FULL_ASCII, "caf\u00e9"))
        // Lowercase letters and most symbols take two Code 39 characters; a symbol holds 80.
        assertEquals("a".repeat(40), ok(Template.CODE_39_FULL_ASCII, "a".repeat(40)))
        assertEquals(InputError.TOO_LONG to "80", error(Template.CODE_39_FULL_ASCII, "a".repeat(41)))
    }
}
