/*
 * The expected module rows are zint's test vectors from backend/tests/test_rss.c
 * (https://github.com/zint/zint, Copyright (C) 2019-2026 Robin Stuart <rstuart114@gmail.com>,
 * BSD-3-Clause; the license text is in DataBarEncoder.kt). zint checked them against the symbols
 * printed in ISO/IEC 24724:2011 and the GS1 General Specifications, and against BWIPP.
 */
package io.github.eyalshimshi.qrscanner.create.symbols

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.oned.rss.RSS14Reader
import com.google.zxing.oned.rss.expanded.RSSExpandedReader
import io.github.eyalshimshi.qrscanner.create.CodeMatrix
import io.github.eyalshimshi.qrscanner.create.EncodeException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * DataBar rows compared with published symbols, and read back with ZXing's Java readers (drawn with
 * whole pixels per module and a 10-module quiet zone). ZXing has no DataBar Limited reader.
 */
class DataBarEncoderTest {

    @Test
    fun omniMatchesPublishedSymbols() {
        for ((gtin, expected) in OMNI) assertRow(gtin, expected, DataBarEncoder.omni(gtin))
    }

    @Test
    fun limitedMatchesPublishedSymbols() {
        for ((gtin, expected) in LIMITED) assertRow(gtin, expected, DataBarEncoder.limited(gtin))
    }

    @Test
    fun expandedMatchesPublishedSymbols() {
        for ((hri, expected) in EXPANDED) assertRow(hri, expected, DataBarEncoder.expanded(hri))
    }

    @Test
    fun omniReadsBackAsTheGtin() {
        // ZXing reports the 14 digits, without "(01)".
        val cases = listOf(
            "0001234567890" to "00012345678905",
            "0950110153000" to "09501101530003",
            "2001234567890" to "20012345678909",
            "0000000000000" to "00000000000000",
            "9999999999999" to "99999999999997",
            "12380000000008" to "12380000000008",
        )
        for ((gtin, text) in cases) assertEquals(gtin, text, readOmni(DataBarEncoder.omni(gtin)))
    }

    @Test
    fun expandedReadsBackAsTheSameText() {
        val cases = listOf(
            // Compressed (01)9… methods: 3103; 3202 and 3203; 310x/320x with and without a date; 392x; 393x
            "(01)90012345678908(3103)001750",
            "(01)90614141000015(3202)000150",
            "(01)90012345678908(3203)022767",
            "(01)90012345678908(3103)032768",
            "(01)98898765432106(3202)012345(15)991231",
            "(01)90012345678908(3100)099999(13)201209",
            "(01)90012345678908(3922)795",
            "(01)90012345678908(3932)0081234",
            // Method "1": (01) and anything after it
            "(01)12345678901231",
            "(01)12345678901231(10)1",
            "(01)00012345678905(10)ABC123",
            "(01)09501101530003(17)140704(10)AB-123",
            // Method "00": numeric, alphanumeric and ISO/IEC 646 data, FNC1 after variable-length AIs
            "(10)12A",
            "(10)ABC123(21)XYZ",
            "(90)A1234567C",
            "(91)a1234ABCDEFGb",
            "(91)!\"%&'*+,-./:;<=>?_",
            "(91)1234567890123",
            "(00)006141411234567890",
            "(02)00012345678905(37)12(400)PO-1",
            "(8005)000365(3103)000123",
            "(421)528A1234(7003)2101011230",
            "(11)251231(17)271231(10)L1",
            "(255)9501101534001(17)160531(3902)050",
            // 22 symbol characters, the most a symbol has
            "(90)123456789012345678901234567890(91)123456789012345678901234567890(20)12",
        )
        for (hri in cases) assertEquals(hri, readExpanded(DataBarEncoder.expanded(hri)))
    }

    @Test
    fun checkDigitIsAddedOrChecked() {
        assertEquals(modules(DataBarEncoder.omni("0950110153000")), modules(DataBarEncoder.omni("09501101530003")))
        assertEquals(modules(DataBarEncoder.limited("0950110153000")), modules(DataBarEncoder.limited("09501101530003")))
        val wrong = assertThrows(EncodeException::class.java) { DataBarEncoder.omni("09501101530004") }
        assertTrue(wrong.message, wrong.message!!.contains('3'))
    }

