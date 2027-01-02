package com.wtmt.voicechanger.adb

import com.wtmt.voicechanger.storage.GameFileEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

data class DaemonPingInfo(
    val uid: Int,
    val rawInfo: String,
    val version: Int = 1,
    val allowedPackage: String? = null
) {
    companion object {
        fun parse(raw: String): DaemonPingInfo {
            val uid = raw.substringAfter("uid=", "-1").substringBefore(',').toIntOrNull() ?: -1
            val ver = raw.substringAfter("ver=", "1").substringBefore(',').toIntOrNull() ?: 1
            val pkg = if (raw.contains("pkg=")) {
                raw.substringAfter("pkg=").substringBefore(',').trim().ifBlank { null }
            } else {
                null
            }
            return DaemonPingInfo(uid = uid, rawInfo = raw, version = ver, allowedPackage = pkg)
        }
    }
}

@Serializable
private data class WireFileEntry(
    val relativePath: String,
    val absolutePath: String,
    val name: String,
    val size: Long = 0L,
    val lastModified: Long = 0L,
    val isDirectory: Boolean = false
)

/**
 * Pure loopback TCP client talking to the standalone UID-2000 AdbDaemonServer.
 * Works completely offline without Wireless Debugging or Wi-Fi once activated.
 */
class AdbDaemonClient(
    private val portProvider: () -> Int,
    private val tokenProvider: () -> String
) {
    private val json = Json { ignoreUnknownKeys = true }
    private fun <T> withConnection(
        connectTimeoutMs: Int = 1200,
        soTimeoutMs: Int = 30_000,
        block: (DataInputStream, DataOutputStream) -> T
    ): T {
        val token = tokenProvider()
        require(token.isNotBlank()) { "内置无线 ADB 尚未激活" }
        val port = portProvider()
        Socket().use { socket ->
            try {
                socket.connect(InetSocketAddress("127.0.0.1", port), connectTimeoutMs)
            } catch (e: java.net.ConnectException) {
                throw IllegalStateException(
                    "内置无线 ADB 守护进程已断开，请返回 App「设置」重新激活（HyperOS 等机型请保持系统「无线调试」开关开启）",
                    e
                )
            } catch (e: java.net.SocketTimeoutException) {
                throw IllegalStateException(
                    "连接内置无线 ADB 守护进程超时，请返回 App「设置」重新激活",
                    e
                )
            }
            socket.soTimeout = soTimeoutMs
            val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), 64 * 1024))
            val input = DataInputStream(BufferedInputStream(socket.getInputStream(), 64 * 1024))
            return block(input, out)
        }
    }

    private fun writeHeader(out: DataOutputStream, cmd: String, vararg args: String) {
        out.writeInt(AdbDaemonProtocol.MAGIC)
        AdbDaemonProtocol.writeString(out, tokenProvider())
        AdbDaemonProtocol.writeString(out, cmd)
        out.writeInt(args.size)
        for (a in args) {
            AdbDaemonProtocol.writeString(out, a)
        }
    }

    fun ping(timeoutMs: Int = 800): DaemonPingInfo? {
        if (tokenProvider().isBlank()) return null
        return runCatching {
            withConnection(connectTimeoutMs = timeoutMs, soTimeoutMs = timeoutMs) { input, out ->
                writeHeader(out, AdbDaemonProtocol.CMD_PING)
                out.flush()
                val ok = input.readBoolean()
                val msg = AdbDaemonProtocol.readString(input)
                if (!ok) return@withConnection null
                DaemonPingInfo.parse(msg)
            }
        }.getOrNull()
    }

    fun exists(path: String): Boolean {
        return runCatching {
            withConnection { input, out ->
                writeHeader(out, AdbDaemonProtocol.CMD_EXISTS, path)
                out.flush()
                val ok = input.readBoolean()
                val msg = AdbDaemonProtocol.readString(input)
                ok && msg == "1"
            }
        }.getOrDefault(false)
    }

    fun mkdirs(path: String): Result<Unit> = runCatching {
        withConnection { input, out ->
            writeHeader(out, AdbDaemonProtocol.CMD_MKDIRS, path)
            out.flush()
            val ok = input.readBoolean()
            val msg = AdbDaemonProtocol.readString(input)
            if (!ok) {
                if (msg.contains("mkdirs failed")) {
                    error("无线 ADB 无法访问或创建游戏音频目录（可能是系统限制了 ADB 访问 Android/data、游戏未完成资源下载，或游戏装在分身/虚拟空间中）。详情: $msg")
                } else {
                    error("无线 ADB 创建目录失败: $msg")
                }
            }
        }
    }

    fun listFiles(dirPath: String, recursive: Boolean): Result<List<GameFileEntry>> = runCatching {
        withConnection { input, out ->
            writeHeader(out, AdbDaemonProtocol.CMD_LIST, dirPath, if (recursive) "1" else "0")
            out.flush()
            val ok = input.readBoolean()
            val jsonStr = AdbDaemonProtocol.readString(input)
            if (!ok) error("无线 ADB 扫描目录失败: $jsonStr")
            val parsed = json.decodeFromString<List<WireFileEntry>>(jsonStr)
            parsed.map { e ->
                GameFileEntry(
                    relativePath = e.relativePath,
                    absolutePath = e.absolutePath,
                    name = e.name,
                    size = e.size,
                    lastModified = e.lastModified,
                    isDirectory = e.isDirectory
                )
            }.sortedWith(compareBy<GameFileEntry> { !it.isDirectory }.thenBy { it.relativePath.lowercase() })
        }
    }

    fun putFile(localSource: File, gameDestPath: String): Result<Unit> = runCatching {
        require(localSource.exists() && localSource.isFile) { "本地源文件不存在: ${localSource.absolutePath}" }
        val size = localSource.length()
        require(size in 0L..AdbDaemonProtocol.MAX_TRANSFER_FILE_BYTES) {
            "文件大小超过无线 ADB 2 GB 安全传输上限 ($size)"
        }
        withConnection(soTimeoutMs = 120_000) { input, out ->
            writeHeader(out, AdbDaemonProtocol.CMD_PUT_FILE, gameDestPath)
            out.writeLong(size)
            var writeError: IOException? = null
            try {
                FileInputStream(localSource).use { fis ->
                    val buf = ByteArray(64 * 1024)
                    var remaining = size
                    while (remaining > 0L) {
                        val toRead = minOf(buf.size.toLong(), remaining).toInt()
                        val r = fis.read(buf, 0, toRead)
                        if (r <= 0) error("本地源文件读取中断（剩余 $remaining 字节）")
                        out.write(buf, 0, r)
                        remaining -= r
                    }
                }
                out.flush()
            } catch (io: IOException) {
                writeError = io
            }
            if (writeError != null) {
                val reply = runCatching {
                    val ok = input.readBoolean()
                    val msg = AdbDaemonProtocol.readString(input)
                    ok to msg
                }.getOrNull()
                if (reply != null && !reply.first) {
                    error("无线 ADB 写入失败: ${reply.second}")
                }
                throw writeError
            }
            val ok = input.readBoolean()
            val msg = AdbDaemonProtocol.readString(input)
            if (!ok) error("无线 ADB 写入失败: $msg")
        }
    }

    fun getFile(gameSourcePath: String, localDest: File): Result<Unit> = runCatching {
        localDest.parentFile?.mkdirs()
        val tmp = File(localDest.parentFile, ".tmp_adb_get_${System.nanoTime()}_${localDest.name}")
        try {
            withConnection(soTimeoutMs = 120_000) { input, out ->
                writeHeader(out, AdbDaemonProtocol.CMD_GET_FILE, gameSourcePath)
                out.flush()
                val ok = input.readBoolean()
                val msg = AdbDaemonProtocol.readString(input)
                if (!ok) error("无线 ADB 读取失败: $msg")
                val size = input.readLong()
                require(size in 0L..AdbDaemonProtocol.MAX_TRANSFER_FILE_BYTES) {
                    "无线 ADB 返回文件大小异常 ($size)"
                }
                FileOutputStream(tmp).use { fos ->
                    val buf = ByteArray(64 * 1024)
                    var remaining = size
                    while (remaining > 0L) {
                        val toRead = minOf(buf.size.toLong(), remaining).toInt()
                        val r = input.read(buf, 0, toRead)
                        if (r <= 0) error("无线 ADB 读取中断")
                        fos.write(buf, 0, r)
                        remaining -= r
                    }
                    require(remaining == 0L) { "无线 ADB 读取文件不完整 (剩余 $remaining B)" }
                    fos.flush()
                }
            }
            if (!tmp.renameTo(localDest)) {
                tmp.copyTo(localDest, overwrite = true)
                tmp.delete()
            }
        } catch (e: Throwable) {
            tmp.delete()
            throw e
        }
    }

    fun deletePath(gamePath: String): Result<Unit> = runCatching {
        withConnection { input, out ->
            writeHeader(out, AdbDaemonProtocol.CMD_DELETE, gamePath)
            out.flush()
            val ok = input.readBoolean()
            val msg = AdbDaemonProtocol.readString(input)
            if (!ok) error("无线 ADB 删除失败: $msg")
        }
    }

    fun sha256(gamePath: String): Result<String> = runCatching {
        withConnection(soTimeoutMs = 60_000) { input, out ->
            writeHeader(out, AdbDaemonProtocol.CMD_SHA256, gamePath)
            out.flush()
            val ok = input.readBoolean()
            val msg = AdbDaemonProtocol.readString(input)
            if (!ok || msg.isBlank()) error("无线 ADB 计算哈希失败: $msg")
            msg
        }
    }

    fun isProcessRunning(packageName: String): Boolean? {
        return runCatching {
            withConnection(connectTimeoutMs = 1000, soTimeoutMs = 4000) { input, out ->
                writeHeader(out, AdbDaemonProtocol.CMD_IS_RUNNING, packageName)
                out.flush()
                val ok = input.readBoolean()
                val msg = AdbDaemonProtocol.readString(input)
                if (ok) msg == "1" else null
            }
        }.getOrNull()
    }

    fun shutdown(): Boolean {
        return runCatching {
            withConnection(connectTimeoutMs = 1000, soTimeoutMs = 2000) { input, out ->
                writeHeader(out, AdbDaemonProtocol.CMD_SHUTDOWN)
                out.flush()
                input.readBoolean()
            }
        }.getOrDefault(false)
    }
}
