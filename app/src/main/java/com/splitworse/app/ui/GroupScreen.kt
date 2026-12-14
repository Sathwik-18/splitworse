@file:OptIn(ExperimentalMaterial3Api::class)

package com.splitworse.app.ui

import com.splitworse.app.ui.theme.*

import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splitworse.app.app
import com.splitworse.app.data.shareCsv
import com.splitworse.app.domain.Category
import com.splitworse.app.domain.Expense
import com.splitworse.app.domain.Group
import com.splitworse.app.domain.Money
import com.splitworse.app.domain.Payment
import com.splitworse.app.ui.theme.OweRed
import com.splitworse.app.ui.theme.OwedGreen
import com.splitworse.app.ui.theme.GlassCard
import com.splitworse.app.ui.theme.GlassIconButton
import com.splitworse.app.ui.theme.GlassPill
import com.splitworse.app.ui.theme.glass
import com.splitworse.app.ui.theme.LocalToaster
import androidx.compose.foundation.layout.size
import com.splitworse.app.ui.theme.groupedShape
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp

private sealed interface Entry {
    val epochDay: Long
    val createdAt: Long
    val key: String

    data class Exp(val e: Expense) : Entry {
        override val epochDay get() = e.data.epochDay
        override val createdAt get() = e.createdAt
        override val key get() = "e" + e.id
    }

    data class Pay(val p: Payment) : Entry {
        override val epochDay get() = p.epochDay
        override val createdAt get() = p.createdAt
        override val key get() = "p" + p.id
    }
}

