package com.wtmt.voicechanger.storage

import android.content.Context
import android.os.Build
import com.wtmt.voicechanger.BuildConfig
import com.wtmt.voicechanger.adb.AdbDaemonClient
import com.wtmt.voicechanger.adb.AdbErrorCategory
import com.wtmt.voicechanger.adb.AdbErrorMapper
import com.wtmt.voicechanger.adb.WtmAdbConnectionManager
import com.wtmt.voicechanger.data.ConfigStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Storage provider backed by our built-in Wireless ADB + detached UID-2000 loopback daemon.
 * Once activated via Wireless Debugging, Wireless Debugging and Wi-Fi can be turned off
 * and this provider continues operating offline until device reboot.
 */
class AdbStorageProvider(
    private val context: Context,
    private val configStore: ConfigStore
) : StorageProvider {

    override val mode: AccessMode = AccessMode.WIRELESS_ADB

    private val client = AdbDaemonClient(
        portProvider = { configStore.current.adbDaemonPort },
        tokenProvider = { configStore.current.adbDaemonToken }
    )

    private val connectionManager: WtmAdbConnectionManager by lazy {
        WtmAdbConnectionManager.getInstance(context)
    }

    private fun ensureToken(): String {
        val current = configStore.current.adbDaemonToken
        if (current.isNotBlank()) return current
        val generated = WtmAdbConnectionManager.generateSecureToken()
        configStore.update { it.copy(adbDaemonToken = generated) }
        return generated
    }

    suspend fun pairWireless(host: String, port: Int, pairingCode: String): Result<Unit> {
        val res = connectionManager.pairWireless(host, port, pairingCode)
        if (res.isSuccess) {
            configStore.update { it.copy(adbPairedOnce = true) }
        }
        return res
    }

    suspend fun activateDaemon(manualHost: String? = null, manualConnectPort: Int? = null): Result<String> {
        val token = ensureToken()
        val port = configStore.current.adbDaemonPort
        return connectionManager.activateOfflineDaemon(
            daemonPort = port,
            daemonToken = token,
            manualHost = manualHost,
            manualConnectPort = manualConnectPort,
            allowedPackageName = configStore.current.packageName
        ).onFailure { e ->
            if (AdbErrorMapper.map(e, isPairingStage = false).category == AdbErrorCategory.PAIRING_REQUIRED) {
                configStore.update { it.copy(adbPairedOnce = false) }
            }
        }.map { ping ->
            configStore.update { it.copy(adbPairedOnce = true) }
            val uidLabel = when (ping.uid) {
                0 -> "Root/UID 0"
                2000 -> "ADB/UID 2000"
                else -> "UID ${ping.uid}"
            }
            "离线保活守护进程已激活 ($uidLabel)。提示：部分机型关闭「无线调试」开关会连带停止进程，建议保持开启（直接断 Wi-Fi 切流量通常不受影响）"
        }
    }

    suspend fun stopDaemon(): Boolean = withContext(Dispatchers.IO) {
        client.shutdown()
    }

    override suspend fun checkAvailability(targetDir: String): ProviderStatus =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                return@withContext ProviderStatus(
                    mode = mode,
                    state = ProviderState.UNAVAILABLE,
                    message = "需要 Android 11 及以上，请改用 Shizuku 或 Root"
                )
            }

            val ping = client.ping(timeoutMs = 700)
            if (ping != null) {
                val configuredPkg = configStore.current.packageName.trim()
                if (ping.allowedPackage.isNullOrBlank()) {
                    return@withContext ProviderStatus(
                        mode = mode,
                        state = ProviderState.NOT_RUNNING,
                        message = "检测到旧版无线调试守护进程（未绑定游戏包名），请点击「一键激活」重新启动守护进程"
                    )
                }
                if (!ping.allowedPackage.equals(configuredPkg, ignoreCase = true)) {
                    return@withContext ProviderStatus(
                        mode = mode,
                        state = ProviderState.NOT_RUNNING,
                        message = "无线调试守护进程绑定包名（${ping.allowedPackage}）与当前配置（$configuredPkg）不一致，请点击「一键激活」重新绑定"
                    )
                }
                val dirExists = validatePath(targetDir).getOrNull()?.let { client.exists(it) } ?: false
                val uidLabel = when (ping.uid) {
                    0 -> "Root/UID 0"
                    2000 -> "ADB/UID 2000"
                    else -> "UID ${ping.uid}"
                }
                val outdatedTag = if (ping.version != BuildConfig.VERSION_CODE) {
                    " · 检测到旧版守护进程，建议重新激活升级"
                } else {
                    " · 建议保持无线调试开启"
                }
                return@withContext ProviderStatus(
                    mode = mode,
                    state = ProviderState.READY,
                    message = if (dirExists) {
                        "离线保活运行中 ($uidLabel$outdatedTag)，已检测到游戏音频目录"
                    } else {
                        "离线保活运行中 ($uidLabel$outdatedTag)（未检测到目标目录，请确认已进游戏下载资源，或检查系统是否限制访问 Android/data）"
                    }
                )
            }

            if (configStore.current.adbPairedOnce) {
                ProviderStatus(
                    mode = mode,
                    state = ProviderState.NOT_RUNNING,
                    message = "已完成本机配对，打开「无线调试」后点一键激活即可离线保活（无需装 Shizuku）"
                )
            } else {
                ProviderStatus(
                    mode = mode,
                    state = ProviderState.PERMISSION_REQUIRED,
                    message = "免装 Shizuku：首次通过通知栏配对 1 次，激活后断 Wi-Fi 切流量也可用（部分机型请保持无线调试开关开启）"
                )
            }
        }

    private fun validatePath(path: String): Result<String> {
        val pkg = configStore.current.packageName.trim()
            .takeIf { PathSafetyGuard.isValidAndroidPackageName(it) }
            ?: return Result.failure(SecurityException("安全拦截：游戏包名配置无效"))
        return PathSafetyGuard.validateGameSoundPath(path, expectedPackageName = pkg)
    }

    override suspend fun exists(path: String): Boolean = withContext(Dispatchers.IO) {
        val safePath = validatePath(path).getOrNull() ?: return@withContext false
        client.exists(safePath)
    }

    override suspend fun listFiles(dirPath: String, recursive: Boolean): Result<List<GameFileEntry>> =
        withContext(Dispatchers.IO) {
            val safeDir = validatePath(dirPath).getOrElse { return@withContext Result.failure(it) }
            client.listFiles(safeDir, recursive)
        }

    override suspend fun copyToGame(localSource: File, gameDestPath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val safeDest = validatePath(gameDestPath).getOrElse { return@withContext Result.failure(it) }
            client.putFile(localSource, safeDest)
        }

    override suspend fun copyFromGame(gameSourcePath: String, localDest: File): Result<Unit> =
        withContext(Dispatchers.IO) {
            val safeSrc = validatePath(gameSourcePath).getOrElse { return@withContext Result.failure(it) }
            client.getFile(safeSrc, localDest)
        }

    override suspend fun deleteGameFile(gamePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val safePath = validatePath(gamePath).getOrElse { return@withContext Result.failure(it) }
            client.deletePath(safePath)
        }

    override suspend fun ensureDirectory(dirPath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val safeDir = validatePath(dirPath).getOrElse { return@withContext Result.failure(it) }
            client.mkdirs(safeDir)
        }

    override suspend fun computeSha256(gamePath: String): Result<String> =
        withContext(Dispatchers.IO) {
            val safePath = validatePath(gamePath).getOrElse { return@withContext Result.failure(it) }
            client.sha256(safePath)
        }

    override suspend fun isProcessRunning(packageName: String): Boolean? =
        withContext(Dispatchers.IO) {
            client.isProcessRunning(packageName)
        }
}
