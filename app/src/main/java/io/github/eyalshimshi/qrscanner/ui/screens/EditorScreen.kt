@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.eyalshimshi.qrscanner.ui.screens

import android.text.format.DateFormat as AndroidDateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.actions.Launcher
import io.github.eyalshimshi.qrscanner.actions.Sharing
import io.github.eyalshimshi.qrscanner.content.WifiSecurity
import io.github.eyalshimshi.qrscanner.create.CodeImage
import io.github.eyalshimshi.qrscanner.create.Field
import io.github.eyalshimshi.qrscanner.create.InputCheck
import io.github.eyalshimshi.qrscanner.create.InputError
import io.github.eyalshimshi.qrscanner.create.PayloadBuilder
import io.github.eyalshimshi.qrscanner.create.Template
import io.github.eyalshimshi.qrscanner.scan.BarcodeFormat
import io.github.eyalshimshi.qrscanner.ui.FullScreenCode
import io.github.eyalshimshi.qrscanner.ui.LocalBottomBarPadding
import io.github.eyalshimshi.qrscanner.ui.MainViewModel
import io.github.eyalshimshi.qrscanner.ui.Rendered
import io.github.eyalshimshi.qrscanner.ui.UiMessage
import io.github.eyalshimshi.qrscanner.ui.components.AppIcons
import io.github.eyalshimshi.qrscanner.ui.components.CodeCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Date

/** Saves the editor's fields across rotation and process death. */
private val ValuesSaver = listSaver<SnapshotStateMap<String, String>, String>(
    save = { map -> map.flatMap { listOf(it.key, it.value) } },
    restore = { list -> mutableStateMapOf<String, String>().apply { list.chunked(2).forEach { if (it.size == 2) put(it[0], it[1]) } } },
)

private enum class PickerTarget { START_DATE, START_TIME, END_DATE, END_TIME }

