/*
 * MicroPDF417 (ISO/IEC 24728) encoder, all 34 symbol variants with 1 to 4 data columns.
 *
 * The variants (columns, rows, error correction codewords and first Row Address Patterns) and the Row
 * Address Patterns come from zint's backend/pdf417_tabs.h (zint_pdf_MicroVariants, zint_pdf_RAPTable,
 * zint_pdf_rap_side, zint_pdf_rap_centre), and the row layout follows zint_micropdf_expand in
 * backend/pdf417.c (https://github.com/zint/zint, BSD-3-Clause, Copyright (C) 2008-2026 Robin Stuart).
 * They match zxing-cpp 3.1.1's core/src/pdf417/MicroPDFReader.cpp (SYMBOLS, LRRAPs, CRAPs;
 * https://github.com/zxing-cpp/zxing-cpp, Apache-2.0), the reader that scans these codes, and the
 * Text Compaction tables are those of its PDFDecoder.cpp (MIXED_CHARS, PUNCT_CHARS). The codeword bar
 * patterns come from ZXing's PDF417Common.SYMBOL_TABLE (https://github.com/zxing/zxing, Apache-2.0),
 * sorted into clusters by their bar widths. The Reed-Solomon generator polynomial, built from powers
 * of 3, has the coefficients of ISO/IEC 24728 Annex F (zint_pdf_Microcoeffs).
 */
package io.github.eyalshimshi.qrscanner.create.symbols

import com.google.zxing.pdf417.PDF417Common
import io.github.eyalshimshi.qrscanner.create.CodeMatrix
import io.github.eyalshimshi.qrscanner.create.EncodeException
import java.math.BigInteger

/**
 * Creates MicroPDF417 codes: the variant with the fewest modules that holds the text. ASCII text is
 * encoded as it is, other ISO-8859-1 text behind ECI 000003 and any other text as UTF-8 behind
 * ECI 000026, so readers never have to guess the character set. Text Compaction takes printable
 * ASCII, Numeric Compaction long runs of digits and Byte Compaction the rest. Rows are two modules
 * high; there is no quiet zone.
 */
object MicroPdf417Encoder {

    private const val TEXT_LATCH = 900
    private const val BYTE_LATCH = 901
    private const val NUMERIC_LATCH = 902
    private const val BYTE_LATCH_6 = 924
    private const val ECI = 927
    private const val PAD = 900

    private const val ECI_LATIN_1 = 3
    private const val ECI_UTF8 = 26

    /** No longer input fits: Numeric Compaction puts 44 digits in 15 codewords, and a code holds 126. */
    private const val MAX_BYTES = 366

    // Text Compaction sub-modes, as bits: a character can be in several.
    private const val ALPHA = 1
    private const val LOWER = 2
    private const val MIXED = 4
    private const val PUNCT = 8

    // The characters of values 0... in the Mixed and Punctuation sub-modes, as zxing-cpp decodes them.
    // Space is 26 in Alpha, Lower and Mixed.
    private const val MIXED_CHARS = "0123456789&\r\t,:#-.\$/+%*=^"
    private const val PUNCT_CHARS = ";<>@[\\]_`~!\r\t,:\n-.\$/\"|*()?{}'"

    /** For each ASCII character, the sub-modes that hold it (0: none). */
    private val TEXT_TABLES = IntArray(128)
    private val MIXED_VALUES = IntArray(128)
    private val PUNCT_VALUES = IntArray(128)

    init {
        for (c in 'A'.code..'Z'.code) TEXT_TABLES[c] = ALPHA
        for (c in 'a'.code..'z'.code) TEXT_TABLES[c] = LOWER
        TEXT_TABLES[' '.code] = ALPHA or LOWER or MIXED
        MIXED_CHARS.forEachIndexed { value, ch ->
            TEXT_TABLES[ch.code] = TEXT_TABLES[ch.code] or MIXED
            MIXED_VALUES[ch.code] = value
        }
        PUNCT_CHARS.forEachIndexed { value, ch ->
            TEXT_TABLES[ch.code] = TEXT_TABLES[ch.code] or PUNCT
            PUNCT_VALUES[ch.code] = value
        }
    }

