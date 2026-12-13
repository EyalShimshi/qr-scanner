/*
 * GS1 DataBar Omnidirectional, Limited and Expanded (ISO/IEC 24724:2011), each as a single row.
 *
 * Ported from zint (https://github.com/zint/zint): backend/rss.c (Copyright (C) 2008-2026),
 * backend/rss.h (Copyright (C) 2007-2025) and backend/general_field.c (Copyright (C) 2019-2025),
 * Robin Stuart <rstuart114@gmail.com>, under the BSD-3-Clause license:
 *
 *   Redistribution and use in source and binary forms, with or without modification, are permitted
 *   provided that the following conditions are met:
 *   1. Redistributions of source code must retain the above copyright notice, this list of
 *      conditions and the following disclaimer.
 *   2. Redistributions in binary form must reproduce the above copyright notice, this list of
 *      conditions and the following disclaimer in the documentation and/or other materials provided
 *      with the distribution.
 *   3. Neither the name of the project nor the names of its contributors may be used to endorse or
 *      promote products derived from this software without specific prior written permission.
 *
 *   THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR
 *   IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND
 *   FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR
 *   CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
 *   DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
 *   DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY,
 *   WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY
 *   WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 *
 * widthsFor() and combins() are getRSSwidths() and combins() of ISO/IEC 24724:2011 Annex B (BSI
 * allows their "free use, in the course of implementing the standard", as zint notes); combins()
 * follows ZXing's com/google/zxing/oned/rss/RSSUtils.java (Apache-2.0).
 *
 * AI_TABLE is the GS1 Barcode Syntax Dictionary (https://github.com/gs1/gs1-syntax-dictionary,
 * gs1-syntax-dictionary.txt at commit c7e0c5b; Apache-2.0; Copyright (c) 2020-2021 BWIPP project,
 * (c) 2020-2021 Zint Project, (c) 2021-2025 GS1 AISBL) with each component's type, length and "csum"
 * check kept. It holds the same AIs and lengths as zxing-cpp 3.1.1's core/src/HRI.cpp (Apache-2.0),
 * which turns a scanned code into the "(AI)value" text.
 *
 * The symbology tables were cross-checked against ZXing 3.5.4's oned/rss/RSS14Reader.java and
 * oned/rss/expanded/RSSExpandedReader.java, and zxing-cpp 3.1.1's core/src/oned/
 * ODDataBarLimitedReader.cpp and ODDataBarExpandedReader.cpp (all Apache-2.0).
 */
package io.github.eyalshimshi.qrscanner.create.symbols

import io.github.eyalshimshi.qrscanner.create.CodeMatrix
import io.github.eyalshimshi.qrscanner.create.EncodeException

/**
 * GS1 DataBar symbols as one row of modules: true is a bar, false a space. The row includes the
 * symbol's own guard patterns and no quiet zone.
 */
object DataBarEncoder {

    /** GS1 DataBar Omnidirectional (one row, the 96-module linear symbol). */
    fun omni(gtin: String): CodeMatrix {
        val value = gtinBody(gtin).toLong()
        val left = (value / 4537077L).toInt()
        val right = (value % 4537077L).toInt()
        val characters = intArrayOf(left / 1597, left % 1597, right / 1597, right % 1597)
        // Characters 1 and 3 are "outside" characters (16 modules), 2 and 4 "inside" ones (15 modules).
        val widths = Array(4) { i ->
            val outside = i % 2 == 0
            val group = omniGroup(characters[i], outside)
            val v = characters[i] - OMNI_G_SUM[group]
            val quotient = v / OMNI_T_EVEN_ODD[group]
            val remainder = v % OMNI_T_EVEN_ODD[group]
            characterWidths(
                if (outside) quotient else remainder,
                if (outside) remainder else quotient,
                OMNI_MODULES[group],
                OMNI_MODULES[group + 9],
                4,
                OMNI_WIDEST[group],
                !outside,
            )
        }
        var checksum = 0
        for (i in 0 until 4) {
            for (j in 0 until 8) {
                checksum += OMNI_WEIGHTS[i][j] * widths[i][j]
            }
        }
        checksum %= 79
        if (checksum >= 8) checksum++
        if (checksum >= 72) checksum++
        val leftFinder = OMNI_FINDERS[checksum / 9]
        val rightFinder = OMNI_FINDERS[checksum % 9]
        val elements = IntArray(46)
        elements[0] = 1
        elements[1] = 1
        elements[44] = 1
        elements[45] = 1
        for (i in 0 until 8) {
            elements[i + 2] = widths[0][i]
            elements[i + 15] = widths[1][7 - i]
            elements[i + 23] = widths[3][i]
            elements[i + 36] = widths[2][7 - i]
        }
        for (i in 0 until 5) {
            elements[i + 10] = leftFinder[i]
            elements[i + 31] = rightFinder[4 - i]
        }
        return row(elements)
    }

    /**
     * GS1 DataBar Limited (one row). Only GTINs whose first digit (indicator) is 0 or 1. The row is
     * 79 modules: the right guard ends with 5 modules of space.
     */
    fun limited(gtin: String): CodeMatrix {
        val body = gtinBody(gtin)
        if (body[0] != '0' && body[0] != '1') {
            throw EncodeException("GS1 DataBar Limited only holds GTINs that start with 0 or 1")
        }
        val value = body.toLong()
        val pairValues = intArrayOf((value / 2013571L).toInt(), (value % 2013571L).toInt())
        val widths = Array(2) { i ->
            var v = pairValues[i]
            var group = 6
            while (group > 0 && v < LIMITED_G_SUM[group]) group--
            v -= LIMITED_G_SUM[group]
            characterWidths(
                v / LIMITED_T_EVEN[group],
                v % LIMITED_T_EVEN[group],
                LIMITED_MODULES[group],
                26 - LIMITED_MODULES[group],
                7,
                LIMITED_WIDEST[group],
                false,
            )
        }
        var checksum = 0
        for (i in 0 until 14) {
            checksum += LIMITED_WEIGHTS[0][i] * widths[0][i] + LIMITED_WEIGHTS[1][i] * widths[1][i]
        }
        val finder = LIMITED_FINDERS[checksum % 89]
        // The right guard: a space, a bar and 5 modules of space (zint, after ISO/IEC 24723:2010 6.2 e).
        val elements = IntArray(47)
        elements[0] = 1
        elements[1] = 1
        elements[44] = 1
        elements[45] = 1
        elements[46] = 5
        for (i in 0 until 14) {
            elements[i + 2] = widths[0][i]
            elements[i + 16] = finder[i]
            elements[i + 30] = widths[1][i]
        }
        return row(elements)
    }

