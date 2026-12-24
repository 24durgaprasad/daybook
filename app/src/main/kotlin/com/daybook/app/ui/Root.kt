package com.daybook.app.ui

import com.daybook.app.platform.Payments
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.daybook.app.MainViewModel
import com.daybook.app.Sheet

private val tabs get() = listOf(Icons.House to "Today", Icons.Wallet to "Money", Icons.Calendar to "Plan", Icons.User to "Me")

@Composable
fun Root(m: MainViewModel, unlock: () -> Unit) {
    val night = when (m.theme) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val palette = paletteFor(Style.of(m.style), night)
    val dark = palette.dark
    val activity = LocalContext.current as ComponentActivity
    // Dark status and navigation icons on the light theme, light icons on the dark one.
    LaunchedEffect(dark) {
        val bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        activity.window.insetsController?.setSystemBarsAppearance(if (dark) 0 else bars, bars)
    }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        m.consentResult(it.data)
    }
    LaunchedEffect(m.driveConsent) {
        m.driveConsent?.let {
            m.driveConsent = null
            consent.launch(IntentSenderRequest.Builder(it.intentSender).build())
        }
    }
    DaybookTheme(palette) {
        val p = LocalPalette.current
        if (!m.signedIn) SignIn(m)
        else Box(Modifier.fillMaxSize().background(p.wash ?: SolidColor(p.bg))) {
            // Notes take the whole screen and scroll on their own, so a long list stays quick.
            if (m.notes) NotesScreen(m)
            else key(m.tab, dark) {
                Column(
                    Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
                        .padding(start = 18.dp, end = 18.dp, bottom = 190.dp)
                ) {
                    when (m.tab) {
                        0 -> JournalToday(m)
                        1 -> JournalMoney(m)
                        2 -> JournalPlan(m)
                        else -> JournalMe(m)
                    }
                }
            }
            if (!m.notes) Box(Modifier.align(Alignment.BottomCenter)) { if (p.style == Style.POCKETS) PocketDock(m, tabs) else JournalDock(m) }
            m.memo?.let { NoteEditor(m, it) }
        }
        if (m.signedIn) Sheets(m)
        Conflict(m)
        LaunchedEffect(Payments.added) { if (Payments.added > 0) m.changed() }
        if (m.locked) LockScreen(unlock)
    }
}

/** A full-screen window above everything, including open sheets. */
@Composable
private fun LockScreen(unlock: () -> Unit) {
    val p = LocalPalette.current
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            usePlatformDefaultWidth = false, dismissOnBackPress = false,
            dismissOnClickOutside = false, decorFitsSystemWindows = false,
        ),
    ) {
        Column(Modifier.fillMaxSize().background(p.bg), Arrangement.Center, Alignment.CenterHorizontally) {
            T("Daybook is locked", 24, 700, family = p.heading)
            Spacer(Modifier.height(20.dp))
            Box(Modifier.clip(CircleShape).background(p.accent).clickable(onClick = unlock).padding(28.dp, 14.dp)) {
                T("Unlock", 15, 700, p.onAccent)
            }
        }
    }
}

@Composable
private fun TabRow(m: MainViewModel, modifier: Modifier) {
    val p = LocalPalette.current
    Row(modifier, horizontalArrangement = Arrangement.SpaceAround) {
        tabs.forEachIndexed { i, (icon, name) ->
            val on = m.tab == i
            val color = if (on) p.accent else p.sub
            Column(
                Modifier.clip(RoundedCornerShape(28.dp)).clickable { m.tab = i }.padding(horizontal = 18.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(icon, name, Modifier.size(22.dp), color)
                T(name, 10, 600, color)
            }
        }
    }
}

@Composable
private fun JournalDock(m: MainViewModel) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().background(p.dock).navigationBarsPadding().padding(14.dp, 10.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(CircleShape).background(p.card).clickable { m.sheet = Sheet.Capture }
                .padding(start = 16.dp, top = 6.dp, end = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Plus, null, Modifier.size(20.dp), p.text)
            T("Say or type anything", 14, color = p.sub, modifier = Modifier.weight(1f).padding(start = 10.dp))
            Box(Modifier.size(42.dp).clip(CircleShape).background(p.mic), Alignment.Center) {
                Icon(Icons.Mic, "Capture", Modifier.size(20.dp), p.onMic)
            }
        }
        Spacer(Modifier.height(8.dp))
        TabRow(m, Modifier.fillMaxWidth())
    }
}
