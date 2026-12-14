@file:OptIn(ExperimentalMaterial3Api::class)

package com.splitworse.app.ui

import com.splitworse.app.ui.theme.*

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splitworse.app.app
import com.splitworse.app.domain.Category
import com.splitworse.app.domain.GroupType
import com.splitworse.app.domain.Money
import com.splitworse.app.domain.ledgerFor
import com.splitworse.app.ui.theme.OweRed
import com.splitworse.app.ui.theme.GlassCard
import com.splitworse.app.ui.theme.GlassIconButton
import com.splitworse.app.ui.theme.GlassPill
import com.splitworse.app.ui.theme.GlassSection
import com.splitworse.app.ui.theme.LocalToaster
import com.splitworse.app.ui.theme.RowDivider
import com.splitworse.app.ui.theme.SectionHeader
import com.splitworse.app.ui.theme.inGroup
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.RadioButton
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val stampFmt = DateTimeFormatter.ofPattern("d MMM, h:mm a")
private fun stamp(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(stampFmt)

@Composable
fun ExpenseDetailScreen(groupId: String, expenseId: String, onBack: () -> Unit, onEdit: () -> Unit) {
    val app = LocalContext.current.app
    val state by app.repo.state.collectAsStateWithLifecycle()
    val me = app.repo.me
    val group = state.groups[groupId]
    val e = group?.expenses?.get(expenseId) ?: run { LaunchedEffect(Unit) { onBack() }; return }
    var commentText by rememberSaveable { mutableStateOf("") }
    val toaster = LocalToaster.current

    GlassScaffold(topBar = {
        BackTopBar("Expense", onBack) {
            if (e.deleted) {
                GlassIconButton(AppIcons.Restore, "Restore", onClick = {
                    app.repo.restoreExpense(groupId, e.id); toaster.show("Expense restored")
                })
            } else {
                GlassIconButton(AppIcons.Edit, "Edit", onEdit)
                Spacer(Modifier.width(8.dp))
                GlassIconButton(AppIcons.Trash, "Delete", onClick = {
                    app.repo.deleteExpense(groupId, e.id)
                    toaster.show("\"${e.data.description}\" deleted") { app.repo.restoreExpense(groupId, e.id) }
                    onBack()
                })
            }
            Spacer(Modifier.width(8.dp))
        }
    }) { pad ->
        LazyColumn(contentPadding = pad.inset(16.dp, 4.dp, 16.dp, 32.dp)) {
            item {
                GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EmojiBadge(Category.of(e.data.category).emoji, 56)
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(e.data.description, style = MaterialTheme.typography.titleLarge)
                            Text(Money.format(e.data.amount), style = MaterialTheme.typography.headlineMedium)
                            e.data.amountExpr?.let { Text(prettySum(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "${fullDayLabel(e.data.epochDay)} · ${Category.of(e.data.category).label}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Added by ${group.nameIn(e.createdBy, me)} on ${stamp(e.createdAt)}" +
                            if (e.updatedAt > e.createdAt) " · updated ${stamp(e.updatedAt)}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (e.deleted) {
                        Spacer(Modifier.height(8.dp))
                        Text("This expense is deleted. Tap the restore button at the top to bring it back.", color = OweRed)
                    }
                }
            }
            item {
                GlassSection("Paid by") {
                    val payers = e.data.payers.entries.toList()
                    payers.forEachIndexed { i, (id, paid) ->
                        ListItem(leadingContent = { Avatar(group.members[id]?.name ?: "?", 36, me = id == me) }, headlineContent = { Text(group.nameOf(id, me)) }, trailingContent = { Text(Money.format(paid), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold) })
                        if (i < payers.lastIndex) RowDivider()
                    }
                }
            }
            // Itemised bill: each line and who shared it.
            val billItems = (e.data.split as? com.splitworse.app.domain.SplitSpec.Exact)?.let {
                it.items ?: (it.base as? com.splitworse.app.domain.SplitSpec.Exact)?.items
            }
            if (billItems != null) item {
                GlassSection("Items") {
                    val everyone = billItems.flatMap { it.members }.toSet()
                    billItems.forEachIndexed { i, b ->
                        ListItem(
                            headlineContent = { Text(b.name.ifBlank { "Item" }) },
                            supportingContent = {
                                Text(
                                    if (b.members.toSet() == everyone) "Everyone · ${Money.format(b.amount / b.members.size)} each"
                                    else b.members.joinToString(", ") { group.nameOf(it, me) } +
                                        if (b.members.size > 1) " · ${Money.format(b.amount / b.members.size)} each" else "",
                                )
                            },
                            trailingContent = { Text(Money.format(b.amount), style = MaterialTheme.typography.bodyLarge) },
                        )
                        if (i < billItems.lastIndex) RowDivider()
                    }
                }
            }
            item {
                GlassSection("Split") {
                    val shares = e.shares.entries.sortedByDescending { it.value }
                    // Sums typed per person, from the split as entered (inside a rounded one too).
                    val spec = e.data.split
                    val exprs = (spec as? com.splitworse.app.domain.SplitSpec.Exact)?.let { it.exprs ?: (it.base as? com.splitworse.app.domain.SplitSpec.Exact)?.exprs }.orEmpty()
                    val rounded = (spec as? com.splitworse.app.domain.SplitSpec.Exact)?.base != null
                    shares.forEachIndexed { i, (id, share) ->
                        val verb = if (id == me) "owe" else "owes"
                        ListItem(leadingContent = { Avatar(group.members[id]?.name ?: "?", 36, me = id == me) }, headlineContent = { Text("${group.nameOf(id, me)} $verb") }, supportingContent = exprs[id]?.let { x -> { Text(prettySum(x)) } }, trailingContent = { Text(Money.format(share), style = MaterialTheme.typography.bodyLarge) })
                        if (i < shares.lastIndex) RowDivider()
                    }
                    if (rounded) {
                        RowDivider()
                        Text(
                            "Rounded to whole rupees. The leftover paise went to whoever paid.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }
            if (e.data.notes.isNotBlank()) item {
                GlassSection("Notes") { Text(e.data.notes, Modifier.padding(16.dp)) }
            }
            item {
                val comments = group.commentsOn(e.id)
                GlassSection("Comments") {
                    if (comments.isEmpty()) Text(
                        "No comments yet. Ask a question or add a detail everyone should see.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(16.dp),
                    )
                    comments.forEach { c ->
                        ListItem(
                            headlineContent = { Text(c.text) },
                            overlineContent = { Text("${group.nameOf(c.author, me)} · ${stamp(c.createdAt)}") },
                            trailingContent = if (c.author == me) {
                                { IconButton(onClick = { app.repo.deleteComment(groupId, c.id) }) { Icon(AppIcons.Trash, "Delete comment") } }
                            } else null,
                        )
                        RowDivider()
                    }
                    if (!e.deleted) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                        OutlinedTextField(
                            commentText, { commentText = it }, Modifier.weight(1f),
                            placeholder = { Text("Add a comment") }, maxLines = 4,
                        )
                        IconButton(enabled = commentText.isNotBlank(), onClick = {
                            app.repo.addComment(groupId, e.id, commentText); commentText = ""
                        }) { Icon(AppIcons.Send, "Send comment", tint = if (commentText.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}

/** Everyone's balance, suggested payments, and tap-a-person to "show the math". */
@Composable
fun BalancesScreen(groupId: String, onBack: () -> Unit) {
    val app = LocalContext.current.app
    val state by app.repo.state.collectAsStateWithLifecycle()
    val me = app.repo.me
    val group = state.groups[groupId] ?: run { LaunchedEffect(Unit) { onBack() }; return }
    val nets = group.nets()
    val people = (group.activeMembers.map { it.id } + nets.filterValues { it != 0L }.keys).distinct()
        .sortedByDescending { nets[it] ?: 0L }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    val name = { id: String -> group.nameOf(id, me) }

    GlassScaffold(topBar = { BackTopBar("Balances", onBack) }) { pad ->
        LazyColumn(contentPadding = pad.inset(16.dp, 0.dp, 16.dp, 32.dp)) {
            item {
                val transfers = group.suggestedTransfers()
                GlassSection(if (group.simplifyDebts) "Suggested payments (simplified)" else "Who owes whom") {
                    if (transfers.isEmpty()) Text("Everyone is settled up.", Modifier.padding(16.dp))
                    transfers.forEachIndexed { i, t ->
                        ListItem(
                            headlineContent = { Text("${name(t.from)} pays ${group.nameIn(t.to, me)}") },
                            trailingContent = { Text(Money.format(t.amount), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold) },
                        )
                        if (i < transfers.lastIndex) RowDivider()
                    }
                }
                SectionHeader("Each person · tap to see why")
            }
            itemsIndexed(people, key = { _, id -> id }) { i, id ->
                val net = nets[id] ?: 0L
                Column(Modifier.inGroup(i, people.size)) {
                    ListItem(
                        modifier = Modifier.clickable { expanded = if (expanded == id) null else id },
                        leadingContent = { Avatar(group.members[id]?.name ?: "?", 40, me = id == me) },
                        headlineContent = { Text(name(id), style = MaterialTheme.typography.titleMedium) },
                        supportingContent = {
                            Text(
                                when {
                                    net > 0 -> "gets back ${Money.format(net)}"
                                    net < 0 -> "owes ${Money.format(-net)}"
                                    else -> "settled up"
                                },
                                color = amountColor(net),
                            )
                        },
                        trailingContent = {
                            Icon(
                                if (expanded == id) AppIcons.ChevronUp else AppIcons.ChevronDown,
                                if (expanded == id) "Hide details" else "Show details",
                            )
                        },
                    )
                    if (expanded == id) {
                        val lines = group.ledgerFor(id, name)
                        if (lines.isEmpty()) Text("Nothing yet.", Modifier.padding(start = 16.dp, bottom = 12.dp))
                        lines.forEach { l ->
                            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                                Text("${dayLabel(l.epochDay)}  ${l.title}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                Text(
                                    (if (l.delta > 0) "+" else "−") + Money.format(kotlin.math.abs(l.delta)),
                                    color = amountColor(l.delta), style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                    if (i < people.lastIndex) RowDivider(72.dp)
                }
            }
        }
    }
}

/** Record a repayment. Suggestions come from the balances; tap one to fill the form. */
@Composable
fun SettleUpScreen(groupId: String, onBack: () -> Unit) {
    val app = LocalContext.current.app
    val state by app.repo.state.collectAsStateWithLifecycle()
    val me = app.repo.me
    val group = state.groups[groupId] ?: run { LaunchedEffect(Unit) { onBack() }; return }
    val transfers = group.suggestedTransfers()
    val first = transfers.firstOrNull { it.from == me || it.to == me } ?: transfers.firstOrNull()

    var from by rememberSaveable { mutableStateOf(first?.from ?: me) }
    var to by rememberSaveable { mutableStateOf(first?.to ?: "") }
    var amountText by rememberSaveable { mutableStateOf(first?.let { Money.plain(it.amount) } ?: "") }
    var note by rememberSaveable { mutableStateOf("") }
    val amount = com.splitworse.app.domain.Calc.paise(amountText)
    val valid = from.isNotEmpty() && to.isNotEmpty() && from != to && amount != null && amount > 0
    val ids = group.activeMembers.map { it.id }
    val name = { id: String -> group.nameOf(id, me) }
    val context = LocalContext.current
    var askPaid by remember { mutableStateOf(false) }
    val upiApp = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { askPaid = true }
    val payeeUpi = group.members[to]?.upi.orEmpty()
    val toaster = LocalToaster.current
    val celebrate = LocalCelebrate.current

    GlassScaffold(topBar = { BackTopBar("Settle up", onBack) }) { pad ->
        LazyColumn(contentPadding = pad.inset(16.dp, 0.dp, 16.dp, 32.dp)) {
            if (transfers.isNotEmpty()) item {
                GlassSection("Suggested · tap to fill in") {
                    transfers.forEachIndexed { i, t ->
                        val picked = from == t.from && to == t.to
                        ListItem(
                            modifier = Modifier.clickable { from = t.from; to = t.to; amountText = Money.plain(t.amount) },
                            headlineContent = { Text("${name(t.from)} pays ${group.nameIn(t.to, me)}") },
                            leadingContent = { RadioButton(selected = picked, onClick = { from = t.from; to = t.to; amountText = Money.plain(t.amount) }) },
                            trailingContent = { Text(Money.format(t.amount), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold) },
                        )
                        if (i < transfers.lastIndex) RowDivider(56.dp)
                    }
                }
            }
            item {
                GlassSection("Payment") {
                    Column(Modifier.padding(16.dp)) {
                        Text("Who paid?", style = MaterialTheme.typography.labelLarge)
                        MemberChips(ids, from, name) { from = it }
                        Spacer(Modifier.height(10.dp))
                        Text("Who received it?", style = MaterialTheme.typography.labelLarge)
                        MemberChips(ids, to, name) { to = it }
                        Spacer(Modifier.height(12.dp))
                        MoneyField(amountText, { amountText = it }, Modifier.fillMaxWidth(), label = "Amount")
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            note, { note = it }, Modifier.fillMaxWidth(),
                            label = { Text("Note, e.g. \"via GPay\" (optional)") }, singleLine = true,
                        )
                        if (from.isNotEmpty() && from == to) Text(
                            "Pick two different people.", color = OweRed, style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                if (valid && from == me && payeeUpi.isNotEmpty()) {
                    PrimaryButton(
                        "Pay ${Money.format(amount!!)} with UPI",
                        onClick = {
                            val uri = Uri.Builder().scheme("upi").authority("pay")
                                .appendQueryParameter("pa", payeeUpi)
                                .appendQueryParameter("pn", name(to))
                                .appendQueryParameter("am", "%d.%02d".format(amount / 100, amount % 100))
                                .appendQueryParameter("cu", "INR")
                                .appendQueryParameter("tn", "Splitworse: ${group.name}".take(50))
                                .build()
                            try {
                                upiApp.launch(Intent.createChooser(Intent(Intent.ACTION_VIEW, uri), "Pay with"))
                            } catch (_: ActivityNotFoundException) {
                                Toast.makeText(context, "No UPI app found. Install GPay, PhonePe or Paytm, or pay another way and record it below.", Toast.LENGTH_LONG).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Opens your UPI app with ${name(to)}'s UPI ID ($payeeUpi) and the amount filled in.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                } else if (valid && from == me && group.members[to]?.isPlaceholder == false) {
                    Text(
                        "${name(to)} hasn't added a UPI ID yet, so pay them any way you like and record it here.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 12.dp, start = 4.dp),
                    )
                }
                val record = {
                    val pid = app.repo.addPayment(groupId, from, to, amount!!, LocalDate.now().toEpochDay(), note)
                    val square = app.repo.state.value.groups[groupId]?.nets()?.get(me) == 0L
                    if (square) celebrate.burst()
                    toaster.show(if (square) "You're all square in ${group.name} 🤝" else "Recorded ${Money.format(amount)} from ${group.nameIn(from, me)} to ${group.nameIn(to, me)}") { app.repo.deletePayment(groupId, pid) }
                    onBack()
                }
                if (valid && from == me && payeeUpi.isNotEmpty()) {
                    GlassPill("Already paid? Record it", AppIcons.Check, { record() }, Modifier.fillMaxWidth(), enabled = valid)
                } else {
                    PrimaryButton(
                        if (valid) "Record ${Money.format(amount!!)} payment" else "Record payment",
                        onClick = { record() }, enabled = valid, modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (app.profile.upi.isEmpty() && transfers.any { it.to == me }) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Tip: add your UPI ID in Account so friends who owe you can pay in one tap.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }

    if (askPaid && amount != null) AlertDialog(
        onDismissRequest = { askPaid = false },
        title = { Text("Did the payment go through?") },
        text = { Text("If your UPI app showed success, record ${Money.format(amount)} paid to ${group.nameIn(to, me)}.") },
        confirmButton = {
            TextButton(onClick = {
                val pid = app.repo.addPayment(groupId, me, to, amount, LocalDate.now().toEpochDay(), note.ifBlank { "via UPI" })
                val square = app.repo.state.value.groups[groupId]?.nets()?.get(me) == 0L
                if (square) celebrate.burst()
                toaster.show(if (square) "You're all square in ${group.name} 🤝" else "Recorded ${Money.format(amount)} to ${group.nameIn(to, me)}") { app.repo.deletePayment(groupId, pid) }
                askPaid = false
                onBack()
            }) { Text("Yes, record it") }
        },
        dismissButton = { TextButton(onClick = { askPaid = false }) { Text("No, not yet") } },
    )
}

@Composable
private fun MemberChips(ids: List<String>, selected: String, name: (String) -> String, onSelect: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(ids) { id -> FilterChip(selected = id == selected, onClick = { onSelect(id) }, label = { Text(name(id)) }) }
    }
}

/** Rename, type, simplify setting, members, delete. */
@Composable
fun GroupSettingsScreen(groupId: String, onBack: () -> Unit, onDeleted: () -> Unit) {
    val app = LocalContext.current.app
    val state by app.repo.state.collectAsStateWithLifecycle()
    val me = app.repo.me
    val group = state.groups[groupId] ?: run { LaunchedEffect(Unit) { onBack() }; return }

    var name by rememberSaveable { mutableStateOf(group.name) }
    var type by rememberSaveable { mutableStateOf(group.type) }
    var simplify by rememberSaveable { mutableStateOf(group.simplifyDebts) }
    var newPerson by rememberSaveable { mutableStateOf("") }
    var renaming by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf<String?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }
    val toaster = LocalToaster.current
    val changed = name.trim() != group.name || type != group.type || simplify != group.simplifyDebts
    val nets = group.nets()

    GlassScaffold(topBar = {
        BackTopBar("Group settings", onBack) {
            TextButton(enabled = changed && name.isNotBlank(), onClick = {
                app.repo.updateGroup(groupId, name, type.name, simplify)
                toaster.show("Group settings saved")
                onBack()
            }) { Text("Save") }
        }
    }) { pad ->
        val members = group.activeMembers.sortedBy { if (it.id == me) "" else it.name.lowercase() }
        LazyColumn(contentPadding = pad.inset(16.dp, 0.dp, 16.dp, 32.dp)) {
            item {
                GlassSection("Group") {
                    Column(Modifier.padding(16.dp)) {
                        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Group name") }, singleLine = true)
                        Spacer(Modifier.height(12.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(GroupType.choices) { t ->
                                FilterChip(selected = t == type, onClick = { type = t }, label = { Text(t.label) }, leadingIcon = { IconTile(t.emoji, 22) })
                            }
                        }
                    }
                    RowDivider()
                    ListItem(
                        modifier = Modifier.clickable { simplify = !simplify },
                        headlineContent = { Text("Simplify debts") },
                        supportingContent = { Text("Fewer payments: if A owes B and B owes C, A pays C directly.") },
                        trailingContent = { Switch(checked = simplify, onCheckedChange = { simplify = it }) },
                    )
                }
                SectionHeader("People · ${members.size}")
            }
            itemsIndexed(members, key = { _, m -> m.id }) { i, m ->
                val net = nets[m.id] ?: 0L
                Column(Modifier.inGroup(i, members.size + 1)) {
                    ListItem(
                        leadingContent = { Avatar(m.name, 40, me = m.id == me) },
                        headlineContent = { Text(if (m.id == me) "You (${m.name})" else m.name, style = MaterialTheme.typography.titleMedium) },
                        supportingContent = {
                            Column {
                                if (net != 0L) Text(
                                    if (net > 0) "gets back ${Money.format(net)}" else "owes ${Money.format(-net)}",
                                    color = amountColor(net),
                                ) else Text("settled up", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (m.isPlaceholder) Text(
                                    "Not on the app yet", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        trailingContent = {
                            Row {
                                if (m.id != me) {
                                    IconButton(onClick = { renaming = m.id; renameText = m.name }) { Icon(AppIcons.Edit, "Rename ${m.name}") }
                                    IconButton(onClick = { confirmRemove = m.id }, enabled = net == 0L) {
                                        Icon(AppIcons.Trash, if (net == 0L) "Remove ${m.name}" else "Settle up before removing ${m.name}")
                                    }
                                }
                            }
                        },
                    )
                    RowDivider()
                }
            }
            item {
                Row(
                    Modifier.inGroup(members.size, members.size + 1).padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(newPerson, { newPerson = it }, Modifier.weight(1f), label = { Text("Add a person by name") }, singleLine = true)
                    IconButton(
                        onClick = { app.repo.addPlaceholder(groupId, newPerson); toaster.show("Added ${newPerson.trim()}"); newPerson = "" },
                        enabled = newPerson.isNotBlank(),
                    ) { Icon(AppIcons.AddPerson, "Add person", tint = if (newPerson.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                Text(
                    "People can only be removed once they're settled up.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp, top = 8.dp),
                )
                val myNet = nets[me] ?: 0L
                GlassSection(null, Modifier.padding(top = 28.dp)) {
                    ListItem(
                        modifier = Modifier.clickable(enabled = myNet == 0L) { confirmLeave = true },
                        headlineContent = { Text(if (myNet == 0L) "Leave group" else "Leave group (settle up first)", color = if (myNet == 0L) OweRed else MaterialTheme.colorScheme.onSurfaceVariant) },
                        leadingContent = { Icon(AppIcons.Logout, null, tint = if (myNet == 0L) OweRed else MaterialTheme.colorScheme.onSurfaceVariant) },
                    )
                    if (!group.deleted) {
                        RowDivider(56.dp)
                        ListItem(
                            modifier = Modifier.clickable { confirmDelete = true },
                            headlineContent = { Text("Delete group", color = OweRed) },
                            leadingContent = { Icon(AppIcons.Trash, null, tint = OweRed) },
                        )
                    }
                }
            }
        }
    }

    renaming?.let { id ->
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename") },
            text = { OutlinedTextField(renameText, { renameText = it }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = renameText.isNotBlank(), onClick = {
                    app.repo.renameMember(groupId, id, renameText); renaming = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }

    confirmRemove?.let { id ->
        val m = group.members[id]
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            title = { Text("Remove ${m?.name}?") },
            text = {
                Text(
                    if (m?.isPlaceholder == true) "They'll be taken off the group's list."
                    else "They'll lose access to this group: they won't receive any new expenses or changes.",
                )
            },
            confirmButton = {
                TextButton(onClick = { app.repo.removeMember(groupId, id); confirmRemove = null }) { Text("Remove", color = OweRed) }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = null }) { Text("Cancel") } },
        )
    }

    if (confirmLeave) AlertDialog(
        onDismissRequest = { confirmLeave = false },
        title = { Text("Leave ${group.name}?") },
        text = { Text("You'll stop receiving updates from this group. Someone in it can invite you back later.") },
        confirmButton = {
            TextButton(onClick = { app.repo.removeMember(groupId, me); confirmLeave = false; onDeleted() }) { Text("Leave", color = OweRed) }
        },
        dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Cancel") } },
    )

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete ${group.name}?") },
        text = { Text("It's deleted for everyone in the group. You can restore it later from Deleted & left groups in the home menu.") },
        confirmButton = {
            TextButton(onClick = {
                app.repo.deleteGroup(groupId); confirmDelete = false
                toaster.show("${group.name} deleted") { app.repo.restoreGroup(groupId) }
                onDeleted()
            }) { Text("Delete", color = OweRed) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

/** "250+80×2" → "250 + 80 × 2", easier to read on the details screen. */
fun prettySum(x: String) = x.replace(Regex("([+−×÷])"), " $1 ")
