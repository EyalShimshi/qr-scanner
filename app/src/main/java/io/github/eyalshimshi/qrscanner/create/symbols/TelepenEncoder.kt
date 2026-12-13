package io.github.eyalshimshi.qrscanner.create.symbols

import io.github.eyalshimshi.qrscanner.create.CodeMatrix
import io.github.eyalshimshi.qrscanner.create.EncodeException

/**
 * Telepen (full ASCII): a start character, the text, a check character and a stop character, each
 * 16 modules wide. The bar/space width table and the check rule are from zint's `backend/telepen.c`
 * (TeleTable, check = 127 − sum mod 127), BSD-3-Clause, Copyright (C) 2008-2026 Robin Stuart; they
 * follow AIM Europe's USS Telepen (1991).
 */
object TelepenEncoder {

    /** The most characters a Telepen symbol holds (zint's TELE_SYMBOL_MAX). */
    const val MAX_LENGTH = 69

    private const val START = 0x5F
    private const val STOP = 0x7A

    /** Widths (in modules) of the bars and spaces of ASCII 0–127, starting with a bar. */
    private val TABLE = arrayOf(
        "31313131", "1131313111", "33313111", "1111313131", // 00-03
        "3111313111", "11333131", "13133131", "111111313111", // 04-07
        "31333111", "1131113131", "33113131", "1111333111", // 08-0B
        "3111113131", "1113133111", "1311133111", "111111113131", // 0C-0F
        "3131113111", "11313331", "333331", "111131113111", // 10-13
        "31113331", "1133113111", "1313113111", "1111113331", // 14-17
        "31131331", "113111113111", "3311113111", "1111131331", // 18-1B
        "311111113111", "1113111331", "1311111331", "11111111113111", // 1C-1F
        "31313311", "1131311131", "33311131", "1111313311", // 20-23
        "3111311131", "11333311", "13133311", "111111311131", // 24-27
        "31331131", "1131113311", "33113311", "1111331131", // 28-2B
        "3111113311", "1113131131", "1311131131", "111111113311", // 2C-2F
        "3131111131", "1131131311", "33131311", "111131111131", // 30-33
        "3111131311", "1133111131", "1313111131", "111111131311", // 34-37
        "3113111311", "113111111131", "3311111131", "111113111311", // 38-3B
        "311111111131", "111311111311", "131111111311", "11111111111131", // 3C-3F
        "3131311111", "11313133", "333133", "111131311111", // 40-43
        "31113133", "1133311111", "1313311111", "1111113133", // 44-47
        "313333", "113111311111", "3311311111", "11113333", // 48-4B
        "311111311111", "11131333", "13111333", "11111111311111", // 4C-4F
        "31311133", "1131331111", "33331111", "1111311133", // 50-53
        "3111331111", "11331133", "13131133", "111111331111", // 54-57
        "3113131111", "1131111133", "33111133", "111113131111", // 58-5B
        "3111111133", "111311131111", "131111131111", "111111111133", // 5C-5F (5F: start)
        "31311313", "113131111111", "3331111111", "1111311313", // 60-63
        "311131111111", "11331313", "13131313", "11111131111111", // 64-67
        "3133111111", "1131111313", "33111313", "111133111111", // 68-6B
        "3111111313", "111313111111", "131113111111", "111111111313", // 6C-6F
        "313111111111", "1131131113", "33131113", "11113111111111", // 70-73
        "3111131113", "113311111111", "131311111111", "111111131113", // 74-77
        "3113111113", "11311111111111", "331111111111", "111113111113", // 78-7B (7A: stop)
        "31111111111111", "111311111113", "131111111113", "1111111111111111", // 7C-7F
    )

    /** [text] (ASCII, 1 to [MAX_LENGTH] characters) as one row of modules. */
    fun encode(text: String): CodeMatrix {
        if (text.isEmpty()) throw EncodeException("Telepen needs some text")
        if (text.length > MAX_LENGTH) throw EncodeException("Telepen holds at most $MAX_LENGTH characters")
        if (text.any { it.code > 127 }) throw EncodeException("Telepen holds only ASCII characters")
        val widths = StringBuilder(TABLE[START])
        var sum = 0
        for (c in text) {
            widths.append(TABLE[c.code])
            sum += c.code
        }
        val check = (127 - sum % 127) % 127
        widths.append(TABLE[check]).append(TABLE[STOP])
        return expand(widths)
    }

    /** Bars and spaces of the given widths, starting with a bar. */
    internal fun expand(widths: CharSequence): CodeMatrix {
        val modules = ArrayList<Boolean>(widths.length * 2)
        var bar = true
        for (w in widths) {
            repeat(w - '0') { modules.add(bar) }
            bar = !bar
        }
        return CodeMatrix(modules.size, 1, modules.toBooleanArray())
    }

    /** How many modules the pattern of ASCII [code] takes (16 for every character). */
    internal fun widthOf(code: Int): Int = TABLE[code].sumOf { it - '0' }

    /** How many bars and spaces it has (even, so every pattern ends with a space). */
    internal fun elementsOf(code: Int): Int = TABLE[code].length
}
