package com.daybook.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.sin

private val paths = HashMap<String, Path>()
private fun path(d: String) = paths.getOrPut(d) { PathParser().parsePathString(d).toPath() }

/** A picture drawn in a 120 by 120 square. Give it whole numbers of waves so the loop has no seam. */
class ArtScope(private val draw: DrawScope, private val phase: Float, private val intro: Float) {
    /** From -1 to 1 and back, `times` per loop. */
    fun wave(times: Int = 1, shift: Float = 0f): Float = sin(2 * PI * (phase * times + shift)).toFloat()

    /** From 0 to 1, starting again `times` per loop. */
    fun cycle(times: Int = 1, shift: Float = 0f): Float = (phase * times + shift).mod(1f)

    /** From 0 to 1 with a small overshoot, between two moments of the entrance. */
    fun pop(from: Float, to: Float): Float {
        val x = ((intro - from) / (to - from)).coerceIn(0f, 1f) - 1
        return 1 + 2.7f * x * x * x + 1.7f * x * x
    }

    fun fill(d: String, color: Color, alpha: Float = 1f) = draw.drawPath(path(d), color, alpha.coerceIn(0f, 1f))

    fun stroke(d: String, color: Color, width: Float, alpha: Float = 1f) = draw.drawPath(
        path(d), color, alpha.coerceIn(0f, 1f), Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )

    fun circle(x: Float, y: Float, r: Float, color: Color, alpha: Float = 1f) =
        draw.drawCircle(color, r, Offset(x, y), alpha.coerceIn(0f, 1f))

    fun oval(x: Float, y: Float, rx: Float, ry: Float, color: Color, alpha: Float = 1f) =
        draw.drawOval(color, Offset(x - rx, y - ry), Size(rx * 2, ry * 2), alpha.coerceIn(0f, 1f))

    fun box(x: Float, y: Float, w: Float, h: Float, r: Float, color: Color, alpha: Float = 1f) =
        draw.drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(r), alpha = alpha.coerceIn(0f, 1f))

    /** Moves by (x, y), then turns and scales about (px, py). */
    fun group(
        x: Float = 0f, y: Float = 0f, turn: Float = 0f, sx: Float = 1f, sy: Float = sx,
        px: Float = 60f, py: Float = 60f, content: ArtScope.() -> Unit,
    ) {
        if (sx == 0f || sy == 0f) return
        draw.withTransform({
            translate(x, y)
            rotate(turn, Offset(px, py))
            scale(sx, sy, Offset(px, py))
        }) { content() }
    }

    /** The four-pointed glint used around every picture. */
    fun sparkle(x: Float, y: Float, r: Float, shift: Float = 0f, color: Color = Color.White) {
        val s = ((wave(1, shift) + .2f) / 1.2f).coerceIn(0f, 1f) * r / 10
        group(x, y, 0f, s, s, 0f, 0f) { fill("M0-10C1.5-2.500 2.500-1.500 10 0C2.500 1.500 1.500 2.500 0 10C-1.500 2.500-2.500 1.500-10 0C-2.500-1.500-1.500-2.500 0-10Z", color) }
    }
}

/** Draws a picture. Moving ones build themselves up piece by piece, then idle; still ones cost nothing. */
@Composable
fun Picture(art: Art, modifier: Modifier, moving: Boolean = true, delay: Int = 0) {
    if (!moving) {
        Canvas(modifier) { paint(art, 0f, 1f) }
        return
    }
    val intro = remember(art) { Animatable(0f) }
    LaunchedEffect(art) { intro.animateTo(1f, tween(1100, delay, LinearEasing)) }
    val phase by rememberInfiniteTransition(label = "art").animateFloat(
        0f, 1f, infiniteRepeatable(tween(5000, easing = LinearEasing)), label = "phase",
    )
    // Read only while drawing, so a moving picture never recomposes its card.
    Canvas(modifier) { paint(art, phase, intro.value) }
}

private fun DrawScope.paint(art: Art, phase: Float, intro: Float) {
    val s = size.minDimension / 120
    withTransform({ scale(s, s, Offset.Zero) }) { ArtScope(this, phase, intro).run { art.draw(this) } }
}
