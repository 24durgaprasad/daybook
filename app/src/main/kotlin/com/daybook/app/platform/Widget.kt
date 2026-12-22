package com.daybook.app.platform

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

    companion object {
        const val CAPTURE = "capture"

        fun refresh(c: Context) {
            val manager = AppWidgetManager.getInstance(c)
            val ids = manager.getAppWidgetIds(ComponentName(c, DayWidget::class.java))
            if (ids.isEmpty()) return
            val s = c.core.snapshot(clock())
            val now = System.currentTimeMillis() / 1000
            val next = s.upcoming.firstOrNull { (it.due ?: 0) >= now }
            val open = s.tasks.count { !it.done }
            val views = RemoteViews(c.packageName, R.layout.widget)
            views.setTextViewText(R.id.widget_steps, "%,d steps".format(s.steps))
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
