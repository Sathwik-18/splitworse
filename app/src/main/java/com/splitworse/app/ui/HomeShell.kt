@file:OptIn(ExperimentalMaterial3Api::class)

package com.splitworse.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splitworse.app.app
import com.splitworse.app.ui.theme.*

private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", AppIcons.Home), ACTIVITY("Activity", AppIcons.Bell), SEARCH("Search", AppIcons.Search), YOU("You", AppIcons.Person)
}

/** Home with a floating tab bar (Home · Activity · + · Search · You) and a quick-add sheet behind the +. */
@Composable
fun HomeShell(
    onOpenGroup: (String) -> Unit,
    onNewGroup: () -> Unit,
    onJoin: () -> Unit,
    onAddExpense: (groupId: String) -> Unit,
    onOpenExpense: (groupId: String, expenseId: String) -> Unit,
    onSignedOut: () -> Unit,
    onAppearance: () -> Unit = {},
    onOpenPerson: (String) -> Unit = {},
) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    // Back on any other tab goes to Home first instead of closing the app.
    androidx.activity.compose.BackHandler(enabled = tab != Tab.HOME) { tab = Tab.HOME }
    var adding by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    // One blur source for every tab, so the floating glass tab bar can blur whatever scrolls under it.
    val shellHaze = remember { dev.chrisbanes.haze.HazeState() }

    CompositionLocalProvider(LocalHaze provides shellHaze) {
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalBottomBar provides 96.dp) {
            AnimatedContent(tab, transitionSpec = {
                // Tabs: the new one fades up a few dp while the old one fades out.
                (fadeIn(tween(220, delayMillis = 60)) + androidx.compose.animation.slideInVertically(tween(320, easing = Motion.Push)) { it / 30 }) togetherWith fadeOut(tween(120))
            }, label = "tab") { t ->
                when (t) {
                    Tab.HOME -> GroupsScreen(onOpenGroup = onOpenGroup, onNewGroup = onNewGroup, onJoin = onJoin)
                    Tab.ACTIVITY -> ActivityScreen(onBack = null, onOpenExpense = onOpenExpense, onOpenGroup = onOpenGroup)
                    Tab.SEARCH -> SearchScreen(onBack = null, onOpenExpense = onOpenExpense, onOpenGroup = onOpenGroup, onOpenPerson = onOpenPerson)
                    Tab.YOU -> AccountScreen(onBack = null, onSignedOut = onSignedOut, onAppearance = onAppearance)
                }
            }
        }
        TabBar(
            current = tab,
            onSelect = { if (it != tab) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); tab = it },
            onAdd = { haptics.performHapticFeedback(HapticFeedbackType.Confirm); adding = true },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
    }

    if (adding) QuickAddSheet(
        onDismiss = { adding = false },
        onExpense = { g -> adding = false; onAddExpense(g) },
        onNewGroup = { adding = false; onNewGroup() },
        onJoin = { adding = false; onJoin() },
    )
}

private val Slots = listOf(Tab.HOME, Tab.ACTIVITY, null, Tab.SEARCH, Tab.YOU)

/**
 * Floating liquid-glass tab bar. The selected tab sits in a glass droplet that flows to the
 * next tab: its leading edge springs ahead and its trailing edge catches up, so it stretches
 * and thins mid-way, like a drop of water sliding along the glass.
 */
