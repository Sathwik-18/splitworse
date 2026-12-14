@file:OptIn(ExperimentalMaterial3Api::class)

package com.splitworse.app.ui

import com.splitworse.app.ui.theme.*

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.itemsIndexed
import com.splitworse.app.ui.theme.inGroup
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splitworse.app.SplitworseApp
import com.splitworse.app.app
import com.splitworse.app.domain.Activity
import com.splitworse.app.domain.describe
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val whenFmt = DateTimeFormatter.ofPattern("d MMM, h:mm a")

/** Newest first, across all groups (deleted groups and groups you left included). */
fun SplitworseApp.activities(limit: Int = 300): List<Activity> {
    val state = repo.state.value
    return repo.allOps().asReversed().asSequence()
        .mapNotNull { op -> state.groups[op.groupId]?.let { describe(op, it, repo.me) } }
        .take(limit)
        .toList()
}

/** Others' activity you haven't looked at yet. */
fun SplitworseApp.unreadCount(): Int {
    val seen = profile.activitySeenAt
    return activities(100).count { it.author != repo.me && it.millis > seen }
}

@Composable
fun ActivityScreen(onBack: (() -> Unit)?, onOpenExpense: (groupId: String, expenseId: String) -> Unit, onOpenGroup: (String) -> Unit) {
    val app = LocalContext.current.app
    val state by app.repo.state.collectAsStateWithLifecycle()
    val seenBefore = remember { app.profile.activitySeenAt }
    val items = remember(state) { app.activities() }

    // Everything on screen counts as read once you leave.
    DisposableEffect(Unit) { onDispose { app.profile.activitySeenAt = System.currentTimeMillis() } }

    GlassScaffold(topBar = { BackTopBar("Activity", onBack) }) { pad ->
        LazyColumn(contentPadding = pad.inset(16.dp, 4.dp, 16.dp, 32.dp)) {
            if (items.isEmpty()) item {
                Text(
                    "Nothing yet. When anyone adds, edits or settles an expense in your groups, it shows up here.",
                    Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            itemsIndexed(items, key = { _, a -> a.opId }) { i, a ->
                val unread = a.author != app.repo.me && a.millis > seenBefore
                val deleted = state.groups[a.groupId]?.expenses?.get(a.expenseId)?.deleted == true
                Column(Modifier.inGroup(i, items.size)) {
                ListItem(
                    modifier = Modifier
                        .clickable {
                            if (a.expenseId != null && state.groups[a.groupId]?.expenses?.containsKey(a.expenseId) == true) onOpenExpense(a.groupId, a.expenseId)
                            else onOpenGroup(a.groupId)
                        }
                        .then(if (unread) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)) else Modifier),
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    leadingContent = { EmojiBadge(a.emoji, 40) },
                    headlineContent = { Text(a.text, fontWeight = if (unread) FontWeight.SemiBold else null) },
                    supportingContent = {
                        Text(
                            a.groupName + " · " + Instant.ofEpochMilli(a.millis).atZone(ZoneId.systemDefault()).format(whenFmt) +
                                if (deleted) " · deleted" else "",
                        )
                    },
                )
                if (i < items.lastIndex) RowDivider(72.dp)
                }
            }
        }
    }
}
