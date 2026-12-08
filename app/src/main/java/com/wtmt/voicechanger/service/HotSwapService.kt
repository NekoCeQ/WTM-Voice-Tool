package com.wtmt.voicechanger.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.wtmt.voicechanger.MainActivity
import com.wtmt.voicechanger.WtmVoiceApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

enum class HotSwapStage(val label: String) {
    IDLE("未启动"),
    PREPARING_LAUNCH("正在确保原版通过开屏校验..."),
    WAITING_FOR_LOBBY("等待进入游戏主界面，进入后点「替换语音」"),
    REPLACING("正在热替换语音包..."),
    REPLACED("语音包已替换，退出游戏将自动还原原版"),
    RESTORING("正在还原原版语音..."),
    ERROR("操作失败")
}

data class HotSwapStatus(
    val isRunning: Boolean = false,
    val packId: String? = null,
    val packName: String = "",
    val stage: HotSwapStage = HotSwapStage.IDLE,
    val detail: String = ""
)

class HotSwapService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var app: WtmVoiceApp
    private lateinit var windowManager: WindowManager
    private lateinit var notificationManager: NotificationManager

    private var currentPackId: String? = null
    private var currentPackName: String = ""
    private var stage: HotSwapStage = HotSwapStage.IDLE
    private var detailText: String = ""
    private var isCollapsed: Boolean = false
    private var isBusy: Boolean = false

    private var watcherJob: Job? = null
    private var actionJob: Job? = null

    // Floating overlay views
    private var overlayRoot: LinearLayout? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var titleView: TextView? = null
    private var statusView: TextView? = null
    private var primaryBtn: TextView? = null
    private var secondaryBtn: TextView? = null
    private var collapseBtn: TextView? = null
    private var expandedContent: LinearLayout? = null
    private var collapsedOrb: TextView? = null

    override fun onCreate() {
        super.onCreate()
        app = application as WtmVoiceApp
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        ensureNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START_SESSION
        when (action) {
            ACTION_START_SESSION -> {
                val packId = intent?.getStringExtra(EXTRA_PACK_ID)
                val packName = intent?.getStringExtra(EXTRA_PACK_NAME).orEmpty()
                val shouldLaunchGame = intent?.getBooleanExtra(EXTRA_LAUNCH_GAME, true) ?: true
                if (packId.isNullOrBlank()) {
                    stopSelfSafely()
                    return START_NOT_STICKY
                }
                currentPackId = packId
                currentPackName = packName.ifBlank { "语音包" }
                promoteToForeground()
                startHotSwapSession(shouldLaunchGame)
            }

            ACTION_INJECT_NOW -> {
                promoteToForeground()
                triggerInject()
            }

            ACTION_RESTORE_NOW -> {
                promoteToForeground()
                triggerRestore(stopAfter = false)
            }

            ACTION_RESTORE_AND_STOP -> {
                promoteToForeground()
                triggerRestore(stopAfter = true)
            }

            ACTION_STOP_SESSION -> {
                stopSelfSafely()
            }
        }
        return START_NOT_STICKY
    }

    private fun promoteToForeground() {
        val notif = buildNotification()
        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notif, fgType)
    }

    private fun startHotSwapSession(shouldLaunchGame: Boolean) {
        actionJob?.cancel()
        actionJob = serviceScope.launch {
            isBusy = true
            try {
                val cfg = app.configStore.current
                if (cfg.enableFloatingOverlay && Settings.canDrawOverlays(this@HotSwapService)) {
                    showOrUpdateOverlay()
                }

                // Step 1: Ensure game launches with original files so startup integrity check passes
                if (shouldLaunchGame && cfg.autoRestoreBeforeLaunch) {
                    updateState(HotSwapStage.PREPARING_LAUNCH, "确保原版语音就绪以跳过开屏校验...")
                    val restoreRes = app.voicePackRepository.ensureOriginalBeforeLaunch { _, msg ->
                        serviceScope.launch { updateState(HotSwapStage.PREPARING_LAUNCH, msg) }
                    }
                    if (restoreRes.isFailure) {
                        val err = restoreRes.exceptionOrNull()?.message ?: "未知错误"
                        isBusy = false
                        updateState(HotSwapStage.ERROR, "启动前还原失败: $err")
                        return@launch
                    }
                }

                // Step 2: Launch War Thunder Mobile if requested
                isBusy = false
                if (shouldLaunchGame) {
                    val launchIntent = packageManager.getLaunchIntentForPackage(cfg.packageName)
                    if (launchIntent != null) {
                        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { startActivity(launchIntent) }
                        updateState(
                            HotSwapStage.WAITING_FOR_LOBBY,
                            "已启动游戏，进入主界面后点击下方按钮替换"
                        )
                    } else {
                        updateState(
                            HotSwapStage.WAITING_FOR_LOBBY,
                            "未找到游戏启动入口，请手动打开游戏进入主界面后点替换"
                        )
                    }
                } else {
                    updateState(
                        HotSwapStage.WAITING_FOR_LOBBY,
                        "悬浮窗已就绪，进入游戏主界面后点击替换"
                    )
                }

                if (cfg.autoRestoreOnGameExit) {
                    startGameExitWatcher(cfg.packageName)
                }
            } finally {
                isBusy = false
                refreshOverlayContent()
            }
        }
    }

    private fun triggerInject() {
        val packId = currentPackId ?: return
        if (isBusy) return
        actionJob?.cancel()
        actionJob = serviceScope.launch {
            isBusy = true
            try {
                updateState(HotSwapStage.REPLACING, "正在替换「$currentPackName」...")
                val res = app.voicePackRepository.applyPack(packId) { p, msg ->
                    val pct = (p * 100).toInt().coerceIn(0, 100)
                    serviceScope.launch {
                        updateState(HotSwapStage.REPLACING, "$pct% · $msg")
                    }
                }
                isBusy = false
                res.onSuccess { r ->
                    val autoMsg = if (app.configStore.current.autoRestoreOnGameExit) {
                        "已替换 ${r.replacedCount} 个文件（退出游戏将自动还原）"
                    } else {
                        "已替换 ${r.replacedCount} 个文件（下次开游戏前请点还原）"
                    }
                    updateState(HotSwapStage.REPLACED, autoMsg)
                    Toast.makeText(this@HotSwapService, "语音包「${r.packName}」替换成功", Toast.LENGTH_SHORT).show()
                    // Auto-collapse overlay into compact badge after replacement so it doesn't obstruct gameplay
                    delay(1800L)
                    if (stage == HotSwapStage.REPLACED && !isCollapsed) {
                        setOverlayCollapsed(true)
                    }
                }.onFailure { e ->
                    updateState(HotSwapStage.ERROR, "替换失败: ${e.message ?: "未知错误"}")
                    Toast.makeText(this@HotSwapService, "替换失败: ${e.message}", Toast.LENGTH_LONG).show()
                }
            } finally {
                isBusy = false
                refreshOverlayContent()
            }
        }
    }

    private fun triggerRestore(stopAfter: Boolean) {
        if (isBusy) return
        actionJob?.cancel()
        actionJob = serviceScope.launch {
            isBusy = true
            try {
                updateState(HotSwapStage.RESTORING, "正在还原游戏原版语音...")
                val res = app.voicePackRepository.restoreOriginal { p, msg ->
                    val pct = (p * 100).toInt().coerceIn(0, 100)
                    serviceScope.launch {
                        updateState(HotSwapStage.RESTORING, "$pct% · $msg")
                    }
                }
                isBusy = false
                res.onSuccess { r ->
                    Toast.makeText(
                        this@HotSwapService,
                        "已还原原版语音（恢复 ${r.restoredCount} 个文件）",
                        Toast.LENGTH_SHORT
                    ).show()
                    if (stopAfter) {
                        stopSelfSafely()
                    } else {
                        updateState(HotSwapStage.WAITING_FOR_LOBBY, "已还原为原版，随时可再次替换")
                    }
                }.onFailure { e ->
                    updateState(HotSwapStage.ERROR, "还原失败: ${e.message ?: "未知错误"}")
                    Toast.makeText(this@HotSwapService, "还原失败: ${e.message}", Toast.LENGTH_LONG).show()
                }
            } finally {
                isBusy = false
                refreshOverlayContent()
            }
        }
    }

    /**
     * Monitors the target game process via Root/Shizuku.
     * Only triggers auto-restore after seeing the game running at least once and then closed for 6s consecutively.
     */
    private fun startGameExitWatcher(packageName: String) {
        watcherJob?.cancel()
        watcherJob = serviceScope.launch(Dispatchers.IO) {
            var seenRunning = false
            var consecutiveStopped = 0

            while (isActive) {
                delay(3000L)
                val provider = app.storageManager.requireActiveProvider().getOrNull() ?: continue
                val running = provider.isProcessRunning(packageName) ?: continue

                if (running) {
                    seenRunning = true
                    consecutiveStopped = 0
                } else if (seenRunning) {
                    consecutiveStopped++
                    if (consecutiveStopped >= 2) {
                        val needsRestore = stage == HotSwapStage.REPLACED ||
                            app.configStore.current.activePackId != null
                        if (needsRestore) {
                            withContext(Dispatchers.Main) {
                                updateState(HotSwapStage.RESTORING, "检测到游戏已退出，正在自动还原原版...")
                            }
                            val res = app.voicePackRepository.restoreOriginal()
                            withContext(Dispatchers.Main) {
                                val msg = if (res.isSuccess) {
                                    "检测到游戏已退出，已自动还原原版语音，下次启动免重新下载！"
                                } else {
                                    "游戏已退出，但自动还原失败，请手动打开 App 还原"
                                }
                                postCompletionNotification(msg)
                                Toast.makeText(this@HotSwapService, msg, Toast.LENGTH_LONG).show()
                                stopSelfSafely()
                            }
                        } else {
                            withContext(Dispatchers.Main) { stopSelfSafely() }
                        }
                        break
                    }
                }
            }
        }
    }

    private fun updateState(newStage: HotSwapStage, detail: String) {
        stage = newStage
        detailText = detail
        _status.value = HotSwapStatus(
            isRunning = true,
            packId = currentPackId,
            packName = currentPackName,
            stage = newStage,
            detail = detail
        )
        refreshOverlayContent()
        notificationManager.notify(NOTIFICATION_ID, buildNotification())
    }

    // ==================== Floating Tactical Overlay ====================

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private fun makeRoundedBg(fillColor: Int, strokeColor: Int, radiusDp: Int, strokeWidthDp: Int = 1): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(fillColor)
            setStroke(dp(strokeWidthDp), strokeColor)
        }
    }

    private fun showOrUpdateOverlay() {
        if (overlayRoot != null) {
            refreshOverlayContent()
            return
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRoundedBg(
                fillColor = Color.parseColor("#F20A0C0F"),
                strokeColor = Color.parseColor("#FACC15"),
                radiusDp = 4,
                strokeWidthDp = 1
            )
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }

        // Collapsed mini badge (shown when minimized)
        val orb = TextView(this).apply {
            text = "WTM // 待替换"
            setTextColor(Color.parseColor("#FACC15"))
            textSize = 11.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(dp(8), dp(5), dp(8), dp(5))
            isClickable = true
            visibility = View.GONE
            setOnClickListener { setOverlayCollapsed(false) }
        }
        collapsedOrb = orb
        root.addView(orb)

        // Expanded content
        val expanded = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        expandedContent = expanded

        // Top industrial caution accent bar
        val topBar = View(this).apply {
            setBackgroundColor(Color.parseColor("#FACC15"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(3)
            ).apply {
                bottomMargin = dp(6)
            }
        }
        expanded.addView(topBar)

        // Top bar (drag handle): Title + Collapse + Close
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, dp(2))
        }

        val titleTv = TextView(this).apply {
            text = "WTM // 热替换"
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 11.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleView = titleTv
        topRow.addView(titleTv)

        val minBtn = TextView(this).apply {
            text = "收起"
            setTextColor(Color.parseColor("#22D3EE"))
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            isClickable = true
            setPadding(dp(10), dp(4), dp(8), dp(4))
            setOnClickListener { setOverlayCollapsed(true) }
        }
        collapseBtn = minBtn
        topRow.addView(minBtn)

        val closeBtn = TextView(this).apply {
            text = "关闭"
            setTextColor(Color.parseColor("#FF3B5C"))
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            isClickable = true
            setPadding(dp(8), dp(4), dp(4), dp(4))
            setOnClickListener { stopSelfSafely() }
        }
        topRow.addView(closeBtn)
        expanded.addView(topRow)

        val statusTv = TextView(this).apply {
            text = "WAITING // 进入游戏主界面后替换"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 10.5f
            setPadding(0, dp(4), 0, dp(8))
            maxWidth = dp(220)
        }
        statusView = statusTv
        expanded.addView(statusTv)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val pBtn = TextView(this).apply {
            text = "进大厅后点此替换"
            setTextColor(Color.parseColor("#0A0C0F"))
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            isClickable = true
            background = makeRoundedBg(
                fillColor = Color.parseColor("#FACC15"),
                strokeColor = Color.parseColor("#FACC15"),
                radiusDp = 3
            )
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener {
                if (stage == HotSwapStage.REPLACED) {
                    triggerRestore(stopAfter = false)
                } else {
                    triggerInject()
                }
            }
        }
        primaryBtn = pBtn
        btnRow.addView(pBtn)

        val sBtn = TextView(this).apply {
            text = "还原并关闭"
            setTextColor(Color.parseColor("#FECDD3"))
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            isClickable = true
            background = makeRoundedBg(
                fillColor = Color.parseColor("#4C0D1A"),
                strokeColor = Color.parseColor("#FF3B5C"),
                radiusDp = 3
            )
            setPadding(dp(10), dp(8), dp(10), dp(8))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.marginStart = dp(6)
            layoutParams = lp
            visibility = View.GONE
            setOnClickListener { triggerRestore(stopAfter = true) }
        }
        secondaryBtn = sBtn
        btnRow.addView(sBtn)

        expanded.addView(btnRow)
        root.addView(expanded)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(14)
            y = dp(72)
        }

        // Attach drag handler only to header title, status text, and collapsed badge so buttons always receive taps cleanly
        val touchSlopPx = dp(8)
        val dragListener = object : View.OnTouchListener {
            private var initialX = 0
            private var initialY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f
            private var moved = false

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        moved = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - initialTouchX).toInt()
                        val dy = (event.rawY - initialTouchY).toInt()
                        if (abs(dx) > touchSlopPx || abs(dy) > touchSlopPx) {
                            moved = true
                            params.x = initialX + dx
                            params.y = initialY + dy
                            runCatching { windowManager.updateViewLayout(root, params) }
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) v.performClick()
                        return true
                    }
                }
                return false
            }
        }
        titleTv.setOnTouchListener(dragListener)
        statusTv.setOnTouchListener(dragListener)
        orb.setOnTouchListener(dragListener)

        overlayRoot = root
        overlayParams = params
        runCatching { windowManager.addView(root, params) }
        refreshOverlayContent()
    }

    private fun setOverlayCollapsed(collapsed: Boolean) {
        isCollapsed = collapsed
        expandedContent?.visibility = if (collapsed) View.GONE else View.VISIBLE
        collapsedOrb?.visibility = if (collapsed) View.VISIBLE else View.GONE
        refreshOverlayContent()
    }

    private fun refreshOverlayContent() {
        val root = overlayRoot ?: return
        val accentColor = when (stage) {
            HotSwapStage.REPLACED -> Color.parseColor("#34D399")
            HotSwapStage.ERROR -> Color.parseColor("#FF3B5C")
            else -> Color.parseColor("#FACC15")
        }
        root.background = makeRoundedBg(
            fillColor = Color.parseColor("#F20A0C0F"),
            strokeColor = accentColor,
            radiusDp = 4,
            strokeWidthDp = 1
        )

        titleView?.text = "WTM // $currentPackName"
        statusView?.text = detailText.ifBlank { stage.label }

        collapsedOrb?.apply {
            text = when (stage) {
                HotSwapStage.REPLACED -> "WTM // 已替换"
                HotSwapStage.REPLACING -> "WTM // 替换中"
                HotSwapStage.RESTORING -> "WTM // 还原中"
                else -> "WTM // 待替换"
            }
            setTextColor(accentColor)
        }

        primaryBtn?.apply {
            isEnabled = !isBusy
            alpha = if (isBusy) 0.55f else 1f
            when (stage) {
                HotSwapStage.REPLACED -> {
                    text = "还原原版"
                    setTextColor(Color.parseColor("#F8FAFC"))
                    background = makeRoundedBg(
                        fillColor = Color.parseColor("#064E3B"),
                        strokeColor = Color.parseColor("#34D399"),
                        radiusDp = 3
                    )
                }
                HotSwapStage.REPLACING -> {
                    text = "替换中..."
                    setTextColor(Color.parseColor("#0A0C0F"))
                    background = makeRoundedBg(
                        fillColor = Color.parseColor("#FACC15"),
                        strokeColor = Color.parseColor("#FACC15"),
                        radiusDp = 3
                    )
                }
                HotSwapStage.RESTORING -> {
                    text = "还原中..."
                    setTextColor(Color.parseColor("#F8FAFC"))
                    background = makeRoundedBg(
                        fillColor = Color.parseColor("#1E293B"),
                        strokeColor = Color.parseColor("#64748B"),
                        radiusDp = 3
                    )
                }
                else -> {
                    text = "进大厅后点此替换"
                    setTextColor(Color.parseColor("#0A0C0F"))
                    background = makeRoundedBg(
                        fillColor = Color.parseColor("#FACC15"),
                        strokeColor = Color.parseColor("#FACC15"),
                        radiusDp = 3
                    )
                }
            }
        }

        secondaryBtn?.visibility = if (stage == HotSwapStage.REPLACED) View.VISIBLE else View.GONE
    }

    private fun removeOverlay() {
        overlayRoot?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        overlayRoot = null
        overlayParams = null
    }

    // ==================== Notification ====================

    private fun ensureNotificationChannel() {
        val ch = NotificationChannel(
            CHANNEL_ID,
            "游戏大厅语音热替换控制",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "进入战争雷霆手游主界面后快捷替换语音包，退出游戏自动还原原版"
        }
        notificationManager.createNotificationChannel(ch)
    }

    private fun serviceActionPendingIntent(action: String, reqCode: Int): PendingIntent {
        val i = Intent(this, HotSwapService::class.java).apply { this.action = action }
        return PendingIntent.getService(
            this,
            reqCode,
            i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle("WTMVoiceTool // $currentPackName")
            .setContentText(detailText.ifBlank { stage.label })
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)

        if (stage == HotSwapStage.REPLACED) {
            builder.addAction(0, "还原原版", serviceActionPendingIntent(ACTION_RESTORE_NOW, 202))
            builder.addAction(0, "还原并关闭", serviceActionPendingIntent(ACTION_RESTORE_AND_STOP, 203))
        } else {
            builder.addAction(0, "立即替换语音", serviceActionPendingIntent(ACTION_INJECT_NOW, 201))
            builder.addAction(0, "关闭助手", serviceActionPendingIntent(ACTION_STOP_SESSION, 204))
        }
        return builder.build()
    }

    private fun postCompletionNotification(message: String) {
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle("WTMVoiceTool")
            .setContentText(message)
            .setAutoCancel(true)
            .build()
        notificationManager.notify(NOTIFICATION_DONE_ID, notif)
    }

    private fun stopSelfSafely() {
        watcherJob?.cancel()
        actionJob?.cancel()
        removeOverlay()
        _status.value = HotSwapStatus(isRunning = false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        removeOverlay()
        _status.value = HotSwapStatus(isRunning = false)
        serviceScope.cancel()
    }

    companion object {
        private const val CHANNEL_ID = "wtm_hot_swap_channel"
        private const val NOTIFICATION_ID = 7001
        private const val NOTIFICATION_DONE_ID = 7002

        const val ACTION_START_SESSION = "com.wtmt.voicechanger.action.START_HOT_SWAP"
        const val ACTION_INJECT_NOW = "com.wtmt.voicechanger.action.INJECT_NOW"
        const val ACTION_RESTORE_NOW = "com.wtmt.voicechanger.action.RESTORE_NOW"
        const val ACTION_RESTORE_AND_STOP = "com.wtmt.voicechanger.action.RESTORE_AND_STOP"
        const val ACTION_STOP_SESSION = "com.wtmt.voicechanger.action.STOP_HOT_SWAP"

        const val EXTRA_PACK_ID = "extra_pack_id"
        const val EXTRA_PACK_NAME = "extra_pack_name"
        const val EXTRA_LAUNCH_GAME = "extra_launch_game"

        private val _status = MutableStateFlow(HotSwapStatus())
        val status: StateFlow<HotSwapStatus> = _status.asStateFlow()

        fun startHotSwap(context: Context, packId: String, packName: String, launchGame: Boolean) {
            val intent = Intent(context, HotSwapService::class.java).apply {
                action = ACTION_START_SESSION
                putExtra(EXTRA_PACK_ID, packId)
                putExtra(EXTRA_PACK_NAME, packName)
                putExtra(EXTRA_LAUNCH_GAME, launchGame)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopHotSwap(context: Context) {
            val intent = Intent(context, HotSwapService::class.java).apply {
                action = ACTION_STOP_SESSION
            }
            context.startService(intent)
        }
    }
}
