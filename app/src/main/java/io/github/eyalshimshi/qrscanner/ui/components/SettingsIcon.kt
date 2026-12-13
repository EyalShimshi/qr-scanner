package io.github.eyalshimshi.qrscanner.ui.components

import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.eyalshimshi.qrscanner.R

/** The settings button's icon; a dot says an update is waiting there (SPEC.md D-29). */
@Composable
fun SettingsIcon(updateWaiting: Boolean) {
    val icon = @Composable { Icon(AppIcons.Settings, contentDescription = stringResource(R.string.cd_settings)) }
    if (updateWaiting) {
        val waiting = stringResource(R.string.cd_update_available)
        BadgedBox(badge = { Badge(Modifier.semantics { contentDescription = waiting }) }) { icon() }
    } else {
        icon()
    }
}
