package com.daybook.app.ui

import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.LinkAnnotation
import uniffi.daybook_core.Entry
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.daybook.app.platform.PhoneCalendar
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
fun Leader(name: String, value: String, onClick: (() -> Unit)? = null) {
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
private fun JournalSummary(s: Snapshot, open: (String) -> Unit) {
    val p = LocalPalette.current
    val mark = SpanStyle(background = p.accent.copy(alpha = .2f))
    Text(
        buildAnnotatedString {
            append("You walked ")
            withLink(LinkAnnotation.Clickable("walk", TextLinkStyles(mark)) { open("walk") }) { append("${km(s.walkM)} km") }
            append(", spent ")
            withLink(LinkAnnotation.Clickable("spend", TextLinkStyles(mark)) { open("spend") }) { append(rupees(s.spentToday)) }
            append(" and finished ")
            withLink(LinkAnnotation.Clickable("tasks", TextLinkStyles(mark)) { open("tasks") }) { append("${s.tasksDone} thing" + if (s.tasksDone == 1u) "" else "s") }
            append(".")
        },
        Modifier.padding(start = 4.dp, end = 4.dp, bottom = 20.dp),
        style = TextStyle(fontFamily = Fraunces, fontSize = 22.sp, lineHeight = 32.sp, color = p.text),
    )
    if (s.steps > 0 || s.walkM > 0) {
        Entryish("Walk", "${s.streak} day streak", "${km(s.walkM)} of ${km(s.walkGoalM)} km", "${"%,d".format(s.steps)} steps", { open("walk") }) {
            Spacer(Modifier.height(12.dp))
            Progress(s.walkM.toFloat() / s.walkGoalM.coerceAtLeast(1), p.second)
        }
    }
}

@Composable
fun JournalToday(m: MainViewModel) {
    val p = LocalPalette.current
    val s = m.data
    Greeting(m)
    val open: (String) -> Unit = { m.sheet = Sheet.Today(it) }
    when (p.style) {
        Style.ACTIVITY -> ActivityHero(s, open)
        Style.CARDS -> CardsHero(s, open)
        Style.JOURNAL -> JournalSummary(s, open)
        Style.POCKETS -> PocketHero(s, open)
    }
    val happened = s.timeline.filter { it.kind != "task" && it.kind != "note" }
    if (p.style == Style.POCKETS) {
        if (happened.isNotEmpty()) Section("Today so far")
        happened.forEach { e -> PocketRow(e, "${label(if (e.kind == "expense") e.category else e.kind)} · ${time(e.at)}", e == happened.last()) { m.sheet = Sheet.Edit(e) } }
    } else happened.forEach { e ->
        val body = if (e.kind == "expense" || e.kind == "income" || e.kind == "walk") detail(e) else e.due?.let { "${day(it)}, ${time(it)}" } ?: ""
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

internal enum class Span(val label: String, val field: Int, val title: String) {
    DAY("Day", Calendar.DAY_OF_MONTH, "EEE, d MMM yyyy"),
    MONTH("Month", Calendar.MONTH, "MMMM yyyy"),
    YEAR("Year", Calendar.YEAR, "yyyy"),
}

/** The start of the day, month or year that holds `epoch`, moved on by `steps` of them. */
internal fun spanStart(span: Span, epoch: Long, steps: Int = 0): Long = Calendar.getInstance().apply {
    timeInMillis = epoch * 1000
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
    if (span != Span.DAY) set(Calendar.DAY_OF_MONTH, 1)
    if (span == Span.YEAR) set(Calendar.MONTH, Calendar.JANUARY)
    add(span.field, steps)
}.timeInMillis / 1000

internal fun label(name: String) = name.replaceFirstChar { it.uppercase() }

internal fun moneyLine(e: Entry, showDay: Boolean) = (if (e.kind == "income") "Received" else label(e.category)) +
    " · " + (if (showDay) "${day(e.at)}, " else "") + time(e.at)

/** One bar for each part of the day, day of the month or month of the year. */
internal fun chartBars(span: Span, from: Long, entries: List<Entry>): List<Pair<String, Long>> {
    val spent = entries.filter { it.kind == "expense" }
    val c = Calendar.getInstance().apply { timeInMillis = from * 1000 }
    fun part(epoch: Long, field: Int) = Calendar.getInstance().apply { timeInMillis = epoch * 1000 }.get(field)
    fun total(field: Int, value: Int) = spent.filter { part(it.at, field) == value }.sumOf { it.amount }
    return when (span) {
        Span.DAY -> listOf("12 am", "4 am", "8 am", "12 pm", "4 pm", "8 pm").mapIndexed { i, name ->
            name to spent.filter { part(it.at, Calendar.HOUR_OF_DAY) / 4 == i }.sumOf { it.amount }
        }
        Span.MONTH -> (1..c.getActualMaximum(Calendar.DAY_OF_MONTH)).map { d ->
            "$d ${at("MMM", from)}" to total(Calendar.DAY_OF_MONTH, d)
        }
        Span.YEAR -> (0..11).map { month ->
            c.set(Calendar.MONTH, month)
            at("MMM", c.timeInMillis / 1000) to total(Calendar.MONTH, month)
        }
    }
}

/** Everything behind one category card. */
@Composable
fun SpendingDetail(m: MainViewModel, category: String, from: Long, to: Long, period: String) {
    val p = LocalPalette.current
    val book = remember(m.data) { m.core.ledger(from, to) }
    val list = book.entries.filter { it.kind == "expense" && it.category == category }
    val total = list.sumOf { it.amount }
    Title(label(category))
    T(period, 13, color = p.sub)
    T(rupees(total), 40, 700, family = p.heading)
    if (list.isEmpty()) {
        Empty("Nothing in this category any more.")
        return
    }
    val share = if (book.spent > 0) total * 100 / book.spent else 0
    Leader("Payments", "${list.size}")
    Leader("Share of spending", "$share%")
    Leader("Average", rupees(total / list.size))
    Leader("Biggest", rupees(list.maxOf { it.amount }))
    Section("Each one · tap to edit")
    list.forEach { e -> EntryRow(e, moneyLine(e, true)) { m.sheet = Sheet.Edit(e) } }
}

@Composable
fun JournalMoney(m: MainViewModel) {
    val p = LocalPalette.current
    if (p.style == Style.POCKETS) return PocketMoney(m)
    val s = m.data
    val context = LocalContext.current
    var span by rememberSaveable { mutableStateOf(Span.MONTH) }
    var anchor by rememberSaveable { mutableStateOf(System.currentTimeMillis() / 1000) }
    val from = spanStart(span, anchor)
    val to = spanStart(span, anchor, 1)
    val current = now in from until to
    val book = remember(from, to, s) { m.core.ledger(from, to) }

    Header("Money", if (current) "This ${span.label.lowercase()}".replace("This day", "Today") else at(span.title, from), Icons.Search, "Search") { m.sheet = Sheet.Search }
    Panel(Modifier.padding(bottom = 14.dp), onClick = { m.sheet = Sheet.Balance }) {
        T("LEFT THIS MONTH", 11, 700, p.sub)
        val left = s.left
        if (left == null) T("Tap to set your monthly money", 16, 600)
        else {
            T((if (left < 0) "−" else "") + rupees(kotlin.math.abs(left)), 34, 700, if (left < 0) p.accent else p.text, p.heading)
            T("of ${rupees(left + s.spentMonth)} · ${rupees(s.spentMonth)} spent", 12, color = p.sub)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Span.entries.forEach { FilterChip(span == it, { span = it }, { T(it.label, 12) }) }
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { anchor = spanStart(span, anchor, -1) }) { T("‹", 18, 700) }
        Spacer(Modifier.weight(1f))
        // Tapping the title jumps to any date.
        TextButton(onClick = { pickDate(context, anchor) { anchor = it } }) { T(at(span.title, from), 15, 700) }
        Spacer(Modifier.weight(1f))
        OutlinedButton(onClick = { anchor = spanStart(span, anchor, 1) }) { T("›", 18, 700) }
    }
    if (!current) TextButton(onClick = { anchor = now }) { T("Back to today", 13, 700, p.accent) }

    T("Spent", 13, color = p.sub)
    T(rupees(book.spent), 44, 700, family = p.heading)
    if (book.received > 0) T("Received ${rupees(book.received)}", 13, color = p.sub)
    SpendChart(chartBars(span, from, book.entries), p.accent)
    Button(onClick = { m.sheet = Sheet.Expense }, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        T("Add expense", 14, 700, p.onAccent)
    }
    OutlinedButton(onClick = { m.sheet = Sheet.Income }, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        T("Money returned or received", 13, 700)
    }
    val week = m.life.insight
    if (current && span == Span.MONTH && (week.thisWeek > 0 || week.lastWeek > 0)) {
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
    val pick: (String) -> Unit = { m.sheet = Sheet.Spending(it, from, to, at(span.title, from)) }
    if (book.categories.isNotEmpty()) Section("Where it went · tap to see")
    when (p.style) {
        Style.ACTIVITY -> CategoryTiles(book.categories, pick)
        Style.CARDS -> CategoryStack(book.categories, pick)
        else -> book.categories.forEach { Leader("${label(it.name)} (${it.count})", rupees(it.total)) { pick(it.name) } }
    }
    if (span == Span.YEAR) {
        if (book.entries.isNotEmpty()) Section("Month by month · tap to open")
        book.entries.groupBy { spanStart(Span.MONTH, it.at) }.forEach { (month, list) ->
            val spent = list.filter { it.kind == "expense" }.sumOf { it.amount }
            Leader(at("MMMM", month), rupees(spent)) { span = Span.MONTH; anchor = month }
        }
    } else {
        book.entries.groupBy { day(it.at) }.forEach { (date, list) ->
            val spent = list.filter { it.kind == "expense" }.sumOf { it.amount }
            Section(if (spent > 0) "$date · ${rupees(spent)}" else date)
            list.forEach { e -> EntryRow(e, moneyLine(e, false)) { m.sheet = Sheet.Edit(e) } }
        }
    }
    if (book.entries.isEmpty()) Empty(if (current) "Write “spent 120 on tea” and it lands here." else "Nothing recorded then.")
    RecurringList(m)
}

/** Subscriptions and EMIs, soonest first. */
@Composable
internal fun RecurringList(m: MainViewModel) {
    val p = LocalPalette.current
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

/** Midnight on the first of the month, this many months from now. */
private fun monthStart(offset: Int): Calendar = Calendar.getInstance().apply {
    set(Calendar.DAY_OF_MONTH, 1)
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
    add(Calendar.MONTH, offset)
}

@Composable
fun JournalPlan(m: MainViewModel) {
    val p = LocalPalette.current
    val s = m.data
    val context = LocalContext.current
    var offset by rememberSaveable { mutableStateOf(0) }
    var picked by rememberSaveable { mutableStateOf<Int?>(null) }
    val first = monthStart(offset)
    val from = first.timeInMillis / 1000
    val to = monthStart(offset + 1).timeInMillis / 1000
    val today = if (offset == 0) Calendar.getInstance().get(Calendar.DAY_OF_MONTH) else 0

    fun show(months: Int) {
        offset = months
        picked = null
    }

    /** Nine in the morning on the chosen day; an hour from now if that day is today. */
    fun newEventTime(): Long {
        val day = picked ?: today.takeIf { it > 0 } ?: 1
        if (day == today) return now + 3600
        return monthStart(offset).apply {
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 9)
        }.timeInMillis / 1000
    }

    fun add() { m.sheet = Sheet.NewEvent(newEventTime()) }

    fun jump() = pickDate(context, from) { chosen ->
        val c = Calendar.getInstance().apply { timeInMillis = chosen * 1000 }
        val here = Calendar.getInstance()
        offset = (c.get(Calendar.YEAR) - here.get(Calendar.YEAR)) * 12 + c.get(Calendar.MONTH) - here.get(Calendar.MONTH)
        picked = c.get(Calendar.DAY_OF_MONTH)
    }

    val pockets = p.style == Style.POCKETS
    if (pockets) PlanHeader(at("MMMM", from), at("yyyy", from), { jump() }, { add() })
    else Header(at("yyyy", from), at("MMMM", from), Icons.Plus, "Add event") { add() }
    if (!pockets) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { show(offset - 1) }) { T("‹", 18, 700) }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = { jump() }) { T("Jump to date", 13, 700) }
        if (offset != 0) TextButton(onClick = { show(0) }) { T("Today", 13, 700) }
        Spacer(Modifier.weight(1f))
        OutlinedButton(onClick = { show(offset + 1) }) { T("›", 18, 700) }
    }

    val phone = remember(offset, m.phoneEvents) { PhoneCalendar.between(context, from, to) }
    val mine = remember(offset, s) { m.core.eventsBetween(from, to) }
    // An all-day event can overlap the edge of a month without starting in it.
    val phoneHere = phone.filter { it.at in from until to }
    val allDay = phoneHere.filter { it.allDay }.map { it.at to it.title }.toSet()
    val items = (mine.map { Triple(it.due!!, it.title, it) } + phoneHere.map { Triple(it.at, it.title, null) })
        .sortedBy { it.first }
    val marked = items.map { at("d", it.first).toInt() }.toSet()

    val length = first.getActualMaximum(Calendar.DAY_OF_MONTH)
    val blanks = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7
    val addLabel = picked?.let { "Add event on $it ${at("MMMM", from)}" } ?: "Add event"
    if (pockets) {
        PlanCalendar(
            at("MMMM", from), at("yyyy", from), items.count { offset != 0 || at("d", it.first).toInt() >= today }, offset == 0,
            blanks, length, today, picked, marked, { picked = if (picked == it) null else it },
            { show(offset - 1) }, { show(offset + 1) }, { show(0) },
        )
        PillButton(addLabel, Icons.Plus, Modifier.padding(top = 12.dp)) { add() }
    } else {
        Row { "MTWTFSS".forEach { T("$it", 11, 700, p.sub, modifier = Modifier.weight(1f), align = TextAlign.Center) } }
        (List(blanks) { 0 } + (1..length).toList()).chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                for (i in 0 until 7) {
                    val d = week.getOrElse(i) { 0 }
                    Box(Modifier.weight(1f).height(40.dp).clickable(enabled = d > 0) { picked = if (picked == d) null else d }, Alignment.Center) {
                        if (d > 0) {
                            val fill = if (d == picked) p.accent else if (d == today) p.line else Color.Transparent
                            Box(Modifier.size(34.dp).clip(CircleShape).background(fill), Alignment.Center) {
                                T("$d", 15, color = if (d == picked) p.onAccent else p.text, family = p.heading)
                            }
                            if (d in marked) Box(Modifier.align(Alignment.BottomCenter).size(5.dp).clip(CircleShape).background(p.second))
                        }
                    }
                }
            }
        }

        OutlinedButton(onClick = { add() }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
            T(addLabel, 13, 700)
        }
    }
    Section(if (picked != null) "On the $picked" else if (offset == 0) "Ahead" else "This month")
    val shown = items.filter {
        val d = at("d", it.first).toInt()
        if (picked != null) d == picked else offset != 0 || d >= today
    }
    if (shown.isEmpty()) Empty("Nothing here yet.")
    shown.forEachIndexed { i, (due, title, entry) ->
        val label = (if (entry == null && (due to title) in allDay) "All day" else time(due)) + if (entry == null) " · phone calendar" else ""
        if (pockets) return@forEachIndexed PlanLine(title, label, i == shown.lastIndex, entry?.let { e -> { m.sheet = Sheet.Edit(e) } }) {
            DateBlock(due, entry == null)
        }
        HorizontalDivider(color = p.line)
        Row(Modifier.fillMaxWidth().clickable(enabled = entry != null) { m.sheet = Sheet.Edit(entry!!) }.padding(vertical = 12.dp)) {
            Column(Modifier.width(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                T(at("d", due), 24, 500, family = p.heading)
                T(at("EEE", due), 12, color = p.sub)
            }
            Spacer(Modifier.width(14.dp))
            Column {
                T(title, 16, 600, family = p.heading)
                T(label, 12, color = p.sub)
            }
        }
    }
    Section("Work log")
    if (s.work.isEmpty()) Empty("What you finish shows up here, day by day.")
    s.work.groupBy { day(it.at) }.forEach { (date, list) ->
        if (pockets) {
            T(date, 13, 600, p.sub, modifier = Modifier.padding(top = 8.dp))
            list.forEachIndexed { i, e ->
                PlanLine(e.title, time(e.at), i == list.lastIndex, { m.sheet = Sheet.Edit(e) }) { ArtChip(Art.BRIEFCASE) }
            }
        } else Panel(Modifier.padding(bottom = 10.dp)) {
            T(date.uppercase(), 11, 700, p.sub)
            list.forEach { e -> T(e.title, 16, 500, family = p.heading, modifier = Modifier.fillMaxWidth().clickable { m.sheet = Sheet.Edit(e) }.padding(vertical = 6.dp)) }
        }
    }
}
