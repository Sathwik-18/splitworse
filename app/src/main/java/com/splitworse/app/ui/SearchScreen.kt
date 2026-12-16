@file:OptIn(ExperimentalMaterial3Api::class)

package com.splitworse.app.ui

import com.splitworse.app.ui.theme.*
import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splitworse.app.app
import com.splitworse.app.data.AppState
import com.splitworse.app.domain.Category
import com.splitworse.app.domain.Expense
import com.splitworse.app.domain.Group
import com.splitworse.app.domain.Money
import com.splitworse.app.domain.PersonSummary
import com.splitworse.app.domain.myGroups
import com.splitworse.app.domain.people
import kotlin.math.abs

data class SearchHit(val group: Group, val expense: Expense)

/**
 * Every word must match somewhere: description, notes, category, group name,
 * the amount ("1200") or a person involved. Newest first. An empty query gives everything.
 */
fun search(state: AppState, query: String, me: String, category: Category? = null): List<SearchHit> {
    val words = query.lowercase().split(" ").filter { it.isNotBlank() }
    return myGroups(state.groups.values, me).flatMap { g ->
        g.activeExpenses.filter { e ->
            if (category != null && Category.of(e.data.category) != category) return@filter false
            val people = (e.data.payers.keys + e.shares.keys).joinToString(" ") { g.nameOf(it, me) }
            val hay = listOf(
                e.data.description, e.data.notes, Category.of(e.data.category).label, g.name, people,
                Money.plain(e.data.amount), Money.format(e.data.amount),
            ).joinToString(" ").lowercase()
            words.all { it in hay }
        }.map { SearchHit(g, it) }
    }.sortedWith(compareByDescending<SearchHit> { it.expense.data.epochDay }.thenByDescending { it.expense.createdAt })
}

private enum class SearchTab(val label: String) { PEOPLE("People"), GROUPS("Groups"), EXPENSES("Expenses") }

/**
 * Search, and the "everyone at a glance" page: People (what each friend owes you across all
 * groups, and you), Groups, and Expenses (filterable by category). The box filters all three.
 */
@Composable
fun SearchScreen(
    onBack: (() -> Unit)?,
    onOpenExpense: (String, String) -> Unit,
    onOpenGroup: (String) -> Unit = {},
    onOpenPerson: (String) -> Unit = {},
) {
    val app = LocalContext.current.app
    val state by app.repo.state.collectAsStateWithLifecycle()
    val me = app.repo.me
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf(SearchTab.PEOPLE) }
    var category by rememberSaveable { mutableStateOf<Category?>(null) }
    val q = query.trim().lowercase()

    val everyone = remember(state) { people(state.groups.values, me) }
    val shownPeople = remember(everyone, q) {
        if (q.isEmpty()) everyone else everyone.filter { p -> q in p.name.lowercase() || p.groups.any { q in it.group.name.lowercase() } }
    }
    val groups = remember(state, q) {
        myGroups(state.groups.values, me).filter { q.isEmpty() || q in it.name.lowercase() || it.members.values.any { m -> q in m.name.lowercase() } }
            .sortedByDescending { g -> g.expenses.values.maxOfOrNull { it.updatedAt } ?: g.createdAt }
    }
    val hits = remember(state, q, category) { search(state, q, me, category) }
    val focus = LocalFocusManager.current
    val bottom = LocalBottomBar.current

    GlassScaffold(topBar = { BackTopBar("Search", onBack) }) { pad ->
        Column(Modifier.padding(pad)) {
            SearchBox(query, { query = it }, Modifier.padding(horizontal = 16.dp).padding(top = 4.dp))
            TabSwitch(
                tabs = SearchTab.entries.map { it.label },
                counts = listOf(shownPeople.size, groups.size, hits.size),
                selected = tab.ordinal,
                onSelect = { tab = SearchTab.entries[it]; focus.clearFocus() },
                modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp),
            )
            AnimatedContent(tab, transitionSpec = { fadeIn(tween(200, 60)) togetherWith fadeOut(tween(100)) }, label = "searchTab") { t ->
                LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp + bottom)) {
                    when (t) {
                        SearchTab.PEOPLE -> peopleTab(this, everyone, shownPeople, q.isEmpty(), me, state, onOpenPerson)
                        SearchTab.GROUPS -> groupsTab(this, groups, me, query, onOpenGroup)
                        SearchTab.EXPENSES -> expensesTab(this, hits, query, category, { category = it }, onOpenExpense)
                    }
                }
            }
        }
    }
}

