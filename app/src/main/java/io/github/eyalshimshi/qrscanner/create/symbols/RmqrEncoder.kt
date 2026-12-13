/*
 * Rectangular Micro QR Code (rMQR, ISO/IEC 23941) encoder, all 32 versions from R7x43 to R17x139.
 *
 * Ported from zint's backend/qr.c (zint_rmqr, rmqr_setup_grid, qr_binary, qr_binary_segs,
 * qr_add_ecc, qr_populate_grid) and backend/qr.h (https://github.com/zint/zint, BSD-3-Clause,
 * Copyright (C) 2008-2026 Robin Stuart, Copyright (C) 2006 Kentaro Fukuchi). The tables match
 * zxing-cpp 3.1.1's core/src/qrcode (https://github.com/zxing-cpp/zxing-cpp, Apache-2.0):
 * QRVersion.h and QRVersion.cpp (sizes, alignment patterns, error correction blocks),
 * QRCodecMode.cpp and QRFormatInformation.cpp; the layout matches its buildFunctionPattern and
 * QRBitMatrixParser.cpp.
 */
package io.github.eyalshimshi.qrscanner.create.symbols

import io.github.eyalshimshi.qrscanner.create.CodeMatrix
import io.github.eyalshimshi.qrscanner.create.EncodeException
import kotlin.math.abs

/**
 * Creates rMQR codes: the smallest version by area that holds the text at error correction level M,
 * raised to H when the text fits that as well. The whole text uses one mode: numeric, alphanumeric
 * or byte. Byte mode holds ASCII text as it is and any other text as UTF-8 behind ECI 000026, so
 * readers never have to guess its character set.
 */
object RmqrEncoder {

    /** Error correction levels by index; rMQR has M and H only. */
    private const val LEVELS = "MH"

    private const val ECI_UTF8 = 26

    // ISO/IEC 23941 Tables 1, 3, 6 and 8 via zint qr.h, by version - 1 (R7x43 = 0 ... R17x139 = 31);
    // the same as zxing-cpp's RMQR_SIZES, Version::rMQR and CharacterCountBits.
    private val HEIGHT = intArrayOf(
        7, 7, 7, 7, 7,
        9, 9, 9, 9, 9,
        11, 11, 11, 11, 11, 11,
        13, 13, 13, 13, 13, 13,
        15, 15, 15, 15, 15,
        17, 17, 17, 17, 17,
    )
    private val WIDTH = intArrayOf(
        43, 59, 77, 99, 139,
        43, 59, 77, 99, 139,
        27, 43, 59, 77, 99, 139,
        27, 43, 59, 77, 99, 139,
        43, 59, 77, 99, 139,
        43, 59, 77, 99, 139,
    )
    private val TOTAL_CODEWORDS = intArrayOf(
        13, 21, 32, 44, 68,
        21, 33, 49, 66, 99,
        15, 31, 47, 67, 89, 132,
        21, 41, 60, 85, 113, 166,
        51, 74, 103, 136, 199,
        61, 88, 122, 160, 232,
    )

    // By level (M, H), then version.
    private val DATA_CODEWORDS = arrayOf(
        intArrayOf(
            6, 12, 20, 28, 44,
            12, 21, 31, 42, 63,
            7, 19, 31, 43, 57, 84,
            12, 27, 38, 53, 73, 106,
            33, 48, 67, 88, 127,
            39, 56, 78, 100, 152,
        ),
        intArrayOf(
            3, 7, 10, 14, 24,
            7, 11, 17, 22, 33,
            5, 11, 15, 23, 29, 42,
            7, 13, 20, 29, 35, 54,
            15, 26, 31, 48, 69,
            21, 28, 38, 56, 76,
        ),
    )
    private val BLOCKS = arrayOf(
        intArrayOf(
            1, 1, 1, 1, 1,
            1, 1, 1, 1, 2,
            1, 1, 1, 1, 2, 2,
            1, 1, 1, 2, 2, 3,
            1, 1, 2, 2, 3,
            1, 2, 2, 3, 4,
        ),
        intArrayOf(
            1, 1, 1, 1, 2,
            1, 1, 2, 2, 3,
            1, 1, 2, 2, 2, 3,
            1, 1, 2, 2, 3, 4,
            2, 2, 3, 4, 5,
            2, 2, 3, 4, 6,
        ),
    )

