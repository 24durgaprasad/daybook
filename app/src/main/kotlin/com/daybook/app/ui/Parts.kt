package com.daybook.app.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
    val shape = RoundedCornerShape(p.radius.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(p.card)
            .border(1.dp, p.border, shape)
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
            T(over.uppercase(), 12, 700, if (p.style == Style.ACTIVITY) p.sub else p.accent)
            T(title, if (p.style == Style.JOURNAL) 40 else 34, if (p.style == Style.JOURNAL) 600 else 800, family = p.heading)
        }
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(p.card)
                .border(1.dp, p.line, CircleShape).clickable(onClick = action),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, Modifier.size(20.dp), p.text) }
    }
}

@Composable
fun Section(title: String) {
    val p = LocalPalette.current
    if (p.style == Style.POCKETS) T(title, 21, 700, modifier = Modifier.padding(top = 26.dp, bottom = 8.dp))
    else T(title, 19, 600, family = p.heading, modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 10.dp))
}

/** A switch whose knob can also be seen while it is off. */
@Composable
fun OnOff(on: Boolean, onChange: ((Boolean) -> Unit)?) = LocalPalette.current.let { p ->
    Switch(on, onChange, colors = SwitchDefaults.colors(uncheckedThumbColor = p.sub, uncheckedBorderColor = p.sub))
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
        "family" -> Icons.User
        else -> Icons.CircleEllipsis
    }
    "work" -> Icons.Briefcase
    "event" -> Icons.Bell
    "goal" -> Icons.Target
    "task" -> Icons.Check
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
    "income" -> "+" + rupees(e.amount)
    "walk" -> "${km(e.amount)} km"
    "event" -> e.due?.let { time(it) } ?: ""
    else -> ""
}

@Composable
fun EntryRow(e: Entry, subtitle: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    if (p.style == Style.POCKETS) return PocketRow(e, subtitle, onClick = onClick)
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

/** Spending bars. Tap one to read its amount. */
@Composable
fun SpendChart(bars: List<Pair<String, Long>>, color: Color, height: Dp = 110.dp) {
    val p = LocalPalette.current
    var picked by remember(bars) { mutableStateOf<Int?>(null) }
    val grow = remember { Animatable(0f) }
    LaunchedEffect(bars) {
        grow.snapTo(0f)
        grow.animateTo(1f, tween(500))
    }
    val max = (bars.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1)
    val shown = picked?.let { bars.getOrNull(it) } ?: bars.maxByOrNull { it.second }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        if (shown != null && shown.second > 0) {
            T((if (picked == null) "Highest: " else "") + "${shown.first} · ${rupees(shown.second)}", 12, 600, p.sub)
        }
        Canvas(
            Modifier.fillMaxWidth().height(height).padding(top = 6.dp).pointerInput(bars) {
                detectTapGestures { picked = (it.x / size.width * bars.size).toInt().coerceIn(0, bars.lastIndex) }
            },
        ) {
            val slot = size.width / bars.size
            val width = slot * .65f
            bars.forEachIndexed { i, (_, value) ->
                val tall = if (value == 0L) 2.dp.toPx() else (value.toFloat() / max * size.height * grow.value).coerceAtLeast(4.dp.toPx())
                drawRoundRect(
                    if (value == 0L) p.line else if (picked == null || picked == i) color else color.copy(alpha = .35f),
                    Offset(i * slot + (slot - width) / 2, size.height - tall),
                    Size(width, tall),
                    CornerRadius(width / 3),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(0, bars.size / 2, bars.lastIndex).forEach { T(bars[it].first, 10, color = p.sub) }
        }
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
