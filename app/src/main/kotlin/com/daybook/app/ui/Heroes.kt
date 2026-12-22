package com.daybook.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import uniffi.daybook_core.Category
import uniffi.daybook_core.Snapshot

@Composable
private fun Rings(values: List<Pair<Float, Color>>, size: Dp, stroke: Dp) {
    Canvas(Modifier.size(size)) {
        val w = stroke.toPx()
        values.forEachIndexed { i, (fraction, color) ->
            val inset = w / 2 + i * (w + 3.dp.toPx())
            val box = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val style = Stroke(w, cap = StrokeCap.Round)
            drawArc(color.copy(alpha = .2f), 0f, 360f, false, Offset(inset, inset), box, style = style)
            if (fraction > 0f) drawArc(color, -90f, 360f * fraction.coerceAtMost(1f), false, Offset(inset, inset), box, style = style)
        }
    }
}

private fun ratio(a: Long, b: Long) = if (b > 0) a.toFloat() / b else 0f

private data class Metric(val name: String, val value: String, val of: String, val color: Color, val fraction: Float, val icon: ImageVector)

@Composable
private fun metrics(s: Snapshot): List<Metric> {
    val p = LocalPalette.current
    return listOf(
        Metric("Walk", km(s.walkM), "/${km(s.walkGoalM)} km", p.second, ratio(s.walkM, s.walkGoalM), Icons.Footprints),
        Metric("Spend", rupees(s.spentToday), "/${s.dailyBudget / 100}", p.accent, ratio(s.spentToday, s.dailyBudget), Icons.Wallet),
        Metric("Tasks", "${s.tasksDone}", "/${s.tasksTotal}", p.third, ratio(s.tasksDone.toLong(), s.tasksTotal.toLong()), Icons.Check),
    )
}

/** Activity: three big rings with bold numbers underneath. */
@Composable
fun ActivityHero(s: Snapshot) {
    val m = metrics(s)
    Panel(pad = 22.dp) {
        Box(Modifier.fillMaxWidth(), Alignment.Center) { Rings(m.map { it.fraction to it.color }, 230.dp, 24.dp) }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 12.dp)) {
        m.forEach {
            Column(Modifier.weight(1f)) {
                T(it.name, 13, 500)
                Row(verticalAlignment = Alignment.Bottom) {
                    T(it.value, 28, 800, it.color)
                    T(it.of, 12, 700, it.color, modifier = Modifier.padding(bottom = 4.dp))
                }
            }
        }
    }
}

/** Liquid Glass: rings and legend inside one frosted panel. */
@Composable
fun GlassHero(s: Snapshot) {
    val m = metrics(s)
    Panel(Modifier.padding(bottom = 12.dp), pad = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Rings(m.map { it.fraction to it.color }, 130.dp, 12.dp)
            Spacer(Modifier.width(20.dp))
            Column {
                m.forEach {
                    T(it.value, 20, 700, it.color)
                    T("${it.name} ${it.of}", 11, color = LocalPalette.current.sub, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
        }
    }
}

/** Cards: one tidy card for each number. */
@Composable
fun CardsHero(s: Snapshot) {
    metrics(s).forEach {
        Panel(Modifier.padding(bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(it.icon, null, Modifier.size(17.dp), it.color)
                Spacer(Modifier.width(8.dp))
                T(it.name, 14, 700, it.color)
            }
            Row(Modifier.padding(top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
                T(it.value, 34, 800)
                T(" ${it.of}", 13, 600, LocalPalette.current.sub, modifier = Modifier.padding(bottom = 6.dp))
            }
            Progress(it.fraction, it.color)
        }
    }
}

private val gradients = listOf(
    Color(0xFFFF9F0A) to Color(0xFFFF375F), Color(0xFF32ADE6) to Color(0xFF0051D5),
    Color(0xFFBF5AF2) to Color(0xFF5E5CE6), Color(0xFF30B158) to Color(0xFF00707A),
)

private fun name(c: Category) = c.name.replaceFirstChar { it.uppercase() }

/** Activity: bright category tiles, two to a row. */
@Composable
fun CategoryTiles(categories: List<Category>) {
    categories.chunked(2).forEachIndexed { row, pair ->
        Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEachIndexed { i, c ->
                val (a, b) = gradients[(row * 2 + i) % gradients.size]
                Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(a, b))).padding(16.dp)) {
                    Icon(iconFor("expense", c.name), null, Modifier.size(24.dp), Color.White)
                    Spacer(Modifier.height(18.dp))
                    T(rupees(c.total), 24, 800, Color.White)
                    T("${name(c)} · ${c.count}", 12, 600, Color.White)
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** Cards: a wallet stack, each pass tucked under the next. */
@Composable
fun CategoryStack(categories: List<Category>) {
    categories.forEachIndexed { i, c ->
        val (a, b) = gradients[i % gradients.size]
        val last = i == categories.lastIndex
        Row(
            Modifier.offset(y = (-18 * i).dp).fillMaxWidth().shadow(8.dp, RoundedCornerShape(22.dp))
                .clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(a, b)))
                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = if (last) 40.dp else 30.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(iconFor("expense", c.name), null, Modifier.size(20.dp), Color.White)
            T(name(c), 15, 700, Color.White, modifier = Modifier.weight(1f).padding(start = 10.dp))
            T(rupees(c.total), 22, 800, Color.White)
        }
    }
}
