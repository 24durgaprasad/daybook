package com.daybook.app.ui

import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.daybook.app.MainViewModel
import com.daybook.app.Sheet

private val tabs get() = listOf(Icons.House to "Today", Icons.Wallet to "Money", Icons.Calendar to "Plan", Icons.Target to "Goals")

@Composable
fun Root(m: MainViewModel) {
    val dark = when (m.theme) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val activity = LocalContext.current as ComponentActivity
    // Dark status and navigation icons on the light theme, light icons on the dark one.
    LaunchedEffect(dark) {
        val bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        activity.window.insetsController?.setSystemBarsAppearance(if (dark) 0 else bars, bars)
    }
    DaybookTheme(dark) {
        val p = LocalPalette.current
        Box(Modifier.fillMaxSize().background(p.bg)) {
            key(m.tab, dark) {
                Column(
                    Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
                        .padding(start = 18.dp, end = 18.dp, bottom = 190.dp)
                ) {
                    when (m.tab) {
                        0 -> if (dark) ActivityToday(m) else JournalToday(m)
                        1 -> if (dark) ActivityMoney(m) else JournalMoney(m)
                        2 -> if (dark) ActivityPlan(m) else JournalPlan(m)
                        else -> if (dark) ActivityGoals(m) else JournalGoals(m)
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomCenter)) { if (dark) ActivityDock(m) else JournalDock(m) }
        }
        Sheets(m)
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
                Modifier.clip(RoundedCornerShape(28.dp)).background(if (on && p.dark) p.line else Color.Transparent)
                    .clickable { m.tab = i }.padding(horizontal = 18.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(icon, name, Modifier.size(22.dp), color)
                T(name, 10, 600, color)
            }
        }
    }
}

@Composable
private fun ActivityDock(m: MainViewModel) {
    val p = LocalPalette.current
    Column(Modifier.navigationBarsPadding().padding(14.dp), horizontalAlignment = Alignment.End) {
        Box(Modifier.size(62.dp).clip(CircleShape).background(p.accent).clickable { m.sheet = Sheet.Capture }, Alignment.Center) {
            Icon(Icons.Mic, "Capture", Modifier.size(26.dp), p.onAccent)
        }
        Spacer(Modifier.height(12.dp))
        TabRow(m, Modifier.fillMaxWidth().clip(RoundedCornerShape(34.dp)).background(p.card).padding(6.dp))
    }
}

@Composable
private fun JournalDock(m: MainViewModel) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().background(p.bg).navigationBarsPadding().padding(14.dp, 10.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(CircleShape).background(p.card).clickable { m.sheet = Sheet.Capture }
                .padding(start = 16.dp, top = 6.dp, end = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Plus, null, Modifier.size(20.dp), p.text)
            T("Say or type anything", 14, color = p.sub, modifier = Modifier.weight(1f).padding(start = 10.dp))
            Box(Modifier.size(42.dp).clip(CircleShape).background(p.text), Alignment.Center) {
                Icon(Icons.Mic, "Capture", Modifier.size(20.dp), p.bg)
            }
        }
        Spacer(Modifier.height(8.dp))
        TabRow(m, Modifier.fillMaxWidth())
    }
}
