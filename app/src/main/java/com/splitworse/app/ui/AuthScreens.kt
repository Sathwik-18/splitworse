@file:OptIn(ExperimentalMaterial3Api::class)

package com.splitworse.app.ui

import com.splitworse.app.ui.theme.*

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.splitworse.app.app
import com.splitworse.app.data.Passphrase
import com.splitworse.app.data.WrongPassphraseException
import com.splitworse.app.domain.isValidUpi
import com.splitworse.app.ui.theme.OweRed
import com.splitworse.app.ui.theme.GlassCard
import com.splitworse.app.ui.theme.GlassSection
import com.splitworse.app.ui.theme.LocalToaster
import com.splitworse.app.ui.theme.RowDivider
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import com.splitworse.app.ui.theme.Indigo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** SHA-1 of the certificate this installed copy is signed with (what Firebase must know). */
fun signingSha1(context: android.content.Context): String = runCatching {
    val info = context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
    val cert = info.signingInfo!!.apkContentsSigners.first().toByteArray()
    java.security.MessageDigest.getInstance("SHA-1").digest(cert).joinToString(":") { "%02X".format(it) }
}.getOrDefault("unknown")

@Composable
fun SignInScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    GlassScaffold { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppLogo(52.dp)
                Spacer(Modifier.width(12.dp))
                Text("Splitworse", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold))
            }
            Spacer(Modifier.height(28.dp))
            Text(
                androidx.compose.ui.text.buildAnnotatedString {
                    append("Split bills.\n")
                    pushStyle(androidx.compose.ui.text.SpanStyle(background = com.splitworse.app.ui.theme.Accent, color = com.splitworse.app.ui.theme.OnAccent))
                    append(" Not friendships. ")
                    pop()
                },
                style = MaterialTheme.typography.displaySmall,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                "Track who paid what on trips, in flats and at dinners. Settle up with UPI in a tap.",
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(28.dp))
            GlassCard(Modifier.fillMaxWidth()) {
                Feature(AppIcons.Lock, "End-to-end encrypted", "Only your group can read your expenses — not Google, not us.")
                Spacer(Modifier.height(14.dp))
                Feature(AppIcons.Sync, "Live sync", "Friends see new expenses instantly, even after being offline.")
                Spacer(Modifier.height(14.dp))
                Feature(AppIcons.Wallet, "Settle with UPI", "Pay what you owe in one tap from any UPI app.")
            }
            Spacer(Modifier.height(28.dp))
            PrimaryButton(
                if (busy) "Signing in…" else "Continue with Google",
                leading = {
                    if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = com.splitworse.app.ui.theme.OnAccent, strokeWidth = 2.dp)
                    else Text("G", color = com.splitworse.app.ui.theme.OnAccent, fontWeight = FontWeight.Black, fontSize = 18.sp)
                    Spacer(Modifier.width(10.dp))
                },
                onClick = {
                    busy = true; error = null
                    scope.launch {
                        try {
                            context.app.signInWithGoogle(context)
                            onDone()
                        } catch (e: GetCredentialCancellationException) {
                            // Google also reports "cancelled" when it rejects this app (unknown fingerprint).
                            error = "Google sign-in didn't complete. If you picked an account and still see this, " +
                                "Google doesn't recognise this copy of the app: its SHA-1 fingerprint (below) " +
                                "must be added in Firebase → Project settings → Your apps.\n\n" +
                                "Fingerprint: ${signingSha1(context)}"
                        } catch (e: Exception) {
                            error = "Sign-in failed (${e.javaClass.simpleName}): ${e.message}\n\nFingerprint: ${signingSha1(context)}"
                        }
                        busy = false
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let {
                Spacer(Modifier.height(12.dp))
                SelectionContainer { Text(it, color = OweRed, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Composable
private fun Feature(icon: ImageVector, title: String, body: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(Indigo.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = Indigo)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * First time: create a recovery passphrase. On a new phone: enter it to unlock your groups.
 * "Forgot" lets you set a new one (friends then re-invite you to your groups).
 */
@Composable
fun RecoveryScreen(onDone: () -> Unit) {
    val app = LocalContext.current.app
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val uid = app.uid ?: return

    var mode by rememberSaveable { mutableStateOf("loading") } // loading | create | restore | offline
    var pass by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    var generated by rememberSaveable { mutableStateOf<String?>(null) }
    var saved by rememberSaveable { mutableStateOf(false) }
    var show by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var reset by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(mode) {
        if (mode == "loading") mode = runCatching { if (app.backup.exists(uid)) "restore" else "create" }.getOrDefault("offline")
    }

    GlassScaffold(topBar = { BackTopBar("Recovery passphrase", onBack = { scope.launch { app.signOut(); onDone() } }) }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(24.dp)) {
            when (mode) {
                "loading" -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(); Spacer(Modifier.padding(8.dp)); Text("Checking your account…")
                }
                "offline" -> {
                    Text("Couldn't reach the server. Check your internet and try again.")
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { mode = "loading" }) { Text("Try again") }
                }
                "restore" -> {
                    Text("Welcome back", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    Text("Enter your recovery passphrase to unlock your groups on this phone.")
                    Spacer(Modifier.height(16.dp))
                    PassField(pass, { pass = it }, "Recovery passphrase", show) { show = !show }
                    Spacer(Modifier.height(16.dp))
                    Button(
                        enabled = !busy && pass.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            busy = true; error = null
                            scope.launch {
                                try {
                                    app.backup.restore(uid, pass); onDone()
                                } catch (e: WrongPassphraseException) {
                                    error = e.message
                                } catch (e: Exception) {
                                    error = "Something went wrong: ${e.message}"
                                }
                                busy = false
                            }
                        },
                    ) { Text(if (busy) "Unlocking… (takes a second)" else "Unlock") }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { confirmReset = true }) { Text("I forgot my passphrase") }
                }
                "create" -> {
                    Text(if (reset) "Set a new passphrase" else "Create a recovery passphrase", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Your groups are encrypted with keys only your phones have. This passphrase locks a backup of those keys, " +
                            "so you can get your groups back on a new phone. Nobody else can unlock it — not even us.",
                    )
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(onClick = {
                        val code = Passphrase.generate()
                        generated = code; pass = code; confirm = code; show = true
                    }) { Text("Generate one for me") }
                    generated?.let { code ->
                        Spacer(Modifier.height(12.dp))
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                            Column(Modifier.padding(16.dp)) {
                                Text("Your recovery code", style = MaterialTheme.typography.labelLarge)
                                SelectionContainer {
                                    Text(code, style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace)
                                }
                                Text("Save it in Google Password Manager, or take a screenshot. Type it exactly as shown.")
                                TextButton(onClick = { clipboard.setText(AnnotatedString(code)) }) { Text("Copy") }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    PassField(pass, { pass = it; generated = null }, "Passphrase (at least ${Passphrase.MIN_LENGTH} characters)", show) { show = !show }
                    Spacer(Modifier.height(8.dp))
                    PassField(confirm, { confirm = it }, "Type it again", show) { show = !show }
                    ListItem(
                        headlineContent = { Text("I've saved my passphrase somewhere safe") },
                        leadingContent = { Checkbox(saved, { saved = it }) },
                    )
                    val problem = when {
                        pass.trim().length < Passphrase.MIN_LENGTH -> "Use at least ${Passphrase.MIN_LENGTH} characters (a few words works well)"
                        pass != confirm -> "The two don't match"
                        else -> null
                    }
                    if (pass.isNotEmpty() && problem != null) Text(problem, color = OweRed)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        enabled = !busy && problem == null && saved,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            busy = true; error = null
                            scope.launch {
                                try {
                                    app.backup.create(uid, pass); onDone()
                                } catch (e: Exception) {
                                    error = "Couldn't save: ${e.message}"
                                }
                                busy = false
                            }
                        },
                    ) { Text(if (busy) "Saving…" else "Save and continue") }
                }
            }
            error?.let { Spacer(Modifier.height(12.dp)); Text(it, color = OweRed) }
        }
    }

    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text("Set a new passphrase?") },
        text = {
            Text(
                "Your old backup can't be opened without the old passphrase, so groups won't come back automatically. " +
                    "Ask a friend in each group to send you a new invite — you'll get the whole history back.",
            )
        },
        confirmButton = {
            TextButton(onClick = { confirmReset = false; reset = true; pass = ""; confirm = ""; mode = "create" }) { Text("Set new passphrase") }
        },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
    )
}

