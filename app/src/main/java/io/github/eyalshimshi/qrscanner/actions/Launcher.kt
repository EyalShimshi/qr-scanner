package io.github.eyalshimshi.qrscanner.actions

import android.app.Activity
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.os.PersistableBundle
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Settings
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.content.GeoContent
import io.github.eyalshimshi.qrscanner.content.WifiContent
import io.github.eyalshimshi.qrscanner.content.WifiSecurity

/** What happened when an action ran; the UI turns this into a message where needed. */
enum class Outcome {
    DONE,

    /** Copied; Android 13+ confirms copies itself, earlier versions need our message. */
    COPIED,

    /** No app on the phone handles it. */
    NO_APP,

    /** Wi-Fi couldn't be saved directly: the password was copied and Wi-Fi settings opened. */
    WIFI_FALLBACK,

    /** This phone can't connect devices with Wi-Fi Easy Connect. */
    UNSUPPORTED,
}

/** Runs [ContentAction]s with Android intents (SPEC-03 §8). Every launch catches a missing app. */
object Launcher {

    fun perform(context: Context, action: ContentAction): Outcome = when (action) {
        is ContentAction.Open -> {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(action.uri))
            if (action.browsable) intent.addCategory(Intent.CATEGORY_BROWSABLE)
            start(context, intent)
        }
        is ContentAction.JoinWifi -> joinWifi(context, action.wifi)
        is ContentAction.AddContact -> start(context, contactIntent(action))
        is ContentAction.AddEvent -> start(context, eventIntent(action))
        is ContentAction.Call -> start(context, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", action.number, null)))
        is ContentAction.SendSms -> start(
            context,
            Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", action.number, null)).apply {
                action.body?.let { putExtra("sms_body", it) }
            },
        )
        is ContentAction.SendEmail -> start(
            context,
            Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
                putExtra(Intent.EXTRA_EMAIL, action.email.to.toTypedArray())
                if (action.email.cc.isNotEmpty()) putExtra(Intent.EXTRA_CC, action.email.cc.toTypedArray())
                if (action.email.bcc.isNotEmpty()) putExtra(Intent.EXTRA_BCC, action.email.bcc.toTypedArray())
                action.email.subject?.let { putExtra(Intent.EXTRA_SUBJECT, it) }
                action.email.body?.let { putExtra(Intent.EXTRA_TEXT, it) }
            },
        )
        is ContentAction.ShowOnMap -> start(context, Intent(Intent.ACTION_VIEW, geoUri(action.geo)))
        is ContentAction.WebSearch -> {
            val search = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, action.query)
            val outcome = start(context, search)
            if (outcome == Outcome.NO_APP) {
                start(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://duckduckgo.com/?q=" + Uri.encode(action.query))).addCategory(Intent.CATEGORY_BROWSABLE))
            } else {
                outcome
            }
        }
        is ContentAction.ConnectDevice -> {
            val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
            if (wifi == null || !wifi.isEasyConnectSupported) {
                Outcome.UNSUPPORTED
            } else {
                start(context, Intent(Settings.ACTION_PROCESS_WIFI_EASY_CONNECT_URI, Uri.parse(action.uri)))
            }
        }
        is ContentAction.Copy -> {
            copy(context, action.text, action.sensitive)
            Outcome.COPIED
        }
        is ContentAction.Share -> {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, action.text)
            start(context, Intent.createChooser(send, null))
        }
    }

    fun start(context: Context, intent: Intent): Outcome {
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            Outcome.DONE
        } catch (e: ActivityNotFoundException) {
            Outcome.NO_APP
        } catch (e: SecurityException) {
            Outcome.NO_APP
        }
    }

    /**
     * Opens [url] in a browser, never in an app that claims the link (GitHub's app would take a
     * release's APK link): the browser downloads files, such as updates (SPEC.md D-29).
     */
    fun openInBrowser(context: Context, url: String): Outcome {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
        intent.selector = Intent(Intent.ACTION_VIEW, Uri.parse("https://")).addCategory(Intent.CATEGORY_BROWSABLE)
        val outcome = start(context, intent)
        return if (outcome == Outcome.NO_APP) start(context, Intent(Intent.ACTION_VIEW, Uri.parse(url))) else outcome
    }

    /** Copies [text]; passwords and secrets are marked sensitive so the keyboard and previews hide them. */
    fun copy(context: Context, text: String, sensitive: Boolean = false) {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        val clip = ClipData.newPlainText(context.getString(R.string.app_name), text)
        if (sensitive) {
            val key = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE"
            clip.description.extras = PersistableBundle().apply { putBoolean(key, true) }
        }
        clipboard.setPrimaryClip(clip)
    }

    /** Android 13+ shows its own confirmation when something is copied. */
    val systemConfirmsCopies: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /**
     * Saves the network through the system's "Save this network?" sheet (Android 11+). WEP, enterprise
     * networks and passwords Android won't take fall back to copying the password and opening Wi-Fi.
     */
    private fun joinWifi(context: Context, wifi: WifiContent): Outcome {
        val suggestion = try {
            val builder = WifiNetworkSuggestion.Builder().setSsid(wifi.ssid)
            val password = wifi.password.orEmpty()
            // An empty passphrase would silently make an open network, so it falls back instead.
            val configured = when (wifi.security) {
                WifiSecurity.OPEN -> true
                WifiSecurity.WPA -> {
                    if (password.isNotEmpty()) builder.setWpa2Passphrase(password)
                    password.isNotEmpty()
                }
                WifiSecurity.WPA3 -> {
                    if (password.isNotEmpty()) builder.setWpa3Passphrase(password)
                    password.isNotEmpty()
                }
                WifiSecurity.WEP, WifiSecurity.ENTERPRISE -> false
            }
            if (!configured) return wifiFallback(context, wifi)
            if (wifi.hidden) builder.setIsHiddenSsid(true)
            builder.build()
        } catch (e: IllegalArgumentException) {
            return wifiFallback(context, wifi)
        } catch (e: IllegalStateException) {
            return wifiFallback(context, wifi)
        }
        val intent = Intent(Settings.ACTION_WIFI_ADD_NETWORKS)
            .putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, arrayListOf(suggestion))
        return when (start(context, intent)) {
            Outcome.DONE -> Outcome.DONE
            else -> wifiFallback(context, wifi)
        }
    }

    private fun wifiFallback(context: Context, wifi: WifiContent): Outcome {
        wifi.password?.let { copy(context, it, sensitive = true) }
        val panel = start(context, Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
        if (panel == Outcome.NO_APP) start(context, Intent(Settings.ACTION_WIFI_SETTINGS))
        return Outcome.WIFI_FALLBACK
    }

    private fun contactIntent(action: ContentAction.AddContact): Intent {
        val contact = action.contact
        return Intent(ContactsContract.Intents.Insert.ACTION).apply {
            type = ContactsContract.RawContacts.CONTENT_TYPE
            contact.name?.let { putExtra(ContactsContract.Intents.Insert.NAME, it) }
            contact.organization?.let { putExtra(ContactsContract.Intents.Insert.COMPANY, it) }
            contact.title?.let { putExtra(ContactsContract.Intents.Insert.JOB_TITLE, it) }
            contact.phones.getOrNull(0)?.let { putExtra(ContactsContract.Intents.Insert.PHONE, it) }
            contact.phones.getOrNull(1)?.let { putExtra(ContactsContract.Intents.Insert.SECONDARY_PHONE, it) }
            contact.phones.getOrNull(2)?.let { putExtra(ContactsContract.Intents.Insert.TERTIARY_PHONE, it) }
            contact.emails.getOrNull(0)?.let { putExtra(ContactsContract.Intents.Insert.EMAIL, it) }
            contact.emails.getOrNull(1)?.let { putExtra(ContactsContract.Intents.Insert.SECONDARY_EMAIL, it) }
            contact.addresses.firstOrNull()?.let { putExtra(ContactsContract.Intents.Insert.POSTAL, it) }
            val notes = listOfNotNull(contact.note, contact.birthday?.let { "🎂 $it" }).joinToString("\n")
            if (notes.isNotEmpty()) putExtra(ContactsContract.Intents.Insert.NOTES, notes)
            if (contact.urls.isNotEmpty()) {
                val rows = ArrayList<ContentValues>()
                for (url in contact.urls) {
                    rows.add(
                        ContentValues().apply {
                            put(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE)
                            put(ContactsContract.CommonDataKinds.Website.URL, url)
                            put(ContactsContract.CommonDataKinds.Website.TYPE, ContactsContract.CommonDataKinds.Website.TYPE_HOMEPAGE)
                        },
                    )
                }
                putParcelableArrayListExtra(ContactsContract.Intents.Insert.DATA, rows)
            }
        }
    }

    private fun eventIntent(action: ContentAction.AddEvent): Intent {
        val event = action.event
        return Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI).apply {
            event.summary?.let { putExtra(CalendarContract.Events.TITLE, it) }
            event.start?.let {
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, it.epochMillis)
                if (it.allDay) putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
            }
            event.end?.let { putExtra(CalendarContract.EXTRA_EVENT_END_TIME, it.epochMillis) }
            event.location?.let { putExtra(CalendarContract.Events.EVENT_LOCATION, it) }
            event.description?.let { putExtra(CalendarContract.Events.DESCRIPTION, it) }
        }
    }

    private fun geoUri(geo: GeoContent): Uri {
        val lat = geo.latitude
        val lon = geo.longitude
        return if (lat != null && lon != null) {
            val label = geo.label?.let { "(" + Uri.encode(it) + ")" }.orEmpty()
            Uri.parse("geo:$lat,$lon?q=$lat,$lon$label")
        } else {
            Uri.parse("geo:0,0?q=" + Uri.encode(geo.query.orEmpty()))
        }
    }
}
