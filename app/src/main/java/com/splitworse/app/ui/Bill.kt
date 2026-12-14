@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.splitworse.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.splitworse.app.domain.Calc
import com.splitworse.app.domain.Money
import com.splitworse.app.domain.SplitResult
import com.splitworse.app.ui.theme.AppIcons
import com.splitworse.app.ui.theme.Avatar
import com.splitworse.app.ui.theme.GlassCard
import com.splitworse.app.ui.theme.OweRed
import com.splitworse.app.ui.theme.PrimaryButton
import com.splitworse.app.ui.theme.RowDivider
import com.splitworse.app.ui.theme.SectionHeader
import kotlinx.coroutines.delay

/*
 * Itemised bill, built as a small tree:
 *
 *   Bill ── who's on it (everyone in the group by default)
 *    ├─ Biryani ×5   ₹1,804.75   → everyone
 *    ├─ Drinks       ₹480        → Ravi, Priya, Arjun, Sam
 *    └─ GST          ₹90.25      → everyone
 *
 * Each item is split equally between the people under it, and each person's total is the
 * sum of their bits. Items collapse to one line (a stack of faces + "4 people · ₹120 each")
 * so a bill with many people and many items stays readable; tap one to open its people.
 */
@Composable
fun BillPage(
    form: ExpenseFormModel,
    name: (String) -> String,
    fullName: (String) -> String,
    me: String,
    onSave: () -> Unit,
    onDetails: () -> Unit,
) {
    val focus = LocalFocusManager.current
    val result = form.splitResult()
    val shares = (result as? SplitResult.Ok)?.shares.orEmpty()
    val people = form.billPeople()
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    Column {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 24.dp)) {
            // Root of the tree: what it was and who's on the bill.
            item {
                GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(16.dp)) {
                    OutlinedTextField(
                        form.description, { form.description = it }, Modifier.fillMaxWidth(),
                        placeholder = { Text("What's the bill? e.g. Dinner at Paradise") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Who's on this bill", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text("${people.size} of ${form.memberIds.size}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        form.memberIds.forEachIndexed { i, id ->
                            PersonToggle(fullName(id), name(id), id == me, on = form.onBill[id] != false, index = i) {
                                form.onBill[id] = form.onBill[id] == false
                            }
                        }
                    }
                }
            }
            item {
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SectionHeader("Items", Modifier.weight(1f))
                    Text(
                        Money.format(form.billTotal() ?: 0L), style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 18.dp, end = 6.dp),
                    )
                }
            }
            itemsIndexed(form.billLines, key = { _, l -> l.key }) { i, line ->
                TreeRow(first = i == 0, last = i == form.billLines.lastIndex) {
                    LineCard(form, line, name, fullName, me, onRemove = { focus.clearFocus(); form.billLines.remove(line) })
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AddButton("Add item", Modifier.weight(1f)) { focus.clearFocus(); form.addLine() }
                    AddButton("Tax & charges", Modifier.weight(1f)) { focus.clearFocus(); form.addLine("GST & charges") }
                }
                Text(
                    "Tip: type a price like 120+120+120 for three of the same.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                )
            }
            // Leaves of the tree: what each person pays, and for what.
            if (shares.isNotEmpty()) item {
                SectionHeader("Who pays what")
                GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
                    val items = form.billItems()
                    val rows = people.filter { (shares[it] ?: 0L) > 0 }
                    rows.forEachIndexed { i, id ->
                        val bits = items.filter { id in it.members && it.amount > 0 }.joinToString(" · ") {
                            "${it.name.ifBlank { "Item" }} ${Money.format(it.amount / it.members.size)}"
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(fullName(id), 34, me = id == me)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(name(id), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                Text(bits, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                            }
                            Text(Money.format(shares[id] ?: 0L), style = MaterialTheme.typography.titleMedium)
                        }
                        if (i < rows.lastIndex) RowDivider(start = 60.dp)
                    }
                }
            }
            item {
                GlassCard(Modifier.fillMaxWidth().padding(top = 16.dp), padding = PaddingValues(16.dp)) {
            Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { form.roundOff = !form.roundOff },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Round to whole ₹", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (form.roundOff) "Leftover paise go to ${name(form.roundPayer()).let { if (it == "You") "you" else it }}, who paid" else "Off: shares keep their paise",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = form.roundOff, onCheckedChange = { form.roundOff = it })
                    }
                }
            }
        }

        // Save straight from here. Hidden while typing so the items get the room.
        if (!typing) GlassCard(
            Modifier.fillMaxWidth().padding(16.dp),
            tint = MaterialTheme.colorScheme.surfaceContainerHigh, padding = PaddingValues(14.dp),
        ) {
            val err = form.error()
            if (err != null) Text(err, color = OweRed, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 10.dp))
            PrimaryButton(
                if (err == null) "Save · ${Money.format(form.billTotal() ?: 0L)}" else "Save",
                { focus.clearFocus(); onSave() }, Modifier.fillMaxWidth(), enabled = err == null,
            )
            Text(
                "Paid by ${name(form.singlePayer).let { if (it == "You") "you" else it }}${if (form.multiPayer) " and others" else ""} · change on the details page",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onDetails).padding(top = 10.dp),
            )
        }
    }
}

