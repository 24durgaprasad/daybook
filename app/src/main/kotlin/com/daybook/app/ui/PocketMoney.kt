package com.daybook.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daybook.app.MainViewModel
import com.daybook.app.Sheet
import kotlin.math.abs
import uniffi.daybook_core.Entry

private val glass = Color.White.copy(alpha = .55f)
private val soft = Ink.copy(alpha = .72f)

private fun signed(paise: Long) = (if (paise < 0) "−" else "") + rupees(abs(paise))

/** Ten lakh and up needs smaller figures to stay clear of the picture. */
private fun figure(paise: Long) = if (abs(paise) >= 100_000_000) 25 else 33

private fun payments(count: Int) = if (count == 1) "1 payment" else "$count payments"

private fun shade(category: String) = when (category) {
    "food" -> Coral
    "travel" -> Sky
    "bills" -> Color(0xFF9A86E8)
    "shopping" -> Color(0xFFF08BA4)
    "health" -> Color(0xFFD9485F)
    "family" -> Leaf
    else -> Color(0xFFF2BF3E)
}

/** Pockets: what is left, a chart for any day, month or year, and where the money went. */
@Composable
fun PocketMoney(m: MainViewModel) {
    val p = LocalPalette.current
    val s = m.data
    val context = LocalContext.current
    val now = System.currentTimeMillis() / 1000
    var span by rememberSaveable { mutableStateOf(Span.MONTH) }
    var anchor by rememberSaveable { mutableStateOf(now) }
    val from = spanStart(span, anchor)
    val to = spanStart(span, anchor, 1)
    val current = now in from until to
    val book = remember(from, to, s) { m.core.ledger(from, to) }
    val title = at(span.title, from)
    val pickPeriod = { pickDate(context, anchor) { anchor = it } }

    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        T("Money", 30, 700, lines = 1)
        Box(Modifier.weight(1f), Alignment.CenterEnd) {
            Row(
                Modifier.press(pickPeriod).clip(CircleShape).background(p.card).height(44.dp).padding(start = 16.dp, end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                val name = when {
                    !current -> if (span == Span.DAY) at("d MMM yyyy", from) else title
                    span == Span.DAY -> "Today"
                    else -> "This ${span.label.lowercase()}"
                }
                T(name, 14, 600, modifier = Modifier.weight(1f, false), lines = 1)
                Icon(Icons.ChevronDown, "Pick a date", Modifier.size(16.dp), Ink)
            }
        }
        RoundButton(Icons.Search, "Search") { m.sheet = Sheet.Search }
    }

    LeftCard(m, now)
    SpanPicker(span) { span = it }
    SpendCard(
        remember(span, from, book) { chartBars(span, from, book.entries) }, span, title, book.spent, book.received,
        { anchor = spanStart(span, anchor, -1) }, { anchor = spanStart(span, anchor, 1) }, pickPeriod,
    )
    if (!current) QuietButton("Back to today") { anchor = now }

    PillButton("Add expense", Icons.Plus, Modifier.padding(top = 14.dp)) { m.sheet = Sheet.Expense }
    QuietButton("Money returned or received") { m.sheet = Sheet.Income }
    if (current && span == Span.MONTH) WeekCard(m)

    if (book.categories.isNotEmpty()) {
        Section("Where it went")
        val whole = book.categories.sumOf { it.total }.coerceAtLeast(1)
        SplitBar(book.categories.map { it.total.toFloat() / whole to shade(it.name) })
        Column(Modifier.padding(top = 10.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            book.categories.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(shade(it.name)))
                            T("${label(it.name)} ${it.total * 100 / whole}%", 12, color = p.sub, modifier = Modifier.padding(start = 6.dp), lines = 1)
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        // A lone last tile takes the full width.
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            book.categories.withIndex().chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { (i, c) ->
                        PocketTile(artFor("expense", c.name), label(c.name), c.total, ::rupees, payments(c.count.toInt()), Modifier.weight(1f), i) {
                            m.sheet = Sheet.Spending(c.name, from, to, title)
                        }
                    }
                }
            }
        }
    }

    if (book.entries.isEmpty()) Empty(if (current) "Write “spent 120 on tea” and it lands here." else "Nothing recorded then.")
    else if (span == Span.YEAR) {
        Section("Month by month")
        val months = book.entries.groupBy { spanStart(Span.MONTH, it.at) }.toList()
        months.forEachIndexed { i, (month, list) ->
            val spent = list.filter { it.kind == "expense" }
            MonthRow(at("MMMM", month), payments(spent.size), rupees(spent.sumOf { it.amount }), i == months.lastIndex) {
                span = Span.MONTH
                anchor = month
            }
        }
    } else book.entries.groupBy { day(it.at) }.forEach { (date, list) -> DayList(m, date, list) }
    RecurringList(m)
}

