package com.wtmt.voicechanger.storage

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

class SafStorageProvider(
    private val context: Context,
    private val treeUriProvider: () -> String?,
    private val gameRootPathProvider: () -> String
) : StorageProvider {

    override val mode: AccessMode = AccessMode.SAF

    private fun getRootDoc(): DocumentFile? {
        val uriStr = treeUriProvider() ?: return null
        val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return null
        val doc = DocumentFile.fromTreeUri(context, uri)
        return if (doc != null && doc.exists() && doc.canRead()) doc else null
    }

    private fun toRelativeSegments(fullPath: String): List<String> {
        val root = gameRootPathProvider().trimEnd('/')
        val rel = when {
            fullPath == root -> ""
            fullPath.startsWith("$root/") -> fullPath.removePrefix("$root/")
            else -> fullPath.trimStart('/')
        }
        return rel.split('/').filter { it.isNotBlank() }
    }

    private fun resolveDoc(fullPath: String, createDirs: Boolean = false): DocumentFile? {
        var current = getRootDoc() ?: return null
        val segments = toRelativeSegments(fullPath)
        for (segment in segments) {
            var next = current.findFile(segment)
            if (next == null) {
                if (createDirs) {
                    next = current.createDirectory(segment)
                }
                if (next == null) return null
            }
            current = next
        }
        return current
    }

    override suspend fun checkAvailability(targetDir: String): ProviderStatus =
        withContext(Dispatchers.IO) {
            if (isRestrictedByOs()) {
                return@withContext ProviderStatus(
                    mode = mode,
                    state = ProviderState.UNAVAILABLE,
                    message = "Android 13 及以上系统已限制 SAF 访问 Android/data 目录，请改用内置无线 ADB、Shizuku 或 Root"
                )
            }
            val uriStr = treeUriProvider()
            val doc = getRootDoc()
            if (uriStr == null || doc == null) {
                ProviderStatus(
                    mode = mode,
                    state = ProviderState.PERMISSION_REQUIRED,
                    message = "尚未授权 SAF 目录（Android 13+ 部分系统限制 Android/data，建议使用 Root 或内置无线 ADB）"
                )
            } else if (!doc.canWrite()) {
                ProviderStatus(
                    mode = mode,
                    state = ProviderState.PERMISSION_REQUIRED,
                    message = "SAF 目录仅可读不可写，请重新授权"
                )
            } else {
                val expectedPkg = Regex("/android/data/([^/]+)", RegexOption.IGNORE_CASE)
                    .find(targetDir)?.groupValues?.getOrNull(1)
                    ?: "com.gaijingames.wtm"
                val childNames = runCatching { doc.listFiles().mapNotNull { it.name } }.getOrDefault(emptyList())
                val safetyCheck = PathSafetyGuard.validateSafDirectory(
                    uriString = uriStr,
                    docName = doc.name,
                    topLevelChildNames = childNames,
                    expectedPackageName = expectedPkg
                )
                if (safetyCheck.isFailure) {
                    ProviderStatus(
                        mode = mode,
                        state = ProviderState.PERMISSION_REQUIRED,
                        message = safetyCheck.exceptionOrNull()?.message ?: "所选 SAF 目录未通过安全校验，请重新选择游戏 sound 目录"
                    )
                } else {
                    ProviderStatus(
                        mode = mode,
                        state = ProviderState.READY,
                        message = "SAF 目录已授权 (${doc.name ?: "sound"})"
                    )
                }
            }
        }

    override suspend fun exists(path: String): Boolean = withContext(Dispatchers.IO) {
        resolveDoc(path)?.exists() == true
    }

    override suspend fun listFiles(dirPath: String, recursive: Boolean): Result<List<GameFileEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val baseDoc = resolveDoc(dirPath) ?: error("SAF 未授权或目录不存在")
                val baseAbs = dirPath.trimEnd('/')
                val result = mutableListOf<GameFileEntry>()

                fun walk(doc: DocumentFile, prefix: String, depth: Int) {
                    if (depth > MAX_SCAN_DEPTH || result.size >= MAX_SCAN_ENTRIES) return
                    for (child in doc.listFiles()) {
                        if (result.size >= MAX_SCAN_ENTRIES) break
                        val name = child.name ?: continue
                        val rel = if (prefix.isEmpty()) name else "$prefix/$name"
                        result.add(
                            GameFileEntry(
                                relativePath = rel,
                                absolutePath = "$baseAbs/$rel",
                                name = name,
                                size = if (child.isFile) child.length() else 0L,
                                lastModified = child.lastModified(),
                                isDirectory = child.isDirectory
                            )
                        )
                        if (recursive && child.isDirectory && depth < MAX_SCAN_DEPTH) {
                            walk(child, rel, depth + 1)
                        }
                    }
                }
                walk(baseDoc, "", 0)
                result.sortedWith(compareBy<GameFileEntry> { !it.isDirectory }.thenBy { it.relativePath.lowercase() })
            }
        }

    override suspend fun copyToGame(localSource: File, gameDestPath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val segments = toRelativeSegments(gameDestPath)
                require(segments.isNotEmpty()) { "无效目标路径: $gameDestPath" }
                var dir = getRootDoc() ?: error("SAF 未授权")
                for (i in 0 until segments.lastIndex) {
                    val seg = segments[i]
                    dir = dir.findFile(seg) ?: dir.createDirectory(seg)
                        ?: error("SAF 无法创建目录: $seg")
                }
                val fileName = segments.last()
                val existing = dir.findFile(fileName)
                val targetDoc = existing ?: dir.createFile("application/octet-stream", fileName)
                    ?: error("SAF 无法创建文件: $fileName")
                val outStream = context.contentResolver.openOutputStream(targetDoc.uri, "wt")
                    ?: error("SAF 无法打开输出流: $fileName")
                outStream.use { out ->
                    FileInputStream(localSource).use { input ->
                        input.copyTo(out, 64 * 1024)
                    }
                }
                Unit
            }
        }

    override suspend fun copyFromGame(gameSourcePath: String, localDest: File): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val doc = resolveDoc(gameSourcePath) ?: error("SAF 找不到文件: $gameSourcePath")
                localDest.parentFile?.mkdirs()
                val tmpLocal = File(localDest.parentFile, ".tmp_saf_get_${System.nanoTime()}_${localDest.name}")
                try {
                    val input = context.contentResolver.openInputStream(doc.uri)
                        ?: error("SAF 无法打开输入流")
                    input.use { ins ->
                        FileOutputStream(tmpLocal).use { out ->
                            ins.copyTo(out, 64 * 1024)
                            out.flush()
                            runCatching { out.fd.sync() }
                        }
                    }
                    if (!tmpLocal.renameTo(localDest)) {
                        tmpLocal.copyTo(localDest, overwrite = true)
                        tmpLocal.delete()
                    }
                } catch (t: Throwable) {
                    runCatching { tmpLocal.delete() }
                    throw t
                }
                Unit
            }
        }

    override suspend fun deleteGameFile(gamePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val doc = resolveDoc(gamePath) ?: return@runCatching
                if (!doc.delete()) error("SAF 删除失败: $gamePath")
            }
        }

    override suspend fun ensureDirectory(dirPath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (resolveDoc(dirPath, createDirs = true) == null) {
                    error("SAF 创建目录失败: $dirPath")
                }
            }
        }

    override suspend fun computeSha256(gamePath: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val doc = resolveDoc(gamePath) ?: error("SAF 找不到文件: $gamePath")
                val digest = MessageDigest.getInstance("SHA-256")
                val input = context.contentResolver.openInputStream(doc.uri)
                    ?: error("SAF 无法读取文件")
                input.use { ins ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = ins.read(buf)
                        if (read <= 0) break
                        digest.update(buf, 0, read)
                    }
                }
                digest.digest().joinToString("") { "%02x".format(it) }
            }
        }

    companion object {
        private const val MAX_SCAN_DEPTH = 8
        private const val MAX_SCAN_ENTRIES = 20_000

        fun isRestrictedByOs(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    }
}