    @Test
    fun badGtinsAreRefused() {
        for (gtin in listOf("", "095011015300", "095011015300031", "O950110153000", "(01)09501101530003")) {
            assertThrows(gtin, EncodeException::class.java) { DataBarEncoder.omni(gtin) }
            assertThrows(gtin, EncodeException::class.java) { DataBarEncoder.limited(gtin) }
        }
        assertThrows(EncodeException::class.java) { DataBarEncoder.limited("98898765432106") }
        assertThrows(EncodeException::class.java) { DataBarEncoder.limited("2001234567890") }
    }

    @Test
    fun expandedHoldsUpTo74Characters() {
        val most = "(01)12345678901231(91)" + "1".repeat(56)
        assertEquals(543, DataBarEncoder.expanded(most).width)
        assertThrows(EncodeException::class.java) { DataBarEncoder.expanded(most + "1") }
        // Letters take more room than digits: 40 lowercase letters are too many.
        assertThrows(EncodeException::class.java) { DataBarEncoder.expanded("(91)" + "a".repeat(40)) }
    }

    @Test
    fun badGs1DataIsRefused() {
        val cases = listOf(
            "",
            "0112345678901231",
            "(01)12345678901234",
            "(01)1234567890128",
            "(10)",
            "(1)12",
            "(23)123",
            "(10)ABC(",
            "(3103)12A456",
            "(10)AB CD",
            "(10)" + "A".repeat(21),
            "(8010)#12",
        )
        for (hri in cases) assertThrows(hri, EncodeException::class.java) { DataBarEncoder.expanded(hri) }
    }

    private fun assertRow(label: String, expected: String, matrix: CodeMatrix) {
        assertEquals("$label height", 1, matrix.height)
        assertEquals(label, expected, modules(matrix))
    }

    private fun modules(matrix: CodeMatrix): String {
        val text = StringBuilder()
        for (x in 0 until matrix.width) text.append(if (matrix[x, 0]) '1' else '0')
        return text.toString()
    }

    private fun bitmap(matrix: CodeMatrix): BinaryBitmap {
        val width = (matrix.width + 2 * QUIET) * SCALE
        val pixels = IntArray(width * ROWS)
        for (y in 0 until ROWS) {
            for (x in 0 until width) {
                val module = x / SCALE - QUIET
                val dark = module in 0 until matrix.width && matrix[module, 0]
                pixels[y * width + x] = if (dark) BLACK else WHITE
            }
        }
        return BinaryBitmap(HybridBinarizer(RGBLuminanceSource(width, ROWS, pixels)))
    }

    private fun readOmni(matrix: CodeMatrix): String = RSS14Reader().decode(bitmap(matrix)).text

    private fun readExpanded(matrix: CodeMatrix): String = RSSExpandedReader().decode(bitmap(matrix)).text

