package org.localvideofeed

/** A virtual segment changes playback state, never the underlying media URL. */
internal class PlaybackBoundary(private val endMs: Long) {
    private var full = false
    private var advanced = false
    init { require(endMs > 0) }
    fun continueFull() { full = true }
    val mayCommitAdvance: Boolean get() = advanced && !full
    fun shouldAdvance(positionMs: Long, ended: Boolean = false): Boolean {
        if (full || advanced || (!ended && positionMs < endMs)) return false
        advanced = true
        return true
    }
}
