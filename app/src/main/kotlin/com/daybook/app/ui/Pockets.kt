package com.daybook.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val Ink = Color(0xFF12211D)
val Forest = Color(0xFF1D5C45)
val Ocean = Color(0xFF1F56A8)
val Sky = Color(0xFF3E8EFB)
val Coral = Color(0xFFFF9A70)
val Leaf = Color(0xFF82C255)

/** Shrinks a little while held, then springs back. */
fun Modifier.press(onClick: () -> Unit): Modifier = composed {
    val touch = remember { MutableInteractionSource() }
    val held by touch.collectIsPressedAsState()
    val scale by animateFloatAsState(if (held) .96f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale }.clickable(touch, null, onClick = onClick)
}

/** Rises and fades in, `order` places after the first. */
fun Modifier.arrive(order: Int = 0): Modifier = composed {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(420, order * 60, FastOutSlowInEasing)) }
    graphicsLayer { alpha = shown.value; translationY = (1 - shown.value) * 24.dp.toPx() }
}

/** A number that counts from what it showed before to its new value. */
@Composable
fun Counting(value: Long, size: Int, weight: Int = 700, color: Color = Ink, format: (Long) -> String) {
    var from by remember { mutableStateOf(0L) }
    val run = remember { Animatable(0f) }
    LaunchedEffect(value) {
        from += ((value - from) * run.value).toLong().takeIf { run.isRunning } ?: 0
        run.snapTo(0f)
        run.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        from = value
    }
    T(format(if (run.value >= 1f) value else from + ((value - from) * run.value).toLong()), size, weight, color, lines = 1)
}

/** A pastel card. Content is placed freely, so a picture can hang off an edge. */
@Composable
fun Pastel(color: Color, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable BoxScope.() -> Unit) = Box(
    modifier.then(if (onClick != null) Modifier.press(onClick) else Modifier).clip(RoundedCornerShape(28.dp)).background(color),
    content = content,
)

/** The half-width tile: name and arrow on top, picture on the right, figure below. */
@Composable
fun PocketTile(art: Art, name: String, value: Long, format: (Long) -> String, note: String, modifier: Modifier, order: Int = 0, onClick: () -> Unit) {
    Pastel(art.pastel, modifier.arrive(order).height(166.dp), onClick) {
        Picture(art, Modifier.align(Alignment.TopEnd).offset(x = (-6).dp, y = 30.dp).size(82.dp), delay = order * 90)
        T(name, 15, 600, Ink, modifier = Modifier.padding(16.dp), lines = 1)
        Icon(Icons.ArrowUpRight, null, Modifier.align(Alignment.TopEnd).padding(16.dp).size(17.dp), Ink)
        Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 13.dp)) {
            Counting(value, 21, format = format)
            if (note.isNotEmpty()) T(note, 12, color = Ink.copy(alpha = .7f), lines = 1)
        }
    }
}

/** The rounded square with a still picture that starts every list row. */
@Composable
fun ArtChip(art: Art, size: Dp = 46.dp) = Box(
    Modifier.size(size).clip(RoundedCornerShape(size * .32f)).background(art.pastel), Alignment.Center,
) { Picture(art, Modifier.size(size * .82f), moving = false) }

/** The full-width ink button, with its label centred and an icon at the end. */
@Composable
fun PillButton(label: String, icon: ImageVector = Icons.ArrowRight, modifier: Modifier = Modifier, color: Color = Ink, onClick: () -> Unit) = Box(
    modifier.fillMaxWidth().press(onClick).clip(CircleShape).background(color).height(56.dp),
    Alignment.Center,
) {
    T(label, 15, 700, Color.White, lines = 1)
    Icon(icon, null, Modifier.align(Alignment.CenterEnd).padding(end = 22.dp).size(18.dp), Color.White)
}

/** A round button on a pastel or white background. */
@Composable
fun RoundButton(icon: ImageVector, label: String, color: Color = LocalPalette.current.card, size: Dp = 44.dp, onClick: () -> Unit) = Box(
    Modifier.size(size).press(onClick).clip(CircleShape).background(color), Alignment.Center,
) { Icon(icon, label, Modifier.size(size * .43f), Ink) }

/** Coloured lengths side by side, growing from nothing. Fractions are of the whole bar. */
@Composable
fun SplitBar(parts: List<Pair<Float, Color>>, height: Dp = 14.dp) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(900, 150, FastOutSlowInEasing)) }
    Row(Modifier.fillMaxWidth().height(height).clip(CircleShape).background(LocalPalette.current.line)) {
        val shown = parts.filter { it.first > .004f }
        shown.forEach { (fraction, color) ->
            Box(Modifier.weight((fraction * grow.value).coerceAtLeast(.0001f)).fillMaxHeight().padding(end = 3.dp).clip(RoundedCornerShape(4.dp)).background(color))
        }
        val rest = 1 - shown.sumOf { it.first.toDouble() }.toFloat() * grow.value
        if (rest > .0001f) Spacer(Modifier.weight(rest))
    }
}
