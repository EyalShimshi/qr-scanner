package io.github.eyalshimshi.qrscanner.create

/** Completions for an email address being typed: the common providers' domains (Create → Email and Contact). */
object EmailDomains {

    /** Most used first; walla.co.il for Israel. */
    val COMMON = listOf(
        "gmail.com",
        "outlook.com",
        "hotmail.com",
        "yahoo.com",
        "icloud.com",
        "walla.co.il",
        "live.com",
        "proton.me",
        "protonmail.com",
        "me.com",
        "aol.com",
        "msn.com",
        "gmx.com",
        "yandex.com",
        "zoho.com",
        "mail.com",
    )

    /** What a chip says ("@gmail.com"), and the field's whole text once it's tapped. */
    data class Completion(val label: String, val text: String)

    /**
     * Completions for the address at the end of [text] (after the last comma or semicolon, so lists of
     * recipients work): once the name is typed, the domains that start with what follows its "@".
     * None when the address is already complete or can't be an address.
     */
    fun complete(text: String, limit: Int = 8): List<Completion> {
        val cut = text.lastIndexOfAny(charArrayOf(',', ';'))
        val head = text.substring(0, cut + 1)
        val last = text.substring(cut + 1)
        val spaces = last.takeWhile { it.isWhitespace() }
        val address = last.substring(spaces.length)
        if (address.isEmpty() || address.any { it.isWhitespace() }) return emptyList()
        val at = address.indexOf('@')
        if (at != address.lastIndexOf('@')) return emptyList()
        val name = if (at < 0) address else address.substring(0, at)
        if (name.isEmpty()) return emptyList()
        val typed = if (at < 0) "" else address.substring(at + 1)
        if (COMMON.any { it.equals(typed, ignoreCase = true) }) return emptyList()
        return COMMON.filter { it.startsWith(typed, ignoreCase = true) }
            .take(limit)
            .map { domain -> Completion("@$domain", "$head$spaces$name@$domain") }
    }
}
