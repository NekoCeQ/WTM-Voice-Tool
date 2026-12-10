package com.wtmt.voicechanger.util

import android.content.Context
import android.os.Build
import com.wtmt.voicechanger.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class DiagnosticLogStats(
    val totalBytes: Long = 0L,
    val hasCrashLog: Boolean = false
) {
    val hasAnyLogs: Boolean get() = totalBytes > 0L || hasCrashLog
}

/**
 * Lightweight, opt-in local diagnostic logger with bounded rotation (<= 2 MB)
 * and always-on uncaught crash stack capture.
 *
 * Strictly local-only: never uploads data, never records credentials or audio payloads.
 */
object AppLogger {

    internal const val DEFAULT_MAX_FILE_BYTES: Long = 1_000_000L // ~1 MB active + ~1 MB prev <= 2 MB
    private const val MAX_CRASH_BYTES: Long = 128_000L
    private const val ACTIVE_LOG_NAME = "diagnostic.log"
    private const val PREV_LOG_NAME = "diagnostic.prev.log"
    private const val CRASH_LOG_NAME = "last_crash.log"

    private val writeExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "wtm-diagnostic-logger").apply { isDaemon = true }
    }
    private val fileLock = Any()

    @Volatile
    var isEnabled: Boolean = false
        private set

    @Volatile
    private var logDir: File? = null

    @Volatile
    private var maxFileBytes: Long = DEFAULT_MAX_FILE_BYTES

    @Volatile
    private var headerProvider: () -> String = { "" }

    @Volatile
    private var crashHandlerInstalled: Boolean = false

    fun init(context: Context, enabled: Boolean) {
        val dir = File(context.applicationContext.filesDir, "logs")
        initWithDir(
            dir = dir,
            enabled = enabled,
            maxBytes = DEFAULT_MAX_FILE_BYTES,
            headerBuilder = { buildAndroidDeviceHeader() }
        )
        installUncaughtExceptionHandler()
    }

    internal fun initWithDir(
        dir: File,
        enabled: Boolean,
        maxBytes: Long = DEFAULT_MAX_FILE_BYTES,
        headerBuilder: () -> String = { "WTMVoiceTool Test Environment" }
    ) {
        dir.mkdirs()
        logDir = dir
        maxFileBytes = maxBytes.coerceAtLeast(1024L)
        headerProvider = headerBuilder
        isEnabled = enabled
        if (enabled) {
            appendRawLine("INFO", "App", "=== 会话启动 === ${headerProvider().replace('\n', ' ')}")
        }
    }

    fun setEnabled(enabled: Boolean) {
        val wasEnabled = isEnabled
        if (enabled && !wasEnabled) {
            isEnabled = true
            appendRawLine("INFO", "App", "=== 诊断日志已开启 === ${headerProvider().replace('\n', ' ')}")
        } else if (!enabled && wasEnabled) {
            appendRawLine("INFO", "App", "=== 诊断日志已关闭 ===")
            isEnabled = false
        }
    }

    fun i(tag: String, message: String) {
        if (!isEnabled) return
        appendRawLine("INFO", tag, message)
    }

    fun w(tag: String, message: String, tr: Throwable? = null) {
        if (!isEnabled) return
        val detail = formatThrowable(message, tr)
        appendRawLine("WARN", tag, detail)
    }

    fun e(tag: String, message: String, tr: Throwable? = null) {
        if (!isEnabled) return
        val detail = formatThrowable(message, tr)
        appendRawLine("ERROR", tag, detail)
    }

    fun getStats(): DiagnosticLogStats {
        flushPendingWrites()
        val dir = logDir ?: return DiagnosticLogStats()
        synchronized(fileLock) {
            val active = File(dir, ACTIVE_LOG_NAME)
            val prev = File(dir, PREV_LOG_NAME)
            val crash = File(dir, CRASH_LOG_NAME)
            val total = (if (active.exists()) active.length() else 0L) +
                (if (prev.exists()) prev.length() else 0L) +
                (if (crash.exists()) crash.length() else 0L)
            return DiagnosticLogStats(
                totalBytes = total,
                hasCrashLog = crash.exists() && crash.length() > 0L
            )
        }
    }

    fun readPreview(maxChars: Int = 24_000): String {
        flushPendingWrites()
        val dir = logDir ?: return ""
        synchronized(fileLock) {
            val sb = StringBuilder()
            val crash = File(dir, CRASH_LOG_NAME)
            if (crash.exists() && crash.length() > 0L) {
                sb.appendLine("======== 上次异常闪退记录 ========")
                sb.appendLine(readTailText(crash, (maxChars / 3).coerceAtLeast(4_000)))
                sb.appendLine()
            }
            val active = File(dir, ACTIVE_LOG_NAME)
            val prev = File(dir, PREV_LOG_NAME)
            val remainingBudget = (maxChars - sb.length).coerceAtLeast(4_000)
            if (active.exists() && active.length() > 0L) {
                val activeText = readTailText(active, remainingBudget)
                if (activeText.length < remainingBudget && prev.exists() && prev.length() > 0L) {
                    val prevBudget = (remainingBudget - activeText.length).coerceAtLeast(0)
                    if (prevBudget > 256) {
                        sb.append(readTailText(prev, prevBudget))
                        if (!sb.endsWith("\n")) sb.append('\n')
                    }
                }
                sb.append(activeText)
            } else if (prev.exists() && prev.length() > 0L) {
                sb.append(readTailText(prev, remainingBudget))
            }
            return sb.toString().trim()
        }
    }

    fun exportToFile(destDir: File, extraContext: String = ""): File {
        flushPendingWrites()
        destDir.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val outFile = File(destDir, "WTMVoiceTool-log-$stamp.txt")
        val dir = logDir
        synchronized(fileLock) {
            outFile.bufferedWriter(Charsets.UTF_8).use { writer ->
                writer.appendLine("========================================")
                writer.appendLine("WTMVoiceTool 诊断日志")
                writer.appendLine("导出时间: ${formatNow()}")
                val devHeader = headerProvider().trim()
                if (devHeader.isNotEmpty()) {
                    writer.appendLine(devHeader)
                }
                if (extraContext.isNotBlank()) {
                    writer.appendLine(extraContext.trim())
                }
                writer.appendLine("隐私说明: 本日志仅记录本地运行诊断信息与错误堆栈，不包含账号凭据或音频内容。")
                writer.appendLine("========================================")
                writer.appendLine()

                if (dir != null) {
                    val crash = File(dir, CRASH_LOG_NAME)
                    if (crash.exists() && crash.length() > 0L) {
                        writer.appendLine("-------- [上次异常闪退记录] --------")
                        crash.bufferedReader(Charsets.UTF_8).use { it.copyTo(writer) }
                        writer.appendLine()
                        writer.appendLine()
                    }
                    val prev = File(dir, PREV_LOG_NAME)
                    val active = File(dir, ACTIVE_LOG_NAME)
                    writer.appendLine("-------- [运行诊断日志] --------")
                    var wroteAny = false
                    if (prev.exists() && prev.length() > 0L) {
                        prev.bufferedReader(Charsets.UTF_8).use { it.copyTo(writer) }
                        writer.appendLine()
                        wroteAny = true
                    }
                    if (active.exists() && active.length() > 0L) {
                        active.bufferedReader(Charsets.UTF_8).use { it.copyTo(writer) }
                        writer.appendLine()
                        wroteAny = true
                    }
                    if (!wroteAny) {
                        writer.appendLine("(当前尚无运行日志记录，请先在「设置 -> 诊断日志」中开启日志后再复现问题)")
                    }
                }
            }
        }
        return outFile
    }

    fun clearAll() {
        flushPendingWrites()
        val dir = logDir ?: return
        synchronized(fileLock) {
            File(dir, ACTIVE_LOG_NAME).delete()
            File(dir, PREV_LOG_NAME).delete()
            File(dir, CRASH_LOG_NAME).delete()
        }
    }

    internal fun recordCrashSynchronously(threadName: String, throwable: Throwable) {
        val dir = logDir ?: return
        runCatching {
            synchronized(fileLock) {
                dir.mkdirs()
                val crashFile = File(dir, CRASH_LOG_NAME)
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val content = buildString {
                    appendLine("崩溃时间: ${formatNow()}")
                    appendLine("线程: $threadName")
                    val devHeader = headerProvider().trim()
                    if (devHeader.isNotEmpty()) appendLine(devHeader)
                    appendLine()
                    append(sw.toString())
                }
                val bytes = content.toByteArray(Charsets.UTF_8)
                val bounded = if (bytes.size > MAX_CRASH_BYTES) {
                    bytes.copyOf(MAX_CRASH_BYTES.toInt())
                } else {
                    bytes
                }
                crashFile.writeBytes(bounded)
            }
        }
    }

    private fun installUncaughtExceptionHandler() {
        if (crashHandlerInstalled) return
        synchronized(fileLock) {
            if (crashHandlerInstalled) return
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                recordCrashSynchronously(thread.name, throwable)
                previous?.uncaughtException(thread, throwable)
            }
            crashHandlerInstalled = true
        }
    }

    private fun appendRawLine(level: String, tag: String, message: String) {
        val dir = logDir ?: return
        val line = "${formatNow()} [$level][$tag] ${message.trimEnd()}\n"
        runCatching {
            writeExecutor.execute {
                synchronized(fileLock) {
                    runCatching {
                        dir.mkdirs()
                        val active = File(dir, ACTIVE_LOG_NAME)
                        if (active.exists() && active.length() >= maxFileBytes) {
                            val prev = File(dir, PREV_LOG_NAME)
                            if (prev.exists()) prev.delete()
                            active.renameTo(prev)
                        }
                        FileOutputStream(active, true).use { fos ->
                            fos.write(line.toByteArray(Charsets.UTF_8))
                        }
                    }
                }
            }
        }
    }

    internal fun flushPendingWrites() {
        val latch = CountDownLatch(1)
        runCatching {
            writeExecutor.execute { latch.countDown() }
            latch.await(2, TimeUnit.SECONDS)
        }
    }

    private fun readTailText(file: File, maxChars: Int): String {
        val len = file.length()
        if (len <= 0L) return ""
        val maxBytes = (maxChars.toLong() * 3L).coerceAtMost(len)
        val rawBytes = if (len <= maxBytes) {
            file.readBytes()
        } else {
            java.io.RandomAccessFile(file, "r").use { raf ->
                raf.seek(len - maxBytes)
                val buf = ByteArray(maxBytes.toInt())
                raf.readFully(buf)
                buf
            }
        }
        val text = String(rawBytes, Charsets.UTF_8)
        val trimmed = if (text.length > maxChars) {
            val cut = text.takeLast(maxChars)
            val firstNl = cut.indexOf('\n')
            if (firstNl in 0..200) "...(更早日志已省略，导出完整文件可查看全部)...\n" + cut.substring(firstNl + 1)
            else "...(更早日志已省略)...\n$cut"
        } else {
            text
        }
        return trimmed
    }

    private fun formatThrowable(message: String, tr: Throwable?): String {
        if (tr == null) return message
        val sw = StringWriter()
        tr.printStackTrace(PrintWriter(sw))
        return "$message\n${sw.toString().trimEnd()}"
    }

    private fun formatNow(): String {
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
    }

    private fun buildAndroidDeviceHeader(): String {
        return runCatching {
            val abis = Build.SUPPORTED_ABIS?.joinToString(",") ?: "unknown"
            "应用版本: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}, ${if (BuildConfig.DEBUG) "debug" else "release"}) | " +
                "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) | " +
                "设备: ${Build.MANUFACTURER} ${Build.MODEL} | ABI: $abis"
        }.getOrDefault("WTMVoiceTool")
    }
}
