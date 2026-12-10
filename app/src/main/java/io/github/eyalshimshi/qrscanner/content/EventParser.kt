package io.github.eyalshimshi.qrscanner.content

import java.time.DateTimeException
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** iCalendar `VEVENT` codes (SPEC-04 §3). Times become epoch milliseconds. */
object EventParser {

    private val DATE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private const val DAY_MS = 24L * 60 * 60 * 1000
    private val WEEKS = Regex("""^P(\d+)W$""", RegexOption.IGNORE_CASE)

    fun parse(text: String, zone: ZoneId = ZoneId.systemDefault()): EventContent? {
        val start = text.trimStart()
        if (!start.startsWith("BEGIN:VEVENT", ignoreCase = true) && !start.startsWith("BEGIN:VCALENDAR", ignoreCase = true)) {
            return null
        }
        var inEvent = false
        var found = false
        var summary: String? = null
        var location: String? = null
        var description: String? = null
        var begin: EventTime? = null
        var end: EventTime? = null
        var duration: String? = null
        for (line in Fields.unfold(text)) {
            val contentLine = Fields.parseContentLine(line) ?: continue
            val value = contentLine.value.trim()
            if (contentLine.name == "BEGIN" && value.equals("VEVENT", ignoreCase = true)) {
                inEvent = true
                found = true
                continue
            }
            if (contentLine.name == "END" && value.equals("VEVENT", ignoreCase = true)) {
                if (inEvent) break
                continue
            }
            if (!inEvent) continue
            when (contentLine.name) {
                "SUMMARY" -> summary = Fields.unescapeText(value)
                "LOCATION" -> location = Fields.unescapeText(value)
                "DESCRIPTION" -> description = Fields.unescapeText(value)
                "DTSTART" -> begin = parseTime(contentLine, zone)
                "DTEND" -> end = parseTime(contentLine, zone)
                "DURATION" -> duration = value
            }
        }
        if (!found) return null
        if (begin == null && summary.isNullOrBlank()) return null
        val first = begin
        if (end == null && first != null) {
            end = duration?.let { addDuration(first, it) } ?: if (first.allDay) EventTime(first.epochMillis + DAY_MS, true) else null
        }
        return EventContent(
            summary = summary?.takeIf { it.isNotBlank() },
            start = begin,
            end = end,
            location = location?.takeIf { it.isNotBlank() },
            description = description?.takeIf { it.isNotBlank() },
        )
    }

    internal fun parseTime(line: Fields.ContentLine, zone: ZoneId): EventTime? {
        val value = line.value.trim()
        val isDate = line.params["VALUE"].equals("DATE", ignoreCase = true) || (value.length == 8 && value.all { it in '0'..'9' })
        return try {
            if (isDate) {
                val date = LocalDate.parse(value.take(8), DateTimeFormatter.BASIC_ISO_DATE)
                EventTime(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), allDay = true)
            } else {
                val utc = value.endsWith("Z", ignoreCase = true)
                var core = value.removeSuffix("Z").removeSuffix("z")
                // Some generators leave out the seconds (yyyyMMddTHHmm).
                if (core.substringAfter('T', "").length == 4) core += "00"
                val local = LocalDateTime.parse(core.take(15), DATE_TIME)
                val tz = line.params["TZID"]?.trim('"', '/', ' ')?.let { id ->
                    try {
                        ZoneId.of(id)
                    } catch (e: DateTimeException) {
                        null
                    }
                }
                val instant = when {
                    utc -> local.toInstant(ZoneOffset.UTC)
                    tz != null -> local.atZone(tz).toInstant()
                    else -> local.atZone(zone).toInstant()
                }
                EventTime(instant.toEpochMilli(), allDay = false)
            }
        } catch (e: DateTimeException) {
            null
        }
    }

    private fun addDuration(start: EventTime, value: String): EventTime? {
        val weeks = WEEKS.find(value)?.groupValues?.get(1)?.toLongOrNull()
        val millis = if (weeks != null) {
            weeks * 7 * DAY_MS
        } else {
            try {
                Duration.parse(value).toMillis()
            } catch (e: DateTimeException) {
                return null
            } catch (e: ArithmeticException) {
                return null
            }
        }
        return EventTime(start.epochMillis + millis, start.allDay)
    }
}
