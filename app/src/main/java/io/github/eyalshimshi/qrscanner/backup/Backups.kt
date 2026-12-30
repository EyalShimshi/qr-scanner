package io.github.eyalshimshi.qrscanner.backup

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import io.github.eyalshimshi.qrscanner.BuildConfig
import io.github.eyalshimshi.qrscanner.actions.hasPermission
import io.github.eyalshimshi.qrscanner.data.HistoryRepository
import io.github.eyalshimshi.qrscanner.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

/** Why the backup file couldn't be written, kept in the settings by name. */
enum class BackupProblem {
    /** Android no longer lets QR Scanner open it: it has to be chosen again. */
    NO_ACCESS,

    /** It was deleted or moved. */
    GONE,

    /** Writing failed (no connection, no space…); it's tried again next time. */
    FAILED,
}

/** A backup file, read for restoring. */
sealed interface BackupRead {
    data class Read(val backup: BackupFile) : BackupRead

    data object NotABackup : BackupRead

    data object Unreadable : BackupRead
}

/**
 * Backups to a file the user chooses (SPEC.md D-40), on Google Drive or anywhere Android's file picker
 * offers: QR Scanner gets lasting access to that one file and rewrites it whenever the app goes to the
 * background after something changed. Restoring reads a backup and adds what's new. Also adds what
 * Android's own backup put back (D-41) the first time the app opens after it.
 */
