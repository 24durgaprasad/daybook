package com.daybook.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.daybook.app.MainViewModel
import com.daybook.app.Sheet
import uniffi.daybook_core.Document
import uniffi.daybook_core.Habit
import uniffi.daybook_core.QrCode

private val now get() = System.currentTimeMillis() / 1000

@Composable
fun HabitRow(m: MainViewModel, h: Habit, onOpen: (() -> Unit)? = null) {
    val p = LocalPalette.current
    if (p.style == Style.POCKETS) return PocketHabit(m, h, onOpen)
    Row(
        Modifier.fillMaxWidth().then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(if (h.doneToday) p.second else Color.Transparent)
                .border(2.dp, p.second, CircleShape).clickable { m.tick(h) },
            Alignment.Center,
        ) { if (h.doneToday) Icon(Icons.Check, "Done today", Modifier.size(18.dp), p.card) else T(" ") }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            T(h.name, 15, 600)
            T("${h.streak} day streak · best ${h.best}", 12, color = p.sub)
            TodayPost(m, h.id)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            h.week.forEach { Box(Modifier.size(7.dp).clip(CircleShape).background(if (it) p.second else p.line)) }
        }
    }
}

@Composable
private fun PocketHabit(m: MainViewModel, h: Habit, onOpen: (() -> Unit)?) {
    val p = LocalPalette.current
    val tick = animateFloatAsState(if (h.doneToday) 1f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "tick")
    Row(
        Modifier.fillMaxWidth().then(if (onOpen != null) Modifier.press(onOpen) else Modifier).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).semantics { contentDescription = if (h.doneToday) "${h.name}, done today" else "Mark ${h.name} as done" }
                .press { m.tick(h) }.padding(3.dp).clip(CircleShape).background(p.selected),
            Alignment.Center,
        ) {
            Box(
                Modifier.matchParentSize().graphicsLayer { scaleX = tick.value.coerceAtLeast(0f); scaleY = scaleX }.clip(CircleShape).background(Forest),
                Alignment.Center,
            ) { Icon(Icons.Check, null, Modifier.size(19.dp), Color.White) }
        }
        Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
            T(h.name, 16, 600, lines = 2)
            T("${h.streak} day streak · best ${h.best}", 12, color = p.sub)
            TodayPost(m, h.id)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            h.week.forEach { Box(Modifier.size(8.dp).clip(CircleShape).background(if (it) Leaf else p.line)) }
        }
    }
}

/** The longest streak still running, and how much of today is done. */
@Composable
private fun StreakHero(habits: List<Habit>) = Pastel(Art.FLAME.pastel, Modifier.fillMaxWidth().arrive()) {
    val best = habits.maxByOrNull { it.streak }
    Picture(Art.FLAME, Modifier.align(Alignment.CenterEnd).offset(x = (-4).dp).size(124.dp))
    Column(Modifier.padding(start = 20.dp, top = 20.dp, end = 130.dp, bottom = 20.dp)) {
        T("Best streak now", 15, 600, Ink, lines = 1)
        Counting(best?.streak?.toLong() ?: 0, 34) { if (it == 1L) "1 day" else "$it days" }
        if (best != null && best.streak > 0u) T(best.name, 13, color = Ink.copy(alpha = .7f), lines = 1)
        Box(Modifier.padding(top = 10.dp).clip(CircleShape).background(Color.White.copy(alpha = .6f)).padding(horizontal = 13.dp, vertical = 8.dp)) {
            T(if (best == null) "No habits yet" else "${habits.count { it.doneToday }} of ${habits.size} today", 13, 600, Ink, lines = 1)
        }
    }
}

@Composable
private fun Add(label: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    if (p.style == Style.POCKETS) return Box(
        Modifier.fillMaxWidth().padding(top = 10.dp).press(onClick).clip(CircleShape).background(p.card).height(50.dp), Alignment.Center,
    ) { T(label, 14, 700, lines = 1) }
    OutlinedButton(onClick, Modifier.fillMaxWidth().padding(top = 8.dp)) { T(label, 13, 700) }
}

