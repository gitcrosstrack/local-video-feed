package org.localvideofeed

import org.junit.Assert.*
import org.junit.Test

class HoldSpeedTest {
    @Test fun releaseRestoresSelectedSpeedIncludingNestedPresses() {
        val hold = HoldSpeed()
        assertEquals(2f, hold.begin(1.5f))
        assertEquals(2f, hold.begin(2f))
        assertEquals(1.5f, hold.end())
        assertNull(hold.end())
        hold.begin(.5f)
        assertEquals(.5f, hold.end())
    }
}
