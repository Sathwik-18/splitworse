@file:OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.splitworse.app.ui

import com.splitworse.app.ui.theme.*

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.style.TextAlign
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import com.splitworse.app.ui.theme.GlassCard
import com.splitworse.app.ui.theme.GlassSection
import com.splitworse.app.ui.theme.LocalToaster
import com.splitworse.app.ui.theme.RowDivider
import com.splitworse.app.ui.theme.inGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.splitworse.app.app
import com.splitworse.app.domain.Category
import com.splitworse.app.domain.ExpenseData
import com.splitworse.app.domain.Money
import com.splitworse.app.domain.SplitResult
import com.splitworse.app.domain.SplitSpec
import com.splitworse.app.domain.computeShares
import com.splitworse.app.domain.customShares
import com.splitworse.app.domain.Calc
import com.splitworse.app.domain.BillItem
import com.splitworse.app.domain.billShares
import com.splitworse.app.domain.roundShares
import com.splitworse.app.domain.distribute
import com.splitworse.app.ui.theme.OweRed
import com.splitworse.app.ui.theme.OwedGreen
import java.time.LocalDate

enum class SplitMode(val label: String, val hint: String) {
    EQUAL("Equally", "Everyone ticked pays the same."),
    CUSTOM("Custom", "Type a fixed amount for anyone who owes something different. Whatever's left is split equally among the people you pick."),
    EXACT("Exact", "Type how much each person owes. Leftover? Split it in one tap."),
    PERCENT("Percent", "Type each person's percentage. Leftover %? Split it in one tap."),
    SHARES("Shares", "Ratios: 2 shares pays twice as much as 1 share."),
}

/** One line being typed on an itemised bill. [members] null = everyone on the bill. */
class BillLine(name: String = "", price: String = "", members: Set<String>? = null, expanded: Boolean = true) {
    var name by mutableStateOf(name)
    var price by mutableStateOf(price)
    var members by mutableStateOf(members)
    var expanded by mutableStateOf(expanded)
    val key = nextKey++

    private companion object { var nextKey = 0L }
}

/**
 * Holds everything typed into the expense form. Lives in a ViewModel so it survives
 * screen rotation. Text fields stay as text; they're turned into paise only when needed.
 */
class ExpenseFormModel(val memberIds: List<String>, me: String, existing: ExpenseData?) : ViewModel() {
    var description by mutableStateOf(existing?.description ?: "")
    var amountText by mutableStateOf(existing?.let { it.amountExpr ?: Money.plain(it.amount) } ?: "")
    var category by mutableStateOf(existing?.let { Category.of(it.category) } ?: Category.GENERAL)
    var epochDay by mutableLongStateOf(existing?.epochDay ?: LocalDate.now().toEpochDay())
    var notes by mutableStateOf(existing?.notes ?: "")

    var multiPayer by mutableStateOf((existing?.payers?.size ?: 1) > 1)
    var singlePayer by mutableStateOf(existing?.payers?.keys?.singleOrNull() ?: me)
    val payerText = mutableStateMapOf<String, String>()

    var mode by mutableStateOf(SplitMode.EQUAL)
    val included = mutableStateMapOf<String, Boolean>()
    /** Custom: fixed amounts, and who shares what's left. */
    val customText = mutableStateMapOf<String, String>()
    val inRest = mutableStateMapOf<String, Boolean>()
    val exactText = mutableStateMapOf<String, String>()
    val percentText = mutableStateMapOf<String, String>()
    val sharesText = mutableStateMapOf<String, String>()
    /** Exact / Percent: who the "split what's left" button shares between. Unset = people left blank. */
    val leftoverPick = mutableStateMapOf<String, Boolean>()
    /** "Round to whole ₹": shares rounded, leftover paise to whoever paid. */
    var roundOff by mutableStateOf(false)

    /** Itemised bill: the total comes from the lines, and each line says who shared it. */
    var billMode by mutableStateOf(false)
    val billLines = mutableStateListOf<BillLine>()
    /** Who's on this bill at all (the first level of the tree). */
    val onBill = mutableStateMapOf<String, Boolean>()