    /**
     * GS1 DataBar Expanded (single row, not stacked), from GS1 data in human-readable form, e.g.
     * "(01)98898765432106(3202)012345(15)991231". Each AI must be in the GS1 Barcode Syntax
     * Dictionary, with a value of the right characters, length and check digit; at most 74
     * characters in all (AIs and values). A value can't contain "(", which starts the next AI.
     */
    fun expanded(hri: String): CodeMatrix {
        val data = elementString(hri)
        val bits = StringBuilder()
        val symbolCount = encodeBits(data, bits)
        val dataCount = symbolCount - 1
        val charWidths = Array(dataCount) { i -> expandedWidths(bitsValue(bits, 12 * i, 12)) }
        var checksum = 0
        val weightRows = EXPANDED_WEIGHT_ROWS[(dataCount - 2) / 2]
        for (i in 0 until dataCount) {
            val weights = EXPANDED_WEIGHTS[weightRows[i]]
            for (j in 0 until 8) {
                checksum += charWidths[i][j] * weights[j]
            }
        }
        val checkWidths = expandedWidths(211 * (symbolCount - 4) + checksum % 211)

        // Each pair: a left character, a finder pattern and a right character, 21 elements in all.
        val pairs = (symbolCount + 1) / 2
        val elements = IntArray(pairs * 5 + symbolCount * 8 + 4)
        val finders = EXPANDED_FINDER_SEQUENCES[(symbolCount - 1) / 2 - 1]
        for (i in 0 until pairs) {
            val finder = EXPANDED_FINDERS[finders[i] - 1]
            for (j in 0 until 5) {
                elements[21 * i + j + 10] = finder[j]
            }
        }
        for (j in 0 until 8) {
            elements[j + 2] = checkWidths[j]
        }
        for (i in 0 until dataCount) {
            if (i % 2 == 1) {
                val start = (i - 1) / 2 * 21 + 23
                for (j in 0 until 8) {
                    elements[start + j] = charWidths[i][j]
                }
            } else {
                val start = i / 2 * 21 + 15
                for (j in 0 until 8) {
                    elements[start + j] = charWidths[i][7 - j]
                }
            }
        }
        elements[0] = 1
        elements[1] = 1
        elements[elements.size - 2] = 1
        elements[elements.size - 1] = 1
        return row(elements)
    }

    /** The first 13 digits of a GTIN given with or without its check digit. */
    private fun gtinBody(gtin: String): String {
        if ((gtin.length != 13 && gtin.length != 14) || !gtin.all { it in '0'..'9' }) {
            throw EncodeException("A GTIN has 13 digits, or 14 with its check digit")
        }
        val body = gtin.substring(0, 13)
        if (gtin.length == 14 && gtin[13] != checkDigit(body)) {
            throw EncodeException("The GTIN's check digit should be ${checkDigit(body)}")
        }
        return body
    }

    /** The GS1 mod-10 check digit of [body]. */
    private fun checkDigit(body: String): Char {
        var sum = 0
        var weight = 3
        for (k in body.length - 1 downTo 0) {
            sum += (body[k] - '0') * weight
            weight = 4 - weight
        }
        return '0' + (10 - sum % 10) % 10
    }

    private fun omniGroup(value: Int, outside: Boolean): Int {
        val last = if (outside) 4 else 8
        var group = if (outside) 0 else 5
        while (group < last && value >= OMNI_G_SUM[group + 1]) group++
        return group
    }

    private fun expandedWidths(value: Int): IntArray {
        var group = 0
        while (group < 4 && value >= EXPANDED_G_SUM[group + 1]) group++
        val v = value - EXPANDED_G_SUM[group]
        return characterWidths(
            v / EXPANDED_T_EVEN[group],
            v % EXPANDED_T_EVEN[group],
            EXPANDED_MODULES[group],
            17 - EXPANDED_MODULES[group],
            4,
            EXPANDED_WIDEST[group],
            true,
        )
    }

    /** A character's element widths, odd (from [oddValue]) and even (from [evenValue]) interleaved. */
    private fun characterWidths(
        oddValue: Int,
        evenValue: Int,
        oddModules: Int,
        evenModules: Int,
        elements: Int,
        oddWidest: Int,
        oddNoNarrow: Boolean,
    ): IntArray {
        val odd = widthsFor(oddValue, oddModules, elements, oddWidest, oddNoNarrow)
        val even = widthsFor(evenValue, evenModules, elements, 9 - oddWidest, !oddNoNarrow)
        val widths = IntArray(2 * elements)
        for (i in 0 until elements) {
            widths[2 * i] = odd[i]
            widths[2 * i + 1] = even[i]
        }
        return widths
    }

    /**
     * The widths of [elements] bars (or spaces) summing to [modules], none wider than [maxWidth], for
     * [value]; with [noNarrow], only the combinations that have a one-module element count.
     */
    private fun widthsFor(value: Int, modules: Int, elements: Int, maxWidth: Int, noNarrow: Boolean): IntArray {
        val widths = IntArray(elements)
        var v = value
        var n = modules
        var narrowMask = 0
        var bar = 0
        while (bar < elements - 1) {
            var elementWidth = 1
            narrowMask = narrowMask or (1 shl bar)
            var subValue = 0
            while (true) {
                subValue = combins(n - elementWidth - 1, elements - bar - 2)
                if (noNarrow && narrowMask == 0 && n - elementWidth - (elements - bar - 1) >= elements - bar - 1) {
                    subValue -= combins(n - elementWidth - (elements - bar), elements - bar - 2)
                }
                if (elements - bar - 1 > 1) {
                    var lessValue = 0
                    var widest = n - elementWidth - (elements - bar - 2)
                    while (widest > maxWidth) {
                        lessValue += combins(n - elementWidth - widest - 1, elements - bar - 3)
                        widest--
                    }
                    subValue -= lessValue * (elements - 1 - bar)
                } else if (n - elementWidth > maxWidth) {
                    subValue--
                }
                v -= subValue
                if (v < 0) break
                elementWidth++
                narrowMask = narrowMask and (1 shl bar).inv()
            }
            v += subValue
            n -= elementWidth
            widths[bar] = elementWidth
            bar++
        }
        widths[bar] = n
        return widths
    }

    /** n! / (r! (n - r)!), computed as ISO/IEC 24724 Annex B does. */
    private fun combins(n: Int, r: Int): Int {
        val minDenominator = if (n - r > r) r else n - r
        val maxDenominator = if (n - r > r) n - r else r
        var value = 1
        var j = 1
        for (i in n downTo maxDenominator + 1) {
            value *= i
            if (j <= minDenominator) {
                value /= j
                j++
            }
        }
        while (j <= minDenominator) {
            value /= j
            j++
        }
        return value
    }

    /** Element widths to modules, starting with a space. */
    private fun row(elements: IntArray): CodeMatrix {
        val bits = BooleanArray(elements.sum())
        var x = 0
        var dark = false
        for (width in elements) {
            for (k in 0 until width) {
                bits[x + k] = dark
            }
            x += width
            dark = !dark
        }
        return CodeMatrix(bits.size, 1, bits)
    }

