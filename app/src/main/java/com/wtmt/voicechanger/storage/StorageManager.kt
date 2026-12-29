package com.wtmt.voicechanger.storage

import android.content.Context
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
    val rootProvider = RootStorageProvider()
    val shizukuProvider = ShizukuStorageProvider(context)
    val adbProvider = AdbStorageProvider(context, configStore)
    val safProvider = SafStorageProvider(
        context = context,
        treeUriProvider = { configStore.current.safTreeUri },
        gameRootPathProvider = { configStore.current.resolvedSoundDir }
    )

    private val providers = mapOf(
        AccessMode.ROOT to rootProvider,
        AccessMode.SHIZUKU to shizukuProvider,
        AccessMode.WIRELESS_ADB to adbProvider,
        AccessMode.SAF to safProvider
    )

    private val refreshMutex = Mutex()

    private fun resolveExplicitMode(raw: AccessMode): AccessMode {
        if (raw != AccessMode.AUTO && raw in providers) return raw
        // One-time migration for legacy configs that stored AUTO
        val migrated = if (configStore.current.adbPairedOnce) {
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

    suspend fun refreshStatuses(): StorageOverview = refreshMutex.withLock {
        val cfg = configStore.current
        val selectedMode = resolveExplicitMode(cfg.preferredAccessMode)
        val targetDir = cfg.resolvedSoundDir
        val statuses = linkedMapOf<AccessMode, ProviderStatus>()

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

    suspend fun isActiveProviderStillAlive(): Boolean = refreshMutex.withLock {
        val current = _overview.value
        val activeMode = current.activeProviderMode ?: return@withLock false
        val targetDir = current.targetDir
        val provider = providers[activeMode] ?: return@withLock false
        val status = runCatching {
            kotlinx.coroutines.withTimeout(5_000L) {
                provider.checkAvailability(targetDir)
            }
        }.getOrNull()
        val alive = status?.isReady == true
        if (!alive && _overview.value.activeProviderMode == activeMode) {
            _overview.value = _overview.value.copy(
                activeProviderMode = null,
                statuses = if (status != null) {
                    _overview.value.statuses + (activeMode to status)
                } else {
                    _overview.value.statuses
                }
            )
        }
        alive
    }

    fun selectExplicitMode(mode: AccessMode) {
        if (mode == AccessMode.AUTO || mode !in providers) return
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

    fun requestShizukuPermission() {
        selectExplicitMode(AccessMode.SHIZUKU)
        shizukuProvider.requestPermission()
    }

    fun onShizukuBinderDead() {
        shizukuProvider.resetConnection()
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
