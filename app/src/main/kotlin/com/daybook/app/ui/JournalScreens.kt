package com.daybook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daybook.app.MainViewModel
import com.daybook.app.Sheet
import java.util.Calendar
import uniffi.daybook_core.Snapshot

private val now get() = System.currentTimeMillis() / 1000

@Composable
private fun Entryish(kind: String, stamp: String, title: String, body: String, onClick: (() -> Unit)? = null, extra: @Composable () -> Unit = {}) {
    val p = LocalPalette.current
    Panel(Modifier.padding(bottom = 12.dp), onClick) {
        Row(Modifier.fillMaxWidth()) {
            T(kind.uppercase(), 11, 700, p.sub, modifier = Modifier.weight(1f))
            T(stamp, 11, 700, p.sub)
        }
        T(title, 19, 600, family = p.heading, modifier = Modifier.padding(top = 6.dp))
        if (body.isNotEmpty()) T(body, 13, color = p.sub)
        extra()
    }
}

@Composable
private fun Leader(name: String, value: String, onClick: (() -> Unit)? = null) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T(name, 15, modifier = Modifier.weight(1f, fill = false), lines = 1)
        HorizontalDivider(Modifier.weight(1f).padding(horizontal = 8.dp), color = p.line)
        T(value, 15, 700)
    }
}

@Composable
fun Pending(m: MainViewModel) {
    if (m.data.pending.isEmpty()) return
    Section("Needs review")
    Panel {
        m.data.pending.forEach { n ->
            Column(Modifier.fillMaxWidth().clickable { m.sheet = Sheet.Review(n) }.padding(vertical = 8.dp)) {
                T(n.text.ifEmpty { "Voice note waiting to be transcribed" }, 15, 600, lines = 2)
                T(if (n.status == "new") "Waiting for AI · tap to file by hand" else "Tap to file", 12, color = LocalPalette.current.sub)
            }
        }
    }
}

@Composable
private fun JournalSummary(s: Snapshot) {
    val p = LocalPalette.current
    val mark = SpanStyle(background = p.accent.copy(alpha = .2f))
    Text(
        buildAnnotatedString {
            append("You walked ")
            withStyle(mark) { append("${km(s.walkM)} km") }
            append(", spent ")
            withStyle(mark) { append(rupees(s.spentToday)) }
            append(" and finished ")
            withStyle(mark) { append("${s.tasksDone} thing" + if (s.tasksDone == 1u) "" else "s") }
            append(".")
        },
        Modifier.padding(start = 4.dp, end = 4.dp, bottom = 20.dp),
        style = TextStyle(fontFamily = Fraunces, fontSize = 22.sp, lineHeight = 32.sp, color = p.text),
    )
    if (s.steps > 0 || s.walkM > 0) {
        Entryish("Walk", "${s.streak} day streak", "${km(s.walkM)} of ${km(s.walkGoalM)} km", "${"%,d".format(s.steps)} steps") {
            Spacer(Modifier.height(12.dp))
            Progress(s.walkM.toFloat() / s.walkGoalM.coerceAtLeast(1), p.second)
        }
    }
}

