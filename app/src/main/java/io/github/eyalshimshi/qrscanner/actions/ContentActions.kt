package io.github.eyalshimshi.qrscanner.actions

import io.github.eyalshimshi.qrscanner.content.AppContent
import io.github.eyalshimshi.qrscanner.content.BinaryContent
import io.github.eyalshimshi.qrscanner.content.BoardingPassContent
import io.github.eyalshimshi.qrscanner.content.ContactContent
import io.github.eyalshimshi.qrscanner.content.CryptoContent
import io.github.eyalshimshi.qrscanner.content.DriverLicenseContent
import io.github.eyalshimshi.qrscanner.content.EmailContent
import io.github.eyalshimshi.qrscanner.content.EventContent
import io.github.eyalshimshi.qrscanner.content.GeoContent
import io.github.eyalshimshi.qrscanner.content.Gs1Content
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
import io.github.eyalshimshi.qrscanner.content.UrlContent
import io.github.eyalshimshi.qrscanner.content.WifiContent
import io.github.eyalshimshi.qrscanner.content.WifiDeviceContent
import io.github.eyalshimshi.qrscanner.content.WifiSecurity

/** How an "open" action is labelled. */
enum class OpenLabel { LINK, APP, FOOD_FACTS, LIBRARY, STORE, WALLET, AUTHENTICATOR, PAYMENT_APP, PASSKEY }

/** What a copy action copies (for its label). */
enum class CopyLabel { TEXT, PASSWORD, NUMBER, ADDRESS, ACCOUNT, CODE, LINK, EMAIL }

/** Something the user can do with a code's content. */
sealed interface ContentAction {
    data class Open(val uri: String, val label: OpenLabel, val browsable: Boolean = false) : ContentAction
    data class JoinWifi(val wifi: WifiContent) : ContentAction
    data class AddContact(val contact: ContactContent) : ContentAction
    data class AddEvent(val event: EventContent) : ContentAction
    data class Call(val number: String) : ContentAction
    data class SendSms(val number: String, val body: String?) : ContentAction
    data class SendEmail(val email: EmailContent) : ContentAction
    data class ShowOnMap(val geo: GeoContent) : ContentAction
    data class WebSearch(val query: String) : ContentAction
    data class ConnectDevice(val uri: String) : ContentAction
    data class Copy(val text: String, val label: CopyLabel = CopyLabel.TEXT, val sensitive: Boolean = false) : ContentAction
    data class Share(val text: String) : ContentAction
}

/** The actions each content type offers, the primary one first (SPEC-01 F-11). */
object ContentActions {

