package io.github.eyalshimshi.qrscanner.content

/** Payment codes: SEPA (EPC), Swiss QR-bill, UPI, EMVCo/Pix, and crypto addresses (SPEC-04 §3). */
object PaymentParsers {

    fun parseEpc(text: String): PaymentContent? {
        val lines = lines(text)
        if (lines.size < 7 || lines[0].trim() != "BCD") return null
        val version = lines[1].trim()
        if (version != "001" && version != "002") return null
        val identification = lines[3].trim()
        if (identification != "SCT" && identification != "INST") return null
        val name = lines[5].trim()
        val iban = lines[6].trim().replace(" ", "")
        if (name.isEmpty() || iban.isEmpty()) return null
        val amountLine = lines.getOrNull(7)?.trim().orEmpty()
        val hasCurrency = amountLine.length > 3 && amountLine.take(3).all { it in 'A'..'Z' }
        return PaymentContent(
            scheme = PaymentScheme.SEPA,
            payee = name,
            account = iban,
            amount = if (hasCurrency) amountLine.drop(3) else null,
            currency = if (hasCurrency) amountLine.take(3) else null,
            reference = lines.getOrNull(9)?.trim()?.takeIf { it.isNotEmpty() },
            message = lines.getOrNull(10)?.trim()?.takeIf { it.isNotEmpty() } ?: lines.getOrNull(11)?.trim()?.takeIf { it.isNotEmpty() },
            bic = lines[4].trim().takeIf { it.isNotEmpty() },
        )
    }

