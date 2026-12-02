package org.localvideofeed

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal sealed interface PlayerHudState {
    data class Brightness(val fraction: Float) : PlayerHudState
    data class Volume(val fraction: Float, val muted: Boolean) : PlayerHudState
    data class Seek(val positionMs: Long, val durationMs: Long, val deltaMs: Long) : PlayerHudState
    data class Toast(val icon: ImageVector, val message: String) : PlayerHudState
}

internal data class HeartBurstEvent(
    val id: Int,
    val position: Offset?,
    val angle: Float
)

internal data class DoubleTapSeekFeedback(
    val id: Int,
    val forward: Boolean,
    val accumulatedSeconds: Int
)

@Composable
internal fun PlayerButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    active: Boolean = false,
    subtleBackdrop: Boolean = false,
    action: () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.84f else 1f,
        spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow),
        label = "control-press"
    )
    val tint = if (active) Champagne else InkPrimary
    val baseModifier = modifier
        .size(if (large) 66.dp else 44.dp)
        .scale(scale)
        .let { m ->
            when {
                large -> m.specularGlass(CircleShape, fill = Color(0xAA12110F), rimStrength = 1.15f)
                subtleBackdrop -> m.specularGlass(CircleShape, fill = Color(0x8812110F), rimStrength = 0.8f)
                else -> m.clip(CircleShape)
            }
        }
        .clickable(source, indication = null, onClick = action)

    Box(baseModifier, contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(if (large) 30.dp else 22.dp))
    }
}

@Composable
internal fun VideoPill(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    trailing: ImageVector? = null,
    action: () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.93f else 1f,
        spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
        label = "pill-press"
    )
    Row(
        modifier
            .scale(scale)
            .specularGlass(RoundedCornerShape(50), fill = Color(0xAA141311), rimStrength = 0.95f)
            .clickable(source, indication = null, onClick = action)
            .padding(horizontal = 15.dp, vertical = 8.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, null, tint = Champagne, modifier = Modifier.size(14.dp))
        Text(text, color = InkPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.25.sp)
        if (trailing != null) {
            Icon(trailing, null, tint = InkSecondary, modifier = Modifier.size(13.dp))
        }
    }
}

