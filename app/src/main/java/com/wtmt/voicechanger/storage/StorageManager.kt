package com.wtmt.voicechanger.storage

import android.content.Context
import android.os.Build
import com.wtmt.voicechanger.data.ConfigStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class StorageOverview(
    val selectedMode: AccessMode,
    val activeProviderMode: AccessMode?,
    val statuses: Map<AccessMode, ProviderStatus>,
    val targetDir: String,
    val targetDirExists: Boolean
) {
    val isReady: Boolean get() = activeProviderMode != null
    val selectedStatus: ProviderStatus? get() = statuses[selectedMode]
    val activeStatus: ProviderStatus? get() = activeProviderMode?.let { statuses[it] }
}

class StorageManager(
    context: Context,
    private val configStore: ConfigStore
) {
    val rootProvider = RootStorageProvider(expectedPackageNameProvider = { configStore.current.packageName })
    val shizukuProvider = ShizukuStorageProvider(context, expectedPackageNameProvider = { configStore.current.packageName })
    val adbProvider = AdbStorageProvider(context, configStore)

    private val providers = mapOf(
        AccessMode.ROOT to rootProvider,
        AccessMode.SHIZUKU to shizukuProvider,
        AccessMode.WIRELESS_ADB to adbProvider
    )

    private val refreshMutex = Mutex()

    private fun resolveExplicitMode(raw: AccessMode): AccessMode {
        val isWirelessAdbSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        if (raw == AccessMode.WIRELESS_ADB && !isWirelessAdbSupported) {
            configStore.update { it.copy(preferredAccessMode = AccessMode.SHIZUKU) }
            return AccessMode.SHIZUKU
        }
        if (raw != AccessMode.AUTO && raw in providers) return raw
        // One-time migration for legacy configs that stored AUTO
        val migrated = if (configStore.current.adbPairedOnce && isWirelessAdbSupported) {
            AccessMode.WIRELESS_ADB
        } else {
            AccessMode.SHIZUKU
        }
        configStore.update { it.copy(preferredAccessMode = migrated) }
        return migrated
    }

    private val _overview = MutableStateFlow(
        StorageOverview(
            selectedMode = resolveExplicitMode(configStore.current.preferredAccessMode),
            activeProviderMode = null,
            statuses = emptyMap(),
            targetDir = configStore.current.resolvedSoundDir,
            targetDirExists = false
        )
    )
    val overview: StateFlow<StorageOverview> = _overview.asStateFlow()

    private val _shizukuSnapshot = MutableStateFlow(shizukuProvider.captureSnapshot())
    val shizukuSnapshot: StateFlow<ShizukuSnapshot> = _shizukuSnapshot.asStateFlow()

    fun refreshShizukuSnapshot(): ShizukuSnapshot {
        return shizukuProvider.captureSnapshot().also { _shizukuSnapshot.value = it }
    }

    suspend fun refreshStatuses(): StorageOverview = refreshMutex.withLock {
        val cfg = configStore.current
        val selectedMode = resolveExplicitMode(cfg.preferredAccessMode)
        val targetDir = cfg.resolvedSoundDir
        val statuses = linkedMapOf<AccessMode, ProviderStatus>()
        refreshShizukuSnapshot()

        // Always perform full availability check on the user's selected mode.
        // For unselected Shizuku, do a lightweight non-blocking check so it never stalls other modes.
        for (m in AccessMode.selectableModes) {
            statuses[m] = if (m == AccessMode.SHIZUKU && selectedMode != AccessMode.SHIZUKU) {
                shizukuProvider.checkLightweightStatus()
            } else {
                providers.getValue(m).checkAvailability(targetDir)
            }
        }

        // Strict explicit mode: never silently fall back to another engine when selected mode is unavailable
        val activeMode: AccessMode? = selectedMode.takeIf { statuses[it]?.isReady == true }

        val dirExists = activeMode?.let { mode ->
            providers[mode]?.exists(targetDir) == true
        } ?: false

        val result = StorageOverview(
            selectedMode = selectedMode,
            activeProviderMode = activeMode,
            statuses = statuses,
            targetDir = targetDir,
            targetDirExists = dirExists
        )
        // Guard against mode switch racing while we probed; only commit if user still wants selectedMode
        if (resolveExplicitMode(configStore.current.preferredAccessMode) == selectedMode) {
            _overview.value = result
        }
        return@withLock _overview.value
    }

    suspend fun requireActiveProvider(): Result<StorageProvider> {
        val current = _overview.value
        val overview = if (current.activeProviderMode != null) current else refreshStatuses()
        val activeMode = overview.activeProviderMode
        val provider = activeMode?.let { providers[it] }
        return if (provider != null) {
            Result.success(provider)
        } else {
            val modeName = overview.selectedMode.shortLabel
            val reason = overview.selectedStatus?.message ?: "权限不可用"
            Result.failure(
                IllegalStateException("当前所选权限「$modeName」不可用：$reason")
            )
        }
    }

    suspend fun verifySelectedProviderOnResume(): StorageOverview = refreshMutex.withLock {
        refreshShizukuSnapshot()
        val cfg = configStore.current
        val selectedMode = resolveExplicitMode(cfg.preferredAccessMode)
        val targetDir = cfg.resolvedSoundDir
        val provider = providers.getValue(selectedMode)
        val checkedStatus = runCatching {
            kotlinx.coroutines.withTimeout(6_000L) {
                provider.checkAvailability(targetDir)
            }
        }.getOrElse { err ->
            if (err is kotlinx.coroutines.CancellationException && err !is kotlinx.coroutines.TimeoutCancellationException) throw err
            ProviderStatus(
                mode = selectedMode,
                state = ProviderState.UNAVAILABLE,
                message = "${selectedMode.shortLabel} 检测超时或服务已停止，请重新启动后重试"
            )
        }
        val updatedStatuses = _overview.value.statuses.toMutableMap()
        updatedStatuses[selectedMode] = checkedStatus
        if (selectedMode != AccessMode.SHIZUKU) {
            updatedStatuses[AccessMode.SHIZUKU] = shizukuProvider.checkLightweightStatus()
        }
        val activeMode: AccessMode? = selectedMode.takeIf { checkedStatus.isReady }
        val dirExists = activeMode?.let { providers[it]?.exists(targetDir) == true } ?: false
        val result = StorageOverview(
            selectedMode = selectedMode,
            activeProviderMode = activeMode,
            statuses = updatedStatuses,
            targetDir = targetDir,
            targetDirExists = dirExists
        )
        if (resolveExplicitMode(configStore.current.preferredAccessMode) == selectedMode) {
            _overview.value = result
        }
        return@withLock _overview.value
    }

    suspend fun isActiveProviderStillAlive(): Boolean = verifySelectedProviderOnResume().isReady

    fun selectExplicitMode(mode: AccessMode) {
        if (mode == AccessMode.AUTO || mode !in providers) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && mode == AccessMode.WIRELESS_ADB) return
        configStore.update { it.copy(preferredAccessMode = mode) }
        // Invalidate stale active provider immediately so callers never hit the previous engine before refresh
        _overview.value = _overview.value.copy(
            selectedMode = mode,
            activeProviderMode = null
        )
    }

    suspend fun requestRootAndRefresh(): StorageOverview {
        selectExplicitMode(AccessMode.ROOT)
        rootProvider.requestRootAccess()
        return refreshStatuses()
    }

    fun requestShizukuPermission(): Boolean {
        selectExplicitMode(AccessMode.SHIZUKU)
        val launched = shizukuProvider.requestPermission()
        refreshShizukuSnapshot()
        return launched
    }

    fun onShizukuBinderDead() {
        shizukuProvider.resetConnection()
        refreshShizukuSnapshot()
    }

    suspend fun pairWirelessAdb(host: String, port: Int, code: String): Result<Unit> {
        selectExplicitMode(AccessMode.WIRELESS_ADB)
        return adbProvider.pairWireless(host, port, code)
    }

    suspend fun activateWirelessAdbDaemon(
        manualHost: String? = null,
        manualConnectPort: Int? = null
    ): Result<String> {
        selectExplicitMode(AccessMode.WIRELESS_ADB)
        val res = adbProvider.activateDaemon(manualHost, manualConnectPort)
        refreshStatuses()
        return res
    }

    suspend fun stopWirelessAdbDaemon(): Boolean {
        val stopped = adbProvider.stopDaemon()
        refreshStatuses()
        return stopped
    }
}