@Composable
private fun PassField(value: String, onChange: (String) -> Unit, label: String, show: Boolean, toggle: () -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = { TextButton(onClick = toggle) { Text(if (show) "Hide" else "Show") } },
    )
}

@Composable
fun AccountScreen(onBack: (() -> Unit)?, onSignedOut: () -> Unit, onAppearance: () -> Unit = {}) {
    val app = LocalContext.current.app
    val scope = rememberCoroutineScope()
    var confirmSignOut by remember { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf(app.profile.name) }
    var upi by rememberSaveable { mutableStateOf(app.profile.upi) }
    val toaster = LocalToaster.current

    GlassScaffold(topBar = { BackTopBar(if (onBack == null) "You" else "Account", onBack) }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
          Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
              Avatar(app.profile.name, 88, me = true)
              Spacer(Modifier.height(12.dp))
              Text(app.profile.name, style = MaterialTheme.typography.headlineSmall)
              Text(
                  app.auth.currentUser?.email ?: "Not signed in",
                  style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
          }
          GlassSection("Profile") { Column(Modifier.padding(16.dp)) {
            OutlinedTextField(
                name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Your name") }, singleLine = true,
                supportingText = { Text("Your friends see this name in every group.") },
            )
            TextButton(enabled = name.isNotBlank() && name != app.profile.name, onClick = {
                app.profile.name = name
                app.repo.state.value.groups.values
                    .filter { it.members[app.repo.me]?.removed == false }
                    .forEach { app.repo.renameMember(it.id, app.repo.me, name) }
                toaster.show("Name saved")
            }) { Text("Save name") }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                upi, { upi = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Your UPI ID (optional)") }, singleLine = true,
                placeholder = { Text("yourname@okhdfcbank") },
                isError = upi.isNotEmpty() && !isValidUpi(upi),
                supportingText = { Text("Friends in your groups get a one-tap \"Pay via UPI\" button. Shared encrypted, only with your groups.") },
            )
            TextButton(enabled = upi != app.profile.upi && (upi.isEmpty() || isValidUpi(upi)), onClick = {
                toaster.show(if (upi.isEmpty()) "UPI ID removed" else "UPI ID saved and shared with your groups")
                app.profile.upi = upi
                app.repo.setUpiEverywhere(upi)
            }) { Text(if (upi.isEmpty() && app.profile.upi.isNotEmpty()) "Remove UPI ID" else "Save UPI ID") }
          } }
            GlassSection(null, Modifier.padding(top = 24.dp)) {
                // One row that opens its own screen, so the look isn't fiddled with by accident.
                ListItem(
                    modifier = Modifier.clickable(onClick = onAppearance),
                    leadingContent = { AppLogo(36.dp) },
                    headlineContent = { Text("Appearance") },
                    supportingContent = {
                        Text("${com.splitworse.app.ui.theme.Appearance.palette.label} · ${com.splitworse.app.ui.theme.Appearance.mode.label} · app icon")
                    },
                    trailingContent = { Icon(AppIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                )
            }
            GlassSection("Security") {
                ListItem(headlineContent = { Text("Signed in as") }, supportingContent = { Text(app.auth.currentUser?.email ?: "-") })
                RowDivider()
                ListItem(
                    headlineContent = { Text("Encryption") },
                    supportingContent = { Text("End-to-end. Your recovery passphrase unlocks your groups on a new phone.") },
                )
            }
            Spacer(Modifier.height(24.dp))
            GlassSection(null) {
                ListItem(
                    modifier = Modifier.clickable { confirmSignOut = true },
                    headlineContent = { Text("Sign out", color = OweRed) },
                    leadingContent = { Icon(AppIcons.Logout, null, tint = OweRed) },
                )
            }
            Text(
                "Splitworse ${LocalContext.current.let { it.packageManager.getPackageInfo(it.packageName, 0).versionName }}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 20.dp),
            )
            // Room for the floating tab bar and the gesture bar.
            Spacer(Modifier.navigationBarsPadding().height(com.splitworse.app.ui.theme.LocalBottomBar.current + 24.dp))
        }
    }

    if (confirmSignOut) AlertDialog(
        onDismissRequest = { confirmSignOut = false },
        title = { Text("Sign out?") },
        text = { Text("This removes your groups from this phone. They stay safe, encrypted, in the cloud. You'll need your recovery passphrase to get them back.") },
        confirmButton = {
            TextButton(onClick = { confirmSignOut = false; scope.launch { app.signOut(); onSignedOut() } }) { Text("Sign out", color = OweRed) }
        },
        dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") } },
    )
}
