package com.wtmt.voicechanger.storage

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.ParcelFileDescriptor
import com.wtmt.voicechanger.BuildConfig
import com.wtmt.voicechanger.shizuku.IFileService
import com.wtmt.voicechanger.shizuku.ShizukuFileService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import rikka.shizuku.Shizuku
import java.io.File

class ShizukuStorageProvider(
    private val context: Context
) : StorageProvider {

    override val mode: AccessMode = AccessMode.SHIZUKU

    @Volatile
    private var fileService: IFileService? = null

    private val bindMutex = Mutex()

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ShizukuFileService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("file_service")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private fun isShizukuAppInstalled(): Boolean {
        return try {
            context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
            true
        } catch (_: Throwable) {
            false
        }
    }

    private suspend fun getService(): IFileService = bindMutex.withLock {
        val current = fileService
        if (current != null && current.asBinder().pingBinder()) {
            return@withLock current
        }
        if (!Shizuku.pingBinder()) {
            error("Shizuku 服务未运行，请先打开 Shizuku 并启动服务")
        }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            error("尚未授予 Shizuku 权限")
        }

        val deferred = CompletableDeferred<IFileService>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                if (binder != null && binder.pingBinder()) {
                    val svc = IFileService.Stub.asInterface(binder)
                    fileService = svc
                    if (!deferred.isCompleted) deferred.complete(svc)
                } else {
                    if (!deferred.isCompleted) {
                        deferred.completeExceptionally(IllegalStateException("Shizuku UserService binder 无效"))
                    }
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                fileService = null
            }
        }

        withContext(Dispatchers.Main) {
            Shizuku.bindUserService(userServiceArgs, connection)
        }

        withTimeout(8_000L) {
            deferred.await()
        }
    }

    fun requestPermission(requestCode: Int = SHIZUKU_PERMISSION_REQUEST_CODE) {
        if (Shizuku.pingBinder() && !Shizuku.isPreV11()) {
            Shizuku.requestPermission(requestCode)
        }
    }

    override suspend fun checkAvailability(targetDir: String): ProviderStatus =
        withContext(Dispatchers.IO) {
            try {
                if (!Shizuku.pingBinder()) {
                    val installed = isShizukuAppInstalled()
                    return@withContext if (installed) {
                        ProviderStatus(
                            mode = mode,
                            state = ProviderState.NOT_RUNNING,
                            message = "已安装 Shizuku，但服务未启动（请通过无线调试或 Root 启动）"
                        )
                    } else {
                        ProviderStatus(
                            mode = mode,
                            state = ProviderState.NOT_INSTALLED,
                            message = "未检测到 Shizuku（免 Root 用户需先安装并启动 Shizuku）"
                        )
                    }
                }
                if (Shizuku.isPreV11()) {
                    return@withContext ProviderStatus(
                        mode = mode,
                        state = ProviderState.UNAVAILABLE,
                        message = "Shizuku 版本过低，请更新至最新版"
                    )
                }
                if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                    return@withContext ProviderStatus(
                        mode = mode,
                        state = ProviderState.PERMISSION_REQUIRED,
                        message = "Shizuku 已运行，点击一键申请授权"
                    )
                }
                val svc = getService()
                val dirExists = svc.exists(targetDir)
                val uidLabel = when (val uid = runCatching { Shizuku.getUid() }.getOrDefault(-1)) {
                    0 -> "Root/UID 0"
                    2000 -> "ADB/UID 2000"
                    else -> "UID $uid"
                }
                ProviderStatus(
                    mode = mode,
                    state = ProviderState.READY,
                    message = if (dirExists) {
                        "Shizuku 已连接 ($uidLabel)，已检测到游戏音频目录"
                    } else {
                        "Shizuku 已连接 ($uidLabel)（目标目录尚未存在，可在设置中检查路径）"
                    }
                )
            } catch (e: Throwable) {
                ProviderStatus(
                    mode = mode,
                    state = ProviderState.UNAVAILABLE,
                    message = "Shizuku 连接失败: ${e.message ?: "未知错误"}"
                )
            }
        }

    override suspend fun exists(path: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { getService().exists(path) }.getOrDefault(false)
    }

    override suspend fun listFiles(dirPath: String, recursive: Boolean): Result<List<GameFileEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val jsonStr = getService().listFilesJson(dirPath, recursive)
                val arr = JSONArray(jsonStr)
                val list = ArrayList<GameFileEntry>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    list.add(
                        GameFileEntry(
                            relativePath = obj.getString("relativePath"),
                            absolutePath = obj.getString("absolutePath"),
                            name = obj.getString("name"),
                            size = obj.getLong("size"),
                            lastModified = obj.getLong("lastModified"),
                            isDirectory = obj.getBoolean("isDirectory")
                        )
                    )
                }
                list.sortedWith(compareBy<GameFileEntry> { !it.isDirectory }.thenBy { it.relativePath.lowercase() })
            }
        }

    override suspend fun copyToGame(localSource: File, gameDestPath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(localSource.exists()) { "本地源文件不存在: ${localSource.absolutePath}" }
                val svc = getService()
                ParcelFileDescriptor.open(localSource, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    val ok = svc.copyFromFd(pfd, gameDestPath)
                    if (!ok) error("Shizuku 写入目标文件失败: $gameDestPath")
                }
            }
        }

    override suspend fun copyFromGame(gameSourcePath: String, localDest: File): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                localDest.parentFile?.mkdirs()
                val svc = getService()
                val modeFlags = ParcelFileDescriptor.MODE_CREATE or
                    ParcelFileDescriptor.MODE_WRITE_ONLY or
                    ParcelFileDescriptor.MODE_TRUNCATE
                ParcelFileDescriptor.open(localDest, modeFlags).use { pfd ->
                    val ok = svc.copyToFd(gameSourcePath, pfd)
                    if (!ok) error("Shizuku 读取游戏文件失败: $gameSourcePath")
                }
            }
        }

    override suspend fun deleteGameFile(gamePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val ok = getService().deletePath(gamePath)
                if (!ok) error("Shizuku 删除失败: $gamePath")
            }
        }

    override suspend fun ensureDirectory(dirPath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val ok = getService().mkdirs(dirPath)
                if (!ok) error("Shizuku 创建目录失败: $dirPath")
            }
        }

    override suspend fun computeSha256(gamePath: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val hash = getService().sha256(gamePath)
                if (hash.isBlank()) error("Shizuku 计算哈希失败: $gamePath")
                hash
            }
        }

    override suspend fun isProcessRunning(packageName: String): Boolean? =
        withContext(Dispatchers.IO) {
            runCatching { getService().isProcessRunning(packageName) }.getOrNull()
        }

    companion object {
        const val SHIZUKU_PERMISSION_REQUEST_CODE = 10086
    }
}
