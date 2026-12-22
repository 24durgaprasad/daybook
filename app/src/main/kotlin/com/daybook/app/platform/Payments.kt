package com.daybook.app.platform

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.daybook.app.clock
import com.daybook.app.core
import com.daybook.app.flag

/** Whether payment reading works, and what it last saw. Message text is never kept here. */
object Payments {
    /** Goes up when a payment is added, so an open screen can refresh. */
    var added by mutableStateOf(0)

    /** Whether Android is delivering notifications to Daybook at the moment. */
    var connected by mutableStateOf(false)

    fun component(c: Context) = ComponentName(c, PaymentListener::class.java)

    fun allowed(c: Context) = c.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(component(c))

    /** Android can drop the listener after an update or a battery clean-up. This asks for it back. */
    fun reconnect(c: Context) {
        if (c.flag("payments_on") && allowed(c) && !connected) runCatching { NotificationListenerService.requestRebind(component(c)) }
    }

    fun prefs(c: Context) = c.getSharedPreferences("payments", Context.MODE_PRIVATE)
}

/** Reads payment notifications from UPI, bank and SMS apps only. Nothing else is looked at. */
class PaymentListener : NotificationListenerService() {
    private val apps = mapOf(
        "money.super.payments" to "super.money",
        "com.google.android.apps.nbu.paisa.user" to "Google Pay",
        "com.phonepe.app" to "PhonePe",
        "net.one97.paytm" to "Paytm",
        "in.org.npci.upiapp" to "BHIM",
        "com.sbi.upi" to "BHIM SBI Pay",
        "com.sbi.lotusintouch" to "YONO SBI",
        "com.axis.mobile" to "Axis Mobile",
        "com.dreamplug.androidapp" to "CRED",
        "com.naviapp" to "Navi",
        "indwin.c3.shareapp" to "slice",
        "money.jupiter" to "Jupiter",
        "com.fampay.in" to "FamApp",
        "com.popclub.android" to "POP",
        "com.freecharge.android" to "Freecharge",
    )
    private val messaging = setOf("com.google.android.apps.messaging", "com.android.mms", "com.oneplus.mms")

    override fun onListenerConnected() {
        Payments.connected = true
        // Payments that arrived while Daybook was not listening, if their notifications are still there.
        val dayAgo = System.currentTimeMillis() - 86_400_000L
        runCatching { activeNotifications }.getOrNull().orEmpty()
            .filter { it.postTime > dayAgo }.sortedBy { it.postTime }.forEach(::read)
    }

    override fun onListenerDisconnected() {
        Payments.connected = false
    }

    override fun onNotificationPosted(n: StatusBarNotification) = read(n)

    private fun read(n: StatusBarNotification) {
        val name = n.packageName
        if (name == packageName) return
        val sms = name in messaging || name == Telephony.Sms.getDefaultSmsPackage(this)
        val source = apps[name] ?: if (sms) "SMS" else if ("bank" in name.lowercase()) "Bank app" else return
        if (!flag("payments_on")) return
        val extras = n.notification.extras
        val text = listOfNotNull(
            extras.getCharSequence(Notification.EXTRA_TITLE),
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT),
        ).joinToString(". ")

        // Remembered by a fingerprint, so an entry you deleted does not come back on the next check.
        val prefs = Payments.prefs(this)
        val print = "$name|${n.postTime}|${text.hashCode()}"
        val seen = prefs.getString("seen", "").orEmpty().split("\n")
        if (print in seen) return
        val added = runCatching { core.payment(text, sms, clock().copy(now = n.postTime / 1000)) }.getOrNull() != null
        prefs.edit().putString("seen", (seen + print).takeLast(200).joinToString("\n")).apply {
            if (added) putString("last", source).putLong("last_at", n.postTime / 1000)
        }.apply()
        if (!added) return
        Payments.added++
        Widgets.refresh(this)
    }
}
