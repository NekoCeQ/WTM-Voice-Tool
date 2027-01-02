package com.wtmt.voicechanger.service

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.wtmt.voicechanger.MainActivity
import com.wtmt.voicechanger.R
import com.wtmt.voicechanger.WtmVoiceApp
import com.wtmt.voicechanger.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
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
    WAITING_FOR_LOBBY("等待进入游戏主界面，进入后点击悬浮按钮替换"),
    REPLACING("正在替换语音包..."),
    REPLACED("语音包已替换，退出游戏后将自动还原原版"),
    RESTORING("正在还原原版语音..."),
    ERROR("替换失败，点击按钮重试")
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
    private var currentPackIds: List<String> = emptyList()
    private var currentPackName: String = ""
    private var stage: HotSwapStage = HotSwapStage.IDLE
    private var detailText: String = ""
    private var pillLabelText: String = "替换语音"
    private var isBusy: Boolean = false
    private var currentProgressPct: Int = -1
    private var lastNotifyMs: Long = 0L
    private var lastNotifiedStage: HotSwapStage = HotSwapStage.IDLE

    private var watcherJob: Job? = null
    private var actionJob: Job? = null
    private var snapAnimator: ValueAnimator? = null

    // Edge-snap single-button obsidian pill views
    private var pillContainer: LinearLayout? = null
    private var pillParams: WindowManager.LayoutParams? = null
    private var statusDotView: View? = null
    private var pillTextView: TextView? = null
    private var errorCloseView: TextView? = null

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
                val extraIds = intent?.getStringArrayListExtra(EXTRA_PACK_IDS)?.filter { it.isNotBlank() }.orEmpty()
                val singleId = intent?.getStringExtra(EXTRA_PACK_ID)?.takeIf { it.isNotBlank() }
                val resolvedIds = if (extraIds.isNotEmpty()) extraIds else listOfNotNull(singleId)
                val packName = intent?.getStringExtra(EXTRA_PACK_NAME).orEmpty()
                val shouldLaunchGame = intent?.getBooleanExtra(EXTRA_LAUNCH_GAME, true) ?: true
                if (resolvedIds.isEmpty()) {
                    // Always satisfy startForeground contract on Android 8+ before stopping
                    promoteToForeground()
                    stopSelfSafely()
                    return START_NOT_STICKY
                }
                currentPackIds = resolvedIds
                currentPackId = resolvedIds.first()
                currentPackName = packName.ifBlank { "语音包" }
                promoteToForeground()
                startHotSwapSession(shouldLaunchGame)
            }

            ACTION_INJECT_NOW -> {
                promoteToForeground()
                if (currentPackIds.isEmpty() && currentPackId.isNullOrBlank()) {
                    // Service was killed and recreated by notification tap; try recovering from active selection
                    val cfg = app.configStore.current
                    val fallbackIds = listOfNotNull(cfg.selectedPackId, cfg.selectedCannonPackId)
                        .filter { it.isNotBlank() }
                        .distinct()
                    if (fallbackIds.isNotEmpty()) {
                        currentPackIds = fallbackIds
                        currentPackId = fallbackIds.first()
                        currentPackName = "已选语音包"
                    } else {
                        Toast.makeText(this, "热替换会话已过期，请打开 App 重新启动", Toast.LENGTH_SHORT).show()
                        stopSelfSafely()
                        return START_NOT_STICKY
                    }
                }
                triggerReplace()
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
                promoteToForeground()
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
        val job = serviceScope.launch(start = CoroutineStart.LAZY) {
            val self = coroutineContext[Job]
            isBusy = true
            AppLogger.i("HotSwap", "startSession: pack=$currentPackName, launchGame=$shouldLaunchGame")
            try {
                val cfg = app.configStore.current
                if (cfg.enableFloatingOverlay && Settings.canDrawOverlays(this@HotSwapService)) {
                    showOrUpdatePill()
                }

                // Step 1: Ensure game launches with original files so startup integrity check passes
                if (shouldLaunchGame && cfg.autoRestoreBeforeLaunch) {
                    pillLabelText = "准备原版..."
                    updateState(HotSwapStage.PREPARING_LAUNCH, "确保原版语音就绪以通过开屏校验...")
                    val restoreRes = app.voicePackRepository.ensureOriginalBeforeLaunch { _, msg ->
                        launch {
                            if (!isActive || !isBusy || stage != HotSwapStage.PREPARING_LAUNCH) return@launch
                            updateState(HotSwapStage.PREPARING_LAUNCH, msg)
                        }
                    }
                    if (restoreRes.isFailure) {
                        val err = restoreRes.exceptionOrNull()?.message ?: "未知错误"
                        AppLogger.e("HotSwap", "pre-launch restore failed: $err", restoreRes.exceptionOrNull())
                        isBusy = false
                        pillLabelText = "准备失败 · 重试"
                        updateState(HotSwapStage.ERROR, "启动前还原失败: $err")
                        return@launch
                    }
                }

                // Step 2: Launch War Thunder Mobile if requested
                isBusy = false
                pillLabelText = "替换语音"
                if (shouldLaunchGame) {
                    val launchIntent = packageManager.getLaunchIntentForPackage(cfg.packageName)
                    if (launchIntent != null) {
                        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { startActivity(launchIntent) }
                        updateState(
                            HotSwapStage.WAITING_FOR_LOBBY,
                            "已启动 War Thunder Mobile，进入主大厅后点击边缘按钮替换"
                        )
                        if (cfg.enableFloatingOverlay && Settings.canDrawOverlays(this@HotSwapService)) {
                            Toast.makeText(
                                this@HotSwapService,
                                "请等进入游戏主大厅后，再点击边缘「替换语音」按钮（可拖动 / 长按隐藏）",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            Toast.makeText(
                                this@HotSwapService,
                                "请等进入游戏主大厅后，下拉通知栏点击「立即替换语音」",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    } else {
                        updateState(
                            HotSwapStage.WAITING_FOR_LOBBY,
                            "未找到游戏启动入口（包名 ${cfg.packageName}），请手动打开游戏进入主界面后点替换，或检查设置中的游戏包名"
                        )
                    }
                } else {
                    updateState(
                        HotSwapStage.WAITING_FOR_LOBBY,
                        "悬浮按钮已就绪，进入游戏主界面后点击替换"
                    )
                }

                if (cfg.autoRestoreOnGameExit) {
                    startGameExitWatcher(cfg.packageName)
                }
            } finally {
                if (actionJob === self) {
                    isBusy = false
                    refreshPillVisual()
                }
            }
        }
        actionJob = job
        job.start()
    }

    private fun triggerReplace() {
        val packIds = currentPackIds.ifEmpty { listOfNotNull(currentPackId) }
        if (packIds.isEmpty() || isBusy) return
        actionJob?.cancel()
        val job = serviceScope.launch(start = CoroutineStart.LAZY) {
            val self = coroutineContext[Job]
            isBusy = true
            AppLogger.i("HotSwap", "triggerReplace: pack=$currentPackName, count=${packIds.size}")
            try {
                pillLabelText = "替换中..."
                currentProgressPct = 0
                updateState(HotSwapStage.REPLACING, "正在替换「$currentPackName」...")
                val res = app.voicePackRepository.applyPacks(packIds) { p, msg ->
                    val pct = (p * 100).toInt().coerceIn(0, 100)
                    launch {
                        if (!isActive || !isBusy || stage != HotSwapStage.REPLACING) return@launch
                        pillLabelText = "替换中 $pct%"
                        currentProgressPct = pct
                        updateState(HotSwapStage.REPLACING, "$pct% · $msg", throttleNotify = true)
                    }
                }
                isBusy = false
                currentProgressPct = -1
                res.onSuccess { r ->
                    AppLogger.i("HotSwap", "replace ok: pack=$currentPackName, replaced=${r.replacedCount}, backedUp=${r.backedUpCount}")
                    val autoWatch = app.configStore.current.autoRestoreOnGameExit
                    pillLabelText = "替换成功"
                    val autoMsg = if (autoWatch) {
                        "已替换 ${r.replacedCount} 个文件，悬浮窗 2 秒后自动隐藏，退出游戏将自动还原"
                    } else {
                        "已替换 ${r.replacedCount} 个文件，悬浮窗 2 秒后自动关闭"
                    }
                    updateState(HotSwapStage.REPLACED, autoMsg)

                    // Wait 2 seconds showing success inside the pill, then auto-dismiss overlay
                    delay(2000L)
                    removeOverlay()
                    if (!autoWatch) {
                        stopSelfSafely()
                    }
                }.onFailure { e ->
                    AppLogger.e("HotSwap", "replace failed: pack=$currentPackName", e)
                    pillLabelText = "替换失败 · 重试"
                    val errMsg = e.message ?: "未知错误"
                    updateState(HotSwapStage.ERROR, "替换失败: $errMsg")
                    Toast.makeText(this@HotSwapService, "替换失败: $errMsg", Toast.LENGTH_LONG).show()
                }
            } finally {
                if (actionJob === self) {
                    isBusy = false
                    refreshPillVisual()
                }
            }
        }
        actionJob = job
        job.start()
    }

    private fun triggerRestore(stopAfter: Boolean) {
        if (isBusy) return
        actionJob?.cancel()
        val job = serviceScope.launch(start = CoroutineStart.LAZY) {
            val self = coroutineContext[Job]
            isBusy = true
            AppLogger.i("HotSwap", "triggerRestore: stopAfter=$stopAfter")
            try {
                pillLabelText = "还原中..."
                currentProgressPct = 0
                updateState(HotSwapStage.RESTORING, "正在还原游戏原版语音...")
                val res = app.voicePackRepository.restoreOriginal { p, msg ->
                    val pct = (p * 100).toInt().coerceIn(0, 100)
                    launch {
                        if (!isActive || !isBusy || stage != HotSwapStage.RESTORING) return@launch
                        pillLabelText = "还原中 $pct%"
                        currentProgressPct = pct
                        updateState(HotSwapStage.RESTORING, "$pct% · $msg", throttleNotify = true)
                    }
                }
                isBusy = false
                currentProgressPct = -1
                res.onSuccess { r ->
                    Toast.makeText(
                        this@HotSwapService,
                        "已还原原版语音（恢复 ${r.restoredCount} 个文件）",
                        Toast.LENGTH_SHORT
                    ).show()
                    if (stopAfter) {
                        stopSelfSafely()
                    } else {
                        pillLabelText = "替换语音"
                        updateState(HotSwapStage.WAITING_FOR_LOBBY, "已还原为原版，进入大厅后可再次点击替换")
                    }
                }.onFailure { e ->
                    pillLabelText = "还原失败 · 重试"
                    updateState(HotSwapStage.ERROR, "还原失败: ${e.message ?: "未知错误"}")
                    Toast.makeText(this@HotSwapService, "还原失败: ${e.message}", Toast.LENGTH_LONG).show()
                }
            } finally {
                if (actionJob === self) {
                    isBusy = false
                    refreshPillVisual()
                }
            }
        }
        actionJob = job
        job.start()
    }

    /**
     * Monitors the target game process via Root/Shizuku.
     * Triggers auto-restore after seeing the game running at least once and then closed for 6s consecutively.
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
                            app.configStore.current.hasActiveReplacement ||
                            app.voicePackRepository.hasPendingInstalledFiles()
                        if (needsRestore) {
                            AppLogger.i("HotSwap", "game exit detected ($packageName), triggering auto-restore")
                            val prevAction = withContext(Dispatchers.Main) {
                                val j = actionJob
                                actionJob = null
                                j
                            }
                            prevAction?.cancelAndJoin()
                            withContext(Dispatchers.Main) {
                                isBusy = true
                                currentProgressPct = 0
                                updateState(HotSwapStage.RESTORING, "检测到游戏已退出，正在自动还原原版...")
                            }
                            val res = app.voicePackRepository.restoreOriginal()
                            if (res.isSuccess) {
                                val r = res.getOrNull()
                                AppLogger.i("HotSwap", "auto-restore ok: restored=${r?.restoredCount}, deletedAdded=${r?.deletedAddedCount}")
                            } else {
                                AppLogger.e("HotSwap", "auto-restore failed", res.exceptionOrNull())
                            }
                            withContext(Dispatchers.Main) {
                                isBusy = false
                                currentProgressPct = -1
                                val msg = if (res.isSuccess) {
                                    "检测到游戏已退出，已自动还原原版语音"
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

    private fun updateState(newStage: HotSwapStage, detail: String, throttleNotify: Boolean = false) {
        stage = newStage
        detailText = detail
        _status.value = HotSwapStatus(
            isRunning = true,
            packId = currentPackId,
            packName = currentPackName,
            stage = newStage,
            detail = detail
        )
        refreshPillVisual()
        val now = SystemClock.elapsedRealtime()
        val stageChanged = newStage != lastNotifiedStage
        if (!throttleNotify || stageChanged || now - lastNotifyMs >= 350L) {
            lastNotifyMs = now
            lastNotifiedStage = newStage
            notificationManager.notify(NOTIFICATION_ID, buildNotification())
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val container = pillContainer ?: return
        val params = pillParams ?: return
        val bounds = getSafeScreenBounds()
        val viewW = container.width.coerceAtLeast(dp(96))
        val viewH = container.height.coerceAtLeast(dp(44))
        val minX = bounds.left + dp(10)
        val maxX = (bounds.right - viewW - dp(10)).coerceAtLeast(minX)
        val minY = bounds.top + dp(12)
        val maxY = (bounds.bottom - viewH - dp(16)).coerceAtLeast(minY)
        params.x = params.x.coerceIn(minX, maxX)
        params.y = params.y.coerceIn(minY, maxY)
        runCatching { windowManager.updateViewLayout(container, params) }
        snapPillToNearestEdge(container, params)
    }

    private fun getSafeScreenBounds(): Rect {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val b = metrics.bounds
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.displayCutout() or WindowInsets.Type.systemBars()
            )
            Rect(
                b.left + insets.left,
                b.top + insets.top,
                b.right - insets.right,
                b.bottom - insets.bottom
            )
        } else {
            val dm = resources.displayMetrics
            Rect(0, dp(24), dm.widthPixels, dm.heightPixels - dp(24))
        }
    }

    // ==================== Edge-Snap Single-Button Obsidian Pill ====================

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private fun makePillDrawable(fillColor: Int, strokeColor: Int): GradientDrawable {
        val topHighlight = blendLight(fillColor, 0.14f)
        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(topHighlight, fillColor)
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(999).toFloat()
            setStroke(dp(1), strokeColor)
        }
    }

    private fun blendLight(color: Int, factor: Float): Int {
        val a = Color.alpha(color)
        val r = (Color.red(color) + (255 - Color.red(color)) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) + (255 - Color.green(color)) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) + (255 - Color.blue(color)) * factor).toInt().coerceIn(0, 255)
        return Color.argb(a, r, g, b)
    }

    private fun makeCircleDrawable(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
    }

    private fun showOrUpdatePill() {
        if (pillContainer != null) {
            refreshPillVisual()
            return
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = makePillDrawable(
                fillColor = Color.parseColor("#EB11131A"),
                strokeColor = Color.parseColor("#88FACC15")
            )
            setPadding(dp(14), dp(9), dp(14), dp(9))
            elevation = dp(6).toFloat()
            isClickable = true
        }

        val dot = View(this).apply {
            background = makeCircleDrawable(Color.parseColor("#FACC15"))
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                marginEnd = dp(8)
            }
        }
        statusDotView = dot
        container.addView(dot)

        val labelTv = TextView(this).apply {
            text = pillLabelText
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
        }
        pillTextView = labelTv
        container.addView(labelTv)

        val closeTv = TextView(this).apply {
            text = "关闭"
            setTextColor(Color.parseColor("#FCA5A5"))
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            isClickable = true
            setPadding(dp(12), dp(6), dp(6), dp(6))
            visibility = View.GONE
            setOnClickListener { stopSelfSafely() }
        }
        errorCloseView = closeTv
        container.addView(closeTv)

        val safeBounds = getSafeScreenBounds()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = safeBounds.left + dp(10)
            y = (safeBounds.top + dp(86)).coerceAtMost((safeBounds.bottom - dp(60)).coerceAtLeast(safeBounds.top + dp(12)))
        }

        val touchSlopPx = dp(8)
        var longPressTriggered = false
        val longPressRunnable = Runnable {
            if (!isBusy) {
                longPressTriggered = true
                container.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                val autoWatch = app.configStore.current.autoRestoreOnGameExit
                val hideMsg = if (autoWatch) {
                    "已隐藏悬浮按钮，可随时在通知栏操作"
                } else {
                    "已隐藏悬浮按钮并关闭热替换服务"
                }
                Toast.makeText(this@HotSwapService, hideMsg, Toast.LENGTH_SHORT).show()
                removeOverlay()
                // D2: When auto-restore on game exit is disabled, keep stopping the service on long-press hide
                if (!autoWatch) {
                    stopSelfSafely()
                }
            }
        }

        container.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
                    longPressTriggered = false
                    v.tag = FloatArray(4).apply {
                        this[0] = params.x.toFloat()
                        this[1] = params.y.toFloat()
                        this[2] = event.rawX
                        this[3] = event.rawY
                    }
                    v.postDelayed(longPressRunnable, 750L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val start = v.tag as? FloatArray ?: return@setOnTouchListener true
                    val dx = (event.rawX - start[2]).toInt()
                    val dy = (event.rawY - start[3]).toInt()
                    if (abs(dx) > touchSlopPx || abs(dy) > touchSlopPx) {
                        v.removeCallbacks(longPressRunnable)
                        val bounds = getSafeScreenBounds()
                        val minX = bounds.left
                        val maxX = (bounds.right - container.width.coerceAtLeast(dp(96))).coerceAtLeast(minX)
                        val minY = bounds.top + dp(8)
                        val maxY = (bounds.bottom - container.height.coerceAtLeast(dp(44)) - dp(8)).coerceAtLeast(minY)
                        params.x = (start[0].toInt() + dx).coerceIn(minX, maxX)
                        params.y = (start[1].toInt() + dy).coerceIn(minY, maxY)
                        runCatching { windowManager.updateViewLayout(container, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.removeCallbacks(longPressRunnable)
                    val start = v.tag as? FloatArray
                    val moved = if (start != null) {
                        abs(event.rawX - start[2]) > touchSlopPx || abs(event.rawY - start[3]) > touchSlopPx
                    } else false

                    if (moved) {
                        snapPillToNearestEdge(container, params)
                    } else if (!longPressTriggered && event.action == MotionEvent.ACTION_UP) {
                        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        v.performClick()
                        if (!isBusy && stage != HotSwapStage.REPLACED) {
                            triggerReplace()
                        }
                    }
                    true
                }
                else -> false
            }
        }

        pillContainer = container
        pillParams = params
        runCatching { windowManager.addView(container, params) }
        refreshPillVisual()
    }

    private fun snapPillToNearestEdge(view: View, params: WindowManager.LayoutParams) {
        val bounds = getSafeScreenBounds()
        val margin = dp(10)
        val viewWidth = view.width.coerceAtLeast(dp(96))
        val center = params.x + viewWidth / 2
        val midX = (bounds.left + bounds.right) / 2
        val targetX = if (center < midX) {
            bounds.left + margin
        } else {
            (bounds.right - viewWidth - margin).coerceAtLeast(bounds.left + margin)
        }

        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 200L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                runCatching { windowManager.updateViewLayout(view, params) }
            }
            start()
        }
    }

    private fun refreshPillVisual() {
        val container = pillContainer ?: return
        val (fillColor, strokeColor, dotColor, textColor) = when (stage) {
            HotSwapStage.REPLACED -> QuadColor(
                fill = Color.parseColor("#F0083324"),
                stroke = Color.parseColor("#34D399"),
                dot = Color.parseColor("#34D399"),
                text = Color.parseColor("#D1FAE5")
            )
            HotSwapStage.ERROR -> QuadColor(
                fill = Color.parseColor("#F23F0B16"),
                stroke = Color.parseColor("#FF4D6A"),
                dot = Color.parseColor("#FF4D6A"),
                text = Color.parseColor("#FFE4E6")
            )
            HotSwapStage.REPLACING, HotSwapStage.PREPARING_LAUNCH, HotSwapStage.RESTORING -> QuadColor(
                fill = Color.parseColor("#EB171923"),
                stroke = Color.parseColor("#FACC15"),
                dot = Color.parseColor("#FACC15"),
                text = Color.parseColor("#FEF08A")
            )
            else -> QuadColor(
                fill = Color.parseColor("#EB11131A"),
                stroke = Color.parseColor("#99FACC15"),
                dot = Color.parseColor("#FACC15"),
                text = Color.parseColor("#F8FAFC")
            )
        }

        container.background = makePillDrawable(fillColor, strokeColor)
        container.alpha = if (isBusy) 0.9f else 1f
        statusDotView?.background = makeCircleDrawable(dotColor)
        pillTextView?.apply {
            text = pillLabelText
            setTextColor(textColor)
        }
        errorCloseView?.visibility = if (stage == HotSwapStage.ERROR) View.VISIBLE else View.GONE
    }

    private data class QuadColor(val fill: Int, val stroke: Int, val dot: Int, val text: Int)

    private fun removeOverlay() {
        snapAnimator?.cancel()
        snapAnimator = null
        pillContainer?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        pillContainer = null
        pillParams = null
    }

    // ==================== Notification ====================

    private fun ensureNotificationChannel() {
        val ch = NotificationChannel(
            CHANNEL_ID,
            "游戏大厅语音热替换控制",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "进入 War Thunder Mobile 主界面后快捷替换语音包，退出游戏自动还原原版"
        }
        notificationManager.createNotificationChannel(ch)
    }

    private fun serviceActionPendingIntent(action: String, reqCode: Int): PendingIntent {
        val i = Intent(this, HotSwapService::class.java).apply { this.action = action }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(this, reqCode, i, flags)
        } else {
            PendingIntent.getService(this, reqCode, i, flags)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bodyText = detailText.ifBlank { stage.label }
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("WTMVoiceTool · $currentPackName")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)

        if ((stage == HotSwapStage.REPLACING || stage == HotSwapStage.RESTORING) && currentProgressPct in 0..100) {
            builder.setProgress(100, currentProgressPct, false)
        }

        when (stage) {
            HotSwapStage.REPLACED -> {
                builder.addAction(0, "还原原版", serviceActionPendingIntent(ACTION_RESTORE_NOW, 202))
                builder.addAction(0, "还原并关闭", serviceActionPendingIntent(ACTION_RESTORE_AND_STOP, 203))
            }
            HotSwapStage.REPLACING, HotSwapStage.RESTORING, HotSwapStage.PREPARING_LAUNCH -> {
                builder.addAction(0, "关闭助手", serviceActionPendingIntent(ACTION_STOP_SESSION, 204))
            }
            else -> {
                builder.addAction(0, "立即替换语音", serviceActionPendingIntent(ACTION_INJECT_NOW, 201))
                builder.addAction(0, "关闭助手", serviceActionPendingIntent(ACTION_STOP_SESSION, 204))
            }
        }
        return builder.build()
    }

    private fun postCompletionNotification(message: String) {
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("WTMVoiceTool")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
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
        const val EXTRA_PACK_IDS = "extra_pack_ids"
        const val EXTRA_PACK_NAME = "extra_pack_name"
        const val EXTRA_LAUNCH_GAME = "extra_launch_game"

        private val _status = MutableStateFlow(HotSwapStatus())
        val status: StateFlow<HotSwapStatus> = _status.asStateFlow()

        fun startHotSwap(context: Context, packId: String, packName: String, launchGame: Boolean) {
            startHotSwap(context, listOf(packId), packName, launchGame)
        }

        fun startHotSwap(context: Context, packIds: List<String>, packName: String, launchGame: Boolean) {
            val cleanIds = packIds.filter { it.isNotBlank() }.distinct()
            if (cleanIds.isEmpty()) return
            val intent = Intent(context, HotSwapService::class.java).apply {
                action = ACTION_START_SESSION
                putExtra(EXTRA_PACK_ID, cleanIds.first())
                putStringArrayListExtra(EXTRA_PACK_IDS, ArrayList(cleanIds))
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

        fun triggerReplaceNow(context: Context) {
            val intent = Intent(context, HotSwapService::class.java).apply {
                action = ACTION_INJECT_NOW
            }
            context.startService(intent)
        }

        fun triggerRestoreNow(context: Context) {
            val intent = Intent(context, HotSwapService::class.java).apply {
                action = ACTION_RESTORE_NOW
            }
            context.startService(intent)
        }

        fun triggerRestoreAndStop(context: Context) {
            val intent = Intent(context, HotSwapService::class.java).apply {
                action = ACTION_RESTORE_AND_STOP
            }
            context.startService(intent)
        }
    }
}
