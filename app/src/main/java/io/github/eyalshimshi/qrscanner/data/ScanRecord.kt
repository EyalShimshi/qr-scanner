package io.github.eyalshimshi.qrscanner.data

import io.github.eyalshimshi.qrscanner.scan.BarcodeFormat
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Where a history entry came from. */
@Serializable
enum class ScanSource { CAMERA, IMAGE, CREATED }

/**
 * Where a camera scan happened (SPEC.md D-38), kept only in the history on the phone. [accuracy] is in
 * meters (Android's 68% radius), when known; approximate locations have a large one.
 */
@Serializable
data class ScanPlace(val latitude: Double, val longitude: Double, val accuracy: Float? = null) {
    val isValid: Boolean get() = latitude in -90.0..90.0 && longitude in -180.0..180.0
}

/** One history entry (SPEC-04 §5). Only the text and facts are stored; the meaning is parsed when shown. */
@Serializable
data class ScanRecord(
    val id: Long,
    val text: String,
    val format: String = BarcodeFormat.OTHER.name,
    val time: Long,
    val source: ScanSource = ScanSource.CAMERA,
    val starred: Boolean = false,
    val bytesHex: String? = null,
    /** Where it was scanned, for camera scans with *Save where you scan* on. */
    val place: ScanPlace? = null,
) {
    val barcodeFormat: BarcodeFormat get() = BarcodeFormat.fromName(format)

    /** Two entries hold the same code when their text and format match. */
    fun sameCode(other: ScanRecord): Boolean = text == other.text && format == other.format
}

@Serializable
data class HistoryFile(val version: Int = HistoryCodec.VERSION, val scans: List<ScanRecord> = emptyList())

/** Reads and writes the history file, and the pure rules for adding to it. */
object HistoryCodec {

    const val VERSION = 1
    const val MAX_ENTRIES = 10_000

    /** Rescanning the most recent code within this time updates it instead of adding a duplicate. */
    const val MERGE_WINDOW_MS = 60_000L

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    fun encode(scans: List<ScanRecord>): String = json.encodeToString(HistoryFile.serializer(), HistoryFile(VERSION, scans))

    /**
     * The entries in [text], newest first; a place outside the world's coordinates is dropped. Throws
     * [SerializationException] or [IllegalArgumentException] if it's broken.
     */
    fun decode(text: String): List<ScanRecord> =
        json.decodeFromString(HistoryFile.serializer(), text).scans
            .map { if (it.place != null && !it.place.isValid) it.copy(place = null) else it }
            .sortedByDescending { it.time }

    /**
     * Adds [record] to [list] (newest first) and returns the new list and the entry that now holds
     * the code. A rescan of the newest code within [MERGE_WINDOW_MS], or a created code made again,
     * moves the existing entry to the top instead of adding another.
     */
    fun add(list: List<ScanRecord>, record: ScanRecord): Pair<List<ScanRecord>, ScanRecord> {
        val existing = if (record.source == ScanSource.CREATED) {
            list.firstOrNull { it.source == ScanSource.CREATED && it.sameCode(record) }
        } else {
            list.firstOrNull()?.takeIf { it.sameCode(record) && it.source == record.source && record.time - it.time in 0..MERGE_WINDOW_MS }
        }
        if (existing != null) {
            val moved = existing.copy(time = record.time)
            return (listOf(moved) + list.filter { it.id != existing.id }) to moved
        }
        var trimmed = list
        if (trimmed.size >= MAX_ENTRIES) {
            // Drop the oldest entry that isn't starred (the list is newest first).
            val victim = trimmed.lastOrNull { !it.starred } ?: trimmed.last()
            trimmed = trimmed.filter { it.id != victim.id }
        }
        return (listOf(record) + trimmed) to record
    }
}