/**
 * Molten Champagne Laser SeekBar:
 * Whisper-thin 2dp line when idle; ignites into a multi-pass glowing champagne beam with optical ring thumb on drag.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoSeekBar(
    value: Float,
    duration: Long,
    modifier: Modifier = Modifier,
    change: (Float) -> Unit,
    finish: () -> Unit,
    thin: Boolean = false,
    cancel: () -> Unit = {},
    interacting: (Boolean) -> Unit = {}
) {
    val interactions = remember { MutableInteractionSource() }
    var dragging by remember { mutableStateOf(false) }
    val currentCancel by rememberUpdatedState(cancel)
    val currentInteraction by rememberUpdatedState(interacting)
    LaunchedEffect(interactions) {
        interactions.interactions.collect {
            when (it) {
                is DragInteraction.Start -> { dragging = true; currentInteraction(true) }
                is DragInteraction.Stop -> { dragging = false; currentInteraction(false) }
                is DragInteraction.Cancel -> { dragging = false; currentInteraction(false); currentCancel() }
            }
        }
    }
    DisposableEffect(interactions) {
        onDispose { dragging = false; currentInteraction(false); currentCancel() }
    }
    val trackHeight by animateDpAsState(
        targetValue = when {
            dragging -> 5.dp
            thin -> 2.dp
            else -> 3.dp
        },
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "track-height"
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (dragging) 1f else 0f,
        animationSpec = tween(180),
        label = "beam-glow"
    )
    val thumbRadius by animateDpAsState(
        targetValue = when {
            dragging -> 7.5.dp
            thin -> 0.dp
            else -> 5.dp
        },
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "thumb-radius"
    )
    Slider(
        value = value.coerceIn(0f, duration.toFloat().coerceAtLeast(1f)),
        onValueChange = change,
        modifier = modifier,
        valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
        onValueChangeFinished = finish,
        colors = SliderDefaults.colors(
            thumbColor = InkPrimary,
            activeTrackColor = Champagne,
            inactiveTrackColor = InkPrimary.copy(alpha = 0.2f)
        ),
        interactionSource = interactions,
        thumb = { Spacer(Modifier.size(0.dp)) },
        track = { _ ->
            Canvas(Modifier.fillMaxWidth().height(if (thin) 30.dp else 34.dp)) {
                val fraction = (value / duration.coerceAtLeast(1)).coerceIn(0f, 1f)
                val y = size.height / 2f
                val stroke = trackHeight.toPx()
                val activeX = size.width * fraction

                // Inactive track
                drawLine(
                    color = InkPrimary.copy(alpha = if (dragging) 0.22f else 0.16f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )

                if (activeX > 0.5f) {
                    // Outer molten champagne laser bloom when scrubbing
                    if (glowAlpha > 0.01f) {
                        drawLine(
                            color = Champagne.copy(alpha = 0.30f * glowAlpha),
                            start = Offset(0f, y),
                            end = Offset(activeX, y),
                            strokeWidth = stroke * 3.4f,
                            cap = StrokeCap.Round
                        )
                    }
                    // Main beam gradient
                    drawLine(
                        brush = Brush.horizontalGradient(
                            0f to InkPrimary.copy(alpha = 0.86f),
                            0.7f to if (dragging) Champagne else InkPrimary.copy(alpha = 0.92f),
                            1f to if (dragging) Color(0xFFFFE5B4) else Champagne
                        ),
                        start = Offset(0f, y),
                        end = Offset(activeX, y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }

                val r = thumbRadius.toPx()
                if (r > 0.5f) {
                    if (glowAlpha > 0.01f) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Champagne.copy(alpha = 0.48f * glowAlpha), Color.Transparent),
                                center = Offset(activeX, y),
                                radius = r * 2.8f
                            ),
                            radius = r * 2.8f,
                            center = Offset(activeX, y)
                        )
                    }
                    drawCircle(color = InkPrimary, radius = r, center = Offset(activeX, y))
                    if (dragging) {
                        drawCircle(color = CinemaVoid, radius = r * 0.42f, center = Offset(activeX, y))
                    }
                }
            }
        }
    )
}

/**
 * Supersonic Shockwave + 14-Spark Gravity Particle Burst + Sculpted Floating Heart.
 */