    init {
        memberIds.forEach { included[it] = true; inRest[it] = true; sharesText[it] = "1"; onBill[it] = true }
        existing?.payers?.forEach { (id, v) -> payerText[id] = Money.plain(v) }
        existing?.let { load(it.split, it.amount) }
    }

    /** Puts a saved split back into the form, in the mode it was made with. */
    private fun load(s: SplitSpec, total: Long) {
        when (s) {
            is SplitSpec.Equal -> memberIds.forEach { included[it] = it in s.members }
            is SplitSpec.Exact -> when {
                s.base != null -> { roundOff = true; load(s.base, total) }
                s.items != null -> {
                    billMode = true
                    val people = s.items.flatMap { it.members }.toSet()
                    memberIds.forEach { onBill[it] = it in people }
                    s.items.forEach { i ->
                        billLines += BillLine(i.name, Money.plain(i.amount), i.members.toSet().takeIf { it != people }, expanded = false)
                    }
                }
                s.fixed != null -> {
                    mode = SplitMode.CUSTOM
                    s.fixed.forEach { (k, v) -> customText[k] = s.exprs?.get(k) ?: Money.plain(v) }
                    memberIds.forEach { inRest[it] = it in s.rest.orEmpty() }
                }
                else -> {
                    mode = SplitMode.EXACT
                    s.amounts.forEach { (k, v) -> exactText[k] = s.exprs?.get(k) ?: Money.plain(v) }
                }
            }
            is SplitSpec.Percent -> { mode = SplitMode.PERCENT; s.basisPoints.forEach { (k, v) -> percentText[k] = Money.plain(v) } }
            is SplitSpec.Shares -> { mode = SplitMode.SHARES; memberIds.forEach { sharesText[it] = (s.shares[it] ?: 0L).toString() } }
            is SplitSpec.Adjust -> {
                // Old "Adjustment" splits open as Custom: the extras become fixed amounts and
                // everyone in it shares the rest, which gives the same numbers.
                mode = SplitMode.CUSTOM
                if (s.adjustments.values.all { it >= 0 }) {
                    s.adjustments.forEach { (k, v) -> if (v != 0L) customText[k] = Money.plain(v) }
                    memberIds.forEach { inRest[it] = it in s.adjustments }
                } else {
                    (s.computeShares(total) as? SplitResult.Ok)?.shares?.forEach { (k, v) -> customText[k] = Money.plain(v) }
                    memberIds.forEach { inRest[it] = false }
                }
            }
        }
    }

    /** Every box takes sums like "250+80", so text is read with the calculator. */
    private fun calc(t: String) = Calc.paise(t)

    val amount: Long? get() = if (billMode) billTotal() else calc(amountText)

    // ---- Itemised bill ----

    fun billPeople() = memberIds.filter { onBill[it] != false }

    /** A line's people: its own pick, or everyone on the bill; never someone taken off the bill. */
    fun lineMembers(l: BillLine): List<String> = billPeople().filter { l.members == null || it in l.members!! }

    fun billTotal(): Long? = billLines.sumOf { calc(it.price) ?: 0L }.takeIf { it > 0 }

    fun billItems(): List<BillItem> = billLines.map { BillItem(it.name.trim(), calc(it.price) ?: 0L, lineMembers(it)) }

    fun addLine(name: String = "", everyone: Boolean = true) {
        billLines.forEach { it.expanded = false }
        billLines += BillLine(name, "", if (everyone) null else emptySet())
    }

    fun toggleOnLine(l: BillLine, id: String) {
        val now = lineMembers(l).toMutableSet()
        if (!now.add(id)) now.remove(id)
        l.members = if (now == billPeople().toSet()) null else now
    }

    /** Blank counts as 0; anything unreadable makes the whole thing null. */
    private inline fun Map<String, String>.parseAll(parse: (String) -> Long?): Map<String, Long>? {
        val out = HashMap<String, Long>()
        for (id in memberIds) {
            val t = this[id].orEmpty().trim()
            out[id] = if (t.isEmpty()) 0L else parse(t) ?: return null
        }
        return out
    }

    // ---- Custom ----

