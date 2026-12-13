package io.github.eyalshimshi.qrscanner.create

import io.github.eyalshimshi.qrscanner.content.WifiSecurity

/** Reading the connected Wi-Fi network for Create → Wi-Fi (SPEC.md D-30): the parts that don't need Android. */
object CurrentNetwork {

    /** Android's name for an SSID it won't tell (no location access, or location off). */
    const val UNKNOWN_SSID = "<unknown ssid>"

    /**
     * The network name from `WifiInfo.getSSID()`: UTF-8 names come in double quotes. Null when Android
     * hides it, or when it isn't text (Android gives such names as hex digits).
     */
    fun ssid(raw: String?): String? {
        if (raw == null || raw == UNKNOWN_SSID) return null
        if (raw.length >= 2 && raw.startsWith('"') && raw.endsWith('"')) return raw.substring(1, raw.length - 1).takeIf { it.isNotEmpty() }
        return null
    }

    /**
     * The security to put in the code, from a scan result's capabilities ("[WPA2-PSK-CCMP][RSN-SAE-CCMP]…").
     * A network that takes both WPA2 and WPA3 gets WPA, which every phone can join; enterprise
     * networks (EAP) get WPA, the closest the editor has; Enhanced Open (OWE) has no password.
     */
    fun securityFromCapabilities(capabilities: String): WifiSecurity {
        val caps = capabilities.uppercase()
        return when {
            caps.contains("SAE") && !caps.contains("PSK") -> WifiSecurity.WPA3
            caps.contains("PSK") || caps.contains("EAP") -> WifiSecurity.WPA
            caps.contains("WEP") -> WifiSecurity.WEP
            caps.contains("OWE") -> WifiSecurity.OPEN
            caps.contains("WPA") || caps.contains("RSN") -> WifiSecurity.WPA
            else -> WifiSecurity.OPEN
        }
    }

    /** The security from `WifiInfo.getCurrentSecurityType()` (Android 12+), or null when it's unknown. */
    fun securityFromType(type: Int): WifiSecurity? = when (type) {
        SECURITY_TYPE_OPEN, SECURITY_TYPE_OWE -> WifiSecurity.OPEN
        SECURITY_TYPE_WEP -> WifiSecurity.WEP
        SECURITY_TYPE_SAE -> WifiSecurity.WPA3
        SECURITY_TYPE_PSK, SECURITY_TYPE_EAP, SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT, SECURITY_TYPE_WAPI_PSK,
        SECURITY_TYPE_WAPI_CERT, SECURITY_TYPE_EAP_WPA3_ENTERPRISE -> WifiSecurity.WPA
        else -> null
    }

    // WifiInfo.SECURITY_TYPE_* (Android 12), copied so this stays testable without Android.
    const val SECURITY_TYPE_OPEN = 0
    const val SECURITY_TYPE_WEP = 1
    const val SECURITY_TYPE_PSK = 2
    const val SECURITY_TYPE_EAP = 3
    const val SECURITY_TYPE_SAE = 4
    const val SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT = 5
    const val SECURITY_TYPE_OWE = 6
    const val SECURITY_TYPE_WAPI_PSK = 7
    const val SECURITY_TYPE_WAPI_CERT = 8
    const val SECURITY_TYPE_EAP_WPA3_ENTERPRISE = 9
}
