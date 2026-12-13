package io.github.eyalshimshi.qrscanner.content

/**
 * GS1 element strings: zxing-cpp's human-readable form `(01)09506000134352(17)261231(10)AB12`, or
 * raw data with FNC1 group separators (SPEC-04 §3).
 */
object Gs1Parser {

    private const val GS = '\u001D'
    private val HRI = Regex("""\((\d{2,4})\)([^(]*)""")

    fun parse(text: String, isGs1: Boolean): Gs1Content? {
        var s = text
        if (s.length > 3 && s[0] == ']') s = s.substring(3)
        s = s.trimStart(GS)
        val elements = when {
            s.startsWith("(") -> parseHri(s)
            isGs1 || s.indexOf(GS) >= 0 -> parseRaw(s)
            else -> null
        }
        if (elements.isNullOrEmpty()) return null
        if (elements.none { isKnown(it.ai) }) return null
        return Gs1Content(elements)
    }

    private fun parseHri(s: String): List<Gs1Element>? {
        val matches = HRI.findAll(s).toList()
        if (matches.isEmpty() || matches.sumOf { it.value.length } != s.length) return null
        return matches.map { Gs1Element(it.groupValues[1], it.groupValues[2]) }
    }

    private fun parseRaw(s: String): List<Gs1Element>? {
        val elements = ArrayList<Gs1Element>()
        var i = 0
        while (i < s.length) {
            if (s[i] == GS) {
                i++
                continue
            }
            if (i + 2 > s.length) return null
            val aiLength = aiLength(s.substring(i, i + 2)) ?: return null
            if (i + aiLength > s.length) return null
            val ai = s.substring(i, i + aiLength)
            if (!ai.all { it in '0'..'9' }) return null
            val start = i + aiLength
            val fixed = valueLength(ai)
            val end = if (fixed != null) {
                (start + fixed).coerceAtMost(s.length)
            } else {
                s.indexOf(GS, start).let { if (it < 0) s.length else it }
            }
            elements.add(Gs1Element(ai, s.substring(start, end)))
            i = end
        }
        return elements
    }

    /** How many digits the AI starting with [prefix] has, by its first two digits. */
    internal fun aiLength(prefix: String): Int? = when (prefix) {
        "00", "01", "02", "10", "11", "12", "13", "15", "16", "17", "20", "21", "22", "30", "37",
        "90", "91", "92", "93", "94", "95", "96", "97", "98", "99" -> 2
        "23", "24", "25", "40", "41", "42", "71" -> 3
        "31", "32", "33", "34", "35", "36", "39", "70", "72", "80", "81", "82" -> 4
        else -> null
    }

    /** The fixed value length of [ai], or null when it's variable (ends at a separator). */
    internal fun valueLength(ai: String): Int? = when {
        ai == "00" -> 18
        ai == "01" || ai == "02" -> 14
        ai in setOf("11", "12", "13", "15", "16", "17") -> 6
        ai == "20" -> 2
        ai.length == 4 && ai.substring(0, 2) in setOf("31", "32", "33", "34", "35", "36") -> 6
        ai.length == 3 && ai.startsWith("41") -> 13
        else -> null
    }

    private fun isKnown(ai: String): Boolean = ai in setOf("00", "01", "02", "10", "11", "13", "15", "16", "17", "21", "30", "37", "400", "8200") ||
        (ai.length == 4 && (ai.startsWith("310") || ai.startsWith("320") || ai.startsWith("392") || ai.startsWith("393"))) ||
        (ai.length == 3 && ai.startsWith("41"))

    /** `YYMMDD` → `20YY-MM-DD` (DD 00 means the whole month), or null. */
    fun formatDate(value: String): String? {
        if (value.length != 6 || !value.all { it in '0'..'9' }) return null
        val year = 2000 + value.substring(0, 2).toInt()
        val month = value.substring(2, 4)
        val day = value.substring(4, 6)
        if (month.toInt() !in 1..12) return null
        return if (day == "00") "$year-$month" else "$year-$month-$day"
    }

    /** A measure like AI 3103 `001250` → `1.250` (the AI's last digit is the number of decimals). */
    fun formatDecimal(ai: String, value: String): String? {
        val decimals = ai.lastOrNull()?.digitToIntOrNull() ?: return null
        if (!value.all { it in '0'..'9' } || value.isEmpty()) return null
        if (decimals == 0) return value.trimStart('0').ifEmpty { "0" }
        val padded = value.padStart(decimals + 1, '0')
        val whole = padded.dropLast(decimals).trimStart('0').ifEmpty { "0" }
        return whole + "." + padded.takeLast(decimals)
    }
}
