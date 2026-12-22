package com.daybook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.daybook.app.MainViewModel
import com.daybook.app.Sheet

private val now get() = System.currentTimeMillis() / 1000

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
fun ActivityToday(m: MainViewModel) {
    val p = LocalPalette.current
    val s = m.data
    fun ratio(a: Long, b: Long) = if (b > 0) a.toFloat() / b else 0f
    Header(at("EEEE, d MMM", now), "Summary", Icons.Settings, "Settings") { m.sheet = Sheet.Settings }
    Panel(pad = 22.dp) {
        Box(Modifier.fillMaxWidth(), Alignment.Center) {
            Rings(
                listOf(
                    ratio(s.walkM, s.walkGoalM) to p.second,
                    ratio(s.spentToday, s.dailyBudget) to p.accent,
                    ratio(s.tasksDone.toLong(), s.tasksTotal.toLong()) to p.third,
                ),
                230.dp, 24.dp,
            )
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 12.dp)) {
        listOf(
            Triple("Walk", km(s.walkM) to "/${km(s.walkGoalM)} km", p.second),
            Triple("Spend", rupees(s.spentToday) to "/${s.dailyBudget / 100}", p.accent),
            Triple("Tasks", "${s.tasksDone}" to "/${s.tasksTotal}", p.third),
        ).forEach { (name, value, color) ->
            Column(Modifier.weight(1f)) {
                T(name, 13, 500)
                Row(verticalAlignment = Alignment.Bottom) {
                    T(value.first, 28, 800, color)
                    T(value.second, 12, 700, color, modifier = Modifier.padding(bottom = 4.dp))
                }
            }
        }
    }
    Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Panel(Modifier.weight(1f).fillMaxHeight()) {
            T("Steps", 12, 600, p.sub)
            T("%,d".format(s.steps), 28, 800, Color(0xFFC58BFF))
            T("${s.streak} day streak", 12, color = p.sub)
        }
        Panel(Modifier.weight(1f).fillMaxHeight()) {
            val next = s.upcoming.firstOrNull { (it.due ?: 0) >= now }
            T("Next", 12, 600, p.sub)
            T(next?.due?.let { at("h:mm", it) } ?: "—", 28, 800, p.warn)
            T(next?.let { "${it.title} · ${day(it.due!!)}" } ?: "Nothing planned", 12, color = p.sub, lines = 2)
        }
    }
    Setup(m)
    Pending(m)
    Section("Today")
    if (s.timeline.isEmpty()) Empty("Nothing yet. Tap the mic and say what you did.")
    else Panel { s.timeline.asReversed().forEach { e -> EntryRow(e, time(e.at)) { m.sheet = Sheet.Edit(e) } } }
}

@Composable
fun ActivityMoney(m: MainViewModel) {
    val p = LocalPalette.current
    val s = m.data
    Header(at("MMMM", now), "Spending", Icons.Search, "Search") { m.sheet = Sheet.Search }
    Panel {
        T("This month", 12, 600, p.sub)
        T(rupees(s.spentMonth), 42, 800, p.accent)
        Trend(s.monthTrend, p.accent)
        T("Budget ${rupees(s.monthlyBudget)}", 12, color = p.sub)
    }
    Spacer(Modifier.height(10.dp))
    Panel {
        T("Last 7 days · ${rupees(s.weekSpend.sum())}", 12, 600, p.sub)
        Spacer(Modifier.height(10.dp))
        Bars(s.weekSpend, weekLabels(), p.text)
    }
    val tiles = listOf(
        Color(0xFFFF9F0A) to Color(0xFFFF453A), Color(0xFF0A84FF) to Color(0xFF5E5CE6),
        Color(0xFFBF5AF2) to Color(0xFFFF375F), Color(0xFF30D158) to Color(0xFF00838F),
    )
    s.categories.chunked(2).forEachIndexed { row, pair ->
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEachIndexed { i, c ->
                val (a, b) = tiles[(row * 2 + i) % tiles.size]
                Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(a, b))).padding(16.dp)) {
                    Icon(iconFor("expense", c.name), null, Modifier.size(24.dp), Color.White)
                    Spacer(Modifier.height(18.dp))
                    T(rupees(c.total), 24, 800, Color.White)
                    T("${c.name.replaceFirstChar { it.uppercase() }} · ${c.count}", 12, 600, Color.White)
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    Section("Entries")
    if (s.expenses.isEmpty()) Empty("Say “spent 120 on tea” to add one.")
    else Panel { s.expenses.forEach { e -> EntryRow(e, "${day(e.at)} · ${time(e.at)}") { m.sheet = Sheet.Edit(e) } } }
}

