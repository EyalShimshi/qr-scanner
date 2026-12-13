package io.github.eyalshimshi.qrscanner.create.symbols

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelepenEncoderTest {

    @Test
    fun everyCharacterIs16ModulesAndEndsWithASpace() {
        for (code in 0..127) {
            assertEquals("width of $code", 16, TelepenEncoder.widthOf(code))
            assertEquals("elements of $code", 0, TelepenEncoder.elementsOf(code) % 2)
        }
    }

    @Test
    fun startTextCheckAndStop() {
        // Start, 3 characters, check, stop: 6 × 16 modules, starting with a bar and ending with a space.
        val matrix = TelepenEncoder.encode("ABC")
        assertEquals(96, matrix.width)
        assertEquals(1, matrix.height)
        assertTrue(matrix[0, 0])
        assertFalse(matrix[95, 0])
        // The start character "_" is 111111111133: five narrow bars, then a wide bar and a wide space.
        val start = (0 until 16).map { if (matrix[it, 0]) '1' else '0' }.joinToString("")
        assertEquals("1010101010111000", start)
    }

    @Test(expected = io.github.eyalshimshi.qrscanner.create.EncodeException::class)
    fun nonAsciiIsRefused() {
        TelepenEncoder.encode("שלום")
    }
}