@Composable
fun JournalToday(m: MainViewModel) {
    val p = LocalPalette.current
    val s = m.data
    Header(at("d MMMM", now), at("EEEE", now), Icons.Settings, "Settings") { m.sheet = Sheet.Settings }
    when (p.style) {
        Style.ACTIVITY -> ActivityHero(s)
        Style.GLASS -> GlassHero(s)
        Style.CARDS -> CardsHero(s)
        Style.JOURNAL -> JournalSummary(s)
    }
    s.timeline.filter { it.kind != "task" && it.kind != "note" }.forEach { e ->
        val body = if (e.kind == "expense" || e.kind == "walk") detail(e) else e.due?.let { "${day(it)}, ${time(it)}" } ?: ""
        Entryish(if (e.source == "typed") e.kind else "${e.kind} · ${e.source}", time(e.at), e.title, body, { m.sheet = Sheet.Edit(e) })
    }
    if (s.timeline.isEmpty() && s.tasks.isEmpty()) Empty("A blank page. Say or type what happened.")
    if (m.life.habits.isNotEmpty()) {
        Section("Habits")
        Panel { m.life.habits.forEach { HabitRow(m, it) } }
    }
    if (s.tasks.isNotEmpty()) {
        Section("To do")
        Panel {
            s.tasks.forEach { t ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(t.done, { m.core.updateEntry(t.copy(done = it)); m.changed() })
                    T(
                        t.title, 15, 600, if (t.done) p.sub else p.text,
                        modifier = Modifier.weight(1f).clickable { m.sheet = Sheet.Edit(t) },
                    )
                }
            }
        }
    }
    if (s.inbox.isNotEmpty()) {
        Section("Inbox · ${s.inbox.size} to sort")
        Panel { s.inbox.take(5).forEach { e -> EntryRow(e, day(e.at)) { m.sheet = Sheet.Edit(e) } } }
    }
    Pending(m)
    Setup(m)
}

