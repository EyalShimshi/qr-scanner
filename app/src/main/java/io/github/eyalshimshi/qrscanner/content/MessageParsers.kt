package io.github.eyalshimshi.qrscanner.content

/** Email, SMS, phone and place codes (SPEC-04 §3). */
object MessageParsers {

    private val COORDINATES_WITH_LABEL = Regex("""^\s*(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)\s*(?:\((.*)\))?\s*$""")

    fun parseMailto(text: String): EmailContent? {
        if (!text.startsWith("mailto:", ignoreCase = true)) return null
        val rest = text.substring(7)
        val query = Fields.parseQuery(rest.substringAfter('?', ""))
        val to = addresses(Fields.percentDecode(rest.substringBefore('?'))) + addresses(query["to"])
        val subject = query["subject"]?.takeIf { it.isNotBlank() }
        val body = query["body"]?.takeIf { it.isNotBlank() }
        if (to.isEmpty() && subject == null && body == null) return null
        return EmailContent(to, addresses(query["cc"]), addresses(query["bcc"]), subject, body)
    }

    fun parseMatmsg(text: String): EmailContent? {
        if (!text.startsWith("MATMSG:", ignoreCase = true)) return null
        val fields = Fields.splitKeyValues(text.substring(7))
        fun one(key: String) = fields.firstOrNull { it.first == key }?.second?.trim()?.takeIf { it.isNotEmpty() }
        val to = addresses(one("TO"))
        val subject = one("SUB")
        val body = one("BODY")
        if (to.isEmpty() && subject == null && body == null) return null
        return EmailContent(to, emptyList(), emptyList(), subject, body)
    }

    private fun addresses(value: String?): List<String> =
        value?.split(',', ';')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()

    fun parseSms(text: String): SmsContent? {
        val lower = text.lowercase()
        return when {
            lower.startsWith("smsto:") || lower.startsWith("mmsto:") -> {
                val rest = text.substring(6)
                val number = rest.substringBefore(':').trim()
                val body = rest.substringAfter(':', "").takeIf { it.isNotEmpty() }
                if (number.isEmpty() && body == null) null else SmsContent(number, body)
            }
            lower.startsWith("sms:") || lower.startsWith("mms:") -> {
                val rest = text.substring(4)
                val end = rest.indexOfFirst { it == '?' || it == '&' || it == ';' }
                var number = if (end < 0) rest else rest.substring(0, end)
                var body = if (end < 0) null else Fields.parseQuery(rest.substring(end + 1).trimStart('?', ';'))["body"]
                // ZXing also writes "sms:number:body".
                if (body == null && number.contains(':')) {
                    body = number.substringAfter(':')
                    number = number.substringBefore(':')
                }
                number = Fields.percentDecode(number).trim()
                if (number.isEmpty() && body.isNullOrEmpty()) null else SmsContent(number, body?.takeIf { it.isNotEmpty() })
            }
            else -> null
        }
    }

    fun parseTel(text: String): PhoneContent? {
        if (!text.startsWith("tel:", ignoreCase = true)) return null
        val number = Fields.percentDecode(text.substring(4)).trim()
        return if (number.isEmpty()) null else PhoneContent(number)
    }

    fun parseGeo(text: String): GeoContent? {
        if (!text.startsWith("geo:", ignoreCase = true)) return null
        val rest = text.substring(4)
        val coordinates = rest.substringBefore('?').substringBefore(';').split(',').map { it.trim().toDoubleOrNull() }
        var latitude = coordinates.getOrNull(0)
        var longitude = coordinates.getOrNull(1)
        var query = Fields.parseQuery(rest.substringAfter('?', ""), plusAsSpace = true)["q"]?.trim()?.takeIf { it.isNotEmpty() }
        var label: String? = null
        val labelled = query?.let { COORDINATES_WITH_LABEL.find(it) }
        if (labelled != null) {
            // geo:0,0?q=lat,lon(Label): the query holds the real place.
            latitude = labelled.groupValues[1].toDoubleOrNull()
            longitude = labelled.groupValues[2].toDoubleOrNull()
            label = labelled.groupValues[3].trim().takeIf { it.isNotEmpty() }
            query = null
        }
        val valid = latitude != null && longitude != null && latitude in -90.0..90.0 && longitude in -180.0..180.0
        val searchOnly = valid && latitude == 0.0 && longitude == 0.0 && query != null
        if (!valid && query == null) return null
        return GeoContent(
            latitude = if (valid && !searchOnly) latitude else null,
            longitude = if (valid && !searchOnly) longitude else null,
            label = label,
            query = query,
        )
    }
}