/** Creates one kind of code, with a live, self-checked preview (SPEC-02 §5.6). */
@Composable
fun EditorScreen(viewModel: MainViewModel, template: Template, onBack: () -> Unit, onOpenMap: (latitude: String, longitude: String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val values = rememberSaveable(template, saver = ValuesSaver) {
        mutableStateMapOf<String, String>().apply {
            putAll(defaults(template))
            viewModel.pendingEditorValues?.let { putAll(it) }
            viewModel.pendingEditorValues = null
        }
    }
    // A place chosen on the map. Its name replaces the place name only if that wasn't typed.
    var mapName by rememberSaveable { mutableStateOf<String?>(null) }
    val pickedPlace by viewModel.pickedPlace.collectAsStateWithLifecycle()
    LaunchedEffect(pickedPlace) {
        val place = pickedPlace ?: return@LaunchedEffect
        if (template == Template.PLACE) {
            val fields = place.toFields()
            values[Field.LATITUDE] = fields.getValue(Field.LATITUDE)
            values[Field.LONGITUDE] = fields.getValue(Field.LONGITUDE)
            val label = values[Field.LABEL].orEmpty()
            if (label.isBlank() || label == mapName) {
                values[Field.LABEL] = fields[Field.LABEL].orEmpty()
                mapName = fields[Field.LABEL]
            }
        }
        viewModel.consumePickedPlace()
    }
    val check: InputCheck = PayloadBuilder.build(template, values.toMap())
    val payload = check.content
    var rendered by remember { mutableStateOf<Rendered?>(null) }
    var renderedPayload by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(payload) {
        if (payload == null) return@LaunchedEffect
        // Waits for a pause in typing before drawing.
        delay(if (renderedPayload == null) 0L else 150L)
        rendered = viewModel.render(template.format, payload)
        renderedPayload = payload
    }
    val upToDate = payload != null && payload == renderedPayload
    val bitmap = rendered?.bitmap
    val caption = if (template.format.isLinear && upToDate) payload else null
    var picker by remember { mutableStateOf<PickerTarget?>(null) }

    fun share() {
        val image = bitmap ?: return
        val text = payload ?: return
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                try {
                    val output = if (template.format.isLinear) CodeImage.withCaption(image, text) else image
                    Sharing.writePng(context, output, fileName(template.format))
                } catch (e: IOException) {
                    null
                }
            }
            if (file != null) {
                Sharing.shareFile(context, file, "image/png")
                viewModel.rememberCreated(text, template.format)
            }
        }
    }

    fun save() {
        val image = bitmap ?: return
        val text = payload ?: return
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                val output = if (template.format.isLinear) CodeImage.withCaption(image, text) else image
                Sharing.saveToGallery(context, output, fileName(template.format))
            }
            viewModel.showMessage(UiMessage(if (saved) R.string.message_saved_to_gallery else R.string.message_save_failed))
            if (saved) viewModel.rememberCreated(text, template.format)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        BackTopBar(title = templateName(template), onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = LocalBottomBarPadding.current + 24.dp),
        ) {
            CodeCard(
                bitmap = bitmap,
                caption = caption,
                contentDescription = stringResource(R.string.cd_code_image, formatLabel(template.format)),
                dimmed = !upToDate,
                onClick = if (upToDate && bitmap != null && payload != null) {
                    {
                        viewModel.showFullScreen(FullScreenCode(bitmap, caption))
                        viewModel.rememberCreated(payload, template.format)
                    }
                } else {
                    null
                },
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(12.dp))
            CheckLine(check = check, rendered = rendered, upToDate = upToDate)
            Spacer(Modifier.height(16.dp))

            TemplateFields(
                template = template,
                values = values,
                check = check,
                onPick = { picker = it },
                showMessage = viewModel::showMessage,
                onOpenMap = { onOpenMap(values[Field.LATITUDE].orEmpty(), values[Field.LONGITUDE].orEmpty()) },
            )

            Spacer(Modifier.height(20.dp))
            val ready = upToDate && bitmap != null && payload != null
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(onClick = { share() }, enabled = ready, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(AppIcons.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_share))
                }
                FilledTonalButton(onClick = { save() }, enabled = ready, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(AppIcons.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_save_image))
                }
                FilledTonalButton(
                    onClick = {
                        if (bitmap != null && payload != null) {
                            viewModel.showFullScreen(FullScreenCode(bitmap, caption))
                            viewModel.rememberCreated(payload, template.format)
                        }
                    },
                    enabled = ready,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(AppIcons.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_full_screen))
                }
                FilledTonalButton(
                    onClick = {
                        if (payload != null) {
                            Launcher.copy(context, payload, sensitive = template == Template.WIFI)
                            if (!Launcher.systemConfirmsCopies) viewModel.showMessage(UiMessage(R.string.message_copied))
                        }
                    },
                    enabled = payload != null,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(AppIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_copy_text))
                }
            }
        }
    }

    picker?.let { target ->
        EventPicker(
            target = target,
            values = values,
            onDone = { picker = null },
        )
    }
}

