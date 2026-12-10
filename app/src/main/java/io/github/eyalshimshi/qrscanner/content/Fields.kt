package io.github.eyalshimshi.qrscanner.content

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/** Text helpers shared by the parsers. All pure, all tolerant of malformed input. */
internal object Fields {

    /**
     * Splits `K:value;K2:value2;;` (the Wi-Fi, MECARD and MATMSG style) into key/value pairs. A
     * value ends at an unescaped `;`; a backslash escapes the next character. Keys are uppercased.
     */
    fun splitKeyValues(body: String): List<Pair<String, String>> {
        val result = ArrayList<Pair<String, String>>()
        var i = 0
        val n = body.length
        while (i < n) {
            while (i < n && (body[i] == ';' || body[i].isWhitespace())) i++
            if (i >= n) break
            val colon = body.indexOf(':', i)
            if (colon < 0) break
            val key = body.substring(i, colon).trim().uppercase()
            val value = StringBuilder()
            var j = colon + 1
            while (j < n) {
                val c = body[j]
                if (c == '\\' && j + 1 < n) {
                    value.append(body[j + 1])
                    j += 2
                    continue
                }
                if (c == ';') break
                value.append(c)
                j++
            }
            if (key.isNotEmpty()) result.add(key to value.toString())
            i = j + 1
        }
        return result
    }

    /** Removes one pair of surrounding double quotes. */
    fun stripQuotes(value: String): String =
        if (value.length >= 2 && value.first() == '"' && value.last() == '"') value.substring(1, value.length - 1) else value

    private fun hexValue(c: Char): Int = when (c) {
        in '0'..'9' -> c - '0'
        in 'a'..'f' -> c - 'a' + 10
        in 'A'..'F' -> c - 'A' + 10
        else -> -1
    }

    /** Decodes `%XX` as UTF-8. A `+` stays a plus unless [plusAsSpace] (form encoding). */
    fun percentDecode(s: String, plusAsSpace: Boolean = false): String {
        if (s.indexOf('%') < 0 && (!plusAsSpace || s.indexOf('+') < 0)) return s
        val out = ByteArrayOutputStream(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '%' && i + 2 < s.length && hexValue(s[i + 1]) >= 0 && hexValue(s[i + 2]) >= 0) {
                out.write(hexValue(s[i + 1]) * 16 + hexValue(s[i + 2]))
                i += 3
            } else if (c == '+' && plusAsSpace) {
                out.write(' '.code)
                i++
            } else {
                val codePoint = s.codePointAt(i)
                val bytes = String(Character.toChars(codePoint)).toByteArray(Charsets.UTF_8)
                out.write(bytes, 0, bytes.size)
                i += Character.charCount(codePoint)
            }
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }

