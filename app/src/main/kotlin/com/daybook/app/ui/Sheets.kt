@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.daybook.app.ui

import androidx.compose.material3.HorizontalDivider
import com.daybook.app.platform.Payments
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.unit.dp
import com.daybook.app.MainViewModel
import com.daybook.app.Sheet
import com.daybook.app.clock
import com.daybook.app.flag
import com.daybook.app.platform.Cloud
import com.daybook.app.platform.online
import com.daybook.app.platform.Steps
import com.daybook.app.platform.Voice
import kotlinx.coroutines.delay
import uniffi.daybook_core.Entry
import uniffi.daybook_core.Note
import uniffi.daybook_core.categoryFor
import java.util.Calendar

@Composable
fun Sheets(m: MainViewModel) {
    val sheet = m.sheet ?: return
    ModalBottomSheet(
        onDismissRequest = { m.sheet = null },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LocalPalette.current.sheet,
    ) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
            when (sheet) {
                Sheet.Capture -> Capture(m)
                Sheet.Settings -> SettingsSheet(m)
                Sheet.Me -> ProfilePage(m)
                Sheet.Expense -> ExpenseForm(m)
                Sheet.Income -> MoneyForm(m, "income")
                Sheet.Balance -> BalanceForm(m)
                is Sheet.Today -> TodayDetail(m, sheet.card)
                is Sheet.Spending -> SpendingDetail(m, sheet.category, sheet.from, sheet.to, sheet.period)
                is Sheet.NewEvent -> EventForm(m, sheet.at)
                Sheet.CardEdit -> CardForm(m)
                is Sheet.Recurring -> SubscriptionForm(m, sheet.item)
                is Sheet.HabitEdit -> HabitForm(m, sheet.habit)
                is Sheet.CheckIn -> CheckInForm(m, sheet.habitId, sheet.day)
                is Sheet.DocumentView -> DocumentSheet(m, sheet.doc)
                Sheet.Widgets -> WidgetGallery(m)
                is Sheet.CardView -> CardPreview(m, sheet.id)
                is Sheet.SavedCard -> CardForm(m, sheet.card)
                Sheet.Search -> Search(m)
                is Sheet.Edit -> Edit(m, sheet.entry)
                is Sheet.Review -> Review(m, sheet.note)
            }
        }
    }
}

@Composable
fun Title(text: String) {
    T(text, 22, 700, family = LocalPalette.current.heading, modifier = Modifier.padding(bottom = 14.dp))
}

