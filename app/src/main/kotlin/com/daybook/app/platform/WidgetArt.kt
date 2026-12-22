package com.daybook.app.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.BackgroundColorSpan
import com.daybook.app.R
import com.daybook.app.clock
import com.daybook.app.core
import com.daybook.app.flag
import com.daybook.app.ui.at
import com.daybook.app.ui.day
import com.daybook.app.ui.rupees
import com.daybook.app.ui.time
import uniffi.daybook_core.Entry
import uniffi.daybook_core.Habit
import kotlin.math.abs

data class Coming(val title: String, val at: Long, val allDay: Boolean) {
    val label get() = if (allDay) "${day(at)}, all day" else "${day(at)}, ${time(at)}"
}

/** What the widgets show, read from the saved entries. */
class WidgetDay(
    /** Null while step counting is off. */
    val steps: Long?,
    val metres: Long, val goal: Long, val spent: Long, val limit: Long,
    /** Null until the monthly amount is set. */
    val left: Long?,
    val spentMonth: Long, val done: Int, val total: Int, val week: List<Long>,
    val tasks: List<Entry>, val habits: List<Habit>, val coming: List<Coming>,
) {
    val km get() = "%.1f".format(metres / 1000.0)
    val goalKm get() = "%.1f".format(goal / 1000.0)
    val walkPart get() = part(metres, goal)
    val spentPart get() = part(spent, limit)
    val donePart get() = part(done.toLong(), total.toLong())
    val leftText get() = left?.let { (if (it < 0) "−" else "") + rupees(abs(it)) } ?: "Not set"
    val next get() = coming.firstOrNull()?.let { "${it.title}, ${it.label}" } ?: "Nothing planned"
    val summary get() = "Walked $km kilometres, spent ${rupees(spent)}, $done of $total tasks done. Next: $next"

    companion object {
        private fun part(value: Long, of: Long) = if (of <= 0) 0f else (value.toFloat() / of).coerceIn(0f, 1f)

        fun read(c: Context): WidgetDay {
            val s = c.core.snapshot(clock())
            val now = System.currentTimeMillis() / 1000
            val mine = s.upcoming.filter { (it.due ?: 0) >= now }.map { Coming(it.title, it.due!!, false) }
            val phone = runCatching { PhoneCalendar.upcoming(c) }.getOrDefault(emptyList()).map { Coming(it.title, it.at, it.allDay) }
            return WidgetDay(
                if (c.flag("steps_on") && Steps.granted(c)) s.steps else null,
                s.walkM, s.walkGoalM, s.spentToday, s.dailyBudget, s.left, s.spentMonth,
                s.tasksDone.toInt(), s.tasksTotal.toInt(), s.weekSpend, s.tasks, c.core.life(clock()).habits,
                (mine + phone).sortedBy { it.at },
            )
        }
    }
}

/** Draws a widget at its size on the home screen. All measurements are in dp. */
class WidgetArt(private val c: Context, width: Int, height: Int) {
    private val density = c.resources.displayMetrics.density.coerceAtMost(3f)
    private val w = width.toFloat()
    private val h = height.toFloat()
    private val bitmap = Bitmap.createBitmap((w * density).toInt(), (h * density).toInt(), Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap).also { it.scale(density, density) }
    private val white = Color.WHITE

    private fun pen(size: Float, weight: Int, color: Int, serif: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = c.resources.getFont(if (serif) R.font.fraunces else R.font.inter)
        textSize = size
        this.color = color
        fontVariationSettings = "'wght' $weight"
    }

    /** One line, shrunk a little and then cut short to fit. `y` is the baseline. */
    private fun text(
        value: String, x: Float, y: Float, size: Float, weight: Int, color: Int,
        room: Float = w - x - 14, align: Paint.Align = Paint.Align.LEFT, strike: Boolean = false,
    ) {
        val pen = pen(size, weight, color)
        while (pen.textSize > size * .65f && pen.measureText(value) > room) pen.textSize -= .5f
        pen.isStrikeThruText = strike
        val shown = TextUtils.ellipsize(value, pen, room.coerceAtLeast(10f), TextUtils.TruncateAt.END).toString()
        pen.textAlign = align
        canvas.drawText(shown, x, y, pen)
    }

    private fun box(l: Float, t: Float, r: Float, b: Float, radius: Float, from: Int, to: Int = from) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (from == to) paint.color = from else paint.shader = LinearGradient(l, t, r, b, intArrayOf(from, to), null, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(l, t, r, b, radius, radius, paint)
    }

    private fun back(from: Long, to: Long = from, radius: Float = 26f) = box(0f, 0f, w, h, radius.coerceAtMost(h / 2), from.toInt(), to.toInt())