    /** Typing a fixed amount takes that person out of the equal split; clearing it puts them back. */
    fun setCustom(id: String, text: String) {
        val wasBlank = customText[id].isNullOrBlank()
        customText[id] = text
        if (wasBlank && text.isNotBlank()) inRest[id] = false
        if (!wasBlank && text.isBlank()) inRest[id] = true
    }

    fun customFixed(): Map<String, Long>? = customText.parseAll(::calc)?.filterValues { it > 0 }
    fun restIds() = memberIds.filter { inRest[it] == true }
    fun customLeft(): Long? = amount?.let { a -> customFixed()?.let { a - it.values.sum() } }

    // ---- Exact / Percent leftovers ----

    private fun textFor(m: SplitMode) = if (m == SplitMode.PERCENT) percentText else exactText

    /** Paise (Exact) or basis points (Percent) not yet given to anyone. */
    fun leftover(m: SplitMode): Long? {
        val target = if (m == SplitMode.PERCENT) 10_000L else amount ?: return null
        return textFor(m).parseAll(::calc)?.let { target - it.values.sum() }
    }

    fun picked(m: SplitMode, id: String) = leftoverPick[id] ?: textFor(m)[id].isNullOrBlank()

    /** Shares what's left equally among the picked people, adding to what they already have. */
    fun fillLeftover(m: SplitMode) {
        val left = leftover(m)?.takeIf { it > 0 } ?: return
        val who = memberIds.filter { picked(m, it) }.ifEmpty { return }
        val text = textFor(m)
        distribute(left, who.associateWith { 1L }).forEach { (id, add) ->
            val old = text[id].orEmpty()
            // Keep a typed sum visible: "250+80" becomes "250+80+45.50" rather than one number.
            text[id] = when {
                old.isBlank() -> Money.plain(add)
                Calc.isExpression(old) -> "$old+${Money.plain(add)}"
                else -> Money.plain((calc(old) ?: 0L) + add)
            }
        }
        leftoverPick.clear()
    }

    fun clearAll(m: SplitMode) { textFor(m).clear(); leftoverPick.clear() }

    fun evenly(m: SplitMode) {
        val total = (if (m == SplitMode.PERCENT) 10_000L else amount) ?: return
        val text = textFor(m)
        text.clear(); leftoverPick.clear()
        distribute(total, memberIds.associateWith { 1L }).forEach { (id, v) -> text[id] = Money.plain(v) }
    }

    fun payers(): Map<String, Long>? =
        if (!multiPayer) amount?.let { mapOf(singlePayer to it) }
        else payerText.parseAll(::calc)?.filterValues { it > 0 }

    /** Sums people typed (not plain numbers), kept so the details screen can show them. */
    private fun exprsOf(text: Map<String, String>) =
        text.filter { (k, v) -> k in memberIds && Calc.isExpression(v) }.mapValues { it.value.trim() }.ifEmpty { null }

    /** Who soaks up the paise when rounding: the payer (or the one who paid most). */
    fun roundPayer(): String = if (!multiPayer) singlePayer else payers()?.maxByOrNull { it.value }?.key ?: singlePayer

    fun spec(): SplitSpec? = if (billMode) {
        (billShares(billItems()) as? SplitResult.Ok)?.let { SplitSpec.Exact(it.shares, items = billItems()) }
    } else when (mode) {
        SplitMode.EQUAL -> SplitSpec.Equal(memberIds.filter { included[it] == true })
        SplitMode.CUSTOM -> customFixed()?.let { f ->
            val shares = (customShares(amount ?: 0L, f, restIds()) as? SplitResult.Ok)?.shares.orEmpty()
            SplitSpec.Exact(shares, f, restIds(), exprsOf(customText))
        }
        SplitMode.EXACT -> exactText.parseAll(::calc)?.let { SplitSpec.Exact(it.filterValues { v -> v > 0 }, exprs = exprsOf(exactText)) }
        SplitMode.PERCENT -> percentText.parseAll(::calc)?.let { SplitSpec.Percent(it.filterValues { v -> v > 0 }) }
        SplitMode.SHARES -> sharesText.parseAll { it.toLongOrNull() }?.let { SplitSpec.Shares(it.filterValues { v -> v > 0 }) }
    }

