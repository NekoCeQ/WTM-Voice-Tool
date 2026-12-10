package com.wtmt.voicechanger

import com.wtmt.voicechanger.util.AppLogger
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class AppLoggerTest {

    @Test
    fun disabledLoggerDoesNotWriteNormalLogs() {
        val dir = Files.createTempDirectory("wtm_log_disabled").toFile()
        try {
            AppLogger.initWithDir(dir, enabled = false)
            AppLogger.i("Test", "should not be persisted")
            AppLogger.e("Test", "also skipped", RuntimeException("ignored"))
            val stats = AppLogger.getStats()
            assertFalse(stats.hasAnyLogs)
            assertTrue(AppLogger.readPreview().isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun enabledLoggerWritesRotatesExportsAndClears() {
        val dir = Files.createTempDirectory("wtm_log_enabled").toFile()
        val exportDir = Files.createTempDirectory("wtm_log_export").toFile()
        try {
            AppLogger.initWithDir(dir, enabled = true, maxBytes = 1024L)
            repeat(30) { idx ->
                AppLogger.i("Boost", "processing bank #$idx with sample payload 0123456789abcdef0123456789abcdef")
            }
            AppLogger.w("PcAdapter", "warning event")
            val stats = AppLogger.getStats()
            assertTrue(stats.totalBytes > 0L)
            assertTrue(File(dir, "diagnostic.prev.log").exists())

            val preview = AppLogger.readPreview()
            assertTrue(preview.contains("[WARN][PcAdapter] warning event"))

            val exported = AppLogger.exportToFile(exportDir, "测试附加上下文: ROOT")
            val content = exported.readText(Charsets.UTF_8)
            assertTrue(content.contains("WTMVoiceTool 诊断日志"))
            assertTrue(content.contains("测试附加上下文: ROOT"))
            assertTrue(content.contains("[WARN][PcAdapter] warning event"))

            AppLogger.clearAll()
            assertFalse(AppLogger.getStats().hasAnyLogs)
        } finally {
            dir.deleteRecursively()
            exportDir.deleteRecursively()
        }
    }

    @Test
    fun crashCaptureWorksEvenWhenLoggingDisabled() {
        val dir = Files.createTempDirectory("wtm_log_crash").toFile()
        val exportDir = Files.createTempDirectory("wtm_log_crash_export").toFile()
        try {
            AppLogger.initWithDir(dir, enabled = false)
            AppLogger.recordCrashSynchronously("main", IllegalStateException("boom_test_crash"))

            val stats = AppLogger.getStats()
            assertTrue(stats.hasCrashLog)
            assertTrue(stats.hasAnyLogs)

            val preview = AppLogger.readPreview()
            assertTrue(preview.contains("boom_test_crash"))

            val exported = AppLogger.exportToFile(exportDir)
            assertTrue(exported.readText(Charsets.UTF_8).contains("boom_test_crash"))
        } finally {
            dir.deleteRecursively()
            exportDir.deleteRecursively()
        }
    }
}
