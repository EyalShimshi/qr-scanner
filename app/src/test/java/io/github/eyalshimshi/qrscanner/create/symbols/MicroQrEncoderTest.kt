package io.github.eyalshimshi.qrscanner.create.symbols

import io.github.eyalshimshi.qrscanner.create.CodeMatrix
import io.github.eyalshimshi.qrscanner.create.EncodeException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Compares MicroQrEncoder's symbols with zint's (backend/tests/test_qr.c, test_microqr_encode; item
 * numbers below; BSD-3-Clause, Copyright (C) 2019-2026 Robin Stuart), which zint also checks with
 * zxing-cpp and BWIPP. ZXing's Java readers can't read Micro QR Codes.
 */
class MicroQrEncoderTest {

    @Test
    fun isoExamples() {
        // #0: ISO/IEC 18004 Figure 2 (and I.2), M2-L; the best mask is 01
        assertModules(
            MicroQrEncoder.encodeAs("01234567", 2, 'L'),
            "1111111010101",
            "1000001011101",
            "1011101001101",
            "1011101001111",
            "1011101011100",
            "1000001010001",
            "1111111001111",
            "0000000001100",
            "1101000010001",
            "0110101010101",
            "1110011111110",
            "0001010000110",
            "1110100110111",
        )
        // #1: ISO/IEC 18004 Figure 38, M2-M; the best mask is 00
        assertModules(
            MicroQrEncoder.encodeAs("12345", 2, 'M'),
            "1111111010101",
            "1000001010000",
            "1011101011101",
            "1011101000011",
            "1011101001110",
            "1000001010001",
            "1111111000101",
            "0000000001011",
            "1110011110000",
            "0111100101100",
            "1110000001110",
            "0100100010101",
            "1111111010011",
        )
    }

    @Test
    fun explicitMasks() {
        // #3: mask 01
        assertModules(
            MicroQrEncoder.encodeAs("12345", 2, 'M', 1),
            "1111111010101",
            "1000001000001",
            "1011101001100",
            "1011101011101",
            "1011101000000",
            "1000001000000",
            "1111111010100",
            "0000000000101",
            "1110001011110",
            "0001101011101",
            "1000001111111",
            "0101010011011",
            "1110001011101",
        )
        // #4: mask 10
        assertModules(
            MicroQrEncoder.encodeAs("12345", 2, 'M', 2),
            "1111111010101",
            "1000001010001",
            "1011101001111",
            "1011101010110",
            "1011101011010",
            "1000001010110",
            "1111111010101",
            "0000000011010",
            "1110110110010",
            "0101001111001",
            "1010100101010",
            "0100011010010",
            "1111111010011",
        )
        // #5: mask 11
        assertModules(
            MicroQrEncoder.encodeAs("12345", 2, 'M', 3),
            "1111111010101",
            "1000001001110",
            "1011101010101",
            "1011101001001",
            "1011101010000",
            "1000001001001",
            "1111111001111",
            "0000000010101",
            "1110100011000",
            "0010110000110",
            "1111110000000",
            "0011100101101",
            "1010101111001",
        )
    }

