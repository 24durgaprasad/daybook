package com.daybook.app.ui

import uniffi.daybook_core.categoryFor
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.daybook.app.MainViewModel
import com.daybook.app.Sheet
import com.daybook.app.clock
import uniffi.daybook_core.Document
import uniffi.daybook_core.Habit
import uniffi.daybook_core.Profile
import uniffi.daybook_core.Subscription
import java.util.Calendar

fun pickDate(context: Context, start: Long, onPick: (Long) -> Unit) {
    val c = Calendar.getInstance().apply { timeInMillis = start * 1000 }
    DatePickerDialog(context, { _, y, m, d ->
        c.set(y, m, d)
        onPick(c.timeInMillis / 1000)
    }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
}

private fun paise(text: String): Long? = text.replace(",", "").toDoubleOrNull()?.takeIf { it > 0 }?.let { Math.round(it * 100) }

@Composable
private fun Actions(save: String, enabled: Boolean, onSave: () -> Unit, onDelete: (() -> Unit)?) {
    val p = LocalPalette.current
    var sure by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onDelete != null) {
            TextButton(onClick = { if (sure) onDelete() else sure = true }) {
                T(if (sure) "Tap again to delete" else "Delete", 14, 700, p.accent)
            }
        }
        Spacer(Modifier.weight(1f))
        Button(onClick = onSave, enabled = enabled) { T(save, 14, 700, p.onAccent) }
    }
}

fun pickTime(context: Context, start: Long, onPick: (Long) -> Unit) {
    val c = Calendar.getInstance().apply { timeInMillis = start * 1000 }
    TimePickerDialog(context, { _, hour, minute ->
        c.set(Calendar.HOUR_OF_DAY, hour)
        c.set(Calendar.MINUTE, minute)
        onPick(c.timeInMillis / 1000)
    }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), false).show()
}

val CATEGORIES = listOf("food", "travel", "bills", "shopping", "health", "family", "other")

/** Two buttons: the day and the time of something. */
@Composable
fun WhenPicker(value: Long, onPick: (Long) -> Unit) {
    val context = LocalContext.current
    Row(Modifier.padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { pickDate(context, value, onPick) }) { T(at("EEE, d MMM yyyy", value)) }
        OutlinedButton(onClick = { pickTime(context, value, onPick) }) { T(time(value)) }
    }
}

@Composable
fun CategoryPicker(chosen: String, onPick: (String) -> Unit) {
    CATEGORIES.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { c -> FilterChip(chosen == c, { onPick(c) }, { T(c.replaceFirstChar { it.uppercase() }, 12) }) }
        }
    }
}

@Composable
fun ExpenseForm(m: MainViewModel) = MoneyForm(m, "expense")

@Composable
fun MoneyForm(m: MainViewModel, kind: String) {
    var amount by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(System.currentTimeMillis() / 1000) }
    var category by remember { mutableStateOf<String?>(null) }
    val income = kind == "income"
    Title(if (income) "Money returned or received" else "Add an expense")
    Field(amount, "Amount in ₹", number = true) { amount = it }
    Field(reason, if (income) "From" else "Reason") { reason = it }
    WhenPicker(date) { date = it }
    if (!income) CategoryPicker(category ?: categoryFor(reason)) { category = it }
    Actions("Save", paise(amount) != null, {
        m.core.addMoney(kind, paise(amount)!!, reason, date, category ?: "")
        m.sheet = null
        m.changed()
    }, null)
}

@Composable
fun BalanceForm(m: MainViewModel) {
    var monthly by remember { mutableStateOf((m.data.monthlyBudget / 100).toString()) }
    var actual by remember { mutableStateOf("") }
    fun paiseOf(text: String) = text.replace(",", "").toDoubleOrNull()?.let { Math.round(it * 100) }
    Title("Your monthly money")
    T("This amount is added every month. Anything left over stays with you.", 13, color = LocalPalette.current.sub, modifier = Modifier.padding(bottom = 10.dp))
    Field(monthly, "Every month, in ₹", number = true) { monthly = it }
    Field(actual, "Actually left right now (optional)", number = true) { actual = it }
    Actions("Save", paiseOf(monthly) != null, {
        m.core.setMoney(paiseOf(monthly)!!, paiseOf(actual), clock())
        m.sheet = null
        m.changed()
    }, null)
}

@Composable
fun EventForm(m: MainViewModel, start: Long) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var due by remember { mutableStateOf(start) }
    Title("New event")
    Field(title, "What is happening?") { title = it }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = {
            pickDate(context, due) { due = it }
        }) { T(at("EEE, d MMM yyyy", due)) }
        OutlinedButton(onClick = {
            val c = Calendar.getInstance().apply { timeInMillis = due * 1000 }
            TimePickerDialog(context, { _, hour, minute ->
                c.set(Calendar.HOUR_OF_DAY, hour)
                c.set(Calendar.MINUTE, minute)
                due = c.timeInMillis / 1000
            }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), false).show()
        }) { T(time(due)) }
    }
    Actions("Save", title.isNotBlank(), {
        m.core.addEvent(title, due, clock())
        m.sheet = null
        m.changed()
    }, null)
}

