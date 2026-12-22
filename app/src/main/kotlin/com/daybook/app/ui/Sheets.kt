@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.daybook.app.ui

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.daybook.app.MainViewModel
import com.daybook.app.Sheet
import com.daybook.app.clock
import com.daybook.app.flag
import com.daybook.app.platform.Keys
import com.daybook.app.platform.Steps
import com.daybook.app.platform.Voice
import kotlinx.coroutines.delay
import uniffi.daybook_core.Entry
import uniffi.daybook_core.Note
import java.util.Calendar

@Composable
fun Sheets(m: MainViewModel) {
    val sheet = m.sheet ?: return
    ModalBottomSheet(
        onDismissRequest = { m.sheet = null },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LocalPalette.current.card,
    ) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
            when (sheet) {
                Sheet.Capture -> Capture(m)
                Sheet.Settings -> SettingsSheet(m)
                Sheet.Search -> Search(m)
                is Sheet.Edit -> Edit(m, sheet.entry)
                is Sheet.Review -> Review(m, sheet.note)
            }
        }
    }
}

@Composable
private fun Title(text: String) {
    T(text, 22, 700, family = LocalPalette.current.heading, modifier = Modifier.padding(bottom = 14.dp))
}

@Composable
private fun Field(value: String, label: String, number: Boolean = false, secret: Boolean = false, lines: Int = 1, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth().padding(bottom = 10.dp), label = { T(label, 12, color = LocalPalette.current.sub) },
        singleLine = lines == 1, minLines = lines,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
    )
}

@Composable
private fun Capture(m: MainViewModel) {
    val context = LocalContext.current
    val p = LocalPalette.current
    val voice = remember { Voice(context) }
    var text by remember { mutableStateOf("") }
    var recording by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    val levels = remember { mutableStateListOf<Float>() }
    DisposableEffect(Unit) { onDispose { voice.release() } }
    LaunchedEffect(recording) {
        while (recording) {
            levels.add(voice.level())
            if (levels.size > 36) levels.removeAt(0)
            delay(90)
        }
    }

    fun toggle() {
        when {
            recording -> {
                recording = false
                voice.stopRecording()?.let {
                    m.captureAudio(it.path)
                    m.sheet = null
                }
            }
            Keys.get(context, Keys.GROQ) != null -> runCatching { voice.record() }
                .onSuccess { levels.clear(); recording = true }
                .onFailure { Toast.makeText(context, "Could not start the microphone", Toast.LENGTH_SHORT).show() }
            voice.onDeviceAvailable -> {
                listening = true
                voice.listen({ text = (text + " " + it).trim() }) { listening = false }
            }
            else -> Toast.makeText(context, "Add a Groq key in Settings to use voice", Toast.LENGTH_LONG).show()
        }
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) toggle() }
    Title("What happened?")
    Field(text, "spent 120 on tea · dentist friday 5pm", lines = 3) { text = it }
    if (recording) {
        Row(Modifier.fillMaxWidth().height(48.dp), Arrangement.spacedBy(3.dp), Alignment.CenterVertically) {
            levels.forEach { Box(Modifier.width(4.dp).height((4 + it * 40).dp).clip(CircleShape).background(p.accent)) }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(56.dp).clip(CircleShape).background(if (recording || listening) p.second else p.accent).clickable {
                if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) toggle()
                else ask.launch(Manifest.permission.RECORD_AUDIO)
            },
            Alignment.Center,
        ) { Icon(if (recording) Icons.Square else Icons.Mic, if (recording) "Stop" else "Record", Modifier.size(24.dp), p.onAccent) }
        T(
            if (recording) "Recording. Tap to stop." else if (listening) "Listening…" else "",
            13, color = p.sub, modifier = Modifier.weight(1f).padding(start = 12.dp),
        )
        Button(onClick = { m.capture(text); m.sheet = null }, enabled = text.isNotBlank()) { T("Save", 14, 700, p.onAccent) }
    }
}

