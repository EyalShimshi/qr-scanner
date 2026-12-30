package io.github.eyalshimshi.qrscanner.backup

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.os.ParcelFileDescriptor
import android.util.Log

/**
 * QR Scanner's part in Android's own backup (SPEC.md D-41), with Auto Backup's files
 * (`fullBackupOnly`): just before a backup it writes the one file the backup rules take, only while
 * *Back up with Android* is on, and after a restore it sets that file aside for the app to add.
 */
class SystemBackupAgent : BackupAgent() {

    // Key-value backup isn't used: with fullBackupOnly, Android calls onFullBackup instead.
    override fun onBackup(oldState: ParcelFileDescriptor?, data: BackupDataOutput?, newState: ParcelFileDescriptor?) = Unit

    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) = Unit

    override fun onFullBackup(data: FullBackupDataOutput) {
        try {
            SystemBackup.stage(this)
        } catch (e: Exception) {
            Log.w("QrScanner", "Couldn't prepare Android's backup", e)
            SystemBackup.stagedFile(this).delete()
        }
        try {
            // Backs up what the rules include: the staged file, if there is one.
            super.onFullBackup(data)
        } finally {
            SystemBackup.stagedFile(this).delete()
        }
    }

    override fun onRestoreFinished() {
        SystemBackup.onRestored(this)
    }
}
