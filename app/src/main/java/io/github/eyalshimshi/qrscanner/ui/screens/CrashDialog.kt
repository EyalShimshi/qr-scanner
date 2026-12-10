package io.github.eyalshimshi.qrscanner.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.actions.Launcher
import io.github.eyalshimshi.qrscanner.ui.components.AppIcons
import io.github.eyalshimshi.qrscanner.ui.crashReportUrl
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/** After a crash: Copy details / Report on GitHub / Close. Nothing is sent automatically (SPEC-05 §7). */
@Composable
fun CrashDialog(report: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val error = report.substringAfter("\n\n").lineSequence().take(PREVIEW_LINES).joinToString("\n")
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.BugReport, contentDescription = null) },
        title = { Text(stringResource(R.string.crash_title)) },
        text = {
            Column {
                Text(stringResource(R.string.crash_body))
                Spacer(Modifier.height(12.dp))
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = PREVIEW_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    Launcher.copy(context, report)
                    if (!Launcher.systemConfirmsCopies) Toast.makeText(context, R.string.message_copied, Toast.LENGTH_SHORT).show()
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.crash_copy))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
                TextButton(
                    onClick = {
                        Launcher.start(context, Intent(Intent.ACTION_VIEW, Uri.parse(crashReportUrl(report))).addCategory(Intent.CATEGORY_BROWSABLE))
                        onDismiss()
                    },
                ) {
                    Text(stringResource(R.string.crash_report))
                }
            }
        },
    )
}

private const val PREVIEW_LINES = 4
