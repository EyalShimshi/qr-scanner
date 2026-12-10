package io.github.eyalshimshi.qrscanner.content

/** `WIFI:` network codes and `DPP:` (Wi-Fi Easy Connect) device codes (SPEC-04 §3). */
object WifiParser {

    fun parse(text: String): WifiContent? {
        if (!text.startsWith("WIFI:", ignoreCase = true)) return null
        val fields = Fields.splitKeyValues(text.substring(5))
        fun field(key: String): String? = fields.firstOrNull { it.first == key }?.second

        val ssid = field("S")?.let(Fields::stripQuotes) ?: return null
        if (ssid.isEmpty()) return null
        val password = field("P")?.let(Fields::stripQuotes)?.takeIf { it.isNotEmpty() }
        val type = field("T")?.trim()?.uppercase().orEmpty()
        val eap = field("E")?.trim()?.takeIf { it.isNotEmpty() }
        var security = when {
            eap != null || type.contains("EAP") -> WifiSecurity.ENTERPRISE
            type == "SAE" || type == "WPA3" -> WifiSecurity.WPA3
            type.startsWith("WPA") -> WifiSecurity.WPA
            type == "WEP" -> WifiSecurity.WEP
            type == "NOPASS" -> WifiSecurity.OPEN
            password == null -> WifiSecurity.OPEN
            // A password without a type: WPA/WPA2 is by far the likeliest.
            else -> WifiSecurity.WPA
        }
        // WPA3 specification: R (transition disable) with bit 0 set means WPA3-Personal only.
        val transitionDisable = field("R")?.trim()?.toIntOrNull(16)
        if (security == WifiSecurity.WPA && transitionDisable != null && (transitionDisable and 1) == 1) {
            security = WifiSecurity.WPA3
        }
        val hidden = field("H")?.trim()?.equals("true", ignoreCase = true) == true
        return WifiContent(
            ssid = ssid,
            password = if (security == WifiSecurity.OPEN) null else password,
            security = security,
            hidden = hidden,
            eapMethod = eap,
            identity = if (security == WifiSecurity.ENTERPRISE) (field("I") ?: field("A"))?.takeIf { it.isNotBlank() } else null,
        )
    }

    fun parseDpp(text: String): WifiDeviceContent? {
        if (!text.startsWith("DPP:")) return null
        val fields = Fields.splitKeyValues(text.substring(4))
        if (fields.none { it.first == "K" && it.second.isNotBlank() }) return null
        val name = fields.firstOrNull { it.first == "I" }?.second?.trim()?.takeIf { it.isNotEmpty() }
        return WifiDeviceContent(text, name)
    }
}
