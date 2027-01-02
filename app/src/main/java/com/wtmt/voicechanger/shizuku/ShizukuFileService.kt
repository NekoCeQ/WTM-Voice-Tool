package com.wtmt.voicechanger.shizuku

import android.annotation.SuppressLint
import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.annotation.Keep
import com.wtmt.voicechanger.storage.PathSafetyGuard
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

@Keep
class ShizukuFileService : IFileService.Stub {

    companion object {
        private const val MAX_SCAN_DEPTH = 8
        private const val MAX_SCAN_ENTRIES = 20_000
    }

    @Keep
    constructor() : super()

    @Keep
    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context) : super()

    @Volatile
    private var allowedPackageName: String? = null

    private fun requireAllowedPackage(): String? =
        allowedPackageName?.takeIf { PathSafetyGuard.isValidAndroidPackageName(it) }

    override fun setAllowedPackage(packageName: String?) {
        allowedPackageName = packageName?.trim()?.takeIf { PathSafetyGuard.isValidAndroidPackageName(it) }
    }

    override fun destroy() {
        exitProcess(0)
    }

    override fun exists(path: String): Boolean {
        val pkg = requireAllowedPackage() ?: return false
        return try {
            val f = PathSafetyGuard.resolveSafePrivilegedFile(
                path,
                rejectSymlinkTarget = true,
                expectedPackageName = pkg
            ).getOrNull() ?: return false
            f.exists()
        } catch (_: Throwable) {
            false
        }
    }

    override fun isDirectory(path: String): Boolean {
        val pkg = requireAllowedPackage() ?: return false
        return try {
            val f = PathSafetyGuard.resolveSafePrivilegedFile(
                path,
                rejectSymlinkTarget = true,
                expectedPackageName = pkg
            ).getOrNull() ?: return false
            f.isDirectory
        } catch (_: Throwable) {
            false
        }
    }

    override fun mkdirs(path: String): Boolean {
        val pkg = requireAllowedPackage() ?: return false
        return try {
            val f = PathSafetyGuard.resolveSafePrivilegedFile(
                path,
                rejectSymlinkTarget = true,
                expectedPackageName = pkg
            ).getOrNull()
                ?: return false
            f.exists() && f.isDirectory || f.mkdirs()
        } catch (_: Throwable) {
            false
        }
    }

    override fun listFilesJson(dirPath: String, recursive: Boolean): String {
        val pkg = requireAllowedPackage() ?: return "__ERR__安全拦截：未设置允许访问的游戏包名"
        val array = JSONArray()
        try {
            val root = PathSafetyGuard.resolveSafePrivilegedFile(
                dirPath,
                expectedPackageName = pkg
            ).getOrNull()
                ?: return array.toString()
            if (!root.exists() || !root.isDirectory) return array.toString()
            val rootPrefix = root.absolutePath.trimEnd('/') + "/"
            var entryCount = 0

            fun walk(dir: File, depth: Int): String? {
                val children = dir.listFiles() ?: return null
                for (child in children) {
                    val abs = child.absolutePath
                    val rel = if (abs.startsWith(rootPrefix)) {
                        abs.removePrefix(rootPrefix)
                    } else {
                        child.name
                    }
                    if (++entryCount > MAX_SCAN_ENTRIES) {
                        return "__ERR__安全熔断：目录扫描条目超过上限 ($MAX_SCAN_ENTRIES)"
                    }
                    val isSymlink = runCatching { Files.isSymbolicLink(child.toPath()) }.getOrDefault(false)
                    val obj = JSONObject()
                    obj.put("relativePath", rel)
                    obj.put("absolutePath", abs)
                    obj.put("name", child.name)
                    obj.put("size", if (child.isFile && !isSymlink) child.length() else 0L)
                    obj.put("lastModified", child.lastModified())
                    obj.put("isDirectory", child.isDirectory && !isSymlink)
                    array.put(obj)
                    if (recursive && child.isDirectory && !isSymlink) {
                        if (depth >= MAX_SCAN_DEPTH) {
                            return "__ERR__安全熔断：目录扫描深度超过上限 ($MAX_SCAN_DEPTH)"
                        }
                        val subErr = walk(child, depth + 1)
                        if (subErr != null) return subErr
                    }
                }
                return null
            }
            val walkErr = walk(root, 0)
            if (walkErr != null) return walkErr
        } catch (t: Throwable) {
            return "__ERR__目录扫描失败: ${t.message ?: t.javaClass.simpleName}"
        }
        return array.toString()
    }

    // UID 2000 无法 chown 给游戏 UID，o+r 为游戏进程跨 UID 读取音频文件所必需
    @SuppressLint("SetWorldReadable")
    override fun copyFromFd(srcFd: ParcelFileDescriptor?, destPath: String): Boolean {
        if (srcFd == null) return false
        val pkg = requireAllowedPackage() ?: return false
        var tmpFile: File? = null
        return try {
            val dest = PathSafetyGuard.resolveSafePrivilegedFile(
                destPath,
                rejectSymlinkTarget = true,
                expectedPackageName = pkg
            ).getOrNull()
                ?: return false
            dest.parentFile?.let { parent ->
                if (!parent.exists()) parent.mkdirs()
            }
            val tmp = File(dest.parentFile, ".tmp_wtmt_${System.nanoTime()}_${dest.name}")
            tmpFile = tmp
            srcFd.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { input ->
                    FileOutputStream(tmp).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                        }
                        output.fd.sync()
                    }
                }
            }
            tmp.setReadable(true, false)
            if (!tmp.renameTo(dest)) {
                // Fallback direct copy if rename across mount boundary fails
                FileInputStream(tmp).use { input ->
                    FileOutputStream(dest).use { output ->
                        input.copyTo(output, 64 * 1024)
                        output.fd.sync()
                    }
                }
                tmp.delete()
            }
            tmpFile = null
            dest.setReadable(true, false)
            true
        } catch (_: Throwable) {
            runCatching { tmpFile?.delete() }
            false
        }
    }

    override fun copyToFd(srcPath: String, destFd: ParcelFileDescriptor?): Boolean {
        if (destFd == null) return false
        val pkg = requireAllowedPackage() ?: return false
        return try {
            val src = PathSafetyGuard.resolveSafePrivilegedFile(
                srcPath,
                rejectSymlinkTarget = true,
                expectedPackageName = pkg
            ).getOrNull()
                ?: return false
            if (!src.exists() || !src.isFile) return false
            destFd.use { pfd ->
                FileInputStream(src).use { input ->
                    FileOutputStream(pfd.fileDescriptor).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                        }
                        output.fd.sync()
                    }
                }
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    override fun deletePath(path: String): Boolean {
        val pkg = requireAllowedPackage() ?: return false
        return try {
            val f = PathSafetyGuard.resolveSafePrivilegedFile(
                path,
                rejectSymlinkTarget = true,
                expectedPackageName = pkg
            ).getOrNull()
                ?: return false
            if (!f.exists()) return true
            if (Files.isSymbolicLink(f.toPath()) || f.isDirectory) return false
            f.delete()
        } catch (_: Throwable) {
            false
        }
    }

    override fun sha256(path: String): String {
        val pkg = requireAllowedPackage() ?: return ""
        return try {
            val f = PathSafetyGuard.resolveSafePrivilegedFile(
                path,
                rejectSymlinkTarget = true,
                expectedPackageName = pkg
            ).getOrNull() ?: return ""
            if (!f.exists() || !f.isFile) return ""
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(f).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Throwable) {
            ""
        }
    }

    override fun fileSize(path: String): Long {
        val pkg = requireAllowedPackage() ?: return -1L
        return try {
            val f = PathSafetyGuard.resolveSafePrivilegedFile(
                path,
                rejectSymlinkTarget = true,
                expectedPackageName = pkg
            ).getOrNull() ?: return -1L
            if (f.exists() && f.isFile) f.length() else -1L
        } catch (_: Throwable) {
            -1L
        }
    }

    private fun runProcessBounded(vararg cmd: String): Pair<Int, String>? {
        var proc: Process? = null
        return try {
            proc = ProcessBuilder(*cmd).redirectErrorStream(true).start()
            runCatching { proc.outputStream.close() }
            val out = proc.inputStream.bufferedReader().use { it.readText() }
            val finished = proc.waitFor(3, TimeUnit.SECONDS)
            if (finished) proc.exitValue() to out else null
        } catch (_: Throwable) {
            null
        } finally {
            proc?.let { p ->
                runCatching { p.inputStream.close() }
                runCatching { p.outputStream.close() }
                runCatching { p.errorStream.close() }
                if (p.isAlive) {
                    runCatching { p.destroyForcibly() }
                }
            }
        }
    }

    override fun isProcessRunning(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return try {
            val pidofRes = runProcessBounded("pidof", packageName)
            if (pidofRes != null && pidofRes.first == 0 && pidofRes.second.trim().isNotEmpty()) {
                return true
            }

            val psRes = runProcessBounded("ps", "-A") ?: return false
            psRes.second.lineSequence().any { line ->
                line.trim().endsWith(" $packageName") || line.contains("\t$packageName")
            }
        } catch (_: Throwable) {
            false
        }
    }
}
