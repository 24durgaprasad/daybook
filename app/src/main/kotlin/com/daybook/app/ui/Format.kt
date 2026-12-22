package com.daybook.app.ui

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val rupeeFormat = NumberFormat.getIntegerInstance(Locale("en", "IN"))

fun rupees(paise: Long): String = "₹" + rupeeFormat.format(paise / 100)
fun km(metres: Long): String = "%.1f".format(metres / 1000.0)
fun at(pattern: String, epoch: Long): String = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(epoch * 1000))
fun time(epoch: Long) = at("h:mm a", epoch)
fun day(epoch: Long): String {
    val d = at("yyyyMMdd", epoch)
    val now = System.currentTimeMillis() / 1000
    return when (d) {
        at("yyyyMMdd", now) -> "Today"
        at("yyyyMMdd", now - 86_400) -> "Yesterday"
        at("yyyyMMdd", now + 86_400) -> "Tomorrow"
        else -> at("EEE, d MMM", epoch)
    }
}
