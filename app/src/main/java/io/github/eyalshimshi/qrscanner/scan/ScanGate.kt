package io.github.eyalshimshi.qrscanner.scan

/**
 * Decides which codes seen by the camera are new (SPEC-03 §4). Not thread-safe: call it from one
 * thread (the analyzer's), or synchronize.
 *
 * Normal mode: a code is shown, then ignored after its result closes until it has been out of view for
 * [repeatAfterMs]. Continuous mode: each code is accepted once per session, at most one per
 * [continuousIntervalMs].
 */
class ScanGate(
    private val repeatAfterMs: Long = 1_500,
    private val continuousIntervalMs: Long = 500,
) {
    private var showing: String? = null
    private var suppressed: String? = null
    private var suppressedLastSeen = 0L
    private val session = LinkedHashSet<String>()
    private var lastAccepted = Long.MIN_VALUE / 2

    val isShowing: Boolean get() = showing != null

    /** Normal mode: [keys] are the codes in this frame, best first. Returns the code to show, if any. */
    fun onFrame(keys: List<String>, now: Long): String? {
        val hidden = suppressed
        if (hidden != null) {
            if (hidden in keys) {
                suppressedLastSeen = now
            } else if (now - suppressedLastSeen >= repeatAfterMs) {
                suppressed = null
            }
        }
        if (showing != null) return null
        val candidate = keys.firstOrNull { it != suppressed } ?: return null
        showing = candidate
        return candidate
    }

    /** The shown code's result was closed: ignore that code until it leaves the view. */
    fun onDismissed(now: Long) {
        val shown = showing ?: return
        suppressed = shown
        suppressedLastSeen = now
        showing = null
    }

    /**
     * The camera started streaming again (it's off while a result is shown). A closed code must stay out
     * of view for [repeatAfterMs] from now: the first frames are often out of focus and miss it.
     */
    fun onCameraStarted(now: Long) {
        if (suppressed != null) suppressedLastSeen = now
    }

    /** Continuous mode: returns the first code in [keys] not yet accepted in this session, if any. */
    fun onContinuousFrame(keys: List<String>, now: Long): String? {
        if (now - lastAccepted < continuousIntervalMs) return null
        val candidate = keys.firstOrNull { it !in session } ?: return null
        session.add(candidate)
        lastAccepted = now
        return candidate
    }

    fun endSession() {
        session.clear()
    }

    fun reset() {
        showing = null
        suppressed = null
        session.clear()
    }
}
