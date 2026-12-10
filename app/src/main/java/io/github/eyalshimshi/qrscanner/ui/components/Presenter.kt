package io.github.eyalshimshi.qrscanner.ui.components

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.content.AppContent
import io.github.eyalshimshi.qrscanner.content.BinaryContent
import io.github.eyalshimshi.qrscanner.content.BoardingPassContent
import io.github.eyalshimshi.qrscanner.content.ContactContent
import io.github.eyalshimshi.qrscanner.content.ContentKind
import io.github.eyalshimshi.qrscanner.content.CryptoContent
import io.github.eyalshimshi.qrscanner.content.DriverLicenseContent
import io.github.eyalshimshi.qrscanner.content.EmailContent
import io.github.eyalshimshi.qrscanner.content.EventContent
import io.github.eyalshimshi.qrscanner.content.GeoContent
import io.github.eyalshimshi.qrscanner.content.Gs1Content
import io.github.eyalshimshi.qrscanner.content.Gs1Parser
import io.github.eyalshimshi.qrscanner.content.HealthContent
import io.github.eyalshimshi.qrscanner.content.MatterContent
import io.github.eyalshimshi.qrscanner.content.OtherUriContent
import io.github.eyalshimshi.qrscanner.content.OtpContent
import io.github.eyalshimshi.qrscanner.content.ParsedContent
import io.github.eyalshimshi.qrscanner.content.PasskeyContent
import io.github.eyalshimshi.qrscanner.content.PaymentContent
import io.github.eyalshimshi.qrscanner.content.PaymentScheme
import io.github.eyalshimshi.qrscanner.content.PhoneContent
import io.github.eyalshimshi.qrscanner.content.ProductContent
import io.github.eyalshimshi.qrscanner.content.ProductType
import io.github.eyalshimshi.qrscanner.content.SmsContent
import io.github.eyalshimshi.qrscanner.content.TextContent
import io.github.eyalshimshi.qrscanner.content.TravelParsers
import io.github.eyalshimshi.qrscanner.content.UrlContent
import io.github.eyalshimshi.qrscanner.content.UrlWarning
import io.github.eyalshimshi.qrscanner.content.WifiContent
import io.github.eyalshimshi.qrscanner.content.WifiDeviceContent
import io.github.eyalshimshi.qrscanner.content.WifiSecurity
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date
import java.util.TimeZone

/** One labelled detail of a result. [ltr] values (links, codes, numbers) keep left-to-right order. */
data class FieldRow(
    @StringRes val label: Int,
    val value: String,
    val sensitive: Boolean = false,
    val ltr: Boolean = false,
    val monospace: Boolean = false,
    val labelArg: String? = null,
)

data class WarningRow(@StringRes val text: Int, val arg: String? = null)

/** What the result screen shows for a code. */
data class Presentation(
    val kind: ContentKind,
    @StringRes val typeLabel: Int,
    val icon: ImageVector,
    val title: String,
    val titleLtr: Boolean = false,
    val subtitle: String? = null,
    val subtitleLtr: Boolean = false,
    val fields: List<FieldRow> = emptyList(),
    val warnings: List<WarningRow> = emptyList(),
    @StringRes val note: Int? = null,
    val noteArg: String? = null,
)

/** Turns parsed content into the result screen's words (SPEC-02 §5.2). Plain values are never translated. */
object Presenter {

    fun icon(kind: ContentKind): ImageVector = when (kind) {
        ContentKind.URL -> AppIcons.Link
        ContentKind.WIFI, ContentKind.WIFI_DEVICE -> AppIcons.Wifi
        ContentKind.CONTACT -> AppIcons.Person
        ContentKind.EVENT -> AppIcons.Event
        ContentKind.PHONE -> AppIcons.Phone
        ContentKind.SMS -> AppIcons.Sms
        ContentKind.EMAIL -> AppIcons.Email
        ContentKind.LOCATION -> AppIcons.Place
        ContentKind.OTP -> AppIcons.Key
        ContentKind.PAYMENT -> AppIcons.Payments
        ContentKind.CRYPTO -> AppIcons.CurrencyBitcoin
        ContentKind.APP -> AppIcons.Apps
        ContentKind.PASSKEY -> AppIcons.Fingerprint
        ContentKind.MATTER -> AppIcons.Home
        ContentKind.PRODUCT -> AppIcons.ShoppingCart
        ContentKind.GS1 -> AppIcons.Inventory2
        ContentKind.BOARDING_PASS -> AppIcons.Flight
        ContentKind.ID_CARD -> AppIcons.Badge
        ContentKind.HEALTH -> AppIcons.Lock
        ContentKind.OTHER_LINK -> AppIcons.OpenInNew
        ContentKind.BINARY -> AppIcons.DataObject
        ContentKind.TEXT -> AppIcons.Notes
    }

