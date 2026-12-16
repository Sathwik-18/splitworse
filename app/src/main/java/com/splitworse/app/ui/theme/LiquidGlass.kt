package com.splitworse.app.ui.theme

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/*
 * Liquid glass, the material for things that float *above* content (tab bar, bar buttons,
 * the Add-expense button, segmented thumbs). Content panels stay opaque so text stays readable.
 *
 * Four layers, back to front:
 *  1. backdrop blur of whatever scrolls underneath (Haze; Android 12+, tinted fallback below)
 *  2. lens: near the rim the blurred backdrop bends inward with a hint of colour split (AGSL, Android 13+)
 *  3. sheen: a soft light falling on the top half
 *  4. specular rim: a bright hairline where light catches the edge, top-left strongest
 */

/** The blur source for the current screen; glass surfaces read it to blur what's under them. */
val LocalHaze = staticCompositionLocalOf<HazeState?> { null }

private const val LENS = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float band;
uniform float strength;

float sdf(float2 p) {
    float2 c = size * 0.5;
    float2 q = abs(p - c) - (c - radius);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

half4 main(float2 p) {
    float d = sdf(p);
    float t = clamp(1.0 + d / band, 0.0, 1.0);
    if (t <= 0.0) return content.eval(p);
    float e = 1.0;
    float2 n = normalize(float2(sdf(p + float2(e, 0)) - sdf(p - float2(e, 0)),
                                sdf(p + float2(0, e)) - sdf(p - float2(0, e))) + 1e-4);
    float2 off = -n * strength * t * t;
    half4 g = content.eval(p + off);
    half r = content.eval(p + off * 1.18).r;
    half b = content.eval(p + off * 0.82).b;
    return half4(r, g.g, b, g.a);
}
"""

/** Bends the layer's own pixels near a rounded-rect rim like thick glass. No-op below Android 13. */
fun Modifier.lens(radius: Dp, band: Dp = 14.dp, strength: Dp = 9.dp): Modifier =
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) this
    else this.graphicsLayer {
        if (size.minDimension <= 0f) return@graphicsLayer
        val shader = RuntimeShader(LENS)
        val r = radius.toPx().coerceAtMost(size.minDimension / 2f)
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("radius", r)
        shader.setFloatUniform("band", band.toPx().coerceAtMost(size.minDimension / 2f))
        shader.setFloatUniform("strength", strength.toPx())
        renderEffect = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }

/** Sheen + specular rim, drawn over a surface of the given [shape]. */
@Composable
fun Modifier.glassRim(shape: Shape, strong: Boolean = true, onDark: Boolean = isAppDark()): Modifier {
    val dark = onDark
    return this.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val sheen = Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (dark) 0.10f else 0.38f),
            0.5f to Color.White.copy(alpha = 0f),
        )
        val rim = Brush.linearGradient(
            0f to Color.White.copy(alpha = if (dark) 0.42f else 0.95f),
            0.35f to Color.White.copy(alpha = if (dark) 0.06f else 0.25f),
            0.7f to Color.White.copy(alpha = if (dark) 0.04f else 0.15f),
            1f to Color.White.copy(alpha = if (dark) 0.22f else 0.6f),
            start = Offset.Zero, end = Offset(size.width, size.height),
        )
        val w = 1.1.dp.toPx()
        onDrawWithContent {
            drawContent()
            if (strong) drawOutline(outline, sheen)
            // Light-mode edge needs a faint dark line too, or the white rim vanishes on a light backdrop.
            if (!dark) drawOutline(outline, Color.Black.copy(alpha = 0.07f), style = Stroke(w * 1.4f))
            drawOutline(outline, rim, style = Stroke(w * 2f)) // half is clipped away → w on screen
        }
    }
}

/** Glass tint for floating chrome: thin enough to see colour through, thick enough for 4.5:1 text. */
val ChromeTint: Color @Composable get() = if (isAppDark()) Color(0x8C16161A) else Color(0x99FBFAF7)

/**
 * A liquid-glass surface. [radius] is the corner radius (use a big number for a capsule).
 * [tint] overrides the default clear tint, e.g. the accent for a primary glass button.
 */
@Composable
fun LiquidGlass(
    modifier: Modifier = Modifier,
    radius: Dp = 28.dp,
    tint: Color? = null,
    elevation: Dp = 14.dp,
    lensStrength: Dp = 9.dp,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = LocalHaze.current
    val shape = remember(radius) { androidx.compose.foundation.shape.RoundedCornerShape(radius) }
    val fill = tint ?: ChromeTint
    val under = Canvas
    val dark = isAppDark()
    Box(
        modifier
            .then(if (elevation > 0.dp) Modifier.shadow(
                elevation, shape,
                ambientColor = Color.Black.copy(alpha = if (dark) 0.6f else 0.18f),
                spotColor = Color.Black.copy(alpha = if (dark) 0.7f else 0.22f),
            ) else Modifier)
            .clip(shape),
        contentAlignment = contentAlignment,
    ) {
        Box(
            Modifier.matchParentSize()
                .lens(radius, band = (radius * 0.75f).coerceAtMost(18.dp), strength = lensStrength)
                .then(
                    if (state != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.hazeEffect(state) {
                        backgroundColor = under
                        tints = listOf(HazeTint(fill))
                        blurRadius = 22.dp
                        noiseFactor = 0f
                    } else Modifier.background(under).background(fill.copy(alpha = (fill.alpha + 0.35f).coerceAtMost(1f)))
                ),
        )
        Box(Modifier.matchParentSize().glassRim(shape))
        content()
    }
}
