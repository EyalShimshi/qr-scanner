package io.github.eyalshimshi.qrscanner.actions

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.net.wifi.SupplicantState
import android.net.wifi.WifiManager
import android.os.Build
import android.os.CancellationSignal
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds
import androidx.core.content.ContextCompat
import io.github.eyalshimshi.qrscanner.content.WifiSecurity
import io.github.eyalshimshi.qrscanner.create.CurrentNetwork
import io.github.eyalshimshi.qrscanner.create.PickedContact
import io.github.eyalshimshi.qrscanner.create.PickedValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume

fun Context.hasPermission(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

/**
 * Contacts for Create (SPEC.md D-30). Android's pickers give QR Scanner the one contact or number
 * the user taps; reading more of a contact than its name needs the contacts permission.
 */
object ContactsReader {

    /** The number at [uri], from Android's phone-number picker; no permission needed. */
    fun phoneNumber(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(CommonDataKinds.Phone.NUMBER), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.trim()?.takeIf { it.isNotEmpty() } else null
            }
        } catch (e: RuntimeException) {
            null
        }
    }

    /** The name of the contact at [contactUri], which the contact picker lets any app read. */
    fun name(context: Context, contactUri: Uri): PickedContact? {
        return try {
            context.contentResolver.query(contactUri, arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) PickedContact(displayName = cursor.getString(0)) else null
            }
        } catch (e: RuntimeException) {
            null
        }
    }

    /** Everything Create → Contact uses from the contact at [contactUri]. Needs READ_CONTACTS. */
    fun contact(context: Context, contactUri: Uri): PickedContact? {
        return try {
            readContact(context, contactUri)
        } catch (e: RuntimeException) {
            null
        }
    }

    private fun readContact(context: Context, contactUri: Uri): PickedContact? {
        val resolver = context.contentResolver
        val (id, displayName) = resolver.query(contactUri, arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) to cursor.getString(1) else null }
            ?: return null
        var given: String? = null
        var middle: String? = null
        var family: String? = null
        var company: String? = null
        var title: String? = null
        var address: String? = null
        var website: String? = null
        var note: String? = null
        val phones = ArrayList<PickedValue>()
        val emails = ArrayList<PickedValue>()
        val columns = arrayOf(
            ContactsContract.Data.MIMETYPE,
            ContactsContract.Data.DATA1,
            ContactsContract.Data.DATA2,
            ContactsContract.Data.DATA3,
            ContactsContract.Data.DATA4,
            ContactsContract.Data.DATA5,
            ContactsContract.Data.IS_PRIMARY,
        )
        resolver.query(ContactsContract.Data.CONTENT_URI, columns, "${ContactsContract.Data.CONTACT_ID} = ?", arrayOf(id.toString()), null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val value = cursor.getString(1)?.trim()?.takeIf { it.isNotEmpty() }
                val primary = cursor.getInt(6) != 0
                when (cursor.getString(0)) {
                    CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE -> {
                        // GIVEN_NAME, FAMILY_NAME and MIDDLE_NAME are DATA2, DATA3 and DATA5.
                        given = cursor.getString(2)
                        family = cursor.getString(3)
                        middle = cursor.getString(5)
                    }
                    CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> if (value != null) {
                        phones += PickedValue(value, primary, mobile = cursor.getInt(2) == CommonDataKinds.Phone.TYPE_MOBILE)
                    }
                    CommonDataKinds.Email.CONTENT_ITEM_TYPE -> if (value != null) emails += PickedValue(value, primary)
                    CommonDataKinds.Organization.CONTENT_ITEM_TYPE -> {
                        // COMPANY is DATA1, TITLE is DATA4.
                        if (company == null) company = value
                        if (title == null) title = cursor.getString(4)?.trim()?.takeIf { it.isNotEmpty() }
                    }
                    CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE -> if (address == null) address = value
                    CommonDataKinds.Website.CONTENT_ITEM_TYPE -> if (website == null) website = value
                    CommonDataKinds.Note.CONTENT_ITEM_TYPE -> if (note == null) note = value
                }
            }
        }
        return PickedContact(displayName, given, middle, family, phones, emails, company, title, address, website, note)
    }
}

/** The Wi-Fi network the phone is connected to, for Create → Wi-Fi (SPEC.md D-30). */
object CurrentWifi {

    sealed interface Reading {
        data class Network(val ssid: String, val security: WifiSecurity, val hidden: Boolean) : Reading
        data object NotConnected : Reading

        /** Android shows the name only while location is on. */
        data object LocationOff : Reading

        /** Connected, but Android didn't give the name (approximate location only, or a name that isn't text). */
        data object NoName : Reading
    }

