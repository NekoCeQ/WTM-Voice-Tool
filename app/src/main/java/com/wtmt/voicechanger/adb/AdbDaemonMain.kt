package com.wtmt.voicechanger.adb

import android.annotation.SuppressLint
import androidx.annotation.Keep
import com.wtmt.voicechanger.storage.PathSafetyGuard
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

internal object AdbDaemonProtocol {
    const val MAGIC = 0x57544D54 // "WTMT"
    const val DEFAULT_PORT = 41937
    const val MAX_TRANSFER_FILE_BYTES: Long = 2L * 1024L * 1024L * 1024L // 2 GB

    const val CMD_PING = "PING"
    const val CMD_EXISTS = "EXISTS"
    const val CMD_MKDIRS = "MKDIRS"
    const val CMD_LIST = "LIST"
    const val CMD_PUT_FILE = "PUT_FILE"
    const val CMD_GET_FILE = "GET_FILE"
    const val CMD_DELETE = "DELETE"
    const val CMD_SHA256 = "SHA256"
    const val CMD_IS_RUNNING = "IS_RUNNING"
    const val CMD_SHUTDOWN = "SHUTDOWN"

    fun writeString(out: DataOutputStream, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        out.writeInt(bytes.size)
        if (bytes.isNotEmpty()) {
            out.write(bytes)
        }
    }

    fun readString(input: DataInputStream, maxBytes: Int = 16 * 1024 * 1024): String {
        val len = input.readInt()
        require(len in 0..maxBytes) { "Invalid string length: $len" }
        if (len == 0) return ""
        val buf = ByteArray(len)
        input.readFully(buf)
        return String(buf, Charsets.UTF_8)
    }
}

/**
 * Lightweight standalone TCP loopback server executed under ADB shell (UID 2000) via app_process.
 * Once launched via Wireless Debugging, it stays alive independently even after Wireless Debugging
 * and Wi-Fi are turned off.
 */
