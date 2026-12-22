package com.daybook.app.platform

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Instances

data class PhoneEvent(val title: String, val at: Long)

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
        val out = mutableListOf<PhoneEvent>()
        c.contentResolver.query(uri, arrayOf(Instances.TITLE, Instances.BEGIN), null, null, "${Instances.BEGIN} ASC")?.use {
            while (it.moveToNext() && out.size < 30) out += PhoneEvent(it.getString(0) ?: "Event", it.getLong(1) / 1000)
        }
        return out
    }
}
