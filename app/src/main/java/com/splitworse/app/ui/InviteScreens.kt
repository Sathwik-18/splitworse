@file:OptIn(ExperimentalMaterial3Api::class)

package com.splitworse.app.ui

import com.splitworse.app.ui.theme.*

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeEncoder
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.splitworse.app.app
import com.splitworse.app.data.Invite
import com.splitworse.app.data.InviteException
import com.splitworse.app.ui.theme.OweRed
import kotlinx.coroutines.launch

/** Shows a QR code and a shareable code for joining this group. */
@Composable
fun InviteScreen(groupId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val clipboard = LocalClipboardManager.current
    val group = app.repo.state.collectAsStateWithLifecycle().value.groups[groupId] ?: run { LaunchedEffect(Unit) { onBack() }; return }
    var code by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(groupId) {
        try {
            code = app.sync.createInvite(groupId, group.name)
        } catch (e: Exception) {
            error = "Couldn't create an invite. Check you're online, then go back and try again.\n\nDetails: ${e.message}"
        }
    }

    GlassScaffold(topBar = { BackTopBar("Invite to ${group.name}", onBack) }) { pad ->
        Column(Modifier.padding(pad).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val c = code
            when {
                error != null -> Text(error!!, color = OweRed)
                c == null -> {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Creating invite… (needs internet)")
                }
                else -> {
                    val qr = remember(c) { BarcodeEncoder().encodeBitmap(c, BarcodeFormat.QR_CODE, 900, 900).asImageBitmap() }
                    Text("Friends scan this in Splitworse → Join group", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(16.dp))
                    Image(qr, contentDescription = "Invite QR code", modifier = Modifier.size(280.dp))
                    Spacer(Modifier.height(16.dp))
                    Text("Not together? Share the invite code instead:", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            val text = "Join \"${group.name}\" on Splitworse.\n\nOpen Splitworse → Join group → paste this code:\n\n$c\n\nValid for 7 days."
                            context.startActivity(
                                Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share invite"),
                            )
                        }) { Text("Share code") }
                        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(c)) }) { Text("Copy") }
                    }
                    Spacer(Modifier.height(24.dp))
                    Text(
                        "The code contains this group's secret key. Only send it to people you want in the group. " +
                            "It works for 7 days; make a new one any time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Join from a QR scan or a pasted code, then pick which person you are in the group. */
@Composable
fun JoinScreen(onBack: () -> Unit, onJoined: (String) -> Unit) {
    val app = LocalContext.current.app
    val scope = rememberCoroutineScope()
    val state by app.repo.state.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf("") }
    var joinedGroup by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val invite = remember(text) { Invite.parse(text) }

    val scanner = rememberLauncherForActivityResult(ScanContract()) { result -> result.contents?.let { text = it } }

    GlassScaffold(topBar = { BackTopBar("Join a group", onBack) }) { pad ->
        val g = joinedGroup
        if (g == null) {
            Column(Modifier.padding(pad).padding(24.dp)) {
                Button(
                    onClick = {
                        scanner.launch(
                            ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt("Scan the invite QR code")
                                .setBeepEnabled(false).setOrientationLocked(false),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Scan QR code") }
                Spacer(Modifier.height(16.dp))
                Text("or paste the invite code", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Invite code (starts with SW1.)") }, minLines = 3)
                Spacer(Modifier.height(16.dp))
                if (text.isNotBlank() && invite == null) Text("That doesn't look like a Splitworse invite code.", color = OweRed)
                invite?.let { inv ->
                    Text("Join \"${inv.n}\"?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            busy = true; error = null
                            scope.launch {
                                try {
                                    app.sync.join(inv); joinedGroup = inv.g
                                } catch (e: InviteException) {
                                    error = e.message
                                } catch (e: Exception) {
                                    error = "Couldn't join: ${e.message}"
                                }
                                busy = false
                            }
                        },
                    ) { Text(if (busy) "Joining…" else "Join group") }
                }
                error?.let { Spacer(Modifier.height(12.dp)); Text(it, color = OweRed) }
            }
        } else {
            val group = state.groups[g]
            val me = app.repo.me
            when {
                group == null -> Column(Modifier.padding(pad).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Joined! Downloading the group…")
                }
                group.members[me]?.removed == false -> LaunchedEffect(g) {
                    val upi = app.profile.upi
                    if (upi.isNotEmpty() && group.members[me]?.upi != upi) app.repo.setUpi(g, upi)
                    onJoined(g)
                }
                else -> {
                    val placeholders = group.activeMembers.filter { it.isPlaceholder }
                    LazyColumn(contentPadding = pad.inset(16.dp, 16.dp, 16.dp, 16.dp)) {
                        item {
                            Text("Which one is you?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                "If someone already added you by name, pick it so their expenses with you carry over.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        itemsIndexed(placeholders, key = { _, p -> p.id }) { i, p ->
                            ListItem(
                                modifier = Modifier.inGroup(i, placeholders.size + 1).clickable { app.repo.claimPlaceholder(g, p.id, app.profile.name) },
                                leadingContent = { EmojiBadge("👤", 36) },
                                headlineContent = { Text("I'm ${p.name}") },
                            )
                        }
                        item {
                            ListItem(
                                modifier = Modifier.inGroup(placeholders.size, placeholders.size + 1).clickable { app.repo.joinAsNewMember(g, app.profile.name) },
                                leadingContent = { EmojiBadge("🙂", 36) },
                                headlineContent = { Text(if (placeholders.isEmpty()) "Join as ${app.profile.name}" else "I'm not on this list") },
                            )
                        }
                    }
                }
            }
        }
    }
}