    /** Parses `a=1&b=2` into lowercase keys and decoded values; the first value of a key wins. */
    fun parseQuery(query: String, plusAsSpace: Boolean = false): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        if (query.isEmpty()) return result
        for (part in query.split('&')) {
            if (part.isEmpty()) continue
            val eq = part.indexOf('=')
            val key = percentDecode(if (eq < 0) part else part.substring(0, eq), plusAsSpace).trim().lowercase()
            val value = if (eq < 0) "" else percentDecode(part.substring(eq + 1), plusAsSpace)
            if (key.isNotEmpty() && key !in result) result[key] = value
        }
        return result
    }

    /** Splits text into lines and joins folded lines (CRLF followed by a space or a tab). */
    fun unfold(text: String): List<String> {
        val raw = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val lines = ArrayList<String>()
        for (line in raw) {
            if ((line.startsWith(" ") || line.startsWith("\t")) && lines.isNotEmpty()) {
                lines[lines.size - 1] = lines[lines.size - 1] + line.substring(1)
            } else {
                lines.add(line)
            }
        }
        return lines
    }

    /** Like [unfold], and also joins vCard 2.1 quoted-printable soft line breaks (a trailing `=`). */
    fun unfoldVcard(text: String): List<String> {
        val lines = ArrayList<String>()
        for (line in unfold(text)) {
            val previous = lines.lastOrNull()
            if (previous != null && previous.endsWith("=") &&
                previous.substringBefore(':').contains("QUOTED-PRINTABLE", ignoreCase = true)
            ) {
                lines[lines.size - 1] = previous.dropLast(1) + line
            } else {
                lines.add(line)
            }
        }
        return lines
    }

    /** One `NAME;PARAM=VALUE:value` line of a vCard or iCalendar object. */
    data class ContentLine(val name: String, val params: Map<String, String>, val types: Set<String>, val value: String)

    fun parseContentLine(line: String): ContentLine? {
        var inQuotes = false
        var colon = -1
        for (i in line.indices) {
            val c = line[i]
            if (c == '"') {
                inQuotes = !inQuotes
            } else if (c == ':' && !inQuotes) {
                colon = i
                break
            }
        }
        if (colon <= 0) return null
        val head = line.substring(0, colon)
        val value = line.substring(colon + 1)
        val parts = head.split(';')
        val name = parts[0].substringAfterLast('.').trim().uppercase()
        if (name.isEmpty()) return null
        val params = LinkedHashMap<String, String>()
        val types = LinkedHashSet<String>()
        for (part in parts.drop(1)) {
            val eq = part.indexOf('=')
            if (eq < 0) {
                val bare = part.trim().uppercase()
                if (bare.isNotEmpty()) types.add(bare)
                continue
            }
            val key = part.substring(0, eq).trim().uppercase()
            val paramValue = part.substring(eq + 1).trim().trim('"')
            params[key] = paramValue
            if (key == "TYPE") paramValue.split(',').forEach { types.add(it.trim().uppercase()) }
        }
        return ContentLine(name, params, types, value)
    }

    /** Undoes vCard/iCalendar text escapes: `\n`, `\,`, `\;`, `\\` (and any other escaped character). */
    fun unescapeText(s: String): String {
        if (s.indexOf('\\') < 0) return s
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                val next = s[i + 1]
                sb.append(if (next == 'n' || next == 'N') '\n' else next)
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    /** Splits a structured value (vCard N or ADR) at unescaped `;`, then unescapes each part. */
    fun splitStructured(s: String): List<String> {
        val parts = ArrayList<String>()
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                sb.append(c).append(s[i + 1])
                i += 2
                continue
            }
            if (c == ';') {
                parts.add(sb.toString())
                sb.setLength(0)
            } else {
                sb.append(c)
            }
            i++
        }
        parts.add(sb.toString())
        return parts.map { unescapeText(it) }
    }

    /** Decodes quoted-printable (`=XX`, soft line breaks) in [charsetName], UTF-8 by default. */
    fun decodeQuotedPrintable(s: String, charsetName: String?): String {
        val charset = try {
            if (charsetName.isNullOrBlank()) Charsets.UTF_8 else Charset.forName(charsetName)
        } catch (e: IllegalArgumentException) {
            Charsets.UTF_8
        }
        val out = ByteArrayOutputStream(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '=' && i + 2 < s.length && hexValue(s[i + 1]) >= 0 && hexValue(s[i + 2]) >= 0) {
                out.write(hexValue(s[i + 1]) * 16 + hexValue(s[i + 2]))
                i += 3
            } else if (c == '=' && i == s.length - 1) {
                i++
            } else {
                val bytes = c.toString().toByteArray(charset)
                out.write(bytes, 0, bytes.size)
                i++
            }
        }
        return String(out.toByteArray(), charset)
    }

    /** Lowercase hex of [bytes]. */
    fun toHex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            sb.append("0123456789abcdef"[v shr 4]).append("0123456789abcdef"[v and 0x0F])
        }
        return sb.toString()
    }
}