@Composable
fun GroupScreen(
    groupId: String,
    onBack: () -> Unit,
    onAddExpense: () -> Unit,
    onOpenExpense: (String) -> Unit,
    onSettleUp: () -> Unit,
    onBalances: () -> Unit,
    onSettings: () -> Unit,
    onInvite: () -> Unit,
    onCharts: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.app
    val state by app.repo.state.collectAsStateWithLifecycle()
    val me = app.repo.me
    val group = state.groups[groupId] ?: run { LaunchedEffect(Unit) { onBack() }; return }

    var showDeleted by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var openPayment by remember { mutableStateOf<Payment?>(null) }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val collapsed by remember { androidx.compose.runtime.derivedStateOf { list.firstVisibleItemIndex > (if (group.deleted) 1 else 0) } }
    val toaster = LocalToaster.current

    val entries: List<Entry> = (
        group.expenses.values.filter { showDeleted || !it.deleted }.map { Entry.Exp(it) } +
            group.payments.values.filter { showDeleted || !it.deleted }.map { Entry.Pay(it) }
        ).sortedWith(compareByDescending<Entry> { it.epochDay }.thenByDescending { it.createdAt })

    val net = group.nets()[me] ?: 0L
    val myTransfers = group.suggestedTransfers().filter { it.from == me || it.to == me }
    val totalSpent = group.activeExpenses.sumOf { it.data.amount }
    val myShare = group.activeExpenses.sumOf { it.shares[me] ?: 0L }

    GlassScaffold(
        topBar = {
            BackTopBar(if (collapsed) group.name else "", onBack) {
                GlassIconButton(AppIcons.Sliders, "Group settings", onSettings)
                Spacer(Modifier.width(8.dp))
                GlassIconButton(AppIcons.More, "More", onClick = { menuOpen = true })
                Spacer(Modifier.width(8.dp))
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(if (showDeleted) "Hide deleted items" else "Show deleted items") },
                        onClick = { showDeleted = !showDeleted; menuOpen = false },
                    )
                    DropdownMenuItem(
                        text = { Text("Export as spreadsheet (CSV)") },
                        onClick = { menuOpen = false; shareCsv(context, group) { group.nameOf(it, me) } },
                    )
                }
            }
        },
        floatingActionButton = {
            if (!group.deleted) PrimaryButton("Add expense", onAddExpense, icon = AppIcons.Plus)
        },
    ) { pad ->
        val months = entries.groupBy { monthLabel(it.epochDay) }
        val entrance = rememberEntrance()
        var row = 2
        LazyColumn(state = list, contentPadding = pad.inset(16.dp, 4.dp, 16.dp, 120.dp)) {
            if (group.deleted) item {
                Banner(AppIcons.Archive, "This group is deleted.", tint = MaterialTheme.colorScheme.errorContainer) {
                    TextButton(onClick = { app.repo.restoreGroup(groupId) }) { Text("Restore") }
                }
            }
            item {
                HeroCard(Modifier.riseIn(entrance, 0).fillMaxWidth().padding(bottom = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(52.dp).clip(RoundedCornerShape(17.dp)).background(Color.White), contentAlignment = Alignment.Center) {
                            EmojiBadge(group.type.emoji, 52)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(group.name, style = MaterialTheme.typography.headlineSmall, maxLines = 2)
                            val people = group.members.values.count { !it.removed }
                            Text(
                                "$people ${if (people == 1) "person" else "people"} · ${Money.format(totalSpent)} spent",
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
                            group.activeExpenses.isEmpty() -> "No expenses yet. Add the first one."
                            net > 0 -> "you're owed in this group"
                            net < 0 -> "you owe in this group"
                            else -> "You're settled up here."
                        },
                        style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.72f),
                    )
                    if (myTransfers.isNotEmpty()) Spacer(Modifier.height(14.dp))
                    for (t in myTransfers) {
                        val other = if (t.from == me) t.to else t.from
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.08f)).padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(group.members[other]?.name ?: "?", 30)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                if (t.from == me) "You owe ${group.nameOf(t.to, me)}" else "${group.nameOf(t.from, me)} owes you",
                                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                            )
                            Text(Money.format(t.amount), style = MaterialTheme.typography.titleSmall, color = if (t.from == me) Coral else Glow)
                        }
                    }
                    if (myShare > 0) Text(
                        "Your share of everything: ${Money.format(myShare)}",
                        style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
            item {
                LazyRow(
                    Modifier.riseIn(entrance, 1).padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item { GlassPill("Settle up", AppIcons.SettleUp, onSettleUp, enabled = !group.deleted) }
                    item { GlassPill("Balances", AppIcons.Scales, onBalances) }
                    item { GlassPill("Charts", AppIcons.Chart, onCharts) }
                    if (!group.deleted) item { GlassPill("Invite", AppIcons.AddPerson, onInvite) }
                }
            }
            if (entries.isEmpty()) item {
                GlassCard(Modifier.fillMaxWidth().padding(top = 8.dp), padding = PaddingValues(28.dp)) {
                    Icon(AppIcons.Receipt, null, Modifier.size(40.dp).align(Alignment.CenterHorizontally), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(8.dp))
                    Text("No expenses yet", style = MaterialTheme.typography.titleMedium, modifier = Modifier.align(Alignment.CenterHorizontally))
                    Text(
                        "Tap \"Add expense\" to add the first one. Everyone in the group sees it instantly.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
            }
            for ((month, list) in months) {
                item(key = "m$month") {
                    Text(
                        month.uppercase(), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp, top = 18.dp, bottom = 8.dp),
                    )
                }
                list.forEachIndexed { i, entry ->
                    val n = row++
                    item(key = entry.key) {
                        val first = i == 0
                        val last = i == list.lastIndex
                        Column(Modifier.animateItem().riseIn(entrance, n).fillMaxWidth().glass(groupedShape(first, last))) {
                            when (entry) {
                                is Entry.Exp -> ExpenseRow(entry.e, group, me) { onOpenExpense(entry.e.id) }
                                is Entry.Pay -> PaymentRow(entry.p, group, me) { openPayment = entry.p }
                            }
                            if (!last) HorizontalDivider(Modifier.padding(start = 104.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }

    openPayment?.let { p ->
        AlertDialog(
            onDismissRequest = { openPayment = null },
            title = { Text("Payment") },
            text = {
                Column {
                    Text("${group.nameOf(p.from, me)} paid ${group.nameIn(p.to, me)} ${Money.format(p.amount)}")
                    Text(fullDayLabel(p.epochDay), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (p.note.isNotBlank()) Text(p.note)
                    if (p.deleted) Text("Deleted", color = OweRed)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (p.deleted) {
                        app.repo.restorePayment(groupId, p.id); toaster.show("Payment restored")
                    } else {
                        app.repo.deletePayment(groupId, p.id)
                        toaster.show("Payment deleted") { app.repo.restorePayment(groupId, p.id) }
                    }
                    openPayment = null
                }) { Text(if (p.deleted) "Restore" else "Delete", color = if (p.deleted) MaterialTheme.colorScheme.primary else OweRed) }
            },
            dismissButton = { TextButton(onClick = { openPayment = null }) { Text("Close") } },
        )
    }
}

@Composable
private fun ExpenseRow(e: Expense, group: Group, me: String, onClick: () -> Unit) {
    val payers = e.data.payers
    val paidLine = if (payers.size == 1) "${group.nameOf(payers.keys.first(), me)} paid ${Money.format(e.data.amount)}"
    else "${payers.size} people paid ${Money.format(e.data.amount)}"
    val effect = e.effectOn(me)
    val involved = me in payers || me in e.shares
    ListItem(
        modifier = Modifier.clickable(onClick = onClick).alpha(if (e.deleted) 0.5f else 1f),
        leadingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(dayLabel(e.data.epochDay), style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(44.dp))
                EmojiBadge(Category.of(e.data.category).emoji, 40)
            }
        },
        headlineContent = {
            Text(
                e.data.description,
                fontWeight = FontWeight.SemiBold,
                textDecoration = if (e.deleted) TextDecoration.LineThrough else null,
            )
        },
        supportingContent = { Text(paidLine) },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                when {
                    !involved -> Text("not involved", style = MaterialTheme.typography.labelSmall)
                    effect > 0 -> {
                        Text("you lent", style = MaterialTheme.typography.labelSmall, color = OwedGreen)
                        Text(Money.format(effect), color = OwedGreen, fontWeight = FontWeight.SemiBold)
                    }
                    effect < 0 -> {
                        Text("you borrowed", style = MaterialTheme.typography.labelSmall, color = OweRed)
                        Text(Money.format(-effect), color = OweRed, fontWeight = FontWeight.SemiBold)
                    }
                    else -> Text("no balance", style = MaterialTheme.typography.labelSmall)
                }
            }
        },
    )
}

@Composable
private fun PaymentRow(p: Payment, group: Group, me: String, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick).alpha(if (p.deleted) 0.5f else 1f),
        leadingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(dayLabel(p.epochDay), style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(44.dp))
                EmojiBadge("💸", 40)
            }
        },
        headlineContent = {
            Text(
                "${group.nameOf(p.from, me)} paid ${group.nameIn(p.to, me)} ${Money.format(p.amount)}",
                textDecoration = if (p.deleted) TextDecoration.LineThrough else null,
            )
        },
    )
}