/* ---------- Tabs ---------- */

private fun peopleTab(
    scope: LazyListScope, everyone: List<PersonSummary>, shown: List<PersonSummary>, showYou: Boolean,
    me: String, state: AppState, onOpenPerson: (String) -> Unit,
) = with(scope) {
    if (showYou) item(key = "you") { YouCard(state, me, everyone) { onOpenPerson(ME_KEY) } }
    if (everyone.isEmpty()) item {
        EmptyNote("No friends yet", "Add people to a group and they'll show up here with what they owe you across every group.")
    } else if (shown.isEmpty()) item { EmptyNote("Nobody matches", "Try part of a name or a group name.") }
    else {
        item { SectionHeader(if (showYou) "Friends · across all groups" else "${shown.size} matching") }
        items(shown.size, key = { "p" + shown[it].key }) { i -> PersonRow(shown[i], i, shown.size) { onOpenPerson(shown[i].key) } }
    }
}

private fun groupsTab(scope: LazyListScope, groups: List<Group>, me: String, query: String, onOpenGroup: (String) -> Unit) = with(scope) {
    if (groups.isEmpty()) item {
        EmptyNote(if (query.isBlank()) "No groups yet" else "No groups match", if (query.isBlank()) "Start one from the + button." else "Try a group name or someone in it.")
    }
    items(groups.size, key = { "g" + groups[it].id }) { i ->
        GroupRow(groups[i], me, i == 0, i == groups.lastIndex) { onOpenGroup(groups[i].id) }
    }
}

private fun expensesTab(
    scope: LazyListScope, hits: List<SearchHit>, query: String, category: Category?, onCategory: (Category?) -> Unit,
    onOpenExpense: (String, String) -> Unit,
) = with(scope) {
    item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 10.dp)) {
            item { Chip("All", category == null) { onCategory(null) } }
            items(Category.entries) { c -> Chip(c.label, category == c, c.emoji) { onCategory(if (category == c) null else c) } }
        }
    }
    if (hits.isEmpty()) item {
        EmptyNote("Nothing here", if (query.isBlank()) "No expenses in this category yet." else "No expenses match \"$query\". Try a name, an amount or part of a description.")
    } else item {
        Text(
            "${hits.size} ${if (hits.size == 1) "expense" else "expenses"} · ${Money.format(hits.sumOf { it.expense.data.amount })}",
            Modifier.padding(start = 6.dp, bottom = 8.dp), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    items(hits.size, key = { "e" + hits[it].expense.id }) { i ->
        val h = hits[i]
        ExpenseHitRow(h, i, hits.size) { onOpenExpense(h.group.id, h.expense.id) }
    }
}

/* ---------- Pieces ---------- */

const val ME_KEY = "me"

@Composable
private fun SearchBox(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    Row(
        modifier.fillMaxWidth().height(50.dp).clip(CircleShape).background(Panel).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Search, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("People, groups, dinner, 1200…", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            BasicTextField(
                value, onChange, Modifier.fillMaxWidth(), singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            )
        }
        if (value.isNotEmpty()) Box(
            Modifier.size(30.dp).clip(CircleShape).pressable { onChange("") }.semantics { role = Role.Button },
            contentAlignment = Alignment.Center,
        ) { Icon(AppIcons.Close, "Clear", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** Segmented control with a sliding thumb. */
@Composable
fun TabSwitch(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, counts: List<Int>? = null) {
    BoxWithConstraints(modifier.fillMaxWidth().height(42.dp).clip(CircleShape).background(Panel).padding(4.dp)) {
        val w = maxWidth / tabs.size
        // Same liquid droplet as the tab bar: leading edge leads, trailing edge follows.
        val prev = remember { androidx.compose.runtime.mutableIntStateOf(selected) }
        val right = selected >= prev.intValue
        val fast = androidx.compose.animation.core.spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.72f, stiffness = 900f)
        val slow = androidx.compose.animation.core.spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.8f, stiffness = 240f)
        val l by animateDpAsState(w * selected, if (right) slow else fast, label = "thumbL")
        val r by animateDpAsState(w * (selected + 1), if (right) fast else slow, label = "thumbR")
        androidx.compose.runtime.SideEffect { prev.intValue = selected }
        val stretch = ((r - l - w) / w).coerceIn(0f, 1.5f)
        Box(
            Modifier.offset(x = l).width(r - l).fillMaxHeight().graphicsLayer { scaleY = 1f - 0.16f * stretch }
                .clip(CircleShape).background(Deep).glassRim(CircleShape, onDark = true),
        )
        Row(Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { i, label ->
                val on = i == selected
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape).pressable { onSelect(i) }
                        .semantics { this.selected = on; role = Role.Tab },
                    contentAlignment = Alignment.Center,
                ) {
                    val c = counts?.getOrNull(i)
                    Text(
                        if (c != null) "$label  $c" else label, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                        color = if (on) Glow else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun Chip(label: String, on: Boolean, emoji: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape).pressable(onClick = onClick).background(if (on) Deep else Panel)
            .height(36.dp).padding(start = if (emoji != null) 6.dp else 14.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (emoji != null) { IconTile(emoji, 26); Spacer(Modifier.width(6.dp)) }
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Glow else MaterialTheme.colorScheme.onSurface)
    }
}

/** Your own totals across every group, as the first card on the People tab. */
@Composable
private fun YouCard(state: AppState, me: String, everyone: List<PersonSummary>, onClick: () -> Unit) {
    val groups = remember(state) { myGroups(state.groups.values, me) }
    val net = remember(state) { groups.sumOf { it.nets()[me] ?: 0L } }
    val myShare = remember(state) { groups.sumOf { g -> g.activeExpenses.sumOf { it.shares[me] ?: 0L } } }
    val owedToMe = everyone.sumOf { maxOf(it.net, 0L) }
    val iOwe = everyone.sumOf { maxOf(-it.net, 0L) }
    HeroCard(Modifier.fillMaxWidth().pressable(onClick = onClick).padding(bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(state.groups.values.firstNotNullOfOrNull { it.members[me]?.name } ?: "You", 40, me = true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("You, overall", style = MaterialTheme.typography.titleMedium)
                Text("${groups.size} ${if (groups.size == 1) "group" else "groups"} · your share ${Money.format(myShare)}", style = MaterialTheme.typography.bodySmall, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.65f))
            }
            Icon(AppIcons.ChevronRight, null, tint = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.6f))
        }
        Spacer(Modifier.height(14.dp))
        Text(
            when { net > 0 -> "+" + Money.format(net); net < 0 -> "−" + Money.format(-net); else -> "All square" },
            style = MaterialTheme.typography.headlineMedium, color = when { net > 0 -> Glow; net < 0 -> Coral; else -> androidx.compose.ui.graphics.Color.White },
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniStat("Owed to you", Money.format(owedToMe), Glow, Modifier.weight(1f))
            MiniStat("You owe", Money.format(iOwe), Coral, Modifier.weight(1f))
        }
    }
}

@Composable
fun MiniStat(label: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    Column(modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.08f)).padding(horizontal = 12.dp, vertical = 9.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.65f))
        Text(value, style = MaterialTheme.typography.titleSmall, color = color, maxLines = 1)
    }
}