    fun splitResult(): SplitResult {
        val raw = rawResult()
        val a = amount ?: return raw
        return if (roundOff && raw is SplitResult.Ok) SplitResult.Ok(roundShares(raw.shares, a, roundPayer())) else raw
    }

    /** The split before any rounding. */
    fun rawResult(): SplitResult {
        if (billMode) return billShares(billItems())
        val a = amount?.takeIf { it > 0 } ?: return SplitResult.Error("Enter an amount")
        if (mode == SplitMode.CUSTOM) {
            val f = customFixed() ?: return SplitResult.Error("Check the numbers you typed")
            return customShares(a, f, restIds())
        }
        val s = spec() ?: return SplitResult.Error("Check the numbers you typed")
        return s.computeShares(a)
    }

    fun payersError(): String? {
        val a = amount ?: return null
        val p = payers() ?: return "Check the paid amounts"
        if (p.isEmpty()) return "Enter who paid how much"
        val diff = a - p.values.sum()
        return when {
            diff > 0 -> "Paid amounts are ${Money.format(diff)} short of the total"
            diff < 0 -> "Paid amounts are ${Money.format(-diff)} over the total"
            else -> null
        }
    }

    fun error(): String? = when {
        billMode && billLines.isEmpty() -> "Add an item"
        billMode && (splitResult() as? SplitResult.Error) != null -> (splitResult() as SplitResult.Error).message
        description.isBlank() -> "Add a description"
        amount == null || amount == 0L -> "Enter an amount"
        payersError() != null -> payersError()
        else -> (splitResult() as? SplitResult.Error)?.message
    }

    fun toData(): ExpenseData {
        // Rounded splits are saved as the final amounts (so every phone agrees) plus the split as entered.
        val split = if (roundOff) SplitSpec.Exact((splitResult() as SplitResult.Ok).shares, base = spec()!!) else spec()!!
        return ExpenseData(
            description.trim(), amount!!, epochDay, category.name, notes.trim(), payers()!!, split,
            amountExpr = amountText.trim().takeIf { !billMode && Calc.isExpression(it) },
        )
    }

    fun startMultiPayer() {
        multiPayer = true
        if (payerText.values.all { it.isBlank() }) amount?.let { payerText[singlePayer] = Money.plain(it) }
    }
}

private enum class Page { MAIN, PAID_BY, SPLIT, BILL }

@Composable
fun ExpenseFormScreen(groupId: String, expenseId: String?, onDone: () -> Unit) {
    val app = LocalContext.current.app
    val state by app.repo.state.collectAsStateWithLifecycle()
    val me = app.repo.me
    val group = state.groups[groupId] ?: run { LaunchedEffect(Unit) { onDone() }; return }
    val existing = expenseId?.let { group.expenses[it] }

    val form = viewModel(key = "expense-$groupId-$expenseId") {
        // Active members, plus anyone already in this expense even if they were removed since.
        val ids = (group.activeMembers.map { it.id } +
            (existing?.data?.payers?.keys ?: emptySet()) + (existing?.shares?.keys ?: emptySet())).distinct()
        ExpenseFormModel(ids, me, existing?.data)
    }
    var page by rememberSaveable { mutableStateOf(Page.MAIN) }
    BackHandler(enabled = page != Page.MAIN) { page = Page.MAIN }
    val name = { id: String -> group.nameOf(id, me) }

    val haptics = LocalHapticFeedback.current
    val toaster = LocalToaster.current
    /** Saves straight from any page once everything's filled in. */
    val save = {
        if (existing == null) {
            val id = app.repo.addExpense(groupId, form.toData())
            toaster.show("Added \"${form.description.trim()}\"") { app.repo.deleteExpense(groupId, id) }
        } else {
            app.repo.editExpense(groupId, existing.id, form.toData())
            toaster.show("Changes saved")
        }
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        onDone()
    }
    val fullName = { id: String -> group.members[id]?.name ?: "?" }
    GlassScaffold(topBar = {
        when (page) {
            Page.MAIN -> BackTopBar(if (existing == null) "Add expense" else "Edit expense", onDone) {
                TextButton(enabled = form.error() == null, onClick = save) { Text("Save", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) }
            }
            Page.PAID_BY -> BackTopBar("Who paid?", { page = Page.MAIN })
            Page.SPLIT -> BackTopBar("Split", { page = Page.MAIN })
            Page.BILL -> BackTopBar("Itemised bill", { page = Page.MAIN })
        }
    }) { pad ->
        Column(Modifier.padding(pad)) {
            when (page) {
                Page.MAIN -> MainPage(form, group.name, name, onPaidBy = { page = Page.PAID_BY }, onSplit = { page = Page.SPLIT }, onBill = { page = Page.BILL })
                Page.PAID_BY -> PaidByPage(form, name, onDone = { page = Page.MAIN })
                Page.SPLIT -> SplitPage(form, name, avatar = { id -> Avatar(group.members[id]?.name ?: "?", 36, me = id == me) },
                    onDone = { if (form.error() == null) save() else page = Page.MAIN })
                Page.BILL -> BillPage(form, name, fullName, me, onSave = save, onDetails = { page = Page.MAIN })
            }
        }
    }
}

