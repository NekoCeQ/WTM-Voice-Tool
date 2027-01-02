package com.wtmt.voicechanger.adb

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.wtmt.voicechanger.MainActivity
import com.wtmt.voicechanger.WtmVoiceApp
import com.wtmt.voicechanger.util.AppLogger
import com.wtmt.voicechanger.util.OemPermissionGuide
import io.github.muntashirakon.adb.android.AdbMdns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AdbPairingUiState(
    val isSearching: Boolean = false,
    val discoveredHost: String? = null,
    val discoveredPort: Int = -1,
    val statusMessage: String = "",
    val isTimedOut: Boolean = false,
    val startError: String? = null,
    val hasDiscoveredPortEver: Boolean = false,
    val lastRawException: String? = null
)

/**
 * Foreground service that discovers the local Wireless Debugging pairing service via mDNS
 * and posts a RemoteInput notification so users can enter the 6-digit pairing code directly
 * from the notification shade without leaving Android's Wireless Debugging screen.
 */
class AdbPairingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var app: WtmVoiceApp
    private lateinit var notificationManager: NotificationManager

    private var adbMdns: AdbMdns? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var pairingJob: kotlinx.coroutines.Job? = null
    private var discoveryTimeoutJob: kotlinx.coroutines.Job? = null
    private var networkRestartJob: kotlinx.coroutines.Job? = null
    private var connectivityManager: ConnectivityManager? = null
    private var wifiNetworkCallback: ConnectivityManager.NetworkCallback? = null
    private var isSearchSessionActive = false
    private var lastWifiNetworkHandle: Long? = null

    @Volatile
    private var discoveredHost: String? = null

    @Volatile
    private var discoveredPort: Int = -1

    override fun onCreate() {
        super.onCreate()
        app = application as WtmVoiceApp
        notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action ?: ACTION_START_SEARCH) {
            ACTION_START_SEARCH -> {
                isSearchSessionActive = true
                registerWifiNetworkCallback()
                if (!AdbNetworkGuard.isWifiConnected(this)) {
                    val msg = "请先连接 Wi-Fi，连接后将自动搜索配对端口"
                    promoteForeground("请先连接 Wi-Fi", "请先连接 Wi-Fi 后再开启系统无线调试配对弹窗", canInput = false)
                    _state.value = AdbPairingUiState(
                        isSearching = true,
                        statusMessage = msg
                    )
                    updateNotification(
                        title = "请先连接 Wi-Fi",
                        text = "请先连接 Wi-Fi 后再开启系统无线调试配对弹窗",
                        canInput = false,
                        showManualAction = true
                    )
                } else {
                    lastWifiNetworkHandle = AdbNetworkGuard.firstConnectedWifiHandle()
                        ?: connectivityManager?.activeNetwork?.networkHandle
                    promoteForeground("正在搜索无线调试配对端口", "请在系统「无线调试」中点击「使用配对码配对设备」", canInput = false)
                    startMdnsDiscovery()
                }
            }

            ACTION_SUBMIT_CODE -> {
                promoteForeground("正在处理无线调试配对", "正在验证 6 位配对码...", canInput = false)
                val inputBundle = intent?.let { RemoteInput.getResultsFromIntent(it) }
                val code = inputBundle?.getCharSequence(KEY_PAIRING_CODE)?.toString().orEmpty().trim()
                val host = discoveredHost ?: "127.0.0.1"
                val port = discoveredPort
                handlePairingSubmission(host, port, code)
            }

            ACTION_STOP -> {
                promoteForeground("正在停止无线调试配对助手", "即将关闭通知...", canInput = false)
                stopPairingSafely()
            }
        }
        return START_NOT_STICKY
    }

    private fun scheduleDiscoveryTimeout() {
        discoveryTimeoutJob?.cancel()
        discoveryTimeoutJob = scope.launch {
            delay(MDNS_DISCOVERY_TIMEOUT_MS)
            if (discoveredPort <= 0) {
                val msg = "未发现配对端口，请确认配对弹窗仍开着，或改用手动配对"
                _state.value = _state.value.copy(
                    isSearching = true,
                    isTimedOut = true,
                    statusMessage = msg
                )
                updateNotification(
                    title = "未发现无线调试配对端口",
                    text = msg,
                    canInput = false,
                    showManualAction = true
                )
            }
        }
    }

    private fun startMdnsDiscovery() {
        stopMdnsDiscovery()
        discoveredHost = null
        discoveredPort = -1
        _state.value = AdbPairingUiState(
            isSearching = true,
            statusMessage = "正在监听本机无线调试配对服务，请前往系统「无线调试」点击「使用配对码配对设备」"
        )
        scheduleDiscoveryTimeout()

        runCatching {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wm?.createMulticastLock("wtmt_adb_pairing")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }

        val mdns = AdbMdns(this, AdbMdns.SERVICE_TYPE_TLS_PAIRING) { hostAddress, port ->
            scope.launch {
                if (hostAddress != null && port > 0) {
                    discoveryTimeoutJob?.cancel()
                    val host = hostAddress.hostAddress ?: "127.0.0.1"
                    discoveredHost = host
                    discoveredPort = port
                    _state.value = AdbPairingUiState(
                        isSearching = true,
                        discoveredHost = host,
                        discoveredPort = port,
                        statusMessage = "已发现配对端口 :$port，请下拉通知栏输入 6 位配对码",
                        isTimedOut = false,
                        startError = null,
                        hasDiscoveredPortEver = true
                    )
                    updateNotification(
                        title = "已发现配对端口 :$port",
                        text = "点下方「输入配对码」填写 6 位数字，配对后将自动激活离线保活",
                        canInput = true,
                        showManualAction = false
                    )
                } else {
                    val hadPort = discoveredPort > 0
                    discoveredHost = null
                    discoveredPort = -1
                    if (hadPort) {
                        _state.value = _state.value.copy(
                            discoveredHost = null,
                            discoveredPort = -1,
                            isTimedOut = false,
                            statusMessage = "配对端口已关闭，正在重新搜索新的配对端口..."
                        )
                        updateNotification(
                            title = "配对端口已关闭",
                            text = "原配对弹窗已关闭，请重新打开配对弹窗，或改用手动配对",
                            canInput = false,
                            showManualAction = true
                        )
                    }
                    scheduleDiscoveryTimeout()
                }
            }
        }
        adbMdns = mdns
        runCatching { mdns.start() }.onFailure { err ->
            discoveryTimeoutJob?.cancel()
            AppLogger.e("WirelessADB", "mDNS discovery start failed", err)
            val mapped = AdbErrorMapper.map(err, isPairingStage = true)
            _state.value = AdbPairingUiState(
                isSearching = false,
                startError = mapped.userMessage,
                statusMessage = "端口发现启动失败：${mapped.userMessage}",
                lastRawException = mapped.rawDetail
            )
            updateNotification(
                title = "端口自动发现启动失败",
                text = "无法启动无线调试端口搜索，请改用手动配对",
                canInput = false,
                showManualAction = true
            )
        }
    }

    private fun handlePairingSubmission(host: String, port: Int, code: String) {
        if (port <= 0) {
            updateNotification(
                title = "未发现配对端口",
                text = "请先在系统「无线调试」点开「使用配对码配对设备」弹窗",
                canInput = false
            )
            return
        }
        val digits = code.filter { it.isDigit() }
        if (digits.length != 6) {
            updateNotification(
                title = "配对码格式有误（端口 :$port）",
                text = "请输入完整的 6 位数字配对码并重试",
                canInput = true
            )
            return
        }

        if (pairingJob?.isActive == true) {
            return
        }

        updateNotification(
            title = "正在配对并激活离线保活...",
            text = "正在验证端口 :$port 的无线调试授权",
            canInput = false
        )

        pairingJob = scope.launch {
            val pairRes = app.storageManager.pairWirelessAdb(host, port, digits)
            if (pairRes.isFailure) {
                val mapped = pairRes.exceptionOrNull()?.let { AdbErrorMapper.map(it, isPairingStage = true) }
                val err = mapped?.userMessage ?: "配对失败，请核对配对码与配对端口后重试"
                _state.value = _state.value.copy(
                    statusMessage = err,
                    lastRawException = mapped?.rawDetail
                )
                updateNotification(
                    title = "配对失败（端口 :$port）",
                    text = "$err，请核对 6 位配对码后重试",
                    canInput = true,
                    showManualAction = true
                )
                return@launch
            }

            // Wait briefly for adbd to register the newly trusted key, then activate offline daemon
            delay(500L)
            val actRes = app.storageManager.activateWirelessAdbDaemon()
            if (actRes.isSuccess) {
                postResultNotification(
                    title = "内置无线 ADB 配对并激活成功",
                    text = "离线保活守护进程已启动，请保持「无线调试」开启，直接断开 Wi-Fi 切流量即可返回使用"
                )
                stopPairingSafely()
            } else {
                val mapped = actRes.exceptionOrNull()?.let { AdbErrorMapper.map(it, isPairingStage = false) }
                val rawErr = mapped?.userMessage ?: "自动激活未完成"
                val err = if (mapped != null &&
                    mapped.category != AdbErrorCategory.NETWORK_ISSUE &&
                    mapped.category != AdbErrorCategory.SECURITY_BLOCKED
                ) {
                    OemPermissionGuide.appendActivationTip(rawErr)
                } else {
                    rawErr
                }
                postResultNotification(
                    title = "配对成功，请返回 App 点「一键激活」",
                    text = "自动激活未完成（$err），回 App 设置页点一次「一键激活保活」即可"
                )
                stopPairingSafely()
            }
        }
    }

    private fun ensureChannel() {
        val ch = NotificationChannel(
            CHANNEL_ID,
            "无线调试配对助手",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "用于在系统无线调试页面直接通过通知栏输入 6 位配对码"
        }
        notificationManager.createNotificationChannel(ch)
    }

    private fun promoteForeground(title: String, text: String, canInput: Boolean) {
        val notif = buildNotification(title, text, canInput)
        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notif, fgType)
    }

    private fun updateNotification(
        title: String,
        text: String,
        canInput: Boolean,
        showManualAction: Boolean = false
    ) {
        notificationManager.notify(
            NOTIFICATION_ID,
            buildNotification(title, text, canInput, showManualAction)
        )
    }

    private fun buildNotification(
        title: String,
        text: String,
        canInput: Boolean,
        showManualAction: Boolean = false
    ): Notification {
        val openAppPi = PendingIntent.getActivity(
            this,
            300,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, AdbPairingService::class.java).apply { action = ACTION_STOP }
        val stopPi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(
                this,
                302,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getService(
                this,
                302,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openAppPi)

        if (canInput) {
            val remoteInput = RemoteInput.Builder(KEY_PAIRING_CODE)
                .setLabel("输入 6 位配对码")
                .build()
            val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val replyIntent = Intent(this, AdbPairingService::class.java).apply { action = ACTION_SUBMIT_CODE }
            val replyPi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(
                    this,
                    301,
                    replyIntent,
                    replyFlags
                )
            } else {
                PendingIntent.getService(
                    this,
                    301,
                    replyIntent,
                    replyFlags
                )
            }
            val replyAction = NotificationCompat.Action.Builder(
                0,
                "输入配对码",
                replyPi
            ).addRemoteInput(remoteInput).build()
            builder.addAction(replyAction)
        }

        if (showManualAction) {
            val manualIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_MANUAL_ADB_SHEET, true)
                putExtra(EXTRA_MANUAL_ADB_TAB, 0)
            }
            val manualPi = PendingIntent.getActivity(
                this,
                304,
                manualIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "手动配对", manualPi)
        }

        builder.addAction(0, "停止搜索", stopPi)
        return builder.build()
    }

    private fun postResultNotification(title: String, text: String) {
        val openAppPi = PendingIntent.getActivity(
            this,
            303,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openAppPi)
            .build()
        notificationManager.notify(NOTIFICATION_RESULT_ID, notif)
    }

    private fun registerWifiNetworkCallback() {
        unregisterNetworkCallbackSafely()
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        connectivityManager = cm
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                AdbNetworkGuard.markWifiAvailable(network.networkHandle)
                scope.launch(Dispatchers.Main) {
                    scheduleNetworkDiscoveryRestart(network.networkHandle, forceOnLinkChange = false)
                }
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                scope.launch(Dispatchers.Main) {
                    scheduleNetworkDiscoveryRestart(network.networkHandle, forceOnLinkChange = true)
                }
            }

            override fun onLost(network: Network) {
                AdbNetworkGuard.markWifiLost(network.networkHandle)
                scope.launch(Dispatchers.Main) {
                    if (!isSearchSessionActive) return@launch
                    if (!AdbNetworkGuard.isWifiConnected(this@AdbPairingService, excludingNetworkHandle = network.networkHandle)) {
                        lastWifiNetworkHandle = null
                        stopMdnsDiscovery()
                        discoveredHost = null
                        discoveredPort = -1
                        val msg = "Wi-Fi 已断开，请先连接 Wi-Fi 后继续配对"
                        _state.value = _state.value.copy(
                            isSearching = true,
                            discoveredHost = null,
                            discoveredPort = -1,
                            isTimedOut = false,
                            statusMessage = msg
                        )
                        updateNotification(
                            title = "Wi-Fi 已断开",
                            text = msg,
                            canInput = false,
                            showManualAction = true
                        )
                    }
                }
            }
        }
        wifiNetworkCallback = cb
        runCatching { cm.registerNetworkCallback(request, cb) }
            .onFailure { err ->
                AppLogger.w("WirelessADB", "registerNetworkCallback failed: ${err.javaClass.simpleName}")
                wifiNetworkCallback = null
            }
    }

    private fun scheduleNetworkDiscoveryRestart(networkHandle: Long, forceOnLinkChange: Boolean) {
        networkRestartJob?.cancel()
        networkRestartJob = scope.launch {
            delay(500L)
            if (!isSearchSessionActive) return@launch
            if (!AdbNetworkGuard.isWifiConnected(this@AdbPairingService)) return@launch
            if (discoveredPort <= 0 && (forceOnLinkChange || adbMdns == null || networkHandle != lastWifiNetworkHandle)) {
                lastWifiNetworkHandle = networkHandle
                startMdnsDiscovery()
            }
        }
    }

    private fun unregisterNetworkCallbackSafely() {
        networkRestartJob?.cancel()
        networkRestartJob = null
        val cb = wifiNetworkCallback ?: return
        wifiNetworkCallback = null
        runCatching { connectivityManager?.unregisterNetworkCallback(cb) }
    }

    private fun stopMdnsDiscovery() {
        discoveryTimeoutJob?.cancel()
        discoveryTimeoutJob = null
        runCatching { adbMdns?.stop() }
        adbMdns = null
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
    }

    private fun stopPairingSafely() {
        isSearchSessionActive = false
        lastWifiNetworkHandle = null
        unregisterNetworkCallbackSafely()
        stopMdnsDiscovery()
        _state.value = AdbPairingUiState(isSearching = false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        isSearchSessionActive = false
        unregisterNetworkCallbackSafely()
        stopMdnsDiscovery()
        _state.value = AdbPairingUiState(isSearching = false)
        scope.cancel()
    }

    companion object {
        private const val CHANNEL_ID = "wtm_adb_pairing_channel"
        private const val NOTIFICATION_ID = 7101
        private const val NOTIFICATION_RESULT_ID = 7102

        const val ACTION_START_SEARCH = "com.wtmt.voicechanger.action.ADB_START_PAIRING"
        const val ACTION_SUBMIT_CODE = "com.wtmt.voicechanger.action.ADB_SUBMIT_CODE"
        const val ACTION_STOP = "com.wtmt.voicechanger.action.ADB_STOP_PAIRING"
        const val KEY_PAIRING_CODE = "key_pairing_code"
        const val EXTRA_OPEN_MANUAL_ADB_SHEET = "com.wtmt.voicechanger.extra.OPEN_MANUAL_ADB_SHEET"
        const val EXTRA_MANUAL_ADB_TAB = "com.wtmt.voicechanger.extra.MANUAL_ADB_TAB"
        private const val MDNS_DISCOVERY_TIMEOUT_MS = 20_000L

        private val _state = MutableStateFlow(AdbPairingUiState())
        val state: StateFlow<AdbPairingUiState> = _state.asStateFlow()

        fun startPairingSearch(context: Context) {
            val intent = Intent(context, AdbPairingService::class.java).apply {
                action = ACTION_START_SEARCH
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopPairingSearch(context: Context) {
            val intent = Intent(context, AdbPairingService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
