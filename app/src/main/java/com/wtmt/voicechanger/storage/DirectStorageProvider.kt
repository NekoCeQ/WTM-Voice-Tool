package com.wtmt.voicechanger.storage

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

class DirectStorageProvider : StorageProvider {

    override val mode: AccessMode = AccessMode.DIRECT

    override suspend fun checkAvailability(targetDir: String): ProviderStatus =
        withContext(Dispatchers.IO) {
            val dir = File(targetDir)
            if (dir.exists() && dir.canRead() && dir.canWrite()) {
                ProviderStatus(
                    mode = mode,
                    state = ProviderState.READY,
                    message = "可直接读写游戏音频目录"
                )
            } else {
                ProviderStatus(
                    mode = mode,
                    state = ProviderState.UNAVAILABLE,
                    message = "Android 11+ 禁止直接访问 Android/data，请使用 Root 或 Shizuku"
                )
            }
        }

    override suspend fun exists(path: String): Boolean = withContext(Dispatchers.IO) {
        File(path).exists()
    }

    override suspend fun listFiles(dirPath: String, recursive: Boolean): Result<List<GameFileEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val root = File(dirPath)
                if (!root.exists() || !root.isDirectory) return@runCatching emptyList()
                val rootPrefix = root.absolutePath.trimEnd('/') + "/"
                val entries = mutableListOf<GameFileEntry>()

                fun walk(dir: File) {
                    val children = dir.listFiles() ?: return
                    for (child in children) {
                        val abs = child.absolutePath
                        entries.add(
                            GameFileEntry(
                                relativePath = abs.removePrefix(rootPrefix),
                                absolutePath = abs,
                                name = child.name,
                                size = if (child.isFile) child.length() else 0L,
                                lastModified = child.lastModified(),
                                isDirectory = child.isDirectory
                            )
                        )
                        if (recursive && child.isDirectory) walk(child)
                    }
                }
                walk(root)
                entries.sortedWith(compareBy<GameFileEntry> { !it.isDirectory }.thenBy { it.relativePath.lowercase() })
            }
        }

    override suspend fun copyToGame(localSource: File, gameDestPath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dest = File(gameDestPath)
                dest.parentFile?.mkdirs()
                FileInputStream(localSource).use { input ->
                    FileOutputStream(dest).use { output ->
                        input.copyTo(output, 64 * 1024)
                    }
                }
                Unit
            }
        }

    override suspend fun copyFromGame(gameSourcePath: String, localDest: File): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                localDest.parentFile?.mkdirs()
                FileInputStream(File(gameSourcePath)).use { input ->
                    FileOutputStream(localDest).use { output ->
                        input.copyTo(output, 64 * 1024)
                    }
                }
                Unit
            }
        }

    override suspend fun deleteGameFile(gamePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val f = File(gamePath)
                if (f.exists()) {
                    if (f.isDirectory) f.deleteRecursively() else f.delete()
                }
                Unit
            }
        }

    override suspend fun ensureDirectory(dirPath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(dirPath)
                if (!dir.exists() && !dir.mkdirs()) {
                    error("无法创建目录: $dirPath")
                }
            }
        }

    override suspend fun computeSha256(gamePath: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val digest = MessageDigest.getInstance("SHA-256")
                FileInputStream(File(gamePath)).use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        digest.update(buf, 0, read)
                    }
                }
                digest.digest().joinToString("") { "%02x".format(it) }
            }
        }
}