    // ISO/IEC 24728 Tables 1, 10, 11 and 12 via zint, by variant - 1: data columns, rows, error
    // correction codewords, and the Row Address Patterns (1 to 52) of the first row: left, centre
    // (0: none, for 1 and 2 columns) and right.
    private val VARIANTS = arrayOf(
        intArrayOf(1, 11, 7, 1, 0, 9), // 1
        intArrayOf(1, 14, 7, 8, 0, 8), // 2
        intArrayOf(1, 17, 7, 36, 0, 36), // 3
        intArrayOf(1, 20, 8, 19, 0, 19), // 4
        intArrayOf(1, 24, 8, 9, 0, 17), // 5
        intArrayOf(1, 28, 8, 25, 0, 33), // 6
        intArrayOf(2, 8, 8, 1, 0, 1), // 7
        intArrayOf(2, 11, 9, 1, 0, 9), // 8
        intArrayOf(2, 14, 9, 8, 0, 8), // 9
        intArrayOf(2, 17, 10, 36, 0, 36), // 10
        intArrayOf(2, 20, 11, 19, 0, 19), // 11
        intArrayOf(2, 23, 13, 9, 0, 17), // 12
        intArrayOf(2, 26, 15, 27, 0, 35), // 13
        intArrayOf(3, 6, 12, 1, 1, 1), // 14
        intArrayOf(3, 8, 14, 7, 7, 7), // 15
        intArrayOf(3, 10, 16, 15, 15, 15), // 16
        intArrayOf(3, 12, 18, 25, 25, 25), // 17
        intArrayOf(3, 15, 21, 37, 37, 37), // 18
        intArrayOf(3, 20, 26, 1, 17, 33), // 19
        intArrayOf(3, 26, 32, 1, 9, 17), // 20
        intArrayOf(3, 32, 38, 21, 29, 37), // 21
        intArrayOf(3, 38, 44, 15, 31, 47), // 22
        intArrayOf(3, 44, 50, 1, 25, 49), // 23
        intArrayOf(4, 4, 8, 47, 19, 43), // 24
        intArrayOf(4, 6, 12, 1, 1, 1), // 25
        intArrayOf(4, 8, 14, 7, 7, 7), // 26
        intArrayOf(4, 10, 16, 15, 15, 15), // 27
        intArrayOf(4, 12, 18, 25, 25, 25), // 28
        intArrayOf(4, 15, 21, 37, 37, 37), // 29
        intArrayOf(4, 20, 26, 1, 17, 33), // 30
        intArrayOf(4, 26, 32, 1, 9, 17), // 31
        intArrayOf(4, 32, 38, 21, 29, 37), // 32
        intArrayOf(4, 38, 44, 15, 31, 47), // 33
        intArrayOf(4, 44, 50, 1, 25, 49), // 34
    )

    // Row Address Patterns 1 to 52, 10 modules each with the first in bit 9 (zint_pdf_rap_side and
    // zint_pdf_rap_centre): left and right, and centre.
    private val RAP_SIDE = intArrayOf(
        0x322, 0x3A2, 0x3B2, 0x332, 0x372, 0x37A, 0x33A, 0x3BA, 0x39A, 0x3DA,
        0x3CA, 0x38A, 0x30A, 0x31A, 0x312, 0x392, 0x3D2, 0x3D6, 0x3D4, 0x394,
        0x3B4, 0x3A4, 0x3A6, 0x3AE, 0x3AC, 0x3A8, 0x328, 0x32C, 0x32E, 0x326,
        0x336, 0x3B6, 0x396, 0x316, 0x314, 0x334, 0x374, 0x364, 0x366, 0x36E,
        0x36C, 0x368, 0x348, 0x358, 0x35C, 0x35E, 0x34E, 0x34C, 0x344, 0x346,
        0x342, 0x362,
    )
    private val RAP_CENTRE = intArrayOf(
        0x2CE, 0x24E, 0x26E, 0x22E, 0x226, 0x236, 0x216, 0x212, 0x21A, 0x23A,
        0x232, 0x222, 0x262, 0x272, 0x27A, 0x2FA, 0x2F2, 0x2F6, 0x276, 0x274,
        0x264, 0x266, 0x246, 0x242, 0x2C2, 0x2E2, 0x2E6, 0x2E4, 0x2EC, 0x26C,
        0x22C, 0x228, 0x268, 0x2E8, 0x2C8, 0x2CC, 0x2C4, 0x2C6, 0x286, 0x28E,
        0x28C, 0x29C, 0x298, 0x2B8, 0x2B0, 0x290, 0x2D0, 0x250, 0x258, 0x25C,
        0x2DC, 0x2DE,
    )

    private val NINE_HUNDRED: BigInteger = BigInteger.valueOf(900)

    /** The bar pattern of each codeword (17 modules, the first in bit 16) in clusters 0, 3 and 6. */
    private val codewordPatterns: Array<IntArray> by lazy { buildCodewordPatterns() }

