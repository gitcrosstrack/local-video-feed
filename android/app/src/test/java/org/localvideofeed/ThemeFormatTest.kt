package org.localvideofeed

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeFormatTest {
    @Test fun cleanTitleNormalizesUnderscoresAndSpaces() {
        assertEquals("Moonlit Coast 4K", cleanTitle("Moonlit_Coast__4K "))
        assertEquals("demo-60s", cleanTitle("demo-60s"))
    }

    @Test fun formatRateKeepsConsistentDecimals() {
        assertEquals("1.0×", formatRate(1f))
        assertEquals("2.0×", formatRate(2f))
        assertEquals("1.25×", formatRate(1.25f))
        assertEquals("0.5×", formatRate(0.5f))
    }

    @Test fun relativeTimeFormatsRecentBuckets() {
        val now = 1_700_000_000_000L
        assertEquals("刚刚", relativeTimeText(now - 20_000L, now))
        assertEquals("15 分钟前", relativeTimeText(now - 15 * 60_000L, now))
    }
}
