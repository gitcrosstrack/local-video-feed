package org.localvideofeed

import android.graphics.Bitmap
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * VisionOS-inspired Smoked Liquid Glass surface:
 * Deep warm translucent obsidian fill + directional specular rim lighting (bright top-left, subtle bottom-right).
 */
internal fun Modifier.specularGlass(
    shape: Shape = RoundedCornerShape(24.dp),
    fill: Color = Color(0xBD141311),
    rimStrength: Float = 1f,
    borderWidth: Dp = 0.8.dp
): Modifier = this
    .clip(shape)
    .background(
        Brush.verticalGradient(
            listOf(
                Color(0xFF22201C).copy(alpha = fill.alpha * 0.95f),
                fill
            )
        )
    )
    .border(
        width = borderWidth,
        brush = Brush.linearGradient(
            0f to Champagne.copy(alpha = 0.34f * rimStrength),
            0.35f to InkPrimary.copy(alpha = 0.16f * rimStrength),
            0.7f to InkPrimary.copy(alpha = 0.04f * rimStrength),
            1f to Champagne.copy(alpha = 0.12f * rimStrength)
        ),
        shape = shape
    )

/** Subtle diagonal optical light sheen sweeping gently across primary hero buttons. */
@Composable
internal fun Modifier.shimmerSweep(enabled: Boolean = true): Modifier {
    if (!enabled) return this
    val transition = rememberInfiniteTransition(label = "shimmer-sweep")
    val progress by transition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer-x"
    )
    return this.drawWithContent {
        drawContent()
        val bandWidth = size.width * 0.42f
        val center = size.width * progress
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Champagne.copy(alpha = 0.28f),
                    Color.White.copy(alpha = 0.35f),
                    Color.Transparent
                ),
                start = Offset(center - bandWidth, 0f),
                end = Offset(center + bandWidth, size.height)
            ),
            blendMode = BlendMode.SrcAtop
        )
    }
}

private const val ANAMORPHIC_AURORA_AGSL = """
uniform float2 resolution;
uniform float time;
uniform float2 pointer;
uniform float intensity;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(resolution, float2(1.0));
    float aspect = resolution.x / max(resolution.y, 1.0);
    float2 p = (uv - 0.5) * float2(aspect, 1.0);
    float2 ptr = (pointer - 0.5) * float2(aspect, 1.0);

    // Organic flowing anamorphic caustics (deep high-contrast OLED curve)
    float t = time * 0.38;
    float wave1 = sin(p.x * 3.4 + t + sin(p.y * 2.8 - t * 0.7)) * 0.5 + 0.5;
    float wave2 = cos(p.y * 4.0 - t * 0.8 + cos(p.x * 2.5 + t * 0.5)) * 0.5 + 0.5;
    float ribbon = pow(wave1 * wave2, 3.6);

    // Razor-sharp anamorphic horizontal cinema lens streak near top
    float2 flareCenter = float2(ptr.x * 0.42 - 0.08, -0.32 + sin(t * 0.6) * 0.03);
    float2 d = p - flareCenter;
    float streak = exp(-(d.x * d.x * 1.8 + d.y * d.y * 32.0));
    float halo = exp(-(d.x * d.x * 2.2 + d.y * d.y * 8.5));

    // Touch-reactive warm halo
    float distPtr = length(p - (ptr - 0.5) * float2(aspect, 1.0));
    float touchGlow = exp(-distPtr * 4.2) * 0.22;

    // Subtle 35mm optical grain
    float grain = fract(sin(dot(fragCoord, float2(12.9898, 78.233)) + time) * 43758.5453);

    half3 voidCol = half3(0.031, 0.029, 0.026);
    half3 champagne = half3(0.85, 0.71, 0.48);
    half3 amberDeep = half3(0.42, 0.27, 0.14);
    half3 ivory = half3(0.96, 0.94, 0.90);

    half3 col = voidCol;
    col += amberDeep * half((ribbon * 0.26 + halo * 0.18) * intensity);
    col += champagne * half((streak * 0.30 + touchGlow * 0.24) * intensity);
    col += ivory * half(pow(streak, 2.6) * 0.16 * intensity);
    col += half((grain - 0.5) * 0.012);

    // Preserve pure OLED black depth in lower canvas
    col *= half(smoothstep(1.35, 0.12, uv.y * 0.72));
    return half4(col, 1.0);
}
"""