    /** The smallest MicroPDF417 code of [text]; throws [EncodeException] for empty text or more than 126 data codewords. */
    fun encode(text: String): CodeMatrix {
        val data = dataCodewords(text)
        val variant = variantFor(data.size)
        if (variant == 0) {
            throw EncodeException("Too long for MicroPDF417: this text needs ${data.size} codewords, and a code holds at most 126")
        }
        return symbol(data, variant)
    }

    /** Encodes [text] as [variant], 1 (1 column × 11 rows) to 34 (4 columns × 44 rows) as in ISO/IEC 24728 Table 1. */
    internal fun encodeAs(text: String, variant: Int): CodeMatrix {
        require(variant in 1..VARIANTS.size) { "No MicroPDF417 variant $variant" }
        return symbol(dataCodewords(text), variant)
    }

    /**
     * The variant with the fewest modules that holds [count] data codewords, or 0 when none does.
     * The 4-row variant is left out: zxing-cpp finds a symbol that short only when it tries harder.
     */
    internal fun variantFor(count: Int): Int {
        var best = 0
        for (variant in 1..VARIANTS.size) {
            if (VARIANTS[variant - 1][1] < MIN_ROWS) continue
            if (capacityOf(variant) >= count && (best == 0 || areaOf(variant) < areaOf(best))) best = variant
        }
        return best
    }

    private const val MIN_ROWS = 6

    private fun capacityOf(variant: Int): Int {
        val spec = VARIANTS[variant - 1]
        return spec[0] * spec[1] - spec[2]
    }

    private fun areaOf(variant: Int): Int {
        val spec = VARIANTS[variant - 1]
        return widthOf(spec[0]) * spec[1]
    }

    /** Left RAP, the columns, the centre RAP before the last two of 3 or 4 columns, right RAP and stop. */
    private fun widthOf(columns: Int): Int = 21 + 17 * columns + (if (columns >= 3) 10 else 0)

    /** The data codewords of [text], before padding. */
    internal fun dataCodewords(text: String): IntArray {
        if (text.isEmpty()) throw EncodeException("Nothing to encode")
        val eci = when {
            text.all { it.code < 0x80 } -> 0
            text.all { it.code < 0x100 } -> ECI_LATIN_1
            Charsets.UTF_8.newEncoder().canEncode(text) -> ECI_UTF8
            else -> throw EncodeException("The text has broken UTF-16 surrogates")
        }
        val charset = when (eci) {
            0 -> Charsets.US_ASCII
            ECI_LATIN_1 -> Charsets.ISO_8859_1
            else -> Charsets.UTF_8
        }
        val bytes = text.toByteArray(charset)
        if (bytes.size > MAX_BYTES) throw EncodeException("Too long for MicroPDF417")
        val input = IntArray(bytes.size) { bytes[it].toInt() and 0xFF }

        val out = ArrayList<Int>()
        if (eci != 0) {
            out.add(ECI)
            out.add(eci)
        }
        // Every part starts with its mode latch: MicroPDF417 starts in Byte Compaction, PDF417 in Text.
        var start = 0
        while (start < input.size) {
            val digits = digitRun(input, start)
            if (digits >= 13 || (digits > 0 && start + digits == input.size)) {
                encodeNumeric(input, start, start + digits, out)
                start += digits
                continue
            }
            val end = start + textRun(input, start)
            if (end - start >= 5 || (end > start && (end == input.size || isDigit(input[end])))) {
                out.add(TEXT_LATCH)
                encodeText(input, start, end, out)
                start = end
                continue
            }
            val length = byteRun(input, start)
            encodeBytes(input, start, start + length, out)
            start += length
        }
        return out.toIntArray()
    }

    private fun isDigit(c: Int): Boolean = c in 0x30..0x39

    private fun isText(c: Int): Boolean = c < 128 && TEXT_TABLES[c] != 0

    private fun digitRun(input: IntArray, start: Int): Int {
        var end = start
        while (end < input.size && isDigit(input[end])) end++
        return end - start
    }

    /** The run at [start] for Text Compaction: text characters, with digit runs too short for Numeric Compaction. */
    private fun textRun(input: IntArray, start: Int): Int {
        var end = start
        while (end < input.size) {
            val c = input[end]
            if (isDigit(c)) {
                val digits = digitRun(input, end)
                if (digits >= 13) break
                // Digits that end the text: Numeric Compaction is shorter for 8 and 10 to 12 of them.
                if (end > start && end + digits == input.size && 2 + 2 * numericCodewords(digits) < digits + 1) break
                end += digits
            } else if (isText(c)) {
                end++
            } else {
                break
            }
        }
        return end - start
    }