@Composable
private fun MainPage(form: ExpenseFormModel, groupName: String, name: (String) -> String, onPaidBy: () -> Unit, onSplit: () -> Unit, onBill: () -> Unit) {
    var categoryMenu by remember { mutableStateOf(false) }
    var datePicker by remember { mutableStateOf(false) }

    LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp)) {
        item {
            // What and how much: the two things every expense needs, biggest on screen.
            GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(16.dp)) {
                Text("In $groupName", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                // One total, or build it from the bill's items.
                Row(
                    Modifier.fillMaxWidth().clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)).padding(4.dp),
                ) {
                    listOf(false to "One amount", true to "Itemised bill").forEach { (bill, label) ->
                        val on = form.billMode == bill
                        Box(
                            Modifier.weight(1f).clip(CircleShape).background(if (on) MaterialTheme.colorScheme.surface else Color.Transparent)
                                .clickable {
                                    form.billMode = bill
                                    if (bill && form.billLines.isEmpty()) { form.addLine(); onBill() }
                                }
                                .heightIn(min = 40.dp)
                                .semantics { contentDescription = "$label${if (on) ", selected" else ""}" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                                color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        Box(
                            Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).clickable { categoryMenu = true }
                                .semantics { contentDescription = "Category: ${form.category.label}. Tap to change." },
                            contentAlignment = Alignment.Center,
                        ) { EmojiBadge(form.category.emoji, 56) }
                        DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }) {
                            Category.entries.forEach { c ->
                                DropdownMenuItem(text = { Text(c.label) }, leadingIcon = { IconTile(c.emoji, 28) }, onClick = { form.category = c; categoryMenu = false })
                            }
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        value = form.description, onValueChange = { form.description = it },
                        label = { Text("What was it for?") }, singleLine = true, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                }
                Spacer(Modifier.height(12.dp))
                if (form.billMode) {
                    // The total is the sum of the items; tap to open the bill.
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                            .clickable(onClick = onBill).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Bill total", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Money.format(form.billTotal() ?: 0L), style = MaterialTheme.typography.headlineSmall)
                            Text("${form.billLines.size} item${if (form.billLines.size == 1) "" else "s"} · ${form.billPeople().size} people",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("Edit bill", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Icon(AppIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.primary)
                    }
                } else MoneyField(
                    form.amountText, { form.amountText = it }, Modifier.fillMaxWidth(),
                    label = "Bill amount", large = true, showResult = true,
                )
            }
        }
        item {
            // How it's shared: tappable rows, each showing its current choice.
            GlassSection("Details") {
                ChoiceRow("Paid by", if (form.multiPayer) "Multiple people" else name(form.singlePayer), onPaidBy)
                RowDivider()
                if (form.billMode) ChoiceRow("Split", "By item", onBill)
                else ChoiceRow("Split", form.mode.label, onSplit)
                RowDivider()
                ChoiceRow("Date", fullDayLabel(form.epochDay)) { datePicker = true }
            }
        }
        item {
            GlassSection("Notes") {
                OutlinedTextField(
                    value = form.notes, onValueChange = { form.notes = it },
                    placeholder = { Text("Optional: who ordered what, bill number…") },
                    modifier = Modifier.fillMaxWidth().padding(8.dp), minLines = 2,
                )
            }
            val err = form.error()
            if (err != null && form.amountText.isNotBlank() && form.description.isNotBlank()) {
                Text(err, color = OweRed, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 6.dp, top = 12.dp))
            }
        }
    }

    if (datePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = form.epochDay * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { datePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { form.epochDay = it / 86_400_000L }
                    datePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { datePicker = false }) { Text("Cancel") } },
        ) { DatePicker(pickerState) }
    }
}

