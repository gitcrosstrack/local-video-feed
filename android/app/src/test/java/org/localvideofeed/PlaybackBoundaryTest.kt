package org.localvideofeed

import org.junit.Assert.*
import org.junit.Test

class PlaybackBoundaryTest {
    @Test fun advancesAtBoundaryOnce() {
        val boundary = PlaybackBoundary(300_000)
        assertFalse(boundary.shouldAdvance(299_999))
        assertTrue(boundary.shouldAdvance(300_000))
        assertFalse(boundary.shouldAdvance(300_500))
    }
    @Test fun continueWatchingRemovesBoundary() {
        val boundary = PlaybackBoundary(300_000)
        boundary.continueFull()
        assertFalse(boundary.shouldAdvance(300_000))
        assertFalse(boundary.shouldAdvance(600_000))
    }
    @Test fun delayedTickStillAdvances() {
        assertTrue(PlaybackBoundary(300_000).shouldAdvance(300_900))
    }
    @Test fun continueWholeCancelsAlreadyPendingTransition() {
        val boundary = PlaybackBoundary(300_000)
        assertTrue(boundary.shouldAdvance(300_001))
        assertTrue(boundary.mayCommitAdvance)
        boundary.continueFull()
        assertFalse(boundary.mayCommitAdvance)
        assertFalse(boundary.shouldAdvance(300_900))
    }
    @Test fun nativeEndAdvancesEvenWhenContainerDurationRoundsUp() {
        val boundary = PlaybackBoundary(26_810)
        assertTrue(boundary.shouldAdvance(26_760, ended = true))
        assertFalse(boundary.shouldAdvance(26_760, ended = true))
    }
    @Test fun fullPlaybackDoesNotAutoSwipeAtNativeEnd() {
        val boundary = PlaybackBoundary(10_000)
        boundary.continueFull()
        assertFalse(boundary.shouldAdvance(10_000, ended = true))
    }
}
