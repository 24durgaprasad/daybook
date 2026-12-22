package com.daybook.app.platform

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Instances
import java.util.TimeZone

data class PhoneEvent(val title: String, val at: Long, val allDay: Boolean)

/** Read-only view of the calendars already synced to the phone. */
object PhoneCalendar {
    fun granted(c: Context) = c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun upcoming(c: Context, days: Int = 14): List<PhoneEvent> {
        if (!granted(c)) return emptyList()
        val now = System.currentTimeMillis()
        val uri = Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, now)
            ContentUris.appendId(it, now + days * 86_400_000L)
        }.build()
        // Each account brings its own copy of holidays and shared events, so list every event once.
        val seen = mutableSetOf<Pair<String, Long>>()
        val out = mutableListOf<PhoneEvent>()
        val columns = arrayOf(Instances.TITLE, Instances.BEGIN, Instances.ALL_DAY)
        c.contentResolver.query(uri, columns, null, null, "${Instances.BEGIN} ASC")?.use {
            while (it.moveToNext() && out.size < 30) {
                val title = (it.getString(0) ?: "Event").trim()
                val allDay = it.getInt(2) == 1
                var at = it.getLong(1) / 1000
                // All-day events are stored as midnight UTC; move them to midnight here.
                if (allDay) at -= TimeZone.getDefault().getOffset(at * 1000) / 1000
                if (seen.add(title.lowercase() to at)) out += PhoneEvent(title, at, allDay)
            }
        }
        return out
    }
}