/** "Label ........ value >" row that opens a picker. */
@Composable
private fun ChoiceRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Text(value, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        Icon(AppIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PaidByPage(form: ExpenseFormModel, name: (String) -> String, onDone: () -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp)) {
        item {
            ListItem(
                modifier = Modifier.inGroup(0, 1),
                headlineContent = { Text("More than one person paid") },
                trailingContent = {
                    Switch(checked = form.multiPayer, onCheckedChange = { if (it) form.startMultiPayer() else form.multiPayer = false })
                },
            )
            Spacer(Modifier.height(16.dp))
        }
        itemsIndexed(form.memberIds) { i, id ->
            val row = Modifier.inGroup(i, form.memberIds.size)
            if (!form.multiPayer) {
                ListItem(
                    modifier = row.clickable { form.singlePayer = id; onDone() },
                    headlineContent = { Text(name(id)) },
                    leadingContent = { RadioButton(selected = form.singlePayer == id, onClick = { form.singlePayer = id; onDone() }) },
                )
            } else {
                ListItem(
                    modifier = row,
                    headlineContent = { Text(name(id)) },
                    trailingContent = {
                        MoneyField(form.payerText[id].orEmpty(), { form.payerText[id] = it }, Modifier.width(140.dp))
                    },
                )
            }
        }
        if (form.multiPayer) item {
            Column(Modifier.padding(16.dp)) {
                val err = form.payersError()
                Text(err ?: "Adds up to the total", color = if (err == null) OwedGreen else OweRed)
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Done", onDone, Modifier.fillMaxWidth(), enabled = err == null)
            }
        }
    }
}

