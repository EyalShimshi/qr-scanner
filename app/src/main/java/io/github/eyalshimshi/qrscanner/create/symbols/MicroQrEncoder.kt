/*
 * Micro QR Code encoder (ISO/IEC 18004), versions M1 to M4.
 *
 * Ported from zint's backend/qr.c (zint_microqr, microqr_end, microqr_setup_grid,
 * microqr_populate_grid, microqr_evaluate, microqr_apply_bitmask) and backend/qr.h
 * (https://github.com/zint/zint, BSD-3-Clause, Copyright (C) 2008-2026 Robin Stuart,
 * Copyright (C) 2006 Kentaro Fukuchi). The tables match zxing-cpp 3.1.1's core/src/qrcode
 * (https://github.com/zxing-cpp/zxing-cpp, Apache-2.0): QRVersion.cpp, QRCodecMode.cpp,
 * QRFormatInformation.cpp and QRDataMask.h; the layout matches how its QRBitMatrixParser.cpp
 * reads it.
 */
package io.github.eyalshimshi.qrscanner.create.symbols

import io.github.eyalshimshi.qrscanner.create.CodeMatrix
import io.github.eyalshimshi.qrscanner.create.EncodeException
import kotlin.math.abs

/**
 * Creates Micro QR Codes: the smallest version (M1 to M4) that holds the text, at the highest error
 * correction level that fits in it, with the best of the four masks. The whole text uses one mode:
 * numeric, alphanumeric or byte. Micro QR has no ECI, so byte mode holds ISO-8859-1 text only.
 */
object MicroQrEncoder {

    /** Error correction levels by index. M1 only detects errors; it counts as L. */
    private const val LEVELS = "LMQ"

    // zint qr.h microqr_data, by level (L, M, Q) and version (M1 to M4); 0 where the level doesn't
    // exist. M1 and M3 end their data with a 4-bit codeword, which DATA_CODEWORDS counts as one.
    private val DATA_BITS = arrayOf(intArrayOf(20, 40, 84, 128), intArrayOf(0, 32, 68, 112), intArrayOf(0, 0, 0, 80))
    private val DATA_CODEWORDS = arrayOf(intArrayOf(3, 5, 11, 16), intArrayOf(0, 4, 9, 14), intArrayOf(0, 0, 0, 10))
    private val EC_CODEWORDS = arrayOf(intArrayOf(2, 5, 6, 8), intArrayOf(0, 6, 8, 10), intArrayOf(0, 0, 0, 14))

    // Character count indicator bits by version (M1 to M4); 0 where the version lacks the mode
    // (zint qr_cci_bits, zxing-cpp CharacterCountBits).
    private val NUMERIC_COUNT_BITS = intArrayOf(3, 4, 5, 6)
    private val ALPHANUMERIC_COUNT_BITS = intArrayOf(0, 3, 4, 5)
    private val BYTE_COUNT_BITS = intArrayOf(0, 0, 4, 5)

    // Format information by symbol number * 4 + mask: a BCH (15,5) code XOR 0x4445 (zint qr.h
    // qr_annex_c1; the same as zxing-cpp's MODEL2_MASKED_PATTERNS ^ 0x5412 ^ FORMAT_INFO_MASK_MICRO).
    private val FORMAT_INFO = intArrayOf(
        0x4445, 0x4172, 0x4E2B, 0x4B1C, 0x55AE, 0x5099, 0x5FC0, 0x5AF7,
        0x6793, 0x62A4, 0x6DFD, 0x68CA, 0x7678, 0x734F, 0x7C16, 0x7921,
        0x06DE, 0x03E9, 0x0CB0, 0x0987, 0x1735, 0x1202, 0x1D5B, 0x186C,
        0x2508, 0x203F, 0x2F66, 0x2A51, 0x34E3, 0x31D4, 0x3E8D, 0x3BBA,
    )

    fun encode(text: String): CodeMatrix {
        val bytes = latin1(text)
        val mode = QrFamily.modeOf(text)
        for (version in 1..4) {
            for (level in LEVELS.length - 1 downTo 0) {
                if (fits(mode, text.length, version, level)) return build(mode, text, bytes, version, level, -1)
            }
        }
        throw EncodeException("Too long for a Micro QR Code")
    }

    /**
     * Encodes [text] as version M[version] at error correction [level] ('L', 'M' or 'Q'; M1 takes
     * 'L'), with data [mask] 0 to 3, or the best mask for -1.
     */
    internal fun encodeAs(text: String, version: Int, level: Char, mask: Int = -1): CodeMatrix {
        val levelIndex = LEVELS.indexOf(level)
        require(version in 1..4 && levelIndex >= 0 && DATA_BITS[levelIndex][version - 1] > 0) { "No version M$version-$level" }
        require(mask in -1..3) { "No mask $mask" }
        val bytes = latin1(text)
        val mode = QrFamily.modeOf(text)
        if (!fits(mode, text.length, version, levelIndex)) throw EncodeException("Too long for version M$version-$level")
        return build(mode, text, bytes, version, levelIndex, mask)
    }

    /** [text] in ISO-8859-1, the only character set Micro QR's byte mode can hold. */
    private fun latin1(text: String): ByteArray {
        if (text.isEmpty()) throw EncodeException("Nothing to encode")
        if (text.any { it.code > 0xFF }) throw EncodeException("Micro QR Code holds only ISO-8859-1 text")
        return text.toByteArray(Charsets.ISO_8859_1)
    }