@Composable
private fun TabBar(current: Tab, onSelect: (Tab) -> Unit, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    val app = LocalContext.current.app
    val state by app.repo.state.collectAsStateWithLifecycle()
    val unread = remember(state) { app.unreadCount() }
    val dark = isAppDark()
    val sel = if (dark) Accent else MaterialTheme.colorScheme.primary
    LiquidGlass(
        modifier.navigationBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp).fillMaxWidth().height(68.dp),
        radius = 34.dp, elevation = 20.dp, lensStrength = 11.dp,
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 7.dp)) {
            val w = maxWidth / Slots.size
            val idx = Slots.indexOf(current)
            val prev = remember { androidx.compose.runtime.mutableIntStateOf(idx) }
            val right = idx >= prev.intValue
            val fast = androidx.compose.animation.core.spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.72f, stiffness = 900f)
            val slow = androidx.compose.animation.core.spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.8f, stiffness = 240f)
            val l by androidx.compose.animation.core.animateDpAsState(w * idx, if (right) slow else fast, label = "dropL")
            val r by androidx.compose.animation.core.animateDpAsState(w * (idx + 1), if (right) fast else slow, label = "dropR")
            androidx.compose.runtime.SideEffect { prev.intValue = idx }
            val stretch = ((r - l - w) / w).coerceIn(0f, 1.5f)
            val drop = CircleShape
            Box(
                Modifier.offset(x = l).width(r - l).fillMaxHeight()
                    .graphicsLayer { scaleY = 1f - 0.14f * stretch }
                    .clip(drop).background(sel.copy(alpha = if (dark) 0.16f else 0.12f))
                    .glassRim(drop, strong = false),
            )
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Slots.forEach { t ->
                    if (t == null) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(52.dp).pressable(onClick = onAdd)
                                .shadow(10.dp, CircleShape, spotColor = Accent, ambientColor = Accent)
                                .clip(CircleShape).background(Accent).glassRim(CircleShape, onDark = true)
                                .semantics { role = Role.Button },
                            contentAlignment = Alignment.Center,
                        ) { Icon(AppIcons.Plus, "Add", Modifier.size(26.dp), tint = OnAccent) }
                    } else TabItem(t, current, sel, onSelect, dot = t == Tab.ACTIVITY && unread > 0)
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.TabItem(t: Tab, current: Tab, sel: Color, onSelect: (Tab) -> Unit, dot: Boolean = false) {
    val on = t == current
    val lift by animateFloatAsState(if (on) 1f else 0f, tween(220), label = "tab")
    val off = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.weight(1f).fillMaxHeight().clip(CircleShape).pressable { onSelect(t) }
            .semantics { selected = on; role = Role.Tab },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box {
            Icon(
                t.icon, null, Modifier.size(23.dp).graphicsLayer { translationY = -2f * lift; scaleX = 1f + 0.06f * lift; scaleY = 1f + 0.06f * lift },
                tint = if (on) sel else off,
            )
            if (dot) Box(Modifier.align(Alignment.TopEnd).size(8.dp).clip(CircleShape).background(Coral))
        }
        Spacer(Modifier.height(3.dp))
        Text(
            t.label, fontSize = 11.sp, style = MaterialTheme.typography.labelSmall,
            color = if (on) sel else off,
        )
    }
}

/** The + sheet: add an expense (pick a group), start a group, or join one. */
@Composable
private fun QuickAddSheet(onDismiss: () -> Unit, onExpense: (String) -> Unit, onNewGroup: () -> Unit, onJoin: () -> Unit) {
    val app = LocalContext.current.app
    val me = app.repo.me
    val groups = app.repo.state.value.groups.values.filter { !it.deleted && it.members[me]?.removed != true }
        .sortedByDescending { g -> g.expenses.values.maxOfOrNull { it.updatedAt } ?: g.createdAt }
    var pickGroup by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 28.dp)) {
            AnimatedContent(pickGroup, label = "sheet") { picking ->
                if (!picking) Column {
                    Text("Add something", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickTile("Expense", "Split a bill", "🧾", Modifier.weight(1f), highlight = true) {
                            if (groups.size == 1) onExpense(groups.first().id) else pickGroup = true
                        }
                        QuickTile("Group", "Trip, flat, plan", "👥", Modifier.weight(1f), onClick = onNewGroup)
                        QuickTile("Join", "With a code", "👋", Modifier.weight(1f), onClick = onJoin)
                    }
                } else Column {
                    Text("Which group?", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(12.dp))
                    if (groups.isEmpty()) Text(
                        "You're not in any group yet. Start one first, then add expenses to it.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    groups.forEachIndexed { i, g ->
                        Row(
                            Modifier.inGroup(i, groups.size).pressable { onExpense(g.id) }.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            EmojiBadge(g.type.emoji, 40)
                            Spacer(Modifier.width(14.dp))
                            Text(g.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Icon(AppIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (i < groups.lastIndex) Box(Modifier.fillMaxWidth().background(Panel)) { RowDivider(70.dp) }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickTile(title: String, sub: String, emoji: String, modifier: Modifier, highlight: Boolean = false, onClick: () -> Unit) {
    val bg = if (highlight) Accent else Panel
    val fg = if (highlight) OnAccent else MaterialTheme.colorScheme.onSurface
    Column(
        modifier.pressable(onClick = onClick).clip(RoundedCornerShape(24.dp)).background(bg).padding(14.dp),
    ) {
        if (highlight) Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(Deep), contentAlignment = Alignment.Center) {
            Icon(tileFor(emoji)!!.icon, null, Modifier.size(22.dp), tint = Glow)
        } else IconTile(emoji, 40)
        Spacer(Modifier.height(18.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = fg)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.7f))
    }
}