@Composable
fun Field(value: String, label: String, number: Boolean = false, lines: Int = 1, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth().padding(bottom = 10.dp), label = { T(label, 12, color = LocalPalette.current.sub) },
        singleLine = lines == 1, minLines = lines,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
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
            context.online() -> runCatching { voice.record() }
                .onSuccess { levels.clear(); recording = true }
                .onFailure { Toast.makeText(context, "Could not start the microphone", Toast.LENGTH_SHORT).show() }
            voice.onDeviceAvailable -> {
                listening = true
                voice.listen({ text = (text + " " + it).trim() }) { listening = false }
            }
            else -> Toast.makeText(context, "Voice needs an internet connection", Toast.LENGTH_LONG).show()
        }
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) toggle() }
    LaunchedEffect(Unit) {
        if (m.speakNow) {
            m.speakNow = false
            ask.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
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
    HorizontalDivider(Modifier.padding(top = 18.dp, bottom = 6.dp), color = p.line)
    // Anything already typed goes into the note.
    fun note(checklist: Boolean) { m.sheet = null; m.notes = true; m.newMemo(checklist, body = if (checklist) "" else text) }
    SheetRow(Icons.Pencil, "Write a note") { note(false) }
    SheetRow(Icons.SquareCheck, "Make a checklist") { note(true) }
    SheetRow(Icons.StickyNote, "All notes", m.noteCount) { m.sheet = null; m.notes = true }
}

@Composable
private fun Edit(m: MainViewModel, e: Entry) {
    val context = LocalContext.current
    var title by remember(e.id) { mutableStateOf(e.title) }
    var amount by remember(e.id) { mutableStateOf(if (e.kind == "expense" || e.kind == "income") (e.amount / 100.0).toString().removeSuffix(".0") else e.amount.toString()) }
    var progress by remember(e.id) { mutableStateOf(e.progress.toString()) }
    var due by remember(e.id) { mutableStateOf(e.due) }
    var done by remember(e.id) { mutableStateOf(e.done) }
    var happened by remember(e.id) { mutableStateOf(e.at) }
    var category by remember(e.id) { mutableStateOf(e.category) }
    val money = e.kind == "expense" || e.kind == "income"
    var returned by remember(e.id) { mutableStateOf(e.kind == "income") }
    Title("Edit ${e.kind}")
    Field(title, "Title") { title = it }
    if (money) {
        Field(amount, "Amount in ₹", number = true) { amount = it }
        WhenPicker(happened) { happened = it }
        // An expense that has more payments added to it stays an expense.
        if (returned || m.core.payments(e.id).size <= 1) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                T("Money returned or received", 14, 600, modifier = Modifier.weight(1f))
                OnOff(returned, { returned = it })
            }
        }
    }
    if (e.kind == "expense" && !returned) {
        CategoryPicker(category) { category = it }
        Payments(m, e)
    }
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
    if (e.kind == "note") {
        T("Turn into", 12, 700, LocalPalette.current.sub)
        Field(amount.takeIf { it != "0" } ?: "", "Amount in ₹ (for an expense)", number = true) { amount = it }
        fun turn(kind: String, value: Long = 0, at: Long? = null) {
            val category = if (kind == "expense") categoryFor(title) else ""
            m.core.updateEntry(e.copy(kind = kind, title = title, amount = value, category = category, due = at))
            m.sheet = null
            m.changed()
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { turn("task") }) { T("Task", 12) }
            OutlinedButton(onClick = { turn("event", at = System.currentTimeMillis() / 1000 + 3600) }) { T("Reminder", 12) }
            OutlinedButton(
                enabled = (amount.toDoubleOrNull() ?: 0.0) > 0,
                onClick = { turn("expense", Math.round(amount.toDouble() * 100)) },
            ) { T("Expense", 12) }
        }
    }
    if (e.kind == "expense") {
        val receipt = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { m.addDocument(it, e.id) }
        }
        m.life.documents.filter { d -> m.core.payments(e.id).any { it.id == d.entryId } }.forEach { d ->
            TextButton(onClick = { m.openDocument(d) }) { T("Receipt: ${d.name}", 13) }
        }
        OutlinedButton(onClick = { receipt.launch(arrayOf("image/*", "application/pdf")) }) { T("Attach receipt", 13) }
    }
    if (e.kind == "event" || e.kind == "task") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("Done", modifier = Modifier.weight(1f))
            OnOff(done, { done = it })
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { m.core.deleteEntry(e.id, clock()); m.sheet = null; m.changed() }) { T("Delete", 14, 700, LocalPalette.current.accent) }
        Spacer(Modifier.weight(1f))
        Button(onClick = {
            val value = amount.toDoubleOrNull()
            val newAmount = when {
                value == null -> e.amount
                money -> Math.round(value * 100)
                else -> value.toLong()
            }
            m.core.updateEntry(e.copy(title = title.trim().ifEmpty { e.title }, amount = newAmount, progress = progress.toLongOrNull() ?: e.progress, due = due, done = done, at = happened,
                kind = if (!money) e.kind else if (returned) "income" else "expense",
                category = if (!money) category else if (returned) "" else category.ifEmpty { categoryFor(title) },
            ))
            m.sheet = null
            m.changed()
        }) { T("Save", 14, 700, LocalPalette.current.onAccent) }
    }
}

