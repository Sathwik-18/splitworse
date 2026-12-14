@file:OptIn(ExperimentalMaterial3Api::class)

package com.splitworse.app.ui

import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.width

import com.splitworse.app.ui.theme.*

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splitworse.app.app
import com.splitworse.app.data.Notifier
import com.splitworse.app.data.UpdateCheck
import com.splitworse.app.data.UpdateInfo
import com.splitworse.app.domain.Group
import com.splitworse.app.domain.GroupType
import com.splitworse.app.domain.Money
import com.splitworse.app.ui.theme.GlassCard
import com.splitworse.app.ui.theme.GlassIconButton
import com.splitworse.app.ui.theme.GlassPill
import com.splitworse.app.ui.theme.Indigo
import com.splitworse.app.ui.theme.OweRed
import com.splitworse.app.ui.theme.OwedGreen
import com.splitworse.app.ui.theme.glass
import com.splitworse.app.ui.theme.groupedShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import java.time.LocalDate
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.graphics.vector.ImageVector
import java.time.format.DateTimeFormatter
/** First launch: ask for the name your friends will see. */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val app = LocalContext.current.app
    var name by rememberSaveable { mutableStateOf("") }
    GlassScaffold { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text("👋", fontSize = 56.sp)
            Spacer(Modifier.height(12.dp))
            Text("What should friends call you?", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text("This name shows up in your groups. You can change it later.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(28.dp))
            GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Your name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(20.dp))
            PrimaryButton(
                "Get started",
                onClick = { app.profile.name = name.trim(); onDone() },
                enabled = name.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Home: big title, overall balance card, and the list of groups. */
@Composable
fun GroupsScreen(
    onOpenGroup: (String) -> Unit,
    onNewGroup: () -> Unit,
    onJoin: () -> Unit,
) {
    val app = LocalContext.current.app
    val state by app.repo.state.collectAsStateWithLifecycle()
    val me = app.repo.me
    val problem by app.sync.problem.collectAsStateWithLifecycle()
    var showDeleted by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    // Ask once for permission to show notifications (Android 13+).
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && !Notifier.canNotify(context)) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    // Update notice from config/app in Firestore.
    var update by remember { mutableStateOf<UpdateInfo?>(null) }
    val currentCode = remember { UpdateCheck.currentVersionCode(context) }
    LaunchedEffect(Unit) { update = UpdateCheck.fetch(app.db) }
    update?.takeIf { it.mustUpdate(currentCode) }?.let { u -> MustUpdateScreen(u); return }

    val power = remember { context.getSystemService(PowerManager::class.java) }
    var showBatteryTip by remember {
        mutableStateOf(!app.profile.batteryTipDismissed && !power.isIgnoringBatteryOptimizations(context.packageName))
    }
    var menuOpen by remember { mutableStateOf(false) }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val collapsed by remember { androidx.compose.runtime.derivedStateOf { list.firstVisibleItemIndex > 0 } }

    // Groups you left show with the deleted ones.
    val active = state.groups.values.filter { !it.deleted && it.members[me]?.removed != true }
    val groups = state.groups.values
        .filter { (it.deleted || it.members[me]?.removed == true) == showDeleted }
        .sortedByDescending { it.lastActivity() }
    val nets = active.map { it.nets()[me] ?: 0L }
    val total = nets.sum()
    val owedToMe = nets.filter { it > 0 }.sum()
    val iOwe = -nets.filter { it < 0 }.sum()
    val thisMonth = remember(state) {
        val now = LocalDate.now()
        val from = now.withDayOfMonth(1).toEpochDay()
        active.sumOf { g -> g.activeExpenses.filter { it.data.epochDay >= from }.sumOf { it.shares[me] ?: 0L } }
    }

    GlassScaffold(
        topBar = {
            Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).padding(start = 10.dp)) {
                    if (showDeleted) Text("Archive", style = MaterialTheme.typography.titleLarge)
                    else BrandLockup()
                }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box {
                            GlassIconButton(AppIcons.More, "More", onClick = { menuOpen = true })
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("Join a group") }, leadingIcon = { Icon(AppIcons.Scan, null) },
                                    onClick = { menuOpen = false; onJoin() },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (showDeleted) "Show my groups" else "Deleted & left groups") },
                                    leadingIcon = { Icon(AppIcons.Trash, null) },
                                    onClick = { showDeleted = !showDeleted; menuOpen = false },
                                )
                            }
                        }
                    }
            }
        },
    ) { pad ->
        val entrance = rememberEntrance()
        LazyColumn(
            state = list,
            contentPadding = pad.inset(16.dp, 8.dp, 16.dp, 120.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            item {
                Column(Modifier.riseIn(entrance, 0).padding(start = 4.dp, top = 4.dp, bottom = 18.dp)) {
                    Text(
                        if (showDeleted) "Archive" else "Hey, ${app.profile.name.trim().substringBefore(' ').ifBlank { "there" }}",
                        style = MaterialTheme.typography.headlineLarge,
                    )
                    Text(
                        if (showDeleted) "Groups you deleted or left" else "Here's where everyone stands.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            problem?.let { msg ->
                item { Banner(AppIcons.Warning, msg, tint = MaterialTheme.colorScheme.errorContainer) }
            }
            update?.takeIf { it.isNewer(currentCode) && !showDeleted }?.let { u ->
                item {
                    Banner(AppIcons.Info, "Update available: ${u.latestName}", u.notes, tint = MaterialTheme.colorScheme.tertiaryContainer) {
                        if (u.url.isNotBlank()) TextButton(onClick = { openUrl(context, u.url) }) { Text("Download") }
                    }
                }
            }
            if (!showDeleted && active.isNotEmpty()) item {
                Box(Modifier.riseIn(entrance, 1)) { BalanceHero(total, owedToMe, iOwe, thisMonth) }
            }
            item {
                Row(Modifier.riseIn(entrance, 2).fillMaxWidth().padding(start = 4.dp, top = 16.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (showDeleted) "Deleted & left" else "Groups",
                        style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f),
                    )
                    if (!showDeleted) GlassPill("Join", AppIcons.Scan, onJoin)
                    else GlassPill("Back", null, { showDeleted = false })
                }
            }
            if (groups.isEmpty()) item {
                GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(28.dp)) {
                    Icon(
                        if (showDeleted) AppIcons.Archive else AppIcons.People, null,
                        Modifier.size(40.dp).align(Alignment.CenterHorizontally), tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (showDeleted) "Nothing here" else "No groups yet",
                        style = MaterialTheme.typography.titleMedium, modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                    Text(
                        if (showDeleted) "Groups you delete or leave show up here, so you can restore them."
                        else "Start one for a trip, your flat or a dinner, or join a friend's group with their invite code.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                    if (!showDeleted) {
                        Spacer(Modifier.height(16.dp))
                        Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassPill("New group", AppIcons.Plus, onNewGroup)
                            GlassPill("Join with code", AppIcons.Scan, onJoin)
                        }
                    }
                }
            }
            itemsIndexed(groups, key = { _, g -> g.id }) { i, g ->
                GroupRow(g, me, first = i == 0, last = i == groups.lastIndex, modifier = Modifier.animateItem().riseIn(entrance, 3 + i)) { onOpenGroup(g.id) }
            }
            if (showBatteryTip && !showDeleted && state.groups.isNotEmpty()) item {
              Column(Modifier.riseIn(entrance, 3 + groups.size)) {
                Spacer(Modifier.height(20.dp))
                Banner(
                    AppIcons.Battery, "Get updates when the app is closed",
                    "Some phones (Xiaomi, Redmi, Oppo, Vivo…) stop background checks. In the settings that open, " +
                        "set Battery saver to \"No restrictions\" (and turn on Autostart if you see it).",
                ) {
                    TextButton(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                        )
                        app.profile.batteryTipDismissed = true; showBatteryTip = false
                    }) { Text("Open settings") }
                    TextButton(onClick = { app.profile.batteryTipDismissed = true; showBatteryTip = false }) { Text("Not now") }
                }
            }
              }
        }
    }
}