@Composable
private fun Edit(m: MainViewModel, e: Entry) {
    val context = LocalContext.current
    var title by remember(e.id) { mutableStateOf(e.title) }
    var amount by remember(e.id) { mutableStateOf(if (e.kind == "expense") (e.amount / 100.0).toString().removeSuffix(".0") else e.amount.toString()) }
    var progress by remember(e.id) { mutableStateOf(e.progress.toString()) }
    var due by remember(e.id) { mutableStateOf(e.due) }
    var done by remember(e.id) { mutableStateOf(e.done) }
    Title("Edit ${e.kind}")
    Field(title, "Title") { title = it }
    if (e.kind == "expense") Field(amount, "Amount in ₹", number = true) { amount = it }
    if (e.kind == "goal") {
        Field(amount, "Target (use 100 for a percentage)", number = true) { amount = it }
        Field(progress, "Progress so far", number = true) { progress = it }
    }
    if (e.kind == "event" || e.kind == "goal") {
        OutlinedButton(onClick = {
            val c = Calendar.getInstance().apply { timeInMillis = (due ?: (System.currentTimeMillis() / 1000)) * 1000 }
            DatePickerDialog(context, { _, y, mo, d ->
                c.set(y, mo, d)
                TimePickerDialog(context, { _, h, min ->
                    c.set(Calendar.HOUR_OF_DAY, h)
                    c.set(Calendar.MINUTE, min)
                    c.set(Calendar.SECOND, 0)
                    due = c.timeInMillis / 1000
                }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), false).show()
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
        }) { T(due?.let { "${day(it)}, ${time(it)}" } ?: "Set a date") }
    }
    if (e.kind == "event") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("Done", modifier = Modifier.weight(1f))
            Switch(done, { done = it })
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { m.core.deleteEntry(e.id); m.sheet = null; m.changed() }) { T("Delete", 14, 700, LocalPalette.current.second.takeIf { LocalPalette.current.dark } ?: LocalPalette.current.accent) }
        Spacer(Modifier.weight(1f))
        Button(onClick = {
            val value = amount.toDoubleOrNull()
            val newAmount = when {
                value == null -> e.amount
                e.kind == "expense" -> Math.round(value * 100)
                else -> value.toLong()
            }
            m.core.updateEntry(e.copy(title = title.trim().ifEmpty { e.title }, amount = newAmount, progress = progress.toLongOrNull() ?: e.progress, due = due, done = done))
            m.sheet = null
            m.changed()
        }) { T("Save", 14, 700, LocalPalette.current.onAccent) }
    }
}

@Composable
private fun Review(m: MainViewModel, n: Note) {
    var amount by remember(n.id) { mutableStateOf("") }
    Title("File this note")
    T(n.text.ifEmpty { "Voice note, not yet transcribed" }, 16, modifier = Modifier.padding(bottom = 12.dp))
    Field(amount, "Amount in ₹ (for an expense)", number = true) { amount = it }
    listOf("expense" to "Expense", "work" to "Work", "event" to "Reminder in 1 hour", "goal" to "Goal", "note" to "Just a note").forEach { (kind, label) ->
        OutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            enabled = kind != "expense" || amount.toDoubleOrNull() != null,
            onClick = {
                val value = when (kind) {
                    "expense" -> Math.round(amount.toDouble() * 100)
                    "goal" -> 100L
                    else -> 0L
                }
                m.core.fileAs(n.id, kind, value, clock())
                m.sheet = null
                m.changed()
            },
        ) { T(label) }
    }
    TextButton(onClick = { m.core.deleteNote(n.id); m.sheet = null; m.changed() }) { T("Delete note") }
}

@Composable
private fun Search(m: MainViewModel) {
    var query by remember { mutableStateOf("") }
    Title("Search")
    Field(query, "tea, bank, signup…") { query = it }
    val found = remember(query) { if (query.isBlank()) emptyList() else m.core.search(query) }
    found.forEach { e -> EntryRow(e, "${day(e.at)} · ${e.kind}") { m.sheet = Sheet.Edit(e) } }
    if (query.isNotBlank() && found.isEmpty()) Empty("Nothing matches.")
}