    // ---------------------------------------------------------------------------------------------
    // GS1 DataBar Expanded data (ISO/IEC 24724:2011 7.2.5)

    private class AiPart(
        val type: Char,
        val minLength: Int,
        val maxLength: Int,
        val optional: Boolean,
        val checkDigit: Boolean,
    )

    private class AiFormat(val first: String, val last: String, val parts: List<AiPart>)

    /**
     * The element string of [hri]: each AI and its value, with FNC1 after a value unless its AI has a
     * predefined length or it's the last one.
     */
    private fun elementString(hri: String): String {
        if (!hri.startsWith("(")) throw EncodeException("GS1 data starts with an AI in parentheses, like (01)")
        val out = StringBuilder()
        var characters = 0
        var separate = false
        var start = 0
        while (start < hri.length) {
            val close = hri.indexOf(')', start)
            if (close < 0) throw EncodeException("An AI is missing its ')'")
            val ai = hri.substring(start + 1, close)
            if (ai.length !in 2..4 || !ai.all { it in '0'..'9' }) throw EncodeException("($ai) isn't an AI")
            var next = hri.indexOf('(', close + 1)
            if (next < 0) next = hri.length
            val value = hri.substring(close + 1, next)
            val format = aiFormat(ai) ?: throw EncodeException("($ai) isn't a GS1 AI")
            if (value.isEmpty()) throw EncodeException("AI ($ai) has no data")
            checkValue(ai, value, format)
            for (c in value) {
                if (CSET_82.indexOf(c) < 0) throw EncodeException("GS1 DataBar can't hold '$c'")
            }
            if (separate) out.append(FNC1)
            out.append(ai).append(value)
            characters += ai.length + value.length
            separate = !predefinedLength(ai)
            start = next
        }
        if (characters > MAX_CHARACTERS) {
            throw EncodeException("GS1 DataBar Expanded holds at most $MAX_CHARACTERS characters")
        }
        return out.toString()
    }

    /** Checks [value] against the parts of the AI's [format]: their characters, lengths and check digits. */
    private fun checkValue(ai: String, value: String, format: AiFormat) {
        var position = 0
        for (part in format.parts) {
            val remaining = value.length - position
            if (remaining == 0 && part.optional) break
            if (remaining < part.minLength) throw EncodeException("AI ($ai) needs more data")
            val length = minOf(remaining, part.maxLength)
            for (k in position until position + length) {
                val c = value[k]
                val allowed = when (part.type) {
                    'N' -> c in '0'..'9'
                    'X' -> CSET_82.indexOf(c) >= 0
                    'Y' -> CSET_39.indexOf(c) >= 0
                    else -> CSET_64.indexOf(c) >= 0
                }
                if (!allowed) {
                    if (part.type == 'N') throw EncodeException("AI ($ai) takes digits only")
                    throw EncodeException("AI ($ai) can't hold '$c'")
                }
            }
            if (part.checkDigit) {
                val end = position + length - 1
                if (value[end] != checkDigit(value.substring(position, end))) {
                    throw EncodeException("Wrong check digit in AI ($ai)")
                }
            }
            position += length
        }
        if (position != value.length) throw EncodeException("Too much data for AI ($ai)")
    }

    private fun aiFormat(ai: String): AiFormat? =
        AI_FORMATS.firstOrNull { it.first.length == ai.length && ai >= it.first && ai <= it.last }

    /** AIs that need no FNC1 after them (GS1 General Specifications, "predefined length" table). */
    private fun predefinedLength(ai: String): Boolean {
        val prefix = ai.substring(0, 2).toInt()
        return prefix <= 4 || prefix in 11..20 || prefix in 31..36 || prefix == 41
    }

    private fun parseFormat(entry: String): AiFormat {
        val fields = entry.split(' ')
        val dash = fields[0].indexOf('-')
        val first = if (dash < 0) fields[0] else fields[0].substring(0, dash)
        val last = if (dash < 0) fields[0] else fields[0].substring(dash + 1)
        val parts = ArrayList<AiPart>()
        for (k in 1 until fields.size) {
            val optional = fields[k].startsWith("[")
            val pieces = fields[k].replace("[", "").replace("]", "").split(',')
            val spec = pieces[0]
            val variable = spec.length > 1 && spec[1] == '.'
            val max = spec.substring(if (variable) 3 else 1).toInt()
            parts.add(AiPart(spec[0], if (variable) 1 else max, max, optional, pieces.contains("csum")))
        }
        return AiFormat(first, last, parts)
    }

    /**
     * Writes the binary string of [data] (linkage flag, encodation method, compressed and general-
     * purpose fields, padding) to [bits]; returns the number of symbol characters, check included.
     */
    private fun encodeBits(data: String, bits: StringBuilder): Int {
        bits.append('0') // No 2D component
        val method = encodationMethod(data)
        when (method) {
            1 -> appendBits(bits, 4, 3) // "1", then 2 variable-length bits
            2 -> appendBits(bits, 0, 4) // "00", then 2 variable-length bits
            3, 4 -> appendBits(bits, 4 + method - 3, 4) // "0100", "0101"
            5 -> appendBits(bits, 0x30, 7) // "01100", then 2 variable-length bits
            6 -> appendBits(bits, 0x34, 7) // "01101", then 2 variable-length bits
            else -> appendBits(bits, 56 + method - 7, 7) // "0111000" to "0111111"
        }
        val compressedEnd = when (method) {
            1 -> 16
            2 -> 0
            3, 4 -> 26
            5 -> 20
            6 -> 23
            else -> data.length
        }

        // Compressed data field: the GTIN without its check digit (and, for (01)9…, its leading 9).
        if (method == 1) appendBits(bits, data[2] - '0', 4)
        if (method != 2) {
            for (k in 3 until 15 step 3) {
                appendBits(bits, number(data, k, 3), 10)
            }
        }
        when (method) {
            3, 4 -> {
                var weight = number(data, 20, 6)
                if (method == 4 && data[19] == '3') weight += 10000
                appendBits(bits, weight, 15)
            }
            5, 6 -> {
                appendBits(bits, data[19] - '0', 2)
                if (method == 6) appendBits(bits, number(data, 20, 3), 10)
            }
            in 7..14 -> {
                appendBits(bits, (data[19] - '0') * 100000 + number(data, 21, 5), 20)
                appendBits(bits, if (data.length == 34) dateValue(data, 28) else 38400, 16)
            }
        }

        var mode = NUMERIC
        var lastDigit = -1
        if (compressedEnd < data.length) {
            val result = generalField(data.substring(compressedEnd), bits)
            mode = result.first
            lastDigit = result.second
        }

        var symbolCount = symbolsFor(bits.length)
        var remainder = 12 * (symbolCount - 1) - bits.length
        if (lastDigit >= 0) {
            // 7.2.5.5.1 c): a last odd digit takes 4 bits when 4 to 6 bits are left, else 7 with FNC1.
            if (remainder in 4..6) {
                appendBits(bits, lastDigit + 1, 4)
            } else {
                appendBits(bits, lastDigit * 11 + 10 + 8, 7)
            }
            symbolCount = symbolsFor(bits.length)
            remainder = 12 * (symbolCount - 1) - bits.length
        }
        if (bits.length > 252) throw EncodeException("Too much data for GS1 DataBar Expanded")

        // 7.2.5.5.4 padding; bits past the last data character are dropped.
        if (mode == NUMERIC) {
            appendBits(bits, 0, 4)
            remainder -= 4
        }
        while (remainder > 0) {
            appendBits(bits, 4, 5)
            remainder -= 5
        }
        if (method == 1 || method == 2 || method == 5 || method == 6) {
            val at = when (method) {
                1 -> 2
                2 -> 3
                else -> 6
            }
            bits.setCharAt(at, if (symbolCount % 2 == 1) '1' else '0')
            bits.setCharAt(at + 1, if (symbolCount > 14) '1' else '0')
        }
        return symbolCount
    }

