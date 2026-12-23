package com.daybook.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.daybook.app.MainViewModel
import com.daybook.app.Sheet
import uniffi.daybook_core.Entry
import uniffi.daybook_core.Snapshot

@Composable
private fun MiniFigure(icon: ImageVector, name: String, value: String, modifier: Modifier) =
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(Color.White.copy(alpha = .55f)), Alignment.Center) {
            Icon(icon, null, Modifier.size(16.dp), Ink)
        }
        Spacer(Modifier.width(9.dp))
        Column {
            T(name, 12, color = Ink.copy(alpha = .75f), lines = 1)
            T(value, 15, 700, Ink, lines = 1)
        }
    }

/** Pockets: today's spending on a green card, with walking and tasks as tiles below. */
@Composable
fun PocketHero(s: Snapshot, open: (String) -> Unit) {
    val spare = s.dailyBudget - s.spentToday
    Pastel(Art.WALLET.pastel, Modifier.fillMaxWidth().arrive(), { open("spend") }) {
        Picture(Art.WALLET, Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = 2.dp).size(142.dp))
        Column(Modifier.padding(20.dp)) {
            T("Spent today", 15, 600, Ink)
            Counting(s.spentToday, 36, format = ::rupees)
            Spacer(Modifier.height(8.dp))
            Box(Modifier.clip(CircleShape).background(Color.White.copy(alpha = .55f)).padding(horizontal = 14.dp, vertical = 8.dp)) {
                T(if (spare >= 0) "${rupees(spare)} to spare" else "${rupees(-spare)} over", 13, 600, Ink, lines = 1)
            }
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = Ink.copy(alpha = .14f))
            Row(Modifier.padding(top = 14.dp)) {
                MiniFigure(Icons.ArrowUpRight, "This month", rupees(s.spentMonth), Modifier.weight(1f))
                MiniFigure(Icons.Wallet, "Left", s.left?.let { (if (it < 0) "−" else "") + rupees(kotlin.math.abs(it)) } ?: "Not set", Modifier.weight(1f))
            }
        }
    }
    Row(Modifier.padding(top = 12.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PocketTile(Art.SHOE, "Walk", s.walkM, { "${km(it)} km" }, "of ${km(s.walkGoalM)} km", Modifier.weight(1f), 1) { open("walk") }
        PocketTile(Art.CLIPBOARD, "Tasks", s.tasksDone.toLong(), { "$it done" }, "of ${s.tasksTotal}", Modifier.weight(1f), 2) { open("tasks") }
    }
}

/** One thing that happened, with its picture. */
@Composable
fun PocketRow(e: Entry, subtitle: String, last: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().press(onClick).padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        ArtChip(artFor(e.kind, e.category))
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
            T(e.title, 16, 600, lines = 1)
            T(subtitle, 13, color = p.sub, lines = 1)
        }
        T((if (e.kind == "expense") "−" else "") + detail(e), 15, 700, if (e.kind == "income") Forest else p.text, lines = 1)
    }
    if (!last) HorizontalDivider(color = p.line)
}

/** The floating bar: two tabs, the capture button, two tabs. */
@Composable
fun PocketDock(m: MainViewModel, tabs: List<Pair<ImageVector, String>>) {
    val p = LocalPalette.current
    Row(
        Modifier.navigationBarsPadding().padding(start = 18.dp, end = 18.dp, bottom = 12.dp).fillMaxWidth()
            .shadow(18.dp, RoundedCornerShape(36.dp), ambientColor = Ink.copy(alpha = .35f), spotColor = Ink.copy(alpha = .35f))
            .clip(RoundedCornerShape(36.dp)).background(Color.White).padding(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { i, (icon, name) ->
            if (i == 2) Box(
                Modifier.padding(horizontal = 6.dp).size(54.dp).press { m.sheet = Sheet.Capture }.clip(CircleShape).background(Ink),
                Alignment.Center,
            ) { Icon(Icons.Plus, "Say or type anything", Modifier.size(24.dp), Color.White) }
            val on by animateFloatAsState(if (m.tab == i) 1f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "tab")
            Box(Modifier.weight(1f).height(58.dp).clip(CircleShape).clickable { m.tab = i }, Alignment.Center) {
                Box(Modifier.matchParentSize().graphicsLayer { alpha = on.coerceIn(0f, 1f); scaleX = .7f + .3f * on; scaleY = scaleX }.clip(CircleShape).background(p.selected))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val color = if (m.tab == i) Forest else p.sub
                    Icon(icon, null, Modifier.size(21.dp), color)
                    T(name, 11, 600, color, lines = 1)
                }
            }
        }
    }
}