    private fun countBits(mode: QrMode, version: Int): Int {
        val bits = when (mode) {
            QrMode.NUMERIC -> NUMERIC_COUNT_BITS
            QrMode.ALPHANUMERIC -> ALPHANUMERIC_COUNT_BITS
            QrMode.BYTE -> BYTE_COUNT_BITS
        }
        return bits[version - 1]
    }

    /** Whether [count] characters fit version M[version] at [level]; M1 has no mode indicator, M2 to M4 one of 1 to 3 bits. */
    private fun fits(mode: QrMode, count: Int, version: Int, level: Int): Boolean {
        val countBits = countBits(mode, version)
        val capacity = DATA_BITS[level][version - 1]
        return countBits > 0 && capacity > 0 && count < (1 shl countBits) &&
            version - 1 + countBits + QrFamily.dataBits(mode, count) <= capacity
    }

    private fun build(mode: QrMode, text: String, bytes: ByteArray, version: Int, level: Int, mask: Int): CodeMatrix {
        val bits = QrBits()
        // Mode indicators (zxing-cpp CodecModeForBits): numeric 0, alphanumeric 1, byte 2.
        val indicator = when (mode) {
            QrMode.NUMERIC -> 0
            QrMode.ALPHANUMERIC -> 1
            QrMode.BYTE -> 2
        }
        if (version > 1) bits.append(indicator, version - 1)
        bits.append(text.length, countBits(mode, version))
        QrFamily.appendData(bits, mode, text, bytes)
        addPaddingAndErrorCorrection(bits, version, level)

        val size = 2 * version + 9
        val function = BooleanArray(size * size)
        val dark = BooleanArray(size * size)
        // Finder pattern, its separator and the format information area fill the top left 9 x 9 modules.
        for (y in 0 until 9) {
            for (x in 0 until 9) {
                function[y * size + x] = true
                dark[y * size + x] = x < 7 && y < 7 && maxOf(abs(x - 3), abs(y - 3)) != 2
            }
        }
        // Timing patterns along the top and left edges.
        for (i in 8 until size) {
            function[i] = true
            dark[i] = i % 2 == 0
            function[i * size] = true
            dark[i * size] = i % 2 == 0
        }
        QrFamily.place(size, size, function, dark, bits, size - 1)

        val chosen = if (mask >= 0) mask else (0..3).maxBy { score(size, function, dark, it) }
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (!function[y * size + x] && masks(chosen, x, y)) dark[y * size + x] = !dark[y * size + x]
            }
        }

        // Symbol numbers: M1 0, M2-L 1, M2-M 2, M3-L 3, M3-M 4, M4-L 5, M4-M 6, M4-Q 7.
        val symbolNumber = if (version == 1) 0 else 2 * version - 3 + level
        val format = FORMAT_INFO[4 * symbolNumber + chosen]
        for (x in 1..8) dark[8 * size + x] = ((format shr (15 - x)) and 1) == 1
        for (y in 1..7) dark[y * size + 8] = ((format shr (y - 1)) and 1) == 1
        return CodeMatrix(size, size, dark)
    }

    /**
     * Adds the terminator, the padding and the error correction codewords (zint microqr_end). M1 and
     * M3 end their data with a 4-bit codeword, which takes the high nibble for error correction.
     */
    private fun addPaddingAndErrorCorrection(bits: QrBits, version: Int, level: Int) {
        val totalBits = DATA_BITS[level][version - 1]
        val lastBits = if (version == 1 || version == 3) 4 else 8
        val terminator = 2 * version + 1
        var left = totalBits - bits.size
        if (left <= terminator) {
            bits.append(0, left)
            left = 0
        } else {
            bits.append(0, terminator)
            left -= terminator
        }
        if (lastBits == 4 && left <= 4) {
            bits.append(0, left)
            left = 0
        }
        if (left > 0) {
            val toByte = (8 - bits.size % 8) % 8
            bits.append(0, toByte)
            left -= toByte
            if (lastBits == 4) left -= 4
            for (i in 0 until left / 8) bits.append(if (i % 2 == 0) 0xEC else 0x11, 8)
            if (lastBits == 4) bits.append(0, 4)
        }
        check(bits.size == totalBits) { "Padded to ${bits.size} bits, not $totalBits" }

        val count = DATA_CODEWORDS[level][version - 1]
        val data = IntArray(count) { if (it == count - 1 && lastBits == 4) bits.read(8 * it, 4) shl 4 else bits.read(8 * it, 8) }
        for (codeword in QrFamily.errorCorrection(data, EC_CODEWORDS[level][version - 1])) bits.append(codeword, 8)
    }

    /**
     * ISO/IEC 18004 7.8.3.2: dark modules along the right and bottom edges, the lower count weighing
     * 16 times the higher (zint microqr_evaluate). The highest score wins; the first mask on a tie.
     */
    private fun score(size: Int, function: BooleanArray, dark: BooleanArray, mask: Int): Int {
        fun isDark(x: Int, y: Int): Boolean = dark[y * size + x] != (!function[y * size + x] && masks(mask, x, y))
        var right = 0
        var bottom = 0
        for (i in 1 until size) {
            if (isDark(size - 1, i)) right++
            if (isDark(i, size - 1)) bottom++
        }
        return if (right <= bottom) 16 * right + bottom else 16 * bottom + right
    }

    /** Micro QR masks 0 to 3 are QR Code's masks 1, 4, 6 and 7 (zxing-cpp QRDataMask.h); x is the column, y the row. */
    private fun masks(mask: Int, x: Int, y: Int): Boolean = when (mask) {
        0 -> y % 2 == 0
        1 -> (y / 2 + x / 3) % 2 == 0
        2 -> (x * y) % 6 < 3
        else -> (x + y + (x * y) % 3) % 2 == 0
    }
}
