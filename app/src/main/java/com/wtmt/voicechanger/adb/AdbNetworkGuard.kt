package com.wtmt.voicechanger.adb

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.wtmt.voicechanger.util.AppLogger
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

internal class WifiHandleTracker {
    private val connectedHandles = ConcurrentHashMap.newKeySet<Long>()

    fun markAvailable(handle: Long) {
        connectedHandles.add(handle)
    }

    fun markLost(handle: Long) {
        connectedHandles.remove(handle)
    }

    fun firstHandle(): Long? = connectedHandles.firstOrNull()

    fun hasAnyConnected(excludingHandle: Long? = null): Boolean {
        return connectedHandles.any { it != excludingHandle }
    }

    fun clear() {
        connectedHandles.clear()
    }
}

object AdbNetworkGuard {

    private const val TAG = "AdbNetworkGuard"
    private val tracker = WifiHandleTracker()
    private val callbackRegistered = AtomicBoolean(false)

    fun init(context: Context) {
        if (!callbackRegistered.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            callbackRegistered.set(false)
            return
        }
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                tracker.markAvailable(network.networkHandle)
            }

            override fun onLost(network: Network) {
                tracker.markLost(network.networkHandle)
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                if (networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    tracker.markAvailable(network.networkHandle)
                } else {
                    tracker.markLost(network.networkHandle)
                }
            }
        }
        runCatching { cm.registerNetworkCallback(request, callback) }
            .onFailure { err ->
                callbackRegistered.set(false)
                AppLogger.w(TAG, "注册 Wi-Fi 多网络监听失败", err)
            }
    }

    fun markWifiAvailable(networkHandle: Long) {
        tracker.markAvailable(networkHandle)
    }

    fun markWifiLost(networkHandle: Long) {
        tracker.markLost(networkHandle)
    }

    fun firstConnectedWifiHandle(): Long? = tracker.firstHandle()

    fun isWifiConnected(context: Context, excludingNetworkHandle: Long? = null): Boolean {
        init(context)
        if (tracker.hasAnyConnected(excludingNetworkHandle)) {
            return true
        }
        return runCatching {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val activeNetwork = cm.activeNetwork ?: return false
            if (activeNetwork.networkHandle == excludingNetworkHandle) return false
            val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        }.getOrDefault(false)
    }
}