    // Character count indicator bits.
    private val NUMERIC_COUNT_BITS = intArrayOf(
        4, 5, 6, 7, 7,
        5, 6, 7, 7, 8,
        4, 6, 7, 7, 8, 8,
        5, 6, 7, 7, 8, 8,
        7, 7, 8, 8, 9,
        7, 8, 8, 8, 9,
    )
    private val ALPHANUMERIC_COUNT_BITS = intArrayOf(
        3, 5, 5, 6, 6,
        5, 5, 6, 6, 7,
        4, 5, 6, 6, 7, 7,
        5, 6, 6, 7, 7, 8,
        6, 7, 7, 7, 8,
        6, 7, 7, 8, 8,
    )
    private val BYTE_COUNT_BITS = intArrayOf(
        3, 4, 5, 5, 6,
        4, 5, 5, 6, 6,
        3, 5, 5, 6, 6, 7,
        4, 5, 6, 6, 7, 7,
        6, 6, 7, 7, 7,
        6, 6, 7, 7, 8,
    )

    // ISO/IEC 23941 Annex C, by (H ? 32 : 0) + version - 1: BCH (18,6) codes XOR 0x1FAB2 next to
    // the finder pattern and XOR 0x20A7B next to the finder sub-pattern (zint qr.h
    // rmqr_format_info_left and _right; zxing-cpp MASKED_PATTERNS and MASKED_PATTERNS_SUB).
    private val FORMAT_FINDER_SIDE = intArrayOf(
        0x1FAB2, 0x1E597, 0x1DBDD, 0x1C4F8, 0x1B86C, 0x1A749, 0x19903, 0x18626,
        0x17F0E, 0x1602B, 0x15E61, 0x14144, 0x13DD0, 0x122F5, 0x11CBF, 0x1039A,
        0x0F1CA, 0x0EEEF, 0x0D0A5, 0x0CF80, 0x0B314, 0x0AC31, 0x0927B, 0x08D5E,
        0x07476, 0x06B53, 0x05519, 0x04A3C, 0x036A8, 0x0298D, 0x017C7, 0x008E2,
        0x3F367, 0x3EC42, 0x3D208, 0x3CD2D, 0x3B1B9, 0x3AE9C, 0x390D6, 0x38FF3,
        0x376DB, 0x369FE, 0x357B4, 0x34891, 0x33405, 0x32B20, 0x3156A, 0x30A4F,
        0x2F81F, 0x2E73A, 0x2D970, 0x2C655, 0x2BAC1, 0x2A5E4, 0x29BAE, 0x2848B,
        0x27DA3, 0x26286, 0x25CCC, 0x243E9, 0x23F7D, 0x22058, 0x21E12, 0x20137,
    )
    private val FORMAT_SUB_PATTERN_SIDE = intArrayOf(
        0x20A7B, 0x2155E, 0x22B14, 0x23431, 0x248A5, 0x25780, 0x269CA, 0x276EF,
        0x28FC7, 0x290E2, 0x2AEA8, 0x2B18D, 0x2CD19, 0x2D23C, 0x2EC76, 0x2F353,
        0x30103, 0x31E26, 0x3206C, 0x33F49, 0x343DD, 0x35CF8, 0x362B2, 0x37D97,
        0x384BF, 0x39B9A, 0x3A5D0, 0x3BAF5, 0x3C661, 0x3D944, 0x3E70E, 0x3F82B,
        0x003AE, 0x01C8B, 0x022C1, 0x03DE4, 0x04170, 0x05E55, 0x0601F, 0x07F3A,
        0x08612, 0x09937, 0x0A77D, 0x0B858, 0x0C4CC, 0x0DBE9, 0x0E5A3, 0x0FA86,
        0x108D6, 0x117F3, 0x129B9, 0x1369C, 0x14A08, 0x1552D, 0x16B67, 0x17442,
        0x18D6A, 0x1924F, 0x1AC05, 0x1B320, 0x1CFB4, 0x1D091, 0x1EEDB, 0x1F1FE,
    )

    /** The text in its mode; [eci] marks UTF-8 [bytes] that need ECI 000026. */
    private class Input(val mode: QrMode, val text: String, val bytes: ByteArray, val eci: Boolean) {
        val count: Int get() = if (mode == QrMode.BYTE) bytes.size else text.length
    }

    fun encode(text: String): CodeMatrix {
        val input = prepare(text)
        // Equal areas (R7x99 and R9x77) go to the later version, which holds more, as in zint.
        var best = -1
        for (version in 31 downTo 0) {
            if (fits(input, version, 0) && (best < 0 || area(version) < area(best))) best = version
        }
        if (best < 0) throw EncodeException("Too long for an rMQR Code")
        return build(input, best, if (fits(input, best, 1)) 1 else 0)
    }

