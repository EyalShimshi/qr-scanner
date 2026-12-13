package io.github.eyalshimshi.qrscanner.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.create.Template
import io.github.eyalshimshi.qrscanner.create.TemplateGroup
import io.github.eyalshimshi.qrscanner.ui.LocalBottomBarPadding
import io.github.eyalshimshi.qrscanner.ui.components.AppIcons
import io.github.eyalshimshi.qrscanner.ui.components.FormatIcons
import io.github.eyalshimshi.qrscanner.ui.components.SettingsIcon
import io.github.eyalshimshi.qrscanner.ui.components.TypeIcon

/** The templates' icons: what a QR code holds, or the barcode's own shape. */
fun templateIcon(template: Template): ImageVector = when (template) {
    Template.TEXT -> AppIcons.Notes
    Template.LINK -> AppIcons.Link
    Template.WIFI -> AppIcons.Wifi
    Template.CONTACT -> AppIcons.Person
    Template.EMAIL -> AppIcons.Email
    Template.PHONE -> AppIcons.Phone
    Template.SMS -> AppIcons.Sms
    Template.PLACE -> AppIcons.Place
    Template.EVENT -> AppIcons.Event
    else -> FormatIcons.of(template)
}

/** The QR templates' names; barcodes use their symbology's name. */
@StringRes
fun templateLabel(template: Template): Int? = when (template) {
    Template.TEXT -> R.string.template_text
    Template.LINK -> R.string.template_link
    Template.WIFI -> R.string.template_wifi
    Template.CONTACT -> R.string.template_contact
    Template.EMAIL -> R.string.template_email
    Template.PHONE -> R.string.template_phone
    Template.SMS -> R.string.template_sms
    Template.PLACE -> R.string.template_place
    Template.EVENT -> R.string.template_event
    else -> null
}

@Composable
fun templateName(template: Template): String =
    templateLabel(template)?.let { stringResource(it) } ?: template.symbology ?: template.format.displayName

@StringRes
private fun groupTitle(group: TemplateGroup): Int = when (group) {
    TemplateGroup.QR -> R.string.create_section_qr
    TemplateGroup.MATRIX -> R.string.create_section_2d
    TemplateGroup.RETAIL -> R.string.create_section_retail
    TemplateGroup.INDUSTRIAL -> R.string.create_section_industrial
}

/** What can be created (SPEC-02 §5.5), in groups: QR codes, other 2D codes, retail, shipping and industry. */
@Composable
fun CreateScreen(onOpenTemplate: (Template) -> Unit, onOpenSettings: () -> Unit, updateWaiting: Boolean = false) {
    val groups = TemplateGroup.entries.map { group -> group to Template.entries.filter { it.group == group } }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 104.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = LocalBottomBarPadding.current + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text(
                    text = stringResource(R.string.nav_create),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onOpenSettings) {
                    SettingsIcon(updateWaiting = updateWaiting)
                }
            }
        }
        for ((group, templates) in groups) {
            item(key = "group-${group.name}", span = { GridItemSpan(maxLineSpan) }) { SectionTitle(stringResource(groupTitle(group))) }
            items(templates, key = { it.name }) { template -> TemplateTile(template, onClick = { onOpenTemplate(template) }) }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp, start = 4.dp),
    )
}

@Composable
private fun TemplateTile(template: Template, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 104.dp)
                .padding(12.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            TypeIcon(templateIcon(template), size = 44.dp, iconScale = if (template.isQrTemplate) 0.5f else 0.78f)
            Spacer(Modifier.height(8.dp))
            Text(
                text = templateName(template),
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
