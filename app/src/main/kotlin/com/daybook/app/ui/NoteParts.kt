@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.daybook.app.ui

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.daybook.app.MainViewModel
import com.daybook.app.platform.Drive
import uniffi.daybook_core.Memo
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

private class Tint(val name: String, val light: Long, val dark: Long)

/** A note stores its place in this list, so only ever add to the end. */
private val tints = listOf(
    Tint("No colour", 0, 0),
    Tint("Coral", 0xFFFAAFA8, 0xFF77172E), Tint("Peach", 0xFFF6B28F, 0xFF692B17), Tint("Sand", 0xFFFFF8B8, 0xFF7C4A03),
    Tint("Mint", 0xFFE2F6D3, 0xFF264D3B), Tint("Sage", 0xFFB4DDD3, 0xFF0C625D), Tint("Fog", 0xFFD4E4ED, 0xFF256377),
    Tint("Storm", 0xFFAECCDC, 0xFF284255), Tint("Dusk", 0xFFD3BFDB, 0xFF472E5B), Tint("Blossom", 0xFFF6E2DD, 0xFF6C394F),
    Tint("Clay", 0xFFE9E3D4, 0xFF4B443A), Tint("Chalk", 0xFFE3E4E8, 0xFF33363B),
)

fun noteColor(color: Long, p: Palette, none: Color): Color =
    tints.getOrNull(color.toInt())?.takeIf { color > 0 }?.let { Color(if (p.dark) it.dark else it.light) } ?: none

/** Quiet text that can still be read on a coloured note. */
fun noteSub(color: Long, p: Palette): Color = if (color > 0) p.text.copy(alpha = .72f) else p.sub

fun remindText(at: Long) = "${day(at)}, ${time(at)}"

fun Context.say(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

@Composable
fun NoteButton(icon: ImageVector, label: String, enabled: Boolean = true, tint: Color = LocalPalette.current.text, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).clip(CircleShape).clickable(enabled, role = Role.Button, onClick = onClick), Alignment.Center) {
        Icon(icon, label, Modifier.size(22.dp), if (enabled) tint else tint.copy(alpha = .3f))
    }
}

@Composable
fun NoteChip(icon: ImageVector?, text: String, quiet: Boolean = false, onClick: (() -> Unit)? = null) {
    val p = LocalPalette.current
    val ink = if (quiet) p.text.copy(alpha = .6f) else p.text
    Row(
        Modifier.clip(CircleShape).background(p.text.copy(alpha = .09f)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = if (onClick != null) 12.dp else 8.dp, vertical = if (onClick != null) 9.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(13.dp), ink); Spacer(Modifier.width(5.dp)) }
        T(text, 12, 500, ink, lines = 1)
    }
}

@Composable
fun NoteMenuItem(icon: ImageVector, text: String, onClick: () -> Unit) =
    DropdownMenuItem({ T(text, 15) }, onClick, leadingIcon = { Icon(icon, null, Modifier.size(20.dp), LocalPalette.current.text) })

@Composable
fun NoteSheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(
    onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = LocalPalette.current.sheet,
) {
    Column(
        Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        content = content,
    )
}

@Composable
fun SheetRow(icon: ImageVector, text: String, detail: String = "", onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(21.dp), p.text)
        T(text, 15, modifier = Modifier.weight(1f).padding(start = 16.dp, end = 8.dp))
        if (detail.isNotEmpty()) T(detail, 13, color = p.sub)
    }
}

@Composable
fun ColorSheet(chosen: Long?, onClose: () -> Unit, onPick: (Long) -> Unit) = NoteSheet(onClose) {
    val p = LocalPalette.current
    Title("Colour")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        tints.forEachIndexed { i, tint ->
            val on = chosen == i.toLong()
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(noteColor(i.toLong(), p, p.bg))
                    .border(if (on) 2.dp else 1.dp, if (on) p.text else p.line, CircleShape)
                    .clickable(role = Role.Button) { onPick(i.toLong()) }.semantics { contentDescription = tint.name; selected = on },
                Alignment.Center,
            ) {
                if (on) Icon(Icons.Check, null, Modifier.size(20.dp), p.text)
                else if (i == 0) Icon(Icons.X, null, Modifier.size(18.dp), p.sub)
            }
        }
    }
}

private fun LocalDateTime.epoch() = atZone(ZoneId.systemDefault()).toEpochSecond()

/** Picks a time to be reminded, or null to take the reminder off. Closes itself. `ask` comes from rememberNotifyAsk. */
@Composable
fun ReminderSheet(current: Long?, ask: () -> Unit, onClose: () -> Unit, onPick: (Long?) -> Unit) = NoteSheet(onClose) {
    val context = LocalContext.current
    fun choose(at: Long) {
        if (at <= System.currentTimeMillis() / 1000) return context.say("That time has already passed")
        ask()
        onPick(at)
        onClose()
    }
    Title("Remind me")
    val now = LocalDateTime.now()
    val tonight = listOf(18, 20, 22).firstOrNull { now.hour < it - 1 }?.let { now.toLocalDate().atTime(it, 0).epoch() }
    val tomorrow = LocalDate.now().plusDays(1).atTime(8, 0).epoch()
    val monday = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY)).atTime(8, 0).epoch()
    if (tonight != null) SheetRow(Icons.Bell, "Later today", time(tonight)) { choose(tonight) }
    SheetRow(Icons.Sun, "Tomorrow morning", time(tomorrow)) { choose(tomorrow) }
    SheetRow(Icons.Calendar, "Next week", at("EEE h:mm a", monday)) { choose(monday) }
    SheetRow(Icons.Pencil, "Pick a date and time") {
        val from = current?.takeIf { it > System.currentTimeMillis() / 1000 } ?: tomorrow
        pickDate(context, from) { d -> pickTime(context, d) { choose(it - it % 60) } }
    }
    if (current != null) SheetRow(Icons.Trash2, "Remove reminder", remindText(current)) { onPick(null); onClose() }
}