@Composable
internal fun HeartBurstOverlay(event: HeartBurstEvent?, modifier: Modifier = Modifier) {
    if (event == null) return
    val density = LocalDensity.current
    key(event.id) {
        var visible by remember { mutableStateOf(true) }
        val progress = remember { Animatable(0f) }
        val heartScale = remember { Animatable(0.28f) }
        LaunchedEffect(event.id) {
            kotlinx.coroutines.coroutineScope {
                launch {
                    heartScale.animateTo(1.18f, spring(dampingRatio = 0.40f, stiffness = 520f))
                    heartScale.animateTo(1.0f, tween(90))
                }
                progress.animateTo(1f, tween(720, easing = FastOutSlowInEasing))
            }
            visible = false
        }
        if (visible) {
            val t = progress.value
            val alpha = (1f - ((t - 0.55f) / 0.45f).coerceIn(0f, 1f))
            val liftPx = -56f * t
            Box(modifier.fillMaxSize()) {
                Canvas(Modifier.fillMaxSize()) {
                    val origin = event.position ?: Offset(size.width / 2f, size.height / 2f)
                    // Supersonic shockwave ring
                    val ringRadius = (24.dp.toPx() + 92.dp.toPx() * t)
                    val ringAlpha = (1f - t).coerceIn(0f, 1f) * 0.65f
                    drawCircle(
                        brush = Brush.sweepGradient(
                            listOf(Champagne.copy(alpha = ringAlpha), CrimsonMuted.copy(alpha = ringAlpha), Champagne.copy(alpha = ringAlpha)),
                            center = origin
                        ),
                        radius = ringRadius,
                        center = origin,
                        style = Stroke(width = (3.2f * (1f - t * 0.75f)).dp.toPx())
                    )
                    // Soft inner flash bloom
                    if (t < 0.45f) {
                        val flash = (1f - t / 0.45f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(CrimsonMuted.copy(alpha = 0.36f * flash), Color.Transparent),
                                center = origin,
                                radius = 78.dp.toPx()
                            ),
                            radius = 78.dp.toPx(),
                            center = origin
                        )
                    }
                    // 14 physics sparks with drag + subtle gravity
                    val sparkCount = 14
                    val maxReach = 108.dp.toPx()
                    val gravity = 34.dp.toPx() * t * t
                    for (i in 0 until sparkCount) {
                        val baseAngle = (i.toFloat() / sparkCount) * (2f * PI.toFloat()) + (event.id % 7) * 0.3f
                        val speedVar = if (i % 2 == 0) 1.0f else 0.68f
                        val dist = maxReach * speedVar * (1f - (1f - t) * (1f - t))
                        val sx = origin.x + cos(baseAngle) * dist
                        val sy = origin.y + sin(baseAngle) * dist + gravity
                        val sparkColor = if (i % 3 == 0) Champagne else CrimsonMuted
                        val sparkR = (if (i % 2 == 0) 3.4.dp else 2.2.dp).toPx() * (1f - t * 0.7f)
                        drawCircle(
                            color = sparkColor.copy(alpha = (1f - t).coerceIn(0f, 1f)),
                            radius = sparkR.coerceAtLeast(0.5f),
                            center = Offset(sx, sy)
                        )
                    }
                }

                val iconSize = 86.dp
                val halfPx = with(density) { (iconSize / 2).toPx() }
                val posModifier = if (event.position != null) {
                    Modifier.offset {
                        IntOffset(
                            (event.position.x - halfPx).roundToInt(),
                            (event.position.y - halfPx + liftPx).roundToInt()
                        )
                    }
                } else {
                    Modifier
                        .align(Alignment.Center)
                        .offset { IntOffset(0, liftPx.roundToInt()) }
                }
                Icon(
                    AppIcons.HeartFilled,
                    contentDescription = null,
                    tint = CrimsonMuted,
                    modifier = posModifier
                        .size(iconSize)
                        .rotate(event.angle)
                        .scale(heartScale.value)
                        .alpha(alpha)
                )
            }
        }
    }
}

/**
 * Anamorphic Optical Edge Light-Wave on Double-Tap ±10s Seek.
 */
@Composable
internal fun DoubleTapSeekOverlay(feedback: DoubleTapSeekFeedback?, modifier: Modifier = Modifier) {
    if (feedback == null) return
    key(feedback.id) {
        var visible by remember { mutableStateOf(true) }
        val wave = remember { Animatable(0f) }
        LaunchedEffect(feedback.id) {
            wave.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
            visible = false
        }
        if (visible) {
            val w = wave.value
            val fade = if (w < 0.25f) w / 0.25f else (1f - (w - 0.25f) / 0.75f)
            Box(modifier.fillMaxSize()) {
                val align = if (feedback.forward) Alignment.CenterEnd else Alignment.CenterStart
                Canvas(Modifier.fillMaxSize()) {
                    val cx = if (feedback.forward) size.width * 1.06f else -size.width * 0.06f
                    val cy = size.height * 0.5f
                    val radius = size.width * (0.34f + 0.14f * w)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Champagne.copy(alpha = 0.28f * fade),
                                InkPrimary.copy(alpha = 0.08f * fade),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy),
                            radius = radius
                        ),
                        radius = radius,
                        center = Offset(cx, cy)
                    )
                }
                Column(
                    modifier = Modifier
                        .align(align)
                        .padding(horizontal = 38.dp)
                        .alpha(fade.coerceIn(0f, 1f)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        if (feedback.forward) AppIcons.Forward else AppIcons.Rewind,
                        contentDescription = null,
                        tint = Champagne,
                        modifier = Modifier.size(30.dp).scale(0.92f + 0.14f * w)
                    )
                    Text(
                        text = if (feedback.forward) "+${feedback.accumulatedSeconds}s" else "-${feedback.accumulatedSeconds}s",
                        color = InkPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TabularStyle
                    )
                }
            }
        }
    }
}