    private companion object {
        const val QUIET = 10
        const val SCALE = 3
        const val ROWS = 30
        const val BLACK = 0xFF000000.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()

        val OMNI = listOf(
            // GS1 General Specifications Figure 5.5.2.1.1-1
            "0950110153001" to "010000010100000101000111110000010111101101011100100011011101000101100000000111001110110111001101",
            // ISO/IEC 24724:2011 Figures 1, 2 and 4
            "2001234567890" to "010100011101000001001111111000010100110110111110110000010010100101100000000111000110110110001101",
            "0441234567890" to "010010001000010001000111000000010101000001100110101100100100000101111110000011000010100011100101",
            "0001234567890" to "010101001000000001001111111000010111001011011110111001010110000101111111000111001100111101110101",
            // Character group boundaries, the largest value, and a GTIN with its check digit
            "0000004537077" to "010101001000000001000111000000010111111101001010101010110000000101111100000111011111111011010101",
            "9999999999999" to "010010111011100001000111111110010111101101001110100011111101010101111111000001000111110101011101",
            "02001234567893" to "010100001000000101000100000000010100110100111100101111011100010101111111000001001001110111000101",
        )

        val LIMITED = listOf(
            // ISO/IEC 24724:2011 Figures 7, 8 and F.2
            "1501234567890" to "0100011001100011011010100111010010101101001101001001011000110111001100110100000",
            "0031234567890" to "0101010000010010001000010111001010110110100101011000001010010010110000010100000",
            "0009876543210" to "0101010010010011000011000001010110100101100101000100010100010000010010010100000",
            // Character group boundaries and the largest value
            "0000002013571" to "0101010101010000001100000011010101101010001101010101010100000010000001110100000",
            "1999999999999" to "0100111100110110101101111101010101101011000101010000101110001101011110010100000",
            "1651257071912" to "0100000111100011110101010101010111010100100101010101010101111110111111110100000",
        )

        val EXPANDED = listOf(
            // ISO/IEC 24724:2011 Figure 10
            "(01)98898765432106(3202)012345(15)991231" to
                "0100100001100011011011111111000010111000011001010001101000000110001010111111000011101001110000001001" +
                "0100111110111001100011111100001011101100000100100100011110010110001011111111001110001101111010000101",
            // ISO/IEC 24724:2011 Figure 11
            "(01)90012345678908(3103)001750" to
                "0101110010000010011011111111000010111000010011000101011110111001100010111100000011100101110001110111" +
                "011110101111000110001111110000101011000010011111010",
            // ISO/IEC 24724:2011 Figure F.3
            "(10)12A" to
                "0101000001101000001011111111000010100010000000101101011111001001110010111100000000100111011111110101" +
                "01",
            // GS1 General Specifications Figure 5.5.2.3.1-1
            "(01)90614141000015(3202)000150" to
                "0101100011001100001011111111000010100100010000111101110011100010100010111100000011100111010111111011" +
                "010100000100000110001111110000101000000100011010010",
            // ISO/IEC 24724:2011 7.2.5.4.1, method "1"
            "(01)00012345678905(10)ABC123" to
                "0100011000001011011011111111000010110011000010111101011110011011111010111110000001100010110000110111" +
                "0001111011010111100011111100001011100011001000010100111011111101101011111111001110010110111111011100" +
                "11011100101111100011110000001010",
            // Method "0101" with the largest (3203) weight
            "(01)90012345678908(3203)022767" to
                "0101110010011000001011111111000010100111000100001101011110111001100010111100000011100101110001110111" +
                "011110111011000110001111110000101101111101110111010",
            // Method "01100" with a following AI
            "(01)90012345678908(3922)795(20)01" to
                "0100011011000011001011111111000010111100010000101001011110011011111010111111000011100010110000110111" +
                "0001111011010111100011111100001010011110111010000110001110001011001011111111001110100111110001110101",
            // ISO/IEC 24724:2011 7.2.5.4.6, method "01101"
            "(01)90012345678908(3932)0081234" to
                "0100111000010110001011111111000010111010000011001001011110011011111010111111000011100010110000110111" +
                "0001111011010111100011111100001011000011010111100100111110001011101011111111001110001101111001011101",
            // Method "0111000" with a date, "0111001" without
            "(01)90012345678908(3102)099999(11)201209" to
                "0100010111100100001011111111000010100011011100001001011110011011111010111111000011100010110000110111" +
                "0001111011010111100011111100001010111100100001000100000011100101001011111111001110010000100100011101",
            "(01)90012345678908(3201)099999" to
                "0100010111001000011011111111000010111010001100001001011110011011111010111111000011100010110000110111" +
                "0001111011010111100011111100001011000100001101100111010000111011101011111111001110011001111010000101",
            // GS1 General Specifications 2.6.2.1 Example 3
            "(255)9501101534001(17)160531(3902)050" to
                "0101100100011001111011111111000010100000010101100001100001100111001010111110000001100100001110100001" +
                "0010000110111110100011111100001010010111111001110111000010010100001011111111001110000100001100110100" +
                "010000001101001000110000000010111010011110011101110010110001100010111111111001101",
            // General-purpose field: ISO/IEC 646, alphanumeric and numeric latches, an odd last digit
            "(91)a1234ABCDEFGb" to
                "0100001000111001101011111111000010110010000100000101011011111100111010111110000001100001101101000111" +
                "0000111000010101100011111100001010011100001011000100000010011011001011111111001110100000111001000101" +
                "0011011111100110001111000000101110111010011000010",
            "(91)A1234567C" to
                "0101000001110010011011111111000010110000010001011101011111101111010010111111000011101001101111101111" +
                "00001111010110011000111111000010110001000001101101110111101111010010111111110011101",
            "(91)123" to
                "0101000001100001001011111111000010110010000100000101000111110101110010111100000000100000110001101001" +
                "01",
        )
    }
}
