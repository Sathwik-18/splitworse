@file:OptIn(ExperimentalMaterial3Api::class)

package com.splitworse.app.ui

import com.splitworse.app.ui.theme.*

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splitworse.app.app
import com.splitworse.app.domain.Category
import com.splitworse.app.domain.Group
import com.splitworse.app.domain.Money
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Distinct colours for chart slices; they repeat after 8. */
private val Palette = listOf(
    Color(0xFF6366F1), Color(0xFF14B8A6), Color(0xFFF97316), Color(0xFFA855F7),
    Color(0xFFF59E0B), Color(0xFF0EA5E9), Color(0xFF84CC16), Color(0xFFEC4899),
)

data class Slice(val label: String, val amount: Long, val emoji: String? = null)

/** Spending by category, biggest first. */
fun Group.byCategory(): List<Slice> = activeExpenses.groupBy { Category.of(it.data.category) }
    .map { (c, es) -> Slice(c.label, es.sumOf { it.data.amount }, c.emoji) }
    .sortedByDescending { it.amount }

/** Per day for short trips (≤ 31 days of expenses), otherwise per month. */
fun Group.overTime(): List<Slice> {
    val days = activeExpenses.map { it.data.epochDay }
    if (days.isEmpty()) return emptyList()
    val perDay = days.max() - days.min() < 31
    val fmt = DateTimeFormatter.ofPattern(if (perDay) "d MMM" else "MMM yy")
    val buckets = activeExpenses.groupBy {
        val d = LocalDate.ofEpochDay(it.data.epochDay)
        if (perDay) d else d.withDayOfMonth(1)
    }
    val start = buckets.keys.min()
    val end = buckets.keys.max()
    return generateSequence(start) { if (perDay) it.plusDays(1) else it.plusMonths(1) }
        .takeWhile { !it.isAfter(end) }
        .map { d -> Slice(d.format(fmt), buckets[d]?.sumOf { it.data.amount } ?: 0L) }
        .toList()
}

@Composable
fun ChartsScreen(groupId: String, onBack: () -> Unit) {
    val app = LocalContext.current.app
    val state by app.repo.state.collectAsStateWithLifecycle()
    val me = app.repo.me
    val group = state.groups[groupId] ?: run { LaunchedEffect(Unit) { onBack() }; return }
    var personMode by rememberSaveable { mutableIntStateOf(0) } // 0 = spent on (shares), 1 = paid

    val total = group.activeExpenses.sumOf { it.data.amount }
    val categories = group.byCategory()
    val timeline = group.overTime()
    val people = group.activeExpenses.flatMap { e -> (if (personMode == 0) e.shares else e.data.payers).entries }
        .groupBy({ it.key }, { it.value })
        .map { (id, v) -> Slice(group.nameOf(id, me), v.sum()) }
        .sortedByDescending { it.amount }

    GlassScaffold(topBar = { BackTopBar("Charts · ${group.name}", onBack) }) { pad ->
        LazyColumn(contentPadding = pad.inset(16.dp, 16.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Text("Total spent", style = MaterialTheme.typography.labelLarge)
                Text(Money.format(total), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                val mine = group.activeExpenses.sumOf { it.shares[me] ?: 0L }
                Text("Your share: ${Money.format(mine)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (total == 0L) item { Text("Add some expenses to see charts.") }
            else {
                item { ChartCard("By category") { Donut(categories) } }
                item {
                    ChartCard("By person") {
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            listOf("Spent on", "Paid").forEachIndexed { i, label ->
                                SegmentedButton(
                                    selected = personMode == i, onClick = { personMode = i },
                                    shape = SegmentedButtonDefaults.itemShape(i, 2),
                                ) { Text(label) }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Bars(people)
                    }
                }
                if (timeline.size > 1) item { ChartCard("Over time") { Columns(timeline) } }
            }
        }
    }
}

@Composable
private fun ChartCard(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun Donut(slices: List<Slice>) {
    val total = slices.sumOf { it.amount }.toFloat()
    // Each category keeps the colour of its icon tile everywhere in the app.
    val colors = slices.mapIndexed { i, s -> s.emoji?.let { tileFor(it)?.color } ?: Palette[i % Palette.size] }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(140.dp)) {
            val stroke = size.minDimension * 0.22f
            val inset = stroke / 2
            var start = -90f
            slices.forEachIndexed { i, s ->
                val sweep = 360f * s.amount / total
                drawArc(
                    colors[i], start, sweep, useCenter = false,
                    topLeft = Offset(inset, inset), size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(stroke),
                )
                start += sweep
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            slices.forEachIndexed { i, s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (s.emoji != null) IconTile(s.emoji, 24) else Box(Modifier.size(10.dp).background(colors[i], CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(s.label, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "${Money.format(s.amount)} · ${(100 * s.amount / total).toInt()}%",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Bars(slices: List<Slice>) {
    val max = (slices.maxOfOrNull { it.amount } ?: 1L).coerceAtLeast(1L)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        slices.forEachIndexed { i, s ->
            Column {
                Row {
                    Text(s.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(Money.format(s.amount), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    Modifier.fillMaxWidth(s.amount.toFloat() / max).height(10.dp)
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(5.dp)),
                )
            }
        }
    }
}

@Composable
private fun Columns(slices: List<Slice>) {
    val max = (slices.maxOfOrNull { it.amount } ?: 1L).coerceAtLeast(1L)
    val peak = slices.maxBy { it.amount }
    Text("Highest: ${peak.label} · ${Money.format(peak.amount)}", style = MaterialTheme.typography.bodySmall)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().height(140.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
        slices.forEach { s ->
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                Box(
                    Modifier.fillMaxWidth().fillMaxHeight((s.amount.toFloat() / max).coerceAtLeast(0.01f))
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
                )
            }
        }
    }
    Row(Modifier.fillMaxWidth()) {
        Text(slices.first().label, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
        Text(slices.last().label, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.End)
    }
}
