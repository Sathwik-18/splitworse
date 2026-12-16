package com.splitworse.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Splitworse's own icon set: 24×24 grid, 1.75 stroke, round caps and joins.
 * Drawn for this app so every icon shares one weight and style.
 */
object AppIcons {
    /** Paths of every icon by name, so tiles can redraw them in two real colours. */
    internal val glyphs = HashMap<String, Pair<List<String>, List<String>>>()

    private fun icon(name: String, vararg paths: String, stroke: Float = 1.75f): ImageVector = duo(name, paths.toList(), emptyList(), stroke)

    /**
     * Two-tone icon: [main] strokes at full strength, [accent] strokes (the little split arrows
     * that are the app's signature) at 55% so they read as a second tone under any tint.
     */
    private fun duo(name: String, main: List<String>, accent: List<String>, stroke: Float = 1.75f): ImageVector {
        glyphs[name] = main to accent
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        fun add(d: String, alpha: Float) = b.addPath(
            PathParser().parsePathString(d).toNodes(),
            fill = null, stroke = SolidColor(Color.Black), strokeAlpha = alpha, strokeLineWidth = stroke,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
        main.forEach { add(it, 1f) }
        accent.forEach { add(it, 0.55f) }
        return b.build()
    }

    // Navigation & actions
    val Back = icon("back", "M15 5l-7 7 7 7")
    val ChevronRight = icon("chev-r", "M9.5 6l6 6-6 6")
    val ChevronDown = icon("chev-d", "M6 9.5l6 6 6-6")
    val ChevronUp = icon("chev-u", "M6 14.5l6-6 6 6")
    val Plus = icon("plus", "M12 5v14", "M5 12h14", stroke = 2.2f)
    val Close = icon("close", "M6 6l12 12", "M18 6L6 18")
    val Check = icon("check", "M5 12.5l4.5 4.5L19 7.5", stroke = 2f)
    val More = icon("more", "M5.5 12h.01", "M12 12h.01", "M18.5 12h.01", stroke = 3f)
    val Search = icon("search", "M18 11a7 7 0 1 1-14 0a7 7 0 1 1 14 0Z", "M20.5 20.5l-4.5-4.5")
    val Bell = icon("bell", "M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 1.5h-15Z", "M10 21h4")
    val Sliders = icon("sliders", "M4 7h9", "M17 7h3", "M15 5v4", "M4 17h3", "M11 17h9", "M9 15v4")
    val Edit = duo("edit", listOf("M4 20h4L19 9l-4-4L4 16Z"), listOf("M13.5 6.5l4 4"))
    val Trash = icon("trash", "M4 7h16", "M9 7V4.5h6V7", "M6.5 7l1 13h9l1-13", "M10 11v5", "M14 11v5")
    val Restore = duo("restore", listOf("M4 9h10a6 6 0 0 1 0 12h-3"), listOf("M9 14L4 9l5-5"))
    val Send = icon("send", "M4 12l16-8-6 16-3-7Z", "M11 13l9-9")
    val Copy = icon("copy", "M9 9h11v11H9Z", "M5 15H4V4h11v1")
    val Share = icon("share", "M12 3v12", "M8 7l4-4 4 4", "M6 11H5v10h14V11h-1")
    val Scan = icon("scan", "M4 8V4h4", "M16 4h4v4", "M20 16v4h-4", "M8 20H4v-4", "M7 12h10")
    val Archive = icon("archive", "M3 5h18v4H3Z", "M5 9v10h14V9", "M10 13h4")
    val Logout = icon("logout", "M15 4h3a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-3", "M10 8l-4 4 4 4", "M6 12h10")
    val Calendar = icon("calendar", "M4 6h16v14H4Z", "M4 10h16", "M8 3v4", "M16 3v4")

    // Concepts
    val Person = icon("person", "M12 12a4 4 0 1 0 0-8a4 4 0 1 0 0 8Z", "M4 21a8 8 0 0 1 16 0")
    val People = duo("people", listOf("M9 11a3.5 3.5 0 1 0 0-7a3.5 3.5 0 1 0 0 7Z", "M2.5 20a6.5 6.5 0 0 1 13 0"), listOf("M16 4.3a3.5 3.5 0 0 1 0 6.4", "M18 14.5a6.5 6.5 0 0 1 3.5 5.5"))
    val AddPerson = duo(
        "add-person",
        listOf("M10 11a3.5 3.5 0 1 0 0-7a3.5 3.5 0 1 0 0 7Z", "M3 20a7 7 0 0 1 11.5-5.4"),
        listOf("M19 4v6", "M16 7h6", "M15 20.5c2.2-.4 3.8-1.8 4.5-4", "M17.8 15.6l1.8.8.7-1.9"),
    )
    val SettleUp = duo(
        "settle",
        listOf("M9 7.5h6", "M9 10.5h6", "M9 7.5h1.5a3 3 0 0 1 0 6H9l4.5 4"),
        listOf("M19.5 9.5a8 8 0 0 0-13.8-3", "M5.2 3v3.8H9", "M4.5 14.5a8 8 0 0 0 13.8 3", "M18.8 21v-3.8H15"),
    )
    val Scales = duo(
        "balance",
        listOf("M3.5 15.5L20.5 12.5", "M12 14l-3 6h6Z"),
        listOf("M4.5 8h4", "M6.5 6v4", "M15.5 6.5h4"),
    )
    val Chart = icon("chart", "M5 20v-7", "M12 20V5", "M19 20v-10")
    val Lock = icon("lock", "M5 11h14v10H5Z", "M8 11V7a4 4 0 0 1 8 0v4")
    val Sync = icon(
        "sync", "M20 11a8 8 0 0 0-14.5-4.5L4 8", "M4 4v4h4", "M4 13a8 8 0 0 0 14.5 4.5L20 16", "M20 20v-4h-4",
    )
    val Wallet = icon("wallet", "M4 7a2 2 0 0 1 2-2h12v4", "M4 7v11a2 2 0 0 0 2 2h14V9H6a2 2 0 0 1-2-2Z", "M16 14.5h.01", stroke = 1.75f)
    val Warning = icon("warning", "M12 4L2.5 20h19Z", "M12 10v4", "M12 17h.01")
    val Info = icon("info", "M12 21a9 9 0 1 0 0-18a9 9 0 1 0 0 18Z", "M12 11v5", "M12 8h.01")
    val Battery = icon("battery", "M3 8h15v8H3Z", "M21 11v2", "M6 11v2", "M9 11v2")
    val Comment = icon("comment", "M5 5h14a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H10l-4 3v-3H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1Z")
    val Receipt = icon("receipt", "M6 3h12v18l-3-2-3 2-3-2-3 2Z", "M9 8h6", "M9 12h6")

    // Category / group glyphs (drawn white on a coloured tile)
    val Plane = icon("plane", "M21 12c0-1-1-1.5-2-1.5h-4.5L10 4H8l2.5 6.5H6L4.5 8.5H3l1 3.5-1 3.5h1.5L6 13.5h4.5L8 20h2l4.5-6.5H19c1 0 2-.5 2-1.5Z")
    val Home = icon("home", "M3.5 11.5L12 4l8.5 7.5", "M5.5 10v10h13V10", "M10 20v-5.5h4V20", "M15.5 6.3V4h2.2v4.2")
    val Heart = icon("heart", "M12 20s-7.5-4.5-7.5-10a4.25 4.25 0 0 1 7.5-2.7a4.25 4.25 0 0 1 7.5 2.7C19.5 15.5 12 20 12 20Z")
    val Food = icon("food", "M7 3v18", "M4.5 3v5a2.5 2.5 0 0 0 5 0V3", "M17 21V3c-2.5 1.5-3.5 4-3.5 7v3H17")
    val Cart = icon("cart", "M3 4h2.5l2 11h10l2-8H6.5", "M9 20h.01", "M17 20h.01", stroke = 2f)
    val Car = icon("car", "M4 17v-4.5L6.5 7h11l2.5 5.5V17Z", "M4 12.5h16", "M7.5 17v2", "M16.5 17v2", "M7.5 14.8h.01", "M16.5 14.8h.01")
    val Fuel = duo("fuel", listOf("M5 20V5a1 1 0 0 1 1-1h7a1 1 0 0 1 1 1v15", "M3.5 20h12", "M5 10h9"), listOf("M14 9l3 3v5a1.5 1.5 0 0 0 3 0V8l-3-3"))
    val Train = duo("train", listOf("M6 4h12v11a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2Z", "M6 10h12", "M9 13.5h.01", "M15 13.5h.01"), listOf("M8 21l2-4", "M16 21l-2-4"))
    val Bed = duo("bed", listOf("M3 19V6", "M3 15h18v4", "M21 15v-3a3 3 0 0 0-3-3h-7v6"), listOf("M7 13.5a1.75 1.75 0 1 0 0-3.5a1.75 1.75 0 1 0 0 3.5Z"))
    val Ticket = duo("ticket", listOf("M4 7h16v3a2 2 0 0 0 0 4v3H4v-3a2 2 0 0 0 0-4Z"), listOf("M14 7v2", "M14 11v2", "M14 15v2"))
    val Bag = duo("bag", listOf("M5 8h14l-1 12H6Z"), listOf("M9 8V6a3 3 0 0 1 6 0v2"))
    val Bulb = duo("bulb", listOf("M9 18h6", "M8.5 14.5a6 6 0 1 1 7 0c-.8.6-1.5 1.4-1.5 2.5h-4c0-1.1-.7-1.9-1.5-2.5Z"), listOf("M10 21h4"))
    val Health = icon("health", "M9 4h6v5h5v6h-5v5H9v-5H4V9h5Z")
    val Briefcase = duo("briefcase", listOf("M4 8h16v11H4Z", "M9 8V5h6v3"), listOf("M4 13h16"))
    val Transfer = duo("transfer", listOf("M4 8h14", "M14 4l4 4-4 4"), listOf("M20 16H6", "M10 12l-4 4 4 4"))

    // Sheet set: line art, each with a little split-arrow accent.
    val AddExpense = duo(
        "add-expense",
        listOf("M19.5 13a8 8 0 1 1-8.5-8", "M11.5 9v8", "M7.5 13h8"),
        listOf("M15 9l6-6", "M16.5 3H21v4.5"),
    )
    val Duffel = duo(
        "trip",
        listOf("M5 9h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2Z", "M9 9V6.5A1.5 1.5 0 0 1 10.5 5h3A1.5 1.5 0 0 1 15 6.5V9", "M8 9v11", "M16 9v11"),
        listOf("M1.8 15c3.5 2.3 9.5 2.2 14.7-1.4", "M14 12.6l2.6 1-.9 2.6"),
    )
    val Friends = duo(
        "friends",
        listOf("M7 13a2.5 2.5 0 1 0 0-5a2.5 2.5 0 1 0 0 5Z", "M17 13a2.5 2.5 0 1 0 0-5a2.5 2.5 0 1 0 0 5Z", "M2.5 19.5a4.5 4.5 0 0 1 9 0", "M12.5 19.5a4.5 4.5 0 0 1 9 0"),
        listOf("M8 4.8a7.5 7.5 0 0 1 8.2-.4", "M14.6 2.6l1.8 1.8-1.9 1.6", "M15.5 22a7 7 0 0 1-7-.1"),
    )
    val Dining = duo(
        "dining",
        listOf("M5.5 3v4.5a2.5 2.5 0 0 0 5 0V3", "M8 3v18", "M18 21V3c-2.2 1.4-3.3 4-3.3 7v3.5H18"),
        listOf("M2.5 17.5c4.3 2.3 12.5 1.6 19-3.2", "M18.6 13.4l2.9.9-.8 2.9"),
    )
    val Cheers = duo(
        "cheers",
        listOf("M3.5 7.5l5.2-1.4 .3 3.8a2.8 2.8 0 0 1-5.2 1.4Z", "M6.8 12.6l1.8 6.6", "M6.4 20l4.4-1.2", "M20.5 7.5l-5.2-1.4-.3 3.8a2.8 2.8 0 0 0 5.2 1.4Z", "M17.2 12.6l-1.8 6.6", "M17.6 20l-4.4-1.2"),
        listOf("M12 2v2.4", "M9.4 3l.9 1.6", "M14.6 3l-.9 1.6"),
    )
    val Taxi = duo(
        "taxi",
        listOf("M3.5 15.5V12L5.8 7.5h12.4L20.5 12v3.5Z", "M3.5 12h17", "M10 7.5V5.5h4v2", "M9 16a1.5 1.5 0 1 1-3 0a1.5 1.5 0 1 1 3 0Z", "M18 16a1.5 1.5 0 1 1-3 0a1.5 1.5 0 1 1 3 0Z"),
        listOf("M4 20.5h15", "M16.8 18.5l2.2 2-2.2 2"),
    )
    val ShopBag = duo(
        "shop-bag",
        listOf("M5 8h14l-1 12.5H6Z", "M9 8V6a3 3 0 0 1 6 0v2"),
        listOf("M2.5 16.5c4.3 2.1 10.5 1.4 15.5-2.3", "M15.3 13.3l2.8.8-.7 2.8"),
    )
    val Bill = duo(
        "bill",
        listOf("M5 3h10l4 4v14l-2.3-1.5L14.3 21 12 19.5 9.7 21l-2.4-1.5L5 21Z", "M15 3v4h4", "M8.5 12.5h7", "M8.5 15.5h5"),
        listOf("M8.5 7h2.8", "M8.5 9h2.8"),
    )
}

/** A glyph on a coloured rounded tile, like iOS Settings icons. */
data class Tile(val icon: ImageVector, val color: Color)

private val Blue = Color(0xFF0A84FF)
private val Orange = Color(0xFFE07B00)
private val PinkTile = Color(0xFFFF2D55)
private val GrayTile = Color(0xFF7C7C82)
private val Green = Color(0xFF248A3D)
private val Amber = Color(0xFFB07400)
private val Red = Color(0xFFFF3B30)
private val TealTile = Color(0xFF1A8FA3)
private val Purple = Color(0xFFAF52DE)
private val IndigoTile = Color(0xFF5856D6)
private val Brown = Color(0xFFA2845E)

/** The app's group types, categories and activity kinds are stored as emoji; this maps them to drawn tiles. */
private val Tiles = mapOf(
    "✈️" to Tile(AppIcons.Duffel, Blue),
    "🏠" to Tile(AppIcons.Home, Orange),
    "💑" to Tile(AppIcons.Heart, PinkTile),
    "👥" to Tile(AppIcons.People, IndigoTile),
    "🤝" to Tile(AppIcons.Friends, Green),
    "💼" to Tile(AppIcons.Briefcase, Brown),
    "🧾" to Tile(AppIcons.AddExpense, GrayTile),
    "🍽️" to Tile(AppIcons.Dining, Orange),
    "🛒" to Tile(AppIcons.ShopBag, Green),
    "🚕" to Tile(AppIcons.Taxi, Amber),
    "⛽" to Tile(AppIcons.Fuel, Red),
    "🚆" to Tile(AppIcons.Train, TealTile),
    "🏨" to Tile(AppIcons.Bed, Purple),
    "🎉" to Tile(AppIcons.Cheers, PinkTile),
    "🛍️" to Tile(AppIcons.Bag, Color(0xFFD63384)),
    "💡" to Tile(AppIcons.Bill, Amber),
    "💊" to Tile(AppIcons.Health, Red),
    "💸" to Tile(AppIcons.Transfer, Green),
    "✏️" to Tile(AppIcons.Edit, Blue),
    "🗑️" to Tile(AppIcons.Trash, GrayTile),
    "↩️" to Tile(AppIcons.Restore, TealTile),
    "💬" to Tile(AppIcons.Comment, IndigoTile),
    "🙂" to Tile(AppIcons.Person, IndigoTile),
    "👤" to Tile(AppIcons.Person, Brown),
    "👋" to Tile(AppIcons.AddPerson, IndigoTile),
)

fun tileFor(emoji: String): Tile? = Tiles[emoji]

/** Builds an icon with its body in [ink] and its split-arrow accents in [accent]. */
private fun twoTone(icon: ImageVector, ink: Color, accent: Color): ImageVector {
    val (main, acc) = AppIcons.glyphs[icon.name] ?: return icon
    val b = ImageVector.Builder(icon.name + "-2", 24.dp, 24.dp, 24f, 24f)
    fun add(d: String, c: Color) = b.addPath(
        PathParser().parsePathString(d).toNodes(), fill = null, stroke = SolidColor(c), strokeLineWidth = 1.75f,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    )
    main.forEach { add(it, ink) }
    acc.forEach { add(it, accent) }
    return b.build()
}

/**
 * Category / group icon. No rainbow: every tile is the same quiet neutral, the drawing is ink,
 * and only the little split arrow takes the theme accent — the one place colour is spent.
 * Unknown emoji fall back to the emoji itself.
 */
@Composable
fun IconTile(emoji: String, size: Int = 40) {
    val t = tileFor(emoji)
    val dark = isAppDark()
    val shape = RoundedCornerShape((size * 0.32f).dp)
    val bg = if (dark) Color(0xFF26262B) else Color(0xFFEAE8E1)
    val ink = if (dark) Color(0xFFE9E8E3) else Ink
    val accent = if (dark) Accent else androidx.compose.material3.MaterialTheme.colorScheme.primary
    Box(Modifier.size(size.dp).clip(shape).background(bg), contentAlignment = Alignment.Center) {
        if (t != null) {
            val v = remember(t.icon, ink, accent) { twoTone(t.icon, ink, accent) }
            androidx.compose.foundation.Image(v, null, Modifier.size((size * 0.56f).dp))
        } else Text(emoji, fontSize = (size / 2).sp)
    }
}
