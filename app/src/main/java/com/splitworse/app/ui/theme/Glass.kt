package com.splitworse.app.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/* ---------- Press feedback: everything tappable sinks slightly under your finger ---------- */

/** Clickable + a quick spring "press-in" (scale 0.97). */
@Composable
fun Modifier.pressable(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.97f else 1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "press",
    )
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), enabled = enabled, onClick = onClick)
}

/* ---------- Glass chrome: real backdrop blur, only on floating bars ---------- */

/** Modifier for floating chrome: blurs whatever scrolls underneath (Android 12+; tinted fallback below). */
@Composable
fun Modifier.glassChrome(state: HazeState): Modifier {
    val tint = GlassTint
    val bg = Canvas
    return this.hazeEffect(state) {
        backgroundColor = bg
        tints = listOf(HazeTint(tint))
        blurRadius = 28.dp
        noiseFactor = 0f
        // No hard bottom edge: the glass fades out, so content seems to slide under liquid.
        mask = androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Black, 0.72f to Color.Black, 1f to Color.Transparent)
    }
}

/**
 * Screen frame. Content scrolls *under* a blurred glass top bar.
 * The PaddingValues passed to [content] keep the first and last items clear of the bars.
 */
@Composable
fun GlassScaffold(
    topBar: (@Composable () -> Unit)? = null,
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val haze = LocalHaze.current ?: remember { HazeState() }
    val density = LocalDensity.current
    var barHeight by remember { mutableStateOf(0.dp) }
    // Default text/icon colour for everything on the screen (Material's Scaffold used to do this).
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground, LocalHaze provides haze) {
    Box(Modifier.fillMaxSize().background(Canvas)) {
        Box(Modifier.fillMaxSize().imePadding().hazeSource(haze)) {
            content(PaddingValues(top = barHeight + 8.dp))
        }
        if (topBar == null) Box(Modifier.fillMaxWidth().background(Canvas).statusBarsPadding()
            .onSizeChanged { barHeight = with(density) { it.height.toDp() } })
        else Column(
            Modifier.fillMaxWidth().glassChrome(haze)
                .onSizeChanged { barHeight = with(density) { it.height.toDp() } - 14.dp }
                .statusBarsPadding(),
        ) {
            topBar()
            Spacer(Modifier.height(14.dp)) // the bar's glass melts away over these last 14dp
        }
        Box(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().imePadding().padding(20.dp)) { floatingActionButton() }
    }
    }
}

/* ---------- Panels: opaque, grouped content ---------- */

private val PanelShape = RoundedCornerShape(24.dp)

/** Opaque rounded panel (the old name is kept so screens didn't need rewriting). */
@Composable
fun Modifier.glass(shape: Shape = PanelShape, tint: Color? = null): Modifier =
    this.clip(shape).background(tint ?: Panel)

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = PanelShape,
    tint: Color? = null,
    padding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier)
            .glass(shape, tint).padding(padding),
        content = content,
    )
}

/** iOS inset-grouped rows: only the first row has top corners, only the last has bottom corners. */
fun groupedShape(first: Boolean, last: Boolean, r: Dp = 24.dp) = RoundedCornerShape(
    topStart = if (first) r else 0.dp, topEnd = if (first) r else 0.dp,
    bottomStart = if (last) r else 0.dp, bottomEnd = if (last) r else 0.dp,
)

@Composable
fun Modifier.inGroup(index: Int, count: Int): Modifier =
    this.fillMaxWidth().glass(groupedShape(index == 0, index == count - 1))

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 18.dp, top = 26.dp, bottom = 8.dp),
    )
}

@Composable
fun GlassSection(title: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth()) {
        title?.let { SectionHeader(it) }
        GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp), content = content)
    }
}

