package com.splitworse.app.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Call [burst] to throw confetti over the whole app (e.g. when someone is all settled up). */
class Celebrator {
    var shots by mutableIntStateOf(0)
        private set
    fun burst() { shots++ }
}

val LocalCelebrate = staticCompositionLocalOf { Celebrator() }

private class Piece(val angle: Float, val speed: Float, val spin: Float, val color: Color, val w: Float, val h: Float, val drift: Float)

/** Full-screen overlay; draws nothing until a burst. ~1.8 s, physics: launch up, gravity down, spin, fade. */
@Composable
fun ConfettiOverlay(celebrator: Celebrator) {
    val progress = remember { Animatable(1f) }
    val accent = Accent
    val glow = Glow
    val pieces = remember(celebrator.shots) {
        val colors = listOf(accent, glow, Violet, Coral, Color(0xFF4ADE9B), Color(0xFFFFD166), Color(0xFF9BF6FF))
        List(90) {
            Piece(
                angle = Random.nextFloat() * 140f + 200f, // fan upwards
                speed = Random.nextFloat() * 0.9f + 0.6f,
                spin = Random.nextFloat() * 720f - 360f,
                color = colors[it % colors.size],
                w = Random.nextFloat() * 10f + 10f, h = Random.nextFloat() * 8f + 6f,
                drift = Random.nextFloat() * 0.3f - 0.15f,
            )
        }
    }
    LaunchedEffect(celebrator.shots) {
        if (celebrator.shots == 0) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(1800, easing = LinearEasing))
    }
    val t = progress.value
    if (t >= 1f) return
    Canvas(Modifier.fillMaxSize()) {
        val origin = Offset(size.width / 2, size.height * 0.62f)
        val scale = size.height * 0.9f
        val alpha = if (t > 0.75f) (1f - t) / 0.25f else 1f
        for (p in pieces) {
            val rad = Math.toRadians(p.angle.toDouble())
            val x = origin.x + (cos(rad).toFloat() * p.speed + p.drift) * t * scale * 0.6f
            val y = origin.y + sin(rad).toFloat() * p.speed * t * scale + 1.4f * t * t * scale
            rotate(p.spin * t, Offset(x, y)) {
                drawRect(p.color.copy(alpha = alpha), Offset(x - p.w / 2, y - p.h / 2), Size(p.w, p.h))
            }
        }
    }
}
