package com.daybook.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uniffi.daybook_core.Entry

@Composable
fun T(
    text: String,
    size: Int = 14,
    weight: Int = 400,
    color: Color = LocalPalette.current.text,
    family: FontFamily = Inter,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.Start,
    lines: Int = Int.MAX_VALUE,
) = Text(
    text, modifier, color = color, textAlign = align, maxLines = lines, overflow = TextOverflow.Ellipsis,
    style = TextStyle(
        fontFamily = family, fontSize = size.sp, fontWeight = FontWeight(weight),
        lineHeight = (size * 1.3f).sp, letterSpacing = if (size >= 24) (-0.03f * size).sp else 0.sp,
    ),
)

@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, pad: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(if (p.dark) 24.dp else 18.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(p.card)
            .then(if (p.dark) Modifier else Modifier.border(1.dp, p.line, shape))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(pad),
        content = content,
    )
}

@Composable
fun Header(over: String, title: String, icon: ImageVector, label: String, action: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            T(over.uppercase(), 12, 700, if (p.dark) p.sub else p.accent)
            T(title, if (p.dark) 36 else 40, if (p.dark) 800 else 600, family = p.heading)
        }
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(if (p.dark) p.card else p.bg)
                .border(1.dp, p.line, CircleShape).clickable(onClick = action),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, Modifier.size(20.dp), if (p.dark) p.accent else p.text) }
    }
}

@Composable
fun Section(title: String) {
    val p = LocalPalette.current
    T(title, 19, if (p.dark) 700 else 600, family = p.heading, modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 10.dp))
}

@Composable
fun Empty(text: String) = T(text, 14, color = LocalPalette.current.sub, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp))

fun iconFor(kind: String, category: String = ""): ImageVector = when (kind) {
    "expense" -> when (category) {
        "food" -> Icons.Utensils
        "travel" -> Icons.Bike
        "bills" -> Icons.Receipt
        "shopping" -> Icons.ShoppingBag
        "health" -> Icons.HeartPulse
        else -> Icons.CircleEllipsis
    }
    "work" -> Icons.Briefcase
    "event" -> Icons.Bell
    "goal" -> Icons.Target
    "walk" -> Icons.Footprints
    else -> Icons.FileText
}

@Composable
fun tint(kind: String): Color = LocalPalette.current.let {
    when (kind) {
        "expense" -> it.warn
        "work" -> it.third
        "event" -> it.second
        else -> it.accent
    }
}

fun detail(e: Entry): String = when (e.kind) {
    "expense" -> rupees(e.amount)
    "walk" -> "${km(e.amount)} km"
    "event" -> e.due?.let { time(it) } ?: ""
    else -> ""
}

@Composable
fun EntryRow(e: Entry, subtitle: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    val c = tint(e.kind)
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(c.copy(alpha = .15f)), Alignment.Center) {
            Icon(iconFor(e.kind, e.category), null, Modifier.size(18.dp), c)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            T(e.title, 15, 600, lines = 2)
            T(subtitle, 12, color = p.sub)
        }
        Spacer(Modifier.width(8.dp))
        T(detail(e), 14, 600)
    }
}

@Composable
fun Rings(values: List<Pair<Float, Color>>, size: Dp, stroke: Dp) {
    Canvas(Modifier.size(size)) {
        val w = stroke.toPx()
        values.forEachIndexed { i, (fraction, color) ->
            val inset = w / 2 + i * (w + 3.dp.toPx())
            val box = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val style = Stroke(w, cap = StrokeCap.Round)
            drawArc(color.copy(alpha = .18f), 0f, 360f, false, Offset(inset, inset), box, style = style)
            if (fraction > 0f) drawArc(color, -90f, 360f * fraction.coerceAtMost(1f), false, Offset(inset, inset), box, style = style)
        }
    }
}

@Composable
fun Bars(values: List<Long>, labels: List<String>, color: Color, height: Dp = 90.dp) {
    val p = LocalPalette.current
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEachIndexed { i, v ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(height).fillMaxWidth(), Alignment.BottomCenter) {
                    Box(
                        Modifier.fillMaxWidth().fillMaxHeight((v.toFloat() / max).coerceAtLeast(.05f))
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (i == values.lastIndex) color else color.copy(alpha = .3f))
                    )
                }
                T(labels.getOrElse(i) { "" }, 10, color = p.sub)
            }
        }
    }
}

@Composable
fun Trend(values: List<Long>, color: Color, height: Dp = 90.dp) {
    val points = if (values.size < 2) listOf(0L) + values.ifEmpty { listOf(0L) } else values
    Canvas(Modifier.fillMaxWidth().height(height)) {
        val max = points.max().coerceAtLeast(1).toFloat()
        val step = size.width / (points.size - 1)
        fun y(v: Long) = size.height - 4.dp.toPx() - v / max * (size.height - 12.dp.toPx())
        val line = Path().apply {
            moveTo(0f, y(points[0]))
            for (i in 1 until points.size) {
                val mid = (i - .5f) * step
                cubicTo(mid, y(points[i - 1]), mid, y(points[i]), i * step, y(points[i]))
            }
        }
        val fill = Path().apply {
            addPath(line)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = .35f), Color.Transparent)))
        drawPath(line, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
fun Progress(fraction: Float, color: Color) {
    Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(LocalPalette.current.line)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(color))
    }
}

/** Single letters for the last seven days, ending today. */
fun weekLabels(): List<String> = (6 downTo 0).map { at("EEEEE", System.currentTimeMillis() / 1000 - it * 86_400) }
