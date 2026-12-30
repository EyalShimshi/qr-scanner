package io.github.eyalshimshi.qrscanner.backup

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import io.github.eyalshimshi.qrscanner.BuildConfig
import io.github.eyalshimshi.qrscanner.data.HistoryCodec
import io.github.eyalshimshi.qrscanner.data.HistoryRepository
import io.github.eyalshimshi.qrscanner.data.ScanRecord
import io.github.eyalshimshi.qrscanner.data.SettingsRepository
import io.github.eyalshimshi.qrscanner.data.qrScannerPreferences
import java.io.File
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Android's own backup (SPEC.md D-41). The backup rules (`res/xml`) take one file only,
 * `files/system-backup/backup.json.gz`, which [SystemBackupAgent] writes just before Android backs up
 * and only while *Back up with Android* is on; otherwise Android's backup gets nothing from QR Scanner.
 * Android may run the agent without the app's Application, so this works from the files alone.
 */
object SystemBackup {

    private const val DIRECTORY = "system-backup"
    private const val STAGED = "backup.json.gz"
    private const val RESTORED = "restored.json.gz"
    private const val TAG = "QrScanner"

    fun stagedFile(context: Context) = File(File(context.filesDir, DIRECTORY), STAGED)

    private fun restoredFile(context: Context) = File(File(context.filesDir, DIRECTORY), RESTORED)

    /** Writes the file Android's backup takes, while it's on (else removes it); returns whether there's one. */
    fun stage(context: Context): Boolean {
        val file = stagedFile(context)
        val settings = SettingsRepository(context.qrScannerPreferences())
        val scans = if (settings.current.systemBackup) readHistory(context) else null
        if (scans == null) {
            file.delete()
            return false
        }
        val backup = BackupFile(
            createdAt = System.currentTimeMillis(),
            appVersion = BuildConfig.VERSION_NAME,
            settings = settings.backupSettings(),
            scans = scans,
        )
        file.parentFile?.mkdirs()
        GZIPOutputStream(file.outputStream()).use { it.write(BackupFormat.encode(backup).toByteArray(Charsets.UTF_8)) }
        return true
    }

    /** Android has put a backup back: it's set aside for the app to add when it next opens. */
    fun onRestored(context: Context) {
        val staged = stagedFile(context)
        if (staged.exists() && !staged.renameTo(restoredFile(context))) staged.delete()
    }

    /** The backup Android put back, once: null when there's none waiting (or it can't be read). */
    fun takeRestored(context: Context): BackupFile? {
        val file = restoredFile(context)
        if (!file.exists()) return null
        return try {
            BackupFormat.decode(GZIPInputStream(file.inputStream()).use { String(it.readBytes(), Charsets.UTF_8) })
        } catch (e: IOException) {
            Log.w(TAG, "Can't read the restored backup", e)
            null
        } catch (e: NotABackupException) {
            Log.w(TAG, "The restored backup is damaged", e)
            null
        } finally {
            file.delete()
        }
    }

    /** The history file as it is on disk; null when it can't be read, so a backup never replaces a good one with nothing. */
    private fun readHistory(context: Context): List<ScanRecord>? {
        val file = AtomicFile(File(context.filesDir, HistoryRepository.FILE_NAME))
        if (!file.baseFile.exists()) return emptyList()
        return try {
            HistoryCodec.decode(String(file.readFully(), Charsets.UTF_8))
        } catch (e: IOException) {
            Log.w(TAG, "Can't read the history for Android's backup", e)
            null
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "The history is damaged; Android's backup is skipped", e)
            null
        }
    }
}