/** The ink card at the top of home: one big counting-up number, then the split. */
@Composable
private fun BalanceHero(total: Long, owedToMe: Long, iOwe: Long, thisMonth: Long) {
    // Count up from zero the first time it's shown, and animate any later change.
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val animated by animateFloatAsState(if (shown) total.toFloat() else 0f, tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "total")
    val value = animated.toLong()
    HeroCard(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Text("YOUR BALANCE", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.6f))
        Spacer(Modifier.height(6.dp))
        Text(
            when {
                total == 0L -> "All square"
                else -> (if (total > 0) "+" else "−") + Money.format(kotlin.math.abs(value))
            },
            style = MaterialTheme.typography.displayMedium,
            color = when { total > 0 -> Glow; total < 0 -> Coral; else -> Color.White },
            maxLines = 1,
        )
        Text(
            when {
                total > 0 -> "you're owed, across all your groups"
                total < 0 -> "you owe, across all your groups"
                else -> "Nobody owes anybody. Love that."
            },
            style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.72f),
        )
        if (owedToMe > 0 || iOwe > 0 || thisMonth > 0) {
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (owedToMe > 0) HeroChip("Owed to you", Money.format(owedToMe), Glow, Modifier.weight(1f))
                if (iOwe > 0) HeroChip("You owe", Money.format(iOwe), Coral, Modifier.weight(1f))
                if (thisMonth > 0) HeroChip("Spent in ${LocalDate.now().format(DateTimeFormatter.ofPattern("MMM"))}", Money.format(thisMonth), Color.White, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HeroChip(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.08f)).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = color, maxLines = 1)
    }
}