    @Test
    fun numericModeInEveryVersion() {
        // #7: M1, full
        assertModules(
            MicroQrEncoder.encode("12345"),
            "11111110101",
            "10000010110",
            "10111010100",
            "10111010000",
            "10111010111",
            "10000010011",
            "11111110100",
            "00000000011",
            "11001110011",
            "01010001100",
            "11110000011",
        )
        // #10: M3-L, full: the last data codeword has 4 bits
        assertModules(
            MicroQrEncoder.encode(digits(23)),
            "111111101010101",
            "100000100110110",
            "101110100011111",
            "101110100100110",
            "101110101101010",
            "100000101010111",
            "111111101111110",
            "000000001000010",
            "111101100000100",
            "011110110100111",
            "110111110001111",
            "001111011000101",
            "110000101011000",
            "010011000101101",
            "100111010001111",
        )
        // #11: M3-M, full: the last data codeword has 4 bits
        assertModules(
            MicroQrEncoder.encode(digits(18)),
            "111111101010101",
            "100000100010110",
            "101110101101111",
            "101110101110110",
            "101110101011010",
            "100000101000111",
            "111111100001110",
            "000000001110010",
            "100001101110100",
            "010101111000111",
            "101010111001111",
            "001101001000100",
            "110001101011001",
            "001110000101101",
            "110011111001111",
        )
        // #13: M4-M, full
        assertModules(
            MicroQrEncoder.encode(digits(30)),
            "11111110101010101",
            "10000010011010001",
            "10111010000011001",
            "10111010001000100",
            "10111010100011001",
            "10000010011100001",
            "11111110001011100",
            "00000000000111001",
            "10100101011011001",
            "01000111000010011",
            "11001000110101000",
            "00101011111000100",
            "10100001001110011",
            "00000001010110011",
            "11010010101010000",
            "00001111000111000",
            "11100110111110111",
        )
        // #12: M4-L, full
        assertModules(
            MicroQrEncoder.encode(digits(35)),
            "11111110101010101",
            "10000010111010001",
            "10111010000011001",
            "10111010101000100",
            "10111010000011001",
            "10000010111100001",
            "11111110101011100",
            "00000000000111001",
            "10010111011011001",
            "00101001011010011",
            "11101001100101000",
            "00100011110000100",
            "11101101010110010",
            "01100001101110010",
            "11100000000010011",
            "01110010010111010",
            "11001001111110111",
        )
        // #14: M4-Q, full
        assertModules(
            MicroQrEncoder.encodeAs(digits(21), 4, 'Q'),
            "11111110101010101",
            "10000010010101101",
            "10111010010010101",
            "10111010100010111",
            "10111010000101010",
            "10000010110001101",
            "11111110010010000",
            "00000000101101010",
            "10110001110101010",
            "00000010001001111",
            "10011101011110100",
            "00001100000100111",
            "11111001110010001",
            "01110100011101101",
            "11110001010001110",
            "00000001110011011",
            "11011110011010100",
        )
    }

    @Test
    fun alphanumericAndByteModes() {
        // #17: alphanumeric, M2-L
        assertModules(
            MicroQrEncoder.encode("1ABCDE"),
            "1111111010101",
            "1000001011100",
            "1011101000101",
            "1011101001101",
            "1011101010111",
            "1000001010100",
            "1111111000001",
            "0000000001011",
            "1101000010011",
            "0001000110001",
            "1111101011010",
            "0010101010111",
            "1111101111110",
        )
        // #27: alphanumeric, M3-L
        assertModules(
            MicroQrEncoder.encode("ABCDEFGHIJKLM1"),
            "111111101010101",
            "100000101100010",
            "101110100100101",
            "101110100011011",
            "101110100010111",
            "100000100010110",
            "111111101110000",
            "000000000011101",
            "111110010000010",
            "001011101001111",
            "101111001010100",
            "000100011011011",
            "100011100001100",
            "000111010101111",
            "110010111100110",
        )
        // #35: byte, M3-M
        assertModules(
            MicroQrEncoder.encode("\u00E9"),
            "111111101010101",
            "100000101000101",
            "101110101011111",
            "101110101111010",
            "101110100111111",
            "100000100010011",
            "111111100001101",
            "000000000100100",
            "100010011101010",
            "000111100100111",
            "101101101000110",
            "010010011100000",
            "100011100101111",
            "001111011101000",
            "110100010100101",
        )
        // #36: byte, M4-L, full
        assertModules(
            MicroQrEncoder.encode("A1abcdefghijklm"),
            "11111110101010101",
            "10000010110110110",
            "10111010110001111",
            "10111010000000100",
            "10111010111010000",
            "10000010111111011",
            "11111110010101011",
            "00000000101001111",
            "10011101000110111",
            "01101100111101111",
            "10001101011010010",
            "00010000110101001",
            "10101100011011101",
            "01001101110000111",
            "10111111010111100",
            "01101110010001101",
            "11001111000011100",
        )
    }

    @Test
    fun picksTheSmallestVersion() {
        val sizes = listOf(
            "1" to 11, digits(5) to 11, digits(6) to 13, digits(10) to 13, digits(11) to 15, digits(23) to 15,
            digits(24) to 17, digits(35) to 17,
            "A" to 13, "ABCDEF" to 13, "ABCDEFG" to 15, letters(14) to 15, letters(15) to 17, letters(21) to 17,
            "a" to 15, "caf\u00E9" to 15, "a".repeat(9) to 15, "a".repeat(10) to 17, "a".repeat(15) to 17,
        )
        for ((text, size) in sizes) {
            val matrix = MicroQrEncoder.encode(text)
            assertEquals(text, size, matrix.width)
            assertEquals(text, size, matrix.height)
        }
    }

