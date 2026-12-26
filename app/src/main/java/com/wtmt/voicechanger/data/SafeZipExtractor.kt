package com.wtmt.voicechanger.data

import com.wtmt.voicechanger.storage.PathSafetyGuard
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.Charset
import java.util.concurrent.CancellationException
import java.util.zip.ZipException
import java.util.zip.ZipFile

/**
 * Robust ZIP extractor using [ZipFile] (Central Directory random access) with:
 * - Magic-header detection for disguised RAR / 7z archives
 * - Detection of password-protected / WinZip AES (method 99) encrypted entries
 * - Automatic UTF-8 -> GBK charset fallback for Chinese filenames
 * - Path traversal, single-file size, total size, and entry quota enforcement
 * - Clear Chinese user-facing error messages instead of raw zlib exceptions (e.g. `invalid block type`)
 */
object SafeZipExtractor {

    data class ExtractResult(
        val extracted: List<Pair<String, File>>,
        val skippedCount: Int
    )

    fun extractFromStream(
        inputStream: InputStream,
        stagingDir: File,
        entryFilter: (String) -> Boolean,
        isCancelled: () -> Boolean = { false }
    ): ExtractResult {
        stagingDir.mkdirs()
        val tempZip = File(stagingDir.parentFile ?: stagingDir, ".tmp_zip_${System.nanoTime()}.zip")
        try {
            copyStreamToTempZip(inputStream, tempZip, isCancelled)
            return extractFromFile(tempZip, stagingDir, entryFilter, isCancelled)
        } finally {
            runCatching { tempZip.delete() }
        }
    }