/**
 * Hardware-accelerated 120fps AGSL Volumetric Anamorphic Cinema Backdrop (API 33+),
 * with graceful animated multi-layered radial light fallback on older Android versions.
 */
@Composable
internal fun AnamorphicAuroraBackdrop(
    modifier: Modifier = Modifier,
    intensity: Float = 1f,
    pointerNormalized: Offset = Offset(0.35f, 0.22f)
) {
    val infinite = rememberInfiniteTransition(label = "aurora-clock")
    val clock by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI * 10f).toFloat(),
        animationSpec = infiniteRepeatable(tween(62_000, easing = LinearEasing), RepeatMode.Restart),
        label = "shader-time"
    )
    val smoothPtrX by animateFloatAsState(pointerNormalized.x.coerceIn(0f, 1f), spring(stiffness = 80f), label = "px")
    val smoothPtrY by animateFloatAsState(pointerNormalized.y.coerceIn(0f, 1f), spring(stiffness = 80f), label = "py")

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = remember { RuntimeShader(ANAMORPHIC_AURORA_AGSL) }
        val brush = remember(shader) { ShaderBrush(shader) }
        Canvas(modifier.fillMaxSize()) {
            shader.setFloatUniform("resolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
            shader.setFloatUniform("time", clock)
            shader.setFloatUniform("pointer", smoothPtrX, smoothPtrY)
            shader.setFloatUniform("intensity", intensity)
            drawRect(brush = brush)
        }
    } else {
        Canvas(modifier.fillMaxSize().background(CinemaCanvas)) {
            val cx = size.width * (0.35f + 0.18f * cos(clock * 0.4f))
            val cy = size.height * (0.18f + 0.06f * sin(clock * 0.5f))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Champagne.copy(alpha = 0.18f * intensity), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = size.maxDimension * 0.65f
                ),
                center = Offset(cx, cy),
                radius = size.maxDimension * 0.65f
            )
        }
    }
}

/**
 * Real-Time Cinema Ambilight Stage:
 * Crossfades live low-res video samples under a heavy 72dp GPU Gaussian blur,
 * turning dead black letterboxes into a breathing OLED cinema light field.
 */
@Composable
internal fun AmbilightBackdrop(
    frame: Bitmap?,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled || frame == null || frame.isRecycled) return
    val imageBitmap = remember(frame) { frame.asImageBitmap() }
    Box(modifier.fillMaxSize()) {
        Crossfade(
            targetState = imageBitmap,
            animationSpec = tween(durationMillis = 680, easing = LinearOutSlowInEasing),
            label = "ambilight-crossfade"
        ) { target ->
            Image(
                bitmap = target,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.62f,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(74.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
            )
        }
        // Cinema atmospheric vignette so foreground typography & video contrast stay razor-sharp
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to CinemaVoid.copy(alpha = 0.62f),
                        0.28f to CinemaVoid.copy(alpha = 0.18f),
                        0.72f to CinemaVoid.copy(alpha = 0.22f),
                        1f to CinemaVoid.copy(alpha = 0.86f)
                    )
                )
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color.Transparent, CinemaVoid.copy(alpha = 0.55f)),
                        radius = 1400f
                    )
                )
        )
    }
}

/** Animated pulsing radar rings around active online telemetry indicators. */
@Composable
internal fun PulsingStatusOrb(color: Color, modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "orb-pulse")
    val ringScale by infinite.animateFloat(
        initialValue = 0.8f,
        targetValue = 2.4f,
        animationSpec = infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "orb-scale"
    )
    val ringAlpha by infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "orb-alpha"
    )
    Box(modifier.size(16.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                color = color.copy(alpha = ringAlpha),
                radius = (size.minDimension / 2f) * (ringScale / 2.2f),
                style = Stroke(width = 1.2.dp.toPx())
            )
        }
        Box(Modifier.size(6.5.dp).clip(CircleShape).background(color))
    }
}