@Composable
private fun SplitPage(form: ExpenseFormModel, name: (String) -> String, avatar: @Composable (String) -> Unit, onDone: () -> Unit) {
    val result = form.splitResult()
    val shares = (result as? SplitResult.Ok)?.shares.orEmpty()
    val haptics = LocalHapticFeedback.current
    val n = form.memberIds.size
    // Bulk changes (clear, fill evenly…) rewrite boxes: drop the keyboard first so it
    // can't send its old text back into the box it was editing.
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    fun bulk(action: () -> Unit) { focus.clearFocus(); action() }

    Column {
        // Mode picker: pills, the chosen one in lime. Custom sits right next to Equally.
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SplitMode.entries) { m ->
                ModePill(m.label, form.mode == m) {
                    if (form.mode != m) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    form.mode = m
                }
            }
        }
        Text(
            form.mode.hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp, 12.dp, 20.dp, 4.dp),
        )
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 16.dp)) {
            // Quick actions above the list.
            item {
                Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (form.mode) {
                        SplitMode.EQUAL -> {
                            val all = form.memberIds.all { form.included[it] == true }
                            SmallPill(if (all) "Untick all" else "Tick everyone") { bulk { form.memberIds.forEach { form.included[it] = !all } } }
                        }
                        SplitMode.CUSTOM -> SmallPill("Clear amounts") {
                            bulk { form.customText.clear(); form.memberIds.forEach { form.inRest[it] = true } }
                        }
                        SplitMode.EXACT, SplitMode.PERCENT -> {
                            SmallPill("Fill in evenly") { bulk { form.evenly(form.mode) } }
                            SmallPill("Clear") { bulk { form.clearAll(form.mode) } }
                        }
                        SplitMode.SHARES -> SmallPill("Reset to 1 each") { bulk { form.memberIds.forEach { form.sharesText[it] = "1" } } }
                    }
                }
            }
            itemsIndexed(form.memberIds) { i, id ->
                val share = shares[id] ?: 0L
                Column(Modifier.inGroup(i, n)) {
                    when (form.mode) {
                        SplitMode.EQUAL -> {
                            val on = form.included[id] == true
                            PersonRow(name(id), { avatar(id) }, if (on) Money.format(share) else "Not in this",
                                onClick = { form.included[id] = !on }) {
                                Checkbox(checked = on, onCheckedChange = { form.included[id] = it })
                            }
                        }
                        SplitMode.CUSTOM -> {
                            val fixed = Calc.paise(form.customText[id].orEmpty(), lenient = true) ?: 0L
                            val rest = form.inRest[id] == true
                            val line = if (result !is SplitResult.Ok) {
                                if (fixed > 0) "Fixed ${Money.format(fixed)}" else if (rest) "Equal share" else "Not in this"
                            } else when {
                                fixed > 0 && rest -> "${Money.format(fixed)} + equal share = ${Money.format(share)}"
                                fixed > 0 -> "Fixed amount"
                                rest -> "Equal share · ${Money.format(share)}"
                                else -> "Not in this"
                            }
                            PersonRow(name(id), { avatar(id) }, line) {
                                MoneyField(form.customText[id].orEmpty(), { form.setCustom(id, it) }, Modifier.width(140.dp),
                                    placeholder = if (rest && result is SplitResult.Ok) Money.plain(share) else "0")
                            }
                        }
                        SplitMode.EXACT -> PersonRow(name(id), { avatar(id) }, null) {
                            MoneyField(form.exactText[id].orEmpty(), { form.exactText[id] = it; form.leftoverPick.remove(id) }, Modifier.width(140.dp), placeholder = "0")
                        }
                        SplitMode.PERCENT -> PersonRow(name(id), { avatar(id) }, Money.format(share)) {
                            MoneyField(form.percentText[id].orEmpty(), { form.percentText[id] = it; form.leftoverPick.remove(id) }, Modifier.width(116.dp),
                                prefix = "", suffix = "%", placeholder = "0")
                        }
                        SplitMode.SHARES -> {
                            val v = form.sharesText[id]?.toLongOrNull() ?: 0L
                            PersonRow(name(id), { avatar(id) }, if (v > 0) Money.format(share) else "Not in this") {
                                Stepper(v, onChange = { form.sharesText[id] = it.toString() })
                            }
                        }
                    }
                    if (i < n - 1) RowDivider(start = 64.dp)
                }
            }
            // What's left over, and who it goes to.
            item {
                when (form.mode) {
                    SplitMode.CUSTOM -> CustomRestCard(form, name)
                    SplitMode.EXACT, SplitMode.PERCENT -> LeftoverCard(form, form.mode, name)
                    else -> {}
                }
            }
        }
        // While typing, the key bar shows the running total; the list gets the room.
        val typing = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
        if (!typing) Box(Modifier.padding(16.dp)) {
            GlassCard(Modifier.fillMaxWidth(), tint = MaterialTheme.colorScheme.surfaceContainerHigh, padding = PaddingValues(16.dp)) {
                // Round-off: keeps the raw paise by default; one tap for whole rupees.
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { form.roundOff = !form.roundOff }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Round to whole ₹", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (form.roundOff) "Leftover paise go to ${name(form.roundPayer()).let { if (it == "You") "you" else it }}, who paid"
                            else "Off: shares keep their paise",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = form.roundOff, onCheckedChange = { form.roundOff = it })
                }
                Spacer(Modifier.height(10.dp))
                val ok = result is SplitResult.Ok
                Text(
                    when {
                        !ok -> (result as SplitResult.Error).message
                        else -> "Adds up to ${form.amount?.let { Money.format(it) }}"
                    },
                    color = if (ok) OwedGreen else OweRed, fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(12.dp))
                PrimaryButton(if (form.error() == null) "Save expense" else "Done", onDone, Modifier.fillMaxWidth(), enabled = ok)
            }
        }
    }
}