    /** The run at [start] for Byte Compaction: up to the next 5 characters for Text or 13 digits for Numeric Compaction. */
    private fun byteRun(input: IntArray, start: Int): Int {
        var end = start
        while (end < input.size) {
            if (digitRun(input, end) >= 13) break
            val text = textRun(input, end)
            if (text >= 5) break
            end += if (text > 0) text else 1
        }
        return end - start
    }

    /** Text Compaction of [input] from [start] to [end], starting in the Alpha sub-mode as after a latch. */
    private fun encodeText(input: IntArray, start: Int, end: Int, out: MutableList<Int>) {
        val values = ArrayList<Int>()
        var mode = ALPHA
        for (i in start until end) {
            val c = input[i]
            val tables = TEXT_TABLES[c]
            if ((tables and mode) != 0) {
                values.add(textValue(c, mode))
                continue
            }
            val next = if (i + 1 < end) TEXT_TABLES[input[i + 1]] else 0
            if (mode == LOWER && tables == ALPHA && next != ALPHA) {
                // AS: one capital letter in lower case text.
                values.add(27)
                values.add(textValue(c, ALPHA))
            } else if ((tables and PUNCT) != 0 && (next and PUNCT) == 0 && ((next and mode) != 0 || (tables and next) == 0)) {
                // PS: one punctuation mark.
                values.add(29)
                values.add(textValue(c, PUNCT))
            } else {
                // Latch to the first sub-mode (Alpha, Lower, Mixed, Punctuation) that also holds the next character, if any.
                val shared = tables and next
                val choice = if (shared != 0) shared else tables
                val target = choice and -choice
                values.addAll(latch(mode, target))
                mode = target
                values.add(textValue(c, mode))
            }
        }
        // Two values per codeword; a final 29 pads (PS, or AL in Punctuation), and readers ignore it.
        if (values.size % 2 != 0) values.add(29)
        for (i in values.indices step 2) out.add(30 * values[i] + values[i + 1])
    }

    private fun textValue(c: Int, table: Int): Int = when {
        c == ' '.code && table != PUNCT -> 26
        table == ALPHA -> c - 'A'.code
        table == LOWER -> c - 'a'.code
        table == MIXED -> MIXED_VALUES[c]
        else -> PUNCT_VALUES[c]
    }

    /** The sub-mode latches from [from] to [to]: LL 27, ML 28, AL 28 (from Mixed) or 29 (from Punctuation), PL 25. */
    private fun latch(from: Int, to: Int): List<Int> = when (from) {
        ALPHA -> when (to) {
            LOWER -> listOf(27)
            MIXED -> listOf(28)
            else -> listOf(28, 25)
        }
        LOWER -> when (to) {
            ALPHA -> listOf(28, 28)
            MIXED -> listOf(28)
            else -> listOf(28, 25)
        }
        MIXED -> when (to) {
            ALPHA -> listOf(28)
            LOWER -> listOf(27)
            else -> listOf(25)
        }
        else -> when (to) {
            ALPHA -> listOf(29)
            LOWER -> listOf(29, 27)
            else -> listOf(29, 28)
        }
    }

    /** Byte Compaction: 924 when the length is a multiple of 6, else 901; 6 bytes per 5 codewords, then one per byte. */
    private fun encodeBytes(input: IntArray, start: Int, end: Int, out: MutableList<Int>) {
        out.add(if ((end - start) % 6 == 0) BYTE_LATCH_6 else BYTE_LATCH)
        var i = start
        while (end - i >= 6) {
            var value = 0L
            for (j in i until i + 6) value = (value shl 8) or input[j].toLong()
            val group = IntArray(5)
            for (k in 4 downTo 0) {
                group[k] = (value % 900).toInt()
                value /= 900
            }
            for (codeword in group) out.add(codeword)
            i += 6
        }
        for (j in i until end) out.add(input[j])
    }

    /** Numeric Compaction: up to 44 digits at a time, behind a 1, in base 900. */
    private fun encodeNumeric(input: IntArray, start: Int, end: Int, out: MutableList<Int>) {
        out.add(NUMERIC_LATCH)
        var i = start
        while (i < end) {
            val count = minOf(44, end - i)
            val digits = StringBuilder("1")
            for (j in i until i + count) digits.append(input[j] - '0'.code)
            var value = BigInteger(digits.toString())
            val group = ArrayList<Int>()
            while (value.signum() > 0) {
                val quotientAndRemainder = value.divideAndRemainder(NINE_HUNDRED)
                group.add(quotientAndRemainder[1].toInt())
                value = quotientAndRemainder[0]
            }
            for (k in group.indices.reversed()) out.add(group[k])
            i += count
        }
    }

