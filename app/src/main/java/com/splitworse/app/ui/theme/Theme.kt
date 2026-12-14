package com.splitworse.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splitworse.app.R

/*
 * Splitworse identity (see DESIGN.md). Colours come from the theme the user picks in
 * You → Appearance ([Palettes]); Lime on ink, in dark mode, is the default.
 *   Accent   — main buttons, the + button, selected pills. Text on it uses [OnAccent].
 *   Deep     — the hero card, tab bar and intro background.
 *   Glow     — positive numbers and active tabs on the Deep surfaces.
 *   primary  — interactive text (links, Save, values) in MaterialTheme.colorScheme.
 * Paper-like neutral canvas. No decorative gradients in the UI.
 */
val Ink = Color(0xFF111114)
val Violet = Color(0xFF6C47FF)
private val VioletDark = Color(0xFFA38FFF)
val Coral = Color(0xFFFF6B5E)

/** One colour theme. The logo colours also draw the matching launcher icon (see AppIconChoice). */
data class Palette(
    val id: String,
    val label: String,
    val accent: Color,
    val onAccent: Color,
    val deep: Color,
    val deepDark: Color,
    val glow: Color,
    val primaryLight: Color,
    val primaryDark: Color,
    val logoTop: Color,
    val logoBottom: Color,
    /** The offset "print" layer under the mark, like a risograph sticker. */
    val logoShadow: Color,
)

/*
 * Flat, solid colours only. No glows, no cyan-on-navy, no purple gradients: those read as
 * generated. Lime + ink is the house look and the default.
 */
object Palettes {
    val Lime = Palette("lime", "Lime", Color(0xFFD4FF3F), Ink, Ink, Color(0xFF1E1E24),
        Color(0xFFD4FF3F), Violet, VioletDark, Color(0xFFD4FF3F), Color(0xFFF4F3EE), Violet)
    val Ocean = Palette("ocean", "Ocean", Color(0xFF3D6BFF), Color.White, Color(0xFF13254A), Color(0xFF16284A),
        Color(0xFFA8C2FF), Color(0xFF2F5BE0), Color(0xFF8FB0FF), Color(0xFFF4F3EE), Color(0xFF5B8CFF), Color(0xFF0A1630))
    val Sunset = Palette("sunset", "Sunset", Color(0xFFFF6B5E), Ink, Color(0xFF2A1512), Color(0xFF2A1714),
        Color(0xFFFFC2A8), Color(0xFFC2410C), Color(0xFFFF9A8B), Color(0xFFFF6B5E), Color(0xFFFFF1E6), Color(0xFF7A2A22))
    val Mint = Palette("mint", "Mint", Color(0xFF34D399), Ink, Color(0xFF0E2E25), Color(0xFF0F2C24),
        Color(0xFF8EF0C6), Color(0xFF047857), Color(0xFF4ADE9B), Color(0xFF6EE7B7), Color(0xFFF4F3EE), Color(0xFF05170F))
    val Rose = Palette("rose", "Rose", Color(0xFFDB2777), Color.White, Color(0xFF2A0F1E), Color(0xFF2B1222),
        Color(0xFFF9A8D4), Color(0xFFBE185D), Color(0xFFF472B6), Color(0xFFF9A8D4), Color(0xFFF4F3EE), Color(0xFF12040C))
    val all = listOf(Lime, Ocean, Sunset, Mint, Rose)
    fun of(id: String?) = all.find { it.id == id } ?: Lime
}

enum class DarkMode(val label: String) { DARK("Dark"), LIGHT("Light"), SYSTEM("Auto") }

/** The user's appearance choices, saved on the phone and readable from any composable. */
object Appearance {
    private var prefs: android.content.SharedPreferences? = null
    var palette by mutableStateOf(Palettes.Lime); private set
    var mode by mutableStateOf(DarkMode.DARK); private set
    /** Whether the long intro has played once on this phone. */
    var introSeen by mutableStateOf(false); private set

    fun load(context: android.content.Context) {
        if (prefs != null) return
        val p = context.getSharedPreferences("appearance", android.content.Context.MODE_PRIVATE)
        prefs = p
        palette = Palettes.of(p.getString("palette", null))
        mode = DarkMode.entries.find { it.name == p.getString("mode", null) } ?: DarkMode.DARK
        introSeen = p.getBoolean("introSeen", false)
    }

