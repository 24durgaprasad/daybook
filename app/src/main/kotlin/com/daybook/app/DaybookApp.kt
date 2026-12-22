package com.daybook.app

import android.app.Application
import android.content.Context
import com.daybook.app.platform.Alarms
import uniffi.daybook_core.Clock
import uniffi.daybook_core.Daybook
import java.util.TimeZone

class DaybookApp : Application() {
    val core: Daybook by lazy { Daybook.open(getDatabasePath("daybook.db").also { it.parentFile?.mkdirs() }.path) }

    override fun onCreate() {
        super.onCreate()
        Alarms.channels(this)
    }
}

val Context.core: Daybook get() = (applicationContext as DaybookApp).core

fun clock(): Clock {
    val now = System.currentTimeMillis()
    return Clock(now / 1000, TimeZone.getDefault().getOffset(now) / 1000)
}

fun Context.flag(key: String): Boolean = core.setting(key) == "1"