    /** The number of codewords Numeric Compaction makes of [digits] digits (up to 44). */
    private fun numericCodewords(digits: Int): Int {
        var value = BigInteger.TEN.pow(digits)
        var count = 0
        while (value.signum() > 0) {
            value = value.divide(NINE_HUNDRED)
            count++
        }
        return count
    }

    /** The [count] error correction codewords of [data]: Reed-Solomon over GF(929) with roots 3^1 ... 3^count. */
    internal fun errorCorrection(data: IntArray, count: Int): IntArray {
        // The generator polynomial, the coefficient of x^j at j.
        val generator = IntArray(count + 1)
        generator[0] = 1
        var root = 1
        for (i in 1..count) {
            root = root * 3 % 929
            for (j in i downTo 1) generator[j] = (generator[j - 1] + 929 - root * generator[j] % 929) % 929
            generator[0] = (929 - root * generator[0] % 929) % 929
        }
        val remainder = IntArray(count)
        for (codeword in data) {
            val t = (codeword + remainder[count - 1]) % 929
            for (j in count - 1 downTo 1) remainder[j] = (remainder[j - 1] + 929 - t * generator[j] % 929) % 929
            remainder[0] = (929 - t * generator[0] % 929) % 929
        }
        return IntArray(count) { (929 - remainder[count - 1 - it]) % 929 }
    }

    /** Draws [data], padded and with its error correction, as [variant]. */
    private fun symbol(data: IntArray, variant: Int): CodeMatrix {
        val spec = VARIANTS[variant - 1]
        val columns = spec[0]
        val rows = spec[1]
        val capacity = capacityOf(variant)
        if (data.size > capacity) {
            throw EncodeException("Too long for MicroPDF417 variant $variant: it holds $capacity codewords, this text needs ${data.size}")
        }
        val codewords = IntArray(columns * rows) { if (it < data.size) data[it] else PAD }
        errorCorrection(codewords.copyOf(capacity), spec[2]).copyInto(codewords, capacity)

        val width = widthOf(columns)
        val bits = BooleanArray(width * rows * 2)
        val patterns = codewordPatterns
        for (row in 0 until rows) {
            // The Row Address Patterns count up from the variant's first ones, after 52 back to 1; the
            // codewords use cluster 0, 3, 6, 0... from the left RAP's cluster.
            val cluster = (spec[3] - 1 + row) % 3
            var x = draw(bits, width, row, 0, RAP_SIDE[(spec[3] - 1 + row) % 52], 10)
            for (column in 0 until columns) {
                if (columns >= 3 && column == columns - 2) x = draw(bits, width, row, x, RAP_CENTRE[(spec[4] - 1 + row) % 52], 10)
                x = draw(bits, width, row, x, patterns[cluster][codewords[row * columns + column]], 17)
            }
            x = draw(bits, width, row, x, RAP_SIDE[(spec[5] - 1 + row) % 52], 10)
            draw(bits, width, row, x, 1, 1) // stop: one dark module
        }
        return CodeMatrix(width, rows * 2, bits)
    }

    /** Draws the [length] modules of [pattern], the first in the highest bit, at [x] in both module rows of [row]. */
    private fun draw(bits: BooleanArray, width: Int, row: Int, x: Int, pattern: Int, length: Int): Int {
        for (i in 0 until length) {
            if (((pattern shr (length - 1 - i)) and 1) == 1) {
                bits[2 * row * width + x + i] = true
                bits[(2 * row + 1) * width + x + i] = true
            }
        }
        return x + length
    }

    private fun buildCodewordPatterns(): Array<IntArray> {
        val patterns = Array(3) { IntArray(929) }
        for (pattern in PDF417Common.SYMBOL_TABLE) {
            // The widths of the 8 bars and spaces, from the first module (bit 16) on.
            val widths = IntArray(8)
            var element = 0
            for (bit in 16 downTo 0) {
                if (bit < 16 && ((pattern shr bit) and 1) != ((pattern shr (bit + 1)) and 1)) element++
                widths[element]++
            }
            // The cluster, 0, 3 or 6, is (b1 - b2 + b3 - b4 + 9) mod 9 of the four bar widths.
            val cluster = (widths[0] - widths[2] + widths[4] - widths[6] + 9) % 9
            patterns[cluster / 3][PDF417Common.getCodeword(pattern)] = pattern
        }
        check(patterns.all { cluster -> cluster.all { it != 0 } }) { "Incomplete PDF417 codeword table" }
        return patterns
    }
}