/** Label over amount, used side by side in the balance panel. */
@Composable
private fun Split(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, color = color, fontWeight = FontWeight.Bold)
    }
}

/** Glass notice with an emoji, title, optional details and action buttons. */
@Composable
fun Banner(icon: ImageVector, title: String, body: String = "", tint: Color? = null, actions: @Composable RowScope.() -> Unit = {}) {
    GlassCard(Modifier.fillMaxWidth().padding(bottom = 12.dp), tint = tint, padding = PaddingValues(16.dp)) {
        Row {
            Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                if (body.isNotBlank()) Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(content = actions)
            }
        }
    }
}

/** Shown instead of the app when your version is too old to sync safely. */
@Composable
private fun MustUpdateScreen(u: UpdateInfo) {
    val context = LocalContext.current
    GlassScaffold { pad ->
        Column(Modifier.padding(pad).fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text("🚀", fontSize = 56.sp)
            Spacer(Modifier.height(12.dp))
            Text("Please update Splitworse", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text("This version is too old to sync with your friends. Install ${u.latestName} to continue. Your data is safe.")
            if (u.notes.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(u.notes, style = MaterialTheme.typography.bodySmall) }
            Spacer(Modifier.height(20.dp))
            if (u.url.isNotBlank()) PrimaryButton("Download update", { openUrl(context, u.url) }, Modifier.fillMaxWidth())
        }
    }
}

fun openUrl(context: android.content.Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

private fun Group.lastActivity(): Long =
    maxOf(createdAt, expenses.values.maxOfOrNull { it.updatedAt } ?: 0L, payments.values.maxOfOrNull { it.createdAt } ?: 0L)

@Composable
private fun GroupRow(g: Group, me: String, first: Boolean, last: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val net = g.nets()[me] ?: 0L
    val (text, color) = youStatus(net, if (g.activeExpenses.isEmpty()) "no expenses yet" else "settled up")
    val people = g.members.values.count { !it.removed }
    Column(modifier.fillMaxWidth().glass(groupedShape(first, last)).clickable(onClick = onClick)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge(g.type.emoji)
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Text(g.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text("$people ${if (people == 1) "person" else "people"}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End) {
                if (net != 0L) {
                    Text(if (net > 0) "you're owed" else "you owe", color = color, style = MaterialTheme.typography.labelSmall)
                    Text(Money.format(kotlin.math.abs(net)), color = color, fontWeight = FontWeight.SemiBold)
                } else Text(text, color = color, style = MaterialTheme.typography.labelMedium)
            }
            Icon(AppIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!last) HorizontalDivider(Modifier.padding(start = 72.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Group type / category shown as a drawn icon on a coloured tile. */
@Composable
fun EmojiBadge(emoji: String, size: Int = 44) = IconTile(emoji, size)

/** Create a group: name, type, and the people in it (added by name for now). */
@Composable
fun NewGroupScreen(onBack: () -> Unit, onCreated: (String) -> Unit) {
    val app = LocalContext.current.app
    var name by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf(GroupType.TRIP) }
    var pending by rememberSaveable { mutableStateOf("") }
    val people = remember { mutableStateListOf<String>() }

    fun addPending() {
        if (pending.isNotBlank()) people += pending.trim()
        pending = ""
    }

    GlassScaffold(topBar = {
        BackTopBar("New group", onBack) {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    addPending()
                    val id = app.repo.createGroup(name, type.name, app.profile.name, people.toList())
                    if (app.profile.upi.isNotEmpty()) app.repo.setUpi(id, app.profile.upi)
                    onCreated(id)
                },
            ) { Text("Create") }
        }
    }) { pad ->
        LazyColumn(contentPadding = pad.inset(16.dp, 8.dp, 16.dp, 32.dp)) {
            item {
                GlassSection("Group") {
                    Column(Modifier.padding(16.dp)) {
                        OutlinedTextField(
                            value = name, onValueChange = { name = it },
                            label = { Text("Group name, e.g. Goa Trip") },
                            singleLine = true, modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(12.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(GroupType.choices) { t ->
                                FilterChip(selected = t == type, onClick = { type = t }, label = { Text(t.label) }, leadingIcon = { IconTile(t.emoji, 22) })
                            }
                        }
                    }
                }
                SectionHeader("People · ${people.size + 1}")
                ListItem(
                    modifier = Modifier.inGroup(0, people.size + 2),
                    headlineContent = { Text("You (${app.profile.name})") }, leadingContent = { Avatar(app.profile.name, 36, me = true) },
                )
                RowDivider(68.dp)
            }
            itemsIndexed(people) { i, p ->
                Column(Modifier.inGroup(i + 1, people.size + 2)) {
                    ListItem(
                        headlineContent = { Text(p) },
                        leadingContent = { Avatar(p, 36) },
                        trailingContent = { IconButton(onClick = { people.removeAt(i) }) { Icon(AppIcons.Close, "Remove $p") } },
                    )
                    RowDivider(68.dp)
                }
            }
            item {
                Row(
                    Modifier.inGroup(people.size + 1, people.size + 2).padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = pending, onValueChange = { pending = it },
                        label = { Text("Add a person by name") },
                        singleLine = true, modifier = Modifier.weight(1f),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { addPending() }),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    )
                    IconButton(onClick = ::addPending, enabled = pending.isNotBlank()) {
                        Icon(AppIcons.AddPerson, "Add person", tint = if (pending.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    "People you add here can join later on their own phone (Invite in the group) and take over their spot.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                )
            }
        }
    }
}

/**
 * Home's top-left: the mark and the name. The mark draws itself in when Home first shows
 * (after the intro), and tapping it plays that again with a little hop, just for fun.
 * "worse" takes the theme colour: the joke in the name, underlined.
 */
@Composable
private fun BrandLockup() {
    val revealed = com.splitworse.app.ui.theme.LocalRevealed.current
    val draw = remember { androidx.compose.animation.core.Animatable(0f) }
    val hop = remember { androidx.compose.animation.core.Animatable(0f) }
    var taps by remember { mutableStateOf(0) }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(revealed, taps) {
        if (!revealed) return@LaunchedEffect
        if (taps > 0) {
            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick)
            draw.snapTo(0f)
            launch { hop.snapTo(0f); hop.animateTo(1f, androidx.compose.animation.core.tween(520)) }
        }
        draw.animateTo(1f, androidx.compose.animation.core.tween(if (taps > 0) 620 else 900, easing = com.splitworse.app.ui.theme.Motion.Push))
    }
    val dark = com.splitworse.app.ui.theme.isAppDark()
    val worse = if (dark) com.splitworse.app.ui.theme.Accent else MaterialTheme.colorScheme.primary
    Row(
        Modifier.clip(RoundedCornerShape(14.dp))
            .clickable { taps++ }
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) { contentDescription = "Splitworse" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppLogo(
            34.dp, tile = false, draw = draw.value, cut = com.splitworse.app.ui.theme.Canvas,
            modifier = Modifier.graphicsLayer {
                val h = kotlin.math.sin(Math.PI * hop.value).toFloat()
                translationY = -h * 10f; rotationZ = -h * 8f
            },
        )
        Spacer(Modifier.width(8.dp))
        Text(
            androidx.compose.ui.text.buildAnnotatedString {
                append("split")
                pushStyle(androidx.compose.ui.text.SpanStyle(color = worse, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline))
                append("worse")
                pop()
            },
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Black, letterSpacing = (-0.6).sp),
        )
    }
}