    fun choosePalette(v: Palette) { palette = v; prefs?.edit()?.putString("palette", v.id)?.apply() }
    fun chooseMode(v: DarkMode) { mode = v; prefs?.edit()?.putString("mode", v.name)?.apply() }
    fun markIntroSeen() { introSeen = true; prefs?.edit()?.putBoolean("introSeen", true)?.apply() }
    fun replayIntro() { introSeen = false; prefs?.edit()?.putBoolean("introSeen", false)?.apply() }
}

val LocalDark = staticCompositionLocalOf { false }

/** Dark mode as the user chose it (Auto follows the phone). Use this, not isSystemInDarkTheme(). */
@Composable fun isAppDark(): Boolean = LocalDark.current

val Accent: Color @Composable get() = Appearance.palette.accent
val OnAccent: Color @Composable get() = Appearance.palette.onAccent
val Deep: Color @Composable get() = Appearance.palette.let { if (isAppDark()) it.deepDark else it.deep }
val Glow: Color @Composable get() = Appearance.palette.glow

/** Old name for [Accent], kept so older call sites read naturally. */
val Lime: Color @Composable get() = Accent

// Kept for older call sites.
val Indigo: Color @Composable get() = MaterialTheme.colorScheme.primary

/** Money colours. Green = you get money back, red = you owe. ≥4.5:1 on panels. */
val OwedGreen: Color @Composable get() = if (isAppDark()) Color(0xFF4ADE9B) else Color(0xFF0B8A55)
val OweRed: Color @Composable get() = if (isAppDark()) Color(0xFFFF7A70) else Color(0xFFD7263D)

val Canvas: Color @Composable get() = if (isAppDark()) Color(0xFF0A0A0C) else Color(0xFFF4F3EE)
val Panel: Color @Composable get() = if (isAppDark()) Color(0xFF18181C) else Color.White
val GlassTint: Color @Composable get() = if (isAppDark()) Color(0xB30A0A0C) else Color(0xBFF4F3EE)

val DmSans = FontFamily(
    Font(R.font.dm_sans_regular, FontWeight.Normal),
    Font(R.font.dm_sans_medium, FontWeight.Medium),
    Font(R.font.dm_sans_semibold, FontWeight.SemiBold),
    Font(R.font.dm_sans_bold, FontWeight.Bold),
    Font(R.font.dm_sans_extrabold, FontWeight.ExtraBold),
    Font(R.font.dm_sans_black, FontWeight.Black),
)

private val LightColors = lightColorScheme(
    primary = Violet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE8FF),
    onPrimaryContainer = Color(0xFF22126B),
    secondary = Ink,
    secondaryContainer = Color(0xFFEDE8FF),
    onSecondaryContainer = Color(0xFF22126B),
    tertiary = Color(0xFFD4FF3F),
    onTertiary = Ink,
    tertiaryContainer = Color(0xFFF1FFC7),
    onTertiaryContainer = Ink,
    background = Color(0xFFF4F3EE),
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    onSurfaceVariant = Color(0xFF66666E),
    surfaceVariant = Color(0xFFEDEDE8),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color.White,
    outline = Color(0xFFD0D0CA),
    outlineVariant = Color(0xFFEAEAE4),
    error = Color(0xFFD7263D),
    errorContainer = Color(0xFFFFEBEC),
    onErrorContainer = Color(0xFF5C0A14),
    inverseSurface = Ink,
    inverseOnSurface = Color.White,
    inversePrimary = Color(0xFFD4FF3F),
)

private val DarkColors = darkColorScheme(
    primary = VioletDark,
    onPrimary = Color(0xFF1A0E52),
    primaryContainer = Color(0xFF2D2266),
    onPrimaryContainer = Color(0xFFEDE8FF),
    secondary = Color.White,
    secondaryContainer = Color(0xFF2D2266),
    onSecondaryContainer = Color(0xFFEDE8FF),
    tertiary = Color(0xFFD4FF3F),
    onTertiary = Ink,
    tertiaryContainer = Color(0xFF2B3310),
    onTertiaryContainer = Color(0xFFD4FF3F),
    background = Color(0xFF0A0A0C),
    onBackground = Color(0xFFF5F5F2),
    surface = Color(0xFF18181C),
    onSurface = Color(0xFFF5F5F2),
    onSurfaceVariant = Color(0xFF9C9CA6),
    surfaceVariant = Color(0xFF26262C),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFF18181C),
    surfaceContainerLow = Color(0xFF18181C),
    surfaceContainer = Color(0xFF222227),
    surfaceContainerHigh = Color(0xFF222227),
    surfaceContainerHighest = Color(0xFF18181C),
    outline = Color(0xFF3A3A42),
    outlineVariant = Color(0xFF2A2A30),
    error = Color(0xFFFF7A70),
    errorContainer = Color(0xFF3D1416),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFF5F5F2),
    inverseOnSurface = Ink,
    inversePrimary = Violet,
)

