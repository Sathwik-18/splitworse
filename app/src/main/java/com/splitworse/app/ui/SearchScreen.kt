@file:OptIn(ExperimentalMaterial3Api::class)

package com.splitworse.app.ui

import com.splitworse.app.ui.theme.*

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.lazy.itemsIndexed
import com.splitworse.app.ui.theme.inGroup
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splitworse.app.app
import com.splitworse.app.data.AppState
import com.splitworse.app.domain.Category
import com.splitworse.app.domain.Expense
import com.splitworse.app.domain.Group
import com.splitworse.app.domain.Money

data class SearchHit(val group: Group, val expense: Expense)

/**
 * Every word must match somewhere: description, notes, category, group name,
 * the amount ("1200") or a person involved. Newest first.
 */
fun search(state: AppState, query: String, me: String): List<SearchHit> {
    val words = query.lowercase().split(" ").filter { it.isNotBlank() }
    if (words.isEmpty()) return emptyList()
    return state.groups.values.filter { !it.deleted }.flatMap { g ->
        g.activeExpenses.filter { e ->
            val people = (e.data.payers.keys + e.shares.keys).joinToString(" ") { g.nameOf(it, me) }
            val hay = listOf(
                e.data.description, e.data.notes, Category.of(e.data.category).label, g.name, people,
                Money.plain(e.data.amount), Money.format(e.data.amount),
            ).joinToString(" ").lowercase()
            words.all { it in hay }
        }.map { SearchHit(g, it) }
    }.sortedWith(compareByDescending<SearchHit> { it.expense.data.epochDay }.thenByDescending { it.expense.createdAt })
}

@Composable
fun SearchScreen(onBack: (() -> Unit)?, onOpenExpense: (String, String) -> Unit) {
    val app = LocalContext.current.app
    val state by app.repo.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val hits = remember(state, query) { search(state, query, app.repo.me) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    GlassScaffold(topBar = { BackTopBar("Search", onBack) }) { pad ->
        LazyColumn(contentPadding = pad.inset(16.dp, 4.dp, 16.dp, 32.dp)) {
            item {
                OutlinedTextField(
                    query, { query = it },
                    Modifier.fillMaxWidth().padding(bottom = 12.dp).focusRequester(focus),
                    placeholder = { Text("e.g. dinner, Ravi, cab goa, 1200") }, singleLine = true,
                )
            }
            if (query.isNotBlank() && hits.isEmpty()) item {
                Text("No expenses match \"$query\". Try a name, an amount or part of a description.", Modifier.padding(8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (hits.isNotEmpty()) item {
                val total = hits.sumOf { it.expense.data.amount }
                Text(
                    "${hits.size} ${if (hits.size == 1) "expense" else "expenses"} · ${Money.format(total)}",
                    Modifier.padding(start = 6.dp, bottom = 8.dp), style = MaterialTheme.typography.labelLarge,
                )
            }
            itemsIndexed(hits, key = { _, h -> h.expense.id }) { i, h ->
                ListItem(
                    modifier = Modifier.inGroup(i, hits.size).clickable { onOpenExpense(h.group.id, h.expense.id) },
                    leadingContent = { EmojiBadge(Category.of(h.expense.data.category).emoji, 40) },
                    headlineContent = { Text(h.expense.data.description, fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("${h.group.name} · ${fullDayLabel(h.expense.data.epochDay)}") },
                    trailingContent = { Text(Money.format(h.expense.data.amount), style = MaterialTheme.typography.bodyLarge) },
                )
            }
        }
    }
}
