package io.github.eyalshimshi.qrscanner.create

import io.github.eyalshimshi.qrscanner.content.Gs1Parser
import io.github.eyalshimshi.qrscanner.content.ProductCodes

/**
 * GS1 data typed the way scanners print it, "(01)09501101530003(17)261231(10)AB12", for GS1-128 and
 * DataBar Expanded (SPEC.md D-32). The same form is what zxing-cpp reports when it reads them, so a
 * created code's text and a scanned one's match.
 */
object Gs1Input {

    data class Element(val ai: String, val value: String)

    /** FNC1, as ZXing's Code 128 writer takes it (Code128Writer's ESCAPE_FNC_1). */
    const val FNC1 = '\u00f1'

    /** The 82 characters GS1 allows in values (GS1 General Specifications, "AI encodable character set 82"). */
    private const val CHARSET_82 = "!\"%&'()*+,-./0123456789:;<=>?ABCDEFGHIJKLMNOPQRSTUVWXYZ_abcdefghijklmnopqrstuvwxyz"

    private val PART = Regex("""\((\d{2,4})\)([^()]+)""")

    /** The elements of [text] (spaces are ignored: GS1 data has none), or null when it isn't (AI)value…. */
    fun parse(text: String): List<Element>? {
        val compact = text.filterNot { it.isWhitespace() }
        if (!compact.startsWith("(")) return null
        val matches = PART.findAll(compact).toList()
        if (matches.isEmpty() || matches.sumOf { it.value.length } != compact.length) return null
        return matches.map { Element(it.groupValues[1], it.groupValues[2]) }
    }

    /** The AI whose value is wrong (or that isn't a GS1 AI), or null when every element is valid. */
    fun problem(elements: List<Element>): String? {
        for (element in elements) {
            val (ai, value) = element
            if (Gs1Parser.aiLength(ai.take(2)) != ai.length) return ai
            if (value.isEmpty() || value.length > MAX_VALUE || value.any { it !in CHARSET_82 }) return ai
            val fixed = Gs1Parser.valueLength(ai)
            if (fixed != null && (value.length != fixed || !value.all { it in '0'..'9' })) return ai
            // GTINs and SSCCs end with a check digit.
            if ((ai == "00" || ai == "01" || ai == "02") && ProductCodes.checkDigit(value.dropLast(1)) != value.last() - '0') return ai
        }
        return null
    }

    /** The human-readable form, as zxing-cpp prints it. */
    fun hri(elements: List<Element>): String = elements.joinToString("") { "(${it.ai})${it.value}" }

    /**
     * The data as GS1-128 carries it: each AI and its value, with [FNC1] after a value of variable
     * length unless it's the last (predefined-length AIs need no separator).
     */
    fun raw(elements: List<Element>): String = buildString {
        elements.forEachIndexed { index, element ->
            append(element.ai).append(element.value)
            if (index < elements.lastIndex && Gs1Parser.valueLength(element.ai) == null) append(FNC1)
        }
    }

    /** [text] in its normal form when it's valid GS1 data, else null. */
    fun normalize(text: String): String? = parse(text)?.takeIf { problem(it) == null }?.let(::hri)

    /** The longest value any AI takes (AI 8110 and a few others). */
    private const val MAX_VALUE = 90
}
