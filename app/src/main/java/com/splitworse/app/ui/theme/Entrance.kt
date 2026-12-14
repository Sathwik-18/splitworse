package com.splitworse.app.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * False while the intro animation covers the screen; screens wait for it before their
 * content rises in, so the cards appear as the logo clears.
 */
val LocalRevealed = compositionLocalOf { true }

/** Remembered once per screen, so content only rises in when the screen first appears, not on every scroll. */
class Entrance { var startedAt = 0L }

@Composable fun rememberEntrance() = remember { Entrance() }

/**
 * Content rises 28dp and fades in, staggered by [index]. Only plays in the first ~0.9 s
 * of a screen's life (items scrolled into view later just appear).
 */
fun Modifier.riseIn(entrance: Entrance, index: Int): Modifier = composed {
    val revealed = LocalRevealed.current
    val now = System.currentTimeMillis()
    if (revealed && entrance.startedAt == 0L) entrance.startedAt = now
    val fresh = !revealed || now - entrance.startedAt < 900
    val p = remember { Animatable(if (fresh) 0f else 1f) }
    val lift = with(LocalDensity.current) { 28.dp.toPx() }
    LaunchedEffect(revealed) {
        if (!revealed || p.value == 1f) return@LaunchedEffect
        delay(index.coerceAtMost(8) * 55L)
        p.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow))
    }
    graphicsLayer {
        alpha = p.value.coerceIn(0f, 1f)
        translationY = (1f - p.value) * lift
    }
}