// DM Sans everywhere: heavy, tightly tracked display sizes; relaxed body.
private val Base = Typography()
private fun TextStyle.dm(w: FontWeight, size: Int, line: Int, track: Double = 0.0) =
    copy(fontFamily = DmSans, fontWeight = w, fontSize = size.sp, lineHeight = line.sp, letterSpacing = track.sp)

private val AppTypography = Typography(
    displayLarge = Base.displayLarge.dm(FontWeight.Black, 52, 56, -2.0),
    displayMedium = Base.displayMedium.dm(FontWeight.Black, 44, 48, -1.6),
    displaySmall = Base.displaySmall.dm(FontWeight.ExtraBold, 38, 42, -1.4),
    headlineLarge = Base.headlineLarge.dm(FontWeight.ExtraBold, 34, 40, -1.2),
    headlineMedium = Base.headlineMedium.dm(FontWeight.ExtraBold, 28, 34, -0.9),
    headlineSmall = Base.headlineSmall.dm(FontWeight.Bold, 24, 30, -0.7),
    titleLarge = Base.titleLarge.dm(FontWeight.Bold, 20, 26, -0.4),
    titleMedium = Base.titleMedium.dm(FontWeight.Bold, 17, 22, -0.2),
    titleSmall = Base.titleSmall.dm(FontWeight.SemiBold, 15, 20),
    bodyLarge = Base.bodyLarge.dm(FontWeight.Normal, 17, 23, -0.1),
    bodyMedium = Base.bodyMedium.dm(FontWeight.Normal, 15, 21),
    bodySmall = Base.bodySmall.dm(FontWeight.Normal, 13, 18),
    labelLarge = Base.labelLarge.dm(FontWeight.Bold, 15, 20),
    labelMedium = Base.labelMedium.dm(FontWeight.SemiBold, 13, 18, 0.2),
    labelSmall = Base.labelSmall.dm(FontWeight.SemiBold, 12, 16, 0.2),
)

// Chunky, friendly corners: fields 14 · chips 14 · cards 24 · sheets 28 · dialogs 32.
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

object Motion {
    val Push = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
    const val PUSH_MS = 420
    const val FADE_MS = 180
}

private fun Color.tint(on: Color, a: Float) = copy(alpha = a).compositeOver(on)

private fun lightFor(p: Palette) = LightColors.copy(
    primary = p.primaryLight,
    primaryContainer = p.primaryLight.tint(Color.White, 0.12f),
    onPrimaryContainer = p.deep,
    secondaryContainer = p.primaryLight.tint(Color.White, 0.12f),
    onSecondaryContainer = p.deep,
    tertiary = p.accent, onTertiary = p.onAccent,
    inverseSurface = p.deep, inversePrimary = p.glow,
)

private fun darkFor(p: Palette) = DarkColors.copy(
    primary = p.primaryDark,
    onPrimary = p.deep,
    primaryContainer = p.primaryDark.tint(Color(0xFF18181C), 0.22f),
    onPrimaryContainer = Color.White,
    secondaryContainer = p.primaryDark.tint(Color(0xFF18181C), 0.22f),
    onSecondaryContainer = Color.White,
    tertiary = p.accent, onTertiary = p.onAccent,
    tertiaryContainer = p.accent.tint(Color(0xFF18181C), 0.2f), onTertiaryContainer = p.accent,
    inversePrimary = p.primaryLight,
)

@Composable
fun SplitworseTheme(content: @Composable () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    remember { Appearance.load(context) }
    val dark = when (Appearance.mode) {
        DarkMode.SYSTEM -> isSystemInDarkTheme()
        DarkMode.LIGHT -> false
        DarkMode.DARK -> true
    }
    val palette = Appearance.palette
    // Status / navigation bar icons follow the app's own light/dark choice.
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) SideEffect {
        (view.context as? android.app.Activity)?.window?.let { w ->
            androidx.core.view.WindowCompat.getInsetsController(w, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(
            colorScheme = if (dark) darkFor(palette) else lightFor(palette),
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
