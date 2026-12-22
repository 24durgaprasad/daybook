package com.daybook.app.platform

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.daybook.app.clock
import com.daybook.app.core
import com.daybook.app.flag

/** Reads payment notifications from UPI, bank and SMS apps only. Nothing else is looked at. */
class PaymentListener : NotificationListenerService() {
    private val apps = setOf(
        "com.google.android.apps.nbu.paisa.user", "com.phonepe.app", "net.one97.paytm", "in.org.npci.upiapp",
    )
    private val messaging = setOf("com.google.android.apps.messaging", "com.android.mms", "com.oneplus.mms")

    override fun onNotificationPosted(n: StatusBarNotification) {
        val name = n.packageName
        if (name == packageName || (name !in apps && name !in messaging && "bank" !in name.lowercase())) return
        if (!flag("payments_on")) return
        val extras = n.notification.extras
        val text = listOfNotNull(
            extras.getCharSequence(Notification.EXTRA_TITLE),
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT),
        ).joinToString(". ")
        core.payment(text, name in messaging, clock())
        DayWidget.refresh(this)
    }
}