@Composable
private fun DayList(m: MainViewModel, date: String, list: List<Entry>) {
    val spent = list.filter { it.kind == "expense" }.sumOf { it.amount }
    Row(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        T(date, 21, 700, modifier = Modifier.weight(1f), lines = 1)
        if (spent > 0) T(rupees(spent), 14, 600, LocalPalette.current.sub, lines = 1)
    }
    list.forEachIndexed { i, e -> PocketRow(e, moneyLine(e, false), i == list.lastIndex) { m.sheet = Sheet.Edit(e) } }
}

@Composable
private fun MonthRow(name: String, note: String, amount: String, last: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().press(onClick).padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        ArtChip(Art.CALENDAR)
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
            T(name, 16, 600, lines = 1)
            T(note, 13, color = p.sub, lines = 1)
        }
        T(amount, 15, 700, lines = 1)
        Icon(Icons.ChevronRight, null, Modifier.padding(start = 6.dp).size(16.dp), p.sub)
    }
    if (!last) HorizontalDivider(color = p.line)
}

@Composable
private fun QuietButton(name: String, onClick: () -> Unit) = Box(
    Modifier.padding(top = 10.dp).fillMaxWidth().press(onClick).clip(CircleShape).background(LocalPalette.current.card).height(50.dp),
    Alignment.Center,
) { T(name, 14, 600, Ink, lines = 1) }

@Composable
private fun Flow(icon: ImageVector, name: String, value: String, modifier: Modifier) =
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(glass), Alignment.Center) { Icon(icon, null, Modifier.size(16.dp), Ink) }
        Column(Modifier.padding(start = 9.dp)) {
            T(name, 12, color = soft, lines = 1)
            T(value, 15, 700, Ink, lines = 1)
        }
    }

