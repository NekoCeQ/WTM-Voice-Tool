package com.wtmt.voicechanger.storage

import android.os.Process
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class RootStorageProvider : StorageProvider {

    override val mode: AccessMode = AccessMode.ROOT

    private fun quote(path: String): String {
        return "'" + path.replace("'", "'\\''") + "'"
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
        Shell.cmd("[ -e ${quote(path)} ]").exec().isSuccess
    }

    override suspend fun listFiles(dirPath: String, recursive: Boolean): Result<List<GameFileEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanRoot = dirPath.trimEnd('/')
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
                val res = Shell.cmd(cmd).exec()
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
                val destParent = File(gameDestPath).parent ?: error("无效目标路径: $gameDestPath")
                val tmpPath = "$destParent/.tmp_wtmt_${System.nanoTime()}"
                val cmd = """
                    mkdir -p ${quote(destParent)} &&
                    cp -f ${quote(localSource.absolutePath)} ${quote(tmpPath)} &&
                    chmod 0664 ${quote(tmpPath)} &&
                    (chown --reference=${quote(destParent)} ${quote(tmpPath)} 2>/dev/null || true) &&
                    (restorecon ${quote(tmpPath)} 2>/dev/null || true) &&
                    mv -f ${quote(tmpPath)} ${quote(gameDestPath)}
                """.trimIndent()
                val res = Shell.cmd(cmd).exec()
                if (!res.isSuccess) {
                    Shell.cmd("rm -f ${quote(tmpPath)}").exec()
                    error("Root 写入失败 (code=${res.code}): ${res.err.joinToString("\n")}")
                }
            }
        }

    override suspend fun copyFromGame(gameSourcePath: String, localDest: File): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                localDest.parentFile?.mkdirs()
                val uid = Process.myUid()
                val cmd = """
                    cp -f ${quote(gameSourcePath)} ${quote(localDest.absolutePath)} &&
                    chown $uid:$uid ${quote(localDest.absolutePath)} 2>/dev/null;
                    chmod 0644 ${quote(localDest.absolutePath)}
                """.trimIndent()
                val res = Shell.cmd(cmd).exec()
                if (!res.isSuccess || !localDest.exists()) {
                    error("Root 读取失败 (code=${res.code}): ${res.err.joinToString("\n")}")
                }
            }
        }

    override suspend fun deleteGameFile(gamePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = gamePath.trim()
                require(trimmed.startsWith("/") && trimmed.length > 4 && !trimmed.contains("..")) {
                    "安全拦截：拒绝删除非法路径 $gamePath"
                }
                val res = Shell.cmd("rm -f ${quote(trimmed)}").exec()
                if (!res.isSuccess) {
                    error("Root 删除失败 (code=${res.code}): ${res.err.joinToString("\n")}")
                }
            }
        }

    override suspend fun ensureDirectory(dirPath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val res = Shell.cmd("mkdir -p ${quote(dirPath)}").exec()
                if (!res.isSuccess) {
                    error("Root 创建目录失败: ${res.err.joinToString("\n")}")
                }
            }
        }

    override suspend fun computeSha256(gamePath: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val res = Shell.cmd("sha256sum ${quote(gamePath)}").exec()
                if (!res.isSuccess || res.out.isEmpty()) {
                    error("计算 SHA-256 失败: ${res.err.joinToString("\n")}")
                }
                res.out.first().trim().substringBefore(' ').lowercase()
            }
        }

    override suspend fun isProcessRunning(packageName: String): Boolean =
        withContext(Dispatchers.IO) {
            val res = Shell.cmd("pidof ${quote(packageName)}").exec()
            res.isSuccess && res.out.any { it.trim().isNotEmpty() }
        }
}