    /**
     * The encodation method (7.2.5.4), numbered as in zint: 1 is "1", 2 "00", 3 "0100", 4 "0101",
     * 5 "01100", 6 "01101" and 7 to 14 "0111000" to "0111111".
     */
    private fun encodationMethod(data: String): Int {
        val n = data.length
        if (n < 16 || data[0] != '0' || data[1] != '1') return 2
        if (n < 20 || data[2] != '9' || data[16] != '3') return 1
        if (n >= 26 && data[17] == '1' && data[18] == '0') {
            // (01) and (310x): metric weight, optionally with a date
            val weight = number(data, 20, 6)
            if (weight in 0..99999) {
                if (n == 26) return if (data[19] == '3' && weight <= 32767) 3 else 7
                if (n == 34 && data[26] == '1' && data[27] in "1357" && dateValue(data, 28) >= 0) {
                    return 6 + (data[27] - '0')
                }
            }
        } else if (n >= 26 && data[17] == '2' && data[18] == '0') {
            // (01) and (320x): weight in pounds, optionally with a date
            val weight = number(data, 20, 6)
            if (weight in 0..99999) {
                if (n == 26) {
                    val small = (data[19] == '2' && weight <= 9999) || (data[19] == '3' && weight <= 22767)
                    return if (small) 4 else 8
                }
                if (n == 34 && data[26] == '1' && data[27] in "1357" && dateValue(data, 28) >= 0) {
                    return 7 + (data[27] - '0')
                }
            }
        } else if (data[17] == '9' && data[19] in '0'..'3') {
            // (01) and (392x) price, or (393x) price with currency
            if (data[18] == '2') return 5
            if (n >= 23 && data[18] == '3' && number(data, 20, 3) >= 0) return 6
        }
        return 1
    }

    /** The general-purpose field (7.2.5.5); returns the mode it ends in and the odd last digit, or -1. */
    private fun generalField(field: String, bits: StringBuilder): Pair<Int, Int> {
        var mode = NUMERIC
        var lastDigit = -1
        var i = 0
        val n = field.length
        while (i < n) {
            val c = field[i]
            val type = charType(c)
            if (type == 0) throw EncodeException("GS1 DataBar can't hold '$c'")
            when (mode) {
                NUMERIC -> {
                    if (i < n - 1) {
                        if (type != NUMERIC || charType(field[i + 1]) != NUMERIC) {
                            appendBits(bits, 0, 4) // Latch to alphanumeric
                            mode = ALPHANUMERIC
                        } else {
                            appendBits(bits, 11 * digitValue(c) + digitValue(field[i + 1]) + 8, 7)
                            i += 2
                        }
                    } else if (type != NUMERIC) {
                        appendBits(bits, 0, 4)
                        mode = ALPHANUMERIC
                    } else {
                        lastDigit = c - '0'
                        i++
                    }
                }
                ALPHANUMERIC -> {
                    if (c == FNC1) {
                        appendBits(bits, 15, 5) // FNC1, back to numeric
                        mode = NUMERIC
                        i++
                    } else if (type == ISO_646) {
                        appendBits(bits, 4, 5) // Latch to ISO/IEC 646
                        mode = ISO_646
                    } else if (nextAre(field, i, 6, NUMERIC, NUMERIC) || endsWithNumbers(field, i, 4, 5)) {
                        appendBits(bits, 0, 3) // Latch to numeric
                        mode = NUMERIC
                    } else if (c in '0'..'9') {
                        appendBits(bits, c.code - 43, 5)
                        i++
                    } else if (c in 'A'..'Z') {
                        appendBits(bits, c.code - 33, 6)
                        i++
                    } else {
                        appendBits(bits, ALPHANUMERIC_PUNCTUATION.indexOf(c) + 58, 6)
                        i++
                    }
                }
                else -> {
                    if (c == FNC1) {
                        appendBits(bits, 15, 5) // FNC1, back to numeric
                        mode = NUMERIC
                        i++
                    } else {
                        val noIsoAhead = noneAre(field, i, 10, ISO_646)
                        if (noIsoAhead && nextAre(field, i, 4, NUMERIC, NUMERIC)) {
                            appendBits(bits, 0, 3) // Latch to numeric
                            mode = NUMERIC
                        } else if (noIsoAhead && nextAre(field, i, 5, ALPHANUMERIC, NUMERIC)) {
                            appendBits(bits, 4, 5) // Latch to alphanumeric
                            mode = ALPHANUMERIC
                        } else if (c in '0'..'9') {
                            appendBits(bits, c.code - 43, 5)
                            i++
                        } else if (c in 'A'..'Z') {
                            appendBits(bits, c.code - 1, 7)
                            i++
                        } else if (c in 'a'..'z') {
                            appendBits(bits, c.code - 7, 7)
                            i++
                        } else {
                            appendBits(bits, ISO_646_PUNCTUATION.indexOf(c) + 232, 8)
                            i++
                        }
                    }
                }
            }
        }
        return Pair(mode, lastDigit)
    }

    /** Which encodation a character needs at least: FNC1 and digits are numeric. 0 if none holds it. */
    private fun charType(c: Char): Int = when {
        c == FNC1 || c in '0'..'9' -> NUMERIC
        c in 'A'..'Z' || ALPHANUMERIC_PUNCTUATION.indexOf(c) >= 0 -> ALPHANUMERIC
        c in 'a'..'z' || ISO_646_PUNCTUATION.indexOf(c) >= 0 -> ISO_646
        else -> 0
    }

