package org.localvideofeed

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

// Warm Obsidian & Champagne Cinema Palette (Infuse / Apple TV / MUBI inspired)
internal val CinemaVoid = Color(0xFF070706)      // Pure warm obsidian for immersive playback
internal val CinemaCanvas = Color(0xFF0C0B0A)    // Deep warm charcoal for browse screens
internal val SurfaceQuiet = Color(0xFF151412)    // Quiet elevated surface (no wireframe borders)
internal val SurfaceRaised = Color(0xFF1F1D1A)   // Interactive pills, tiles, sheets
internal val SurfaceHover = Color(0xFF2A2723)    // Subtle active / hover tone

internal val VeilDark = Color(0x8C0A0908)        // Quiet translucent backdrop over video
internal val VeilSoft = Color(0x520A0908)        // Lighter scrim for floating controls

internal val InkPrimary = Color(0xFFF3EFE6)      // Warm ivory white
internal val InkSecondary = Color(0xFFA6A095)    // Warm stone grey
internal val InkTertiary = Color(0xFF6B665D)     // Quiet warm ash
internal val DividerHair = Color(0x14F3EFE6)     // Whisper-fine warm divider

internal val Champagne = Color(0xFFD6B57C)       // Refined champagne gold accent
internal val ChampagneSoft = Color(0x22D6B57C)   // Soft champagne wash
internal val CrimsonMuted = Color(0xFFD65A5A)    // Restrained cinema vermilion (heart / danger)
internal val CrimsonSoft = Color(0x20D65A5A)     // Soft vermilion wash
internal val SageGreen = Color(0xFF68B68A)       // Muted sage status indicator
internal val AmberMuted = Color(0xFFD9A657)      // Muted warm amber status

// Semantic aliases kept minimal for theme consistency
internal val FeedRed = Champagne
internal val Panel = SurfaceQuiet
internal val Muted = InkTertiary

internal val TabularStyle = TextStyle(fontFeatureSettings = "tnum")

internal fun Modifier.tonalSurface(
    shape: Shape = RoundedCornerShape(16.dp),
    fill: Color = SurfaceQuiet
): Modifier = this
    .clip(shape)
    .background(fill)

internal fun Modifier.veilSurface(
    shape: Shape = RoundedCornerShape(50),
    fill: Color = VeilDark
): Modifier = this
    .clip(shape)
    .background(fill)

/** Warm, subtle film-stock tonal gradient when a video frame has not been cached yet. */
internal fun posterBrush(seed: String): Brush {
    val palettes = listOf(
        listOf(Color(0xFF211E1A), Color(0xFF12110F)),
        listOf(Color(0xFF241D1B), Color(0xFF13100F)),
        listOf(Color(0xFF1B1F1D), Color(0xFF101211)),
        listOf(Color(0xFF22201B), Color(0xFF12110E)),
        listOf(Color(0xFF1D1C20), Color(0xFF111012)),
        listOf(Color(0xFF251F19), Color(0xFF13110E))
    )
    val pair = palettes[abs(seed.hashCode()) % palettes.size]
    return Brush.linearGradient(pair)
}

internal fun cleanTitle(raw: String): String =
    raw.replace('_', ' ').replace(Regex("\\s+"), " ").trim()

internal fun relativeTimeText(epochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val diff = (nowMs - epochMs).coerceAtLeast(0L)
    val minutes = diff / 60_000L
    val hours = diff / 3_600_000L
    return when {
        minutes < 1 -> "刚刚"
        minutes < 60 -> "${minutes} 分钟前"
        hours < 24 -> {
            val calNow = Calendar.getInstance().apply { timeInMillis = nowMs }
            val calThen = Calendar.getInstance().apply { timeInMillis = epochMs }
            if (calNow.get(Calendar.DAY_OF_YEAR) == calThen.get(Calendar.DAY_OF_YEAR) &&
                calNow.get(Calendar.YEAR) == calThen.get(Calendar.YEAR)
            ) "${hours} 小时前"
            else "昨天 " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMs))
        }
        hours < 48 -> "昨天 " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMs))
        else -> SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(epochMs))
    }
}

internal fun formatRate(rate: Float): String = when {
    rate == 1f -> "1.0×"
    rate == 2f -> "2.0×"
    rate == 3f -> "3.0×"
    rate == 4f -> "4.0×"
    else -> "${rate}×"
}