    fun parseSwiss(text: String): PaymentContent? {
        val lines = lines(text)
        if (lines.size < 20 || lines[0].trim() != "SPC") return null
        val iban = lines[3].trim()
        if (iban.isEmpty()) return null
        return PaymentContent(
            scheme = PaymentScheme.SWISS,
            payee = lines.getOrNull(5)?.trim()?.takeIf { it.isNotEmpty() },
            account = iban,
            amount = lines.getOrNull(18)?.trim()?.takeIf { it.isNotEmpty() },
            currency = lines.getOrNull(19)?.trim()?.takeIf { it.isNotEmpty() },
            reference = lines.getOrNull(28)?.trim()?.takeIf { it.isNotEmpty() },
            message = lines.getOrNull(29)?.trim()?.takeIf { it.isNotEmpty() },
            city = lines.getOrNull(9)?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    fun parseUpi(text: String): PaymentContent? {
        if (!text.startsWith("upi://", ignoreCase = true)) return null
        val query = Fields.parseQuery(text.substringAfter('?', ""))
        val address = query["pa"]?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return PaymentContent(
            scheme = PaymentScheme.UPI,
            payee = query["pn"]?.trim()?.takeIf { it.isNotEmpty() },
            account = address,
            amount = query["am"]?.trim()?.takeIf { it.isNotEmpty() },
            currency = query["cu"]?.trim()?.takeIf { it.isNotEmpty() } ?: "INR",
            reference = query["tr"]?.trim()?.takeIf { it.isNotEmpty() },
            message = query["tn"]?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    /** EMVCo merchant-presented codes (TLV starting `000201`), including Brazil's Pix. */
    fun parseEmv(text: String): PaymentContent? {
        if (!text.startsWith("000201")) return null
        val tags = parseTlv(text) ?: return null
        var pix = false
        var pixKey: String? = null
        for (id in 26..51) {
            val template = tags[id.toString()] ?: continue
            val sub = parseTlv(template) ?: continue
            if (sub["00"].equals("br.gov.bcb.pix", ignoreCase = true)) {
                pix = true
                pixKey = sub["01"] ?: sub["25"]
            }
        }
        val crc = tags["63"]
        val crcAt = text.lastIndexOf("6304")
        val checksumOk = if (crc != null && crcAt >= 0) crc16(text.substring(0, crcAt + 4)).equals(crc, ignoreCase = true) else null
        val currency = tags["53"]?.let { CURRENCIES[it] ?: it }
        return PaymentContent(
            scheme = if (pix) PaymentScheme.PIX else PaymentScheme.EMV,
            payee = tags["59"]?.trim()?.takeIf { it.isNotEmpty() },
            account = pixKey,
            amount = tags["54"]?.trim()?.takeIf { it.isNotEmpty() },
            currency = currency,
            reference = tags["62"]?.let { parseTlv(it)?.get("05") }?.takeIf { it.isNotBlank() && it != "***" },
            message = null,
            city = tags["60"]?.trim()?.takeIf { it.isNotEmpty() },
            checksumOk = checksumOk,
        )
    }

    /** Top-level `ID(2) LENGTH(2) VALUE` fields; null unless the whole text is well formed. */
    internal fun parseTlv(text: String): Map<String, String>? {
        val result = LinkedHashMap<String, String>()
        var i = 0
        while (i < text.length) {
            if (i + 4 > text.length) return null
            val id = text.substring(i, i + 2)
            val length = text.substring(i + 2, i + 4).toIntOrNull() ?: return null
            if (!id.all { it in '0'..'9' } || i + 4 + length > text.length) return null
            result[id] = text.substring(i + 4, i + 4 + length)
            i += 4 + length
        }
        return if (result.isEmpty()) null else result
    }

    /** CRC-16/CCITT-FALSE (polynomial 0x1021, initial 0xFFFF) as 4 uppercase hex digits. */
    internal fun crc16(text: String): String {
        var crc = 0xFFFF
        for (byte in text.toByteArray(Charsets.UTF_8)) {
            crc = crc xor ((byte.toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if ((crc and 0x8000) != 0) (crc shl 1) xor 0x1021 else crc shl 1
                crc = crc and 0xFFFF
            }
        }
        return String.format(java.util.Locale.ROOT, "%04X", crc)
    }

    private val CRYPTO = mapOf(
        "bitcoin" to "Bitcoin",
        "bitcoincash" to "Bitcoin Cash",
        "ethereum" to "Ethereum",
        "lightning" to "Lightning",
        "litecoin" to "Litecoin",
        "dogecoin" to "Dogecoin",
        "monero" to "Monero",
    )

    fun parseCrypto(text: String): CryptoContent? {
        val scheme = text.substringBefore(':', "").lowercase()
        val currency = CRYPTO[scheme] ?: return null
        var rest = text.substring(scheme.length + 1)
        if (rest.startsWith("//")) rest = rest.substring(2)
        val query = Fields.parseQuery(rest.substringAfter('?', ""))
        var address = rest.substringBefore('?').trim()
        if (scheme == "ethereum") address = address.removePrefix("pay-").substringBefore('@').substringBefore('/')
        if (address.isEmpty()) address = query["lightning"].orEmpty()
        if (address.isEmpty()) return null
        return CryptoContent(
            currency = currency,
            address = address,
            amount = (query["amount"] ?: query["value"])?.takeIf { it.isNotBlank() },
            label = query["label"]?.takeIf { it.isNotBlank() },
            message = query["message"]?.takeIf { it.isNotBlank() },
        )
    }

    private fun lines(text: String): List<String> = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')

    /** ISO 4217 numeric codes common in EMVCo payment codes. */
    private val CURRENCIES = mapOf(
        "986" to "BRL", "356" to "INR", "840" to "USD", "978" to "EUR", "826" to "GBP", "376" to "ILS",
        "360" to "IDR", "458" to "MYR", "702" to "SGD", "764" to "THB", "704" to "VND", "608" to "PHP",
        "156" to "CNY", "344" to "HKD", "392" to "JPY", "410" to "KRW", "484" to "MXN", "170" to "COP",
        "604" to "PEN", "152" to "CLP", "032" to "ARS", "756" to "CHF", "124" to "CAD", "036" to "AUD",
    )
}
