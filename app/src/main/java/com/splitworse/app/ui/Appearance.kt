package com.splitworse.app.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.splitworse.app.ui.theme.AppIcons
import com.splitworse.app.ui.theme.AppLogo
import com.splitworse.app.ui.theme.Appearance
import com.splitworse.app.ui.theme.DarkMode
import com.splitworse.app.ui.theme.GlassSection
import com.splitworse.app.ui.theme.LocalToaster
import com.splitworse.app.ui.theme.Palettes
import com.splitworse.app.ui.theme.RowDivider

/**
 * Launcher icons the user can pick. Each is an <activity-alias> in the manifest; exactly one
 * is enabled. Android can't recolour an icon freely, so these are ready-made versions.
 */
enum class AppIconChoice(val alias: String, val label: String, val look: com.splitworse.app.ui.theme.Palette) {
    LIME("IconLime", "Lime", Palettes.Lime),
    PAPER("IconDaylight", "Paper", Palettes.Lime.copy(deep = Color(0xFFF4F3EE), logoTop = Color(0xFF111114), logoBottom = Color(0xFF6C47FF), logoShadow = Color(0xFFD4FF3F))),
    OCEAN("IconOcean", "Ocean", Palettes.Ocean),
    SUNSET("IconSunset", "Sunset", Palettes.Lime.copy(deep = Color(0xFFFF6B5E), logoTop = Color(0xFF111114), logoBottom = Color(0xFFFFF1E6), logoShadow = Color(0xFFB8322A))),
    MONO("IconGrape", "Mono", Palettes.Lime.copy(deep = Color.White, logoTop = Color(0xFF111114), logoBottom = Color(0xFF111114), logoShadow = Color(0xFFDCDCD6)));

    private fun component(ctx: Context) = ComponentName(ctx.packageName, "com.splitworse.app.$alias")

    companion object {
        fun current(ctx: Context): AppIconChoice {
            val pm = ctx.packageManager
            return entries.firstOrNull { pm.getComponentEnabledSetting(it.component(ctx)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED }
                ?: LIME // nothing switched yet: the manifest default
        }

        /** Turns the chosen launcher entry on first, then the rest off, so there's always one. */
        fun apply(ctx: Context, choice: AppIconChoice) {
            val pm = ctx.packageManager
            pm.setComponentEnabledSetting(choice.component(ctx), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            entries.filter { it != choice }.forEach {
                pm.setComponentEnabledSetting(it.component(ctx), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            }
        }
    }
}

/** You → Appearance: a preview, colour theme, light/dark, launcher icon, replay the intro. */
@Composable
fun AppearanceScreen(onBack: () -> Unit) {
    com.splitworse.app.ui.theme.GlassScaffold(topBar = { BackTopBar("Appearance", onBack) }) { pad ->
        androidx.compose.foundation.layout.Column(
            Modifier.padding(pad).verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(16.dp).navigationBarsPadding(),
        ) {
            ThemePreview()
            AppearanceSection()
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** A tiny version of the home screen in the current theme, so choices are easy to judge. */
@Composable
private fun ThemePreview() {
    com.splitworse.app.ui.theme.HeroCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppLogo(34.dp, palette = Appearance.palette, tile = false, cut = com.splitworse.app.ui.theme.Deep)
            Spacer(Modifier.width(8.dp))
            Text("Splitworse", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(14.dp))
        Text("YOUR BALANCE", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.6f))
        Text("+₹2,480", style = MaterialTheme.typography.displaySmall, color = com.splitworse.app.ui.theme.Glow)
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier.clip(CircleShape).background(com.splitworse.app.ui.theme.Accent).padding(horizontal = 18.dp, vertical = 10.dp),
        ) { Text("Add expense", color = com.splitworse.app.ui.theme.OnAccent, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun AppearanceSection() {
    val ctx = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val toaster = LocalToaster.current
    var icon by remember { mutableStateOf(AppIconChoice.current(ctx)) }
    var confirmIcon by remember { mutableStateOf<AppIconChoice?>(null) }

    GlassSection("Choose") {
        Column(Modifier.padding(16.dp)) {
            Text("Theme", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Palettes.all.forEach { p ->
                    val on = Appearance.palette.id == p.id
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(44.dp).clip(CircleShape)
                                .border(BorderStroke(if (on) 3.dp else 0.dp, if (on) MaterialTheme.colorScheme.onSurface else Color.Transparent), CircleShape)
                                .padding(if (on) 5.dp else 0.dp).clip(CircleShape).background(p.deep)
                                .clickable { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); Appearance.choosePalette(p) }
                                .semantics { contentDescription = "${p.label} theme${if (on) ", selected" else ""}" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(18.dp).clip(CircleShape).background(p.accent))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(p.label, style = MaterialTheme.typography.labelSmall,
                            color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("Mode", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)).padding(4.dp),
            ) {
                DarkMode.entries.forEach { m ->
                    val on = Appearance.mode == m
                    Box(
                        Modifier.weight(1f).clip(CircleShape)
                            .background(if (on) MaterialTheme.colorScheme.surface else Color.Transparent)
                            .clickable { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); Appearance.chooseMode(m) }
                            .heightIn(min = 40.dp)
                            .semantics { contentDescription = "${m.label} mode${if (on) ", selected" else ""}" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(m.label, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, style = MaterialTheme.typography.labelLarge,
                            color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        RowDivider()
        Column(Modifier.padding(16.dp)) {
            Text("App icon", style = MaterialTheme.typography.titleSmall)
            Text("What you see on your home screen.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                AppIconChoice.entries.forEach { c ->
                    val on = icon == c
                    Column(
                        Modifier.clip(RoundedCornerShape(18.dp)).clickable { if (!on) confirmIcon = c }.padding(4.dp)
                            .semantics { contentDescription = "${c.label} app icon${if (on) ", selected" else ""}" },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.size(58.dp)
                                .border(BorderStroke(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(20.dp))
                                .padding(4.dp),
                        ) { AppLogo(50.dp, palette = c.look) }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (on) { Icon(AppIcons.Check, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(3.dp)) }
                            Text(c.label, style = MaterialTheme.typography.labelSmall,
                                color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        RowDivider()
        Row(
            Modifier.fillMaxWidth().clickable { Appearance.replayIntro(); toaster.show("The full intro plays next time you open the app") }
                .heightIn(min = 52.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Replay the intro next launch", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Icon(AppIcons.Restore, null, tint = MaterialTheme.colorScheme.primary)
        }
    }

    confirmIcon?.let { c ->
        AlertDialog(
            onDismissRequest = { confirmIcon = null },
            icon = { AppLogo(56.dp, palette = c.look) },
            title = { Text("Switch to the ${c.label} icon?") },
            text = { Text("Your home screen updates in a few seconds. The app may close once while it switches, and any Splitworse shortcut you dragged out may need re-adding.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmIcon = null; icon = c
                    AppIconChoice.apply(ctx, c)
                }) { Text("Switch") }
            },
            dismissButton = { TextButton(onClick = { confirmIcon = null }) { Text("Cancel") } },
        )
    }
}