    /** Whether the [count] characters from [start] are all of [type1] or [type2]. */
    private fun nextAre(field: String, start: Int, count: Int, type1: Int, type2: Int): Boolean {
        if (start + count > field.length) return false
        for (k in start until start + count) {
            val type = charType(field[k])
            if (type != type1 && type != type2) return false
        }
        return true
    }

    /** Whether [min] to [max] characters are left from [start], all numeric. */
    private fun endsWithNumbers(field: String, start: Int, min: Int, max: Int): Boolean {
        val left = field.length - start
        if (left < min || left > max) return false
        for (k in start until field.length) {
            if (charType(field[k]) != NUMERIC) return false
        }
        return true
    }

    /** Whether none of the next [count] characters from [start] (or fewer, at the end) is of [type]. */
    private fun noneAre(field: String, start: Int, count: Int, type: Int): Boolean {
        val end = minOf(field.length, start + count)
        for (k in start until end) {
            if (charType(field[k]) == type) return false
        }
        return true
    }

    private fun digitValue(c: Char): Int = if (c == FNC1) 10 else c - '0'

    /** The number written by [count] digits of [data] from [start], or -1 when one isn't a digit. */
    private fun number(data: String, start: Int, count: Int): Int {
        var value = 0
        for (k in start until start + count) {
            val c = data[k]
            if (c !in '0'..'9') return -1
            value = value * 10 + (c - '0')
        }
        return value
    }

    /** A YYMMDD date as 7.2.5.4.4 encodes it, or -1 when it can't be encoded (day 00 is allowed). */
    private fun dateValue(data: String, start: Int): Int {
        if (start + 6 > data.length) return -1
        val year = number(data, start, 2)
        val month = number(data, start + 2, 2)
        val day = number(data, start + 4, 2)
        if (year < 0 || month !in 1..12 || day !in 0..31) return -1
        return year * 384 + (month - 1) * 32 + day
    }

    /** Symbol characters for [bitCount] bits: 12-bit data characters and the check character, at least 4. */
    private fun symbolsFor(bitCount: Int): Int = maxOf(4, (bitCount + 11) / 12 + 1)

    private fun appendBits(bits: StringBuilder, value: Int, count: Int) {
        for (k in count - 1 downTo 0) {
            bits.append(if (((value shr k) and 1) == 1) '1' else '0')
        }
    }

    private fun bitsValue(bits: CharSequence, start: Int, count: Int): Int {
        var value = 0
        for (k in start until start + count) {
            value = value * 2 + (if (bits[k] == '1') 1 else 0)
        }
        return value
    }

    private const val FNC1 = '\u001D'
    private const val NUMERIC = 1
    private const val ALPHANUMERIC = 2
    private const val ISO_646 = 3
    private const val MAX_CHARACTERS = 74
    private const val ALPHANUMERIC_PUNCTUATION = "*,-./"
    private const val ISO_646_PUNCTUATION = "!\"%&'()*+,-./:;<=>?_ "

    /** GS1 AI encodable character set 82, the one DataBar Expanded holds. */
    private const val CSET_82 = "!\"%&'()*+,-./0123456789:;<=>?ABCDEFGHIJKLMNOPQRSTUVWXYZ_abcdefghijklmnopqrstuvwxyz"
    private const val CSET_39 = "#-/0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val CSET_64 = "-0123456789=ABCDEFGHIJKLMNOPQRSTUVWXYZ_abcdefghijklmnopqrstuvwxyz"

    // ISO/IEC 24724:2011 Tables 1 and 2 (groups 0-4 outside characters, 5-8 inside ones), from rss.h
    private val OMNI_G_SUM = intArrayOf(0, 161, 961, 2015, 2715, 0, 336, 1036, 1516)
    private val OMNI_T_EVEN_ODD = intArrayOf(1, 10, 34, 70, 126, 4, 20, 48, 81)
    private val OMNI_MODULES = intArrayOf(12, 10, 8, 6, 4, 5, 7, 9, 11, 4, 6, 8, 10, 12, 10, 8, 6, 4)
    private val OMNI_WIDEST = intArrayOf(8, 6, 4, 3, 1, 2, 4, 6, 8)

    // Table 4: finder patterns
    private val OMNI_FINDERS = arrayOf(
        intArrayOf(3, 8, 2, 1, 1), intArrayOf(3, 5, 5, 1, 1), intArrayOf(3, 3, 7, 1, 1), intArrayOf(3, 1, 9, 1, 1),
        intArrayOf(2, 7, 4, 1, 1), intArrayOf(2, 5, 6, 1, 1), intArrayOf(2, 3, 8, 1, 1), intArrayOf(1, 5, 7, 1, 1),
        intArrayOf(1, 3, 9, 1, 1),
    )

    // Table 5: checksum weights
    private val OMNI_WEIGHTS = arrayOf(
        intArrayOf(1, 3, 9, 27, 2, 6, 18, 54),
        intArrayOf(4, 12, 36, 29, 8, 24, 72, 58),
        intArrayOf(16, 48, 65, 37, 32, 17, 51, 74),
        intArrayOf(64, 34, 23, 69, 49, 68, 46, 59),
    )

    // Table 6
    private val LIMITED_G_SUM = intArrayOf(0, 183064, 820064, 1000776, 1491021, 1979845, 1996939)
    private val LIMITED_T_EVEN = intArrayOf(28, 728, 6454, 203, 2408, 1, 16632)
    private val LIMITED_MODULES = intArrayOf(17, 13, 9, 15, 11, 19, 7)
    private val LIMITED_WIDEST = intArrayOf(6, 5, 3, 5, 4, 8, 1)

    // Table 7: checksum weights
    private val LIMITED_WEIGHTS = arrayOf(
        intArrayOf(1, 3, 9, 27, 81, 65, 17, 51, 64, 14, 42, 37, 22, 66),
        intArrayOf(20, 60, 2, 6, 18, 54, 73, 41, 34, 13, 39, 28, 84, 74),
    )