    fun extractFromFile(
        zipFile: File,
        stagingDir: File,
        entryFilter: (String) -> Boolean,
        isCancelled: () -> Boolean = { false }
    ): ExtractResult {
        stagingDir.mkdirs()
        if (isCancelled()) throw CancellationException("已取消解压")
        validateArchiveHeader(zipFile)

        // Detect encrypted entries once (including ZIP64 EOCD) and only block entries actually selected by entryFilter
        val encryptedEntryNames = findEncryptedEntryNames(zipFile)

        val canonicalRoot = stagingDir.canonicalPath + File.separator
        val extracted = mutableListOf<Pair<String, File>>()
        var skipped = 0
        var totalBytes = 0L
        val buf = ByteArray(64 * 1024)

        val zf = openZipFileWithFallbackCharset(zipFile)
        try {
            zf.use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    if (isCancelled()) throw CancellationException("已取消解压")
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue

                    val rawName = entry.name.replace('\\', '/').trimStart('/')
                    if (rawName.isBlank() || rawName.contains("__MACOSX/") || rawName.endsWith(".DS_Store")) {
                        continue
                    }
                    val normName = PathSafetyGuard.sanitizeRelativePath(rawName)
                        ?: error("ZIP 中存在非法路径穿越条目: $rawName")

                    if (!entryFilter(normName)) {
                        skipped++
                        continue
                    }

                    if (rawName.lowercase() in encryptedEntryNames || normName.lowercase() in encryptedEntryNames) {
                        error("该压缩包内的音频文件「$normName」已加密/含密码，暂不支持直接解密；请先用解压软件输入密码解压后，改用「导入文件夹」")
                    }

                    PathSafetyGuard.checkImportFileQuota(
                        currentFileCount = extracted.size,
                        currentTotalBytes = totalBytes,
                        nextFileBytes = entry.size.coerceAtLeast(0L),
                        fileName = normName
                    ).getOrThrow()

                    val outFile = File(stagingDir, normName)
                    if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                        error("ZIP 中存在非法路径穿越条目: $normName")
                    }
                    outFile.parentFile?.mkdirs()

                    var writtenForFile = 0L
                    try {
                        zip.getInputStream(entry).use { entryIn ->
                            FileOutputStream(outFile).use { fos ->
                                while (true) {
                                    if (isCancelled()) throw CancellationException("已取消解压")
                                    val r = entryIn.read(buf)
                                    if (r <= 0) break
                                    writtenForFile += r
                                    if (writtenForFile > PathSafetyGuard.MAX_SINGLE_FILE_BYTES) {
                                        error("安全熔断：压缩包内文件「$normName」解压体积超过 512 MB 上限")
                                    }
                                    if (totalBytes + writtenForFile > PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES) {
                                        error("安全熔断：压缩包解压总大小超过 1.5 GB 上限")
                                    }
                                    fos.write(buf, 0, r)
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        outFile.delete()
                        throw e
                    } catch (e: Throwable) {
                        outFile.delete()
                        throw translateZipException(e)
                    }

                    totalBytes += writtenForFile
                    extracted.add(normName to outFile)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw translateZipException(e)
        }

        return ExtractResult(extracted = extracted, skippedCount = skipped)
    }

    private fun copyStreamToTempZip(
        inputStream: InputStream,
        dest: File,
        isCancelled: () -> Boolean = { false }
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
                    error("安全熔断：压缩包体积超过 1.5 GB 上限")
                }
                fos.write(buf, 0, r)
            }
        }
        if (written < 22L) {
            error("所选文件过小或未下载完整，不是有效的 ZIP 压缩包")
        }
    }

    private fun validateArchiveHeader(file: File) {
        val head = ByteArray(8)
        val n = FileInputStream(file).use { it.read(head) }
        if (n < 4) {
            error("所选文件为空或未下载完整，无法解压")
        }
        // RAR4 / RAR5: "Rar!"
        if (head[0] == 0x52.toByte() && head[1] == 0x61.toByte() && head[2] == 0x72.toByte() && head[3] == 0x21.toByte()) {
            error("该文件实际为 RAR 压缩包（仅改了 .zip 后缀），请先用解压软件解压后改用「导入文件夹」")
        }
        // 7z: 37 7A BC AF 27 1C
        if (n >= 6 &&
            head[0] == 0x37.toByte() && head[1] == 0x7A.toByte() &&
            head[2] == 0xBC.toByte() && head[3] == 0xAF.toByte() &&
            head[4] == 0x27.toByte() && head[5] == 0x1C.toByte()
        ) {
            error("该文件实际为 7z 压缩包（仅改了 .zip 后缀），请先用解压软件解压后改用「导入文件夹」")
        }
        // Standard ZIP signatures: PK\x03\x04 (local header), PK\x05\x06 (empty), PK\x07\x08 (spanned)
        val isPk = head[0] == 0x50.toByte() && head[1] == 0x4B.toByte()
        if (!isPk) {
            error("所选文件不是标准的 ZIP 压缩包或已损坏，请确认文件格式或先解压后改用「导入文件夹」")
        }
    }

    /**
     * Scans the ZIP Central Directory (from EOCD or ZIP64 EOCD) and returns lowercase normalized names
     * of encrypted entries (general purpose bit 0 or WinZip AES method 99).
     */
    internal fun findEncryptedEntryNames(file: File): Set<String> {
        return runCatching {
            val len = file.length()
            if (len < 22L) return emptySet()
            java.io.RandomAccessFile(file, "r").use { raf ->
                val searchLen = minOf(len, 65_557L).toInt()
                val tailStart = len - searchLen
                val tail = ByteArray(searchLen)
                raf.seek(tailStart)
                raf.readFully(tail)

                var eocdIdx = -1
                for (i in searchLen - 22 downTo 0) {
                    if (tail[i] == 0x50.toByte() && tail[i + 1] == 0x4B.toByte() &&
                        tail[i + 2] == 0x05.toByte() && tail[i + 3] == 0x06.toByte()
                    ) {
                        eocdIdx = i
                        break
                    }
                }
                if (eocdIdx < 0) return emptySet()

                fun u16(b: ByteArray, off: Int): Int =
                    (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

                fun u32(b: ByteArray, off: Int): Long =
                    (b[off].toLong() and 0xFFL) or
                        ((b[off + 1].toLong() and 0xFFL) shl 8) or
                        ((b[off + 2].toLong() and 0xFFL) shl 16) or
                        ((b[off + 3].toLong() and 0xFFL) shl 24)

                fun u64(b: ByteArray, off: Int): Long =
                    u32(b, off) or (u32(b, off + 4) shl 32)

                var cdSize = u32(tail, eocdIdx + 12)
                var cdOffset = u32(tail, eocdIdx + 16)

                // Support ZIP64 End of Central Directory Locator (PK\x06\x07) + ZIP64 EOCD (PK\x06\x06)
                if ((cdSize == 0xFFFFFFFFL || cdOffset == 0xFFFFFFFFL) && eocdIdx >= 20) {
                    val locIdx = eocdIdx - 20
                    if (tail[locIdx] == 0x50.toByte() && tail[locIdx + 1] == 0x4B.toByte() &&
                        tail[locIdx + 2] == 0x06.toByte() && tail[locIdx + 3] == 0x07.toByte()
                    ) {
                        val zip64EocdOff = u64(tail, locIdx + 8)
                        if (zip64EocdOff in 0L..(len - 56L)) {
                            val z64 = ByteArray(56)
                            raf.seek(zip64EocdOff)
                            raf.readFully(z64)
                            if (z64[0] == 0x50.toByte() && z64[1] == 0x4B.toByte() &&
                                z64[2] == 0x06.toByte() && z64[3] == 0x06.toByte()
                            ) {
                                cdSize = u64(z64, 40)
                                cdOffset = u64(z64, 48)
                            }
                        }
                    }
                }

                if (cdOffset < 0L || cdSize <= 0L || cdOffset + cdSize > len || cdSize > 16 * 1024 * 1024L) {
                    return emptySet()
                }
                val cd = ByteArray(cdSize.toInt())
                raf.seek(cdOffset)
                raf.readFully(cd)

                val encrypted = HashSet<String>()
                var p = 0
                while (p + 46 <= cd.size) {
                    if (cd[p] != 0x50.toByte() || cd[p + 1] != 0x4B.toByte() ||
                        cd[p + 2] != 0x01.toByte() || cd[p + 3] != 0x02.toByte()
                    ) {
                        break
                    }
                    val flags = u16(cd, p + 8)
                    val method = u16(cd, p + 10)
                    val nameLen = u16(cd, p + 28)
                    val extraLen = u16(cd, p + 30)
                    val commentLen = u16(cd, p + 32)
                    val nameEnd = p + 46 + nameLen
                    if (nameEnd > cd.size) break
                    if ((flags and 0x0001) != 0 || method == 99) {
                        val charset = if ((flags and 0x0800) != 0) Charsets.UTF_8 else Charset.forName("GBK")
                        val rawName = runCatching {
                            String(cd, p + 46, nameLen, charset)
                        }.getOrElse {
                            String(cd, p + 46, nameLen, Charsets.UTF_8)
                        }.replace('\\', '/').trimStart('/').lowercase()
                        if (rawName.isNotEmpty()) encrypted.add(rawName)
                    }
                    p = nameEnd + extraLen + commentLen
                }
                encrypted
            }
        }.getOrDefault(emptySet())
    }

    internal fun containsEncryptedZipEntry(file: File): Boolean = findEncryptedEntryNames(file).isNotEmpty()

    private fun openZipFileWithFallbackCharset(file: File): ZipFile {
        return try {
            ZipFile(file, Charsets.UTF_8)
        } catch (e: Throwable) {
            // Retry with GBK for legacy Windows Chinese ZIP archives
            val msg = e.message.orEmpty()
            val isCharsetIssue = e is IllegalArgumentException || msg.contains("MALFORMED", ignoreCase = true)
            if (isCharsetIssue) {
                try {
                    ZipFile(file, Charset.forName("GBK"))
                } catch (e2: Throwable) {
                    throw translateZipException(e2)
                }
            } else {
                throw translateZipException(e)
            }
        }
    }

    internal fun translateZipException(e: Throwable): Throwable {
        val msg = e.message.orEmpty()
        val low = msg.lowercase()
        val friendly = when {
            e is CancellationException -> return e
            low.contains("encrypted") || low.contains("password") ->
                "该压缩包已加密/含密码，暂不支持直接解密；请先用解压软件输入密码解压后，改用「导入文件夹」"
            low.contains("invalid block type") ||
                low.contains("invalid stored block") ||
                low.contains("invalid distance") ||
                low.contains("invalid literal") ||
                low.contains("incorrect data check") ||
                low.contains("unknown compression method") ||
                low.contains("unsupported compression") ->
                "压缩包下载不完整或使用了非标准压缩算法（如 Deflate64/加密），请先用手机解压软件尝试解压；若解压正常请改用「导入文件夹」，若也报错请重新下载压缩包"
            low.contains("end of central directory") ||
                low.contains("zip file is empty") ||
                low.contains("error in opening zip") ||
                e is EOFException ->
                "压缩包不完整或已损坏（可能未下载完），请重新下载或先手动解压后改用「导入文件夹」"
            // Already a user-friendly Chinese error from our own checks
            msg.any { it in '\u4e00'..'\u9fff' } -> return e
            e is ZipException || e is IOException ->
                "解压压缩包失败（$msg），建议先用手机解压软件手动解压后，再改用「导入文件夹」"
            else -> return e
        }
        return IllegalStateException(friendly, e)
    }
}
