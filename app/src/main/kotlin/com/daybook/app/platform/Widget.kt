package com.daybook.app.platform

import com.daybook.app.flag
import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.daybook.app.MainActivity
import com.daybook.app.R
import com.daybook.app.clock
import com.daybook.app.core
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Steps, spending and what is next, on the home screen. */
class DayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val result = goAsync()
        Steps.sample(context) {
            refresh(context)
            result.finish()
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == TICK) {
            val result = goAsync()
            Steps.sample(context) {
                refresh(context)
                result.finish()
            }
        }
    }

    override fun onDisabled(context: Context) = context.getSystemService(AlarmManager::class.java).cancel(tick(context))

    companion object {
        private const val TICK = "com.daybook.app.WIDGET_TICK"

        private fun tick(c: Context) = PendingIntent.getBroadcast(
            c, 3, Intent(c, DayWidget::class.java).setAction(TICK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        const val CAPTURE = "capture"

        fun refresh(c: Context) {
            val manager = AppWidgetManager.getInstance(c)
            val ids = manager.getAppWidgetIds(ComponentName(c, DayWidget::class.java))
            if (ids.isEmpty()) return
            // Does not wake the phone: it runs when the screen is next on.
            c.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, System.currentTimeMillis() + 15 * 60_000, tick(c))
            val s = c.core.snapshot(clock())
            val now = System.currentTimeMillis() / 1000
            val next = s.upcoming.firstOrNull { (it.due ?: 0) >= now }
            val open = s.tasks.count { !it.done }
            val views = RemoteViews(c.packageName, R.layout.widget)
            views.setTextViewText(
                R.id.widget_steps,
                if (c.flag("steps_on") && Steps.granted(c)) "%,d steps".format(s.steps) else "Step counting is off",
            )
            views.setTextViewText(R.id.widget_walk, "%.1f of %.1f km".format(s.walkM / 1000.0, s.walkGoalM / 1000.0))
            views.setTextViewText(R.id.widget_day, "₹${s.spentToday / 100} spent today · $open to do")
            views.setTextViewText(
                R.id.widget_next,
                next?.let { "Next: ${it.title}, ${SimpleDateFormat("EEE h:mm a", Locale.getDefault()).format(Date(it.due!! * 1000))}" }
                    ?: "Nothing planned",
            )
            fun launch(request: Int, capture: Boolean) = PendingIntent.getActivity(
                c, request,
                Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(CAPTURE, capture),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, launch(1, false))
            views.setOnClickPendingIntent(R.id.widget_add, launch(2, true))
            manager.updateAppWidget(ids, views)
        }
    }
}