/** The line under the preview: why there's no code, or whether the code scans. */
@Composable
private fun CheckLine(check: InputCheck, rendered: Rendered?, upToDate: Boolean) {
    val error = check.error
    val (icon, text, isError) = when {
        error != null -> Triple(AppIcons.Warning, errorText(error, check.arg), true)
        check.content == null -> Triple(AppIcons.Info, stringResource(R.string.editor_fill_in), false)
        !upToDate -> Triple(AppIcons.Info, stringResource(R.string.editor_drawing), false)
        rendered?.failure != null -> Triple(AppIcons.Warning, stringResource(R.string.editor_cant_encode), true)
        rendered?.checked == true -> Triple(AppIcons.Check, stringResource(R.string.editor_scans_correctly), false)
        else -> Triple(AppIcons.Warning, stringResource(R.string.editor_hard_to_scan), true)
    }
    val color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(icon, contentDescription = null, tint = if (rendered?.checked == true && upToDate && error == null) MaterialTheme.colorScheme.primary else color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

@Composable
private fun errorText(error: InputError, arg: String?): String = when (error) {
    InputError.REQUIRED -> stringResource(R.string.error_required)
    InputError.DIGITS_ONLY -> stringResource(R.string.error_digits_only)
    InputError.WRONG_LENGTH -> {
        val digits = arg?.toIntOrNull() ?: 0
        stringResource(R.string.error_wrong_length, digits, digits + 1)
    }
    InputError.CHECK_DIGIT -> stringResource(R.string.error_check_digit, arg.orEmpty())
    InputError.UPCE_START -> stringResource(R.string.error_upce_start)
    InputError.EVEN_DIGITS -> stringResource(R.string.error_even_digits)
    InputError.PRINTABLE_ASCII -> stringResource(R.string.error_ascii)
    InputError.CODE39_CHARACTERS -> stringResource(R.string.error_code39)
    InputError.CODABAR_CHARACTERS -> stringResource(R.string.error_codabar)
    InputError.CODABAR_GUARDS -> stringResource(R.string.error_codabar_guards)
    InputError.TOO_LONG -> stringResource(R.string.error_too_long, arg?.toIntOrNull() ?: 0)
    InputError.LATITUDE -> stringResource(R.string.error_latitude)
    InputError.LONGITUDE -> stringResource(R.string.error_longitude)
    InputError.END_BEFORE_START -> stringResource(R.string.error_end_before_start)
    InputError.WIFI_PASSWORD_LENGTH -> stringResource(R.string.error_wifi_password)
    InputError.ISBN -> stringResource(R.string.error_isbn)
    InputError.GS1_FORMAT -> stringResource(R.string.error_gs1)
    InputError.GS1_VALUE -> stringResource(R.string.error_gs1_value, arg.orEmpty())
    InputError.LATIN_ONLY -> stringResource(R.string.error_latin)
    InputError.DATABAR_LIMITED_START -> stringResource(R.string.error_databar_limited)
    InputError.PZN_NUMBER -> stringResource(R.string.error_pzn)
}

/** Starting values: events start at the next full hour and last an hour. */
private fun defaults(template: Template): Map<String, String> = when (template) {
    Template.WIFI -> mapOf(Field.SECURITY to WifiSecurity.WPA.name, Field.HIDDEN to "false")
    Template.EVENT -> {
        val zone = ZoneId.systemDefault()
        val start = LocalDateTime.now(zone).truncatedTo(ChronoUnit.HOURS).plusHours(1).atZone(zone).toInstant().toEpochMilli()
        mapOf(Field.START to start.toString(), Field.END to (start + HOUR_MS).toString(), Field.ALL_DAY to "false")
    }
    else -> emptyMap()
}

private const val HOUR_MS = 60L * 60 * 1000

private fun fileName(format: BarcodeFormat): String =
    "qr-scanner-" + format.name.lowercase().replace('_', '-') + "-" + System.currentTimeMillis() + ".png"

@Composable
private fun TemplateFields(
    template: Template,
    values: SnapshotStateMap<String, String>,
    check: InputCheck,
    onPick: (PickerTarget) -> Unit,
    showMessage: (UiMessage) -> Unit,
    onOpenMap: () -> Unit,
) {
    fun value(key: String) = values[key].orEmpty()
    val set: (String, String) -> Unit = { key, value -> values[key] = value }
    when (template) {
        Template.TEXT -> TextInput(Field.TEXT, R.string.field_text, value(Field.TEXT), set, check, singleLine = false)
        Template.LINK -> TextInput(Field.URL, R.string.field_link, value(Field.URL), set, check, keyboardType = KeyboardType.Uri, ltr = true)
        Template.WIFI -> {
            CurrentNetworkButton(
                onNetwork = { network ->
                    values[Field.SSID] = network.ssid
                    values[Field.SECURITY] = network.security.name
                    values[Field.HIDDEN] = network.hidden.toString()
                },
                showMessage = showMessage,
            )
            TextInput(Field.SSID, R.string.field_network_name, value(Field.SSID), set, check)
            val security = PayloadBuilder.securityOf(value(Field.SECURITY))
            if (security != WifiSecurity.OPEN) {
                TextInput(Field.PASSWORD, R.string.field_password, value(Field.PASSWORD), set, check, keyboardType = KeyboardType.Password, password = true, ltr = true)
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.field_security), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            val options = listOf(WifiSecurity.WPA, WifiSecurity.WPA3, WifiSecurity.WEP, WifiSecurity.OPEN)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                options.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = security == option,
                        onClick = { values[Field.SECURITY] = option.name },
                        shape = SegmentedButtonDefaults.itemShape(index, options.size),
                        label = { Text(stringResource(securityShortLabel(option)), maxLines = 1) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            SwitchLine(R.string.field_hidden_network, value(Field.HIDDEN) == "true") { values[Field.HIDDEN] = it.toString() }
        }
        Template.CONTACT -> {
            ChooseContactButton(onContact = { contact -> values.putAll(contact.toFields()) }, showMessage = showMessage)
            TextInput(Field.FIRST_NAME, R.string.field_first_name, value(Field.FIRST_NAME), set, check, capitalization = KeyboardCapitalization.Words)
            TextInput(Field.LAST_NAME, R.string.field_last_name, value(Field.LAST_NAME), set, check, capitalization = KeyboardCapitalization.Words)
            TextInput(Field.PHONE, R.string.field_phone, value(Field.PHONE), set, check, keyboardType = KeyboardType.Phone, ltr = true)
            TextInput(Field.EMAIL, R.string.field_email, value(Field.EMAIL), set, check, keyboardType = KeyboardType.Email, ltr = true)
            EmailCompletions(value(Field.EMAIL)) { values[Field.EMAIL] = it }
            TextInput(Field.COMPANY, R.string.field_company, value(Field.COMPANY), set, check)
            TextInput(Field.JOB_TITLE, R.string.field_job_title, value(Field.JOB_TITLE), set, check)
            TextInput(Field.ADDRESS, R.string.field_address, value(Field.ADDRESS), set, check, singleLine = false)
            TextInput(Field.WEBSITE, R.string.field_website, value(Field.WEBSITE), set, check, keyboardType = KeyboardType.Uri, ltr = true)
            TextInput(Field.NOTE, R.string.field_note, value(Field.NOTE), set, check, singleLine = false)
        }
        Template.EMAIL -> {
            TextInput(Field.TO, R.string.field_to, value(Field.TO), set, check, keyboardType = KeyboardType.Email, ltr = true)
            EmailCompletions(value(Field.TO)) { values[Field.TO] = it }
            TextInput(Field.SUBJECT, R.string.field_subject, value(Field.SUBJECT), set, check)
            TextInput(Field.BODY, R.string.field_message, value(Field.BODY), set, check, singleLine = false)
        }
        Template.PHONE -> TextInput(
            Field.NUMBER, R.string.field_phone, value(Field.NUMBER), set, check, keyboardType = KeyboardType.Phone, ltr = true,
            trailing = { ChooseNumberButton(onNumber = { values[Field.NUMBER] = it }, showMessage = showMessage) },
        )
        Template.SMS -> {
            TextInput(
                Field.NUMBER, R.string.field_phone, value(Field.NUMBER), set, check, keyboardType = KeyboardType.Phone, ltr = true,
                trailing = { ChooseNumberButton(onNumber = { values[Field.NUMBER] = it }, showMessage = showMessage) },
            )
            TextInput(Field.MESSAGE, R.string.field_message, value(Field.MESSAGE), set, check, singleLine = false)
        }
        Template.PLACE -> {
            ChooseOnMapButton(onClick = onOpenMap)
            TextInput(Field.LATITUDE, R.string.field_latitude, value(Field.LATITUDE), set, check, keyboardType = KeyboardType.Decimal, ltr = true)
            TextInput(Field.LONGITUDE, R.string.field_longitude, value(Field.LONGITUDE), set, check, keyboardType = KeyboardType.Decimal, ltr = true)
            TextInput(Field.LABEL, R.string.field_place_name, value(Field.LABEL), set, check)
        }
        Template.EVENT -> {
            TextInput(Field.TITLE, R.string.field_title, value(Field.TITLE), set, check, capitalization = KeyboardCapitalization.Sentences)
            val allDay = value(Field.ALL_DAY) == "true"
            SwitchLine(R.string.field_all_day, allDay) { values[Field.ALL_DAY] = it.toString() }
            DateTimeLine(R.string.field_starts, value(Field.START).toLongOrNull(), allDay, onDate = { onPick(PickerTarget.START_DATE) }, onTime = { onPick(PickerTarget.START_TIME) })
            DateTimeLine(R.string.field_ends, value(Field.END).toLongOrNull(), allDay, onDate = { onPick(PickerTarget.END_DATE) }, onTime = { onPick(PickerTarget.END_TIME) })
            if (check.field == Field.END && check.error != null) {
                Text(errorText(check.error, check.arg), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            TextInput(Field.LOCATION, R.string.field_location, value(Field.LOCATION), set, check)
            TextInput(Field.DESCRIPTION, R.string.field_description, value(Field.DESCRIPTION), set, check, singleLine = false)
        }
        else -> {
            val numeric = template in NUMERIC_TEMPLATES
            TextInput(
                key = Field.CONTENT,
                label = R.string.field_content,
                value = value(Field.CONTENT),
                onChange = set,
                check = check,
                singleLine = template.format.isLinear,
                keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text,
                ltr = template.format.isLinear,
                help = barcodeHelp(template),
                capitalization = if (template == Template.CODE_39 || template == Template.CODE_93) KeyboardCapitalization.Characters else KeyboardCapitalization.None,
            )
        }
    }
}

@Composable
private fun TextInput(
    key: String,
    label: Int,
    value: String,
    onChange: (String, String) -> Unit,
    check: InputCheck,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    ltr: Boolean = false,
    help: Int? = null,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    trailing: (@Composable () -> Unit)? = null,
) {
    var visible by rememberSaveable { mutableStateOf(false) }
    val error = if (check.field == key) check.error else null
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(key, it) },
        label = { Text(stringResource(label)) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        isError = error != null,
        supportingText = when {
            error != null -> {
                { Text(errorText(error, check.arg)) }
            }
            help != null -> {
                { Text(stringResource(help)) }
            }
            else -> null
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            capitalization = if (password || keyboardType != KeyboardType.Text) KeyboardCapitalization.None else capitalization,
        ),
        visualTransformation = if (password && !visible) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (password) {
            {
                IconButton(onClick = { visible = !visible }) {
                    Icon(
                        imageVector = if (visible) AppIcons.VisibilityOff else AppIcons.Visibility,
                        contentDescription = stringResource(if (visible) R.string.cd_hide_password else R.string.cd_show_password),
                    )
                }
            }
        } else {
            trailing
        },
        textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = if (ltr) TextDirection.Ltr else TextDirection.Content),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    )
}

@Composable
private fun SwitchLine(label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun DateTimeLine(label: Int, millis: Long?, allDay: Boolean, onDate: () -> Unit, onTime: () -> Unit) {
    val context = LocalContext.current
    val date = millis?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) } ?: "—"
    val time = millis?.let { AndroidDateFormat.getTimeFormat(context).format(Date(it)) } ?: "—"
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = onDate) { Text(date) }
        if (!allDay) {
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = onTime) { Text(time) }
        }
    }
}