@Composable
fun ActivityPlan(m: MainViewModel) {
    val p = LocalPalette.current
    val s = m.data
    Header("Coming up", "Schedule", Icons.Plus, "Add") { m.sheet = Sheet.Capture }
    val colors = listOf(p.second, p.accent, p.third, p.warn)
    val items = s.upcoming.map { Triple(it.due!!, it.title, it) } + m.phoneEvents.map { Triple(it.at, it.title, null) }
    if (items.isEmpty()) Empty("Say “dentist friday 5pm” to add one.")
    items.sortedBy { it.first }.forEachIndexed { i, (due, title, entry) ->
        val c = colors[i % colors.size]
        Row(
            Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(24.dp))
                .background(Brush.horizontalGradient(listOf(c.copy(alpha = .3f), p.card)))
                .clickable(enabled = entry != null) { m.sheet = Sheet.Edit(entry!!) }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            T(at("h:mm", due), 24, 800, c, modifier = Modifier.width(72.dp), align = TextAlign.Start)
            Column(Modifier.weight(1f)) {
                T(title, 15, 700)
                T(day(due) + if (entry == null) " · phone calendar" else "", 12, color = p.sub)
            }
            Icon(if (entry == null) Icons.Calendar else Icons.Bell, null, Modifier.size(20.dp), c)
        }
    }
    Section("Work log")
    if (s.work.isEmpty()) Empty("What you finish shows up here, day by day.")
    s.work.groupBy { day(it.at) }.forEach { (date, list) ->
        T(date, 12, 700, p.sub, modifier = Modifier.padding(4.dp))
        Panel(Modifier.padding(bottom = 10.dp)) { list.forEach { e -> EntryRow(e, time(e.at)) { m.sheet = Sheet.Edit(e) } } }
    }
}

@Composable
fun ActivityGoals(m: MainViewModel) {
    val p = LocalPalette.current
    val s = m.data
    Header("Keep going", "Goals", Icons.Plus, "Add") { m.sheet = Sheet.Capture }
    val colors = listOf(p.second, p.warn, p.third, p.accent)
    val medals = s.goals.map { g ->
        val f = if (g.amount > 0) g.progress.toFloat() / g.amount else 0f
        Medal(g.title, "${(f * 100).toInt()}%", f, Icons.Rocket) { m.sheet = Sheet.Edit(g) }
    } + Medal("Walk streak", "${s.streak} days", if (s.walkGoalM > 0) s.walkM.toFloat() / s.walkGoalM else 0f, Icons.Flame) {}
    medals.chunked(2).forEachIndexed { row, pair ->
        Row(Modifier.height(IntrinsicSize.Max).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEachIndexed { i, g ->
                val c = colors[(row * 2 + i) % colors.size]
                Panel(Modifier.weight(1f).fillMaxHeight(), onClick = g.onClick) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(contentAlignment = Alignment.Center) {
                            Rings(listOf(g.fraction to c), 104.dp, 10.dp)
                            Icon(g.icon, null, Modifier.size(32.dp), c)
                        }
                        Spacer(Modifier.height(10.dp))
                        T(g.title, 14, 700, align = TextAlign.Center, lines = 3)
                        T(g.note, 12, color = p.sub)
                    }
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    if (s.goals.isEmpty()) Empty("Say “goal: save 50000” to set one.")
}

private class Medal(
    val title: String,
    val note: String,
    val fraction: Float,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val onClick: () -> Unit,
)