/**
 * Dynamic Island Morphing HUD:
 * Specular smoked-glass capsule that smoothly expands/contracts between kinetic wave, meter, and Leica vernier dial.
 */
@Composable
internal fun PlayerHudOverlay(
    holding: Boolean,
    hud: PlayerHudState?,
    modifier: Modifier = Modifier
) {
    val active = holding || hud != null
    AnimatedVisibility(
        visible = active,
        modifier = modifier,
        enter = fadeIn(tween(140)) + scaleIn(spring(dampingRatio = 0.68f, stiffness = 460f), initialScale = 0.86f),
        exit = fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.92f)
    ) {
        Box(
            Modifier
                .specularGlass(RoundedCornerShape(28.dp), fill = Color(0xCC11100E), rimStrength = 1.15f)
                .animateContentSize(spring(dampingRatio = 0.74f, stiffness = 420f))
        ) {
            if (holding) {
                SpeedHoldIsland()
            } else {
                when (val state = hud) {
                    is PlayerHudState.Brightness -> MeterIsland(AppIcons.Sun, "亮度", state.fraction)
                    is PlayerHudState.Volume -> MeterIsland(
                        icon = if (state.muted || state.fraction <= 0.01f) AppIcons.VolumeMute else AppIcons.Volume,
                        label = "音量",
                        fraction = state.fraction
                    )
                    is PlayerHudState.Seek -> SeekVernierDial(state.positionMs, state.durationMs, state.deltaMs)
                    is PlayerHudState.Toast -> ToastIsland(state.icon, state.message)
                    null -> Unit
                }
            }
        }
    }
}

@Composable
private fun SpeedHoldIsland() {
    val infinite = rememberInfiniteTransition(label = "kinetic-wave")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(680, easing = LinearEasing), RepeatMode.Restart),
        label = "wave-phase"
    )
    Row(
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 4-bar kinetic golden wave
        Row(
            modifier = Modifier.height(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.5.dp)
        ) {
            for (i in 0 until 4) {
                val h = 0.35f + 0.65f * ((sin(phase + i * 0.9f) + 1f) * 0.5f)
                Box(
                    Modifier
                        .width(2.5.dp)
                        .fillMaxHeight(h)
                        .clip(CircleShape)
                        .background(Champagne)
                )
            }
        }
        Text("2.0× 倍速推进", color = InkPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, style = TabularStyle)
    }
}

