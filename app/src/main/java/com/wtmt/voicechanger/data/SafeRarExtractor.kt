package com.wtmt.voicechanger.data

import be.stef.rar.RarArchive
import com.wtmt.voicechanger.storage.PathSafetyGuard
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.io.RandomAccessFile
import java.util.concurrent.CancellationException

/**
 * Safe pure-Java RAR4 / RAR5 extractor backed by unrar5j (libarchive port).
 * Enforces magic-header validation, split-volume rejection, encryption rejection,
 * dictionary memory cap, entry quota, directory depth cap, path traversal guard,
 * and Chinese-only user-facing error translation.
 */
object SafeRarExtractor {

    private const val MAX_RAR5_DICTIONARY_BYTES = 128L * 1024L * 1024L
    private const val RESERVE_BYTES = 64L * 1024L * 1024L

    fun extractFromFile(
        rarFile: File,
        stagingDir: File,
        entryFilter: (String) -> Boolean,
        sourceName: String? = null,
        isCancelled: () -> Boolean = { false }
    ): SafeZipExtractor.ExtractResult {
        stagingDir.mkdirs()
        if (isCancelled()) throw CancellationException("已取消解压")

        val checkName = sourceName?.takeIf { it.isNotBlank() } ?: rarFile.name
        if (ArchiveFormatDetector.isSplitRarFileName(checkName)) {
            error(ArchiveFormatDetector.SPLIT_RAR_ERROR_MESSAGE)
        }

        val format = ArchiveFormatDetector.detect(rarFile)
        if (format != ArchiveFormat.RAR4 && format != ArchiveFormat.RAR5) {
            error(ArchiveFormatDetector.NOT_ARCHIVE_ERROR_MESSAGE)
        }

        val requiredBytes = rarFile.length() + RESERVE_BYTES
        val usableBytes = stagingDir.usableSpace
        if (usableBytes > 0L && usableBytes < requiredBytes) {
            val availMb = usableBytes / (1024L * 1024L)
            val needMb = (requiredBytes + 1024L * 1024L - 1L) / (1024L * 1024L)
            error("手机剩余存储空间不足（当前可用约 $availMb MB，建议至少预留 $needMb MB），请清理空间后重试")
        }

        val canonicalRoot = stagingDir.canonicalPath + File.separator
        val extracted = mutableListOf<Pair<String, File>>()
        var skipped = 0
        var visitedEntries = 0
        var totalBytes = 0L

        try {
            RandomAccessFile(rarFile, "r").use { raf ->
                val archive = try {
                    RarArchive.open(raf.channel, null)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    throw translateRarException(e)
                }

                archive.setMaxDictionarySize(MAX_RAR5_DICTIONARY_BYTES)

                if (archive.areHeadersLocked()) {
                    error(ArchiveFormatDetector.ENCRYPTED_ARCHIVE_ERROR_MESSAGE)
                }

                val entries = archive.entries
                for (entry in entries) {
                    if (isCancelled()) throw CancellationException("已取消解压")

                    visitedEntries++
                    if (visitedEntries > PathSafetyGuard.MAX_VISITED_ENTRIES) {
                        error("安全熔断：压缩包内条目总数超过 ${PathSafetyGuard.MAX_VISITED_ENTRIES} 个上限，已停止解压")
                    }

                    if (entry.isDirectory) continue

                    val rawEntryName = entry.name
                    if (rawEntryName.isBlank()) continue
                    val normalizedForIgnore = rawEntryName.replace('\\', '/')
                    if (normalizedForIgnore.contains("__MACOSX/") || normalizedForIgnore.endsWith(".DS_Store")) {
                        continue
                    }

                    // Pass rawEntryName directly (do not trimStart('/')) so /abs/path and ../evil both return null
                    val normName = PathSafetyGuard.sanitizeRelativePath(rawEntryName)
                        ?: error("RAR 中存在非法路径穿越条目: $rawEntryName")

                    val depth = normName.count { it == '/' }
                    if (depth > PathSafetyGuard.MAX_SCAN_DEPTH) {
                        error("安全熔断：压缩包内目录层级超过 ${PathSafetyGuard.MAX_SCAN_DEPTH} 层上限: $normName")
                    }

                    if (!entryFilter(normName)) {
                        skipped++
                        continue
                    }

                    if (archive.requiresPassword(entry)) {
                        error(ArchiveFormatDetector.ENCRYPTED_ARCHIVE_ERROR_MESSAGE)
                    }

                    val declaredSize = entry.unpackedSize
                    if (declaredSize < 0L) {
                        error("RAR 压缩包内文件「$normName」元数据异常或已损坏")
                    }

                    PathSafetyGuard.checkImportFileQuota(
                        currentFileCount = extracted.size,
                        currentTotalBytes = totalBytes,
                        nextFileBytes = declaredSize,
                        fileName = normName
                    ).getOrThrow()

                    val outFile = File(stagingDir, normName)
                    if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                        error("RAR 中存在非法路径穿越条目: $normName")
                    }
                    outFile.parentFile?.mkdirs()

                    var writtenForFile = 0L
                    try {
                        FileOutputStream(outFile).use { fos ->
                            val guardedOut = GuardedOutputStream(
                                delegate = fos,
                                normName = normName,
                                totalBytesSoFar = totalBytes,
                                isCancelled = isCancelled,
                                onBytesWritten = { count -> writtenForFile = count }
                            )
                            archive.extract(entry, guardedOut)
                            guardedOut.flush()
                        }
                    } catch (_: ExtractionCancelledException) {
                        outFile.delete()
                        throw CancellationException("已取消解压")
                    } catch (e: ExtractionLimitException) {
                        outFile.delete()
                        throw IllegalStateException(e.message, e)
                    } catch (e: CancellationException) {
                        outFile.delete()
                        throw e
                    } catch (e: Throwable) {
                        outFile.delete()
                        throw translateRarException(e)
                    }

                    totalBytes += writtenForFile
                    extracted.add(normName to outFile)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw translateRarException(e)
        }

        return SafeZipExtractor.ExtractResult(extracted = extracted, skippedCount = skipped)
    }

    /**
     * Safely scans RAR4 / RAR5 entries without extracting full files, used for PC pack signature detection.
     * Encrypted, split, or malformed archives return quietly so formal import can display the exact Chinese error.
     */
    fun inspectEntriesForSignature(
        rarFile: File,
        maxPrefixBytes: Int = 256 * 1024,
        shouldReadPrefix: (String) -> Boolean,
        onEntry: (name: String, unpackedSize: Long, prefix: ByteArray?) -> Unit
    ) {
        if (ArchiveFormatDetector.isSplitRarFileName(rarFile.name)) return
        val format = ArchiveFormatDetector.detect(rarFile)
        if (format != ArchiveFormat.RAR4 && format != ArchiveFormat.RAR5) return

        runCatching {
            RandomAccessFile(rarFile, "r").use { raf ->
                val archive = RarArchive.open(raf.channel, null)
                archive.setMaxDictionarySize(MAX_RAR5_DICTIONARY_BYTES)
                if (archive.areHeadersLocked()) return

                var visitedEntries = 0
                for (entry in archive.entries) {
                    visitedEntries++
                    if (visitedEntries > PathSafetyGuard.MAX_VISITED_ENTRIES) break
                    if (entry.isDirectory) continue

                    val rawEntryName = entry.name
                    val normName = PathSafetyGuard.sanitizeRelativePath(rawEntryName) ?: continue
                    val depth = normName.count { it == '/' }
                    if (depth > PathSafetyGuard.MAX_SCAN_DEPTH) continue

                    val size = entry.unpackedSize.coerceAtLeast(0L)
                    var prefix: ByteArray? = null
                    if (shouldReadPrefix(normName) && !archive.requiresPassword(entry)) {
                        prefix = readEntryPrefix(archive, entry, maxPrefixBytes)
                    }
                    onEntry(normName, size, prefix)
                }
            }
        }
    }

    private fun readEntryPrefix(
        archive: RarArchive,
        entry: RarArchive.Entry,
        maxPrefixBytes: Int
    ): ByteArray? {
        if (maxPrefixBytes <= 0) return null
        val capOut = CappedByteArrayOutputStream(maxPrefixBytes)
        return try {
            archive.extract(entry, capOut)
            val bytes = capOut.toByteArray()
            if (bytes.size >= 20) bytes else null
        } catch (_: PrefixLimitReachedException) {
            val bytes = capOut.toByteArray()
            if (bytes.size >= 20) bytes else null
        } catch (_: Throwable) {
            null
        }
    }

    internal fun translateRarException(e: Throwable): Throwable {
        var cur: Throwable? = e
        var depth = 0
        while (cur != null && depth < 6) {
            when (cur) {
                is CancellationException, is ExtractionCancelledException ->
                    return CancellationException("已取消解压")
                is ExtractionLimitException ->
                    return IllegalStateException(cur.message, e)
            }
            cur = cur.cause
            depth++
        }
        val msg = e.message.orEmpty()
        val low = msg.lowercase()
        val friendly = when {
            low.contains("multi-volume") || low.contains("multivolume") || low.contains("split volume") ->
                ArchiveFormatDetector.SPLIT_RAR_ERROR_MESSAGE
            low.contains("password") || low.contains("encrypt") ->
                ArchiveFormatDetector.ENCRYPTED_ARCHIVE_ERROR_MESSAGE
            e is OutOfMemoryError || low.contains("dictionary") ->
                "该 RAR 压缩包使用了过大的压缩字典（超过 128 MB），暂不支持在手机端直接解压，请先用解压软件解压后改用「导入文件夹」"
            // Preserve our own Chinese error messages without wrapping
            msg.any { it in '\u4e00'..'\u9fff' } &&
                !msg.contains("Exception") &&
                !msg.contains("Error:") &&
                !msg.contains("Cannot decode RAR") ->
                return e
            else ->
                "RAR 压缩包已损坏或无法解析，请重新下载或先手动解压后改用「导入文件夹」"
        }
        return IllegalStateException(friendly, e)
    }

    private class ExtractionCancelledException : IOException("已取消解压")

    private class ExtractionLimitException(message: String) : IOException(message)

    private class GuardedOutputStream(
        private val delegate: OutputStream,
        private val normName: String,
        private val totalBytesSoFar: Long,
        private val isCancelled: () -> Boolean,
        private val onBytesWritten: (Long) -> Unit
    ) : OutputStream() {
        private var written = 0L

        override fun write(b: Int) {
            if (isCancelled()) throw ExtractionCancelledException()
            written++
            checkLimits()
            delegate.write(b)
            onBytesWritten(written)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (len <= 0) return
            if (isCancelled()) throw ExtractionCancelledException()
            written += len
            checkLimits()
            delegate.write(b, off, len)
            onBytesWritten(written)
        }

        private fun checkLimits() {
            if (written > PathSafetyGuard.MAX_SINGLE_FILE_BYTES) {
                throw ExtractionLimitException("安全熔断：压缩包内文件「$normName」解压体积超过 ${PathSafetyGuard.formatByteLimit(PathSafetyGuard.MAX_SINGLE_FILE_BYTES)} 上限")
            }
            if (totalBytesSoFar + written > PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES) {
                throw ExtractionLimitException("安全熔断：压缩包解压总大小超过 ${PathSafetyGuard.formatByteLimit(PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES)} 上限")
            }
        }

        override fun flush() {
            delegate.flush()
        }
    }

    private class PrefixLimitReachedException : IOException()

    private class CappedByteArrayOutputStream(private val maxBytes: Int) : OutputStream() {
        private val buffer = ByteArrayOutputStream(minOf(maxBytes, 64 * 1024))

        override fun write(b: Int) {
            if (buffer.size() >= maxBytes) throw PrefixLimitReachedException()
            buffer.write(b)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (len <= 0) return
            val remaining = maxBytes - buffer.size()
            if (remaining <= 0) throw PrefixLimitReachedException()
            val toWrite = minOf(len, remaining)
            buffer.write(b, off, toWrite)
            if (toWrite < len || buffer.size() >= maxBytes) {
                throw PrefixLimitReachedException()
            }
        }

        fun toByteArray(): ByteArray = buffer.toByteArray()
    }
}
