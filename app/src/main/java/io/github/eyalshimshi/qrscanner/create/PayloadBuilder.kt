package io.github.eyalshimshi.qrscanner.create

import io.github.eyalshimshi.qrscanner.content.WifiSecurity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Turns the editor's fields into a code's payload (SPEC-04 §4). Every payload here is read back by
 * the parsers in `content/`; the unit tests check both directions.
 */
object PayloadBuilder {

    private const val CRLF = "\r\n"
    private val UTC_STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
    private val DATE: DateTimeFormatter = DateTimeFormatter.BASIC_ISO_DATE

    /** Builds [template]'s payload from [values], or explains what's missing or wrong. */
    fun build(template: Template, values: Map<String, String>, zone: ZoneId = ZoneId.systemDefault()): InputCheck {
        fun v(key: String) = values[key].orEmpty()
        return when (template) {
            Template.TEXT -> if (v(Field.TEXT).isEmpty()) InputCheck.EMPTY else InputCheck.ok(v(Field.TEXT))
            Template.LINK -> {
                val url = v(Field.URL).trim()
                if (url.isEmpty()) InputCheck.EMPTY else InputCheck.ok(link(url))
            }
            Template.WIFI -> {
                val ssid = v(Field.SSID)
                val security = securityOf(v(Field.SECURITY))
                val password = v(Field.PASSWORD)
                when {
                    ssid.isEmpty() -> InputCheck.EMPTY
                    (security == WifiSecurity.WPA || security == WifiSecurity.WPA3) && password.length !in 8..63 ->
                        InputCheck.error(Field.PASSWORD, InputError.WIFI_PASSWORD_LENGTH)
                    security == WifiSecurity.WEP && password.isEmpty() -> InputCheck.error(Field.PASSWORD, InputError.REQUIRED)
                    else -> InputCheck.ok(wifi(ssid, password, security, v(Field.HIDDEN) == "true"))
                }
            }
            Template.CONTACT -> {
                val any = listOf(Field.FIRST_NAME, Field.LAST_NAME, Field.PHONE, Field.EMAIL, Field.COMPANY, Field.WEBSITE)
                    .any { v(it).isNotBlank() }
                if (!any) {
                    InputCheck.EMPTY
                } else {
                    InputCheck.ok(
                        vcard(
                            firstName = v(Field.FIRST_NAME),
                            lastName = v(Field.LAST_NAME),
                            phone = v(Field.PHONE),
                            email = v(Field.EMAIL),
                            company = v(Field.COMPANY),
                            jobTitle = v(Field.JOB_TITLE),
                            address = v(Field.ADDRESS),
                            website = v(Field.WEBSITE),
                            note = v(Field.NOTE),
                        ),
                    )
                }
            }
            Template.EMAIL -> if (v(Field.TO).isBlank()) InputCheck.EMPTY else InputCheck.ok(mailto(v(Field.TO), v(Field.SUBJECT), v(Field.BODY)))
            Template.PHONE -> if (v(Field.NUMBER).isBlank()) InputCheck.EMPTY else InputCheck.ok(tel(v(Field.NUMBER)))
            Template.SMS -> if (v(Field.NUMBER).isBlank()) InputCheck.EMPTY else InputCheck.ok(sms(v(Field.NUMBER), v(Field.MESSAGE)))
            Template.PLACE -> {
                val latText = v(Field.LATITUDE).trim().replace(',', '.')
                val lonText = v(Field.LONGITUDE).trim().replace(',', '.')
                val lat = latText.toDoubleOrNull()
                val lon = lonText.toDoubleOrNull()
                when {
                    latText.isEmpty() && lonText.isEmpty() -> InputCheck.EMPTY
                    lat == null || lat !in -90.0..90.0 -> InputCheck.error(Field.LATITUDE, InputError.LATITUDE)
                    lon == null || lon !in -180.0..180.0 -> InputCheck.error(Field.LONGITUDE, InputError.LONGITUDE)
                    else -> InputCheck.ok(geo(latText, lonText, v(Field.LABEL)))
                }
            }
            Template.EVENT -> {
                val start = v(Field.START).toLongOrNull()
                val end = v(Field.END).toLongOrNull()
                val allDay = v(Field.ALL_DAY) == "true"
                when {
                    v(Field.TITLE).isBlank() || start == null -> InputCheck.EMPTY
                    end != null && end < start -> InputCheck.error(Field.END, InputError.END_BEFORE_START)
                    else -> InputCheck.ok(event(v(Field.TITLE), start, end, allDay, v(Field.LOCATION), v(Field.DESCRIPTION), zone))
                }
            }
            else -> BarcodeInput.check(template.format, v(Field.CONTENT))
        }
    }

    fun securityOf(value: String): WifiSecurity = WifiSecurity.entries.firstOrNull { it.name == value } ?: WifiSecurity.WPA

    fun link(url: String): String {
        val trimmed = url.trim()
        val hasScheme = Regex("""^[a-zA-Z][a-zA-Z0-9+.\-]*:""").containsMatchIn(trimmed)
        return if (hasScheme) trimmed else "https://$trimmed"
    }

