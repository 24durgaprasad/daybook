package com.daybook.app.platform

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.RemoteViews
import com.daybook.app.MainActivity
import com.daybook.app.R
import com.daybook.app.clock
import com.daybook.app.core

/** Every widget. Sizes are the designed ones, in dp; `opens` is where a tap leads. */
enum class WidgetLook(
    val type: Class<out BaseWidget>, val title: String, val about: String,
    val width: Int, val height: Int, val layout: Int, val opens: String,
) {
    RINGS(RingsWidget::class.java, "Rings", "Walk, spending and tasks at a glance", 170, 170, R.layout.widget_canvas, "today"),
    LEFT(LeftWidget::class.java, "Money left", "What remains this month", 170, 170, R.layout.widget_canvas, "money"),
    STEPS(StepsWidget::class.java, "Step dial", "Steps with your goal around them", 170, 170, R.layout.widget_canvas, "today"),
    HABITS(HabitsWidget::class.java, "Habit streak", "Your habits over the last 7 days", 170, 170, R.layout.widget_canvas, "me"),
    STRIP(StripWidget::class.java, "Day strip", "One slim row with a quick add button", 354, 76, R.layout.widget_strip, "today"),
    QUICK(QuickWidget::class.java, "Quick add", "Speak, or add an expense, task or card", 354, 76, R.layout.widget_quick, "today"),
    BENTO(BentoWidget::class.java, "Bento", "Everything in tiles", 354, 170, R.layout.widget_canvas, "today"),
    WEEK(WeekWidget::class.java, "Spending week", "Seven days of spending", 354, 170, R.layout.widget_canvas, "money"),
    JOURNAL(DayWidget::class.java, "Journal", "Your day as a sentence", 354, 170, R.layout.widget_canvas, "today"),
    NEXT(NextWidget::class.java, "Next up", "Today beside what is coming", 354, 170, R.layout.widget_canvas, "plan"),
    TODO(TodoWidget::class.java, "To-do list", "Tick tasks without opening the app", 354, 250, R.layout.widget_todo, "tasks"),
    FULL(FullWidget::class.java, "Full dashboard", "Rings, money and your next event", 354, 250, R.layout.widget_canvas, "today"),
}

class RingsWidget : BaseWidget()
class LeftWidget : BaseWidget()
class StepsWidget : BaseWidget()
class HabitsWidget : BaseWidget()
class StripWidget : BaseWidget()
class QuickWidget : BaseWidget()
class BentoWidget : BaseWidget()
class WeekWidget : BaseWidget()
class DayWidget : BaseWidget()
class NextWidget : BaseWidget()
class TodoWidget : BaseWidget()
class FullWidget : BaseWidget()

abstract class BaseWidget : AppWidgetProvider() {
    /** Reads the step counter first, so the numbers drawn are current. */
    private fun redraw(context: Context) {
        val result = goAsync()
        Steps.sample(context) {
            Thread {
                runCatching { Widgets.refresh(context) }
                result.finish()
            }.start()
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = redraw(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = redraw(context)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Widgets.TICK -> redraw(context)
            Widgets.TOGGLE -> {
                val id = intent.getLongExtra(Widgets.TASK, 0)
                val task = context.core.snapshot(clock()).tasks.firstOrNull { it.id == id } ?: return
                context.core.updateEntry(task.copy(done = !task.done))
                Alarms.sync(context)
            }
        }
    }
}

object Widgets {
    const val OPEN = "open"
    const val TICK = "com.daybook.app.WIDGET_TICK"
    const val TOGGLE = "com.daybook.app.WIDGET_TOGGLE"
    const val TASK = "task"

    private fun component(c: Context, look: WidgetLook) = ComponentName(c, look.type)

    /** Redraws every widget on the home screen from the saved entries. */
    @Synchronized
    fun refresh(c: Context) {
        val manager = AppWidgetManager.getInstance(c)
        val placed = WidgetLook.entries.associateWith { manager.getAppWidgetIds(component(c, it)) }.filterValues { it.isNotEmpty() }
        if (placed.isEmpty()) return
        // Does not wake the phone: it runs when the screen is next on.
        c.getSystemService(AlarmManager::class.java).set(
            AlarmManager.RTC, System.currentTimeMillis() + 15 * 60_000,
            PendingIntent.getBroadcast(c, 0, Intent(c, DayWidget::class.java).setAction(TICK), FLAGS),
        )
        val day = WidgetDay.read(c)
        placed.forEach { (look, ids) ->
            ids.forEach { id ->
                val o = manager.getAppWidgetOptions(id)
                val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: look.width
                val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: look.height
                manager.updateAppWidget(id, views(c, look, day, w.coerceIn(60, 600), h.coerceIn(40, 600)))
            }
        }
    }

    /** Shows real drawings in the phone's own widget picker, once per installed version. */
    fun publishPreviews(c: Context) {
        if (Build.VERSION.SDK_INT < 35) return
        val installed = c.packageManager.getPackageInfo(c.packageName, 0).lastUpdateTime
        val prefs = c.getSharedPreferences("widgets", Context.MODE_PRIVATE)
        if (prefs.getLong("previews", 0) == installed) return
        val day = WidgetDay.read(c)
        val manager = AppWidgetManager.getInstance(c)
        val all = WidgetLook.entries.all {
            manager.setWidgetPreview(component(c, it), AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, views(c, it, day, it.width, it.height))
        }
        if (all) prefs.edit().putLong("previews", installed).apply()
    }

    fun add(c: Context, look: WidgetLook): Boolean =
        AppWidgetManager.getInstance(c).requestPinAppWidget(component(c, look), null, null)

    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun open(c: Context, where: String) = PendingIntent.getActivity(
        c, where.hashCode(),
        Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(OPEN, where), FLAGS,
    )

    private fun views(c: Context, look: WidgetLook, day: WidgetDay, w: Int, h: Int) = RemoteViews(c.packageName, look.layout).apply {
        setImageViewBitmap(R.id.widget_image, WidgetArt(c, w, h).draw(look, day))
        setContentDescription(R.id.widget_image, "${look.title}. ${day.summary}")
        setOnClickPendingIntent(R.id.widget_root, open(c, look.opens))
        when (look) {
            WidgetLook.STRIP -> setOnClickPendingIntent(R.id.widget_add, open(c, "capture"))
            WidgetLook.QUICK -> listOf(R.id.quick_0 to "speak", R.id.quick_1 to "expense", R.id.quick_2 to "tasks", R.id.quick_3 to "card")
                .forEach { (id, where) -> setOnClickPendingIntent(id, open(c, where)) }
            WidgetLook.TODO -> {
                setOnClickPendingIntent(R.id.widget_add, open(c, "tasks"))
                listOf(R.id.task_0, R.id.task_1, R.id.task_2, R.id.task_3, R.id.task_4).forEachIndexed { i, id ->
                    val task = day.tasks.getOrNull(i)
                    setOnClickPendingIntent(
                        id,
                        if (task == null) open(c, "tasks") else PendingIntent.getBroadcast(
                            c, task.id.toInt(), Intent(c, TodoWidget::class.java).setAction(TOGGLE).putExtra(TASK, task.id), FLAGS,
                        ),
                    )
                }
            }
            else -> {}
        }
    }
}
