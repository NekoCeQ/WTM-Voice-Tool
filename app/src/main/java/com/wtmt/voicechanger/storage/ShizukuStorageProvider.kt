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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import rikka.shizuku.Shizuku
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.lang.reflect.Method

data class ShizukuSnapshot(
    val isInstalled: Boolean = false,
    val isBinderAlive: Boolean = false,
    val isPreV11: Boolean = false,
    val isPermissionGranted: Boolean = false
)

class ShizukuStorageProvider(
    private val context: Context,
    private val expectedPackageNameProvider: () -> String? = { null }
) : StorageProvider {

    override val mode: AccessMode = AccessMode.SHIZUKU

    @Volatile
    private var fileService: IFileService? = null

    @Volatile
    private var activeConnection: ServiceConnection? = null

    @Volatile
    private var useShellFallback: Boolean = false

    @Volatile
    private var syncedAllowedPackage: String? = null

    private val bindMutex = Mutex()

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ShizukuFileService::class.java.name)
        )
            .tag("wtmt_file_service")
            .daemon(false)
            .processNameSuffix("file_service")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val newProcessMethod: Method? by lazy {
        runCatching {
            Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            ).apply { isAccessible = true }
        }.getOrNull()
    }

    private fun isShizukuAppInstalled(): Boolean {
        return try {
            context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun resetConnection() {
        val oldConn = activeConnection
        fileService = null
        activeConnection = null
        useShellFallback = false
        syncedAllowedPackage = null
        if (oldConn != null && Shizuku.pingBinder()) {
            runCatching { Shizuku.unbindUserService(userServiceArgs, oldConn, true) }
        }
    }

    private fun assertShizukuReady() {
        if (!Shizuku.pingBinder()) {
            error("Shizuku 服务未运行，请先打开 Shizuku 并启动服务")
        }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            error("尚未授予 Shizuku 权限")
        }
    }

    /**
     * Attempts to obtain the AIDL UserService. Returns null if UserService fails or times out
     * (cleaning up any stale binding so Shizuku never gets stuck).
     */
    private fun validateScopedPath(path: String): Result<String> {
        val pkg = expectedPackageNameProvider()?.trim()
            ?.takeIf { PathSafetyGuard.isValidAndroidPackageName(it) }
            ?: return Result.failure(SecurityException("安全拦截：游戏包名配置无效"))
        return PathSafetyGuard.validateGameSoundPath(path, expectedPackageName = pkg)
    }

    private fun syncAllowedPackageIfNeeded(svc: IFileService): Boolean {
        val pkg = expectedPackageNameProvider()?.trim()
            ?.takeIf { PathSafetyGuard.isValidAndroidPackageName(it) }
            ?: return false
        if (pkg == syncedAllowedPackage) return true
        return runCatching {
            svc.setAllowedPackage(pkg)
            syncedAllowedPackage = pkg
            true
        }.getOrDefault(false)
    }

    private suspend fun tryGetUserService(allowRetryBind: Boolean): IFileService? = bindMutex.withLock {
        val current = fileService
        if (current != null && current.asBinder().pingBinder()) {
            if (syncAllowedPackageIfNeeded(current)) {
                return@withLock current
            }
            fileService = null
            syncedAllowedPackage = null
            activeConnection?.let { old ->
                activeConnection = null
                withContext(Dispatchers.Main) {
                    runCatching { Shizuku.unbindUserService(userServiceArgs, old, true) }
                }
            }
        }
        fileService = null

        if (useShellFallback && !allowRetryBind) {
            return@withLock null
        }

        if (!Shizuku.pingBinder() || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            return@withLock null
        }

        // Clean up any stale connection before re-binding
        activeConnection?.let { old ->
            activeConnection = null
            withContext(Dispatchers.Main) {
                runCatching { Shizuku.unbindUserService(userServiceArgs, old, true) }
            }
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
                syncedAllowedPackage = null
            }
        }

        activeConnection = connection
        try {
            withContext(Dispatchers.Main) {
                Shizuku.bindUserService(userServiceArgs, connection)
            }
            val svc = withTimeout(USER_SERVICE_TIMEOUT_MS) {
                deferred.await()
            }
            if (!syncAllowedPackageIfNeeded(svc)) {
                activeConnection = null
                fileService = null
                syncedAllowedPackage = null
                withContext(Dispatchers.Main) {
                    runCatching { Shizuku.unbindUserService(userServiceArgs, connection, true) }
                }
                return@withLock null
            }
            useShellFallback = false
            svc
        } catch (_: Throwable) {
            // Always clean up timed-out or failed UserService binding to avoid stuck records
            activeConnection = null
            fileService = null
            withContext(Dispatchers.Main) {
                runCatching { Shizuku.unbindUserService(userServiceArgs, connection, true) }
            }
            null
        }
    }

    private fun startRemoteShell(script: String): Process {
        assertShizukuReady()
        val method = newProcessMethod
            ?: error("当前 Shizuku API 不支持直连兼容通道")
        val proc = method.invoke(null, arrayOf("sh", "-c", script), null, null) as? Process
            ?: error("Shizuku 无法创建特权子进程")
        return proc
    }

    private data class ShellOutput(
        val exitCode: Int,
        val stdout: String,
        val stderr: String
    )

    private suspend fun execShell(
        script: String,
        timeoutMs: Long = DEFAULT_SHELL_TIMEOUT_MS
    ): ShellOutput = withContext(Dispatchers.IO) {
        val proc = startRemoteShell(script)
        try {
            withTimeout(timeoutMs) {
                coroutineScope {
                    val outJob = async(Dispatchers.IO) {
                        proc.inputStream.bufferedReader().use { it.readText() }
                    }
                    val errJob = async(Dispatchers.IO) {
                        proc.errorStream.bufferedReader().use { it.readText() }
                    }
                    val code = proc.waitFor()
                    ShellOutput(code, outJob.await(), errJob.await())
                }
            }
        } finally {
            runCatching { proc.destroyForcibly() }
        }
    }

    private suspend fun probeShellFallback(): Boolean {
        return runCatching {
            val res = execShell("echo wtmt_ok", timeoutMs = 4_000L)
            res.exitCode == 0 && res.stdout.contains("wtmt_ok")
        }.getOrDefault(false)
    }

    private fun quote(path: String): String {
        return "'" + path.replace("'", "'\\''") + "'"
    }

    fun captureSnapshot(): ShizukuSnapshot {
        val installed = isShizukuAppInstalled()
        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val preV11 = if (binderAlive) {
            runCatching { Shizuku.isPreV11() }.getOrDefault(false)
        } else {
            false
        }
        val permissionGranted = if (binderAlive && !preV11) {
            runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }
                .getOrDefault(false)
        } else {
            false
        }
        return ShizukuSnapshot(
            isInstalled = installed,
            isBinderAlive = binderAlive,
            isPreV11 = preV11,
            isPermissionGranted = permissionGranted
        )
    }

    fun requestPermission(requestCode: Int = SHIZUKU_PERMISSION_REQUEST_CODE): Boolean {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val preV11 = if (alive) runCatching { Shizuku.isPreV11() }.getOrDefault(false) else false
        if (alive && !preV11) {
            Shizuku.requestPermission(requestCode)
            return true
        }
        return false
    }

    fun checkLightweightStatus(): ProviderStatus {
        if (!Shizuku.pingBinder()) {
            val installed = isShizukuAppInstalled()
            return if (installed) {
                ProviderStatus(
                    mode = mode,
                    state = ProviderState.NOT_RUNNING,
                    message = "已安装 Shizuku，但服务未启动（请先在 Shizuku 内启动服务）"
                )
            } else {
                ProviderStatus(
                    mode = mode,
                    state = ProviderState.NOT_INSTALLED,
                    message = "未检测到 Shizuku（需先安装并启动 Shizuku）"
                )
            }
        }
        if (Shizuku.isPreV11()) {
            return ProviderStatus(
                mode = mode,
                state = ProviderState.UNAVAILABLE,
                message = "Shizuku 版本过低，请更新至最新版"
            )
        }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            return ProviderStatus(
                mode = mode,
                state = ProviderState.PERMISSION_REQUIRED,
                message = "Shizuku 已运行，但尚未授予本应用权限"
            )
        }
        val current = fileService
        if ((current != null && current.asBinder().pingBinder()) || useShellFallback) {
            val uidLabel = when (val uid = runCatching { Shizuku.getUid() }.getOrDefault(-1)) {
                0 -> "Root/UID 0"
                2000 -> "ADB/UID 2000"
                else -> "UID $uid"
            }
            return ProviderStatus(
                mode = mode,
                state = ProviderState.READY,
                message = "Shizuku 已连接 ($uidLabel)"
            )
        }
        return ProviderStatus(
            mode = mode,
            state = ProviderState.NOT_RUNNING,
            message = "Shizuku 已授权，选择使用后将立即建立连接"
        )
    }

    override suspend fun checkAvailability(targetDir: String): ProviderStatus =
        withContext(Dispatchers.IO) {
            try {
                if (!Shizuku.pingBinder()) {
                    resetConnection()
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
                            message = "未检测到 Shizuku（请先安装并启动 Shizuku）"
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

                val uidLabel = when (val uid = runCatching { Shizuku.getUid() }.getOrDefault(-1)) {
                    0 -> "Root/UID 0"
                    2000 -> "ADB/UID 2000"
                    else -> "UID $uid"
                }

                // Channel 1: Always retry UserService on explicit availability refresh so we can recover from shell fallback
                val svc = tryGetUserService(allowRetryBind = true)
                if (svc != null) {
                    val dirExists = validateScopedPath(targetDir).getOrNull()?.let { runCatching { svc.exists(it) }.getOrDefault(false) } ?: false
                    return@withContext ProviderStatus(
                        mode = mode,
                        state = ProviderState.READY,
                        message = if (dirExists) {
                            "Shizuku 已连接 ($uidLabel · 高速通道)，已检测到游戏音频目录"
                        } else {
                            "Shizuku 已连接 ($uidLabel · 高速通道)（未检测到目标目录，请确认已进游戏下载资源，或检查系统是否限制访问 Android/data）"
                        }
                    )
                }

                // Channel 2: Automatic zero-timeout Shizuku remote shell fallback
                if (probeShellFallback()) {
                    useShellFallback = true
                    val dirExists = existsViaShell(targetDir)
                    return@withContext ProviderStatus(
                        mode = mode,
                        state = ProviderState.READY,
                        message = if (dirExists) {
                            "Shizuku 已连接 ($uidLabel · 兼容直连模式)，已检测到游戏音频目录"
                        } else {
                            "Shizuku 已连接 ($uidLabel · 兼容直连模式)（未检测到目标目录，请确认已进游戏下载资源，或检查系统是否限制访问 Android/data）"
                        }
                    )
                }

                ProviderStatus(
                    mode = mode,
                    state = ProviderState.UNAVAILABLE,
                    message = "Shizuku 服务响应超时，请关闭 Shizuku 窗口或重启 Shizuku 服务后重试（建议关闭两者的省电限制）"
                )
            } catch (e: Throwable) {
                ProviderStatus(
                    mode = mode,
                    state = ProviderState.UNAVAILABLE,
                    message = "Shizuku 连接失败: ${e.message ?: "未知错误"}"
                )
            }
        }

    // ==================== Unified File Operations (Dual Channel) ====================

    private suspend fun existsViaShell(path: String): Boolean {
        val safePath = validateScopedPath(path).getOrNull() ?: return false
        return runCatching {
            execShell("[ ! -L ${quote(safePath)} ] && [ -e ${quote(safePath)} ]").exitCode == 0
        }.getOrDefault(false)
    }

    override suspend fun exists(path: String): Boolean = withContext(Dispatchers.IO) {
        val safePath = validateScopedPath(path).getOrNull() ?: return@withContext false
        val svc = tryGetUserService(allowRetryBind = false)
        if (svc != null) {
            return@withContext runCatching { svc.exists(safePath) }.getOrDefault(false)
        }
        existsViaShell(safePath)
    }

    override suspend fun listFiles(dirPath: String, recursive: Boolean): Result<List<GameFileEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeDir = validateScopedPath(dirPath).getOrThrow()
                val svc = tryGetUserService(allowRetryBind = false)
                if (svc != null) {
                    val jsonStr = svc.listFilesJson(safeDir, recursive)
                    if (jsonStr.startsWith("__ERR__")) {
                        error(jsonStr.removePrefix("__ERR__"))
                    }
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
                    return@runCatching list.sortedWith(
                        compareBy<GameFileEntry> { !it.isDirectory }.thenBy { it.relativePath.lowercase() }
                    )
                }

                // Shell fallback
                val cleanRoot = safeDir
                val maxDepthArg = if (recursive) "" else "-maxdepth 1"
                val cmd = """
                    if [ -d ${quote(cleanRoot)} ]; then
                        find ${quote(cleanRoot)} -mindepth 1 $maxDepthArg | while IFS= read -r p; do
                            if [ -d "${'$'}p" ]; then
                                t="D"; sz="0"
                            else
                                t="F"; sz=${'$'}(stat -c '%s' "${'$'}p" 2>/dev/null || wc -c < "${'$'}p" 2>/dev/null || echo 0)
                            fi
                            mt=${'$'}(stat -c '%Y' "${'$'}p" 2>/dev/null || echo 0)
                            printf '%s|%s|%s|%s\n' "${'$'}t" "${'$'}sz" "${'$'}mt" "${'$'}p"
                        done
                    fi
                """.trimIndent()
                val res = execShell(cmd)
                val prefix = "$cleanRoot/"
                res.stdout.lineSequence().mapNotNull { line ->
                    val parts = line.split("|", limit = 4)
                    if (parts.size < 4) return@mapNotNull null
                    val isDir = parts[0] == "D"
                    val size = parts[1].trim().toLongOrNull() ?: 0L
                    val mtimeSec = parts[2].trim().toLongOrNull() ?: 0L
                    val abs = parts[3]
                    val rel = abs.removePrefix(prefix)
                    val name = abs.substringAfterLast('/')
                    GameFileEntry(
                        relativePath = rel,
                        absolutePath = abs,
                        name = name,
                        size = size,
                        lastModified = mtimeSec * 1000L,
                        isDirectory = isDir
                    )
                }.sortedWith(
                    compareBy<GameFileEntry> { !it.isDirectory }.thenBy { it.relativePath.lowercase() }
                ).toList()
            }
        }

    override suspend fun copyToGame(localSource: File, gameDestPath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(localSource.exists()) { "本地源文件不存在: ${localSource.absolutePath}" }
                val safeDest = validateScopedPath(gameDestPath).getOrThrow()
                val svc = tryGetUserService(allowRetryBind = false)
                if (svc != null) {
                    ParcelFileDescriptor.open(localSource, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        val ok = svc.copyFromFd(pfd, safeDest)
                        if (!ok) error("Shizuku 写入目标文件失败: $safeDest")
                    }
                    return@runCatching
                }

                // Shell binary streaming fallback (no Base64 overhead, atomic temp rename)
                val destParent = File(safeDest).parent ?: error("无效目标路径: $safeDest")
                val linkCheck = execShell("if [ -L ${quote(safeDest)} ] || [ -L ${quote(destParent)} ]; then exit 91; fi")
                if (linkCheck.exitCode == 91) error("安全拦截：禁止向符号链接路径写入 ($safeDest)")
                val tmpPath = "$destParent/.tmp_wtmt_${System.nanoTime()}"
                val writeCmd = "mkdir -p ${quote(destParent)} && cat > ${quote(tmpPath)}"
                val proc = startRemoteShell(writeCmd)
                val (writeCode, writeErr) = try {
                    withTimeout(180_000L) {
                        coroutineScope {
                            val errJob = async(Dispatchers.IO) {
                                proc.errorStream.bufferedReader().use { it.readText() }
                            }
                            val outJob = async(Dispatchers.IO) {
                                proc.inputStream.bufferedReader().use { it.readText() }
                            }
                            FileInputStream(localSource).use { input ->
                                proc.outputStream.use { output ->
                                    val buf = ByteArray(64 * 1024)
                                    while (true) {
                                        val r = input.read(buf)
                                        if (r <= 0) break
                                        output.write(buf, 0, r)
                                    }
                                    output.flush()
                                }
                            }
                            val code = proc.waitFor()
                            outJob.await()
                            code to errJob.await()
                        }
                    }
                } finally {
                    runCatching { proc.destroyForcibly() }
                }

                if (writeCode != 0) {
                    runCatching { execShell("rm -f ${quote(tmpPath)}") }
                    error("Shizuku 写入失败 (code=$writeCode): ${writeErr.trim()}")
                }

                val moveCmd = """
                    (chmod 0664 ${quote(tmpPath)} 2>/dev/null || true) &&
                    mv -f ${quote(tmpPath)} ${quote(safeDest)}
                """.trimIndent()
                val mvRes = execShell(moveCmd)
                if (mvRes.exitCode != 0) {
                    runCatching { execShell("rm -f ${quote(tmpPath)}") }
                    error("Shizuku 替换目标文件失败 (code=${mvRes.exitCode}): ${mvRes.stderr.trim()}")
                }
            }
        }

    override suspend fun copyFromGame(gameSourcePath: String, localDest: File): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeSrc = validateScopedPath(gameSourcePath).getOrThrow()
                localDest.parentFile?.mkdirs()
                val svc = tryGetUserService(allowRetryBind = false)
                if (svc != null) {
                    val tmpLocal = File(localDest.parentFile, ".tmp_read_${System.nanoTime()}_${localDest.name}")
                    try {
                        val modeFlags = ParcelFileDescriptor.MODE_CREATE or
                            ParcelFileDescriptor.MODE_WRITE_ONLY or
                            ParcelFileDescriptor.MODE_TRUNCATE
                        ParcelFileDescriptor.open(tmpLocal, modeFlags).use { pfd ->
                            val ok = svc.copyToFd(safeSrc, pfd)
                            if (!ok) error("Shizuku 读取游戏文件失败: $safeSrc")
                        }
                        if (!tmpLocal.renameTo(localDest)) {
                            tmpLocal.copyTo(localDest, overwrite = true)
                            tmpLocal.delete()
                        }
                    } catch (t: Throwable) {
                        runCatching { tmpLocal.delete() }
                        throw t
                    }
                    return@runCatching
                }

                // Shell binary streaming read fallback
                val linkCheck = execShell("if [ -L ${quote(safeSrc)} ]; then exit 91; fi")
                if (linkCheck.exitCode == 91) error("安全拦截：禁止读取符号链接目标 ($safeSrc)")
                val tmpLocal = File(localDest.parentFile, ".tmp_read_${System.nanoTime()}_${localDest.name}")
                val proc = startRemoteShell("cat ${quote(safeSrc)}")
                val (code, errText) = try {
                    withTimeout(180_000L) {
                        coroutineScope {
                            val errJob = async(Dispatchers.IO) {
                                proc.errorStream.bufferedReader().use { it.readText() }
                            }
                            FileOutputStream(tmpLocal).use { out ->
                                proc.inputStream.use { input ->
                                    val buf = ByteArray(64 * 1024)
                                    while (true) {
                                        val r = input.read(buf)
                                        if (r <= 0) break
                                        out.write(buf, 0, r)
                                    }
                                    out.flush()
                                }
                            }
                            val exit = proc.waitFor()
                            exit to errJob.await()
                        }
                    }
                } catch (t: Throwable) {
                    runCatching { tmpLocal.delete() }
                    throw t
                } finally {
                    runCatching { proc.destroyForcibly() }
                }

                if (code != 0 || !tmpLocal.exists()) {
                    tmpLocal.delete()
                    error("Shizuku 读取游戏文件失败 (code=$code): ${errText.trim()}")
                }
                if (!tmpLocal.renameTo(localDest)) {
                    tmpLocal.copyTo(localDest, overwrite = true)
                    tmpLocal.delete()
                }
            }
        }

    override suspend fun deleteGameFile(gamePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safePath = validateScopedPath(gamePath).getOrThrow()
                val svc = tryGetUserService(allowRetryBind = false)
                if (svc != null) {
                    val ok = svc.deletePath(safePath)
                    if (!ok) error("Shizuku 删除失败: $safePath")
                    return@runCatching
                }

                val res = execShell("if [ -L ${quote(safePath)} ] || [ -d ${quote(safePath)} ]; then exit 91; fi && rm -f ${quote(safePath)}")
                if (res.exitCode != 0) {
                    if (res.exitCode == 91) error("安全拦截：拒绝删除目录或符号链接 ($safePath)")
                    error("Shizuku 删除失败 (code=${res.exitCode}): ${res.stderr.trim()}")
                }
            }
        }

    override suspend fun ensureDirectory(dirPath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeDir = validateScopedPath(dirPath).getOrThrow()
                val svc = tryGetUserService(allowRetryBind = false)
                if (svc != null) {
                    val ok = svc.mkdirs(safeDir)
                    if (!ok) error("Shizuku 无法访问或创建游戏音频目录（可能是系统限制了 Shizuku/ADB 访问 Android/data、游戏未完成资源下载，或游戏装在分身/虚拟空间中）: $safeDir")
                    return@runCatching
                }

                val res = execShell("if [ -L ${quote(safeDir)} ]; then exit 91; fi && mkdir -p ${quote(safeDir)}")
                if (res.exitCode != 0) {
                    if (res.exitCode == 91) error("安全拦截：禁止操作符号链接目录 ($safeDir)")
                    error("Shizuku 无法访问或创建游戏音频目录（可能是系统限制了 Shizuku/ADB 访问 Android/data、游戏未完成资源下载，或游戏装在分身/虚拟空间中）(code=${res.exitCode}): ${res.stderr.trim()}")
                }
            }
        }

    override suspend fun computeSha256(gamePath: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safePath = validateScopedPath(gamePath).getOrThrow()
                val svc = tryGetUserService(allowRetryBind = false)
                if (svc != null) {
                    val hash = svc.sha256(safePath)
                    if (hash.isBlank()) error("Shizuku 计算哈希失败: $safePath")
                    return@runCatching hash
                }

                val res = execShell("sha256sum ${quote(safePath)}", timeoutMs = LONG_SHELL_TIMEOUT_MS)
                val firstLine = res.stdout.lineSequence().firstOrNull()?.trim().orEmpty()
                if (res.exitCode != 0 || firstLine.isBlank()) {
                    error("Shizuku 计算哈希失败: ${res.stderr.trim()}")
                }
                firstLine.substringBefore(' ').lowercase()
            }
        }

    override suspend fun isProcessRunning(packageName: String): Boolean? =
        withContext(Dispatchers.IO) {
            runCatching {
                val svc = tryGetUserService(allowRetryBind = false)
                if (svc != null) {
                    return@runCatching svc.isProcessRunning(packageName)
                }

                val pidRes = execShell("pidof ${quote(packageName)}")
                if (pidRes.exitCode == 0 && pidRes.stdout.trim().isNotEmpty()) {
                    return@runCatching true
                }
                val psRes = execShell("ps -A")
                psRes.stdout.lineSequence().any { line ->
                    line.trim().endsWith(" $packageName") || line.contains("\t$packageName")
                }
            }.getOrNull()
        }

    companion object {
        const val SHIZUKU_PERMISSION_REQUEST_CODE = 10086
        private const val USER_SERVICE_TIMEOUT_MS = 4_500L
        private const val DEFAULT_SHELL_TIMEOUT_MS = 30_000L
        private const val LONG_SHELL_TIMEOUT_MS = 120_000L
    }
}