/** Ticks labels on and off, and makes new ones. */
@Composable
fun LabelSheet(m: MainViewModel, on: (String) -> Boolean, onClose: () -> Unit, onToggle: (String, Boolean) -> Unit) = NoteSheet(onClose) {
    val p = LocalPalette.current
    var text by remember { mutableStateOf("") }
    Title("Label note")
    Field(text, "Enter label name") { text = it }
    val name = text.trim()
    if (name.isNotEmpty() && m.life.memoLabels.none { it.equals(name, true) }) SheetRow(Icons.Plus, "Create \"$name\"") {
        m.core.addMemoLabel(name)
        onToggle(name, true)
        m.changed()
        text = ""
    }
    m.life.memoLabels.filter { it.contains(name, true) }.forEach { label ->
        val has = on(label)
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { onToggle(label, !has) }.semantics { selected = has }.heightIn(min = 50.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Tag, null, Modifier.size(20.dp), p.sub)
            T(label, 15, modifier = Modifier.weight(1f).padding(horizontal = 16.dp))
            Icon(if (has) Icons.SquareCheck else Icons.Square, null, Modifier.size(22.dp), p.text)
        }
    }
    if (m.life.memoLabels.isEmpty() && name.isEmpty()) Empty("Type a name to make your first label.")
}

@Composable
fun NoteConfirm(title: String, text: String, action: String, onClose: () -> Unit, onYes: () -> Unit) {
    val p = LocalPalette.current
    AlertDialog(
        onDismissRequest = onClose, containerColor = p.sheet,
        title = { T(title, 19, 700) }, text = { T(text, 14, color = p.sub) },
        confirmButton = { TextButton(onClick = { onClose(); onYes() }) { T(action, 14, 700) } },
        dismissButton = { TextButton(onClick = onClose) { T("Cancel", 14, 600) } },
    )
}

/** Asks to show notifications, if the phone has not allowed it yet. */
@Composable
fun rememberNotifyAsk(): () -> Unit {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (!it) context.say("Allow notifications for Daybook to get this reminder")
    }
    return {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

class PictureSource(val camera: () -> Unit, val gallery: () -> Unit)

/** Opens the camera or the gallery, copies what comes back in, and hands over its document id. */
@Composable
fun rememberPictures(m: MainViewModel, onAdded: (Long) -> Unit): PictureSource {
    val context = LocalContext.current
    val added by rememberUpdatedState(onAdded)
    var shot by rememberSaveable { mutableStateOf<Uri?>(null) }
    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = shot ?: return@rememberLauncherForActivityResult
        shot = null
        fun forget() { runCatching { context.contentResolver.delete(uri, null, null) } }
        // Bound now, so it lands on the note it was taken for.
        val give = added
        if (ok) m.addPicture(uri) { give(it); forget() } else forget()
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val give = added
        if (uri != null) m.addPicture(uri) { give(it) }
    }
    return PictureSource(
        camera = {
            runCatching {
                val folder = File(context.cacheDir, "open").apply { mkdirs() }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", File(folder, "note-${System.currentTimeMillis()}.jpg"))
                shot = uri
                take.launch(uri)
            }.onFailure { context.say("Could not open the camera") }
        },
        gallery = {
            runCatching { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                .onFailure { context.say("Could not open your pictures") }
        },
    )
}

/** Sends the words of a note, and the pictures this phone has, to another app. */
fun shareNote(context: Context, m: MainViewModel, n: Memo) {
    val words = if (n.checklist) n.items.joinToString("\n") { (if (it.indented) "    " else "") + (if (it.done) "[x] " else "[ ] ") + it.text } else n.body
    val text = listOf(n.title, words).filter { it.isNotBlank() }.joinToString("\n\n")
    val docs = n.images.mapNotNull { id -> m.life.documents.firstOrNull { it.id == id } }
    if (text.isBlank() && docs.isEmpty()) return context.say("This note is empty")
    runCatching {
        val uris = ArrayList(docs.mapNotNull { d ->
            Drive.local(context, d)?.let { file -> runCatching { FileProvider.getUriForFile(context, "${context.packageName}.files", file) }.getOrNull() }
        })
        val send = Intent(if (uris.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND)
            .setType(if (uris.isEmpty()) "text/plain" else "image/*").putExtra(Intent.EXTRA_SUBJECT, n.title).putExtra(Intent.EXTRA_TEXT, text)
        if (uris.size > 1) send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris) else uris.firstOrNull()?.let { send.putExtra(Intent.EXTRA_STREAM, it) }
        if (uris.isNotEmpty()) {
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri("", uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        }
        context.startActivity(Intent.createChooser(send, "Send note"))
    }.onFailure { context.say("Could not send this note") }
}
