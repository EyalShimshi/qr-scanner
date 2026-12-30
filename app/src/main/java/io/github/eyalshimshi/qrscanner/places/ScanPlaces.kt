package io.github.eyalshimshi.qrscanner.places

import android.Manifest
import android.content.Context
import android.location.Location
import android.os.SystemClock
import io.github.eyalshimshi.qrscanner.actions.DeviceLocation
import io.github.eyalshimshi.qrscanner.actions.hasPermission
import io.github.eyalshimshi.qrscanner.data.HistoryRepository
import io.github.eyalshimshi.qrscanner.data.ScanPlace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Saves where camera scans happen (SPEC.md D-38). Right after a scan it takes Android's freshest
 * stored location when that's recent and exact enough, or else asks for one new reading, which every
 * scan waiting for it gets. Between scans nothing runs: the location is read for a moment after each
 * scan, never tracked. Places go only into the history on the phone. Used on the main thread.
 */
class ScanPlaces(private val context: Context, private val history: HistoryRepository, private val scope: CoroutineScope) {

    private class Waiting(val id: Long, val scanAt: Long)

    private val waiting = ArrayList<Waiting>()
    private var reading: Job? = null

    /** Whether location may be read at all, precisely or approximately. */
    fun allowed(): Boolean =
        context.hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) || context.hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)

    /** A camera scan was saved as history entry [id]: give it its place. */
    fun onCameraScan(id: Long) {
        if (!allowed()) return
        val now = SystemClock.elapsedRealtime()
        val precise = context.hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        DeviceLocation.lastKnown(context)?.let { stored ->
            val place = stored.toPlace()
            if (place != null && PlaceRules.usableAtOnce(now - stored.elapsedMs(), place.accuracy, precise)) {
                history.setPlace(id, place)
                return
            }
        }
        waiting += Waiting(id, now)
        if (reading?.isActive == true) return
        reading = scope.launch {
            val fix = withTimeoutOrNull(PlaceRules.WAIT_MS) { DeviceLocation.current(context) }
            val scans = waiting.toList()
            waiting.clear()
            if (fix == null) return@launch
            val place = fix.toPlace() ?: return@launch
            val readingAt = fix.elapsedMs()
            for (scan in scans) if (PlaceRules.belongsTo(scan.scanAt, readingAt)) history.setPlace(scan.id, place)
        }
    }

    private fun Location.elapsedMs(): Long = elapsedRealtimeNanos / 1_000_000

    /** The reading as a place, or null when its coordinates are impossible (the history file can't hold them). */
    private fun Location.toPlace(): ScanPlace? =
        ScanPlace(latitude, longitude, accuracy.takeIf { hasAccuracy() && it.isFinite() && it >= 0f }).takeIf { it.isValid }
}