/** The total of an expense, its payments, and a way to add another. */
@Composable
private fun Payments(m: MainViewModel, e: Entry) {
    val p = LocalPalette.current
    val all = remember(e.id, m.data) { m.core.payments(e.id) }
    var adding by remember(e.id) { mutableStateOf(false) }
    var more by remember(e.id) { mutableStateOf("") }
    var note by remember(e.id) { mutableStateOf("") }
    var on by remember(e.id) { mutableStateOf(System.currentTimeMillis() / 1000) }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        T("TOTAL", 11, 700, p.sub)
        T(rupees(all.sumOf { it.amount }), 32, 700, family = p.heading)
        if (all.size > 1) all.forEach { part ->
            Row(Modifier.fillMaxWidth().clickable { m.sheet = Sheet.Edit(part) }.padding(vertical = 8.dp)) {
                T("${day(part.at)}, ${time(part.at)}" + part.title.substringAfter(" · ", "").let { if (it.isEmpty()) "" else " · $it" }, 13, modifier = Modifier.weight(1f))
                T(rupees(part.amount), 13, 700, if (part.id == e.id) p.accent else p.text)
            }
        }
        if (!adding) Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            T("Add more to this", 14, 700, p.onAccent)
        } else {
            Field(more, "Extra amount in ₹", number = true) { more = it }
            Field(note, "What for (optional)") { note = it }
            WhenPicker(on) { on = it }
            val value = more.replace(",", "").toDoubleOrNull()?.takeIf { it > 0 }
            Button(enabled = value != null, modifier = Modifier.fillMaxWidth(), onClick = {
                m.core.addMore(e.id, Math.round(value!! * 100), note, on)
                adding = false
                more = ""
                note = ""
                m.changed()
            }) { T("Add to total", 14, 700, p.onAccent) }
        }
    }
}