    @StringRes
    fun typeLabel(kind: ContentKind): Int = when (kind) {
        ContentKind.URL -> R.string.type_link
        ContentKind.WIFI -> R.string.type_wifi
        ContentKind.CONTACT -> R.string.type_contact
        ContentKind.EVENT -> R.string.type_event
        ContentKind.PHONE -> R.string.type_phone
        ContentKind.SMS -> R.string.type_sms
        ContentKind.EMAIL -> R.string.type_email
        ContentKind.LOCATION -> R.string.type_location
        ContentKind.OTP -> R.string.type_otp
        ContentKind.PAYMENT -> R.string.type_payment
        ContentKind.CRYPTO -> R.string.type_crypto
        ContentKind.APP -> R.string.type_app
        ContentKind.PASSKEY -> R.string.type_passkey
        ContentKind.WIFI_DEVICE -> R.string.type_wifi_device
        ContentKind.MATTER -> R.string.type_matter
        ContentKind.PRODUCT -> R.string.type_product
        ContentKind.GS1 -> R.string.type_gs1
        ContentKind.BOARDING_PASS -> R.string.type_boarding_pass
        ContentKind.ID_CARD -> R.string.type_id_card
        ContentKind.HEALTH -> R.string.type_health
        ContentKind.OTHER_LINK -> R.string.type_other_link
        ContentKind.BINARY -> R.string.type_binary
        ContentKind.TEXT -> R.string.type_text
    }

    /** A one-line title for lists (history rows, CSV). */
    fun title(context: Context, content: ParsedContent, raw: String): String = present(context, content, raw).title

