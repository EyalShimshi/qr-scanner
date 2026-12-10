package io.github.eyalshimshi.qrscanner.content

/** Authenticator setups, passkey sign-ins, Matter, EU health certificates and app-store links. */
object OtherParsers {

    private val MATTER_CHARS = Regex("""^[0-9A-Z.\-]+$""")

    fun parseOtp(text: String): OtpContent? {
        val lower = text.lowercase()
        if (lower.startsWith("otpauth-migration://")) return OtpContent("migration", null, null, null, null, isMigration = true)
        if (!lower.startsWith("otpauth://")) return null
        val rest = text.substring(10)
        val type = rest.substringBefore('/').lowercase()
        if (type != "totp" && type != "hotp") return null
        val label = Fields.percentDecode(rest.substringAfter('/', "").substringBefore('?')).trim()
        val query = Fields.parseQuery(rest.substringAfter('?', ""))
        if (query["secret"].isNullOrBlank()) return null
        val labelIssuer = if (':' in label) label.substringBefore(':').trim() else null
        val account = (if (':' in label) label.substringAfter(':') else label).trim()
        return OtpContent(
            type = type,
            issuer = query["issuer"]?.trim()?.takeIf { it.isNotEmpty() } ?: labelIssuer?.takeIf { it.isNotEmpty() },
            account = account.takeIf { it.isNotEmpty() },
            digits = query["digits"]?.toIntOrNull(),
            period = query["period"]?.toIntOrNull(),
            isMigration = false,
        )
    }

    fun parsePasskey(text: String): PasskeyContent? {
        if (!text.startsWith("FIDO:/", ignoreCase = true)) return null
        val digits = text.substring(6)
        return if (digits.length >= 10 && digits.all { it in '0'..'9' }) PasskeyContent(text) else null
    }

    fun parseMatter(text: String): MatterContent? {
        if (!text.startsWith("MT:")) return null
        val payload = text.substring(3)
        return if (payload.length >= 11 && MATTER_CHARS.matches(payload)) MatterContent(text) else null
    }

    fun parseHealth(text: String): HealthContent? = if (text.startsWith("HC1:") && text.length > 20) HealthContent(text) else null

    fun parseMarket(text: String): AppContent? {
        if (!text.startsWith("market://", ignoreCase = true)) return null
        val id = Fields.parseQuery(text.substringAfter('?', ""))["id"]?.trim()
        return if (id.isNullOrEmpty()) null else AppContent(id)
    }
}