    fun of(content: ParsedContent, raw: String): List<ContentAction> = when (content) {
        is UrlContent -> listOf(
            ContentAction.Open(content.report.url, if (content.report.app != null) OpenLabel.APP else OpenLabel.LINK, browsable = true),
            ContentAction.Copy(content.report.url, CopyLabel.LINK),
            ContentAction.Share(content.report.url),
        )
        is OtherUriContent -> if (content.blocked) {
            listOf(ContentAction.Copy(raw), ContentAction.Share(raw))
        } else {
            listOf(ContentAction.Open(content.uri, OpenLabel.APP), ContentAction.Copy(raw), ContentAction.Share(raw))
        }
        is WifiContent -> buildList<ContentAction> {
            if (content.security != WifiSecurity.ENTERPRISE) add(ContentAction.JoinWifi(content))
            content.password?.let { add(ContentAction.Copy(it, CopyLabel.PASSWORD, sensitive = true)) }
            add(ContentAction.Share(raw))
        }
        is ContactContent -> buildList<ContentAction> {
            add(ContentAction.AddContact(content))
            content.phones.firstOrNull()?.let { add(ContentAction.Call(it)) }
            content.emails.firstOrNull()?.let { add(ContentAction.SendEmail(EmailContent(listOf(it), emptyList(), emptyList(), null, null))) }
            add(ContentAction.Share(raw))
        }
        is EventContent -> listOf(ContentAction.AddEvent(content), ContentAction.Copy(raw), ContentAction.Share(raw))
        is PhoneContent -> listOf(
            ContentAction.Call(content.number),
            ContentAction.SendSms(content.number, null),
            ContentAction.Copy(content.number, CopyLabel.NUMBER),
        )
        is SmsContent -> buildList<ContentAction> {
            add(ContentAction.SendSms(content.number, content.body))
            if (content.number.isNotEmpty()) add(ContentAction.Call(content.number))
            add(ContentAction.Copy(content.body ?: content.number))
        }
        is EmailContent -> buildList<ContentAction> {
            add(ContentAction.SendEmail(content))
            content.to.firstOrNull()?.let { add(ContentAction.Copy(it, CopyLabel.EMAIL)) }
            add(ContentAction.Share(raw))
        }
        is GeoContent -> listOf(ContentAction.ShowOnMap(content), ContentAction.Copy(raw), ContentAction.Share(raw))
        is OtpContent -> listOf(
            ContentAction.Open(raw, OpenLabel.AUTHENTICATOR),
            ContentAction.Copy(raw, CopyLabel.CODE, sensitive = true),
        )
        is PaymentContent -> when (content.scheme) {
            PaymentScheme.UPI -> listOfNotNull(
                ContentAction.Open(raw, OpenLabel.PAYMENT_APP),
                content.account?.let { ContentAction.Copy(it, CopyLabel.ACCOUNT) },
            )
            // Pix and other EMVCo codes are pasted whole into a banking app ("copia e cola").
            PaymentScheme.PIX, PaymentScheme.EMV -> listOf(ContentAction.Copy(raw, CopyLabel.CODE), ContentAction.Share(raw))
            PaymentScheme.SEPA, PaymentScheme.SWISS -> listOfNotNull(
                content.account?.let { ContentAction.Copy(it, CopyLabel.ACCOUNT) },
                ContentAction.Copy(raw),
                ContentAction.Share(raw),
            )
        }
        is CryptoContent -> listOf(
            ContentAction.Open(raw, OpenLabel.WALLET),
            ContentAction.Copy(content.address, CopyLabel.ADDRESS),
            ContentAction.Share(raw),
        )
        is AppContent -> listOf(
            ContentAction.Open("market://details?id=" + content.packageName, OpenLabel.STORE),
            ContentAction.Share("https://play.google.com/store/apps/details?id=" + content.packageName),
        )
        is PasskeyContent -> listOf(ContentAction.Open(raw, OpenLabel.PASSKEY))
        is WifiDeviceContent -> listOf(ContentAction.ConnectDevice(raw), ContentAction.Copy(raw, CopyLabel.CODE))
        is MatterContent -> listOf(ContentAction.Copy(raw, CopyLabel.CODE), ContentAction.Share(raw))
        is HealthContent -> listOf(ContentAction.Copy(raw, CopyLabel.CODE))
        is ProductContent -> buildList<ContentAction> {
            add(ContentAction.WebSearch(content.code))
            if (content.type == ProductType.ISBN) {
                add(ContentAction.Open("https://openlibrary.org/isbn/" + content.code, OpenLabel.LIBRARY, browsable = true))
            } else if (content.type != ProductType.ISSN) {
                add(ContentAction.Open("https://world.openfoodfacts.org/product/" + (content.upcA ?: content.code), OpenLabel.FOOD_FACTS, browsable = true))
            }
            add(ContentAction.Copy(content.code, CopyLabel.NUMBER))
        }
        is Gs1Content -> buildList<ContentAction> {
            val gtin = content.gtin
            add(ContentAction.WebSearch(gtin ?: raw))
            if (gtin != null) {
                add(ContentAction.Open("https://world.openfoodfacts.org/product/" + gtin.trimStart('0').padStart(13, '0'), OpenLabel.FOOD_FACTS, browsable = true))
            }
            add(ContentAction.Copy(raw))
        }
        is BoardingPassContent -> listOf(ContentAction.Copy(content.pnr.ifEmpty { raw }, CopyLabel.CODE), ContentAction.Share(raw))
        is DriverLicenseContent -> listOf(ContentAction.Copy(raw))
        is BinaryContent -> listOf(ContentAction.Copy(content.hex), ContentAction.Share(content.hex))
        is TextContent -> listOf(ContentAction.Copy(raw), ContentAction.Share(raw), ContentAction.WebSearch(raw.take(MAX_SEARCH)))
    }

    private const val MAX_SEARCH = 200
}