    /** Encodes [text] as version [version] (1 is R7x43 ... 32 is R17x139) at error correction [level], 'M' or 'H'. */
    internal fun encodeAs(text: String, version: Int, level: Char): CodeMatrix {
        val levelIndex = levelIndex(version, level)
        val input = prepare(text)
        if (!fits(input, version - 1, levelIndex)) throw EncodeException("Too long for version $version-$level")
        return build(input, version - 1, levelIndex)
    }

    /** The data codewords, before error correction, that [encodeAs] puts in the code. */
    internal fun dataCodewords(text: String, version: Int, level: Char): IntArray {
        val levelIndex = levelIndex(version, level)
        val input = prepare(text)
        if (!fits(input, version - 1, levelIndex)) throw EncodeException("Too long for version $version-$level")
        return dataCodewords(input, version - 1, levelIndex)
    }

    private fun levelIndex(version: Int, level: Char): Int {
        val index = LEVELS.indexOf(level)
        require(version in 1..32 && index >= 0) { "No version $version-$level" }
        return index
    }

    private fun prepare(text: String): Input {
        if (text.isEmpty()) throw EncodeException("Nothing to encode")
        val mode = QrFamily.modeOf(text)
        return when {
            mode != QrMode.BYTE -> Input(mode, text, ByteArray(0), false)
            text.all { it.code < 0x80 } -> Input(mode, text, text.toByteArray(Charsets.US_ASCII), false)
            Charsets.UTF_8.newEncoder().canEncode(text) -> Input(mode, text, text.toByteArray(Charsets.UTF_8), true)
            else -> throw EncodeException("The text has broken UTF-16 surrogates")
        }
    }

    private fun area(version: Int): Int = WIDTH[version] * HEIGHT[version]

    private fun countBits(mode: QrMode, version: Int): Int {
        val bits = when (mode) {
            QrMode.NUMERIC -> NUMERIC_COUNT_BITS
            QrMode.ALPHANUMERIC -> ALPHANUMERIC_COUNT_BITS
            QrMode.BYTE -> BYTE_COUNT_BITS
        }
        return bits[version]
    }

    /** Whether [input] fits version index [version] at [level]: 3-bit mode indicators, and ECI 000026 in 8 bits. */
    private fun fits(input: Input, version: Int, level: Int): Boolean {
        val countBits = countBits(input.mode, version)
        val bits = (if (input.eci) 3 + 8 else 0) + 3 + countBits + QrFamily.dataBits(input.mode, input.count)
        return input.count < (1 shl countBits) && bits <= 8 * DATA_CODEWORDS[level][version]
    }

    /** The data bit stream, terminated and padded to whole codewords (zint qr_binary, qr_binary_segs). */
    private fun dataCodewords(input: Input, version: Int, level: Int): IntArray {
        val capacity = DATA_CODEWORDS[level][version]
        val bits = QrBits()
        // Mode indicators (zxing-cpp CodecModeForBits): numeric 1, alphanumeric 2, byte 3, ECI 7.
        if (input.eci) {
            bits.append(7, 3)
            bits.append(ECI_UTF8, 8)
        }
        val indicator = when (input.mode) {
            QrMode.NUMERIC -> 1
            QrMode.ALPHANUMERIC -> 2
            QrMode.BYTE -> 3
        }
        bits.append(indicator, 3)
        bits.append(input.count, countBits(input.mode, version))
        QrFamily.appendData(bits, input.mode, input.text, input.bytes)
        // A 3-bit terminator (shorter only when the code is full), zeros to the codeword's end, then
        // the pad codewords 11101100 and 00010001 in turn.
        bits.append(0, minOf(3, 8 * capacity - bits.size))
        bits.append(0, (8 - bits.size % 8) % 8)
        val used = bits.size / 8
        return IntArray(capacity) { if (it < used) bits.read(8 * it, 8) else if ((it - used) % 2 == 0) 0xEC else 0x11 }
    }

    /**
     * Splits [data] into blocks, the shorter ones first, adds each block's error correction and
     * interleaves them: first the data codewords, then the error correction codewords (zint qr_add_ecc).
     */
    private fun interleave(data: IntArray, version: Int, level: Int): IntArray {
        val blocks = BLOCKS[level][version]
        val ecPerBlock = (TOTAL_CODEWORDS[version] - data.size) / blocks
        val shortLength = data.size / blocks
        val shortBlocks = blocks - data.size % blocks
        val dataBlocks = ArrayList<IntArray>()
        val ecBlocks = ArrayList<IntArray>()
        var start = 0
        for (i in 0 until blocks) {
            val length = if (i < shortBlocks) shortLength else shortLength + 1
            val block = data.copyOfRange(start, start + length)
            start += length
            dataBlocks.add(block)
            ecBlocks.add(QrFamily.errorCorrection(block, ecPerBlock))
        }
        val result = IntArray(TOTAL_CODEWORDS[version])
        var n = 0
        for (j in 0..shortLength) {
            for (block in dataBlocks) if (j < block.size) result[n++] = block[j]
        }
        for (j in 0 until ecPerBlock) {
            for (ec in ecBlocks) result[n++] = ec[j]
        }
        check(n == result.size) { "Interleaved $n codewords, not ${result.size}" }
        return result
    }

