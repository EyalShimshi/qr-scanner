package io.github.eyalshimshi.qrscanner.content

import java.net.IDN

/** Things worth knowing about a link before opening it (SPEC-04 §3, link safety). */
enum class UrlWarning { NOT_ENCRYPTED, NUMERIC_HOST, LOOKALIKE, USER_INFO, SHORTENER, UNUSUAL_PORT, LONG, HIDDEN_CHARACTERS }

/** Well-known apps that open a link themselves. */
enum class KnownApp(val label: String) {
    WHATSAPP("WhatsApp"),
    TELEGRAM("Telegram"),
    GOOGLE_PLAY("Google Play"),
    GOOGLE_MAPS("Google Maps"),
    YOUTUBE("YouTube"),
    WAZE("Waze"),
    BIT("Bit"),
    PAYBOX("PayBox"),
    INSTAGRAM("Instagram"),
    FACEBOOK("Facebook"),
    X("X"),
    LINKEDIN("LinkedIn"),
    TIKTOK("TikTok"),
    SPOTIFY("Spotify"),
    ZOOM("Zoom"),
}

/**
 * A checked link: [url] without hidden characters, its [host] (lowercase, ASCII as written), the
 * [otherHost] form when it uses non-Latin letters (Unicode ⇄ punycode), and the warnings.
 */
data class UrlReport(
    val url: String,
    val host: String,
    val otherHost: String?,
    val warnings: List<UrlWarning>,
    val app: KnownApp?,
)

object UrlSafety {

    /** Link types that are never opened: they run code, reach into the phone, or start arbitrary apps. */
    val BLOCKED_SCHEMES = setOf("javascript", "vbscript", "intent", "android-app", "file", "content", "data", "about", "chrome", "jar")

    private val HIDDEN = Regex("[\u200B-\u200F\u202A-\u202E\u2060-\u2069\uFEFF]")

    private val SHORTENERS = setOf(
        "bit.ly", "bitly.com", "bit.do", "buff.ly", "cutt.ly", "goo.gl", "is.gd", "lnkd.in", "ow.ly", "qrco.de",
        "rb.gy", "rebrand.ly", "s.id", "shorturl.at", "t.co", "t.ly", "tiny.cc", "tinyurl.com", "tr.ee", "u.to",
        "v.gd", "x.co",
    )

    private const val LONG_URL = 300

    fun check(rawUrl: String): UrlReport {
        val warnings = ArrayList<UrlWarning>()
        var url = rawUrl.trim()
        if (HIDDEN.containsMatchIn(url)) {
            warnings.add(UrlWarning.HIDDEN_CHARACTERS)
            url = HIDDEN.replace(url, "")
        }
        val schemeEnd = url.indexOf("://")
        val scheme = if (schemeEnd > 0) url.substring(0, schemeEnd).lowercase() else ""
        val afterScheme = if (schemeEnd > 0) url.substring(schemeEnd + 3) else url
        val authority = afterScheme.takeWhile { it != '/' && it != '?' && it != '#' && it != '\\' }
        val at = authority.lastIndexOf('@')
        if (at >= 0) warnings.add(UrlWarning.USER_INFO)
        val hostAndPort = authority.substring(at + 1)
        val (rawHost, port) = splitHostPort(hostAndPort)
        val host = rawHost.lowercase().trimEnd('.')
        val path = afterScheme.substring(authority.length)

        if (scheme == "http") warnings.add(UrlWarning.NOT_ENCRYPTED)
        if (isNumericHost(host)) warnings.add(UrlWarning.NUMERIC_HOST)
        var otherHost: String? = null
        if (host.any { it.code > 127 } || host.split('.').any { it.startsWith("xn--") }) {
            warnings.add(UrlWarning.LOOKALIKE)
            otherHost = try {
                if (host.any { it.code > 127 }) IDN.toASCII(host) else IDN.toUnicode(host)
            } catch (e: IllegalArgumentException) {
                null
            }
        }
        val bare = host.removePrefix("www.")
        if (SHORTENERS.any { bare == it || bare.endsWith(".$it") }) warnings.add(UrlWarning.SHORTENER)
        if (port != null && port != defaultPort(scheme)) warnings.add(UrlWarning.UNUSUAL_PORT)
        if (url.length > LONG_URL) warnings.add(UrlWarning.LONG)
        return UrlReport(url, host, otherHost, warnings.distinct(), knownApp(bare, path))
    }

    private fun splitHostPort(hostAndPort: String): Pair<String, Int?> {
        if (hostAndPort.startsWith("[")) {
            val close = hostAndPort.indexOf(']')
            if (close < 0) return hostAndPort to null
            val port = hostAndPort.substring(close + 1).removePrefix(":").toIntOrNull()
            return hostAndPort.substring(0, close + 1) to port
        }
        val colon = hostAndPort.lastIndexOf(':')
        if (colon < 0) return hostAndPort to null
        return hostAndPort.substring(0, colon) to hostAndPort.substring(colon + 1).toIntOrNull()
    }

    private fun defaultPort(scheme: String): Int? = when (scheme) {
        "http" -> 80
        "https" -> 443
        else -> null
    }

    /** IPv4, IPv6, and anything a browser would read as a number (2130706433, 0x7f.1). */
    internal fun isNumericHost(host: String): Boolean {
        if (host.isEmpty()) return false
        if (host.startsWith("[")) return true
        val last = host.split('.').last()
        return last.isNotEmpty() && (last.all { it in '0'..'9' } || last.startsWith("0x"))
    }

    private fun knownApp(host: String, path: String): KnownApp? {
        fun matches(vararg domains: String) = domains.any { host == it || host.endsWith(".$it") }
        return when {
            matches("wa.me", "whatsapp.com") -> KnownApp.WHATSAPP
            matches("t.me", "telegram.me", "telegram.dog") -> KnownApp.TELEGRAM
            host == "play.google.com" && path.startsWith("/store/apps") -> KnownApp.GOOGLE_PLAY
            matches("maps.google.com", "maps.app.goo.gl") || (host == "goo.gl" && path.startsWith("/maps")) ||
                (host.startsWith("google.") && path.startsWith("/maps")) -> KnownApp.GOOGLE_MAPS
            matches("youtube.com", "youtu.be") -> KnownApp.YOUTUBE
            matches("waze.com") -> KnownApp.WAZE
            matches("bitpay.co.il") -> KnownApp.BIT
            matches("payboxapp.com") -> KnownApp.PAYBOX
            matches("instagram.com") -> KnownApp.INSTAGRAM
            matches("facebook.com", "fb.com", "fb.me") -> KnownApp.FACEBOOK
            matches("x.com", "twitter.com") -> KnownApp.X
            matches("linkedin.com") -> KnownApp.LINKEDIN
            matches("tiktok.com") -> KnownApp.TIKTOK
            matches("spotify.com", "spotify.link") -> KnownApp.SPOTIFY
            matches("zoom.us") -> KnownApp.ZOOM
            else -> null
        }
    }
}
