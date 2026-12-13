package io.github.eyalshimshi.qrscanner.create

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import io.github.eyalshimshi.qrscanner.scan.BarcodeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Creates each format and reads it back with ZXing's Java readers, drawn the way CodeImage draws
 * (whole pixels per module, each format's quiet zone). The app's own self-check uses zxing-cpp.
 */
class CodeEncoderTest {

    private fun read(matrix: CodeMatrix, format: BarcodeFormat): String {
        val quiet = CodeEncoder.quietZone(format)
        val scale = if (format.isLinear) 3 else 4
        val width = (matrix.width + 2 * quiet) * scale
        val height = if (format.isLinear) 90 else (matrix.height + 2 * quiet) * scale
        val pixels = IntArray(width * height) { WHITE }
        for (y in 0 until height) {
            for (x in 0 until width) {
                val mx = x / scale - quiet
                val my = if (format.isLinear) 0 else y / scale - quiet
                val inBars = !format.isLinear || y in 15 until height - 15
                if (inBars && mx in 0 until matrix.width && my in 0 until matrix.height && matrix[mx, my]) pixels[y * width + x] = BLACK
            }
        }
        val hints = HashMap<DecodeHintType, Any>()
        hints[DecodeHintType.POSSIBLE_FORMATS] = listOf(CodeEncoder.toZxing(format))
        hints[DecodeHintType.TRY_HARDER] = true
        if (format == BarcodeFormat.QR_CODE || format == BarcodeFormat.DATA_MATRIX) hints[DecodeHintType.PURE_BARCODE] = true
        val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(width, height, pixels)))
        return MultiFormatReader().decode(bitmap, hints).text
    }

    private fun assertRoundTrip(format: BarcodeFormat, input: String, expected: String = input) {
        val check = BarcodeInput.check(format, input)
        assertTrue("$format input \"$input\": $check", check.isValid)
        val payload = check.content!!
        val read = read(CodeEncoder.encode(payload, format), format)
        assertEquals("$format", expected, read)
        assertTrue("$format: \"$read\" should match \"$payload\"", CodeImage.matches(format, payload, read))
    }

    @Test
    fun qrCodes() {
        assertRoundTrip(BarcodeFormat.QR_CODE, "https://example.com/?q=1")
        assertRoundTrip(BarcodeFormat.QR_CODE, "WIFI:T:WPA;S:HomeNet;P:secret12;;")
        assertRoundTrip(BarcodeFormat.QR_CODE, "\u05E9\u05DC\u05D5\u05DD \u05E2\u05D5\u05DC\u05DD \uD83D\uDE00")
        assertRoundTrip(BarcodeFormat.QR_CODE, "caf\u00e9 \u00fcber")
    }

    @Test
    fun longTextFallsBackToLowErrorCorrection() {
        // Version 40-M holds 2331 bytes; version 40-L holds 2953.
        val text = "x".repeat(2600)
        assertRoundTrip(BarcodeFormat.QR_CODE, text)
    }

    @Test(expected = EncodeException::class)
    fun tooMuchTextFailsCleanly() {
        CodeEncoder.encode("x".repeat(3000), BarcodeFormat.QR_CODE)
    }

    @Test
    fun otherTwoDimensionalCodes() {
        for (format in listOf(BarcodeFormat.DATA_MATRIX, BarcodeFormat.AZTEC, BarcodeFormat.PDF_417)) {
            assertRoundTrip(format, "QR Scanner 1.0")
            assertRoundTrip(format, "\u05E9\u05DC\u05D5\u05DD \u05E2\u05D5\u05DC\u05DD")
        }
    }

    @Test
    fun retailBarcodes() {
        assertRoundTrip(BarcodeFormat.EAN_13, "400638133393", "4006381333931")
        assertRoundTrip(BarcodeFormat.EAN_8, "9638507", "96385074")
        assertRoundTrip(BarcodeFormat.UPC_A, "03600029145", "036000291452")
        assertRoundTrip(BarcodeFormat.UPC_E, "0123456", "01234565")
    }

    @Test
    fun textBarcodes() {
        assertRoundTrip(BarcodeFormat.CODE_128, "QR Scanner, v1.0!")
        assertRoundTrip(BarcodeFormat.CODE_39, "abc-123", "ABC-123")
        assertRoundTrip(BarcodeFormat.CODE_93, "ABC-123 $/+%")
        assertRoundTrip(BarcodeFormat.ITF, "00012345678905")
        // ZXing reports Codabar without its start and stop letters.
        assertRoundTrip(BarcodeFormat.CODABAR, "40156", "40156")
        assertRoundTrip(BarcodeFormat.CODABAR, "B40156D", "40156")
    }

    @Test
    fun retailCodesMatchTheWayZxingCppReportsThem() {
        // zxing-cpp 3.1.1 reports UPC-A as a 13-digit EAN-13, and UPC-E as the 13 digits of its UPC-A.
        assertTrue(CodeImage.matches(BarcodeFormat.UPC_A, "036000291452", "0036000291452"))
        assertTrue(CodeImage.matches(BarcodeFormat.UPC_E, "01234565", "0012345000065"))
        assertTrue(CodeImage.matches(BarcodeFormat.UPC_E, "0123456", "0012345000065"))
        assertFalse(CodeImage.matches(BarcodeFormat.UPC_E, "01234565", "0012345000072"))
        assertFalse(CodeImage.matches(BarcodeFormat.EAN_13, "4006381333931", "4006381333932"))
    }

    private companion object {
        const val BLACK = 0xFF000000.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
    }
}
