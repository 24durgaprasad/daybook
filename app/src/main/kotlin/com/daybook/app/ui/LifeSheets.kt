package com.daybook.app.ui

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

@Composable
fun ExpenseForm(m: MainViewModel) {
    val context = LocalContext.current
    var amount by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(System.currentTimeMillis() / 1000) }
    Title("Add an expense")
    Field(amount, "Amount in ₹", number = true) { amount = it }
    Field(reason, "Reason") { reason = it }
    OutlinedButton(onClick = { pickDate(context, date) { date = it } }) { T(day(date)) }
    Actions("Save", paise(amount) != null, {
        m.core.addExpense(paise(amount)!!, reason, date)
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
    if (h != null) {
        Title(h.name)
        T("Current streak ${h.streak} days. Best ${h.best} days.", 14, modifier = Modifier.padding(bottom = 8.dp))
        Actions("Close", true, { m.sheet = null }, { m.core.deleteHabit(h.id); m.sheet = null; m.changed() })
        return
    }
    Title("New habit")
    Field(name, "What will you do every day?") { name = it }
    OutlinedButton(onClick = {
        TimePickerDialog(context, { _, hour, min -> minute = hour * 60L + min }, 20, 0, false).show()
    }) { T(minute?.let { "Remind at %02d:%02d".format(it / 60, it % 60) } ?: "No reminder · tap to set") }
    Actions("Save", name.isNotBlank(), {
        m.core.addHabit(name, minute)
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
    T(if (d.driveId != null) "Stored in your Google Drive." else "On this phone, waiting to upload.", 13, color = p.sub)
    Actions("Open", !m.busy, { m.openDocument(d) }, { m.deleteDocument(d) })
}
