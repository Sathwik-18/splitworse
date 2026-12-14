@file:OptIn(ExperimentalMaterial3Api::class)

package com.splitworse.app.ui

import com.splitworse.app.ui.theme.*

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import com.splitworse.app.ui.theme.GlassIconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import com.splitworse.app.domain.Group
import com.splitworse.app.domain.Money
import com.splitworse.app.ui.theme.OweRed
import com.splitworse.app.ui.theme.OwedGreen
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** "You" for the current user, otherwise the member's name. */
fun Group.nameOf(id: String, me: String): String = if (id == me) "You" else members[id]?.name ?: "Someone"

/** Same as [nameOf] but lower-case "you", for the middle of a sentence ("Ravi paid you"). */
fun Group.nameIn(id: String, me: String): String = if (id == me) "you" else nameOf(id, me)

/** Green "you are owed ₹X", red "you owe ₹X", or grey "settled up". */
@Composable
fun youStatus(net: Long, settledText: String = "settled up"): Pair<String, Color> = when {
    net > 0 -> "you are owed ${Money.format(net)}" to OwedGreen
    net < 0 -> "you owe ${Money.format(-net)}" to OweRed
    else -> settledText to MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
fun amountColor(paise: Long): Color = when {
    paise > 0 -> OwedGreen
    paise < 0 -> OweRed
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

private val dayFmt = DateTimeFormatter.ofPattern("d MMM")
private val fullDayFmt = DateTimeFormatter.ofPattern("d MMM yyyy")
private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy")

fun dayLabel(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(dayFmt)
fun fullDayLabel(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(fullDayFmt)
fun monthLabel(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(monthFmt)

@Composable
fun BackTopBar(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) {
    CenterAlignedTopAppBar(
        title = {
            androidx.compose.animation.Crossfade(title, label = "title") {
                Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            }
        },
        navigationIcon = {
            if (onBack != null) Box(Modifier.padding(start = 8.dp)) {
                GlassIconButton(AppIcons.Back, "Back", onBack)
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent),
        windowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    )
}

/**
 * Text field for rupee amounts. It's also a calculator: type "250+80+45.5" and it works out
 * the total (see [Calc]). While it's focused, the key bar above the keyboard ([CalcBar])
 * offers + and − and "=". With [showResult] the live total shows under the field.
 */
@Composable
fun MoneyField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    prefix: String = "₹",
    suffix: String? = null,
    placeholder: String? = null,
    large: Boolean = false,
    showResult: Boolean = false,
) {
    val bar = LocalCalcBar.current
    var tfv by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length)))
    }
    // Someone else changed the text (e.g. "Fill in evenly"): take it, cursor at the end.
    if (tfv.text != value) tfv = androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))
    val change by androidx.compose.runtime.rememberUpdatedState(onValueChange)
    val target = androidx.compose.runtime.remember {
        CalcTarget(
            text = { tfv.text },
            insert = { key ->
                val t = tfv
                val raw = t.text.replaceRange(t.selection.min, t.selection.max, key)
                val clean = com.splitworse.app.domain.Calc.cleanInput(raw)
                tfv = androidx.compose.ui.text.input.TextFieldValue(clean, androidx.compose.ui.text.TextRange((t.selection.min + key.length).coerceAtMost(clean.length)))
                change(clean)
            },
            equals = {
                com.splitworse.app.domain.Calc.paise(tfv.text, lenient = true)?.let {
                    val v = com.splitworse.app.domain.Money.plain(it)
                    tfv = androidx.compose.ui.text.input.TextFieldValue(v, androidx.compose.ui.text.TextRange(v.length))
                    change(v)
                }
            },
            percentMode = suffix == "%",
        )
    }
    val style = if (large) MaterialTheme.typography.headlineSmall else androidx.compose.material3.LocalTextStyle.current
    val result = if (com.splitworse.app.domain.Calc.isExpression(tfv.text)) com.splitworse.app.domain.Calc.paise(tfv.text, lenient = true) else null
    OutlinedTextField(
        value = tfv,
        placeholder = placeholder?.let { { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)) } },
        onValueChange = { new ->
            val clean = com.splitworse.app.domain.Calc.cleanInput(new.text)
            tfv = if (clean == new.text) new else new.copy(text = clean, selection = androidx.compose.ui.text.TextRange(clean.length))
            change(clean)
        },
        modifier = modifier.onFocusChanged { if (it.isFocused) bar.target = target else if (bar.target === target) bar.target = null },
        label = label?.let { { Text(it) } },
        prefix = { Text(prefix, style = style) },
        suffix = suffix?.let { { Text(it) } },
        textStyle = style,
        singleLine = true,
        supportingText = if (showResult && result != null) {
            { Text("= ${com.splitworse.app.domain.Money.format(result)}", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
        } else null,
        // ✓ on the keyboard jumps to the next box (next person), so a bill is typed top to bottom.
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = androidx.compose.ui.text.input.ImeAction.Next),
    )
}

