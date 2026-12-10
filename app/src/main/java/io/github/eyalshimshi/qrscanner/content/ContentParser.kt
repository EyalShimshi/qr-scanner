package io.github.eyalshimshi.qrscanner.content

import io.github.eyalshimshi.qrscanner.scan.BarcodeFormat
import java.time.ZoneId

/**
 * Turns a code's text into a [ParsedContent], following SPEC-04 §2's detection order. Never throws:
 * a parser that fails gives way to the next rule, and anything else is [TextContent].
 */
object ContentParser {

    private val SCHEME = Regex("""^([a-zA-Z][a-zA-Z0-9+.\-]*):""")
    private val WEB_NAME = Regex("""^www\.[^\s/]+\.[^\s/]{2,}""", RegexOption.IGNORE_CASE)

    /** Schemes of apps that commonly appear in codes without `://`. */
    private val APP_SCHEMES = setOf(
        "whatsapp", "tg", "spotify", "zoommtg", "zoomus", "skype", "viber", "waze", "comgooglemaps", "sip", "sips",
        "facetime", "facetime-audio", "maps", "fb", "instagram", "twitter", "slack", "msteams", "steam", "magnet",
        "itms-apps", "line", "snapchat", "wechat", "weixin", "alipays", "nfc", "webcal",
    )

    fun parse(
        text: String,
        format: BarcodeFormat = BarcodeFormat.QR_CODE,
        bytesHex: String? = null,
        isGs1: Boolean = false,
        zone: ZoneId = ZoneId.systemDefault(),
    ): ParsedContent {
        if (bytesHex != null && !looksLikeText(text)) return BinaryContent(bytesHex)
        val t = text.trim()
        if (t.isEmpty()) return TextContent(text)
        val rules: List<() -> ParsedContent?> = listOf(
            { WifiParser.parse(t) },
            { ContactParser.parse(t) },
            { EventParser.parse(t, zone) },
            { MessageParsers.parseMatmsg(t) },
            { MessageParsers.parseMailto(t) },
            { MessageParsers.parseSms(t) },
            { MessageParsers.parseTel(t) },
            { MessageParsers.parseGeo(t) },
            { OtherParsers.parseOtp(t) },
            { PaymentParsers.parseEpc(t) },
            { PaymentParsers.parseSwiss(t) },
            { PaymentParsers.parseUpi(t) },
            { PaymentParsers.parseEmv(t) },
            { PaymentParsers.parseCrypto(t) },
            { OtherParsers.parsePasskey(t) },
            { WifiParser.parseDpp(t) },
            { OtherParsers.parseMatter(t) },
            { OtherParsers.parseHealth(t) },
            { TravelParsers.parseBoardingPass(text) },
            { TravelParsers.parseDriverLicense(text) },
            { Gs1Parser.parse(t, isGs1) },
            { ProductCodes.parse(t, format) },
            { OtherParsers.parseMarket(t) },
            { parseLink(t) },
        )
        for (rule in rules) {
            val result = try {
                rule()
            } catch (e: RuntimeException) {
                null
            }
            if (result != null) return result
        }
        return TextContent(text)
    }

    private fun parseLink(t: String): ParsedContent? {
        if (t.any { it.isWhitespace() }) return null
        val lower = t.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) return UrlContent(t, UrlSafety.check(t))
        if (WEB_NAME.containsMatchIn(t)) {
            val url = "https://$t"
            return UrlContent(url, UrlSafety.check(url))
        }
        val scheme = SCHEME.find(t)?.groupValues?.get(1)?.lowercase() ?: return null
        val rest = t.substring(scheme.length + 1)
        if (rest.isEmpty()) return null
        val blocked = scheme in UrlSafety.BLOCKED_SCHEMES
        return if (blocked || rest.startsWith("//") || scheme in APP_SCHEMES) OtherUriContent(t, scheme, blocked) else null
    }

    /** False for text that is mostly control characters or replacement characters (binary data). */
    private fun looksLikeText(text: String): Boolean {
        if (text.isEmpty()) return false
        val bad = text.count { (it.isISOControl() && it != '\n' && it != '\r' && it != '\t') || it == '\uFFFD' }
        return bad * 10 < text.length
    }
}
