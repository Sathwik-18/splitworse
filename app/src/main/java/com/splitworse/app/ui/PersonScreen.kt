package com.splitworse.app.ui

import com.splitworse.app.ui.theme.*

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splitworse.app.app
import com.splitworse.app.domain.Category
import com.splitworse.app.domain.HistoryItem
import com.splitworse.app.domain.Money
import com.splitworse.app.domain.history
import com.splitworse.app.domain.myGroups
import com.splitworse.app.domain.people

/**
 * One person across every group you share: what they owe you overall, group by group,
 * and your history together. With [key] = [ME_KEY] it's the same page for yourself.
 */
@Composable
fun PersonScreen(key: String, onBack: () -> Unit, onOpenExpense: (String, String) -> Unit, onOpenGroup: (String) -> Unit) {
    val app = LocalContext.current.app
    val state by app.repo.state.collectAsStateWithLifecycle()
    val me = app.repo.me
    val isMe = key == ME_KEY
    val groups = remember(state) { myGroups(state.groups.values, me) }
    val person = remember(state, key) { if (isMe) null else people(state.groups.values, me).find { it.key == key } }
    val ids: Map<String, String> = remember(state, key, person) {
        if (isMe) groups.associate { it.id to me } else person?.groups?.associate { it.group.id to it.memberId } ?: emptyMap()
    }
    val items = remember(state, ids) { history(state.groups.values, me, ids) }
    val name = if (isMe) "You" else person?.name ?: "Someone"

    // Totals: for you, across all groups; for a friend, their side of what you share.
    val net = if (isMe) groups.sumOf { it.nets()[me] ?: 0L } else person?.net ?: 0L
    val paid = items.filterIsInstance<HistoryItem.Exp>().sumOf { it.expense.data.payers[ids[it.group.id]] ?: 0L }
    val share = items.filterIsInstance<HistoryItem.Exp>().sumOf { it.expense.shares[ids[it.group.id]] ?: 0L }

    GlassScaffold(topBar = { BackTopBar(name, onBack) }) { pad ->
        val entrance = rememberEntrance()
        LazyColumn(contentPadding = pad.inset(16.dp, 4.dp, 16.dp, 40.dp)) {
            item {
                HeroCard(Modifier.riseIn(entrance, 0).fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(if (isMe) (groups.firstNotNullOfOrNull { it.members[me]?.name } ?: "You") else name, 52, me = isMe)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (isMe) "You, overall" else name, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val n = ids.size
                            Text(
                                (if (isMe) "in $n ${if (n == 1) "group" else "groups"}" else "$n shared ${if (n == 1) "group" else "groups"}") +
                                    if (person != null && !person.onApp) " · not on app yet" else "",
                                style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.65f),
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(
                        when { net > 0 -> "+" + Money.format(net); net < 0 -> "−" + Money.format(-net); else -> "All square" },
                        style = MaterialTheme.typography.displaySmall,
                        color = when { net > 0 -> Glow; net < 0 -> Coral; else -> Color.White },
                    )
                    Text(
                        when {
                            isMe && net > 0 -> "you're owed overall"
                            isMe && net < 0 -> "you owe overall"
                            net > 0 -> "$name owes you, across all groups"
                            net < 0 -> "you owe $name, across all groups"
                            else -> "Nothing open between you."
                        },
                        style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.72f),
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniStat(if (isMe) "You paid" else "$name paid", Money.format(paid), Color.White, Modifier.weight(1f))
                        MiniStat(if (isMe) "Your share" else "$name's share", Money.format(share), Color.White, Modifier.weight(1f))
                    }
                    if (!isMe) Text(
                        "Counting only expenses you were both part of.",
                        style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.55f), modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }

            // Group by group
            val rows = if (isMe) groups.map { it to (it.nets()[me] ?: 0L) }.sortedByDescending { kotlin.math.abs(it.second) }
            else person?.groups?.map { it.group to it.net } ?: emptyList()
            if (rows.isNotEmpty()) item { SectionHeader("By group", Modifier.riseIn(entrance, 1)) }
            rows.forEachIndexed { i, (g, n) ->
                item(key = "g" + g.id) {
                    Column(Modifier.riseIn(entrance, 2 + i).inGroup(i, rows.size).pressable { onOpenGroup(g.id) }) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            EmojiBadge(g.type.emoji, 40)
                            Spacer(Modifier.width(14.dp))
                            Text(g.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            NetLabel(n, they = !isMe)
                            Icon(AppIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (i < rows.lastIndex) HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }

            // History, by month
            if (items.isEmpty()) item { EmptyNote("No history yet", if (isMe) "Expenses you're part of will show up here." else "Expenses you share with $name will show up here.") }
            val months = items.groupBy { monthLabel(it.epochDay) }
            for ((month, list) in months) {
                item(key = "m$month") { SectionHeader(month) }
                list.forEachIndexed { i, h ->
                    item(key = when (h) { is HistoryItem.Exp -> "e" + h.expense.id; is HistoryItem.Pay -> "p" + h.payment.id }) {
                        HistoryRow(h, ids[h.group.id] ?: me, me, isMe, i, list.size) {
                            if (h is HistoryItem.Exp) onOpenExpense(h.group.id, h.expense.id) else onOpenGroup(h.group.id)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(h: HistoryItem, them: String, me: String, isMe: Boolean, i: Int, count: Int, onClick: () -> Unit) {
    val g = h.group
    Column(Modifier.inGroup(i, count).pressable(onClick = onClick)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            when (h) {
                is HistoryItem.Exp -> EmojiBadge(Category.of(h.expense.data.category).emoji, 40)
                is HistoryItem.Pay -> EmojiBadge("💸", 40)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                val title = when (h) {
                    is HistoryItem.Exp -> h.expense.data.description
                    is HistoryItem.Pay -> "${g.nameOf(h.payment.from, me)} paid ${g.nameIn(h.payment.to, me)}"
                }
                Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${g.name} · ${dayLabel(h.epochDay)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End) {
                when (h) {
                    is HistoryItem.Exp -> {
                        // For you: how it moved your balance. For a friend: their share of it.
                        if (isMe) {
                            val d = h.expense.effectOn(me)
                            Text(if (d > 0) "you lent" else if (d < 0) "you borrowed" else "your share", style = MaterialTheme.typography.labelSmall, color = amountColor(d))
                            Text(Money.format(if (d == 0L) h.expense.shares[me] ?: 0L else kotlin.math.abs(d)), color = amountColor(d), fontWeight = FontWeight.SemiBold)
                        } else {
                            Text("their share", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Money.format(h.expense.shares[them] ?: 0L), fontWeight = FontWeight.SemiBold)
                        }
                    }
                    is HistoryItem.Pay -> Text(Money.format(h.payment.amount), fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (i < count - 1) HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}