@Composable
private fun MeterIsland(icon: ImageVector, label: String, fraction: Float) {
    val clamped = fraction.coerceIn(0f, 1f)
    Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Icon(icon, label, tint = Champagne, modifier = Modifier.size(17.dp))
        Canvas(Modifier.width(112.dp).height(6.dp)) {
            val y = size.height / 2f
            drawLine(
                color = InkPrimary.copy(alpha = 0.16f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
            val activeX = size.width * clamped
            if (activeX > 1f) {
                drawLine(
                    color = Champagne.copy(alpha = 0.30f),
                    start = Offset(0f, y),
                    end = Offset(activeX, y),
                    strokeWidth = 6.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    brush = Brush.horizontalGradient(listOf(InkPrimary, Champagne)),
                    start = Offset(0f, y),
                    end = Offset(activeX, y),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
        Text(
            "${(clamped * 100).roundToInt()}%",
            color = InkPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            style = TabularStyle,
            modifier = Modifier.width(34.dp)
        )
    }
}

/**
 * Leica / Teenage Engineering Vernier Scrub Dial:
 * Displays target timestamp + delta + a live scrolling 35mm tick-mark dial driven by playback milliseconds!
 */
@Composable
internal fun SeekHudCard(positionMs: Long, durationMs: Long, deltaMs: Long? = null) {
    Box(Modifier.specularGlass(RoundedCornerShape(20.dp), fill = Color(0xCC11100E), rimStrength = 1.1f)) {
        SeekVernierDial(positionMs, durationMs, deltaMs)
    }
}

@Composable
private fun SeekVernierDial(positionMs: Long, durationMs: Long, deltaMs: Long? = null) {
    val fraction = (positionMs.toFloat() / durationMs.coerceAtLeast(1)).coerceIn(0f, 1f)
    Column(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                timeText(positionMs),
                color = InkPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                style = TabularStyle
            )
            Text(
                "/ ${timeText(durationMs)}",
                color = InkSecondary,
                fontSize = 12.sp,
                style = TabularStyle,
                modifier = Modifier.padding(bottom = 1.5.dp)
            )
            if (deltaMs != null && abs(deltaMs) >= 1000L) {
                val sign = if (deltaMs > 0) "+" else "-"
                Text(
                    "$sign${timeText(abs(deltaMs))}",
                    color = Champagne,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TabularStyle,
                    modifier = Modifier
                        .padding(start = 6.dp, bottom = 1.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(ChampagneSoft)
                        .padding(horizontal = 6.dp, vertical = 1.5.dp)
                )
            }
        }

        // Live scrolling 35mm vernier tick-mark ruler
        Canvas(Modifier.width(176.dp).height(16.dp)) {
            val centerX = size.width / 2f
            val pxPerSec = 8.dp.toPx()
            val currentSec = positionMs / 1000f
            val visibleHalfSecs = (size.width / 2f / pxPerSec).toInt() + 2
            val baseSec = currentSec.toInt()

            for (s in (baseSec - visibleHalfSecs)..(baseSec + visibleHalfSecs)) {
                if (s < 0 || s * 1000L > durationMs + 500L) continue
                val x = centerX + (s - currentSec) * pxPerSec
                if (x < 2f || x > size.width - 2f) continue
                val distFade = (1f - abs(x - centerX) / (size.width / 2f)).coerceIn(0f, 1f)
                val isMajor = s % 10 == 0
                val isMid = s % 5 == 0
                val tickH = when {
                    isMajor -> size.height * 0.78f
                    isMid -> size.height * 0.52f
                    else -> size.height * 0.30f
                }
                val top = (size.height - tickH) / 2f
                drawLine(
                    color = (if (isMajor) Champagne else InkPrimary).copy(alpha = (if (isMajor) 0.75f else 0.32f) * distFade),
                    start = Offset(x, top),
                    end = Offset(x, top + tickH),
                    strokeWidth = (if (isMajor) 1.4.dp else 1.dp).toPx(),
                    cap = StrokeCap.Round
                )
            }
            // Fixed center golden vernier needle
            drawLine(
                color = Champagne,
                start = Offset(centerX, 0f),
                end = Offset(centerX, size.height),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Micro progress bar
        Box(
            Modifier
                .width(176.dp)
                .height(2.dp)
                .clip(CircleShape)
                .background(InkPrimary.copy(alpha = 0.14f))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(Champagne)
            )
        }
    }
}

@Composable
private fun ToastIsland(icon: ImageVector, message: String) {
    Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, null, tint = Champagne, modifier = Modifier.size(15.dp))
        Text(message, color = InkPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun FullscreenTransport(
    title: String,
    resolutionTag: String?,
    playing: Boolean,
    position: Long,
    duration: Long,
    rate: Float,
    filled: Boolean,
    onBack: () -> Unit,
    onToggle: () -> Unit,
    onSeek: (Long) -> Unit,
    onSettings: () -> Unit,
    onFit: () -> Unit,
    onLock: () -> Unit,
    onClean: () -> Unit,
    fullscreen: Boolean,
    onFullscreen: () -> Unit,
    onInteracting: (Boolean) -> Unit = {}
) {
    var preview by remember { mutableFloatStateOf(position.toFloat()) }
    var scrubbing by remember { mutableStateOf(false) }
    val compact = LocalConfiguration.current.screenWidthDp < 460
    val shownPos = if (scrubbing) preview.toLong() else position

    Box(Modifier.fillMaxSize()) {
        // Top atmospheric scrim + clean hairline header
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(124.dp)
                .background(Brush.verticalGradient(listOf(CinemaVoid.copy(alpha = 0.80f), Color.Transparent)))
        )
        Row(
            Modifier
                .fillMaxWidth()
                .displayCutoutPadding()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PlayerButton(AppIcons.ArrowLeft, if (fullscreen) "退出全屏" else "返回", action = onBack)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    cleanTitle(title),
                    color = InkPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (resolutionTag != null) {
                    Text(resolutionTag, color = Champagne.copy(alpha = 0.88f), fontSize = 11.sp, style = TabularStyle)
                }
            }
            PlayerButton(AppIcons.Sliders, "播放设置", action = onSettings)
        }

        // Center transport cluster
        Row(
            modifier = Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(36.dp)
        ) {
            PlayerButton(AppIcons.Rewind, "后退10秒") { onSeek(position - 10_000) }
            PlayerButton(
                icon = if (playing) AppIcons.Pause else AppIcons.Play,
                label = if (playing) "暂停" else "播放",
                large = true,
                action = onToggle
            )
            PlayerButton(AppIcons.Forward, "快进10秒") { onSeek(position + 10_000) }
        }

        AnimatedVisibility(
            visible = scrubbing,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 136.dp),
            enter = fadeIn(tween(110)) + scaleIn(tween(130), initialScale = 0.92f),
            exit = fadeOut(tween(160))
        ) {
            SeekHudCard(shownPos, duration)
        }

        // Bottom dock
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, CinemaVoid.copy(alpha = 0.65f), CinemaVoid.copy(alpha = 0.92f))))
                .displayCutoutPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(timeText(shownPos), color = InkPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium, style = TabularStyle)
                Text(timeText(duration), color = InkSecondary, fontSize = 11.sp, style = TabularStyle)
            }
            VideoSeekBar(
                value = if (scrubbing) preview else position.toFloat(),
                duration = duration,
                modifier = Modifier.fillMaxWidth(),
                change = { preview = it; scrubbing = true },
                finish = { onSeek(preview.toLong()); scrubbing = false },
                cancel = { scrubbing = false },
                interacting = onInteracting
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)
            ) {
                PlayerButton(
                    icon = if (playing) AppIcons.Pause else AppIcons.Play,
                    label = if (playing) "暂停" else "播放",
                    action = onToggle
                )
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (rate != 1f) ChampagneSoft else Color.Transparent)
                        .clickable(onClick = onSettings)
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text(
                        formatRate(rate),
                        color = if (rate != 1f) Champagne else InkPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        style = TabularStyle
                    )
                }
                PlayerButton(AppIcons.AspectFit, "适应或铺满", active = filled, action = onFit)
                PlayerButton(AppIcons.EyeOff, "清屏", action = onClean)
                PlayerButton(AppIcons.Unlock, "锁定控制", action = onLock)
                PlayerButton(
                    icon = if (fullscreen) AppIcons.FullscreenExit else AppIcons.Fullscreen,
                    label = if (fullscreen) "退出全屏" else "全屏",
                    action = onFullscreen
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerOptions(
    item: FeedItem,
    rate: Float,
    resolutionTag: String?,
    ambilight: Boolean,
    onAmbilight: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onRate: (Float) -> Unit,
    onHide: () -> Unit,
    onTracks: () -> Unit,
    onFull: () -> Unit,
    onClean: () -> Unit,
    onPip: () -> Unit
) {
    var help by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceQuiet,
        contentColor = InkPrimary,
        tonalElevation = 0.dp,
        dragHandle = {
            Box(
                Modifier
                    .padding(vertical = 12.dp)
                    .size(width = 36.dp, height = 3.5.dp)
                    .clip(CircleShape)
                    .background(Champagne.copy(alpha = 0.35f))
            )
        }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Header
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("播放控制", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = InkPrimary)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        cleanTitle(item.title),
                        color = InkSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (resolutionTag != null) {
                        Text(
                            resolutionTag,
                            color = Champagne,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TabularStyle,
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(ChampagneSoft)
                                .padding(horizontal = 6.dp, vertical = 1.5.dp)
                        )
                    }
                }
            }

            // Speed selector
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("倍速", color = InkSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text(formatRate(rate), color = if (rate != 1f) Champagne else InkTertiary, fontSize = 12.sp, fontWeight = FontWeight.Medium, style = TabularStyle)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.25f, 0.5f, 1f, 1.25f, 1.5f, 2f, 3f, 4f).chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { speed ->
                                val selected = rate == speed
                                val scale by animateFloatAsState(if (selected) 1.02f else 1f, spring(stiffness = 450f), label = "spd")
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .scale(scale)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(if (selected) InkPrimary else SurfaceRaised)
                                        .clickable { onRate(speed) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        formatRate(speed),
                                        color = if (selected) CinemaVoid else InkPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        style = TabularStyle
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick controls
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickTile(AppIcons.Fullscreen, "全屏", Modifier.weight(1f), onFull)
                QuickTile(AppIcons.Subtitles, "字幕音轨", Modifier.weight(1f), onTracks)
                QuickTile(AppIcons.EyeOff, "清屏", Modifier.weight(1f), onClean)
                QuickTile(AppIcons.Pip, "画中画", Modifier.weight(1f), onPip)
            }

            // Ambilight + Preferences + Gesture guide
            Column(Modifier.tonalSurface(RoundedCornerShape(15.dp), fill = SurfaceRaised)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onAmbilight(!ambilight) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(AppIcons.AmbientGlow, null, tint = Champagne, modifier = Modifier.size(19.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("流光溢彩环境光", color = InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("实时提取画面色彩晕染上下影院幕布", color = InkTertiary, fontSize = 11.sp)
                    }
                    Switch(
                        checked = ambilight,
                        onCheckedChange = onAmbilight,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CinemaVoid,
                            checkedTrackColor = Champagne,
                            uncheckedThumbColor = InkSecondary,
                            uncheckedTrackColor = SurfaceQuiet,
                            uncheckedBorderColor = Color.Transparent
                        )
                    )
                }
                HorizontalDivider(color = DividerHair, modifier = Modifier.padding(horizontal = 16.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onHide)
                        .padding(horizontal = 16.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(AppIcons.EyeOff, null, tint = CrimsonMuted, modifier = Modifier.size(19.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("不喜欢此视频", color = InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("停止在发现页推荐整部影片", color = InkTertiary, fontSize = 11.sp)
                    }
                    Icon(AppIcons.ChevronRight, null, tint = InkTertiary, modifier = Modifier.size(16.dp))
                }
                HorizontalDivider(color = DividerHair, modifier = Modifier.padding(horizontal = 16.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { help = !help }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(AppIcons.Gesture, null, tint = InkSecondary, modifier = Modifier.size(19.dp))
                    Text("手势指南", color = InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Icon(
                        if (help) AppIcons.ChevronUp else AppIcons.ChevronDown,
                        null,
                        tint = InkTertiary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                AnimatedVisibility(visible = help) {
                    Column(
                        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 15.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        GestureHintRow("长按画面", "临时 2.0× 倍速，松手恢复")
                        GestureHintRow("双指张开 / 合拢", "进入或退出清屏模式")
                        GestureHintRow("全屏左右侧上下滑", "左侧调亮度，右侧调音量")
                        GestureHintRow("全屏横向滑动", "35mm 游标刻度尺精细调进度")
                        GestureHintRow("全屏双击左 / 右", "光波累计快退 / 快进 10 秒")
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickTile(icon: ImageVector, label: String, modifier: Modifier = Modifier, action: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.93f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "tile")
    Column(
        modifier
            .scale(scale)
            .specularGlass(RoundedCornerShape(14.dp), fill = SurfaceRaised, rimStrength = 0.55f)
            .clickable(source, indication = null, onClick = action)
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Icon(icon, label, tint = InkPrimary, modifier = Modifier.size(20.dp))
        Text(label, color = InkSecondary, fontSize = 11.sp, fontWeight = FontWeight.Normal)
    }
}

@Composable
private fun GestureHintRow(gesture: String, effect: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(gesture, color = InkPrimary.copy(alpha = 0.88f), fontSize = 11.sp)
        Text(effect, color = InkTertiary, fontSize = 11.sp)
    }
}