/** Date and time pickers for events. Dates keep the time of day; times keep the date. */
@Composable
private fun EventPicker(target: PickerTarget, values: SnapshotStateMap<String, String>, onDone: () -> Unit) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val key = if (target == PickerTarget.START_DATE || target == PickerTarget.START_TIME) Field.START else Field.END
    val current = values[key]?.toLongOrNull() ?: System.currentTimeMillis()
    val local = Instant.ofEpochMilli(current).atZone(zone).toLocalDateTime()
    fun store(newLocal: LocalDateTime) {
        val newMillis = newLocal.atZone(zone).toInstant().toEpochMilli()
        val oldStart = values[Field.START]?.toLongOrNull()
        val oldEnd = values[Field.END]?.toLongOrNull()
        values[key] = newMillis.toString()
        // Moving the start keeps the event's length.
        if (key == Field.START && oldStart != null && oldEnd != null) values[Field.END] = (newMillis + (oldEnd - oldStart)).toString()
    }
    if (target == PickerTarget.START_DATE || target == PickerTarget.END_DATE) {
        // The date picker works in UTC days.
        val state = rememberDatePickerState(initialSelectedDateMillis = local.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = onDone,
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { utc ->
                            val day = Instant.ofEpochMilli(utc).atZone(ZoneOffset.UTC).toLocalDate()
                            store(LocalDateTime.of(day, local.toLocalTime()))
                        }
                        onDone()
                    },
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.action_cancel)) } },
        ) {
            DatePicker(state = state)
        }
    } else {
        val state = rememberTimePickerState(initialHour = local.hour, initialMinute = local.minute, is24Hour = AndroidDateFormat.is24HourFormat(context))
        AlertDialog(
            onDismissRequest = onDone,
            confirmButton = {
                TextButton(
                    onClick = {
                        store(LocalDateTime.of(local.toLocalDate(), LocalTime.of(state.hour, state.minute)))
                        onDone()
                    },
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.action_cancel)) } },
            text = { TimePicker(state = state) },
        )
    }
}