@Composable
private fun SettingsSheet(m: MainViewModel) {
    val context = LocalContext.current
    val core = m.core
    val p = LocalPalette.current
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    Title("Settings")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("system" to "Follow phone", "light" to "Journal", "dark" to "Activity").forEach { (value, label) ->
            FilterChip(m.theme == value, { m.chooseTheme(value) }, { T(label, 12) })
        }
    }

    Section("AI keys")
    T("Encrypted on this phone. Only used for notes the offline rules cannot read.", 12, color = p.sub)
    var groq by remember { mutableStateOf("") }
    var gemini by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(0) }
    val hasGroq = remember(saved) { Keys.get(context, Keys.GROQ) != null }
    val hasGemini = remember(saved) { Keys.get(context, Keys.GEMINI) != null }
    Field(groq, if (hasGroq) "Groq key saved · paste to replace" else "Groq key", secret = true) { groq = it }
    Field(gemini, if (hasGemini) "Gemini key saved · paste to replace" else "Gemini key", secret = true) { gemini = it }
    Row {
        Button(enabled = groq.isNotBlank() || gemini.isNotBlank(), onClick = {
            if (groq.isNotBlank()) Keys.set(context, Keys.GROQ, groq)
            if (gemini.isNotBlank()) Keys.set(context, Keys.GEMINI, gemini)
            groq = ""; gemini = ""; saved++
            toast("Keys saved")
            m.processPending()
        }) { T("Save keys", 13, 700, p.onAccent) }
        TextButton(onClick = { Keys.set(context, Keys.GROQ, ""); Keys.set(context, Keys.GEMINI, ""); saved++ }) { T("Remove keys", 13) }
    }

    Section("Automatic tracking")
    var tick by remember { mutableStateOf(0) }
    fun on(key: String) = tick.let { context.flag(key) }
    fun setFlag(key: String, value: Boolean) {
        core.setSetting(key, if (value) "1" else "0")
        tick++
        m.changed()
    }
    val askSteps = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) { setFlag("steps_on", true); Steps.sample(context) { m.refresh() } } else toast("Permission is needed to count steps")
    }
    val askCalendar = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++; m.refresh() }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) { askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }

    Toggle("Count steps", "From the phone's own sensor", on("steps_on")) {
        if (!it) { setFlag("steps_on", false); Steps.forget(context) }
        else if (Steps.granted(context)) { setFlag("steps_on", true); Steps.sample(context) { m.refresh() } }
        else askSteps.launch(Manifest.permission.ACTIVITY_RECOGNITION)
    }
    Toggle("Read payment notifications", "UPI, bank and SMS apps. Also allow notification access.", on("payments_on")) {
        setFlag("payments_on", it)
        if (it) context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }
    Toggle("Morning and night summary", "7:00 and 21:00", on("summaries_on")) { setFlag("summaries_on", it) }
    TextButton(onClick = { askCalendar.launch(Manifest.permission.READ_CALENDAR) }) { T("Show phone calendar in Plan", 13) }
    TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }) {
        T("Battery settings (let Daybook run)", 13)
    }

    Section("Limits")
    var daily by remember { mutableStateOf((m.data.dailyBudget / 100).toString()) }
    var monthly by remember { mutableStateOf((m.data.monthlyBudget / 100).toString()) }
    var walk by remember { mutableStateOf((m.data.walkGoalM / 1000.0).toString()) }
    var stride by remember { mutableStateOf(core.setting("stride_cm") ?: "74") }
    Field(daily, "Daily budget ₹", number = true) { daily = it }
    Field(monthly, "Monthly budget ₹", number = true) { monthly = it }
    Field(walk, "Walk goal in km", number = true) { walk = it }
    Field(stride, "Step length in cm", number = true) { stride = it }
    Button(onClick = {
        daily.toLongOrNull()?.let { core.setSetting("daily_budget", (it * 100).toString()) }
        monthly.toLongOrNull()?.let { core.setSetting("monthly_budget", (it * 100).toString()) }
        walk.toDoubleOrNull()?.let { core.setSetting("walk_goal_m", Math.round(it * 1000).toString()) }
        stride.toIntOrNull()?.let { core.setSetting("stride_cm", it.toString()) }
        m.changed()
        toast("Saved")
    }) { T("Save limits", 13, 700, p.onAccent) }

    Section("Backup")
    T("Your data lives only on this phone. API keys are never included.", 12, color = p.sub)
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(core.exportJson().toByteArray()) } }
            .onSuccess { toast("Backup saved") }.onFailure { toast("Backup failed") }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching { core.importJson(context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }) }
            .onSuccess { m.changed(); toast("Restored") }.onFailure { toast("That file is not a Daybook backup") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { export.launch("daybook-backup.json") }) { T("Export") }
        OutlinedButton(onClick = { restore.launch(arrayOf("application/json")) }) { T("Restore (replaces all)") }
    }
}

@Composable
private fun Toggle(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(title, 15, 600)
            T(sub, 12, color = LocalPalette.current.sub)
        }
        Switch(checked, onChange)
    }
}