/** The amount box that currently has the keyboard, as seen by the key bar. */
class CalcTarget(val text: () -> String, val insert: (String) -> Unit, val equals: () -> Unit, val percentMode: Boolean)

class CalcBarState { var target by androidx.compose.runtime.mutableStateOf<CalcTarget?>(null) }

val LocalCalcBar = androidx.compose.runtime.staticCompositionLocalOf { CalcBarState() }

/**
 * Sits on top of the keyboard while an amount box is focused: the maths keys phone number
 * pads don't have, plus the running total and "=" to turn the sum into the number.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun CalcBar(state: CalcBarState, modifier: Modifier = Modifier) {
    val t = state.target
    val imeOpen = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    androidx.compose.animation.AnimatedVisibility(
        t != null && imeOpen, modifier,
        enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { it },
        exit = androidx.compose.animation.fadeOut(),
    ) {
        val target = t ?: return@AnimatedVisibility
        val text = target.text()
        val sum = if (com.splitworse.app.domain.Calc.isExpression(text)) com.splitworse.app.domain.Calc.paise(text, lenient = true) else null
        val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
        Column(Modifier.fillMaxWidth().imePadding().background(com.splitworse.app.ui.theme.Panel)) {
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                // Just + and −: add an item to someone's amount, or take one off.
                listOf("+" to "Add", "−" to "Subtract").forEach { (k, desc) ->
                    Box(
                        Modifier.padding(end = 8.dp).size(width = 64.dp, height = 44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                            .clickable { haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); target.insert(k) }
                            .semantics { contentDescription = desc },
                        contentAlignment = Alignment.Center,
                    ) { Text(k, style = MaterialTheme.typography.headlineSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) }
                }
                Spacer(Modifier.weight(1f))
                val ok = sum != null
                Box(
                    Modifier.height(44.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (ok) com.splitworse.app.ui.theme.Accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                        .clickable(enabled = ok) { haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm); target.equals() }
                        .padding(horizontal = 18.dp)
                        .semantics { contentDescription = if (ok) "Equals ${com.splitworse.app.domain.Money.format(sum!!)}" else "Equals" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (sum == null) "= total" else "= " + if (target.percentMode) com.splitworse.app.domain.Money.plain(sum) + "%" else com.splitworse.app.domain.Money.format(sum),
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (ok) com.splitworse.app.ui.theme.OnAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Scaffold padding (top bar height) plus screen margins plus room for the gesture bar. */
@Composable
fun androidx.compose.foundation.layout.PaddingValues.inset(
    start: androidx.compose.ui.unit.Dp, top: androidx.compose.ui.unit.Dp,
    end: androidx.compose.ui.unit.Dp, bottom: androidx.compose.ui.unit.Dp,
) = androidx.compose.foundation.layout.PaddingValues(
    start, calculateTopPadding() + top, end,
    bottom + LocalBottomBar.current +
        androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
)