private fun securityShortLabel(security: WifiSecurity): Int = when (security) {
    WifiSecurity.WPA -> R.string.security_short_wpa
    WifiSecurity.WPA3 -> R.string.security_short_wpa3
    WifiSecurity.WEP -> R.string.security_short_wep
    else -> R.string.security_short_none
}

/** Barcodes typed with the number keyboard. */
private val NUMERIC_TEMPLATES = setOf(
    Template.EAN_13, Template.EAN_8, Template.UPC_A, Template.UPC_E, Template.ITF, Template.ITF_14,
    Template.DATA_BAR, Template.DATA_BAR_LIMITED, Template.CODE_32, Template.PZN,
)

private fun barcodeHelp(template: Template): Int = when (template) {
    Template.EAN_13 -> R.string.help_ean13
    Template.EAN_8 -> R.string.help_ean8
    Template.UPC_A -> R.string.help_upca
    Template.UPC_E -> R.string.help_upce
    Template.ISBN -> R.string.help_isbn
    Template.CODE_128, Template.TELEPEN -> R.string.help_code128
    Template.CODE_39_FULL_ASCII -> R.string.help_code39_full
    Template.CODE_39, Template.CODE_93 -> R.string.help_code39
    Template.ITF -> R.string.help_itf
    Template.ITF_14 -> R.string.help_itf14
    Template.CODABAR -> R.string.help_codabar
    Template.GS1_128, Template.DATA_BAR_EXPANDED -> R.string.help_gs1
    Template.DATA_BAR -> R.string.help_databar
    Template.DATA_BAR_LIMITED -> R.string.help_databar_limited
    Template.CODE_32 -> R.string.help_code32
    Template.PZN -> R.string.help_pzn
    Template.MICRO_QR -> R.string.help_micro_qr
    Template.MAXICODE -> R.string.help_maxicode
    else -> R.string.help_any_text
}

