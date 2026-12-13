package io.github.eyalshimshi.qrscanner.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.actions.ContentAction
import io.github.eyalshimshi.qrscanner.actions.CopyLabel
import io.github.eyalshimshi.qrscanner.actions.OpenLabel

@Composable
fun actionLabel(action: ContentAction): String = stringResource(
    when (action) {
        is ContentAction.Open -> when (action.label) {
            OpenLabel.LINK -> R.string.action_open_link
            OpenLabel.APP -> R.string.action_open_app
            OpenLabel.FOOD_FACTS -> R.string.action_open_food_facts
            OpenLabel.LIBRARY -> R.string.action_open_library
            OpenLabel.STORE -> R.string.action_open_store
            OpenLabel.WALLET -> R.string.action_open_wallet
            OpenLabel.AUTHENTICATOR -> R.string.action_open_authenticator
            OpenLabel.PAYMENT_APP -> R.string.action_open_payment_app
            OpenLabel.PASSKEY -> R.string.action_continue_passkey
        }
        is ContentAction.JoinWifi -> R.string.action_join_wifi
        is ContentAction.AddContact -> R.string.action_add_contact
        is ContentAction.AddEvent -> R.string.action_add_event
        is ContentAction.Call -> R.string.action_call
        is ContentAction.SendSms -> R.string.action_send_sms
        is ContentAction.SendEmail -> R.string.action_send_email
        is ContentAction.ShowOnMap -> R.string.action_show_map
        is ContentAction.WebSearch -> R.string.action_search_web
        is ContentAction.ConnectDevice -> R.string.action_connect_device
        is ContentAction.Copy -> when (action.label) {
            CopyLabel.TEXT -> R.string.action_copy
            CopyLabel.PASSWORD -> R.string.action_copy_password
            CopyLabel.NUMBER -> R.string.action_copy_number
            CopyLabel.ADDRESS -> R.string.action_copy_address
            CopyLabel.ACCOUNT -> R.string.action_copy_account
            CopyLabel.CODE -> R.string.action_copy_code
            CopyLabel.LINK -> R.string.action_copy_link
            CopyLabel.EMAIL -> R.string.action_copy_email
        }
        is ContentAction.Share -> R.string.action_share
    },
)

fun actionIcon(action: ContentAction): ImageVector = when (action) {
    is ContentAction.Open -> if (action.label == OpenLabel.PASSKEY) AppIcons.Fingerprint else AppIcons.OpenInNew
    is ContentAction.JoinWifi -> AppIcons.Wifi
    is ContentAction.AddContact -> AppIcons.PersonAdd
    is ContentAction.AddEvent -> AppIcons.EventAvailable
    is ContentAction.Call -> AppIcons.Phone
    is ContentAction.SendSms -> AppIcons.Sms
    is ContentAction.SendEmail -> AppIcons.Email
    is ContentAction.ShowOnMap -> AppIcons.Map
    is ContentAction.WebSearch -> AppIcons.Search
    is ContentAction.ConnectDevice -> AppIcons.Wifi
    is ContentAction.Copy -> if (action.label == CopyLabel.PASSWORD) AppIcons.Key else AppIcons.ContentCopy
    is ContentAction.Share -> AppIcons.Share
}

/** The content type's icon in a squircle: this app's "artwork" (DESIGN-PHILOSOPHY §2.8). */
@Composable
fun TypeIcon(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 48.dp, iconScale: Float = 0.5f) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(size * iconScale))
    }
}

/**
 * A code's meaning and actions: shared by the result screen and the details screen (SPEC-02 §5.2).
 * [trailing] sits beside the title (the star); [footer] is the metadata line.
 */
@Composable
fun ResultContent(
    presentation: Presentation,
    actions: List<ContentAction>,
    onAction: (ContentAction) -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    footer: String? = null,
    titleMaxLines: Int = 4,
) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TypeIcon(presentation.icon)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(presentation.typeLabel),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = presentation.title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        textDirection = if (presentation.titleLtr) TextDirection.Ltr else TextDirection.Content,
                    ),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = titleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            trailing?.invoke()
        }
        presentation.subtitle?.let { subtitle ->
            Spacer(Modifier.height(8.dp))
            SelectionContainer {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        textDirection = if (presentation.subtitleLtr) TextDirection.Ltr else TextDirection.Content,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        presentation.note?.let { note ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (presentation.noteArg != null) stringResource(note, presentation.noteArg) else stringResource(note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (presentation.warnings.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(GroupShapes.Gap)) {
                presentation.warnings.forEachIndexed { index, warning ->
                    WarningLine(warning, groupItemShape(index, presentation.warnings.size))
                }
            }
        }
        if (presentation.fields.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            presentation.fields.forEach { FieldLine(it) }
        }
        if (actions.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            val primary = actions.first()
            Button(
                onClick = { onAction(primary) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Icon(actionIcon(primary), contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(actionLabel(primary), style = MaterialTheme.typography.titleMedium)
            }
            if (actions.size > 1) {
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    actions.drop(1).forEach { action ->
                        FilledTonalButton(onClick = { onAction(action) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(actionIcon(action), contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(actionLabel(action))
                        }
                    }
                }
            }
        }
        footer?.let {
            Spacer(Modifier.height(12.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WarningLine(warning: WarningRow, shape: androidx.compose.ui.graphics.Shape) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Icon(AppIcons.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            text = if (warning.arg != null) stringResource(warning.text, isolate(warning.arg)) else stringResource(warning.text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
    }
}

@Composable
private fun FieldLine(field: FieldRow) {
    var revealed by rememberSaveable(field.value) { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = 4.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = if (field.labelArg != null) stringResource(field.label, field.labelArg) else stringResource(field.label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val hidden = field.sensitive && !revealed
            SelectionContainer {
                Text(
                    text = if (hidden) "••••••••" else field.value,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        textDirection = if (field.ltr) TextDirection.Ltr else TextDirection.Content,
                    ),
                    fontFamily = if (field.monospace) FontFamily.Monospace else null,
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (field.sensitive) {
            IconButton(onClick = { revealed = !revealed }) {
                Icon(
                    imageVector = if (revealed) AppIcons.VisibilityOff else AppIcons.Visibility,
                    contentDescription = stringResource(if (revealed) R.string.cd_hide_password else R.string.cd_show_password),
                )
            }
        }
    }
}
