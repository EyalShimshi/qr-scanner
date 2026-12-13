package io.github.eyalshimshi.qrscanner.update

import android.content.Context
import io.github.eyalshimshi.qrscanner.BuildConfig
import io.github.eyalshimshi.qrscanner.ui.REPOSITORY_URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * QR Scanner's own updates (SPEC.md D-29, Stips+'s design): once a day GitHub's list of releases says
 * whether a newer build is out, and the app offers it. *Update* opens the new APK in the browser: the
 * browser downloads it, and Android's installer installs it only over an app signed with the same key.
 * QR Scanner itself never downloads or installs apps, and doesn't hold the permission to: an app that
 * does is what Play Protect takes for malware that drops other apps. Only the list of releases is
 * asked for; nothing about the user or their codes is sent.
 */
class AppUpdates(context: Context, private val scope: CoroutineScope, private val automatic: () -> Boolean) {

    data class State(
        /** A newer release, when one is known. */
        val available: UpdateRules.Release? = null,
        /** Asking GitHub now. */
        val checking: Boolean = false,
        /** When GitHub last answered; 0 before the first time. */
        val checkedAt: Long = 0L,
        /** The last check got no answer (offline, or GitHub's limit of 60 an hour). */
        val checkFailed: Boolean = false,
        /** The newest build already announced with a message; each build is announced once. */
        val announcedBuild: Int = 0,
        /** The newest build seen in Settings; until then the settings button carries a dot. */
        val seenBuild: Int = 0,
    ) {
        val unseen: Boolean get() = available != null && available.build != seenBuild
        val unannounced: Boolean get() = available != null && available.build != announcedBuild
    }

    private val prefs = context.applicationContext.getSharedPreferences("updates", Context.MODE_PRIVATE)

    /** The app's version code: the build number of the release it was installed from. */
    private val versionCode: Long = BuildConfig.VERSION_CODE.toLong()

    private val _state = MutableStateFlow(restore())
    val state: StateFlow<State> = _state.asStateFlow()

    private val checkLock = Mutex()

    /** When the last check got no answer, in this run of the app: automatic checks wait an hour after it. */
    @Volatile
    private var failedAt = 0L

    private fun restore(): State {
        val build = prefs.getInt(KEY_BUILD, 0)
        val release = if (build > versionCode) {
            UpdateRules.Release(
                build = build,
                versionName = prefs.getString(KEY_NAME, null) ?: "build $build",
                apkUrl = prefs.getString(KEY_URL, null).orEmpty(),
                apkBytes = prefs.getLong(KEY_BYTES, 0L),
                pageUrl = prefs.getString(KEY_PAGE, null).orEmpty(),
            ).takeIf { UpdateRules.isOurDownload(it.apkUrl) && it.apkBytes in 1..UpdateRules.MAX_APK_BYTES }
        } else {
            null
        }
        return State(
            available = release,
            checkedAt = prefs.getLong(KEY_CHECKED, 0L),
            announcedBuild = prefs.getInt(KEY_ANNOUNCED, 0),
            seenBuild = prefs.getInt(KEY_SEEN, 0),
        )
    }

    private fun persist(release: UpdateRules.Release?, checkedAt: Long) {
        val edit = prefs.edit().putLong(KEY_CHECKED, checkedAt)
        if (release == null) {
            listOf(KEY_BUILD, KEY_NAME, KEY_URL, KEY_BYTES, KEY_PAGE).forEach { edit.remove(it) }
        } else {
            edit.putInt(KEY_BUILD, release.build)
                .putString(KEY_NAME, release.versionName)
                .putString(KEY_URL, release.apkUrl)
                .putLong(KEY_BYTES, release.apkBytes)
                .putString(KEY_PAGE, release.pageUrl)
        }
        edit.apply()
    }

    /** Asks GitHub when a day went by since its last answer, if automatic checks are on. Called as the app comes to the screen. */
    fun checkIfDue() {
        if (UpdateRules.SELF_UPDATE && automatic()) scope.launch { check(onlyIfDue = true) }
    }

    /** Asks GitHub now (Settings → About), in the app's own scope: leaving the screen doesn't stop it. */
    fun checkNow() {
        if (UpdateRules.SELF_UPDATE) scope.launch { check(onlyIfDue = false) }
    }

    /** The message about [build] was shown. */
    fun announced(build: Int) {
        prefs.edit().putInt(KEY_ANNOUNCED, build).apply()
        _state.update { it.copy(announcedBuild = build) }
    }

    /** Settings was opened while [build] was offered: the dot on the settings button goes. */
    fun seen(build: Int) {
        prefs.edit().putInt(KEY_SEEN, build).apply()
        _state.update { it.copy(seenBuild = build) }
    }

    /** Asks GitHub for its newest release; one check at a time. */
    private suspend fun check(onlyIfDue: Boolean) = checkLock.withLock {
        if (onlyIfDue && !UpdateRules.dueForCheck(_state.value.checkedAt, System.currentTimeMillis(), failedAt)) return@withLock
        _state.update { it.copy(checking = true) }
        try {
            val json = withContext(Dispatchers.IO) { fetchReleases() }
            if (json == null) {
                failedAt = System.currentTimeMillis()
                _state.update { it.copy(checkFailed = true) }
                return@withLock
            }
            val now = System.currentTimeMillis()
            val available = UpdateRules.newest(json)?.takeIf { UpdateRules.isNewer(it, versionCode) }
            persist(available, now)
            _state.update { it.copy(available = available, checkedAt = now, checkFailed = false) }
        } finally {
            // Also when the check is cut short: Settings never stays on "Checking…".
            _state.update { it.copy(checking = false) }
        }
    }

    /** GitHub's list of releases, or null when it didn't answer. */
    private fun fetchReleases(): String? {
        val connection = try {
            URL(UpdateRules.RELEASES_URL).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            return null
        }
        return try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            connection.setRequestProperty("User-Agent", "QRScanner/${BuildConfig.VERSION_NAME} (+$REPOSITORY_URL)")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            connection.inputStream.use { input ->
                val bytes = input.readBytes()
                if (bytes.size > MAX_RESPONSE_BYTES) null else bytes.toString(Charsets.UTF_8)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Offline, or GitHub didn't answer: never a crash from the app's scope.
            null
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val TIMEOUT_MS = 15_000
        const val MAX_RESPONSE_BYTES = 4 * 1024 * 1024
        const val KEY_CHECKED = "checkedAt"
        const val KEY_BUILD = "build"
        const val KEY_NAME = "versionName"
        const val KEY_URL = "apkUrl"
        const val KEY_BYTES = "apkBytes"
        const val KEY_PAGE = "pageUrl"
        const val KEY_ANNOUNCED = "announcedBuild"
        const val KEY_SEEN = "seenBuild"
    }
}