class Backups(
    private val context: Context,
    private val history: HistoryRepository,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
) {
    private val writing = Mutex()

    private val _writingNow = MutableStateFlow(false)

    /** Whether the backup file is being written. */
    val writingNow: StateFlow<Boolean> = _writingNow.asStateFlow()

    private val _systemRestored = MutableStateFlow<Int?>(null)

    /** How many scans Android's restore added, until [systemRestoreShown]. */
    val systemRestored: StateFlow<Int?> = _systemRestored.asStateFlow()

    init {
        scope.launch { addSystemRestore() }
    }

    /** The file chosen in Android's picker: it's kept, and gets the first backup now. */
    fun choose(uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(uri, ACCESS)
        } catch (e: SecurityException) {
            Log.w(TAG, "No lasting access to the backup file", e)
        }
        settings.current.backupUri?.takeIf { it != uri.toString() }?.let { release(it) }
        settings.setBackupFile(uri.toString(), displayName(uri) ?: BackupFormat.FILE_NAME)
        backUp(force = true)
    }

    /** Stops updating the backup file; the file stays where it is. */
    fun stop() {
        settings.current.backupUri?.let { release(it) }
        settings.clearBackupFile()
    }

    /**
     * Rewrites the backup file if anything changed since the last time (the app went to the background),
     * but never with an empty history.
     */
    fun backUpIfChanged() = backUp(force = false)

    fun backUpNow() = backUp(force = true)

    private fun backUp(force: Boolean) {
        val uri = settings.current.backupUri ?: return
        // Before the history is read, a backup would miss it.
        if (!history.loaded.value) return
        val scans = history.records.value
        // Leaving the app right after Clear history mustn't empty the backup too: only Back up now does.
        if (!force && scans.isEmpty()) return
        val backup = BackupFile(
            createdAt = System.currentTimeMillis(),
            appVersion = BuildConfig.VERSION_NAME,
            settings = settings.backupSettings(),
            scans = scans,
        )
        scope.launch {
            writing.withLock {
                val fingerprint = withContext(Dispatchers.Default) { BackupFormat.fingerprint(backup) }
                if (!force && fingerprint == settings.backupFingerprint()) return@withLock
                _writingNow.value = true
                val problem = withContext(Dispatchers.IO) { write(Uri.parse(uri), BackupFormat.encode(backup)) }
                _writingNow.value = false
                // Stopped or moved to another file meanwhile: this result is about the old one.
                if (settings.current.backupUri != uri) return@withLock
                if (problem == null) settings.setBackupDone(System.currentTimeMillis(), fingerprint) else settings.setBackupProblem(problem.name)
            }
        }
    }

    /** Writes [text] over the file at [uri]; null when it worked. */
    private fun write(uri: Uri, text: String): BackupProblem? {
        val bytes = text.toByteArray(Charsets.UTF_8)
        var problem = BackupProblem.FAILED
        // "wt" empties the file first. Some storage apps take only "rwt" or "w"; with "w", whatever is
        // left after the new end is ignored when restoring.
        for (mode in WRITE_MODES) {
            try {
                val stream = context.contentResolver.openOutputStream(uri, mode) ?: continue
                stream.use { it.write(bytes) }
                return null
            } catch (e: SecurityException) {
                Log.w(TAG, "No access to the backup file", e)
                return BackupProblem.NO_ACCESS
            } catch (e: FileNotFoundException) {
                // Gone, or this mode isn't supported: the next mode tells.
                problem = BackupProblem.GONE
            } catch (e: IllegalArgumentException) {
                problem = BackupProblem.FAILED
            } catch (e: UnsupportedOperationException) {
                problem = BackupProblem.FAILED
            } catch (e: IOException) {
                Log.w(TAG, "Can't write the backup file", e)
                return BackupProblem.FAILED
            } catch (e: RuntimeException) {
                // A storage app failing in its own way.
                Log.w(TAG, "Can't write the backup file", e)
                return BackupProblem.FAILED
            }
        }
        return problem
    }

    /** Reads the backup at [uri], to show what it holds before restoring. */
    suspend fun read(uri: Uri): BackupRead = withContext(Dispatchers.IO) {
        try {
            val text = context.contentResolver.openInputStream(uri)?.use { readText(it) } ?: return@withContext BackupRead.Unreadable
            BackupRead.Read(BackupFormat.decode(text))
        } catch (e: NotABackupException) {
            BackupRead.NotABackup
        } catch (e: IOException) {
            Log.w(TAG, "Can't read the backup", e)
            BackupRead.Unreadable
        } catch (e: RuntimeException) {
            // No access, or a storage app failing in its own way.
            Log.w(TAG, "Can't read the backup", e)
            BackupRead.Unreadable
        }
    }

    /** Adds [backup]'s scans to the history, and its settings with [withSettings]; returns how many scans were new. */
    suspend fun restore(backup: BackupFile, withSettings: Boolean): Int {
        history.loaded.first { it }
        val added = history.merge(backup.scans)
        if (withSettings) backup.settings?.let { takeSettings(it) }
        return added
    }

    fun systemRestoreShown() {
        _systemRestored.value = null
    }

    private suspend fun addSystemRestore() {
        val backup = withContext(Dispatchers.IO) { SystemBackup.takeRestored(context) } ?: return
        history.loaded.first { it }
        val added = history.merge(backup.scans)
        backup.settings?.let { takeSettings(it) }
        // It came from Android's backup, which therefore stays on.
        settings.setSystemBackup(true)
        _systemRestored.value = added
    }

    private fun takeSettings(backupSettings: BackupSettings) {
        settings.applyBackupSettings(backupSettings)
        // Places were on, but this phone hasn't allowed location yet: *Save where you scan?* asks again.
        val located = context.hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) || context.hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (settings.current.scanPlaces && !located) settings.askPlacesAgain()
    }

    private fun readText(input: InputStream): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
            // Far bigger than any backup (10,000 scans): not one.
            if (out.size() > MAX_BYTES) throw NotABackupException()
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun displayName(uri: Uri): String? = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (e: RuntimeException) {
        null
    }

    private fun release(uri: String) {
        try {
            context.contentResolver.releasePersistableUriPermission(Uri.parse(uri), ACCESS)
        } catch (e: SecurityException) {
            // It wasn't held (any more).
        }
    }

    private companion object {
        const val TAG = "QrScanner"
        val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val WRITE_MODES = listOf("wt", "rwt", "w")
        const val MAX_BYTES = 64 * 1024 * 1024
    }
}