    // Annex C: the check character's elements for each checksum value
    private val LIMITED_FINDERS = arrayOf(
        intArrayOf(1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 3, 3, 1, 1), intArrayOf(1, 1, 1, 1, 1, 1, 1, 1, 1, 2, 3, 2, 1, 1),
        intArrayOf(1, 1, 1, 1, 1, 1, 1, 1, 1, 3, 3, 1, 1, 1), intArrayOf(1, 1, 1, 1, 1, 1, 1, 2, 1, 1, 3, 2, 1, 1),
        intArrayOf(1, 1, 1, 1, 1, 1, 1, 2, 1, 2, 3, 1, 1, 1), intArrayOf(1, 1, 1, 1, 1, 1, 1, 3, 1, 1, 3, 1, 1, 1),
        intArrayOf(1, 1, 1, 1, 1, 2, 1, 1, 1, 1, 3, 2, 1, 1), intArrayOf(1, 1, 1, 1, 1, 2, 1, 1, 1, 2, 3, 1, 1, 1),
        intArrayOf(1, 1, 1, 1, 1, 2, 1, 2, 1, 1, 3, 1, 1, 1), intArrayOf(1, 1, 1, 1, 1, 3, 1, 1, 1, 1, 3, 1, 1, 1),
        intArrayOf(1, 1, 1, 2, 1, 1, 1, 1, 1, 1, 3, 2, 1, 1), intArrayOf(1, 1, 1, 2, 1, 1, 1, 1, 1, 2, 3, 1, 1, 1),
        intArrayOf(1, 1, 1, 2, 1, 1, 1, 2, 1, 1, 3, 1, 1, 1), intArrayOf(1, 1, 1, 2, 1, 2, 1, 1, 1, 1, 3, 1, 1, 1),
        intArrayOf(1, 1, 1, 3, 1, 1, 1, 1, 1, 1, 3, 1, 1, 1), intArrayOf(1, 2, 1, 1, 1, 1, 1, 1, 1, 1, 3, 2, 1, 1),
        intArrayOf(1, 2, 1, 1, 1, 1, 1, 1, 1, 2, 3, 1, 1, 1), intArrayOf(1, 2, 1, 1, 1, 1, 1, 2, 1, 1, 3, 1, 1, 1),
        intArrayOf(1, 2, 1, 1, 1, 2, 1, 1, 1, 1, 3, 1, 1, 1), intArrayOf(1, 2, 1, 2, 1, 1, 1, 1, 1, 1, 3, 1, 1, 1),
        intArrayOf(1, 3, 1, 1, 1, 1, 1, 1, 1, 1, 3, 1, 1, 1), intArrayOf(1, 1, 1, 1, 1, 1, 1, 1, 2, 1, 2, 3, 1, 1),
        intArrayOf(1, 1, 1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 1, 1), intArrayOf(1, 1, 1, 1, 1, 1, 1, 1, 2, 3, 2, 1, 1, 1),
        intArrayOf(1, 1, 1, 1, 1, 1, 1, 2, 2, 1, 2, 2, 1, 1), intArrayOf(1, 1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 1, 1, 1),
        intArrayOf(1, 1, 1, 1, 1, 1, 1, 3, 2, 1, 2, 1, 1, 1), intArrayOf(1, 1, 1, 1, 1, 2, 1, 1, 2, 1, 2, 2, 1, 1),
        intArrayOf(1, 1, 1, 1, 1, 2, 1, 1, 2, 2, 2, 1, 1, 1), intArrayOf(1, 1, 1, 1, 1, 2, 1, 2, 2, 1, 2, 1, 1, 1),
        intArrayOf(1, 1, 1, 1, 1, 3, 1, 1, 2, 1, 2, 1, 1, 1), intArrayOf(1, 1, 1, 2, 1, 1, 1, 1, 2, 1, 2, 2, 1, 1),
        intArrayOf(1, 1, 1, 2, 1, 1, 1, 1, 2, 2, 2, 1, 1, 1), intArrayOf(1, 1, 1, 2, 1, 1, 1, 2, 2, 1, 2, 1, 1, 1),
        intArrayOf(1, 1, 1, 2, 1, 2, 1, 1, 2, 1, 2, 1, 1, 1), intArrayOf(1, 1, 1, 3, 1, 1, 1, 1, 2, 1, 2, 1, 1, 1),
        intArrayOf(1, 2, 1, 1, 1, 1, 1, 1, 2, 1, 2, 2, 1, 1), intArrayOf(1, 2, 1, 1, 1, 1, 1, 1, 2, 2, 2, 1, 1, 1),
        intArrayOf(1, 2, 1, 1, 1, 1, 1, 2, 2, 1, 2, 1, 1, 1), intArrayOf(1, 2, 1, 1, 1, 2, 1, 1, 2, 1, 2, 1, 1, 1),
        intArrayOf(1, 2, 1, 2, 1, 1, 1, 1, 2, 1, 2, 1, 1, 1), intArrayOf(1, 3, 1, 1, 1, 1, 1, 1, 2, 1, 2, 1, 1, 1),
        intArrayOf(1, 1, 1, 1, 1, 1, 1, 1, 3, 1, 1, 3, 1, 1), intArrayOf(1, 1, 1, 1, 1, 1, 1, 1, 3, 2, 1, 2, 1, 1),
        intArrayOf(1, 1, 1, 1, 1, 1, 1, 2, 3, 1, 1, 2, 1, 1), intArrayOf(1, 1, 1, 2, 1, 1, 1, 1, 3, 1, 1, 2, 1, 1),
        intArrayOf(1, 2, 1, 1, 1, 1, 1, 1, 3, 1, 1, 2, 1, 1), intArrayOf(1, 1, 1, 1, 1, 1, 2, 1, 1, 1, 2, 3, 1, 1),
        intArrayOf(1, 1, 1, 1, 1, 1, 2, 1, 1, 2, 2, 2, 1, 1), intArrayOf(1, 1, 1, 1, 1, 1, 2, 1, 1, 3, 2, 1, 1, 1),
        intArrayOf(1, 1, 1, 1, 1, 1, 2, 2, 1, 1, 2, 2, 1, 1), intArrayOf(1, 1, 1, 2, 1, 1, 2, 1, 1, 1, 2, 2, 1, 1),
        intArrayOf(1, 1, 1, 2, 1, 1, 2, 1, 1, 2, 2, 1, 1, 1), intArrayOf(1, 1, 1, 2, 1, 1, 2, 2, 1, 1, 2, 1, 1, 1),
        intArrayOf(1, 1, 1, 2, 1, 2, 2, 1, 1, 1, 2, 1, 1, 1), intArrayOf(1, 1, 1, 3, 1, 1, 2, 1, 1, 1, 2, 1, 1, 1),
        intArrayOf(1, 2, 1, 1, 1, 1, 2, 1, 1, 1, 2, 2, 1, 1), intArrayOf(1, 2, 1, 1, 1, 1, 2, 1, 1, 2, 2, 1, 1, 1),
        intArrayOf(1, 2, 1, 2, 1, 1, 2, 1, 1, 1, 2, 1, 1, 1), intArrayOf(1, 1, 1, 1, 2, 1, 1, 1, 1, 1, 2, 3, 1, 1),
        intArrayOf(1, 1, 1, 1, 2, 1, 1, 1, 1, 2, 2, 2, 1, 1), intArrayOf(1, 1, 1, 1, 2, 1, 1, 1, 1, 3, 2, 1, 1, 1),
        intArrayOf(1, 1, 1, 1, 2, 1, 1, 2, 1, 1, 2, 2, 1, 1), intArrayOf(1, 1, 1, 1, 2, 1, 1, 2, 1, 2, 2, 1, 1, 1),
        intArrayOf(1, 1, 1, 1, 2, 2, 1, 1, 1, 1, 2, 2, 1, 1), intArrayOf(1, 2, 1, 1, 2, 1, 1, 1, 1, 1, 2, 2, 1, 1),
        intArrayOf(1, 2, 1, 1, 2, 1, 1, 1, 1, 2, 2, 1, 1, 1), intArrayOf(1, 2, 1, 1, 2, 1, 1, 2, 1, 1, 2, 1, 1, 1),
        intArrayOf(1, 2, 1, 1, 2, 2, 1, 1, 1, 1, 2, 1, 1, 1), intArrayOf(1, 2, 1, 2, 2, 1, 1, 1, 1, 1, 2, 1, 1, 1),
        intArrayOf(1, 3, 1, 1, 2, 1, 1, 1, 1, 1, 2, 1, 1, 1), intArrayOf(1, 1, 2, 1, 1, 1, 1, 1, 1, 1, 2, 3, 1, 1),
        intArrayOf(1, 1, 2, 1, 1, 1, 1, 1, 1, 2, 2, 2, 1, 1), intArrayOf(1, 1, 2, 1, 1, 1, 1, 1, 1, 3, 2, 1, 1, 1),
        intArrayOf(1, 1, 2, 1, 1, 1, 1, 2, 1, 1, 2, 2, 1, 1), intArrayOf(1, 1, 2, 1, 1, 1, 1, 2, 1, 2, 2, 1, 1, 1),
        intArrayOf(1, 1, 2, 1, 1, 1, 1, 3, 1, 1, 2, 1, 1, 1), intArrayOf(1, 1, 2, 1, 1, 2, 1, 1, 1, 1, 2, 2, 1, 1),
        intArrayOf(1, 1, 2, 1, 1, 2, 1, 1, 1, 2, 2, 1, 1, 1), intArrayOf(1, 1, 2, 2, 1, 1, 1, 1, 1, 1, 2, 2, 1, 1),
        intArrayOf(2, 1, 1, 1, 1, 1, 1, 1, 1, 2, 2, 2, 1, 1), intArrayOf(2, 1, 1, 1, 1, 1, 1, 1, 1, 3, 2, 1, 1, 1),
        intArrayOf(2, 1, 1, 1, 1, 1, 1, 2, 1, 1, 2, 2, 1, 1), intArrayOf(2, 1, 1, 1, 1, 1, 1, 2, 1, 2, 2, 1, 1, 1),
        intArrayOf(2, 1, 1, 1, 1, 1, 1, 3, 1, 1, 2, 1, 1, 1), intArrayOf(2, 1, 1, 1, 1, 2, 1, 1, 1, 2, 2, 1, 1, 1),
        intArrayOf(2, 1, 1, 1, 1, 2, 1, 2, 1, 1, 2, 1, 1, 1), intArrayOf(2, 1, 1, 2, 1, 1, 1, 1, 1, 2, 2, 1, 1, 1),
        intArrayOf(2, 1, 1, 1, 1, 1, 1, 1, 2, 2, 1, 2, 1, 1),
    )