    fun present(context: Context, content: ParsedContent, raw: String): Presentation {
        val kind = content.kind
        val base = Presentation(kind, typeLabel(kind), icon(kind), title = raw.trim())
        return when (content) {
            is UrlContent -> {
                val report = content.report
                base.copy(
                    title = report.host.ifEmpty { report.url },
                    titleLtr = true,
                    subtitle = report.url,
                    subtitleLtr = true,
                    warnings = report.warnings.map { warning(it, report.host, report.otherHost) },
                    note = report.app?.let { R.string.note_opens_in },
                    noteArg = report.app?.label,
                )
            }
            is OtherUriContent -> base.copy(
                title = content.uri,
                titleLtr = true,
                warnings = if (content.blocked) listOf(WarningRow(R.string.warn_blocked_scheme)) else emptyList(),
            )
            is WifiContent -> base.copy(
                title = content.ssid,
                fields = buildList {
                    add(FieldRow(R.string.field_security, context.getString(securityLabel(content.security))))
                    content.password?.let { add(FieldRow(R.string.field_password, it, sensitive = true, ltr = true)) }
                    if (content.hidden) add(FieldRow(R.string.field_hidden_network, context.getString(R.string.value_yes)))
                    content.eapMethod?.let { add(FieldRow(R.string.field_eap_method, it, ltr = true)) }
                    content.identity?.let { add(FieldRow(R.string.field_identity, it, ltr = true)) }
                },
                note = if (content.security == WifiSecurity.ENTERPRISE) R.string.note_wifi_enterprise else null,
            )
            is ContactContent -> base.copy(
                title = content.name ?: content.organization ?: content.phones.firstOrNull() ?: content.emails.firstOrNull() ?: raw,
                fields = buildList {
                    val work = listOfNotNull(content.title, content.organization.takeIf { content.name != null }).joinToString(", ")
                    if (work.isNotEmpty()) add(FieldRow(R.string.field_organization, work))
                    content.phones.forEach { add(FieldRow(R.string.field_phone, it, ltr = true)) }
                    content.emails.forEach { add(FieldRow(R.string.field_email, it, ltr = true)) }
                    content.addresses.forEach { add(FieldRow(R.string.field_address, it)) }
                    content.urls.forEach { add(FieldRow(R.string.field_website, it, ltr = true)) }
                    content.birthday?.let { add(FieldRow(R.string.field_birthday, it, ltr = true)) }
                    content.note?.let { add(FieldRow(R.string.field_note, it)) }
                },
            )
            is EventContent -> base.copy(
                title = content.summary ?: context.getString(R.string.type_event),
                fields = buildList {
                    content.start?.let { add(FieldRow(R.string.field_starts, formatTime(context, it.epochMillis, it.allDay))) }
                    content.end?.let { end ->
                        // All-day ends are exclusive: show the last day.
                        val shown = if (end.allDay) end.epochMillis - DAY_MS else end.epochMillis
                        if (!(end.allDay && content.start?.epochMillis == shown)) {
                            add(FieldRow(R.string.field_ends, formatTime(context, shown, end.allDay)))
                        }
                    }
                    content.location?.let { add(FieldRow(R.string.field_location, it)) }
                    content.description?.let { add(FieldRow(R.string.field_description, it)) }
                },
            )
            is PhoneContent -> base.copy(title = content.number, titleLtr = true)
            is SmsContent -> base.copy(
                title = content.number.ifEmpty { context.getString(R.string.type_sms) },
                titleLtr = content.number.isNotEmpty(),
                fields = listOfNotNull(content.body?.let { FieldRow(R.string.field_message, it) }),
            )
            is EmailContent -> base.copy(
                title = content.to.joinToString(", ").ifEmpty { context.getString(R.string.type_email) },
                titleLtr = content.to.isNotEmpty(),
                fields = buildList {
                    if (content.cc.isNotEmpty()) add(FieldRow(R.string.field_cc, content.cc.joinToString(", "), ltr = true))
                    content.subject?.let { add(FieldRow(R.string.field_subject, it)) }
                    content.body?.let { add(FieldRow(R.string.field_message, it)) }
                },
            )
            is GeoContent -> {
                val coordinates = if (content.latitude != null && content.longitude != null) "${content.latitude}, ${content.longitude}" else null
                base.copy(
                    title = content.label ?: content.query ?: coordinates ?: raw,
                    titleLtr = content.label == null && content.query == null,
                    fields = listOfNotNull(coordinates?.takeIf { content.label != null || content.query != null }?.let { FieldRow(R.string.field_coordinates, it, ltr = true) }),
                )
            }
            is OtpContent -> if (content.isMigration) {
                base.copy(title = context.getString(R.string.title_otp_migration), note = R.string.note_otp_secret)
            } else {
                base.copy(
                    title = content.issuer ?: content.account ?: context.getString(R.string.type_otp),
                    fields = buildList {
                        content.account?.takeIf { content.issuer != null }?.let { add(FieldRow(R.string.field_account, it, ltr = true)) }
                        add(FieldRow(R.string.field_otp_type, context.getString(if (content.type == "hotp") R.string.value_otp_counter else R.string.value_otp_time)))
                        content.digits?.let { add(FieldRow(R.string.field_digits, it.toString(), ltr = true)) }
                    },
                    note = R.string.note_otp_secret,
                )
            }
            is PaymentContent -> base.copy(
                typeLabel = when (content.scheme) {
                    PaymentScheme.SEPA -> R.string.type_payment_sepa
                    PaymentScheme.SWISS -> R.string.type_payment_swiss
                    PaymentScheme.UPI -> R.string.type_payment_upi
                    PaymentScheme.PIX -> R.string.type_payment_pix
                    PaymentScheme.EMV -> R.string.type_payment
                },
                title = content.payee ?: content.account ?: context.getString(R.string.type_payment),
                fields = buildList {
                    content.account?.let { account ->
                        val grouped = if (content.scheme == PaymentScheme.SEPA || content.scheme == PaymentScheme.SWISS) account.chunked(4).joinToString(" ") else account
                        add(FieldRow(if (content.scheme == PaymentScheme.PIX) R.string.field_pix_key else R.string.field_account, grouped, ltr = true))
                    }
                    content.bic?.let { add(FieldRow(R.string.field_bic, it, ltr = true)) }
                    content.amount?.let { add(FieldRow(R.string.field_amount, listOfNotNull(it, content.currency).joinToString(" "), ltr = true)) }
                    content.reference?.let { add(FieldRow(R.string.field_reference, it, ltr = true)) }
                    content.message?.let { add(FieldRow(R.string.field_message, it)) }
                    content.city?.let { add(FieldRow(R.string.field_city, it)) }
                },
                warnings = if (content.checksumOk == false) listOf(WarningRow(R.string.warn_payment_checksum)) else emptyList(),
                note = R.string.note_payment,
            )
            is CryptoContent -> base.copy(
                title = content.label ?: content.currency,
                fields = buildList {
                    add(FieldRow(R.string.field_address, content.address, ltr = true, monospace = true))
                    content.amount?.let { add(FieldRow(R.string.field_amount, it, ltr = true)) }
                    content.message?.let { add(FieldRow(R.string.field_message, it)) }
                },
                note = R.string.note_payment,
            )
            is AppContent -> base.copy(title = content.packageName, titleLtr = true, note = R.string.note_app)
            is PasskeyContent -> base.copy(title = context.getString(R.string.title_passkey), note = R.string.note_passkey)
            is WifiDeviceContent -> base.copy(title = content.name ?: context.getString(R.string.title_wifi_device), note = R.string.note_wifi_device)
            is MatterContent -> base.copy(
                title = context.getString(R.string.title_matter),
                fields = listOf(FieldRow(R.string.field_setup_code, content.payload, ltr = true, monospace = true)),
                note = R.string.note_matter,
            )
            is HealthContent -> base.copy(title = context.getString(R.string.title_health), note = R.string.note_health)
            is ProductContent -> base.copy(
                typeLabel = when (content.type) {
                    ProductType.ISBN -> R.string.type_book
                    ProductType.ISSN -> R.string.type_magazine
                    else -> R.string.type_product
                },
                icon = if (content.type == ProductType.ISBN || content.type == ProductType.ISSN) AppIcons.MenuBook else AppIcons.ShoppingCart,
                title = content.code,
                titleLtr = true,
                fields = buildList {
                    content.isbn10?.let { add(FieldRow(R.string.field_isbn10, it, ltr = true)) }
                    content.issn?.let { add(FieldRow(R.string.field_issn, it, ltr = true)) }
                    content.upcA?.let { add(FieldRow(R.string.field_upca, it, ltr = true)) }
                },
                note = R.string.note_product,
            )
            is Gs1Content -> base.copy(
                title = content.gtin ?: content.elements.first().value,
                titleLtr = true,
                fields = content.elements.map { gs1Field(it.ai, it.value) },
            )
            is BoardingPassContent -> base.copy(
                title = "${content.from} → ${content.to}",
                titleLtr = true,
                fields = buildList {
                    add(FieldRow(R.string.field_passenger, content.passenger))
                    add(FieldRow(R.string.field_flight, "${content.carrier} ${content.flight}".trim(), ltr = true))
                    content.dayOfYear?.let { day ->
                        TravelParsers.dateOfDay(day, LocalDate.now())?.let { date ->
                            val millis = date.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
                            add(FieldRow(R.string.field_date, formatTime(context, millis, allDay = true)))
                        }
                    }
                    content.seat?.let { add(FieldRow(R.string.field_seat, it, ltr = true)) }
                    if (content.pnr.isNotEmpty()) add(FieldRow(R.string.field_booking_reference, content.pnr, ltr = true, monospace = true))
                    if (content.legs > 1) add(FieldRow(R.string.field_legs, content.legs.toString(), ltr = true))
                },
            )
            is DriverLicenseContent -> base.copy(
                title = listOfNotNull(content.firstName, content.lastName).joinToString(" ").ifEmpty { context.getString(R.string.type_id_card) },
                fields = buildList {
                    content.number?.let { add(FieldRow(R.string.field_licence_number, it, ltr = true)) }
                    content.birthDate?.let { add(FieldRow(R.string.field_birth_date, it, ltr = true)) }
                    content.expiry?.let { add(FieldRow(R.string.field_expires, it, ltr = true)) }
                    content.region?.let { add(FieldRow(R.string.field_issued_by, it, ltr = true)) }
                },
            )
            is BinaryContent -> base.copy(
                title = context.resources.getQuantityString(R.plurals.title_bytes, content.size, content.size),
                fields = listOf(FieldRow(R.string.field_data, content.hex.take(MAX_HEX).chunked(2).joinToString(" "), ltr = true, monospace = true)),
            )
            is TextContent -> base.copy(title = content.text.trim())
        }
    }