@Composable
fun RowDivider(start: Dp = 16.dp) =
    HorizontalDivider(Modifier.padding(start = start), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

/* ---------- Buttons ---------- */

/** Primary action: the lime pill with ink text. One per screen. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val bg = if (enabled) Accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val fg = if (enabled) OnAccent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    Row(
        modifier
            .pressable(enabled, onClick)
            .height(56.dp)
            .then(if (enabled) Modifier.shadow(12.dp, CircleShape, spotColor = Accent, ambientColor = Accent) else Modifier)
            .clip(CircleShape)
            .background(bg)
            .then(if (enabled) Modifier.glassRim(CircleShape, onDark = true) else Modifier)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides fg) {
            leading?.invoke()
            icon?.let { Icon(it, null, Modifier.size(22.dp)); Spacer(Modifier.width(8.dp)) }
            Text(text, color = fg, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Secondary action: a white (graphite in dark) pill. */
@Composable
fun GlassPill(text: String, icon: ImageVector?, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit = {}) {
    val fg = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier.pressable(enabled, onClick)
            .clip(CircleShape)
            .background(Panel)
            .heightIn(min = 46.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        icon?.let { Icon(it, null, Modifier.size(19.dp), tint = if (enabled) MaterialTheme.colorScheme.primary else fg); Spacer(Modifier.width(7.dp)) }
        Text(text, color = fg, style = MaterialTheme.typography.labelLarge)
        content()
    }
}

/** Round button for bars: 44dp visual inside a 48dp touch target. */
@Composable
fun GlassIconButton(icon: ImageVector, description: String, onClick: () -> Unit, badge: (@Composable () -> Unit)? = null) {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        LiquidGlass(
            Modifier.size(42.dp).pressable(onClick = onClick), radius = 21.dp, elevation = 6.dp, lensStrength = 5.dp,
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, description, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.onSurface)
        }
        badge?.let { Box(Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp)) { it() } }
    }
}

/* ---------- Feedback ---------- */

/**
 * App-wide snackbar: confirms every change ("Expense added") and offers Undo for
 * deletes instead of an "are you sure?" dialog. Lives above navigation so it survives going back.
 */
class Toaster(private val host: SnackbarHostState, private val scope: CoroutineScope) {
    fun show(message: String, onUndo: (() -> Unit)? = null) {
        scope.launch {
            host.currentSnackbarData?.dismiss()
            val r = host.showSnackbar(
                message, actionLabel = if (onUndo != null) "Undo" else null, withDismissAction = onUndo == null,
                duration = if (onUndo != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (r == SnackbarResult.ActionPerformed) onUndo?.invoke()
        }
    }
}

val LocalToaster = staticCompositionLocalOf<Toaster> { error("No Toaster") }

/** Extra bottom padding screens add when the floating tab bar is showing. */
val LocalBottomBar = staticCompositionLocalOf { 0.dp }

/** The signature dark card (balances). Ink in light mode, raised graphite in dark mode. */
@Composable
fun HeroCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val bg = Deep
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        val shape = RoundedCornerShape(28.dp)
        Column(modifier.clip(shape).background(bg).glassRim(shape, onDark = true).padding(22.dp), content = content)
    }
}

/** Initials on a soft colour picked from the name, so each friend keeps the same colour everywhere. */
@Composable
fun Avatar(name: String, size: Int = 40, me: Boolean = false) {
    val palette = listOf(
        Color(0xFFFFD6A5), Color(0xFFCAFFBF), Color(0xFF9BF6FF), Color(0xFFBDB2FF),
        Color(0xFFFFC6FF), Color(0xFFFDFFB6), Color(0xFFA0C4FF), Color(0xFFFFADAD),
    )
    val bg = if (me) Accent else palette[name.trim().lowercase().fold(17) { h, c -> h * 131 + c.code * 7 }.let { (it xor (it ushr 7)) and 0x7fffffff } % palette.size]
    val initials = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
        .joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
    Box(Modifier.size(size.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Text(
            initials, color = if (me) OnAccent else Ink, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            fontSize = (size * 0.38f).toInt().let { androidx.compose.ui.unit.TextUnit(it.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp) },
        )
    }
}
