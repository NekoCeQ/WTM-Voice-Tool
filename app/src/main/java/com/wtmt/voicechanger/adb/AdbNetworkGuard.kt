package com.wtmt.voicechanger.adb

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

object AdbNetworkGuard {

    fun isWifiConnected(context: Context): Boolean {
        return runCatching {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val activeNetwork = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        }.getOrDefault(false)
    }
}
