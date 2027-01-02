package com.wtmt.voicechanger.data

import com.wtmt.voicechanger.storage.PathSafetyGuard
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.CancellationException

/**
 * Unified magic-byte dispatcher for ZIP, RAR4, and RAR5 archives.
 */
object SafeArchiveExtractor {

    fun extractFromStream(
        inputStream: InputStream,
        stagingDir: File,
        entryFilter: (String) -> Boolean,
        sourceName: String? = null,
        isCancelled: () -> Boolean = { false }
    ): SafeZipExtractor.ExtractResult {
        stagingDir.mkdirs()
        if (ArchiveFormatDetector.isSplitRarFileName(sourceName)) {
            error(ArchiveFormatDetector.SPLIT_RAR_ERROR_MESSAGE)
        }
        val tempFile = File(stagingDir.parentFile ?: stagingDir, ".tmp_archive_${System.nanoTime()}.bin")
        try {
            copyStreamToTempFile(inputStream, tempFile, isCancelled)
            return extractFromFile(tempFile, stagingDir, entryFilter, sourceName, isCancelled)
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    fun extractFromFile(
        archiveFile: File,
        stagingDir: File,
        entryFilter: (String) -> Boolean,
        sourceName: String? = null,
        isCancelled: () -> Boolean = { false }
    ): SafeZipExtractor.ExtractResult {
        stagingDir.mkdirs()
        if (isCancelled()) throw CancellationException("已取消解压")

        val checkName = sourceName?.takeIf { it.isNotBlank() } ?: archiveFile.name
        if (ArchiveFormatDetector.isSplitRarFileName(checkName)) {
            error(ArchiveFormatDetector.SPLIT_RAR_ERROR_MESSAGE)
        }

        return when (ArchiveFormatDetector.detect(archiveFile)) {
            ArchiveFormat.ZIP -> SafeZipExtractor.extractFromFile(
                zipFile = archiveFile,
                stagingDir = stagingDir,
                entryFilter = entryFilter,
                isCancelled = isCancelled
            )
            ArchiveFormat.RAR4, ArchiveFormat.RAR5 -> SafeRarExtractor.extractFromFile(
                rarFile = archiveFile,
                stagingDir = stagingDir,
                entryFilter = entryFilter,
                sourceName = checkName,
                isCancelled = isCancelled
            )
            ArchiveFormat.UNKNOWN -> error(ArchiveFormatDetector.NOT_ARCHIVE_ERROR_MESSAGE)
        }
    }

    private fun copyStreamToTempFile(
        inputStream: InputStream,
        dest: File,
        isCancelled: () -> Boolean
    ) {
        val buf = ByteArray(64 * 1024)
        var written = 0L
        FileOutputStream(dest).use { fos ->
            while (true) {
                if (isCancelled()) throw CancellationException("已取消解压")
                val r = inputStream.read(buf)
                if (r <= 0) break
                written += r
                if (written > PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES) {
                    error("安全熔断：压缩包体积超过 ${PathSafetyGuard.formatByteLimit(PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES)} 上限")
                }
                fos.write(buf, 0, r)
            }
        }
        if (written < 4L) {
            error(ArchiveFormatDetector.NOT_ARCHIVE_ERROR_MESSAGE)
        }
    }
}