/** Always about this month, whatever period the chart shows. */
@Composable
private fun LeftCard(m: MainViewModel, now: Long) {
    val s = m.data
    val start = spanStart(Span.MONTH, now)
    val received = remember(start, s) { m.core.ledger(start, spanStart(Span.MONTH, now, 1)).received }
    val left = s.left
    Pastel(Art.WALLET.pastel, Modifier.fillMaxWidth().arrive(), { m.sheet = Sheet.Balance }) {
        Picture(Art.WALLET, Modifier.align(Alignment.TopEnd).offset(x = 12.dp, y = 4.dp).size(126.dp))
        Column(Modifier.padding(18.dp)) {
            // The end padding keeps the words clear of the wallet.
            Column(Modifier.padding(end = 100.dp).heightIn(min = 104.dp)) {
                T("Left this month", 15, 600, Ink, lines = 1)
                if (left == null) T("Set your monthly money", 23, 700, Ink, lines = 2)
                else Counting(left, figure(left), color = if (left < 0) Color(0xFFB3261E) else Ink, format = ::signed)
                Spacer(Modifier.height(9.dp))
                Box(Modifier.clip(RoundedCornerShape(17.dp)).background(glass).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    // Hard spaces, so a long line only breaks after the dot.
                    T(if (left == null) "Tap to add it" else "of\u00A0${rupees(left + s.spentMonth)}\u00A0· ${rupees(s.spentMonth)}\u00A0spent", 12, 600, Ink, lines = 2)
                }
            }
            HorizontalDivider(Modifier.padding(top = 14.dp, bottom = 13.dp), color = Ink.copy(alpha = .14f))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Flow(Icons.ArrowDownLeft, "Received", rupees(received), Modifier.weight(1f))
                Flow(Icons.ArrowUpRight, "Spent", rupees(s.spentMonth), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SpanPicker(chosen: Span, pick: (Span) -> Unit) {
    val p = LocalPalette.current
    val place = animateFloatAsState(chosen.ordinal.toFloat(), spring(.75f, Spring.StiffnessMediumLow), label = "span")
    Box(Modifier.padding(vertical = 14.dp).fillMaxWidth().clip(CircleShape).background(p.card).padding(4.dp)) {
        Box(Modifier.matchParentSize().drawBehind {
            val wide = size.width / Span.entries.size
            val x = (place.value * wide).coerceIn(0f, size.width - wide)
            drawRoundRect(Ink, Offset(x, 0f), Size(wide, size.height), CornerRadius(size.height / 2))
        })
        Row {
            Span.entries.forEach {
                Box(
                    Modifier.weight(1f).height(42.dp).clip(CircleShape).selectable(it == chosen, role = Role.Tab) { pick(it) },
                    Alignment.Center,
                ) { T(it.label, 14, 600, if (it == chosen) Color.White else p.sub, lines = 1) }
            }
        }
    }
}

@Composable
private fun SpendCard(
    bars: List<Pair<String, Long>>, span: Span, period: String, spent: Long, received: Long,
    back: () -> Unit, forward: () -> Unit, pickPeriod: () -> Unit,
) {
    var picked by remember(bars) { mutableIntStateOf(-1) }
    val best = bars.maxByOrNull { it.second }?.takeIf { it.second > 0 }
    val one = bars.getOrNull(picked)
    Pastel(Art.COINS.pastel, Modifier.fillMaxWidth().arrive(1)) {
        Picture(Art.COINS, Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = 4.dp).size(112.dp), delay = 120)
        Column(Modifier.padding(16.dp)) {
            Column(Modifier.padding(start = 2.dp, end = 100.dp).heightIn(min = 100.dp)) {
                T(if (one == null) "Your spending" else "Spent · ${one.first}", 15, 600, Ink, lines = 1)
                // A picked bar shows at once, so the figure keeps up with a finger.
                if (one == null) Counting(spent, figure(spent), format = ::rupees) else T(rupees(one.second), figure(one.second), 700, Ink, lines = 1)
                if (one != null) T(if (spent > 0) "${one.second * 100 / spent}% of $period" else period, 12, color = soft, lines = 1)
                else if (best != null) T("Highest: ${best.first} · ${rupees(best.second)}", 12, color = soft, lines = 2)
                if (received > 0) T("Received ${rupees(received)}", 12, 600, Forest, lines = 1)
            }
            SpendBars(bars, span, picked, if (best == null) "No spending in $period" else "Spending chart for $period. Highest: ${best.first}, ${rupees(best.second)}") { picked = it }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.ChevronLeft, "Previous ${span.label.lowercase()}", glass, onClick = back)
                Box(Modifier.weight(1f).height(44.dp).press(pickPeriod), Alignment.Center) {
                    T(period, 14, 600, Ink, align = TextAlign.Center, lines = 1)
                }
                RoundButton(Icons.ChevronRight, "Next ${span.label.lowercase()}", glass, onClick = forward)
            }
        }
    }
}

/** Rounded bars that spring up one after another. Tap or drag to pick one, tap it again to let go. */
@Composable
private fun SpendBars(bars: List<Pair<String, Long>>, span: Span, picked: Int, about: String, pick: (Int) -> Unit) {
    val grow = remember(bars) { Animatable(0f) }
    val spot = remember(bars) { Animatable(0f) }
    val glow = animateFloatAsState(if (picked < 0) 0f else 1f, tween(180), label = "glow")
    val chosen = remember(bars) { mutableIntStateOf(-1) }
    LaunchedEffect(bars) { grow.animateTo(1f, tween(1000, easing = LinearEasing)) }
    LaunchedEffect(bars, picked) {
        val before = chosen.intValue
        chosen.intValue = picked
        if (picked >= 0) {
            if (before < 0) spot.snapTo(picked.toFloat()) else spot.animateTo(picked.toFloat(), spring(.8f, Spring.StiffnessMedium))
        }
    }
    val measure = rememberTextMeasurer()
    val names = remember(bars, measure) {
        bars.mapIndexed { i, (name, _) ->
            val text = when (span) {
                Span.DAY -> name
                Span.MONTH -> if (i % 7 == 0) "${i + 1}" else ""
                Span.YEAR -> name.take(1)
            }
            if (text.isEmpty()) null
            else measure.measure(text, TextStyle(fontFamily = Inter, fontSize = 11.sp, fontWeight = FontWeight(500)), maxLines = 1)
        }
    }
    val max = (bars.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1)
    Canvas(
        Modifier.fillMaxWidth().height(172.dp).semantics { contentDescription = about }
            .pointerInput(bars) {
                detectTapGestures {
                    val i = (it.x / size.width * bars.size).toInt().coerceIn(0, bars.lastIndex)
                    pick(if (i == chosen.intValue) -1 else i)
                }
            }
            .pointerInput(bars) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    pick((change.position.x / size.width * bars.size).toInt().coerceIn(0, bars.lastIndex))
                }
            },
    ) {
        val slot = size.width / bars.size
        val wide = (slot * .7f).coerceAtMost(28.dp.toPx())
        val floor = size.height - 28.dp.toPx()
        val room = floor - 22.dp.toPx() // Leaves space for the overshoot.
        if (glow.value > 0f) {
            val w = (wide + 10.dp.toPx()).coerceAtLeast(20.dp.toPx())
            val x = ((spot.value + .5f) * slot - w / 2).coerceIn(0f, size.width - w)
            drawRoundRect(Color.White, Offset(x, 0f), Size(w, size.height), CornerRadius(w / 2), alpha = .62f * glow.value)
        }
        bars.forEachIndexed { i, (_, value) ->
            val x = i * slot + (slot - wide) / 2
            val share = value.toFloat() / max
            if (value <= 0) {
                val h = 4.dp.toPx()
                drawRoundRect(Ocean, Offset(x, floor - h), Size(wide, h), CornerRadius(h / 2), alpha = .16f)
            } else {
                val t = ((grow.value - .45f * i / bars.size) / .55f).coerceIn(0f, 1f) - 1
                val tall = (share * room).coerceAtLeast(wide.coerceAtMost(12.dp.toPx())) * (1 + 2.7f * t * t * t + 1.7f * t * t)
                val color = if (i == picked || share > .66f) Ocean else if (share > .33f) Sky else Color(0xFF70A9EE)
                if (tall > 0f) drawRoundRect(
                    color, Offset(x, floor - tall), Size(wide, tall), CornerRadius(minOf(wide, tall) / 2),
                    alpha = if (i == picked) 1f else 1f - .4f * glow.value,
                )
            }
            names[i]?.let {
                val left = (x + wide / 2 - it.size.width / 2).coerceIn(0f, (size.width - it.size.width).coerceAtLeast(0f))
                drawText(it, if (i == picked) Ink else soft, Offset(left, floor + 7.dp.toPx()))
            }
        }
    }
}

