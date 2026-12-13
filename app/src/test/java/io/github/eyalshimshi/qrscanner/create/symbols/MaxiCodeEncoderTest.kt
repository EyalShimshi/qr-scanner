package io.github.eyalshimshi.qrscanner.create.symbols

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.maxicode.MaxiCodeReader
import io.github.eyalshimshi.qrscanner.create.CodeMatrix
import io.github.eyalshimshi.qrscanner.create.EncodeException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Reads MaxiCodeEncoder's symbols back with ZXing's MaxiCodeReader, and compares some with zint's
 * (backend/tests/test_maxicode.c, test_encode #0, #12 and #18; BSD-3-Clause, Copyright (C) 2019-2026
 * Robin Stuart). #0 is ISO/IEC 16023:2000 Figure 2. The app's own self-check uses zxing-cpp.
 */
class MaxiCodeEncoderTest {

    /**
     * Draws [matrix] the way MaxiCodeReader.extractPureBits samples it (it splits the rectangle around
     * the dark pixels into 30 × 33 cells): each module a square, odd rows half a module to the right.
     * The pure reader doesn't need the bullseye. The texts here all have a dark module in column 0 of
     * an even row and in row 32, so the rectangle is the whole grid.
     */
    private fun read(matrix: CodeMatrix): String {
        val width = (matrix.width + 2 * BORDER) * SCALE
        val height = (matrix.height + 2 * BORDER) * SCALE
        val pixels = IntArray(width * height) { WHITE }
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (!matrix[x, y]) continue
                val left = (x + BORDER) * SCALE + (y % 2) * SCALE / 2
                val top = (y + BORDER) * SCALE
                for (py in top until top + SCALE) {
                    for (px in left until left + SCALE) pixels[py * width + px] = BLACK
                }
            }
        }
        val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(width, height, pixels)))
        return MaxiCodeReader().decode(bitmap, mapOf(DecodeHintType.PURE_BARCODE to true)).text
    }

    private fun assertReadsBack(text: String) {
        val matrix = MaxiCodeEncoder.encode(text)
        assertEquals(30, matrix.width)
        assertEquals(33, matrix.height)
        assertEquals(text, read(matrix))
    }

    private fun assertModules(expected: String, matrix: CodeMatrix) {
        val rows = (0 until matrix.height).joinToString("\n") { y ->
            (0 until matrix.width).joinToString("") { x -> if (matrix[x, y]) "1" else "0" }
        }
        assertEquals(expected, rows)
    }

    @Test
    fun readsBackText() {
        assertReadsBack("MaxiCode (19 chars)")
        assertReadsBack("QR Scanner 1.0 https://example.com/?q=1&r=2")
        assertReadsBack(
            "Comit\u00E9 Europ\u00E9en de Normalisation\u001Crue de Stassart 36\u001CB-1050 BRUXELLES\u001CTEL +3225196811",
        )
        // A Numeric Shift from Code Set B.
        assertReadsBack("abc123456789def")
    }

    @Test
    fun readsBackEveryLatin1Character() {
        for (start in 0 until 256 step 32) assertReadsBack(String(CharArray(32) { Char(start + it) }))
    }

    @Test
    fun endsInEveryCodeSet() {
        // Padding is in Code Set A, B or E: after locking in C or D comes Latch A.
        assertReadsBack("\u00C0\u00C1\u00C2\u00C3")
        assertReadsBack("\u00E0\u00E1\u00E2\u00E3")
        assertReadsBack("\u0001\u0002\u0003\u0004")
    }

    @Test
    fun holdsWhatZintHolds() {
        // zint's test_large: 138 digits (as Numeric Shifts), 93 in Code Set A, 91 after locking in E or C.
        assertReadsBack("1".repeat(138))
        assertReadsBack("A".repeat(93))
        assertReadsBack("\u0001".repeat(91))
        assertReadsBack("\u0080".repeat(91))
        for (text in listOf("1".repeat(139), "A".repeat(94), "\u0001".repeat(92), "\u0080".repeat(92))) {
            assertThrows(EncodeException::class.java) { MaxiCodeEncoder.encode(text) }
        }
    }

    @Test
    fun refusesWhatItCantHold() {
        for (text in listOf("", "\u05E9\u05DC\u05D5\u05DD", "\u20AC", "\uD83D\uDE00")) {
            assertThrows(EncodeException::class.java) { MaxiCodeEncoder.encode(text) }
        }
    }

    @Test
    fun matchesIsoFigure2() {
        val text = "THIS IS A 93 CHARACTER CODE SET A MESSAGE THAT FILLS A MODE 4, UNAPPENDED, MAXICODE SYMBOL..."
        assertModules(FIGURE_2, MaxiCodeEncoder.encode(text))
    }

    @Test
    fun matchesZintShiftsAndLatches() {
        // Latch B, Shift A, 2 Shift A, 3 Shift A, Latch A, Shift B, Latch B, 3 Shift A twice, Shift D.
        val text = "ABCDabcdAabcABabcABCabcABCDaABCabABCabcABC\u00E9a"
        assertModules(SHIFTS, MaxiCodeEncoder.encode(text))
    }

    @Test
    fun matchesZintMixedSets() {
        val text = "ABCDE12abcde1\u00C0\u00C1\u00C2\u00C3\u00A2\u00A3\u00A4\u00A51\u00E0\u00E1\u00E2\u00E3" +
            "abcde123A123456789\u00E0\u00E1\u00E2\u00E3\u00A2\u00A3\u00A4\u00A5abc"
        assertModules(MIXED_SETS, MaxiCodeEncoder.encode(text))
    }

    private companion object {
        const val SCALE = 6
        const val BORDER = 2
        const val BLACK = 0xFF000000.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()

        val FIGURE_2 = """
            011111010000001000001000100111
            000100000001000000001010000000
            001011001100100110110010010010
            100000010001100010010000000000
            001011000000101000001010110011
            111010001000001011001000111100
            100000000110000010010000000000
            000010100010010010001001111100
            111011100000001000000110000000
            000000011011000000010100011000
            101111000001010110001100000011
            001110001010000000111010001110
            000111100000000000100001011000
            100010000000000000000111001000
            100000001000000000011000001000
            000010111000000000000010000010
            111000001000000000001000001101
            011000000000000000001000100100
            000000101100000000001001010001
            101010001000000000100111001100
            001000011000000000011100001010
            000000000000000000110000100000
            101011001010100001000101010001
            100011110010101001101010001010
            011010000000000101011010011111
            000001110011111111111100010100
            001110100111000101011000011100
            110111011100100001101001010110
            000001011011101010010111001100
            111000110111100010001111011110
            101111010111111000010110111001
            001001101111101101101010011100
            001011000000111101100100001000
        """.trimIndent()

        val SHIFTS = """
            110000000011000000000011000011
            010000000001000000000001000000
            111010011100100110011110100101
            000000001100000000110000000000
            000000000110000000110000000010
            110110101100110110111101101100
            110000110000000000001100000000
            110000010000000000000100000000
            111001101001111001111010011110
            010101010011000000001000001100
            000000000001000010001000011111
            101010100110000000010010101000
            010101000010000000000001010101
            000000001000000000101000000000
            101010100000000000010010101010
            010101011000000000001101010110
            000000001000000000001000000001
            101010001000000000001010101000
            010101001100000000001001010111
            000000111000000000011000000010
            101010101000000000001110101000
            010101010110000000010101010100
            000000001110001111001100000001
            101010101111000001101110101000
            010101010101010101011101000110
            000000000000000000000000000110
            101010101010101010101101100100
            000010001010001010000101010000
            101000000111100010010001111100
            101001111000010101010110110010
            011101111110011111011100001000
            110001000010011110111101111000
            011010011011111110001000000010
        """.trimIndent()

        val MIXED_SETS = """
            000000001111111100000000111111
            000010101100111100000000111100
            011100101110000000100111010111
            001100000000111111110101010110
            001100000000111100010101101010
            101111011000101010011000110110
            000000001111111100100010111110
            000010101100000000111010111000
            011100101110011110111101000010
            000000001011001100010111111010
            000000000001000010000111111000
            110110001110000000011110101000
            111101000010000000001101010101
            111110110000000000100110010100
            010101101000000000010111001001
            010100110000000000001100001110
            000000101000000000001000001110
            101011110000000000001101101110
            010101101000000000000001010101
            000000000100000000010000000010
            101010100000000000000110101001
            010101010100000000000101010100
            000000001010001011100000000011
            101010101011000001011010101000
            010101010101010101011001101001
            000000000000000000001010110000
            101010101010101010100111000000
            001010111101110100110011111010
            011101101010101100110000010101
            011100101111011110010010111010
            100101101011010111110011101011
            100010001001110010101010111000
            111010110110001100101000010001
        """.trimIndent()
    }
}
