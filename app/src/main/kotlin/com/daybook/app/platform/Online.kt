package com.daybook.app.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

fun Context.online(): Boolean {
    val network = getSystemService(ConnectivityManager::class.java)
    return network.getNetworkCapabilities(network.activeNetwork)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
}