@Composable
private fun PersonRow(p: PersonSummary, i: Int, count: Int, onClick: () -> Unit) {
    Column(Modifier.inGroup(i, count).pressable(onClick = onClick)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(p.name, 42)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val gs = p.groups.size
                Text(
                    (if (gs == 1) p.groups.first().group.name else "$gs groups") + if (!p.onApp) " · not on app" else "",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                )
            }
            NetLabel(p.net, they = true)
            Icon(AppIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (i < count - 1) HorizontalDivider(Modifier.padding(start = 70.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** "owes you ₹x" / "you owe ₹x" / "settled up", right-aligned. */
@Composable
fun NetLabel(net: Long, they: Boolean) {
    val color = amountColor(net)
    Column(horizontalAlignment = Alignment.End) {
        if (net != 0L) {
            Text(if (net > 0) (if (they) "owes you" else "you're owed") else "you owe", color = color, style = MaterialTheme.typography.labelSmall)
            Text(Money.format(abs(net)), color = color, fontWeight = FontWeight.SemiBold)
        } else Text("settled up", color = color, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun ExpenseHitRow(h: SearchHit, i: Int, count: Int, onClick: () -> Unit) {
    Column(Modifier.inGroup(i, count).pressable(onClick = onClick)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge(Category.of(h.expense.data.category).emoji, 40)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(h.expense.data.description, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${h.group.name} · ${dayLabel(h.expense.data.epochDay)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Text(Money.format(h.expense.data.amount), style = MaterialTheme.typography.bodyLarge)
        }
        if (i < count - 1) HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
fun EmptyNote(title: String, body: String) {
    GlassCard(Modifier.fillMaxWidth().padding(top = 8.dp), padding = PaddingValues(24.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
