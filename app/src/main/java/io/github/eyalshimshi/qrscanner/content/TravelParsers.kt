package io.github.eyalshimshi.qrscanner.content

import java.time.LocalDate

/** Boarding passes (IATA BCBP) and North American driver's licences (AAMVA) (SPEC-04 §3). */
object TravelParsers {

    private val ELEMENT = Regex("""^(D[A-Z]{2})(.*)$""")
    private val SUBFILE_START = Regex("""(?:DL|ID)(D[A-Z]{2})(.*)$""")

    fun parseBoardingPass(text: String): BoardingPassContent? {
        if (text.length < 60 || text[0] != 'M' || text[1] !in '1'..'9') return null
        if (text[22] != 'E' && text[22] != ' ') return null
        val from = text.substring(30, 33)
        val to = text.substring(33, 36)
        if (!from.all { it in 'A'..'Z' } || !to.all { it in 'A'..'Z' }) return null
        val name = text.substring(2, 22).trim()
        val passenger = if ('/' in name) {
            "${name.substringAfter('/').trim()} ${name.substringBefore('/').trim()}".trim()
        } else {
            name
        }
        return BoardingPassContent(
            passenger = passenger,
            pnr = text.substring(23, 30).trim(),
            from = from,
            to = to,
            carrier = text.substring(36, 39).trim(),
            flight = text.substring(39, 44).trim().trimStart('0').ifEmpty { "0" },
            dayOfYear = text.substring(44, 47).trim().toIntOrNull()?.takeIf { it in 1..366 },
            compartment = text.substring(47, 48).trim().takeIf { it.isNotEmpty() },
            seat = text.substring(48, 52).trim().trimStart('0').takeIf { it.isNotEmpty() },
            legs = text[1] - '0',
        )
    }

    /** The date of a boarding pass's day of the year, in the year that puts it closest to [today]. */
    fun dateOfDay(dayOfYear: Int, today: LocalDate): LocalDate? {
        val candidates = listOf(today.year - 1, today.year, today.year + 1).mapNotNull { year ->
            if (dayOfYear > LocalDate.of(year, 12, 31).dayOfYear) null else LocalDate.ofYearDay(year, dayOfYear)
        }
        return candidates.minByOrNull { kotlin.math.abs(it.toEpochDay() - today.toEpochDay()) }
    }

    fun parseDriverLicense(text: String): DriverLicenseContent? {
        if (!text.startsWith("@") || (!text.contains("ANSI ") && !text.contains("AAMVA"))) return null
        val fields = HashMap<String, String>()
        for (line in text.replace("\r", "\n").split('\n')) {
            val element = ELEMENT.find(line) ?: SUBFILE_START.find(line)
            if (element != null) {
                val code = element.groupValues[1]
                val value = element.groupValues[2].trim()
                if (code !in fields && value.isNotEmpty() && value != "NONE" && value != "unavl") fields[code] = value
            }
        }
        val known = listOf("DAQ", "DCS", "DAC", "DBB", "DBA").count { it in fields }
        if (known < 2) return null
        val firstName = fields["DAC"] ?: fields["DCT"]?.substringBefore(',')?.trim()
        val canadian = fields["DCG"] == "CAN"
        return DriverLicenseContent(
            firstName = firstName,
            lastName = fields["DCS"],
            number = fields["DAQ"],
            birthDate = fields["DBB"]?.let { formatDate(it, canadian) },
            expiry = fields["DBA"]?.let { formatDate(it, canadian) },
            region = fields["DAJ"],
        )
    }

    /** AAMVA dates: MMDDCCYY in the US, CCYYMMDD in Canada. Returns ISO yyyy-MM-dd when it makes sense. */
    internal fun formatDate(value: String, canadian: Boolean): String {
        if (value.length != 8 || !value.all { it in '0'..'9' }) return value
        // A US date starts with its month (01–12), so a leading 19 or 20 can only be a year.
        val century = value.substring(0, 2)
        val yearFirst = canadian || century == "19" || century == "20"
        return if (yearFirst) {
            "${value.substring(0, 4)}-${value.substring(4, 6)}-${value.substring(6, 8)}"
        } else {
            "${value.substring(4, 8)}-${value.substring(0, 2)}-${value.substring(2, 4)}"
        }
    }
}
