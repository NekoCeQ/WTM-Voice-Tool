package com.wtmt.voicechanger.storage

import android.content.Context
import com.wtmt.voicechanger.data.ConfigStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class StorageOverview(
    val activeProviderMode: AccessMode?,
    val preferredMode: AccessMode,
    val statuses: Map<AccessMode, ProviderStatus>,
    val targetDir: String,
    val targetDirExists: Boolean
) {
    val isReady: Boolean get() = activeProviderMode != null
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

    private val _overview = MutableStateFlow(
        StorageOverview(
            activeProviderMode = null,
            preferredMode = configStore.current.preferredAccessMode,
            statuses = emptyMap(),
            targetDir = configStore.current.resolvedSoundDir,
            targetDirExists = false
        )
    )
    val overview: StateFlow<StorageOverview> = _overview.asStateFlow()

    suspend fun refreshStatuses(): StorageOverview = refreshMutex.withLock {
        val cfg = configStore.current
        val targetDir = cfg.resolvedSoundDir
        val statuses = linkedMapOf<AccessMode, ProviderStatus>()

        val checkOrder = listOf(
            AccessMode.ROOT,
            AccessMode.SHIZUKU,
            AccessMode.WIRELESS_ADB,
            AccessMode.SAF
        )
        for (m in checkOrder) {
            statuses[m] = providers.getValue(m).checkAvailability(targetDir)
        }

        val activeMode: AccessMode? = when (cfg.preferredAccessMode) {
            AccessMode.AUTO -> checkOrder.firstOrNull { statuses[it]?.isReady == true }
            else -> cfg.preferredAccessMode.takeIf { statuses[it]?.isReady == true }
        }

        val dirExists = activeMode?.let { mode ->
            providers[mode]?.exists(targetDir) == true
        } ?: false

        val result = StorageOverview(
            activeProviderMode = activeMode,
            preferredMode = cfg.preferredAccessMode,
            statuses = statuses,
            targetDir = targetDir,
            targetDirExists = dirExists
        )
        _overview.value = result
        return@withLock result
    }

    suspend fun requireActiveProvider(): Result<StorageProvider> {
        val current = _overview.value
        val activeMode = current.activeProviderMode ?: refreshStatuses().activeProviderMode
        val provider = activeMode?.let { providers[it] }
        return if (provider != null) {
            Result.success(provider)
        } else {
            Result.failure(
                IllegalStateException("没有可用的存储权限引擎，请在设置中授予 Root、Shizuku 或 SAF 权限")
            )
        }
    }

    suspend fun requestRootAndRefresh(): StorageOverview {
        val granted = rootProvider.requestRootAccess()
        if (granted) {
            val pref = configStore.current.preferredAccessMode
            if (pref != AccessMode.AUTO && pref != AccessMode.ROOT) {
                configStore.update { it.copy(preferredAccessMode = AccessMode.ROOT) }
            }
        }
        return refreshStatuses()
    }

    fun requestShizukuPermission() {
        shizukuProvider.requestPermission()
    }

    fun onShizukuBinderDead() {
        shizukuProvider.resetConnection()
    }

    suspend fun pairWirelessAdb(host: String, port: Int, code: String): Result<Unit> {
        return adbProvider.pairWireless(host, port, code)
    }

    suspend fun activateWirelessAdbDaemon(
        manualHost: String? = null,
        manualConnectPort: Int? = null
    ): Result<String> {
        val res = adbProvider.activateDaemon(manualHost, manualConnectPort)
        if (res.isSuccess) {
            // If user previously locked another unavailable mode (e.g. Shizuku), switch to WIRELESS_ADB automatically
            val pref = configStore.current.preferredAccessMode
            if (pref != AccessMode.AUTO && pref != AccessMode.WIRELESS_ADB) {
                configStore.update { it.copy(preferredAccessMode = AccessMode.WIRELESS_ADB) }
            }
            val overview = refreshStatuses()
            if (overview.activeProviderMode == null) {
                configStore.update { it.copy(preferredAccessMode = AccessMode.WIRELESS_ADB) }
                refreshStatuses()
            }
        }
        return res
    }

    suspend fun stopWirelessAdbDaemon(): Boolean {
        val stopped = adbProvider.stopDaemon()
        refreshStatuses()
        return stopped
    }
}