    fun wifi(ssid: String, password: String, security: WifiSecurity, hidden: Boolean): String {
        val type = when (security) {
            WifiSecurity.OPEN -> "nopass"
            WifiSecurity.WPA3 -> "SAE"
            WifiSecurity.WEP -> "WEP"
            else -> "WPA"
        }
        val sb = StringBuilder("WIFI:T:").append(type).append(";S:").append(escapeWifi(ssid)).append(';')
        if (security != WifiSecurity.OPEN && password.isNotEmpty()) sb.append("P:").append(escapeWifi(password)).append(';')
        if (hidden) sb.append("H:true;")
        return sb.append(';').toString()
    }

    private fun escapeWifi(s: String): String = buildString {
        for (c in s) {
            if (c == '\\' || c == ';' || c == ',' || c == ':' || c == '"') append('\\')
            append(c)
        }
    }

    fun vcard(
        firstName: String,
        lastName: String,
        phone: String,
        email: String,
        company: String,
        jobTitle: String,
        address: String,
        website: String,
        note: String,
    ): String {
        val first = firstName.trim()
        val last = lastName.trim()
        val lines = ArrayList<String>()
        lines.add("BEGIN:VCARD")
        lines.add("VERSION:3.0")
        lines.add("N:${escapeText(last)};${escapeText(first)};;;")
        lines.add("FN:" + escapeText(listOf(first, last).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { company.trim() }))
        if (company.isNotBlank()) lines.add("ORG:" + escapeText(company.trim()))
        if (jobTitle.isNotBlank()) lines.add("TITLE:" + escapeText(jobTitle.trim()))
        if (phone.isNotBlank()) lines.add("TEL;TYPE=CELL:" + escapeText(phone.trim()))
        if (email.isNotBlank()) lines.add("EMAIL:" + escapeText(email.trim()))
        if (address.isNotBlank()) lines.add("ADR;TYPE=WORK:;;" + escapeText(address.trim()) + ";;;;")
        if (website.isNotBlank()) lines.add("URL:" + escapeText(website.trim()))
        if (note.isNotBlank()) lines.add("NOTE:" + escapeText(note.trim()))
        lines.add("END:VCARD")
        return lines.joinToString(CRLF)
    }

    /** vCard and iCalendar TEXT escaping. */
    fun escapeText(s: String): String = s
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\r\n", "\\n")
        .replace("\n", "\\n")
        .replace("\r", "\\n")

    fun mailto(to: String, subject: String, body: String): String {
        val recipients = to.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(",") { percentEncode(it, keep = "@") }
        val query = listOfNotNull(
            subject.takeIf { it.isNotEmpty() }?.let { "subject=" + percentEncode(it) },
            body.takeIf { it.isNotEmpty() }?.let { "body=" + percentEncode(it) },
        )
        return "mailto:" + recipients + if (query.isEmpty()) "" else "?" + query.joinToString("&")
    }

    fun tel(number: String): String = "tel:" + number.filterNot { it.isWhitespace() }

    fun sms(number: String, message: String): String = "SMSTO:" + number.filterNot { it.isWhitespace() } + ":" + message

    fun geo(latitude: String, longitude: String, label: String): String {
        val coordinates = "$latitude,$longitude"
        return if (label.isBlank()) "geo:$coordinates" else "geo:$coordinates?q=$coordinates(" + percentEncode(label.trim()) + ")"
    }

    fun event(title: String, start: Long, end: Long?, allDay: Boolean, location: String, description: String, zone: ZoneId): String {
        val lines = ArrayList<String>()
        lines.add("BEGIN:VEVENT")
        lines.add("SUMMARY:" + escapeText(title.trim()))
        if (allDay) {
            val startDate = Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
            val lastDate = end?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }?.takeIf { !it.isBefore(startDate) } ?: startDate
            lines.add("DTSTART;VALUE=DATE:" + DATE.format(startDate))
            lines.add("DTEND;VALUE=DATE:" + DATE.format(lastDate.plusDays(1)))
        } else {
            lines.add("DTSTART:" + UTC_STAMP.format(Instant.ofEpochMilli(start)))
            lines.add("DTEND:" + UTC_STAMP.format(Instant.ofEpochMilli(end ?: (start + HOUR_MS))))
        }
        if (location.isNotBlank()) lines.add("LOCATION:" + escapeText(location.trim()))
        if (description.isNotBlank()) lines.add("DESCRIPTION:" + escapeText(description.trim()))
        lines.add("END:VEVENT")
        return lines.joinToString(CRLF)
    }

    /** RFC 3986: keeps unreserved characters (and [keep]); encodes the rest as UTF-8 `%XX`. */
    fun percentEncode(s: String, keep: String = ""): String {
        val sb = StringBuilder(s.length)
        for (b in s.toByteArray(Charsets.UTF_8)) {
            val c = (b.toInt() and 0xFF).toChar()
            if (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '-' || c == '.' || c == '_' || c == '~' || (c.code < 128 && c in keep)) {
                sb.append(c)
            } else {
                sb.append('%').append(String.format(java.util.Locale.ROOT, "%02X", b.toInt() and 0xFF))
            }
        }
        return sb.toString()
    }

    /** The date (in [zone]) at the start of the day after [millis]: the usual all-day end. */
    fun nextDayStart(millis: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun dateOf(millis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    private const val HOUR_MS = 60L * 60 * 1000
}
