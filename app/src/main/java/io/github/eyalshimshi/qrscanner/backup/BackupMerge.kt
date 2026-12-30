package io.github.eyalshimshi.qrscanner.backup

import io.github.eyalshimshi.qrscanner.data.HistoryCodec
import io.github.eyalshimshi.qrscanner.data.ScanRecord
import io.github.eyalshimshi.qrscanner.data.ScanSource

/** How a backup's scans join the history (SPEC-04 §6). Pure, so it's unit-tested. */
object BackupMerge {

    /** The history after a restore, newest first, and how many of the backup's scans it gained. */
    data class Result(val records: List<ScanRecord>, val added: Int)

    private data class Key(val time: Long, val text: String, val format: String, val source: ScanSource)

    private fun ScanRecord.key() = Key(time, text, format, source)

    /**
     * Adds [incoming] to [existing]. A scan that's already there (the same moment, code and source)
     * isn't added again, but takes the backup's star, and its place if it has none. New scans keep
     * their id unless it's taken. At most [HistoryCodec.MAX_ENTRIES] stay: the oldest unstarred
     * ones go first.
     */
    fun merge(existing: List<ScanRecord>, incoming: List<ScanRecord>): Result {
        val result = ArrayList(existing)
        val index = HashMap<Key, Int>()
        existing.forEachIndexed { i, record -> index.putIfAbsent(record.key(), i) }
        val ids = existing.mapTo(HashSet()) { it.id }
        var lastId = maxOf(existing.maxOfOrNull { it.id } ?: 0L, incoming.maxOfOrNull { it.id } ?: 0L)
        val added = HashSet<Long>()
        for (record in incoming) {
            val at = index[record.key()]
            if (at != null) {
                val current = result[at]
                result[at] = current.copy(starred = current.starred || record.starred, place = current.place ?: record.place)
                continue
            }
            val id = if (record.id > 0 && ids.add(record.id)) {
                record.id
            } else {
                lastId += 1
                ids.add(lastId)
                lastId
            }
            result += record.copy(id = id)
            index[record.key()] = result.lastIndex
            added += id
        }
        // A stable sort: scans made at the same moment keep their order.
        result.sortByDescending { it.time }
        val kept = trim(result)
        return Result(kept, kept.count { it.id in added })
    }

    private fun trim(list: List<ScanRecord>): List<ScanRecord> {
        val excess = list.size - HistoryCodec.MAX_ENTRIES
        if (excess <= 0) return list
        val oldestFirst = list.asReversed()
        val drop = oldestFirst.filter { !it.starred }.take(excess).mapTo(HashSet()) { it.id }
        if (drop.size < excess) oldestFirst.filter { it.starred }.take(excess - drop.size).mapTo(drop) { it.id }
        return list.filter { it.id !in drop }
    }
}
