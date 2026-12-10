package io.github.eyalshimshi.qrscanner.content

/** CSV for history export (RFC 4180 quoting). */
object Csv {

    /**
     * Quotes a field when needed. A field a spreadsheet would run as a formula (`=`, `+`, `-`, `@`)
     * gets a leading apostrophe: a scanned code must not become a formula on someone's computer.
     */
    fun field(value: String): String {
        val safe = if (value.isNotEmpty() && value[0] in "=+-@\t\r") "'$value" else value
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + safe.replace("\"", "\"\"") + "\""
        } else {
            safe
        }
    }

    fun row(values: List<String>): String = values.joinToString(",") { field(it) }
}