    private fun build(input: Input, version: Int, level: Int): CodeMatrix {
        val bits = QrBits()
        for (codeword in interleave(dataCodewords(input, version, level), version, level)) bits.append(codeword, 8)

        val width = WIDTH[version]
        val height = HEIGHT[version]
        val function = BooleanArray(width * height)
        val dark = BooleanArray(width * height)
        fun put(x: Int, y: Int, isDark: Boolean) {
            function[y * width + x] = true
            dark[y * width + x] = isDark
        }
        // zint rmqr_setup_grid, in its order, as later patterns overwrite earlier ones.
        // Timing patterns around all four edges.
        for (x in 0 until width) {
            put(x, 0, x % 2 == 0)
            put(x, height - 1, x % 2 == 0)
        }
        for (y in 0 until height) {
            put(0, y, y % 2 == 0)
            put(width - 1, y, y % 2 == 0)
        }
        // Finder pattern at the top left, finder sub-pattern at the bottom right.
        for (y in 0 until 7) {
            for (x in 0 until 7) put(x, y, maxOf(abs(x - 3), abs(y - 3)) != 2)
        }
        for (y in 0 until 5) {
            for (x in 0 until 5) put(width - 5 + x, height - 5 + y, maxOf(abs(x - 2), abs(y - 2)) != 1)
        }
        // Corner finder patterns at the bottom left and the top right.
        put(0, height - 2, true)
        put(1, height - 2, false)
        put(1, height - 1, true)
        put(width - 2, 0, true)
        put(width - 2, 1, false)
        put(width - 1, 1, true)
        // The finder pattern's separator; in R9 codes it hides the bottom left corner pattern's top.
        for (y in 0 until 7) put(7, y, false)
        if (height > 7) {
            for (x in 0 until 8) put(x, 7, false)
        }
        // Alignment patterns at the top and bottom of each vertical timing pattern (ISO/IEC 23941 Table D.1).
        for (x in alignmentColumns(width)) {
            for (y in 0 until height) put(x, y, y % 2 == 0)
            for (y in intArrayOf(1, 2, height - 3, height - 2)) {
                put(x - 1, y, true)
                put(x + 1, y, true)
            }
        }
        // Format information areas, filled in below.
        for (y in 1..5) {
            for (x in 8..10) function[y * width + x] = true
        }
        for (y in 1..3) function[y * width + 11] = true
        for (y in height - 6..height - 2) {
            for (x in width - 8..width - 6) function[y * width + x] = true
        }
        for (x in width - 5..width - 3) function[(height - 6) * width + x] = true

        QrFamily.place(width, height, function, dark, bits, width - 2)
        // rMQR's only data mask (ISO/IEC 23941 7.8.2); x is the column, y the row.
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (!function[y * width + x] && (y / 2 + x / 3) % 2 == 0) dark[y * width + x] = !dark[y * width + x]
            }
        }

        val finderSide = FORMAT_FINDER_SIDE[32 * level + version]
        val subPatternSide = FORMAT_SUB_PATTERN_SIDE[32 * level + version]
        for (i in 0 until 5) {
            for (j in 0 until 3) {
                dark[(1 + i) * width + 8 + j] = ((finderSide shr (5 * j + i)) and 1) == 1
                dark[(height - 6 + i) * width + width - 8 + j] = ((subPatternSide shr (5 * j + i)) and 1) == 1
            }
        }
        for (k in 0 until 3) {
            dark[(1 + k) * width + 11] = ((finderSide shr (15 + k)) and 1) == 1
            dark[(height - 6) * width + width - 5 + k] = ((subPatternSide shr (15 + k)) and 1) == 1
        }
        return CodeMatrix(width, height, dark)
    }

    /** ISO/IEC 23941 Table D.1: the alignment patterns' centre columns (zint rmqr_table_d1, zxing-cpp Version::rMQR). */
    private fun alignmentColumns(width: Int): IntArray = when (width) {
        43 -> intArrayOf(21)
        59 -> intArrayOf(19, 39)
        77 -> intArrayOf(25, 51)
        99 -> intArrayOf(23, 49, 75)
        139 -> intArrayOf(27, 55, 83, 111)
        else -> IntArray(0)
    }
}
