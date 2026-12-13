package io.github.eyalshimshi.qrscanner.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.actions.ContactsReader
import io.github.eyalshimshi.qrscanner.actions.CurrentWifi
import io.github.eyalshimshi.qrscanner.actions.hasPermission
import io.github.eyalshimshi.qrscanner.create.EmailDomains
import io.github.eyalshimshi.qrscanner.create.PickedContact
import io.github.eyalshimshi.qrscanner.ui.UiMessage
import io.github.eyalshimshi.qrscanner.ui.components.AppIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Android's phone-number picker: the user taps one number from their contacts, which needs no permission. */
private class PickPhoneNumber : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit): Intent =
        Intent(Intent.ACTION_PICK).setType(ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = if (resultCode == Activity.RESULT_OK) intent?.data else null
}

private fun appSettings(context: Context): () -> Unit = {
    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
}

private fun locationSettings(context: Context): () -> Unit = {
    context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
}

/** A phone field's button that fills it with a number chosen from the contacts (Create → Phone and SMS). */
@Composable
fun ChooseNumberButton(onNumber: (String) -> Unit, showMessage: (UiMessage) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(PickPhoneNumber()) { uri ->
        if (uri != null) {
            scope.launch {
                val number = withContext(Dispatchers.IO) { ContactsReader.phoneNumber(context, uri) }
                if (number != null) onNumber(number) else showMessage(UiMessage(R.string.message_contact_unreadable))
            }
        }
    }
    IconButton(
        onClick = {
            try {
                picker.launch(Unit)
            } catch (e: ActivityNotFoundException) {
                showMessage(UiMessage(R.string.message_no_app))
            }
        },
    ) {
        Icon(AppIcons.Contacts, contentDescription = stringResource(R.string.cd_choose_from_contacts))
    }
}

/**
 * Create → Contact's *Choose a contact*: Android's contact picker, then the contacts permission (asked
 * the first time) to read the chosen contact's numbers, addresses and the rest. Without it only the
 * name is filled in (SPEC.md D-30).
 */
@Composable
fun ChooseContactButton(onContact: (PickedContact) -> Unit, showMessage: (UiMessage) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // The contact picked while Android asks for the permission.
    var waiting by rememberSaveable { mutableStateOf<String?>(null) }

    fun fill(uri: Uri, complete: Boolean) {
        scope.launch {
            val contact = withContext(Dispatchers.IO) {
                if (complete) ContactsReader.contact(context, uri) else ContactsReader.name(context, uri)
            }
            if (contact == null) {
                showMessage(UiMessage(R.string.message_contact_unreadable))
            } else {
                onContact(contact)
                if (!complete) showMessage(UiMessage(R.string.message_contact_name_only, action = R.string.action_open_settings, onAction = appSettings(context)))
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val uri = waiting?.let(Uri::parse)
        waiting = null
        if (uri != null) fill(uri, granted)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (context.hasPermission(Manifest.permission.READ_CONTACTS)) {
            fill(uri, complete = true)
        } else {
            waiting = uri.toString()
            permission.launch(Manifest.permission.READ_CONTACTS)
        }
    }
    PickerButton(AppIcons.Contacts, stringResource(R.string.action_choose_contact)) {
        try {
            picker.launch(null)
        } catch (e: ActivityNotFoundException) {
            showMessage(UiMessage(R.string.message_no_app))
        }
    }
}

/**
 * Create → Wi-Fi's *Use the current network*: fills the connected network's name and security. Android
 * shows a network's name only to apps allowed precise location, so that's asked the first time; no
 * app can read saved passwords (SPEC.md D-30).
 */
@Composable
fun CurrentNetworkButton(onNetwork: (CurrentWifi.Reading.Network) -> Unit, showMessage: (UiMessage) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun read() {
        scope.launch {
            val reading = withContext(Dispatchers.IO) { CurrentWifi.read(context) }
            when (reading) {
                is CurrentWifi.Reading.Network -> {
                    onNetwork(reading)
                    showMessage(UiMessage(R.string.message_wifi_filled, listOf(reading.ssid)))
                }
                CurrentWifi.Reading.NotConnected -> showMessage(UiMessage(R.string.message_wifi_not_connected))
                CurrentWifi.Reading.LocationOff ->
                    showMessage(UiMessage(R.string.message_wifi_location_off, action = R.string.action_turn_on, onAction = locationSettings(context)))
                CurrentWifi.Reading.NoName -> showMessage(
                    if (context.hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) {
                        UiMessage(R.string.message_wifi_no_name)
                    } else {
                        UiMessage(R.string.message_wifi_denied, action = R.string.action_open_settings, onAction = appSettings(context))
                    },
                )
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            read()
        } else {
            showMessage(UiMessage(R.string.message_wifi_denied, action = R.string.action_open_settings, onAction = appSettings(context)))
        }
    }
    PickerButton(AppIcons.WifiFind, stringResource(R.string.action_use_current_network)) {
        if (context.hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) {
            read()
        } else {
            permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
}

/** Create → Place's *Choose on the map*. */
@Composable
fun ChooseOnMapButton(onClick: () -> Unit) {
    PickerButton(AppIcons.Map, stringResource(R.string.action_choose_on_map), onClick)
}

@Composable
private fun PickerButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(bottom = 8.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

/** Chips that finish the email address being typed with a common provider ("@gmail.com"). */
@Composable
fun EmailCompletions(text: String, onPick: (String) -> Unit) {
    val completions = remember(text) { EmailDomains.complete(text) }
    if (completions.isEmpty()) return
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
    ) {
        completions.forEach { completion ->
            SuggestionChip(
                onClick = { onPick(completion.text) },
                // Addresses read left to right, also in Hebrew.
                label = { Text(completion.label, style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)) },
            )
        }
    }
}