/** Custom: "₹X left, split equally among …" with a chip per person. */
@Composable
private fun CustomRestCard(form: ExpenseFormModel, name: (String) -> String) {
    val left = form.customLeft()
    GlassCard(Modifier.fillMaxWidth().padding(top = 16.dp), padding = PaddingValues(16.dp)) {
        Text(
            when {
                left == null -> "What's left"
                left < 0 -> "Fixed amounts are ${Money.format(-left)} over the total"
                else -> "${Money.format(left)} left to split equally"
            },
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            color = if ((left ?: 0) < 0) OweRed else MaterialTheme.colorScheme.onSurface,
        )
        Text("Split it among:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
        PersonChips(form.memberIds, name, selected = { form.inRest[it] == true }, onToggle = { form.inRest[it] = form.inRest[it] != true })
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallPill("Everyone") { form.memberIds.forEach { form.inRest[it] = true } }
            SmallPill("Only people without an amount") {
                form.memberIds.forEach { form.inRest[it] = form.customText[it].isNullOrBlank() }
            }
        }
    }
}

/** Exact / Percent: shows what's unassigned and splits it among the people picked in one tap. */
@Composable
private fun LeftoverCard(form: ExpenseFormModel, m: SplitMode, name: (String) -> String) {
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val left = form.leftover(m) ?: return
    if (left == 0L) return
    val fmt = { v: Long -> if (m == SplitMode.PERCENT) "${Money.plain(v)}%" else Money.format(v) }
    GlassCard(Modifier.fillMaxWidth().padding(top = 16.dp), padding = PaddingValues(16.dp)) {
        if (left < 0) {
            Text("${fmt(-left)} over. Lower someone's amount.", color = OweRed, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            return@GlassCard
        }
        Text("${fmt(left)} not assigned yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("Split it equally among:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
        PersonChips(form.memberIds, name, selected = { form.picked(m, it) }, onToggle = { form.leftoverPick[it] = !form.picked(m, it) })
        val count = form.memberIds.count { form.picked(m, it) }
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            if (count == 0) "Pick someone" else "Split ${fmt(left)} between $count",
            { focus.clearFocus(); form.fillLeftover(m) }, Modifier.fillMaxWidth(), enabled = count > 0,
        )
    }
}

@Composable
private fun PersonChips(ids: List<String>, name: (String) -> String, selected: (String) -> Boolean, onToggle: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ids.forEach { id ->
            val on = selected(id)
            Row(
                Modifier.clip(CircleShape)
                    .background(if (on) Accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                    .clickable { onToggle(id) }
                    .heightIn(min = 40.dp).padding(horizontal = 14.dp)
                    .semantics { contentDescription = "${name(id)}, ${if (on) "included" else "not included"}" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (on) { Icon(AppIcons.Check, null, Modifier.size(16.dp), tint = OnAccent); Spacer(Modifier.width(6.dp)) }
                Text(name(id), color = if (on) OnAccent else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun PersonRow(
    title: String, avatar: @Composable () -> Unit, line: String?,
    onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        avatar()
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
            line?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2) }
        }
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}

@Composable
private fun Stepper(value: Long, onChange: (Long) -> Unit) {
    Row(
        Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepButton("−", "Fewer shares", enabled = value > 0) { onChange(value - 1) }
        Text("$value", Modifier.width(32.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        StepButton("+", "More shares", enabled = value < 99) { onChange(value + 1) }
    }
}

@Composable
private fun StepButton(label: String, desc: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
    }
}

@Composable
private fun ModePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.pressable(true, onClick).clip(CircleShape)
            .background(if (selected) Accent else Panel)
            .heightIn(min = 42.dp).padding(horizontal = 18.dp)
            .semantics { contentDescription = "$label split${if (selected) ", selected" else ""}" },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (selected) OnAccent else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun SmallPill(label: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
            .clickable(onClick = onClick).heightIn(min = 36.dp).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
    }
}