    @Test
    fun picksTheHighestErrorCorrectionThatFits() {
        // Symbol numbers: M1 0, M2-L 1, M2-M 2, M3-L 3, M3-M 4, M4-L 5, M4-M 6.
        val symbolNumbers = listOf(
            digits(5) to 0, digits(9) to 1, digits(8) to 2, digits(19) to 3, digits(18) to 4, digits(31) to 5, digits(30) to 6,
        )
        for ((text, symbolNumber) in symbolNumbers) {
            val data = (formatBits(MicroQrEncoder.encode(text)) xor 0x4445) ushr 10
            assertEquals(text, symbolNumber, data ushr 2)
        }
    }

    @Test
    fun formatInformation() {
        // ISO/IEC 18004 7.9.2: the symbol number and the mask, a BCH (15,5) code with generator 0x537
        // (ZXing's MatrixUtil.TYPE_INFO_POLY), XOR 0x4445 (zxing-cpp's FORMAT_INFO_MASK_MICRO).
        val symbols = listOf(
            Triple(1, 'L', 0), Triple(2, 'L', 1), Triple(2, 'M', 2), Triple(3, 'L', 3),
            Triple(3, 'M', 4), Triple(4, 'L', 5), Triple(4, 'M', 6), Triple(4, 'Q', 7),
        )
        for ((version, level, symbolNumber) in symbols) {
            for (mask in 0..3) {
                val matrix = MicroQrEncoder.encodeAs("1", version, level, mask)
                assertEquals("M$version-$level mask $mask", bch((symbolNumber shl 2) or mask, 0x537, 10) xor 0x4445, formatBits(matrix))
            }
        }
    }

    @Test
    fun tooLong() {
        for (text in listOf(digits(36), letters(22), "a".repeat(16))) {
            assertThrows(EncodeException::class.java) { MicroQrEncoder.encode(text) }
        }
        // Versions too small for the text, or without its mode.
        assertThrows(EncodeException::class.java) { MicroQrEncoder.encodeAs(digits(6), 1, 'L') }
        assertThrows(EncodeException::class.java) { MicroQrEncoder.encodeAs("A", 1, 'L') }
        assertThrows(EncodeException::class.java) { MicroQrEncoder.encodeAs("a", 2, 'L') }
    }

    @Test
    fun holdsOnlyIso88591() {
        for (text in listOf("", "\u20AC", "\u05E9\u05DC\u05D5\u05DD", "\uD83D\uDE00")) {
            assertThrows(EncodeException::class.java) { MicroQrEncoder.encode(text) }
        }
    }

    private fun assertModules(matrix: CodeMatrix, vararg rows: String) {
        val actual = (0 until matrix.height).joinToString("\n") { y ->
            (0 until matrix.width).joinToString("") { x -> if (matrix[x, y]) "1" else "0" }
        }
        assertEquals(rows.joinToString("\n"), actual)
    }

    /** The format information where zxing-cpp's ReadFormatInformation reads it: row 8 rightwards, then column 8 upwards. */
    private fun formatBits(matrix: CodeMatrix): Int {
        var bits = 0
        for (x in 1..8) bits = (bits shl 1) or (if (matrix[x, 8]) 1 else 0)
        for (y in 7 downTo 1) bits = (bits shl 1) or (if (matrix[8, y]) 1 else 0)
        return bits
    }

    /** [data] followed by the remainder of data * x^[checkBits] divided by [generator], over GF(2). */
    private fun bch(data: Int, generator: Int, checkBits: Int): Int {
        var remainder = data shl checkBits
        for (i in 30 downTo checkBits) {
            if (((remainder ushr i) and 1) == 1) remainder = remainder xor (generator shl (i - checkBits))
        }
        return (data shl checkBits) or remainder
    }

    /** "1234567890123…" */
    private fun digits(n: Int): String = String(CharArray(n) { '0' + (it + 1) % 10 })

    /** "ABC…XYZABC…" */
    private fun letters(n: Int): String = String(CharArray(n) { 'A' + it % 26 })
}
