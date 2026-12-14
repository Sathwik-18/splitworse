package com.splitworse.app.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The Splitworse mark: two arrows that loop into an S. The top one heads right, the bottom
 * one heads left: money going out, money coming back. Same geometry as the launcher icon
 * (res/drawable/ic_launcher_foreground*.xml, 108-unit grid, art centred on 54,54).
 * Each ribbon starts at the centre, so drawing it from 0 → 1 "grows" the arrow outwards.
 */
object LogoArt {
    /** Top ribbon starts a little past the centre so it crosses over the bottom one (the interlock). */
    const val TOP = "M61,54 L54,54 A11,11 0 0,1 54,32 L68,32"
    const val TOP_HEAD = "M67,22.5 L80.5,32 L67,41.5 Z"
    const val BOTTOM = "M54,54 A11,11 0 0,1 54,76 L40,76"
    const val BOTTOM_HEAD = "M41,66.5 L27.5,76 L41,85.5 Z"
    const val STROKE = 9f
    /** The art spans about 53 units; this is the square it's framed in when drawn as a tile. */
    const val FRAME = 70f
}

private fun parse(d: String): Path = PathParser().parsePathString(d).toPath()

private fun trimmed(src: Path, t: Float): Path {
    if (t >= 1f) return src
    val m = PathMeasure().apply { setPath(src, false) }
    return Path().also { m.getSegment(0f, m.length * t.coerceIn(0f, 1f), it, true) }
}

/**
 * Draws the mark. [draw] 0→1 grows both arrows from the centre; the heads pop in at the end.
 * With [tile] it sits on a rounded Deep square like the launcher icon.
 */
@Composable
fun AppLogo(
    size: Dp = 88.dp,
    modifier: Modifier = Modifier,
    palette: Palette = Appearance.palette,
    tile: Boolean = true,
    draw: Float = 1f,
    /** Background colour behind the mark, used to cut the crossing. */
    cut: Color? = if (tile) palette.deep else null,
) {
    val paths = remember { listOf(LogoArt.TOP, LogoArt.TOP_HEAD, LogoArt.BOTTOM, LogoArt.BOTTOM_HEAD).map(::parse) }
    val deep = palette.deep
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension
        if (tile) drawRoundRect(deep, cornerRadius = CornerRadius(s * 0.28f))
        val k = s / LogoArt.FRAME
        translate(s / 2 - 54f * k, s / 2 - 54f * k) {
            scale(k, k, Offset.Zero) { drawMark(paths, palette, draw, outline = cut) }
        }
    }
}

/** In 108-grid units. Flat colours plus an offset print layer. [outline] cuts the crossing. */
fun DrawScope.drawMark(paths: List<Path>, p: Palette, t: Float, outline: Color?) {
    val (top, topHead, bottom, bottomHead) = paths
    val ribbon = Stroke(LogoArt.STROKE, cap = StrokeCap.Butt)
    val headIn = ((t - 0.82f) / 0.18f).coerceIn(0f, 1f)
    val topNow = trimmed(top, t)
    val bottomNow = trimmed(bottom, t)

    // The print layer lands a beat after the ink, like a second colour pass.
    val shadowIn = ((t - 0.6f) / 0.4f).coerceIn(0f, 1f)
    if (shadowIn > 0f) translate(3.2f * shadowIn, 3.2f * shadowIn) {
        drawPath(bottomNow, p.logoShadow, style = ribbon)
        drawPath(topNow, p.logoShadow, style = ribbon)
        if (headIn > 0f) {
            scale(headIn, headIn, Offset(41f, 76f)) { drawPath(bottomHead, p.logoShadow) }
            scale(headIn, headIn, Offset(67f, 32f)) { drawPath(topHead, p.logoShadow) }
        }
    }
    drawPath(bottomNow, p.logoBottom, style = ribbon)
    if (headIn > 0f) scale(headIn, headIn, Offset(41f, 76f)) { drawPath(bottomHead, p.logoBottom) }
    if (outline != null) drawPath(topNow, outline, style = Stroke(LogoArt.STROKE + 3.5f, cap = StrokeCap.Butt))
    drawPath(topNow, p.logoTop, style = ribbon)
    if (headIn > 0f) scale(headIn, headIn, Offset(67f, 32f)) { drawPath(topHead, p.logoTop) }
}
