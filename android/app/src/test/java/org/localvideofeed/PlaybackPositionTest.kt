package org.localvideofeed

import org.junit.Assert.*
import org.junit.Test

class PlaybackPositionTest {
    @Test fun startTimeCanBeConfirmedBeforeSeekableEvent() {
        val clock = PlaybackPosition()
        clock.reset(600_000, 0)
        clock.onNativeTime(600_200, 100)
        assertTrue(clock.ready)
        assertEquals(600_500L, clock.read(600_500, false, true, 500))
    }
    @Test fun optimisticGetterDoesNotAcknowledgeSeek() {
        val clock = PlaybackPosition()
        clock.reset(0, 0)
        clock.request(20_000, 100)
        assertEquals(20_000L, clock.read(20_000, false, true, 200))
        assertFalse(clock.ready)
    }
    @Test fun coarseNativeTimestampsCannotFreezeProgressForever() {
        val clock = PlaybackPosition()
        clock.reset(600_000, 0)
        clock.onNativeTime(606_000, 500)
        assertFalse(clock.ready)
        clock.onNativeTime(609_000, 3_500)
        assertTrue(clock.ready)
        assertEquals(609_250L, clock.read(609_250, false, true, 3_750))
    }
    @Test fun SparseEventsRecoverFromAnAdvancingGetter() {
        val clock = PlaybackPosition()
        clock.reset(120_000, 0)
        clock.read(123_000, false, true, 500)
        assertEquals(126_000L, clock.read(126_000, false, true, 3_500))
        assertTrue(clock.ready)
    }
    @Test fun pausedOrStationaryGetterDoesNotConfirmSeek() {
        val clock = PlaybackPosition()
        clock.reset(0, 0)
        clock.request(30_000, 0)
        clock.read(30_000, false, false, 500)
        clock.read(30_000, false, false, 10_000)
        assertFalse(clock.ready)
        clock.read(30_000, false, true, 11_000)
        assertFalse(clock.ready)
    }
    @Test fun backwardAndRepeatedSeeksFollowTheLatestTarget() {
        val clock = PlaybackPosition()
        clock.reset(0, 0)
        clock.request(60_000, 100)
        clock.request(10_000, 500)
        clock.onNativeTime(60_000, 600)
        assertFalse(clock.ready)
        clock.onNativeTime(10_300, 700)
        assertTrue(clock.ready)
        assertEquals(10_700L, clock.read(10_700, false, true, 1_000))
    }
    @Test fun endKeepsTheFinalTimestampAfterNativeGetterResets() {
        val clock = PlaybackPosition()
        clock.reset(0, 0)
        clock.onNativeTime(9_700, 5_000)
        clock.finish(10_000)
        assertEquals(10_000L, clock.read(0, true, false, 5_500))
    }
}