    // Table 8
    private val EXPANDED_G_SUM = intArrayOf(0, 348, 1388, 2948, 3988)
    private val EXPANDED_T_EVEN = intArrayOf(4, 20, 52, 104, 204)
    private val EXPANDED_MODULES = intArrayOf(12, 10, 8, 6, 4)
    private val EXPANDED_WIDEST = intArrayOf(7, 5, 4, 3, 1)

    // Table 14: checksum weights
    private val EXPANDED_WEIGHTS = arrayOf(
        intArrayOf(1, 3, 9, 27, 81, 32, 96, 77), intArrayOf(20, 60, 180, 118, 143, 7, 21, 63),
        intArrayOf(189, 145, 13, 39, 117, 140, 209, 205), intArrayOf(193, 157, 49, 147, 19, 57, 171, 91),
        intArrayOf(62, 186, 136, 197, 169, 85, 44, 132), intArrayOf(185, 133, 188, 142, 4, 12, 36, 108),
        intArrayOf(113, 128, 173, 97, 80, 29, 87, 50), intArrayOf(150, 28, 84, 41, 123, 158, 52, 156),
        intArrayOf(46, 138, 203, 187, 139, 206, 196, 166), intArrayOf(76, 17, 51, 153, 37, 111, 122, 155),
        intArrayOf(43, 129, 176, 106, 107, 110, 119, 146), intArrayOf(16, 48, 144, 10, 30, 90, 59, 177),
        intArrayOf(109, 116, 137, 200, 178, 112, 125, 164), intArrayOf(70, 210, 208, 202, 184, 130, 179, 115),
        intArrayOf(134, 191, 151, 31, 93, 68, 204, 190), intArrayOf(148, 22, 66, 198, 172, 94, 71, 2),
        intArrayOf(6, 18, 54, 162, 64, 192, 154, 40), intArrayOf(120, 149, 25, 75, 14, 42, 126, 167),
        intArrayOf(79, 26, 78, 23, 69, 207, 199, 175), intArrayOf(103, 98, 83, 38, 114, 131, 182, 124),
        intArrayOf(161, 61, 183, 127, 170, 88, 53, 159), intArrayOf(55, 165, 73, 8, 24, 72, 5, 15),
        intArrayOf(45, 135, 194, 160, 58, 174, 100, 89),
    )

    // Table 15: finder patterns A1, A2, B1, B2 … F2 (the "2" ones are reversed)
    private val EXPANDED_FINDERS = arrayOf(
        intArrayOf(1, 8, 4, 1, 1), intArrayOf(1, 1, 4, 8, 1), intArrayOf(3, 6, 4, 1, 1), intArrayOf(1, 1, 4, 6, 3),
        intArrayOf(3, 4, 6, 1, 1), intArrayOf(1, 1, 6, 4, 3), intArrayOf(3, 2, 8, 1, 1), intArrayOf(1, 1, 8, 2, 3),
        intArrayOf(2, 6, 5, 1, 1), intArrayOf(1, 1, 5, 6, 2), intArrayOf(2, 2, 9, 1, 1), intArrayOf(1, 1, 9, 2, 2),
    )

    // Table 16: finder pattern sequences (1-based EXPANDED_FINDERS indexes) for 2 to 11 pairs
    private val EXPANDED_FINDER_SEQUENCES = arrayOf(
        intArrayOf(1, 2),
        intArrayOf(1, 4, 3),
        intArrayOf(1, 6, 3, 8),
        intArrayOf(1, 10, 3, 8, 5),
        intArrayOf(1, 10, 3, 8, 7, 12),
        intArrayOf(1, 10, 3, 8, 9, 12, 11),
        intArrayOf(1, 2, 3, 4, 5, 6, 7, 8),
        intArrayOf(1, 2, 3, 4, 5, 6, 7, 10, 9),
        intArrayOf(1, 2, 3, 4, 5, 6, 7, 10, 11, 12),
        intArrayOf(1, 2, 3, 4, 5, 8, 7, 10, 9, 12, 11),
    )

