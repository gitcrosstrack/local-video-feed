package org.localvideofeed

/** Keep optimistic seek getters separate from confirmed native timestamps, without latching forever. */
internal class PlaybackPosition {
    private var target: Long? = null
    private var requestedAt = 0L
    private var last = 0L
    private var firstNative: Long? = null
    private var previousGetter: Long? = null

    val pendingTarget: Long? @Synchronized get() = target
    val ready: Boolean @Synchronized get() = target == null

    @Synchronized fun reset(position: Long, nowMs: Long) {
        last = position.coerceAtLeast(0)
        target = last.takeIf { it > 0 }
        requestedAt = nowMs; firstNative = null; previousGetter = null
    }

    @Synchronized fun request(position: Long, nowMs: Long) {
        target = position.coerceAtLeast(0)
        requestedAt = nowMs; firstNative = null; previousGetter = null
    }

    @Synchronized fun onNativeTime(time: Long, nowMs: Long) {
        if (time < 0) return
        val pending = target
        if (pending == null) { last = time; return }
        // :start-time can already be honored before Playing/SeekableChanged arrives.
        val near = kotlin.math.abs(time - pending) <= 2_000
        val advanced = firstNative?.let { it != time } == true
        if (near || (nowMs - requestedAt >= 3_000 && advanced)) {
            target = null; last = time
        } else if (firstNative == null) firstNative = time
    }

    @Synchronized fun read(nativeTime: Long, ended: Boolean, playing: Boolean, nowMs: Long): Long {
        target?.let { pending ->
            // Some inputs sparsely emit TimeChanged. A genuinely advancing getter is a bounded fallback.
            val advancing = nativeTime >= 0 && previousGetter?.let { it != nativeTime } == true
            previousGetter = nativeTime.takeIf { it >= 0 }
            if (playing && advancing && nowMs - requestedAt >= 3_000) {
                target = null; last = nativeTime
            } else return pending
        }
        if (!ended && nativeTime >= 0) last = nativeTime
        return last
    }

    @Synchronized fun finish(length: Long) { target = null; last = maxOf(last, length) }
}