    private fun bar(l: Float, y: Float, r: Float, part: Float) {
        box(l, y, r, y + 7, 4f, alpha(white, .2f))
        if (part > 0) box(l, y, l + ((r - l) * part).coerceAtLeast(7f), y + 7, 4f, white)
    }

    private fun alpha(color: Int, a: Float) = (color and 0xFFFFFF) or ((a * 255).toInt() shl 24)

    private fun ring(x: Float, y: Float, radius: Float, thick: Float, part: Float, color: Long) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = thick
            strokeCap = Paint.Cap.ROUND
            this.color = alpha(color.toInt(), .2f)
        }
        canvas.drawCircle(x, y, radius, paint)
        paint.color = color.toInt()
        if (part > 0) canvas.drawArc(RectF(x - radius, y - radius, x + radius, y + radius), -90f, 360 * part, false, paint)
    }

    private fun rings(d: WidgetDay, x: Float, y: Float, radius: Float) {
        val thick = radius * .2f
        ring(x, y, radius, thick, d.walkPart, 0xFFFA114F)
        ring(x, y, radius - thick * 1.18f, thick, d.spentPart, 0xFFA6F03C)
        ring(x, y, radius - thick * 2.36f, thick, d.donePart, 0xFF00D9FF)
    }

    private fun dot(x: Float, y: Float, radius: Float, color: Int, hollow: Boolean = false) = canvas.drawCircle(
        x, y, radius,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            if (hollow) { style = Paint.Style.STROKE; strokeWidth = 2f }
        },
    )

    private fun plus(x: Float, y: Float, radius: Float, fill: Long, ink: Int) {
        dot(x, y, radius, fill.toInt())
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; strokeWidth = radius * .16f; strokeCap = Paint.Cap.ROUND }
        val arm = radius * .4f
        canvas.drawLine(x - arm, y, x + arm, y, p)
        canvas.drawLine(x, y - arm, x, y + arm, p)
    }

    fun draw(look: WidgetLook, d: WidgetDay): Bitmap {
        val grey = 0xFF98989F.toInt()
        when (look) {
            WidgetLook.RINGS -> {
                back(0xFF000000)
                rings(d, w / 2, h / 2, minOf(w, h) / 2 - 24)
            }
            WidgetLook.LEFT -> {
                back(0xFF0A84FF, 0xFF3B2BD0)
                text("LEFT THIS MONTH", 16f, 30f, 11f, 700, alpha(white, .75f))
                text(d.leftText, 16f, h - 58, 30f, 800, white)
                val all = (d.left ?: 0) + d.spentMonth
                text(if (d.left == null) "Set it in Money" else "of ${rupees(all)}", 16f, h - 40, 12f, 500, alpha(white, .85f))
                bar(16f, h - 26, w - 16, if (all > 0) ((d.left ?: 0).toFloat() / all).coerceIn(0f, 1f) else 0f)
            }
            WidgetLook.STEPS -> {
                back(0xFF0F2A1D)
                val r = minOf(w, h) / 2 - 20
                ring(w / 2, h / 2, r, r * .16f, d.walkPart, 0xFF30D158)
                text(d.steps?.let { "%,d".format(it) } ?: d.km, w / 2, h / 2 + 6, r * .42f, 800, white, r * 1.5f, Paint.Align.CENTER)
                text(if (d.steps == null) "km · steps off" else "${d.km} of ${d.goalKm} km", w / 2, h / 2 + 24, 11f, 500, 0xFF8FD6A8.toInt(), r * 1.5f, Paint.Align.CENTER)
            }
            WidgetLook.HABITS -> {
                back(0xFFFF9F0A, 0xFFFF375F)
                val top = d.habits.maxByOrNull { it.streak }
                text(if (top == null) "No habits" else "${top.streak} day" + if (top.streak == 1u) "" else "s", 16f, 40f, 27f, 800, white)
                text(top?.name ?: "Add one under Me", 16f, 58f, 12f, 500, white)
                val shown = d.habits.sortedByDescending { it.streak }.take(3)
                val gap = (h - 84) / 3
                shown.forEachIndexed { row, habit ->
                    val step = (w - 32) / 7
                    habit.week.forEachIndexed { i, yes ->
                        dot(16 + step * (i + .5f), 76 + gap * (row + .5f), minOf(step, gap) * .38f, if (yes) white else alpha(white, .28f))
                    }
                }
            }
            WidgetLook.STRIP -> {
                back(0xFF17171A, radius = 38f)
                val r = (h / 2 - 11).coerceAtMost(28f)
                val step = (w - r * 2 - 44) / 3
                listOf((d.steps?.let { "%,d".format(it) } ?: "${d.km} km") to if (d.steps == null) "WALK" else "STEPS", rupees(d.spent) to "SPENT", "${d.done}/${d.total}" to "TASKS")
                    .forEachIndexed { i, (value, name) ->
                        text(value, 22 + step * i, h / 2 + 1, 18f, 800, white, step - 8)
                        text(name, 22 + step * i, h / 2 + 17, 10f, 700, grey, step - 8)
                    }
                plus(w - r - 12, h / 2, r, 0xFFA6F03C, Color.BLACK)
            }
            WidgetLook.QUICK -> {
                back(0xFFFFFDF9, radius = 38f)
                val step = (w - 16) / 4
                listOf("Speak" to 0xFFC2562F, "Expense" to 0xFF3D6B52, "Task" to 0xFF5B5387, "Card" to 0xFFB7791F).forEachIndexed { i, (name, color) ->
                    val l = 8 + step * i
                    box(l + 4, 12f, l + step - 4, h - 12, 26f.coerceAtMost(h / 2 - 12), alpha(color.toInt(), .13f))
                    text(name, l + step / 2, h / 2 + 5, 13f, 700, color.toInt(), step - 18, Paint.Align.CENTER)
                }
            }
            WidgetLook.BENTO -> {
                val g = 8f
                val a = w * .36f
                val mid = a + g + (w - a - g) / 2
                box(0f, 0f, a, h, 24f, 0xFF30B158.toInt(), 0xFF00606E.toInt())
                text("WALK", 15f, 27f, 11f, 700, alpha(white, .75f), a - 28)
                text(d.km, 15f, h - 46, 30f, 800, white, a - 28)
                text("of ${d.goalKm} km", 15f, h - 30, 12f, 500, alpha(white, .85f), a - 28)
                bar(15f, h - 20, a - 15, d.walkPart)
                box(a + g, 0f, w, h / 2 - g / 2, 24f, 0xFF17171A.toInt())
                text("LEFT THIS MONTH", a + g + 15, h * .17f, 11f, 700, grey)
                text(d.leftText, a + g + 15, h * .36f, 23f, 800, white)
                box(a + g, h / 2 + g / 2, mid - g / 2, h, 24f, 0xFFFF9F0A.toInt(), 0xFFFF375F.toInt())
                text("TODAY", a + g + 14, h * .7f, 11f, 700, alpha(white, .85f), mid - a - 34)
                text(rupees(d.spent), a + g + 14, h * .86f, 17f, 800, white, mid - a - 34)
                box(mid + g / 2, h / 2 + g / 2, w, h, 24f, 0xFFBF5AF2.toInt(), 0xFF4B3BD6.toInt())
                text("TASKS", mid + g / 2 + 14, h * .7f, 11f, 700, alpha(white, .85f))
                text("${d.done}/${d.total}", mid + g / 2 + 14, h * .86f, 17f, 800, white)
            }
            WidgetLook.WEEK -> {
                back(0xFF17171A)
                val over = d.spent - d.limit
                text("SPENT TODAY", 16f, 28f, 11f, 700, grey, w * .5f)
                text(rupees(d.spent), 16f, 58f, 28f, 800, white, w * .5f)
                text(
                    if (over > 0) "${rupees(over)} over" else "${rupees(-over)} to spare", w - 16, 29f, 12f, 700,
                    (if (over > 0) 0xFFFF453A else 0xFF30D158).toInt(), w * .42f, Paint.Align.RIGHT,
                )
                val max = d.week.maxOrNull()?.coerceAtLeast(1) ?: 1
                val step = (w - 32) / d.week.size.coerceAtLeast(1)
                val floor = h - 30
                val now = System.currentTimeMillis() / 1000
                d.week.forEachIndexed { i, v ->
                    val x = 16 + step * i
                    val today = i == d.week.lastIndex
                    box(x + 5, floor - (v.toFloat() / max * (floor - 72)).coerceAtLeast(4f), x + step - 5, floor, 7f, alpha(0xFF0A84FF.toInt(), if (today) 1f else .35f))
                    text(at("EEEEE", now - (d.week.lastIndex - i) * 86_400L), x + step / 2, h - 13, 10f, 600, grey, step, Paint.Align.CENTER)
                }
            }
            WidgetLook.JOURNAL -> {
                back(0xFFF6F1E9)
                text(at("EEEE, d MMMM", System.currentTimeMillis() / 1000).uppercase(), 16f, 28f, 11f, 700, 0xFFC2562F.toInt())
                val line = SpannableStringBuilder()
                fun mark(value: String) = line.append(value, BackgroundColorSpan(0x2BC2562F), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                line.append("You walked "); mark("${d.km} km"); line.append(", spent "); mark(rupees(d.spent))
                line.append(" and finished "); mark("${d.done} thing" + if (d.done == 1) "" else "s"); line.append(".")
                val pen = pen(21f, 500, 0xFF2A241D.toInt(), serif = true)
                fun lay() = StaticLayout.Builder.obtain(line, 0, line.length, pen, (w - 32).toInt()).setLineSpacing(4f, 1f).build()
                var made = lay()
                while (made.height > h - 74 && pen.textSize > 12) { pen.textSize -= 1; made = lay() }
                canvas.save()
                canvas.translate(16f, 38 + ((h - 74) - made.height).coerceAtLeast(0f) / 2)
                made.draw(canvas)
                canvas.restore()
                text("Next: ${d.next}", 16f, h - 16, 12f, 500, 0xFF8A7C68.toInt())
            }
            WidgetLook.NEXT -> {
                back(0xFFFFFFFF)
                val now = System.currentTimeMillis() / 1000
                text(at("EEE", now).uppercase(), 18f, 34f, 13f, 700, 0xFFFF3B30.toInt(), 80f)
                text(at("d", now), 16f, 84f, 48f, 300, 0xFF111111.toInt(), 80f)
                text("${d.tasks.count { !it.done }} to do", 18f, h - 20, 12f, 600, 0xFF8A8A8E.toInt(), 80f)
                val l = 112f
                val step = (h - 24) / 3
                if (d.coming.isEmpty()) text("Nothing planned", l, h / 2 + 5, 15f, 600, 0xFF8A8A8E.toInt())
                d.coming.take(3).forEachIndexed { i, e ->
                    val color = listOf(0xFF007AFF, 0xFFFF9500, 0xFF34C759)[i].toInt()
                    val t = 12 + step * i
                    box(l, t + 3, w - 14, t + step - 3, 9f, alpha(color, .1f))
                    box(l, t + 3, l + 4, t + step - 3, 2f, color)
                    text(e.title, l + 13, t + step / 2 - 1, 13f, 700, 0xFF111111.toInt(), w - l - 34)
                    text(e.label, l + 13, t + step / 2 + 14, 11f, 500, 0xFF77777D.toInt(), w - l - 34)
                }
            }
            WidgetLook.TODO -> {
                back(0xFF1C1C1E)
                text("To do", 18f, 35f, 18f, 800, white, w - 100)
                text("${d.done} of ${d.total}", 80f, 35f, 13f, 500, grey, w - 160)
                plus(w - 34, 29f, 17f, 0xFF0A84FF, white)
                val step = (h - 66) / 5
                if (d.tasks.isEmpty()) text("Nothing to do. Tap + to add a task.", 18f, 56 + step, 14f, 500, grey)
                d.tasks.take(5).forEachIndexed { i, t ->
                    val y = 56 + step * (i + .5f)
                    val blue = 0xFF0A84FF.toInt()
                    dot(28f, y, 9f, blue, hollow = !t.done)
                    text(t.title, 50f, y + 5, 14f, 500, if (t.done) grey else white, strike = t.done)
                }
            }
            WidgetLook.FULL -> {
                back(0xFF1A1F3A, 0xFF0B0C14)
                val top = h - 112
                val r = (top / 2 - 14).coerceIn(20f, 60f)
                rings(d, 24 + r, 8 + top / 2, r)
                val l = 24 + r * 2 + 28
                listOf(Triple("Walk", "${d.km} km", 0xFFFA114F), Triple("Spent", rupees(d.spent), 0xFFA6F03C), Triple("Tasks", "${d.done} of ${d.total}", 0xFF00D9FF))
                    .forEachIndexed { i, (name, value, color) ->
                        val y = 13 + top * (i + 1) / 4
                        text(name, l, y, 14f, 700, color.toInt(), 60f)
                        text(value, w - 20, y, 15f, 800, white, w - l - 80, Paint.Align.RIGHT)
                    }
                listOf(Triple("LEFT THIS MONTH", d.leftText, 18f), Triple("NEXT", d.next, 13f)).forEachIndexed { i, (name, value, size) ->
                    val t = h - 104 + i * 48
                    box(14f, t, w - 14, t + 42, 15f, alpha(white, .07f))
                    text(name, 28f, t + 26, 11f, 700, alpha(white, .65f), 120f)
                    text(value, w - 28, t + 27, size, 800, white, w - if (i == 0) 180 else 100, Paint.Align.RIGHT)
                }
            }
        }
        return bitmap
    }
}
