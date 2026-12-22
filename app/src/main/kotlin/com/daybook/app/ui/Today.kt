package com.daybook.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.daybook.app.MainViewModel
import com.daybook.app.Sheet
import com.daybook.app.clock
import uniffi.daybook_core.Entry

/** The last seven days, oldest first, named by weekday. */
private fun weekBars(values: List<Long>): List<Pair<String, Long>> {
    val now = System.currentTimeMillis() / 1000
    return values.mapIndexed { i, v -> at("EEE", now - (values.lastIndex - i) * 86_400L) to v }
}

/** What is behind the Walk, Spend and Tasks figures on Today. */
@Composable
fun TodayDetail(m: MainViewModel, card: String) {
    when (card) {
        "walk" -> WalkDetail(m)
        "spend" -> SpendDetail(m)
        else -> TaskDetail(m)
    }
}

@Composable
private fun WalkDetail(m: MainViewModel) {
    val p = LocalPalette.current
    val s = m.data
    var extra by remember { mutableStateOf("") }
    Title("Walk")
    T("Today", 13, color = p.sub)
    T("${km(s.walkM)} km", 40, 700, family = p.heading)
    Progress(s.walkM.toFloat() / s.walkGoalM.coerceAtLeast(1), p.second)
    Leader("Goal", "${km(s.walkGoalM)} km")
    Leader("To go", "${km((s.walkGoalM - s.walkM).coerceAtLeast(0))} km")
    Leader("Steps", "%,d".format(s.steps))
    Leader("Days in a row at goal", "${s.streak}")
    Section("Last 7 days")
    s.weekWalkM.let { week ->
        weekBars(week).forEach { (name, metres) -> Leader(name, "${km(metres)} km") }
    }
    Section("Add a walk")
    Field(extra, "Distance in km", number = true) { extra = it }
    val value = extra.toDoubleOrNull()?.takeIf { it > 0 }
    Button(enabled = value != null, modifier = Modifier.fillMaxWidth(), onClick = {
        m.core.capture("walked $value km", "typed", clock())
        extra = ""
        m.changed()
    }) { T("Add", 14, 700, p.onAccent) }
    OutlinedButton(onClick = { m.sheet = Sheet.Settings }, modifier = Modifier.fillMaxWidth()) {
        T("Step counting and goal settings", 13, 700)
    }
}

@Composable
private fun SpendDetail(m: MainViewModel) {
    val p = LocalPalette.current
    val s = m.data
    val today = s.expenses.filter { day(it.at) == "Today" }
    Title("Spending")
    T("Today", 13, color = p.sub)
    T(rupees(s.spentToday), 40, 700, family = p.heading)
    val left = s.dailyBudget - s.spentToday
    T(
        "Daily limit ${rupees(s.dailyBudget)} · " + if (left >= 0) "${rupees(left)} to spare" else "${rupees(-left)} over",
        13, color = if (left >= 0) p.sub else p.accent,
    )
    s.left?.let { Leader("Left this month", (if (it < 0) "−" else "") + rupees(kotlin.math.abs(it))) }
    Section("Last 7 days")
    SpendChart(weekBars(s.weekSpend), p.accent)
    Section("Today's payments · ${today.size}")
    if (today.isEmpty()) Empty("Nothing spent today.")
    today.forEach { e -> EntryRow(e, "${e.category.replaceFirstChar { it.uppercase() }} · ${time(e.at)}") { m.sheet = Sheet.Edit(e) } }
    Button(onClick = { m.sheet = Sheet.Expense }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        T("Add expense", 14, 700, p.onAccent)
    }
    OutlinedButton(onClick = { m.sheet = null; m.tab = 1 }, modifier = Modifier.fillMaxWidth()) { T("Open Money", 13, 700) }
}

@Composable
private fun TaskDetail(m: MainViewModel) {
    val p = LocalPalette.current
    val s = m.data
    var title by remember { mutableStateOf("") }
    // The same things the count on Today is made of: to-dos, today's events and finished work.
    val events = (s.upcoming + s.timeline).filter { it.kind == "event" && it.due?.let { d -> day(d) } == "Today" }.distinctBy { it.id }
    val work = s.timeline.filter { it.kind == "work" }
    Title("Tasks")
    T("${s.tasksDone} of ${s.tasksTotal} done today", 13, color = p.sub)

    @Composable
    fun Tickable(e: Entry, detail: String) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(e.done, { m.core.updateEntry(e.copy(done = it)); m.changed() })
            T(e.title, 15, 600, if (e.done) p.sub else p.text, modifier = Modifier.weight(1f).clickable { m.sheet = Sheet.Edit(e) })
            T(detail, 12, color = p.sub)
        }
    }

    Section("To do")
    if (s.tasks.isEmpty()) Empty("No tasks yet. Add one below.")
    s.tasks.forEach { Tickable(it, "") }
    if (events.isNotEmpty()) {
        Section("Today's events")
        events.forEach { Tickable(it, time(it.due!!)) }
    }
    if (work.isNotEmpty()) {
        Section("Work done today")
        work.forEach { e -> EntryRow(e, time(e.at)) { m.sheet = Sheet.Edit(e) } }
    }
    Section("New task")
    Field(title, "What needs doing?") { title = it }
    Button(enabled = title.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
        m.core.addTask(title, clock())
        title = ""
        m.changed()
    }) { T("Add task", 14, 700, p.onAccent) }
}