@Composable
fun SubscriptionForm(m: MainViewModel, s: Subscription?) {
    val context = LocalContext.current
    val p = LocalPalette.current
    var name by remember { mutableStateOf(s?.name ?: "") }
    var amount by remember { mutableStateOf(s?.let { (it.amount / 100.0).toString().removeSuffix(".0") } ?: "") }
    var cycle by remember { mutableStateOf(s?.cycle ?: "monthly") }
    var due by remember { mutableStateOf(s?.dueAt ?: (System.currentTimeMillis() / 1000)) }
    var remind by remember { mutableStateOf((s?.remindDays ?: 2).toString()) }
    Title(if (s == null) "New recurring payment" else "Recurring payment")
    Field(name, "Name (Netflix, EMI, rent…)") { name = it }
    Field(amount, "Amount in ₹", number = true) { amount = it }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("weekly", "monthly", "yearly").forEach {
            FilterChip(cycle == it, { cycle = it }, { T(it.replaceFirstChar { c -> c.uppercase() }, 12) })
        }
    }
    OutlinedButton(onClick = { pickDate(context, due) { due = it } }) { T("Next due: ${day(due)}") }
    Field(remind, "Remind me this many days before", number = true) { remind = it }
    if (s != null) {
        OutlinedButton(onClick = { m.core.paySubscription(s.id, clock()); m.sheet = null; m.changed() }, modifier = Modifier.fillMaxWidth()) {
            T("Mark as paid and add to spending", 13, 700, p.text)
        }
    }
    Actions("Save", name.isNotBlank() && paise(amount) != null, {
        m.core.saveSubscription(s?.id ?: 0, name, paise(amount)!!, cycle, due, remind.toLongOrNull() ?: 2, clock())
        m.sheet = null
        m.changed()
    }, s?.let { { m.core.deleteSubscription(it.id); m.sheet = null; m.changed() } })
}

@Composable
fun HabitForm(m: MainViewModel, h: Habit?) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var minute by remember { mutableStateOf<Long?>(null) }
    var photo by remember { mutableStateOf(false) }
    if (h != null) {
        // The sheet holds the habit as it was when opened.
        val now = m.life.habits.firstOrNull { it.id == h.id } ?: return
        val today = java.time.LocalDate.now().toEpochDay()
        val shared = m.life.posts.any { it.habitId == now.id && it.day == today }
        Title(now.name)
        T("${now.streak} day streak · best ${now.best}", 14, modifier = Modifier.padding(bottom = 8.dp))
        PhotoSwitch(now.photo) { m.core.setHabitPhoto(now.id, it); m.changed() }
        if (now.photo || shared) OutlinedButton(onClick = { m.sheet = Sheet.CheckIn(now.id) }, modifier = Modifier.fillMaxWidth()) {
            T(if (shared) "Edit today's check-in" else "Check in today", 13, 700)
        }
        CheckInHistory(m, now.id)
        Actions("Close", true, { m.sheet = null }, { m.deleteHabit(now.id) })
        return
    }
    Title("New habit")
    Field(name, "What will you do every day?") { name = it }
    OutlinedButton(onClick = {
        TimePickerDialog(context, { _, hour, min -> minute = hour * 60L + min }, 20, 0, false).show()
    }) { T(minute?.let { "Remind at %02d:%02d".format(it / 60, it % 60) } ?: "No reminder · tap to set") }
    PhotoSwitch(photo) { photo = it }
    Actions("Save", name.isNotBlank(), {
        m.core.addHabit(name, minute, photo)
        m.sheet = null
        m.changed()
    }, null)
}

@Composable
fun CardForm(m: MainViewModel) {
    val old = remember { m.core.profile() }
    var name by remember { mutableStateOf(old.name) }
    var title by remember { mutableStateOf(old.title) }
    var phone by remember { mutableStateOf(old.phone) }
    var email by remember { mutableStateOf(old.email) }
    var website by remember { mutableStateOf(old.website) }
    var social by remember { mutableStateOf(old.social) }
    Title("My card")
    Field(name, "Name") { name = it }
    Field(title, "What you do") { title = it }
    Field(phone, "Phone") { phone = it }
    Field(email, "Email") { email = it }
    Field(website, "Portfolio link") { website = it }
    Field(social, "Social link") { social = it }
    Actions("Save", name.isNotBlank(), {
        m.core.saveProfile(Profile(name, title, phone, email, website, social))
        m.sheet = null
        m.changed()
    }, null)
}

@Composable
fun DocumentSheet(m: MainViewModel, d: Document) {
    val p = LocalPalette.current
    Title(d.name)
    T(if (d.driveId != null) "Also in your Google Drive." else "Saved on this phone.", 13, color = p.sub)
    Preview(m, d)
    Actions("Open in another app", !m.busy, { m.openDocument(d) }, { m.deleteDocument(d) })
}
