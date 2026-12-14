package com.splitworse.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splitworse.app.ui.theme.AppLogo
import com.splitworse.app.ui.theme.Appearance
import kotlinx.coroutines.launch

/**
 * The opening animation, drawn over the app on a cold start. The system splash is plain
 * navy (no icon), so this continues it without a jump.
 *
 * Full version (first launch, ~1.9 s):
 *   0.00 two dots appear and sweep arcs in opposite directions
 *   0.25 the two arrows grow out from the centre and lock into the S, heads pop in
 *   0.60 a ripple rings out from the mark
 *   0.62 "Splitworse" and the tagline rise in
 *   0.85 everything fades and the app's cards rise from below (see riseIn)
 * Short version (every later launch, ~0.8 s): the S draws itself, then fades away.
 * A tap anywhere skips it.
 */
@Composable
fun IntroOverlay(full: Boolean, onDone: () -> Unit) {
    val palette = Appearance.palette
    val t = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    val total = if (full) 1900 else 820
    LaunchedEffect(Unit) {
        t.animateTo(1f, tween(total, easing = LinearEasing))
        fade.animateTo(0f, tween(260))
        onDone()
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun ph(a: Float, b: Float) = ((t.value - a) / (b - a)).coerceIn(0f, 1f)
    fun ease(x: Float) = 1f - (1f - x) * (1f - x) * (1f - x) // ease-out cubic

    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = fade.value }
            .background(palette.deep)
            .clickable(remember { MutableInteractionSource() }, indication = null) {
                scope.launch { t.snapTo(1f); fade.animateTo(0f, tween(200)); onDone() }
            }
            .semantics { contentDescription = "Splitworse" },
        contentAlignment = Alignment.Center,
    ) {
        val draw = if (full) ease(ph(0.22f, 0.58f)) else ease(ph(0f, 0.75f))
        val exit = if (full) ph(0.86f, 1f) else ph(0.8f, 1f)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                // Sweeping arcs and ripple rings behind the mark.
                Canvas(Modifier.size(260.dp)) {
                    val c = center
                    val r = size.minDimension * 0.30f
                    if (full) {
                        val sweep = ease(ph(0f, 0.34f))
                        val gone = 1f - ph(0.3f, 0.48f)
                        if (gone > 0f) {
                            val stroke = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
                            rotate(sweep * 160f, c) {
                                drawArc(palette.logoTop.copy(alpha = gone), 200f, 70f * sweep + 5f, false,
                                    Offset(c.x - r, c.y - r), androidx.compose.ui.geometry.Size(r * 2, r * 2), style = stroke)
                                drawArc(palette.logoBottom.copy(alpha = gone), 20f, 70f * sweep + 5f, false,
                                    Offset(c.x - r, c.y - r), androidx.compose.ui.geometry.Size(r * 2, r * 2), style = stroke)
                            }
                        }
                        for (k in 0..1) {
                            val q = ph(0.56f + k * 0.08f, 0.86f + k * 0.08f)
                            if (q in 0.001f..0.999f) drawCircle(
                                palette.logoTop.copy(alpha = (1f - q) * 0.45f), r * (0.9f + q * 0.9f), c,
                                style = Stroke((2.5f * (1f - q) + 0.5f).dp.toPx()),
                            )
                        }
                    }
                }
                val pop = if (full) 1f + 0.06f * kotlin.math.sin(Math.PI * ph(0.5f, 0.7f)).toFloat() else 1f
                AppLogo(
                    150.dp, palette = palette, tile = false, draw = draw, cut = palette.deep,
                    modifier = Modifier.graphicsLayer { scaleX = pop * (1f + exit * 0.12f); scaleY = scaleX; alpha = 1f - exit },
                )
            }
            if (full) {
                val w = ease(ph(0.6f, 0.82f))
                Column(
                    Modifier.graphicsLayer { alpha = w * (1f - exit); translationY = (1f - w) * 40f },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(8.dp))
                    Text("Splitworse", color = Color.White, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black)
                    Text(
                        "Split bills. Not friendships.", color = Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.bodyLarge, letterSpacing = 0.2.sp,
                    )
                }
            }
        }
    }
}