@Composable
private fun WeekCard(m: MainViewModel) {
    val week = m.life.insight
    if (week.thisWeek <= 0 && week.lastWeek <= 0) return
    val change = week.thisWeek - week.lastWeek
    Pastel(Art.FLAME.pastel, Modifier.padding(top = 14.dp).fillMaxWidth().arrive(2)) {
        Picture(Art.FLAME, Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = 6.dp).size(104.dp), delay = 200)
        Column(Modifier.padding(18.dp)) {
            Column(Modifier.padding(end = 90.dp).heightIn(min = 88.dp)) {
                T("Last 7 days", 15, 600, Ink, lines = 1)
                Counting(week.thisWeek, 27, format = ::rupees)
                T(
                    when {
                        week.lastWeek == 0L -> "Nothing recorded the week before."
                        change > 0 -> "${rupees(change)} more than the week before."
                        change < 0 -> "${rupees(-change)} less than the week before."
                        else -> "Same as the week before."
                    }, 13, color = Ink, lines = 2,
                )
            }
            if (week.topTotal > 0) T("Most went on ${week.topReason}: ${rupees(week.topTotal)}", 13, color = soft, modifier = Modifier.padding(top = 6.dp))
            week.biggestAt?.let { T("Biggest day: ${day(it)}, ${rupees(week.biggestTotal)}", 13, color = soft) }
        }
    }
}
