package io.github.eyalshimshi.qrscanner.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull

/**
 * QR Scanner's own updates while it's shared as an APK (SPEC.md D-29, from Stips+): which GitHub
 * release is newer than the app. Every push to the main branch publishes `build-N` with one file,
 * `qr-scanner-N.apk`, N being the app's version code (the CI run number). Pure.
 */
object UpdateRules {
    /**
     * Off for a store build (F-Droid, Google Play): stores update apps themselves, and Google Play's
     * policy doesn't let an app update itself any other way (MAINTAINING.md).
     */
    const val SELF_UPDATE = true

    /** The newest releases, pre-releases included (GitHub's "latest" leaves them out). GitHub allows 60 calls an hour. */
    const val RELEASES_URL = "https://api.github.com/repos/EyalShimshi/qr-scanner/releases?per_page=20"

    /** Where the releases' files are: *Update* opens nothing else. */
    const val DOWNLOAD_PREFIX = "https://github.com/EyalShimshi/qr-scanner/releases/download/"

    const val RELEASES_PAGE = "https://github.com/EyalShimshi/qr-scanner/releases"

    /** How often QR Scanner asks GitHub by itself. */
    const val CHECK_EVERY_MS = 24L * 60 * 60 * 1000

    /** After a check that got no answer, how long QR Scanner waits before asking again by itself. */
    const val RETRY_AFTER_FAILURE_MS = 60L * 60 * 1000

    /** An APK is about 10 MB; anything far bigger isn't one of ours. */
    const val MAX_APK_BYTES = 100L * 1024 * 1024

    data class Release(
        /** N in `build-N`: the version code of the app it installs. */
        val build: Int,
        /** As the app shows its own, e.g. "0.3.12". */
        val versionName: String,
        val apkUrl: String,
        val apkBytes: Long,
        /** The release's page, with what's new. */
        val pageUrl: String,
    )

    private val buildTag = Regex("""^build-(\d{1,9})$""")

    /** N from `build-N`, or null for any other tag. */
    fun buildNumber(tag: String?): Int? = tag?.let { buildTag.find(it.trim()) }?.groupValues?.get(1)?.toIntOrNull()

    /** The newest release with its APK in GitHub's list of releases ([json]), or null when there's none or it can't be read. */
    fun newest(json: String?): Release? {
        if (json.isNullOrBlank()) return null
        val list = runCatching { Json.parseToJsonElement(json) }.getOrNull() as? JsonArray ?: return null
        return list.mapNotNull { element ->
            val release = element as? JsonObject ?: return@mapNotNull null
            if (release.bool("draft") == true) return@mapNotNull null
            val build = buildNumber(release.str("tag_name")) ?: return@mapNotNull null
            val apk = (release["assets"] as? JsonArray).orEmpty()
                .mapNotNull { it as? JsonObject }
                .firstOrNull { it.str("name") == "qr-scanner-$build.apk" } ?: return@mapNotNull null
            val url = apk.str("browser_download_url")?.takeIf { isOurDownload(it) } ?: return@mapNotNull null
            val bytes = apk.long("size")?.takeIf { it in 1..MAX_APK_BYTES } ?: return@mapNotNull null
            Release(
                build = build,
                versionName = versionName(release.str("name"), build),
                apkUrl = url,
                apkBytes = bytes,
                pageUrl = release.str("html_url")?.takeIf { it.startsWith("https://github.com/") } ?: "$RELEASES_PAGE/tag/build-$build",
            )
        }.maxByOrNull { it.build }
    }

    /** "QR Scanner 0.3.12" → "0.3.12". */
    fun versionName(name: String?, build: Int): String =
        name?.trim()?.removePrefix("QR Scanner")?.trim()?.takeIf { it.isNotEmpty() && it.length <= 24 } ?: "build $build"

    /** [release] is newer than the app at [versionCode]. */
    fun isNewer(release: Release?, versionCode: Long): Boolean = release != null && release.build > versionCode

    /**
     * A day went by since the last answer from GitHub (or the clock went back), and an hour since a
     * check that got no answer ([lastFailureMs]; 0 when there was none).
     */
    fun dueForCheck(lastCheckMs: Long, nowMs: Long, lastFailureMs: Long = 0L): Boolean =
        nowMs - lastCheckMs !in 0 until CHECK_EVERY_MS &&
            (lastFailureMs <= 0L || nowMs - lastFailureMs !in 0 until RETRY_AFTER_FAILURE_MS)

    /** A release file of QR Scanner on GitHub: the only place updates come from. */
    fun isOurDownload(url: String): Boolean =
        url.startsWith(DOWNLOAD_PREFIX) && !url.contains("..") && url.none { it.isWhitespace() }

    /** What *Update* opens in the browser: the release's APK, which the browser downloads; else the release's page. */
    fun downloadUrl(release: Release): String = release.apkUrl.takeIf { isOurDownload(it) } ?: release.pageUrl

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull

    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
}
