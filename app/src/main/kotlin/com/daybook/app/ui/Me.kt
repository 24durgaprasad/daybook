package com.daybook.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.daybook.app.MainViewModel
import com.daybook.app.Sheet
import uniffi.daybook_core.Habit

private val now get() = System.currentTimeMillis() / 1000

@Composable
fun HabitRow(m: MainViewModel, h: Habit, onOpen: (() -> Unit)? = null) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(if (h.doneToday) p.second else Color.Transparent)
                .border(2.dp, p.second, CircleShape).clickable { m.toggleHabit(h.id) },
            Alignment.Center,
        ) { if (h.doneToday) Icon(Icons.Check, "Done today", Modifier.size(18.dp), p.card) else T(" ") }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            T(h.name, 15, 600)
            T("${h.streak} day streak · best ${h.best}", 12, color = p.sub)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            h.week.forEach { Box(Modifier.size(7.dp).clip(CircleShape).background(if (it) p.second else p.line)) }
        }
    }
}

@Composable
private fun Add(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.fillMaxWidth().padding(top = 8.dp)) { T(label, 13, 700) }
}

@Composable
fun JournalMe(m: MainViewModel) {
    val p = LocalPalette.current
    val s = m.data
    Header(at("yyyy", now), "Me", Icons.Settings, "Settings") { m.sheet = Sheet.Settings }

    Section("Intentions")
    val colors = listOf(p.second, p.accent, p.third)
    s.goals.forEachIndexed { i, g ->
        val f = if (g.amount > 0) g.progress.toFloat() / g.amount else 0f
        Panel(Modifier.padding(bottom = 10.dp), { m.sheet = Sheet.Edit(g) }) {
            Row {
                T(g.title, 18, 600, family = p.heading, modifier = Modifier.weight(1f))
                T("${(f * 100).toInt()}%", 13, 700, p.sub)
            }
            Spacer(Modifier.height(10.dp))
            Progress(f, colors[i % colors.size])
        }
    }
    if (s.goals.isEmpty()) Empty("Write “goal: run 5 km” to begin.")

    Section("Streaks")
    if (m.life.habits.isEmpty()) Empty("Track anything you want to do every day.")
    else Panel { m.life.habits.forEach { h -> HabitRow(m, h) { m.sheet = Sheet.HabitEdit(h) } } }
    Add("New habit") { m.sheet = Sheet.HabitEdit(null) }

    Section("My cards")
    CardWallet(m)

    Section("Documents")
    // Card photos are reached through their card.
    val photos = m.life.cards.flatMap { listOfNotNull(it.front, it.back) }.toSet()
    val documents = m.life.documents.filter { it.id !in photos }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { m.addDocument(it, null) } }
    if (documents.isEmpty()) Empty("Bills, receipts and papers, kept in your own Google Drive.")
    else Panel {
        documents.forEach { d ->
            Row(
                Modifier.fillMaxWidth().clickable { m.sheet = Sheet.DocumentView(d) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Paperclip, null, Modifier.size(18.dp), p.third)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    T(d.name, 15, 600, lines = 1)
                    T(
                        if (d.driveId != null) "In Drive · ${day(d.added)}" else "Waiting to upload",
                        12, color = if (d.driveId != null) p.sub else p.accent,
                    )
                }
                T("${(d.size + 1023) / 1024} KB", 12, color = p.sub)
            }
        }
    }
    Add("Add a document") { pick.launch(arrayOf("*/*")) }
    if (m.life.documents.any { it.driveId == null }) Add("Upload waiting files to Drive") { m.connectDrive() }

    Section("My card")
    val qr = m.core.cardQr()
    if (qr == null) Empty("Add your details and share them with a QR code.")
    else Panel {
        val profile = m.core.profile()
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            T(profile.name, 24, 600, family = p.heading)
            if (profile.title.isNotEmpty()) T(profile.title, 13, color = p.sub)
            Spacer(Modifier.height(12.dp))
            // Always dark on white, with a margin, so any camera can read it.
            Box(Modifier.width(240.dp).aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(16.dp)) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
                    val n = qr.width.toInt()
                    val cell = size.width / n
                    qr.dark.forEachIndexed { i, dark ->
                        if (dark) drawRect(Color.Black, Offset(i % n * cell, i / n * cell), Size(cell + .5f, cell + .5f))
                    }
                }
            }
            T("Scan to save my contact", 12, color = p.sub, modifier = Modifier.padding(top = 8.dp))
        }
    }
    Add(if (qr == null) "Create my card" else "Edit my card") { m.sheet = Sheet.CardEdit }
}
