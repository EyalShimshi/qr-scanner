package io.github.eyalshimshi.qrscanner.content

/** Contact cards: vCard 2.1–4.0, MECARD and BIZCARD (SPEC-04 §3). */
object ContactParser {

    fun parse(text: String): ContactContent? = when {
        text.startsWith("MECARD:", ignoreCase = true) -> parseMecard(text)
        text.startsWith("BIZCARD:", ignoreCase = true) -> parseBizcard(text)
        text.startsWith("BEGIN:VCARD", ignoreCase = true) -> parseVcard(text)
        else -> null
    }

    private fun parseMecard(text: String): ContactContent? {
        val fields = Fields.splitKeyValues(text.substring(7))
        fun all(key: String) = fields.filter { it.first == key }.map { it.second.trim() }.filter { it.isNotEmpty() }
        val name = all("N").firstOrNull()?.let { raw ->
            val parts = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size >= 2) "${parts[1]} ${parts[0]}" else parts.firstOrNull()
        } ?: all("NICKNAME").firstOrNull()
        val addresses = all("ADR").map { address ->
            address.split(',').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ")
        }.filter { it.isNotEmpty() }
        return contactOrNull(
            name = name,
            organization = all("ORG").firstOrNull(),
            title = null,
            phones = all("TEL"),
            emails = all("EMAIL"),
            addresses = addresses,
            urls = all("URL"),
            note = all("NOTE").firstOrNull(),
            birthday = all("BDAY").firstOrNull(),
        )
    }

    private fun parseBizcard(text: String): ContactContent? {
        val fields = Fields.splitKeyValues(text.substring(8))
        fun one(key: String) = fields.firstOrNull { it.first == key }?.second?.trim()?.takeIf { it.isNotEmpty() }
        val name = listOfNotNull(one("N"), one("X")).joinToString(" ").ifBlank { null }
        return contactOrNull(
            name = name,
            organization = one("C"),
            title = one("T"),
            phones = listOfNotNull(one("B"), one("M"), one("F")),
            emails = listOfNotNull(one("E")),
            addresses = listOfNotNull(one("A")),
            urls = emptyList(),
            note = null,
            birthday = null,
        )
    }

    private fun parseVcard(text: String): ContactContent? {
        var formattedName: String? = null
        var structuredName: String? = null
        var organization: String? = null
        var title: String? = null
        var note: String? = null
        var birthday: String? = null
        val phones = ArrayList<String>()
        val emails = ArrayList<String>()
        val addresses = ArrayList<String>()
        val urls = ArrayList<String>()
        for (line in Fields.unfoldVcard(text)) {
            val contentLine = Fields.parseContentLine(line) ?: continue
            val value = decodeValue(contentLine)
            when (contentLine.name) {
                "FN" -> formattedName = Fields.unescapeText(value).trim()
                "N" -> {
                    val parts = Fields.splitStructured(value)
                    // family;given;additional;prefix;suffix → prefix given additional family suffix
                    structuredName = listOf(3, 1, 2, 0, 4)
                        .mapNotNull { parts.getOrNull(it)?.trim() }
                        .filter { it.isNotEmpty() }
                        .joinToString(" ")
                }
                "ORG" -> organization = Fields.splitStructured(value).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ")
                "TITLE" -> title = Fields.unescapeText(value).trim()
                "TEL" -> phones.add(Fields.unescapeText(value).trim().removePrefix("tel:").removePrefix("TEL:"))
                "EMAIL" -> emails.add(Fields.unescapeText(value).trim().removePrefix("mailto:"))
                "ADR" -> addresses.add(Fields.splitStructured(value).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", "))
                "URL" -> urls.add(Fields.unescapeText(value).trim())
                "NOTE" -> note = Fields.unescapeText(value).trim()
                "BDAY" -> birthday = value.trim()
                "END" -> if (value.trim().equals("VCARD", ignoreCase = true)) break
            }
        }
        val name = formattedName?.takeIf { it.isNotEmpty() } ?: structuredName?.takeIf { it.isNotEmpty() }
        return contactOrNull(
            name = name,
            organization = organization?.takeIf { it.isNotEmpty() },
            title = title?.takeIf { it.isNotEmpty() },
            phones = phones.filter { it.isNotBlank() },
            emails = emails.filter { it.isNotBlank() },
            addresses = addresses.filter { it.isNotBlank() },
            urls = urls.filter { it.isNotBlank() },
            note = note?.takeIf { it.isNotEmpty() },
            birthday = birthday?.takeIf { it.isNotEmpty() },
        )
    }

    private fun decodeValue(line: Fields.ContentLine): String {
        val quotedPrintable = line.params["ENCODING"].equals("QUOTED-PRINTABLE", ignoreCase = true) ||
            "QUOTED-PRINTABLE" in line.types
        return if (quotedPrintable) Fields.decodeQuotedPrintable(line.value, line.params["CHARSET"]) else line.value
    }

    private fun contactOrNull(
        name: String?,
        organization: String?,
        title: String?,
        phones: List<String>,
        emails: List<String>,
        addresses: List<String>,
        urls: List<String>,
        note: String?,
        birthday: String?,
    ): ContactContent? {
        val empty = name.isNullOrBlank() && organization.isNullOrBlank() && phones.isEmpty() && emails.isEmpty() &&
            addresses.isEmpty() && urls.isEmpty() && note.isNullOrBlank()
        if (empty) return null
        return ContactContent(name, organization, title, phones, emails, addresses, urls, note, birthday)
    }
}