/** Always dark on white, with a margin, so any camera can read it. */
@Composable
private fun QrPicture(qr: QrCode) =
    Box(Modifier.width(240.dp).aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(16.dp)) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
            val n = qr.width.toInt()
            val cell = size.width / n
            qr.dark.forEachIndexed { i, dark ->
                if (dark) drawRect(Color.Black, Offset(i % n * cell, i / n * cell), Size(cell + .5f, cell + .5f))
            }
        }
    }

@Composable
private fun ContactCard(m: MainViewModel, qr: QrCode, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val pockets = p.style == Style.POCKETS
    val sub = if (pockets) Ink.copy(alpha = .7f) else p.sub
    val align = if (pockets) TextAlign.Center else TextAlign.Start
    val profile = m.core.profile()
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        T(profile.name, 24, if (pockets) 700 else 600, family = p.heading, align = align)
        if (profile.title.isNotEmpty()) T(profile.title, 13, color = sub, align = align)
        Spacer(Modifier.height(12.dp))
        QrPicture(qr)
        T("Scan to save my contact", 12, color = sub, modifier = Modifier.padding(top = 8.dp))
    }
}

private fun fileNote(d: Document) = "${day(d.added)} · " + if (d.driveId != null) "also in Drive" else "on this phone"

private fun fileSize(d: Document) = "${(d.size + 1023) / 1024} KB"

@Composable
fun JournalMe(m: MainViewModel) {
    val p = LocalPalette.current
    val pockets = p.style == Style.POCKETS
    if (pockets) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            T("Me", 30, 700, modifier = Modifier.weight(1f))
            RoundButton(Icons.Settings, "Settings") { m.sheet = Sheet.Settings }
        }
        StreakHero(m.life.habits)
    } else Header(at("yyyy", now), "Me", Icons.Settings, "Settings") { m.sheet = Sheet.Settings }

    if (pockets) Spacer(Modifier.height(12.dp))
    Panel(onClick = { m.notes = true }, pad = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.StickyNote, null, Modifier.size(22.dp), p.text)
            T("Notes", 16, 600, modifier = Modifier.weight(1f).padding(start = 14.dp))
            T(m.noteCount, 13, color = p.sub)
            Icon(Icons.ChevronRight, null, Modifier.padding(start = 6.dp).size(18.dp), p.sub)
        }
    }

    Section("Streaks")
    if (m.life.habits.isEmpty()) Empty("Track anything you want to do every day.")
    else if (pockets) m.life.habits.forEachIndexed { i, h ->
        if (i > 0) HorizontalDivider(color = p.line)
        HabitRow(m, h) { m.sheet = Sheet.HabitEdit(h) }
    } else Panel { m.life.habits.forEach { h -> HabitRow(m, h) { m.sheet = Sheet.HabitEdit(h) } } }
    Add("New habit") { m.sheet = Sheet.HabitEdit(null) }
    RecentCheckIns(m)

    Section("My cards")
    CardWallet(m)

    // Files that belong to a card, an expense, a check-in or a note open from there, so only loose ones are listed.
    val attached = m.attached
    val documents = m.life.documents.filter { it.id !in attached }
    if (documents.isNotEmpty()) {
        Section("Other files")
        if (pockets) documents.forEachIndexed { i, d ->
            PlanLine(d.name, fileNote(d), i == documents.lastIndex, { m.sheet = Sheet.DocumentView(d) }, fileSize(d)) {
                ArtChip(if (d.mime.startsWith("image/")) Art.CAMERA else Art.NOTE)
            }
        } else Panel {
            documents.forEach { d ->
                Row(
                    Modifier.fillMaxWidth().clickable { m.sheet = Sheet.DocumentView(d) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Paperclip, null, Modifier.size(18.dp), p.third)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        T(d.name, 15, 600, lines = 1)
                        T(fileNote(d), 12, color = p.sub)
                    }
                    T(fileSize(d), 12, color = p.sub)
                }
            }
        }
    }

    Section("My contact card")
    val qr = m.core.cardQr()
    if (qr == null) Empty("Add your details and share them with a QR code.")
    else if (pockets) Pastel(Art.BILL.pastel, Modifier.fillMaxWidth()) { ContactCard(m, qr, Modifier.padding(20.dp)) }
    else Panel { ContactCard(m, qr) }
    Add(if (qr == null) "Create my card" else "Edit my card") { m.sheet = Sheet.CardEdit }
}
