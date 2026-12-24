package com.daybook.app.platform

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.daybook.app.R
import com.daybook.app.clock
import com.daybook.app.core
import com.daybook.app.flag
import java.util.Calendar

object Alarms {
    private const val REMIND = "remind"
    private const val SUMMARY = "summary"
    private const val TICK = "tick"
    private const val SUB = "sub"
    private const val HABIT = "habit"
    private const val MEMO = "memo"

    fun channels(c: Context) {
        val manager = c.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(REMIND, "Reminders", NotificationManager.IMPORTANCE_HIGH))
        manager.createNotificationChannel(NotificationChannel(SUMMARY, "Daily summaries", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun intent(c: Context, action: String, id: Long = 0): PendingIntent = PendingIntent.getBroadcast(
        c, 0,
        Intent(c, AlarmReceiver::class.java).setAction(action).setData(Uri.parse("daybook://$action/$id")).putExtra("id", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun next(hour: Int, minute: Int): Long = Calendar.getInstance().run {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        timeInMillis
    }

    /** Makes the phone's alarms match the database. Safe to call as often as needed. */
    fun sync(c: Context) {
        Widgets.refresh(c)
        val alarms = c.getSystemService(AlarmManager::class.java)
        fun exact(at: Long, p: PendingIntent) =
            if (alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)

        val prefs = c.getSharedPreferences("alarms", Context.MODE_PRIVATE)
        prefs.getStringSet("set", emptySet())!!.forEach {
            alarms.cancel(intent(c, it.substringBefore(':'), it.substringAfter(':').toLong()))
        }
        val now = System.currentTimeMillis() / 1000
        val set = mutableSetOf<String>()
        fun plan(action: String, id: Long, at: Long) {
            exact(at, intent(c, action, id))
            set += "$action:$id"
        }
        c.core.snapshot(clock()).upcoming.filter { (it.due ?: 0) > now }.forEach { plan(REMIND, it.id, it.due!! * 1000) }
        val life = c.core.life(clock())
        // Nine in the morning, the chosen number of days before; again on the day itself.
        life.subscriptions.forEach { s ->
            val morning = (s.dueAt - 3 * 3600) * 1000
            listOf(morning - s.remindDays * 86_400_000, morning).firstOrNull { it > now * 1000 }?.let { plan(SUB, s.id, it) }
        }
        life.habits.forEach { h -> h.remindMinute?.let { plan(HABIT, h.id, next((it / 60).toInt(), (it % 60).toInt())) } }
        life.memos.filter { it.trashedAt == null }.forEach { n -> n.remindAt?.takeIf { it > now }?.let { plan(MEMO, n.id, it * 1000) } }
        prefs.edit().putStringSet("set", set).apply()

        for ((name, hour) in listOf("morning" to 7, "night" to 21)) {
            val p = intent(c, name)
            if (c.flag("summaries_on")) exact(next(hour, 0), p) else alarms.cancel(p)
        }
        val tick = intent(c, TICK)
        if (c.flag("steps_on")) {
            alarms.setInexactRepeating(AlarmManager.RTC_WAKEUP, now * 1000 + 900_000, AlarmManager.INTERVAL_HALF_HOUR, tick)
            // One reading just before midnight keeps steps on the right day.
            exact(next(23, 58), intent(c, "midnight"))
        } else {
            alarms.cancel(tick)
        }
    }

    private fun show(c: Context, channel: String, id: Int, title: String, text: String, memo: Long? = null) {
        val open = PendingIntent.getActivity(
            c, if (memo == null) 0 else id,
            c.packageManager.getLaunchIntentForPackage(c.packageName)!!.apply { if (memo != null) putExtra(Widgets.OPEN, "memo").putExtra("id", memo) },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        c.getSystemService(NotificationManager::class.java).notify(
            id,
            Notification.Builder(c, channel)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }

    fun fire(c: Context, action: String, id: Long) {
        val s = c.core.snapshot(clock())
        when (action) {
            REMIND -> s.upcoming.firstOrNull { it.id == id }?.let { show(c, REMIND, id.toInt(), it.title, "Reminder") }
            SUB -> c.core.life(clock()).subscriptions.firstOrNull { it.id == id }?.let {
                val days = it.daysLeft
                val soon = if (days <= 0) "today" else if (days == 1L) "tomorrow" else "in $days days"
                show(c, REMIND, 100_000 + id.toInt(), it.name, "₹${it.amount / 100} due $soon")
            }
            HABIT -> c.core.life(clock()).habits.firstOrNull { it.id == id && !it.doneToday }?.let {
                show(c, REMIND, 200_000 + id.toInt(), it.name, "Keep your ${it.streak} day streak going")
            }
            MEMO -> c.core.life(clock()).memos.firstOrNull { it.id == id && it.trashedAt == null }?.let { n ->
                val text = if (n.checklist) n.items.filter { !it.done && it.text.isNotBlank() }.joinToString("\n") { "• ${it.text}" } else n.body
                show(c, REMIND, 300_000 + id.toInt(), n.title.ifBlank { "Note" }, text.ifBlank { "Reminder" }, id)
            }
            "morning" -> {
                val next = s.upcoming.take(3).joinToString { it.title }.ifEmpty { "Nothing planned." }
                val last = s.work.take(3).joinToString { it.title }.ifEmpty { "No work logged yet." }
                show(c, SUMMARY, -1, "Good morning", "Next: $next\nRecent work: $last")
            }
            "night" -> show(
                c, SUMMARY, -2, "Your day",
                "₹${s.spentToday / 100} spent · ${"%.1f".format(s.walkM / 1000.0)} km · ${s.tasksDone} done. Anything missing?",
            )
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val result = goAsync()
        Steps.sample(c) {
            Alarms.fire(c, i.action ?: "", i.getLongExtra("id", 0))
            if (i.action != "remind") Alarms.sync(c)
            result.finish()
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED || i.action == Intent.ACTION_MY_PACKAGE_REPLACED) Alarms.sync(c)
    }
}
