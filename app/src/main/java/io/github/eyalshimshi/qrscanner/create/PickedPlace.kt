package io.github.eyalshimshi.qrscanner.create

import java.util.Locale

/** A place chosen on the map for Create → Place (SPEC.md D-31). */
data class PickedPlace(val latitude: Double, val longitude: Double, val name: String?) {

    /** The editor's Place fields; the name only when the map knew one. */
    fun toFields(): Map<String, String> {
        val fields = mutableMapOf(Field.LATITUDE to format(latitude), Field.LONGITUDE to format(longitude))
        if (!name.isNullOrBlank()) fields[Field.LABEL] = name.trim()
        return fields
    }

    companion object {
        /** Six decimals (about 10 cm), without trailing zeros, in Latin digits for every language. */
        fun format(value: Double): String = String.format(Locale.US, "%.6f", value).trimEnd('0').trimEnd('.')
    }
}