    private fun warning(warning: UrlWarning, host: String, otherHost: String?): WarningRow = when (warning) {
        UrlWarning.NOT_ENCRYPTED -> WarningRow(R.string.warn_not_encrypted)
        UrlWarning.NUMERIC_HOST -> WarningRow(R.string.warn_numeric_host)
        UrlWarning.LOOKALIKE -> WarningRow(R.string.warn_lookalike, otherHost ?: host)
        UrlWarning.USER_INFO -> WarningRow(R.string.warn_user_info, host)
        UrlWarning.SHORTENER -> WarningRow(R.string.warn_shortener)
        UrlWarning.UNUSUAL_PORT -> WarningRow(R.string.warn_port)
        UrlWarning.LONG -> WarningRow(R.string.warn_long)
        UrlWarning.HIDDEN_CHARACTERS -> WarningRow(R.string.warn_hidden_characters)
    }

    @StringRes
    fun securityLabel(security: WifiSecurity): Int = when (security) {
        WifiSecurity.OPEN -> R.string.security_open
        WifiSecurity.WPA -> R.string.security_wpa
        WifiSecurity.WPA3 -> R.string.security_wpa3
        WifiSecurity.WEP -> R.string.security_wep
        WifiSecurity.ENTERPRISE -> R.string.security_enterprise
    }

