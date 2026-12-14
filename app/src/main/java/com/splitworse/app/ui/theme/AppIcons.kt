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
    private fun icon(name: String, vararg paths: String, stroke: Float = 1.75f): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (d in paths) b.addPath(
            PathParser().parsePathString(d).toNodes(),
            fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = stroke,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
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
    val Edit = icon("edit", "M4 20h4L19 9l-4-4L4 16Z", "M13.5 6.5l4 4")
    val Trash = icon("trash", "M4 7h16", "M9 7V4.5h6V7", "M6.5 7l1 13h9l1-13", "M10 11v5", "M14 11v5")
    val Restore = icon("restore", "M9 14L4 9l5-5", "M4 9h10a6 6 0 0 1 0 12h-3")
    val Send = icon("send", "M4 12l16-8-6 16-3-7Z", "M11 13l9-9")
    val Copy = icon("copy", "M9 9h11v11H9Z", "M5 15H4V4h11v1")
    val Share = icon("share", "M12 3v12", "M8 7l4-4 4 4", "M6 11H5v10h14V11h-1")
    val Scan = icon("scan", "M4 8V4h4", "M16 4h4v4", "M20 16v4h-4", "M8 20H4v-4", "M7 12h10")
    val Archive = icon("archive", "M3 5h18v4H3Z", "M5 9v10h14V9", "M10 13h4")
    val Logout = icon("logout", "M15 4h3a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-3", "M10 8l-4 4 4 4", "M6 12h10")
    val Calendar = icon("calendar", "M4 6h16v14H4Z", "M4 10h16", "M8 3v4", "M16 3v4")

    // Concepts
    val Person = icon("person", "M12 12a4 4 0 1 0 0-8a4 4 0 1 0 0 8Z", "M4 21a8 8 0 0 1 16 0")
    val People = icon(
        "people", "M9 11a3.5 3.5 0 1 0 0-7a3.5 3.5 0 1 0 0 7Z", "M2.5 20a6.5 6.5 0 0 1 13 0",
        "M16 4.3a3.5 3.5 0 0 1 0 6.4", "M18 14.5a6.5 6.5 0 0 1 3.5 5.5",
    )
    val AddPerson = icon(
        "add-person", "M9 11a3.5 3.5 0 1 0 0-7a3.5 3.5 0 1 0 0 7Z", "M2.5 20a6.5 6.5 0 0 1 13 0", "M19 8v6", "M16 11h6",
    )
    val SettleUp = icon("settle", "M12 21a9 9 0 1 0 0-18a9 9 0 1 0 0 18Z", "M8.5 12l2.5 2.5 4.5-5")
    val Scales = icon("scales", "M12 4v16", "M8 20h8", "M5 8h14", "M5 8l-3 6a3 3 0 0 0 6 0Z", "M19 8l-3 6a3 3 0 0 0 6 0Z")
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
    val Home = icon("home", "M4 11l8-7 8 7", "M6 9.5V20h12V9.5", "M10 20v-5h4v5")
    val Heart = icon("heart", "M12 20s-7.5-4.5-7.5-10a4.25 4.25 0 0 1 7.5-2.7a4.25 4.25 0 0 1 7.5 2.7C19.5 15.5 12 20 12 20Z")
    val Food = icon("food", "M7 3v18", "M4.5 3v5a2.5 2.5 0 0 0 5 0V3", "M17 21V3c-2.5 1.5-3.5 4-3.5 7v3H17")
    val Cart = icon("cart", "M3 4h2.5l2 11h10l2-8H6.5", "M9 20h.01", "M17 20h.01", stroke = 2f)
    val Car = icon("car", "M4 17v-4.5L6.5 7h11l2.5 5.5V17Z", "M4 12.5h16", "M7.5 17v2", "M16.5 17v2", "M7.5 14.8h.01", "M16.5 14.8h.01")
    val Fuel = icon("fuel", "M5 20V5a1 1 0 0 1 1-1h7a1 1 0 0 1 1 1v15", "M3.5 20h12", "M5 10h9", "M14 9l3 3v5a1.5 1.5 0 0 0 3 0V8l-3-3")
    val Train = icon("train", "M6 4h12v11a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2Z", "M6 10h12", "M9 13.5h.01", "M15 13.5h.01", "M8 21l2-4", "M16 21l-2-4")
    val Bed = icon("bed", "M3 19V6", "M3 15h18v4", "M21 15v-3a3 3 0 0 0-3-3h-7v6", "M7 13.5a1.75 1.75 0 1 0 0-3.5a1.75 1.75 0 1 0 0 3.5Z")
    val Ticket = icon("ticket", "M4 7h16v3a2 2 0 0 0 0 4v3H4v-3a2 2 0 0 0 0-4Z", "M14 7v2", "M14 11v2", "M14 15v2")
    val Bag = icon("bag", "M5 8h14l-1 12H6Z", "M9 8V6a3 3 0 0 1 6 0v2")
    val Bulb = icon("bulb", "M9 18h6", "M10 21h4", "M8.5 14.5a6 6 0 1 1 7 0c-.8.6-1.5 1.4-1.5 2.5h-4c0-1.1-.7-1.9-1.5-2.5Z")
    val Health = icon("health", "M9 4h6v5h5v6h-5v5H9v-5H4V9h5Z")
    val Briefcase = icon("briefcase", "M4 8h16v11H4Z", "M9 8V5h6v3", "M4 13h16")
    val Transfer = icon("transfer", "M4 8h14", "M14 4l4 4-4 4", "M20 16H6", "M10 12l-4 4 4 4")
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
    "✈️" to Tile(AppIcons.Plane, Blue),
    "🏠" to Tile(AppIcons.Home, Orange),
    "💑" to Tile(AppIcons.Heart, PinkTile),
    "👥" to Tile(AppIcons.People, IndigoTile),
    "🤝" to Tile(AppIcons.People, Green),
    "💼" to Tile(AppIcons.Briefcase, Brown),
    "🧾" to Tile(AppIcons.Receipt, GrayTile),
    "🍽️" to Tile(AppIcons.Food, Orange),
    "🛒" to Tile(AppIcons.Cart, Green),
    "🚕" to Tile(AppIcons.Car, Amber),
    "⛽" to Tile(AppIcons.Fuel, Red),
    "🚆" to Tile(AppIcons.Train, TealTile),
    "🏨" to Tile(AppIcons.Bed, Purple),
    "🎉" to Tile(AppIcons.Ticket, PinkTile),
    "🛍️" to Tile(AppIcons.Bag, Color(0xFFD63384)),
    "💡" to Tile(AppIcons.Bulb, Amber),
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

/** Coloured rounded tile with a white glyph. Unknown emoji fall back to the emoji itself. */
@Composable
fun IconTile(emoji: String, size: Int = 40) {
    // Pastel tile + saturated glyph (lighter glyph on a deeper tint in dark mode).
    val t = tileFor(emoji)
    val c = t?.color ?: GrayTile
    val dark = isAppDark()
    val shape = RoundedCornerShape((size * 0.32f).dp)
    Box(
        Modifier.size(size.dp).clip(shape).background(c.copy(alpha = if (dark) 0.26f else 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        if (t != null) Icon(t.icon, null, Modifier.size((size * 0.54f).dp), tint = if (dark) lerp(c, Color.White, 0.35f) else lerp(c, Color.Black, 0.12f))
        else Text(emoji, fontSize = (size / 2).sp)
    }
}

