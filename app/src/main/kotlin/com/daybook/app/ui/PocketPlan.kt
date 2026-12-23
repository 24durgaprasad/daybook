package com.daybook.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private val Glass = Color.White.copy(alpha = .55f)

/** The month's name, its year, which jumps to a date, and the button for a new event. */
@Composable
fun PlanHeader(month: String, year: String, onJump: () -> Unit, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            T(month, 30, 700, modifier = Modifier.weight(1f, fill = false), lines = 1)
            Spacer(Modifier.width(10.dp))
            Row(
                Modifier.semantics { contentDescription = "Jump to a date" }.press(onJump).clip(CircleShape)
                    .background(LocalPalette.current.card).height(40.dp).padding(horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                T(year, 14, 600, lines = 1)
                Icon(Icons.ChevronDown, null, Modifier.padding(start = 5.dp).size(15.dp), Ink)
            }
        }
        Spacer(Modifier.width(8.dp))
        RoundButton(Icons.Plus, "Add event", onClick = onAdd)
    }
}

@Composable
private fun PlanDay(d: Int, chosen: Boolean, today: Boolean, marked: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val on = animateFloatAsState(if (chosen) 1f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "day")
    Box(modifier.height(44.dp).selectable(chosen, interactionSource = null, indication = null, onClick = onPick)) {
        Box(
            Modifier.align(Alignment.TopCenter).size(35.dp).clip(CircleShape).background(if (today) Color.White else Color.Transparent),
            Alignment.Center,
        ) {
            Box(Modifier.matchParentSize().graphicsLayer { scaleX = on.value.coerceAtLeast(0f); scaleY = scaleX }.clip(CircleShape).background(Ink))
            T("$d", 15, if (chosen || today) 700 else 500, if (chosen) Color.White else Ink, lines = 1)
        }
        if (marked) Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp).size(5.dp).clip(CircleShape).background(Ocean)
                .semantics { contentDescription = "Has plans" },
        )
    }
}

/** The blue calendar card. `blanks` is how many squares come before the first, `today` is 0 in other months. */
@Composable
fun PlanCalendar(
    month: String, year: String, ahead: Int, current: Boolean, blanks: Int, length: Int, today: Int, picked: Int?, marked: Set<Int>,
    onPick: (Int) -> Unit, onPrevious: () -> Unit, onNext: () -> Unit, onToday: () -> Unit,
) = Pastel(Art.CALENDAR.pastel, Modifier.fillMaxWidth().arrive()) {
    Picture(Art.CALENDAR, Modifier.align(Alignment.TopEnd).offset(x = (-6).dp, y = 4.dp).size(112.dp))
    Column(Modifier.padding(16.dp)) {
        Column(Modifier.heightIn(min = 108.dp).padding(start = 4.dp, top = 4.dp, end = 108.dp)) {
            T(if (current) "Things ahead" else "Things planned", 15, 600, Ink, lines = 1)
            Counting(ahead.toLong(), 36) { "$it" }
            T("in $month", 13, color = Ink.copy(alpha = .7f), lines = 1)
        }
        key(month, year) {
            Column(Modifier.arrive()) {
                Row(Modifier.padding(bottom = 6.dp)) {
                    "MTWTFSS".forEach { T("$it", 12, 600, Ink.copy(alpha = .6f), modifier = Modifier.weight(1f), align = TextAlign.Center) }
                }
                (List(blanks) { 0 } + (1..length)).chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        for (i in 0 until 7) {
                            val d = week.getOrElse(i) { 0 }
                            if (d == 0) Spacer(Modifier.weight(1f))
                            else PlanDay(d, d == picked, d == today, d in marked, Modifier.weight(1f)) { onPick(d) }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.ChevronLeft, "Previous month", Glass, onClick = onPrevious)
            Row(Modifier.weight(1f).padding(horizontal = 6.dp), Arrangement.Center, Alignment.CenterVertically) {
                T("$month $year", 14, 600, Ink, modifier = Modifier.weight(1f, fill = false), lines = 1)
                if (!current) Box(
                    Modifier.padding(start = 8.dp).press(onToday).clip(CircleShape).background(Glass).height(36.dp).padding(horizontal = 12.dp),
                    Alignment.Center,
                ) { T("Today", 13, 700, Ink, lines = 1) }
            }
            RoundButton(Icons.ChevronRight, "Next month", Glass, onClick = onNext)
        }
    }
}

/** A list row: something square in front, a title, a note under it and maybe a figure at the end. */
@Composable
fun PlanLine(title: String, note: String, last: Boolean, onClick: (() -> Unit)?, end: String = "", front: @Composable () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.press(onClick) else Modifier).padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        front()
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
            T(title, 16, 600, lines = 3)
            T(note, 13, color = p.sub)
        }
        if (end.isNotEmpty()) T(end, 13, 600, p.sub, lines = 1)
    }
    if (!last) HorizontalDivider(color = p.line)
}

/** The day of an event, on the calendar's blue or, for the phone's own calendar, on lilac. */
@Composable
fun DateBlock(due: Long, phone: Boolean) = Column(
    Modifier.width(50.dp).clip(RoundedCornerShape(16.dp)).background(if (phone) Art.BILL.pastel else Art.CALENDAR.pastel).padding(vertical = 5.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    T(at("d", due), 19, 700, Ink, lines = 1)
    T(at("EEE", due), 11, 600, Ink.copy(alpha = .7f), lines = 1)
}