    private fun gs1Field(ai: String, value: String): FieldRow {
        val date = Gs1Parser.formatDate(value)
        return when {
            ai == "00" -> FieldRow(R.string.gs1_sscc, value, ltr = true)
            ai == "01" -> FieldRow(R.string.gs1_gtin, value, ltr = true)
            ai == "02" -> FieldRow(R.string.gs1_contained, value, ltr = true)
            ai == "10" -> FieldRow(R.string.gs1_batch, value, ltr = true)
            ai == "11" -> FieldRow(R.string.gs1_production, date ?: value, ltr = true)
            ai == "13" -> FieldRow(R.string.gs1_packaging, date ?: value, ltr = true)
            ai == "15" -> FieldRow(R.string.gs1_best_before, date ?: value, ltr = true)
            ai == "16" -> FieldRow(R.string.gs1_sell_by, date ?: value, ltr = true)
            ai == "17" -> FieldRow(R.string.gs1_expiry, date ?: value, ltr = true)
            ai == "21" -> FieldRow(R.string.gs1_serial, value, ltr = true)
            ai == "30" || ai == "37" -> FieldRow(R.string.gs1_count, value.trimStart('0').ifEmpty { "0" }, ltr = true)
            ai.length == 4 && ai.startsWith("310") -> FieldRow(R.string.gs1_net_kg, Gs1Parser.formatDecimal(ai, value) ?: value, ltr = true)
            ai.length == 4 && ai.startsWith("320") -> FieldRow(R.string.gs1_net_lb, Gs1Parser.formatDecimal(ai, value) ?: value, ltr = true)
            ai.length == 4 && (ai.startsWith("392") || ai.startsWith("393")) -> FieldRow(R.string.gs1_price, Gs1Parser.formatDecimal(ai, value) ?: value, ltr = true)
            ai == "400" -> FieldRow(R.string.gs1_order, value, ltr = true)
            ai.length == 3 && ai.startsWith("41") -> FieldRow(R.string.gs1_location, value, ltr = true)
            ai == "8200" -> FieldRow(R.string.gs1_url, value, ltr = true)
            else -> FieldRow(R.string.gs1_other, value, ltr = true, labelArg = ai)
        }
    }

    /** A date (all-day values are UTC midnights) or a date and time, in the user's language. */
    fun formatTime(context: Context, millis: Long, allDay: Boolean): String {
        val locale = context.resources.configuration.locales[0]
        return if (allDay) {
            DateFormat.getDateInstance(DateFormat.MEDIUM, locale).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(millis))
        } else {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(millis))
        }
    }

    private const val DAY_MS = 24L * 60 * 60 * 1000
    private const val MAX_HEX = 512
}