@Composable
fun JournalMoney(m: MainViewModel) {
    val p = LocalPalette.current
    val s = m.data
    Header(at("MMMM", now), "Money", Icons.Search, "Search") { m.sheet = Sheet.Search }
    T("Spent so far", 13, color = p.sub)
    T(rupees(s.spentMonth), 44, 700, family = p.heading)
    T("of ${rupees(s.monthlyBudget)} this month", 12, color = p.sub)
    Trend(s.monthTrend, p.accent)
    Button(onClick = { m.sheet = Sheet.Expense }, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        T("Add expense", 14, 700, p.onAccent)
    }
    val week = m.life.insight
    if (week.thisWeek > 0 || week.lastWeek > 0) {
        Panel(Modifier.padding(bottom = 10.dp)) {
            T("LAST 7 DAYS", 11, 700, p.sub)
            T(rupees(week.thisWeek), 26, 600, family = p.heading)
            val change = week.thisWeek - week.lastWeek
            T(
                when {
                    week.lastWeek == 0L -> "Nothing recorded the week before."
                    change > 0 -> "${rupees(change)} more than the week before."
                    change < 0 -> "${rupees(-change)} less than the week before."
                    else -> "Same as the week before."
                }, 13,
            )
            if (week.topTotal > 0) T("Most went on ${week.topReason}: ${rupees(week.topTotal)}", 13, color = p.sub)
            week.biggestAt?.let { T("Biggest day: ${day(it)}, ${rupees(week.biggestTotal)}", 13, color = p.sub) }
        }
    }
    when (p.style) {
        Style.ACTIVITY -> CategoryTiles(s.categories)
        Style.CARDS -> CategoryStack(s.categories)
        else -> s.categories.forEach { Leader(it.name.replaceFirstChar { c -> c.uppercase() }, rupees(it.total)) }
    }
    s.expenses.groupBy { day(it.at) }.forEach { (date, list) ->
        Section(date)
        list.forEach { e -> Leader(e.title, rupees(e.amount)) { m.sheet = Sheet.Edit(e) } }
    }
    if (s.expenses.isEmpty()) Empty("Write “spent 120 on tea” and it lands here.")
    Section("Recurring · ${rupees(m.life.monthlyCommitments)} a month")
    if (m.life.subscriptions.isNotEmpty()) {
        Panel {
            m.life.subscriptions.forEach { sub ->
                Row(
                    Modifier.fillMaxWidth().clickable { m.sheet = Sheet.Recurring(sub) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        T(sub.name, 15, 600)
                        val left = sub.daysLeft
                        T(
                            when {
                                left < 0 -> "Overdue since ${day(sub.dueAt)}"
                                left == 0L -> "Due today"
                                left == 1L -> "Due tomorrow"
                                else -> "In $left days · ${day(sub.dueAt)}"
                            },
                            12, color = if (left <= sub.remindDays) p.accent else p.sub,
                        )
                    }
                    T(rupees(sub.amount), 15, 700)
                }
            }
        }
    }
    OutlinedButton(onClick = { m.sheet = Sheet.Recurring(null) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        T("Add subscription or EMI", 13, 700)
    }
}

@Composable
fun JournalPlan(m: MainViewModel) {
    val p = LocalPalette.current
    val s = m.data
    Header(at("yyyy", now), at("MMMM", now), Icons.Plus, "Add") { m.sheet = Sheet.Capture }
    var picked by remember { mutableStateOf<Int?>(null) }
    val cal = Calendar.getInstance()
    val today = cal.get(Calendar.DAY_OF_MONTH)
    val month = at("yyyyMM", now)
    val items = (s.upcoming.map { Triple(it.due!!, it.title, it) } + m.phoneEvents.map { Triple(it.at, it.title, null) })
        .sortedBy { it.first }
    val allDay = m.phoneEvents.filter { it.allDay }.map { it.at to it.title }.toSet()
    val marked = items.filter { at("yyyyMM", it.first) == month }.map { at("d", it.first).toInt() }.toSet()
    val length = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    cal.set(Calendar.DAY_OF_MONTH, 1)
    val blanks = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
    Row { "MTWTFSS".forEach { T("$it", 11, 700, p.sub, modifier = Modifier.weight(1f), align = TextAlign.Center) } }
    (List(blanks) { 0 } + (1..length).toList()).chunked(7).forEach { week ->
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            for (i in 0 until 7) {
                val d = week.getOrElse(i) { 0 }
                Box(Modifier.weight(1f).height(40.dp).clickable(enabled = d > 0) { picked = if (picked == d) null else d }, Alignment.Center) {
                    if (d > 0) {
                        val fill = if (d == today) p.accent else if (d == picked) p.line else Color.Transparent
                        Box(Modifier.size(34.dp).clip(CircleShape).background(fill), Alignment.Center) {
                            T("$d", 15, color = if (d == today) p.onAccent else p.text, family = p.heading)
                        }
                        if (d in marked) Box(Modifier.align(Alignment.BottomCenter).size(5.dp).clip(CircleShape).background(p.second))
                    }
                }
            }
        }
    }
    Section(if (picked == null) "Ahead" else "On the ${picked}")
    val shown = items.filter { picked == null || (at("yyyyMM", it.first) == month && at("d", it.first).toInt() == picked) }
    if (shown.isEmpty()) Empty("Nothing here yet.")
    shown.forEach { (due, title, entry) ->
        HorizontalDivider(color = p.line)
        Row(Modifier.fillMaxWidth().clickable(enabled = entry != null) { m.sheet = Sheet.Edit(entry!!) }.padding(vertical = 12.dp)) {
            Column(Modifier.width(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                T(at("d", due), 24, 500, family = p.heading)
                T(at("EEE", due), 12, color = p.sub)
            }
            Spacer(Modifier.width(14.dp))
            Column {
                T(title, 16, 600, family = p.heading)
                val at = if (entry == null && (due to title) in allDay) "All day" else time(due)
                T(at + if (entry == null) " · phone calendar" else "", 12, color = p.sub)
            }
        }
    }
    Section("Work log")
    if (s.work.isEmpty()) Empty("What you finish shows up here, day by day.")
    s.work.groupBy { day(it.at) }.forEach { (date, list) ->
        Panel(Modifier.padding(bottom = 10.dp)) {
            T(date.uppercase(), 11, 700, p.sub)
            list.forEach { e -> T(e.title, 16, 500, family = p.heading, modifier = Modifier.fillMaxWidth().clickable { m.sheet = Sheet.Edit(e) }.padding(vertical = 6.dp)) }
        }
    }
}