    // The EXPANDED_WEIGHTS row of each data character, for each finder pattern sequence
    private val EXPANDED_WEIGHT_ROWS = arrayOf(
        intArrayOf(0, 1, 2),
        intArrayOf(0, 5, 6, 3, 4),
        intArrayOf(0, 9, 10, 3, 4, 13, 14),
        intArrayOf(0, 17, 18, 3, 4, 13, 14, 7, 8),
        intArrayOf(0, 17, 18, 3, 4, 13, 14, 11, 12, 21, 22),
        intArrayOf(0, 17, 18, 3, 4, 13, 14, 15, 16, 21, 22, 19, 20),
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14),
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 17, 18, 15, 16),
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 17, 18, 19, 20, 21, 22),
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 13, 14, 11, 12, 17, 18, 15, 16, 21, 22, 19, 20),
    )

    /** "AI[-last AI] parts": N digits, X CSET 82, Y CSET 39, Z CSET 64; "..n" up to n; "[ ]" optional; csum. */
    private val AI_TABLE = arrayOf(
        "00 N18,csum", "01 N14,csum", "02 N14,csum", "03 N14,csum", "10 X..20", "11 N6", "12 N6", "13 N6", "15 N6",
        "16 N6", "17 N6", "20 N2", "21 X..20", "22 X..20", "235 X..28", "240 X..30", "241 X..30", "242 N..6",
        "243 X..20", "250 X..30", "251 X..30", "253 N13,csum [X..17]", "254 X..20", "255 N13,csum [N..12]",
        "30 N..8", "3100-3105 N6", "3110-3115 N6", "3120-3125 N6", "3130-3135 N6", "3140-3145 N6", "3150-3155 N6",
        "3160-3165 N6", "3200-3205 N6", "3210-3215 N6", "3220-3225 N6", "3230-3235 N6", "3240-3245 N6",
        "3250-3255 N6", "3260-3265 N6", "3270-3275 N6", "3280-3285 N6", "3290-3295 N6", "3300-3305 N6",
        "3310-3315 N6", "3320-3325 N6", "3330-3335 N6", "3340-3345 N6", "3350-3355 N6", "3360-3365 N6",
        "3370-3375 N6", "3400-3405 N6", "3410-3415 N6", "3420-3425 N6", "3430-3435 N6", "3440-3445 N6",
        "3450-3455 N6", "3460-3465 N6", "3470-3475 N6", "3480-3485 N6", "3490-3495 N6", "3500-3505 N6",
        "3510-3515 N6", "3520-3525 N6", "3530-3535 N6", "3540-3545 N6", "3550-3555 N6", "3560-3565 N6",
        "3570-3575 N6", "3600-3605 N6", "3610-3615 N6", "3620-3625 N6", "3630-3635 N6", "3640-3645 N6",
        "3650-3655 N6", "3660-3665 N6", "3670-3675 N6", "3680-3685 N6", "3690-3695 N6", "37 N..8", "3900-3909 N..15",
        "3910-3919 N3 N..15", "3920-3929 N..15", "3930-3939 N3 N..15", "3940-3943 N4", "3950-3955 N6", "400 X..30",
        "401 X..30", "402 N17,csum", "403 X..30", "410 N13,csum", "411 N13,csum", "412 N13,csum", "413 N13,csum",
        "414 N13,csum", "415 N13,csum", "416 N13,csum", "417 N13,csum", "420 X..20", "421 N3 X..9", "422 N3",
        "423 N3 [N3] [N3] [N3] [N3]", "424 N3", "425 N3 [N3] [N3] [N3] [N3]", "426 N3", "427 X..3", "4300 X..35",
        "4301 X..35", "4302 X..70", "4303 X..70", "4304 X..70", "4305 X..70", "4306 X..70", "4307 X2", "4308 X..30",
        "4309 N10 N10", "4310 X..35", "4311 X..35", "4312 X..70", "4313 X..70", "4314 X..70", "4315 X..70",
        "4316 X..70", "4317 X2", "4318 X..20", "4319 X..30", "4320 X..35", "4321 N1", "4322 N1", "4323 N1",
        "4324 N6 N4", "4325 N6 N4", "4326 N6", "4330 N6 [X1]", "4331 N6 [X1]", "4332 N6 [X1]", "4333 N6 [X1]",
        "7001 N13", "7002 X..30", "7003 N6 N4", "7004 N..4", "7005 X..12", "7006 N6", "7007 N6 [N6]", "7008 X..3",
        "7009 X..10", "7010 X..2", "7011 N6 [N4]", "7020 X..20", "7021 X..20", "7022 X..20", "7023 X..30",
        "7030 N3 X..27", "7031 N3 X..27", "7032 N3 X..27", "7033 N3 X..27", "7034 N3 X..27", "7035 N3 X..27",
        "7036 N3 X..27", "7037 N3 X..27", "7038 N3 X..27", "7039 N3 X..27", "7040 N1 X1 X1 X1", "7041 X..4",
        "710 X..20", "711 X..20", "712 X..20", "713 X..20", "714 X..20", "715 X..20", "716 X..20", "717 X..20",
        "7230 X2 X..28", "7231 X2 X..28", "7232 X2 X..28", "7233 X2 X..28", "7234 X2 X..28", "7235 X2 X..28",
        "7236 X2 X..28", "7237 X2 X..28", "7238 X2 X..28", "7239 X2 X..28", "7240 X..20", "7241 N2", "7242 X..25",
        "7250 N8", "7251 N8 N4", "7252 N1", "7253 X..40", "7254 X..40", "7255 X..10", "7256 X..90", "7257 X..70",
        "7258 X3", "7259 X..40", "8001 N4 N5 N3 N1 N1", "8002 X..20", "8003 N1 N13,csum [X..16]", "8004 X..30",
        "8005 N6", "8006 N14,csum N4", "8007 X..34", "8008 N6 N2 [N2] [N2]", "8009 X..50", "8010 Y..30",
        "8011 N..12", "8012 X..20", "8013 X..25", "8014 X..25", "8017 N18,csum", "8018 N18,csum", "8019 N..10",
        "8020 X..25", "8026 N14,csum N4", "8030 Z..90", "8040 N15", "8041 N15", "8042 N32", "8043 N18 [N..2]",
        "8110 X..70", "8111 N4", "8112 X..70", "8200 X..70", "90 X..30", "91-99 X..90",
    )

    private val AI_FORMATS: List<AiFormat> by lazy { AI_TABLE.map { parseFormat(it) } }
}