/** The tree's trunk: a line down the left with a node beside each item. */
@Composable
private fun TreeRow(first: Boolean, last: Boolean, content: @Composable () -> Unit) {
    val line = MaterialTheme.colorScheme.outline
    val node = com.splitworse.app.ui.theme.Accent
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(
            Modifier.width(22.dp).fillMaxHeight().drawBehind {
                val x = size.width / 2 - 4.dp.toPx()
                val y = 34.dp.toPx()
                val w = 2.dp.toPx()
                drawLine(line, Offset(x, if (first) y else 0f), Offset(x, if (last) y else size.height), w)
                drawLine(line, Offset(x, y), Offset(size.width, y), w)
                drawCircle(node, 5.dp.toPx(), Offset(x, y))
            },
        )
        Box(Modifier.weight(1f).padding(bottom = 10.dp)) { content() }
    }
}

@Composable
private fun LineCard(
    form: ExpenseFormModel, line: BillLine, name: (String) -> String, fullName: (String) -> String, me: String,
    onRemove: () -> Unit,
) {
    val members = form.lineMembers(line)
    val price = Calc.paise(line.price, lenient = true) ?: 0L
    val everyone = line.members == null || members.size == form.billPeople().size
    GlassCard(Modifier.fillMaxWidth().animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)), padding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                line.name, { line.name = it }, Modifier.weight(1f),
                placeholder = { Text("Item") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            )
            Spacer(Modifier.width(8.dp))
            MoneyField(line.price, { line.price = it }, Modifier.width(124.dp), placeholder = "0")
        }
        // Who shared it: collapsed to faces + a sentence; open to pick.
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(12.dp))
                .clickable { line.expanded = !line.expanded }.padding(vertical = 6.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FaceStack(members.map(fullName), members.map { it == me })
            Spacer(Modifier.width(10.dp))
            Text(
                when {
                    members.isEmpty() -> "Tap to pick who had it"
                    everyone -> "Everyone" + if (price > 0) " · ${Money.format(price / members.size)} each" else ""
                    members.size == 1 -> name(members[0]) + if (price > 0) " · ${Money.format(price)}" else ""
                    else -> "${members.size} people" + if (price > 0) " · ${Money.format(price / members.size)} each" else ""
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (members.isEmpty()) OweRed else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            val turn by animateFloatAsState(if (line.expanded) 180f else 0f, label = "chev")
            Icon(AppIcons.ChevronDown, if (line.expanded) "Close" else "Pick people", Modifier.graphicsLayer { rotationZ = turn },
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedVisibility(line.expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.padding(top = 8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    form.billPeople().forEachIndexed { i, id ->
                        PersonToggle(fullName(id), name(id), id == me, on = id in members, index = i) { form.toggleOnLine(line, id) }
                    }
                }
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    MiniPill("Everyone") { line.members = null }
                    MiniPill("No one") { line.members = emptySet() }
                    Spacer(Modifier.weight(1f))
                    Text(
                        "Remove", color = OweRed, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onRemove).padding(8.dp),
                    )
                }
            }
        }
    }
}

/** Face, name under it; bright when picked, faded when not. Pops in, staggered, when shown. */
@Composable
private fun PersonToggle(full: String, label: String, me: Boolean, on: Boolean, index: Int, onClick: () -> Unit) {
    val pop = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) { delay(index * 25L); pop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium)) }
    val fade by animateFloatAsState(if (on) 1f else 0.35f, label = "fade")
    Column(
        Modifier.width(56.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
            .clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 4.dp)
            .semantics { contentDescription = "$label, ${if (on) "included" else "not included"}" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            Box(Modifier.graphicsLayer { alpha = fade }) { Avatar(full, 40, me = me) }
            if (on) Box(
                Modifier.align(Alignment.BottomEnd).offset(3.dp, 3.dp).size(18.dp).clip(CircleShape)
                    .background(com.splitworse.app.ui.theme.Accent)
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Check, null, Modifier.size(11.dp), tint = com.splitworse.app.ui.theme.OnAccent) }
        }
        Text(
            label, style = MaterialTheme.typography.labelSmall, maxLines = 1,
            color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** Up to five overlapping faces, then "+3". */
@Composable
private fun FaceStack(names: List<String>, mine: List<Boolean>) {
    val shown = names.take(5)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width((26 + 18 * (shown.size - 1).coerceAtLeast(0)).dp).height(30.dp)) {
            shown.forEachIndexed { i, n ->
                Box(
                    Modifier.offset(x = (18 * i).dp).align(Alignment.CenterStart).clip(CircleShape)
                        .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                ) { Avatar(n, 26, me = mine[i]) }
            }
            if (shown.isEmpty()) Box(
                Modifier.size(26.dp).align(Alignment.CenterStart).clip(CircleShape)
                    .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
            )
        }
        if (names.size > 5) Text("+${names.size - 5}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 4.dp))
    }
}

@Composable
private fun AddButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(16.dp))
            .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(AppIcons.Plus, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun MiniPill(label: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
            .clickable(onClick = onClick).heightIn(min = 34.dp).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface) }
}
