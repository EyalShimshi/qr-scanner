package io.github.eyalshimshi.qrscanner.ui

import android.os.Build
import io.github.eyalshimshi.qrscanner.BuildConfig
import java.net.URLEncoder

const val REPOSITORY_URL = "https://github.com/EyalShimshi/qr-scanner"
const val LICENSE_URL = "$REPOSITORY_URL/blob/main/LICENSE"

/** A pre-filled GitHub issue for a problem (opens in the browser; nothing is sent by the app). */
fun reportProblemUrl(): String {
    val body = buildString {
        appendLine("**What happened?**")
        appendLine()
        appendLine()
        appendLine("---")
        appendLine("App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
    }
    return "$REPOSITORY_URL/issues/new?title=${encode("Problem report")}&body=${encode(body)}"
}

/** A pre-filled GitHub issue with a crash report (shortened to keep the link a safe length). */
fun crashReportUrl(report: String): String {
    val exception = report.substringAfter("\n\n").lineSequence().firstOrNull()?.trim().orEmpty()
    val title = "Crash: " + exception.ifEmpty { "unknown error" }.take(MAX_ISSUE_TITLE_CHARS)
    val body = "**What were you doing when it crashed?**\n\n\n---\n```\n" + report.take(MAX_ISSUE_REPORT_CHARS) + "\n```\n"
    return "$REPOSITORY_URL/issues/new?title=${encode(title)}&body=${encode(body)}"
}

private const val MAX_ISSUE_TITLE_CHARS = 120
private const val MAX_ISSUE_REPORT_CHARS = 3_500

private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
