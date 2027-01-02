package com.wtmt.voicechanger.storage

import android.os.Process
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class RootStorageProvider(
    private val expectedPackageNameProvider: () -> String? = { null }
) : StorageProvider {

    override val mode: AccessMode = AccessMode.ROOT

    private fun quote(path: String): String {
        return "'" + path.replace("'", "'\\''") + "'"
    }

    private fun buildCanonicalContainmentCheck(safePath: String): String {
        val pkg = PathSafetyGuard.extractAndroidDataPackage(safePath)
            ?: error("安全拦截：无法从路径提取有效游戏包名 ($safePath)")
        val qSafe = quote(safePath)
        val qPkg = quote(pkg)
        return """
            wtmt_p=$qSafe
            while [ "${'$'}wtmt_p" != "/" ] && [ ! -e "${'$'}wtmt_p" ] && [ ! -L "${'$'}wtmt_p" ]; do
                wtmt_p=${'$'}(dirname "${'$'}wtmt_p")
            done
            if [ -L "${'$'}wtmt_p" ]; then exit 91; fi
            wtmt_rp=${'$'}(readlink -f "${'$'}wtmt_p" 2>/dev/null || realpath "${'$'}wtmt_p" 2>/dev/null || echo "${'$'}wtmt_p")
            wtmt_rp=${'$'}(printf '%s' "${'$'}wtmt_rp" | tr 'A-Z' 'a-z')
            wtmt_ok=0
            for wtmt_droot in "/storage/emulated/0/Android/data" "/sdcard/Android/data" "/storage/self/primary/Android/data"; do
                if [ -L "${'$'}{wtmt_droot}/"$qPkg ]; then exit 91; fi
                if [ -e "${'$'}wtmt_droot" ]; then
                    wtmt_dr=${'$'}(readlink -f "${'$'}wtmt_droot" 2>/dev/null || realpath "${'$'}wtmt_droot" 2>/dev/null || echo "${'$'}wtmt_droot")
                    wtmt_dr=${'$'}(printf '%s' "${'$'}wtmt_dr" | tr 'A-Z' 'a-z')
                    case "${'$'}wtmt_rp" in
                        "${'$'}wtmt_dr/"$qPkg|"${'$'}wtmt_dr/"$qPkg/*) wtmt_ok=1 ;;
                        "${'$'}wtmt_dr")
                            if [ ! -e "${'$'}{wtmt_droot}/"$qPkg ]; then wtmt_ok=1; fi
                            ;;
                    esac
                fi
            done
            if [ "${'$'}wtmt_ok" -ne 1 ]; then exit 91; fi
        """.trimIndent()
    }

    override suspend fun checkAvailability(targetDir: String): ProviderStatus =
        withContext(Dispatchers.IO) {
            try {
                val granted = Shell.isAppGrantedRoot()
                if (granted == false) {
                    return@withContext ProviderStatus(
                        mode = mode,
                        state = ProviderState.PERMISSION_REQUIRED,
                        message = "Root 权限未授予，点击重新申请或检查 Magisk / KernelSU / APatch"
                    )
                }
                val shell = Shell.getShell()
                if (!shell.isRoot) {
                    return@withContext ProviderStatus(
                        mode = mode,
                        state = ProviderState.UNAVAILABLE,
                        message = "设备未获取 Root 权限或拒绝了 su 授权"
                    )
                }
                val dirCheck = Shell.cmd("[ -d ${quote(targetDir)} ]").exec()
                if (dirCheck.isSuccess) {
                    ProviderStatus(
                        mode = mode,
                        state = ProviderState.READY,
                        message = "Root 已就绪，已检测到游戏音频目录"
                    )
                } else {
                    ProviderStatus(
                        mode = mode,
                        state = ProviderState.READY,
                        message = "Root 已就绪（目标目录尚未存在，可在设置中检查路径）"
                    )
                }
            } catch (e: Throwable) {
                ProviderStatus(
                    mode = mode,
                    state = ProviderState.UNAVAILABLE,
                    message = "Root 检测失败: ${e.message ?: "未知错误"}"
                )
            }
        }

    suspend fun requestRootAccess(): Boolean = withContext(Dispatchers.IO) {
        try {
            val cached = Shell.getCachedShell()
            if (cached != null && !cached.isRoot) {
                cached.close()
            }
            Shell.getShell().isRoot
        } catch (_: Throwable) {
            false
        }
    }

    override suspend fun exists(path: String): Boolean = withContext(Dispatchers.IO) {
        val safePath = PathSafetyGuard.validateGameSoundPath(path, expectedPackageName = expectedPackageNameProvider()).getOrNull() ?: return@withContext false
        runCatching {
            val canonicalCheck = buildCanonicalContainmentCheck(safePath)
            Shell.cmd("$canonicalCheck\n[ ! -L ${quote(safePath)} ] && [ -e ${quote(safePath)} ]").exec().isSuccess
        }.getOrDefault(false)
    }

    override suspend fun listFiles(dirPath: String, recursive: Boolean): Result<List<GameFileEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanRoot = PathSafetyGuard.validateGameSoundPath(dirPath, expectedPackageName = expectedPackageNameProvider()).getOrThrow()
                val canonicalCheck = buildCanonicalContainmentCheck(cleanRoot)
                val maxDepthArg = if (recursive) "" else "-maxdepth 1"
                val cmd = "$canonicalCheck\n" + """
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
                val res = Shell.cmd(cmd).exec()
                if (!res.isSuccess && res.code == 91) {
                    error("安全拦截：目录祖先路径存在符号链接逃逸 ($cleanRoot)")
                }
                val prefix = "$cleanRoot/"
                res.out.mapNotNull { line ->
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
                }.sortedWith(compareBy<GameFileEntry> { !it.isDirectory }.thenBy { it.relativePath.lowercase() })
            }
        }

    override suspend fun copyToGame(localSource: File, gameDestPath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(localSource.exists()) { "本地源文件不存在: ${localSource.absolutePath}" }
                val safeDest = PathSafetyGuard.validateGameSoundPath(gameDestPath, expectedPackageName = expectedPackageNameProvider()).getOrThrow()
                val canonicalCheck = buildCanonicalContainmentCheck(safeDest)
                val destParent = File(safeDest).parent ?: error("无效目标路径: $safeDest")
                val tmpPath = "$destParent/.tmp_wtmt_${System.nanoTime()}"
                val cmd = "$canonicalCheck\n" + """
                    if [ -L ${quote(safeDest)} ] || [ -L ${quote(destParent)} ]; then exit 91; fi &&
                    mkdir -p ${quote(destParent)} &&
                    cp -f ${quote(localSource.absolutePath)} ${quote(tmpPath)} &&
                    chmod 0664 ${quote(tmpPath)} &&
                    (chown --reference=${quote(destParent)} ${quote(tmpPath)} 2>/dev/null || true) &&
                    (restorecon ${quote(tmpPath)} 2>/dev/null || true) &&
                    mv -f ${quote(tmpPath)} ${quote(safeDest)}
                """.trimIndent()
                val res = Shell.cmd(cmd).exec()
                if (!res.isSuccess) {
                    Shell.cmd("rm -f ${quote(tmpPath)}").exec()
                    if (res.code == 91) error("安全拦截：禁止向符号链接路径写入 ($safeDest)")
                    error("Root 写入失败 (code=${res.code}): ${res.err.joinToString("\n")}")
                }
            }
        }

    override suspend fun copyFromGame(gameSourcePath: String, localDest: File): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeSrc = PathSafetyGuard.validateGameSoundPath(gameSourcePath, expectedPackageName = expectedPackageNameProvider()).getOrThrow()
                val canonicalCheck = buildCanonicalContainmentCheck(safeSrc)
                localDest.parentFile?.mkdirs()
                val tmpLocal = File(localDest.parentFile, ".tmp_root_get_${System.nanoTime()}_${localDest.name}")
                val uid = Process.myUid()
                val cmd = "$canonicalCheck\n" + """
                    if [ -L ${quote(safeSrc)} ]; then exit 91; fi &&
                    cp -f ${quote(safeSrc)} ${quote(tmpLocal.absolutePath)} &&
                    (chown $uid:$uid ${quote(tmpLocal.absolutePath)} 2>/dev/null || true) &&
                    chmod 0644 ${quote(tmpLocal.absolutePath)} &&
                    mv -f ${quote(tmpLocal.absolutePath)} ${quote(localDest.absolutePath)}
                """.trimIndent()
                val res = Shell.cmd(cmd).exec()
                if (!res.isSuccess || !localDest.exists()) {
                    Shell.cmd("rm -f ${quote(tmpLocal.absolutePath)}").exec()
                    if (res.code == 91) error("安全拦截：禁止读取符号链接目标 ($safeSrc)")
                    error("Root 读取失败 (code=${res.code}): ${res.err.joinToString("\n")}")
                }
            }
        }

    override suspend fun deleteGameFile(gamePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safePath = PathSafetyGuard.validateGameSoundPath(gamePath, expectedPackageName = expectedPackageNameProvider()).getOrThrow()
                val canonicalCheck = buildCanonicalContainmentCheck(safePath)
                val cmd = "$canonicalCheck\nif [ -L ${quote(safePath)} ] || [ -d ${quote(safePath)} ]; then exit 91; fi && rm -f ${quote(safePath)}"
                val res = Shell.cmd(cmd).exec()
                if (!res.isSuccess) {
                    if (res.code == 91) error("安全拦截：拒绝删除目录或符号链接 ($safePath)")
                    error("Root 删除失败 (code=${res.code}): ${res.err.joinToString("\n")}")
                }
            }
        }

    override suspend fun ensureDirectory(dirPath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeDir = PathSafetyGuard.validateGameSoundPath(dirPath, expectedPackageName = expectedPackageNameProvider()).getOrThrow()
                val canonicalCheck = buildCanonicalContainmentCheck(safeDir)
                val cmd = "$canonicalCheck\nif [ -L ${quote(safeDir)} ]; then exit 91; fi && mkdir -p ${quote(safeDir)}"
                val res = Shell.cmd(cmd).exec()
                if (!res.isSuccess) {
                    if (res.code == 91) error("安全拦截：禁止操作符号链接目录 ($safeDir)")
                    error("Root 创建目录失败: ${res.err.joinToString("\n")}")
                }
            }
        }

    override suspend fun computeSha256(gamePath: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safePath = PathSafetyGuard.validateGameSoundPath(gamePath, expectedPackageName = expectedPackageNameProvider()).getOrThrow()
                val canonicalCheck = buildCanonicalContainmentCheck(safePath)
                val res = Shell.cmd("$canonicalCheck\nsha256sum ${quote(safePath)}").exec()
                if (!res.isSuccess || res.out.isEmpty()) {
                    if (res.code == 91) error("安全拦截：禁止对符号链接逃逸路径计算哈希 ($safePath)")
                    error("计算 SHA-256 失败: ${res.err.joinToString("\n")}")
                }
                res.out.first().trim().substringBefore(' ').lowercase()
            }
        }

    override suspend fun isProcessRunning(packageName: String): Boolean? =
        withContext(Dispatchers.IO) {
            if (packageName.isBlank()) return@withContext false
            try {
                val pidofRes = Shell.cmd("pidof ${quote(packageName)}").exec()
                if (pidofRes.isSuccess && pidofRes.out.any { it.trim().isNotEmpty() }) {
                    return@withContext true
                }
                val psRes = Shell.cmd("ps -A").exec()
                if (!psRes.isSuccess) return@withContext null
                psRes.out.any { line ->
                    line.trim().endsWith(" $packageName") || line.contains("\t$packageName")
                }
            } catch (_: Throwable) {
                null
            }
        }
}