class AdbDaemonServer(
    requestedPort: Int,
    private val secretToken: String,
    private val daemonVersion: Int = 1,
    private val allowedRoots: List<String>? = null,
    private val allowedPackageName: String? = null,
    private val onShutdownRequested: (() -> Unit)? = null
) {
    private val effectiveExpectedPackage: String?
        get() = if (allowedRoots == null) allowedPackageName else null
    private val running = AtomicBoolean(false)
    private val pool = ThreadPoolExecutor(
        2,
        8,
        60L,
        TimeUnit.SECONDS,
        LinkedBlockingQueue(32)
    ).apply { allowCoreThreadTimeOut(true) }
    private val serverSocket: ServerSocket = ServerSocket().apply {
        reuseAddress = true
        bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), requestedPort), 32)
    }

    val boundPort: Int
        get() = serverSocket.localPort

    fun serveLoop() {
        running.set(true)
        while (running.get() && !serverSocket.isClosed) {
            val client = try {
                serverSocket.accept()
            } catch (_: Throwable) {
                if (!running.get()) break
                continue
            }
            try {
                pool.execute { handleClient(client) }
            } catch (_: RejectedExecutionException) {
                runCatching { client.close() }
            }
        }
    }

    fun startAsync(): Thread {
        val t = Thread({ serveLoop() }, "wtmt-adb-daemon-accept")
        t.isDaemon = true
        t.start()
        return t
    }

    fun stop() {
        if (running.compareAndSet(true, false)) {
            runCatching { serverSocket.close() }
            runCatching { pool.shutdownNow() }
        } else {
            runCatching { serverSocket.close() }
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 60_000
            val input = DataInputStream(BufferedInputStream(s.getInputStream(), 64 * 1024))
            val out = DataOutputStream(BufferedOutputStream(s.getOutputStream(), 64 * 1024))
            try {
                val magic = input.readInt()
                if (magic != AdbDaemonProtocol.MAGIC) {
                    return
                }

                val token = AdbDaemonProtocol.readString(input, maxBytes = 1024)
                if (!MessageDigest.isEqual(token.toByteArray(Charsets.UTF_8), secretToken.toByteArray(Charsets.UTF_8))) {
                    out.writeBoolean(false)
                    AdbDaemonProtocol.writeString(out, "unauthorized")
                    out.flush()
                    return
                }

                val cmd = AdbDaemonProtocol.readString(input, maxBytes = 128)
                val argCount = input.readInt()
                if (argCount !in 0..8) {
                    out.writeBoolean(false)
                    AdbDaemonProtocol.writeString(out, "invalid args")
                    out.flush()
                    return
                }
                val args = Array(argCount) { AdbDaemonProtocol.readString(input, maxBytes = 65536) }

                when (cmd) {
                    AdbDaemonProtocol.CMD_PING -> {
                        val uid = runCatching { android.os.Process.myUid() }.getOrDefault(-1)
                        val pingPayload = if (!allowedPackageName.isNullOrBlank()) {
                            "uid=$uid,ver=$daemonVersion,pkg=$allowedPackageName"
                        } else {
                            "uid=$uid,ver=$daemonVersion"
                        }
                        out.writeBoolean(true)
                        AdbDaemonProtocol.writeString(out, pingPayload)
                        out.flush()
                    }

                    AdbDaemonProtocol.CMD_EXISTS -> {
                        val path = args.getOrNull(0).orEmpty()
                        val safe = PathSafetyGuard.resolveSafePrivilegedFile(
                            path,
                            allowedRoots = allowedRoots,
                            rejectSymlinkTarget = true,
                            expectedPackageName = effectiveExpectedPackage
                        ).getOrNull()
                        val exists = safe != null && runCatching { safe.exists() }.getOrDefault(false)
                        out.writeBoolean(true)
                        AdbDaemonProtocol.writeString(out, if (exists) "1" else "0")
                        out.flush()
                    }

                    AdbDaemonProtocol.CMD_MKDIRS -> {
                        val path = args.getOrNull(0).orEmpty()
                        val safeRes = PathSafetyGuard.resolveSafePrivilegedFile(
                            path,
                            allowedRoots = allowedRoots,
                            rejectSymlinkTarget = true,
                            expectedPackageName = effectiveExpectedPackage
                        )
                        if (safeRes.isFailure) {
                            out.writeBoolean(false)
                            AdbDaemonProtocol.writeString(
                                out,
                                safeRes.exceptionOrNull()?.message ?: "forbidden path"
                            )
                        } else {
                            val f = safeRes.getOrThrow()
                            val ok = (f.exists() && f.isDirectory) || f.mkdirs()
                            out.writeBoolean(ok)
                            if (ok) {
                                AdbDaemonProtocol.writeString(out, "ok")
                            } else {
                                val uid = runCatching { android.os.Process.myUid() }.getOrDefault(-1)
                                AdbDaemonProtocol.writeString(
                                    out,
                                    "mkdirs failed (path=${f.path}, exists=${f.exists()}, isDir=${f.isDirectory}, parentExists=${f.parentFile?.exists() == true}, uid=$uid)"
                                )
                            }
                        }
                        out.flush()
                    }

                    AdbDaemonProtocol.CMD_LIST -> {
                        val dirPath = args.getOrNull(0).orEmpty()
                        val recursive = args.getOrNull(1) == "1"
                        val safe = PathSafetyGuard.resolveSafePrivilegedFile(
                            dirPath,
                            allowedRoots = allowedRoots,
                            expectedPackageName = effectiveExpectedPackage
                        )
                        if (safe.isFailure) {
                            out.writeBoolean(false)
                            AdbDaemonProtocol.writeString(out, safe.exceptionOrNull()?.message ?: "forbidden path")
                            out.flush()
                        } else {
                            val listRes = runCatching { listFilesJson(safe.getOrThrow().path, recursive) }
                            if (listRes.isSuccess) {
                                out.writeBoolean(true)
                                AdbDaemonProtocol.writeString(out, listRes.getOrThrow())
                            } else {
                                out.writeBoolean(false)
                                AdbDaemonProtocol.writeString(out, listRes.exceptionOrNull()?.message ?: "list failed")
                            }
                            out.flush()
                        }
                    }

                    AdbDaemonProtocol.CMD_PUT_FILE -> {
                        val destPath = args.getOrNull(0).orEmpty()
                        val size = input.readLong()
                        val res = receiveFile(input, destPath, size)
                        out.writeBoolean(res.first)
                        AdbDaemonProtocol.writeString(out, res.second)
                        out.flush()
                    }

                    AdbDaemonProtocol.CMD_GET_FILE -> {
                        val srcPath = args.getOrNull(0).orEmpty()
                        val safeRes = PathSafetyGuard.resolveSafePrivilegedFile(
                            srcPath,
                            allowedRoots = allowedRoots,
                            rejectSymlinkTarget = true,
                            expectedPackageName = effectiveExpectedPackage
                        )
                        val src = safeRes.getOrNull()
                        if (src == null) {
                            out.writeBoolean(false)
                            AdbDaemonProtocol.writeString(out, safeRes.exceptionOrNull()?.message ?: "forbidden path")
                            out.flush()
                        } else if (!src.exists() || !src.isFile) {
                            out.writeBoolean(false)
                            AdbDaemonProtocol.writeString(out, "file not found: $srcPath")
                            out.flush()
                        } else {
                            val len = src.length()
                            if (len !in 0L..AdbDaemonProtocol.MAX_TRANSFER_FILE_BYTES) {
                                out.writeBoolean(false)
                                AdbDaemonProtocol.writeString(out, "file too large ($len)")
                                out.flush()
                            } else {
                                out.writeBoolean(true)
                                AdbDaemonProtocol.writeString(out, "ok")
                                out.writeLong(len)
                                FileInputStream(src).use { fis ->
                                    val buf = ByteArray(64 * 1024)
                                    var remaining = len
                                    while (remaining > 0L) {
                                        val toRead = minOf(buf.size.toLong(), remaining).toInt()
                                        val r = fis.read(buf, 0, toRead)
                                        if (r <= 0) break
                                        out.write(buf, 0, r)
                                        remaining -= r
                                    }
                                }
                                out.flush()
                            }
                        }
                    }

                    AdbDaemonProtocol.CMD_DELETE -> {
                        val target = args.getOrNull(0).orEmpty().trim()
                        val safeRes = PathSafetyGuard.resolveSafePrivilegedFile(
                            target,
                            allowedRoots = allowedRoots,
                            rejectSymlinkTarget = true,
                            expectedPackageName = effectiveExpectedPackage
                        )
                        val f = safeRes.getOrNull()
                        val ok = if (f != null && f.isAbsolute) {
                            runCatching {
                                if (!f.exists()) true
                                else if (!Files.isSymbolicLink(f.toPath()) && f.isFile) f.delete()
                                else false
                            }.getOrDefault(false)
                        } else {
                            false
                        }
                        out.writeBoolean(ok)
                        AdbDaemonProtocol.writeString(
                            out,
                            if (ok) "ok" else (safeRes.exceptionOrNull()?.message ?: "delete failed")
                        )
                        out.flush()
                    }

                    AdbDaemonProtocol.CMD_SHA256 -> {
                        val path = args.getOrNull(0).orEmpty()
                        val safeRes = PathSafetyGuard.resolveSafePrivilegedFile(
                            path,
                            allowedRoots = allowedRoots,
                            rejectSymlinkTarget = true,
                            expectedPackageName = effectiveExpectedPackage
                        )
                        val safeFile = safeRes.getOrNull()
                        val hash = if (safeFile != null) computeSha256(safeFile.path) else ""
                        out.writeBoolean(hash.isNotBlank())
                        AdbDaemonProtocol.writeString(
                            out,
                            hash.ifBlank { safeRes.exceptionOrNull()?.message ?: "sha256 failed" }
                        )
                        out.flush()
                    }

                    AdbDaemonProtocol.CMD_IS_RUNNING -> {
                        val pkg = args.getOrNull(0).orEmpty()
                        val active = isProcessRunning(pkg)
                        out.writeBoolean(true)
                        AdbDaemonProtocol.writeString(out, if (active) "1" else "0")
                        out.flush()
                    }

                    AdbDaemonProtocol.CMD_SHUTDOWN -> {
                        out.writeBoolean(true)
                        AdbDaemonProtocol.writeString(out, "bye")
                        out.flush()
                        stop()
                        onShutdownRequested?.invoke()
                    }

                    else -> {
                        out.writeBoolean(false)
                        AdbDaemonProtocol.writeString(out, "unknown cmd: $cmd")
                        out.flush()
                    }
                }
            } catch (e: Throwable) {
                runCatching {
                    out.writeBoolean(false)
                    AdbDaemonProtocol.writeString(out, e.message ?: "daemon error")
                    out.flush()
                }
            }
        }
    }

    private fun drainInput(input: DataInputStream, size: Long) {
        // Drain incoming stream bytes so client doesn't hit broken pipe before reading our error reply
        var remaining = size
        val drainBuf = ByteArray(16 * 1024)
        while (remaining > 0L) {
            val r = runCatching { input.read(drainBuf, 0, minOf(drainBuf.size.toLong(), remaining).toInt()) }
                .getOrDefault(-1)
            if (r <= 0) break
            remaining -= r
        }
    }

    // UID 2000 无法 chown 给游戏 UID，o+r 为游戏进程跨 UID 读取音频文件所必需
    @SuppressLint("SetWorldReadable")
    private fun receiveFile(input: DataInputStream, destPath: String, size: Long): Pair<Boolean, String> {
        if (destPath.isBlank() || size < 0L) return false to "invalid dest or size"
        if (size > AdbDaemonProtocol.MAX_TRANSFER_FILE_BYTES) return false to "file too large ($size)"
        val safeRes = PathSafetyGuard.resolveSafePrivilegedFile(
            destPath,
            allowedRoots = allowedRoots,
            rejectSymlinkTarget = true,
            expectedPackageName = effectiveExpectedPackage
        )
        val dest = safeRes.getOrElse { err ->
            drainInput(input, size)
            return false to (err.message ?: "forbidden path")
        }
        var tmpFile: File? = null
        return try {
            val parent = dest.parentFile
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                drainInput(input, size)
                val uid = runCatching { android.os.Process.myUid() }.getOrDefault(-1)
                return false to "mkdirs failed (path=${parent.path}, exists=${parent.exists()}, isDir=${parent.isDirectory}, uid=$uid)"
            }
            tmpFile = File(dest.parentFile, ".tmp_wtmt_${System.nanoTime()}_${dest.name}")
            FileOutputStream(tmpFile).use { fos ->
                val buf = ByteArray(64 * 1024)
                var remaining = size
                while (remaining > 0L) {
                    val toRead = minOf(buf.size.toLong(), remaining).toInt()
                    val r = input.read(buf, 0, toRead)
                    if (r <= 0) error("unexpected EOF while receiving file")
                    fos.write(buf, 0, r)
                    remaining -= r
                }
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            runCatching { tmpFile.setReadable(true, false) }
            if (!tmpFile.renameTo(dest)) {
                FileInputStream(tmpFile).use { fis ->
                    FileOutputStream(dest).use { fos ->
                        fis.copyTo(fos, 64 * 1024)
                        runCatching { fos.fd.sync() }
                    }
                }
                tmpFile.delete()
            }
            runCatching { dest.setReadable(true, false) }
            true to "ok"
        } catch (e: Throwable) {
            tmpFile?.delete()
            false to (e.message ?: "write failed")
        }
    }

    private fun listFilesJson(dirPath: String, recursive: Boolean): String {
        val maxScanDepth = 8
        val maxScanEntries = 20_000
        val sb = StringBuilder()
        sb.append('[')
        var first = true
        var entryCount = 0
        val root = File(dirPath)
        if (!root.exists() || !root.isDirectory) return "[]"
        val rootPrefix = root.absolutePath.trimEnd('/', '\\') + File.separator

        fun escapeJson(s: String): String {
            val out = StringBuilder(s.length + 8)
            for (ch in s) {
                when {
                    ch == '\\' -> out.append("\\\\")
                    ch == '"' -> out.append("\\\"")
                    ch == '\n' -> out.append("\\n")
                    ch == '\r' -> out.append("\\r")
                    ch == '\t' -> out.append("\\t")
                    ch.code < 0x20 -> out.append("\\u%04x".format(ch.code))
                    else -> out.append(ch)
                }
            }
            return out.toString()
        }

        fun walk(dir: File, depth: Int) {
            val children = dir.listFiles() ?: return
            for (child in children) {
                if (++entryCount > maxScanEntries) {
                    error("安全熔断：目录扫描条目超过上限 ($maxScanEntries)")
                }
                val isSymlink = runCatching { Files.isSymbolicLink(child.toPath()) }.getOrDefault(false)
                val abs = child.absolutePath
                val rel = if (abs.startsWith(rootPrefix)) {
                    abs.removePrefix(rootPrefix).replace('\\', '/')
                } else {
                    child.name
                }
                if (!first) sb.append(',')
                first = false
                sb.append("{\"relativePath\":\"").append(escapeJson(rel))
                    .append("\",\"absolutePath\":\"").append(escapeJson(abs.replace('\\', '/')))
                    .append("\",\"name\":\"").append(escapeJson(child.name))
                    .append("\",\"size\":").append(if (child.isFile && !isSymlink) child.length() else 0L)
                    .append(",\"lastModified\":").append(child.lastModified())
                    .append(",\"isDirectory\":").append(child.isDirectory && !isSymlink)
                    .append('}')
                if (recursive && child.isDirectory && !isSymlink) {
                    if (depth >= maxScanDepth) {
                        error("安全熔断：目录扫描深度超过上限 ($maxScanDepth)")
                    }
                    walk(child, depth + 1)
                }
            }
        }
        walk(root, 0)
        sb.append(']')
        return sb.toString()
    }

    private fun computeSha256(path: String): String {
        return try {
            val f = File(path)
            if (!f.exists() || !f.isFile) return ""
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(f).use { fis ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val r = fis.read(buf)
                    if (r <= 0) break
                    digest.update(buf, 0, r)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Throwable) {
            ""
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

    private fun isProcessRunning(packageName: String): Boolean {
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

@Keep
object AdbDaemonMain {
    @Keep
    @JvmStatic
    fun main(args: Array<String>) {
        val port = args.getOrNull(0)?.toIntOrNull() ?: AdbDaemonProtocol.DEFAULT_PORT
        val token = System.getenv("WTMT_DAEMON_TOKEN").orEmpty().ifBlank { args.getOrNull(1).orEmpty() }
        val version = System.getenv("WTMT_DAEMON_VER")?.toIntOrNull() ?: 1
        val allowedPkg = System.getenv("WTMT_ALLOWED_PKG")?.trim()?.takeIf { PathSafetyGuard.isValidAndroidPackageName(it) }
        if (token.isBlank()) {
            exitProcess(2)
        }
        try {
            val server = AdbDaemonServer(
                requestedPort = port,
                secretToken = token,
                daemonVersion = version,
                allowedPackageName = allowedPkg,
                onShutdownRequested = {
                    Thread {
                        Thread.sleep(80)
                        exitProcess(0)
                    }.start()
                }
            )
            server.serveLoop()
        } catch (_: Throwable) {
            exitProcess(1)
        }
    }
}