    /** Needs ACCESS_FINE_LOCATION; the caller asks for it first. */
    @SuppressLint("MissingPermission")
    fun read(context: Context): Reading {
        val wifi = context.applicationContext.getSystemService(WifiManager::class.java) ?: return Reading.NotConnected
        if (!wifi.isWifiEnabled) return Reading.NotConnected
        @Suppress("DEPRECATION")
        val info = wifi.connectionInfo ?: return Reading.NotConnected
        if (info.supplicantState != SupplicantState.COMPLETED) return Reading.NotConnected
        val location = context.getSystemService(LocationManager::class.java)
        if (location != null && !location.isLocationEnabled) return Reading.LocationOff
        val ssid = CurrentNetwork.ssid(info.ssid) ?: return Reading.NoName
        // The scan results list everything the network accepts; a network taking WPA2 and WPA3 gets WPA.
        val capabilities = try {
            wifi.scanResults?.firstOrNull { it.BSSID == info.bssid }?.capabilities
        } catch (e: SecurityException) {
            null
        }
        val security = capabilities?.let(CurrentNetwork::securityFromCapabilities)
            ?: (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) CurrentNetwork.securityFromType(info.currentSecurityType) else null)
            ?: WifiSecurity.WPA
        return Reading.Network(ssid, security, info.hiddenSSID)
    }
}

/** The phone's location, for the place picker's *My location* (SPEC.md D-30). */
object DeviceLocation {

    fun isEnabled(context: Context): Boolean = context.getSystemService(LocationManager::class.java)?.isLocationEnabled == true

    /** The freshest location Android already has, or null. Needs a location permission. */
    @SuppressLint("MissingPermission")
    fun lastKnown(context: Context): Location? {
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        return try {
            manager.getProviders(true).mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }
        } catch (e: SecurityException) {
            null
        }
    }

    /** A new reading of the location, or null when none comes (Android gives up after about 30 s). */
    @SuppressLint("MissingPermission")
    suspend fun current(context: Context): Location? {
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val provider = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && manager.hasProvider(LocationManager.FUSED_PROVIDER) -> LocationManager.FUSED_PROVIDER
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> return null
        }
        return suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            try {
                manager.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(context)) { location ->
                    if (continuation.isActive) continuation.resume(location)
                }
            } catch (e: SecurityException) {
                continuation.resume(null)
            } catch (e: IllegalArgumentException) {
                continuation.resume(null)
            }
        }
    }
}

/** A place found by name: what to call it, and where it is. */
data class FoundPlace(val name: String, val detail: String?, val latitude: Double, val longitude: Double)

/**
 * Finding places by name, and naming the place under the pin, with Android's own geocoder (Google's
 * service on most phones; absent on some). The text typed is sent there, nothing else.
 */
object Places {

    fun available(): Boolean = Geocoder.isPresent()

    /** Up to five places matching [query]; null when the search couldn't be done (offline). */
    suspend fun search(context: Context, query: String): List<FoundPlace>? {
        val geocoder = Geocoder(context, Locale.getDefault())
        val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine<List<Address>?> { continuation ->
                geocoder.getFromLocationName(
                    query,
                    MAX_RESULTS,
                    object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) {
                            if (continuation.isActive) continuation.resume(addresses.toList())
                        }

                        override fun onError(errorMessage: String?) {
                            if (continuation.isActive) continuation.resume(null)
                        }
                    },
                )
            }
        } else {
            withContext(Dispatchers.IO) {
                try {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocationName(query, MAX_RESULTS).orEmpty()
                } catch (e: IOException) {
                    null
                } catch (e: IllegalArgumentException) {
                    null
                }
            }
        }
        return addresses?.mapNotNull { address ->
            if (!address.hasLatitude() || !address.hasLongitude()) return@mapNotNull null
            val line = address.getAddressLine(0)
            val feature = address.featureName?.takeIf { name -> name.isNotBlank() && name.any { !it.isDigit() } }
            FoundPlace(feature ?: line ?: query, line?.takeIf { it != feature }, address.latitude, address.longitude)
        }
    }

    /** The address at a point, or null. */
    suspend fun nameAt(context: Context, latitude: Double, longitude: Double): String? {
        val geocoder = Geocoder(context, Locale.getDefault())
        val address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine<Address?> { continuation ->
                geocoder.getFromLocation(
                    latitude,
                    longitude,
                    1,
                    object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) {
                            if (continuation.isActive) continuation.resume(addresses.firstOrNull())
                        }

                        override fun onError(errorMessage: String?) {
                            if (continuation.isActive) continuation.resume(null)
                        }
                    },
                )
            }
        } else {
            withContext(Dispatchers.IO) {
                try {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
                } catch (e: IOException) {
                    null
                } catch (e: IllegalArgumentException) {
                    null
                }
            }
        }
        return address?.getAddressLine(0)?.takeIf { it.isNotBlank() }
    }

    private const val MAX_RESULTS = 5
}