@Composable
private fun Review(m: MainViewModel, n: Note) {
    var amount by remember(n.id) { mutableStateOf("") }
    Title("File this note")
    T(n.text.ifEmpty { "Voice note, not yet transcribed" }, 16, modifier = Modifier.padding(bottom = 12.dp))
    Field(amount, "Amount in ₹ (for an expense)", number = true) { amount = it }
    listOf("expense" to "Expense", "work" to "Work", "event" to "Reminder in 1 hour", "note" to "Just a note").forEach { (kind, label) ->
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
    Row(
        Modifier.fillMaxWidth().clickable { m.sheet = Sheet.Me }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(m, 56.dp) { m.sheet = Sheet.Me }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            T(m.name.ifEmpty { "Add your name" }, 18, 700, family = p.heading)
            T("Profile, photo and your stats", 12, color = p.sub)
        }
        T("›", 22, 700, p.sub)
    }
    Group("Appearance") {
        T("Look", 12, 700, p.sub)
        Style.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { FilterChip(Style.of(m.style) == it, { m.chooseStyle(it.key) }, { T(it.label, 12) }) }
            }
        }
        if (Style.of(m.style).hasDark) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to "Follow phone", "light" to "Light", "dark" to "Dark").forEach { (value, label) ->
                    FilterChip(m.theme == value, { m.chooseTheme(value) }, { T(label, 12) })
                }
            }
        }
        TextButton(onClick = { m.sheet = Sheet.Widgets }) { T("Choose home screen widgets", 13, 700) }
    }
    Group("Tracking and reminders") {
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
        val openAccess = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { Payments.reconnect(context); tick++ }
        Toggle("Read payment notifications", "UPI, bank and SMS apps", on("payments_on")) {
            setFlag("payments_on", it)
            if (it && !Payments.allowed(context)) openAccess.launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        if (on("payments_on")) {
            val allowed = tick.let { Payments.allowed(context) }
            val seen = Payments.added.let { Payments.prefs(context) }
            T(
                when {
                    !allowed -> "Not working: Android has not allowed notification access."
                    !Payments.connected -> "Allowed, but Android has not connected it. Switch the access off and on again."
                    seen.contains("last") -> "Working. Last payment read: ${seen.getString("last", "")}, ${day(seen.getLong("last_at", 0))} ${time(seen.getLong("last_at", 0))}"
                    else -> "Working. No payment read yet."
                },
                12, 600, if (allowed && Payments.connected) p.sub else p.accent,
            )
            if (!allowed || !Payments.connected) TextButton(onClick = { openAccess.launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
                T("Open notification access", 13, 700)
            }
        }
        Toggle("Morning and night summary", "7:00 and 21:00", on("summaries_on")) { setFlag("summaries_on", it) }
        TextButton(onClick = { askCalendar.launch(Manifest.permission.READ_CALENDAR) }) { T("Show phone calendar in Plan", 13) }
        TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }) {
            T("Battery settings (let Daybook run)", 13)
        }
    }
    Group("Budget and walking") {
        var daily by remember { mutableStateOf((m.data.dailyBudget / 100).toString()) }
        var monthly by remember { mutableStateOf((m.data.monthlyBudget / 100).toString()) }
        var walk by remember { mutableStateOf((m.data.walkGoalM / 1000.0).toString()) }
        var stride by remember { mutableStateOf(core.setting("stride_cm") ?: "74") }
        Field(daily, "Daily budget ₹", number = true) { daily = it }
        Field(monthly, "Monthly money ₹", number = true) { monthly = it }
        Field(walk, "Walk goal in km", number = true) { walk = it }
        Field(stride, "Step length in cm", number = true) { stride = it }
        Button(onClick = {
            daily.toLongOrNull()?.let { core.setSetting("daily_budget", (it * 100).toString()) }
            monthly.toLongOrNull()?.let { if (it * 100 != m.data.monthlyBudget) core.setMoney(it * 100, null, clock()) }
            walk.toDoubleOrNull()?.let { core.setSetting("walk_goal_m", Math.round(it * 1000).toString()) }
            stride.toIntOrNull()?.let { core.setSetting("stride_cm", it.toString()) }
            m.changed()
            toast("Saved")
        }) { T("Save limits", 13, 700, p.onAccent) }
    }
    Group("Privacy and account") {
        var lock by remember { mutableStateOf(core.setting("app_lock") != "0") }
        Toggle("App lock", "Fingerprint or phone PIN when you open Daybook", lock) {
            core.setSetting("app_lock", if (it) "1" else "0")
            lock = it
        }
        T(Cloud.email(context), 15, 600)
        T("Your journal is backed up to your account after each change.", 12, color = p.sub)
        var confirmDelete by remember { mutableStateOf(false) }
        Row {
            // Files never sent to Drive exist nowhere else, so signing out would lose them.
            val onlyHere = m.life.documents.count { it.driveId == null }
            var confirmOut by remember { mutableStateOf(false) }
            TextButton(onClick = { if (onlyHere == 0 || confirmOut) m.signOut() else confirmOut = true }) {
                T(if (confirmOut) "Tap again: $onlyHere files will be lost" else "Sign out", 13, 700)
            }
            TextButton(onClick = { if (confirmDelete) m.deleteAccount() else confirmDelete = true }) {
                T(if (confirmDelete) "Tap again to delete for good" else "Delete account", 13, color = p.accent)
            }
        }
    }
    Group("Documents") {
        val waiting = m.life.documents.count { it.driveId == null }
        T("Files and card photos are saved on this phone, not in your account backup. Google Drive is optional and asks for your Google account once.", 12, color = p.sub)
        OutlinedButton(enabled = !m.busy, onClick = { m.connectDrive() }) {
            T(if (waiting > 0) "Back up $waiting to Google Drive" else "Connect Google Drive", 13, 700)
        }
    }
    Group("Backup file") {
        T("A file copy you keep yourself.", 12, color = p.sub)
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
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    T(title.uppercase(), 11, 700, p.accent, modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp))
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.line.copy(alpha = .3f)).padding(14.dp),
        content = content,
    )
}

@Composable
private fun Toggle(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(title, 15, 600)
            T(sub, 12, color = LocalPalette.current.sub)
        }
        OnOff(checked, onChange)
    }
}
