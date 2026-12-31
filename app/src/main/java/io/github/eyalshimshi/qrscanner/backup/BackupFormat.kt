package io.github.eyalshimshi.qrscanner.backup

import io.github.eyalshimshi.qrscanner.data.ScanRecord
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.security.MessageDigest

/**
 * The settings a backup carries (SPEC-04 §6): the choices that make sense on another phone. Ones a
 * backup doesn't have (older or newer versions) are left as they are when restoring.
 */
@Serializable
data class BackupSettings(
    val themeMode: String? = null,
    val mapTheme: String? = null,
    val pureBlack: Boolean? = null,
    val dynamicColor: Boolean? = null,
    /** The accent when [dynamicColor] is off; absent for Material's baseline purple. */
    val accentColor: Int? = null,
    val animations: Boolean? = null,
    val vibrate: Boolean? = null,
    val beep: Boolean? = null,
    val continuous: Boolean? = null,
    val edgeZoom: Boolean? = null,
    val autoZoom: Boolean? = null,
    val saveHistory: Boolean? = null,
    val scanPlaces: Boolean? = null,
    val placesAsked: Boolean? = null,
    val updateChecks: Boolean? = null,
)

/** A backup (SPEC-04 §6): the history's scans, stored as in the history file, and the settings. */
@Serializable
data class BackupFile(
    val kind: String = BackupFormat.KIND,
    val version: Int = BackupFormat.VERSION,
    /** When it was written, epoch ms. */
    val createdAt: Long = 0,
    val appVersion: String? = null,
    val settings: BackupSettings? = null,
    val scans: List<ScanRecord> = emptyList(),
)

/** A file that isn't a QR Scanner backup (or history file), or is too damaged to read. */
class NotABackupException(cause: Throwable? = null) : Exception(cause)

/** Writes and reads backups. Pure, so it's unit-tested. */
object BackupFormat {

    const val KIND = "qr-scanner-backup"
    const val VERSION = 1

    /** The name offered when choosing where the backup goes. */
    const val FILE_NAME = "qr-scanner-backup.json"
    const val MIME_TYPE = "application/json"

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun encode(backup: BackupFile): String = json.encodeToString(BackupFile.serializer(), backup)

    /**
     * The backup in [text]: a backup file, or a history file (its scans are the same). Anything after
     * the JSON is ignored, since some storage apps rewrite a file without cutting off its old end. A
     * place outside the world's coordinates is dropped. Throws [NotABackupException] for anything else.
     */
    fun decode(text: String): BackupFile {
        val body = firstObject(text) ?: throw NotABackupException()
        try {
            val root = json.parseToJsonElement(body) as? JsonObject ?: throw NotABackupException()
            val kind = (root["kind"] as? JsonPrimitive)?.contentOrNull
            val isHistoryFile = kind == null && root["scans"] is JsonArray
            if (kind != KIND && !isHistoryFile) throw NotABackupException()
            val backup = json.decodeFromJsonElement(BackupFile.serializer(), root)
            return backup.copy(scans = backup.scans.map { if (it.place != null && !it.place.isValid) it.copy(place = null) else it })
        } catch (e: IllegalArgumentException) {
            // kotlinx.serialization's errors are IllegalArgumentExceptions too.
            throw NotABackupException(e)
        }
    }

    /** What [backup] holds, apart from when it was written: an equal fingerprint means nothing changed. */
    fun fingerprint(backup: BackupFile): String {
        val bytes = encode(backup.copy(createdAt = 0, appVersion = null)).toByteArray(Charsets.UTF_8)
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
    }

    /** The first JSON object in [text] (after a byte order mark or spaces), up to its closing brace. */
    internal fun firstObject(text: String): String? {
        var start = 0
        while (start < text.length && (text[start] == '\uFEFF' || text[start].isWhitespace())) start++
        if (start >= text.length || text[start] != '{') return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until text.length) {
            val c = text[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{', '[' -> depth++
                '}', ']' -> {
                    depth--
                    if (depth == 0) return text.substring(start, i + 1)
                }
            }
        }
        return null
    }
}
