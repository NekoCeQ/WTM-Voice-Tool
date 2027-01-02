package com.wtmt.voicechanger.data

import java.io.File
import java.io.FileInputStream
import java.io.InputStream

enum class ArchiveFormat {
    ZIP,
    RAR4,
    RAR5,
    UNKNOWN
}

object ArchiveFormatDetector {

    const val NOT_ARCHIVE_ERROR_MESSAGE = "这不是语音包压缩包，请选择 .zip 或 .rar 文件"
    const val ENCRYPTED_ARCHIVE_ERROR_MESSAGE = "暂不支持带密码的压缩包"
    const val SPLIT_RAR_ERROR_MESSAGE = "暂不支持分卷压缩包，请先合并"

    private val SPLIT_RAR_PART_REGEX = Regex("""\.part\d+\.rar$""", RegexOption.IGNORE_CASE)
    private val SPLIT_RAR_LEGACY_REGEX = Regex("""\.r\d{2}$""", RegexOption.IGNORE_CASE)

    fun detect(header: ByteArray, length: Int = header.size): ArchiveFormat {
        val len = minOf(length, header.size)
        if (len >= 4 &&
            header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() &&
            header[3] == 0x04.toByte()
        ) {
            return ArchiveFormat.ZIP
        }
        if (len >= 8 &&
            header[0] == 0x52.toByte() &&
            header[1] == 0x61.toByte() &&
            header[2] == 0x72.toByte() &&
            header[3] == 0x21.toByte() &&
            header[4] == 0x1A.toByte() &&
            header[5] == 0x07.toByte() &&
            header[6] == 0x01.toByte() &&
            header[7] == 0x00.toByte()
        ) {
            return ArchiveFormat.RAR5
        }
        if (len >= 7 &&
            header[0] == 0x52.toByte() &&
            header[1] == 0x61.toByte() &&
            header[2] == 0x72.toByte() &&
            header[3] == 0x21.toByte() &&
            header[4] == 0x1A.toByte() &&
            header[5] == 0x07.toByte() &&
            header[6] == 0x00.toByte()
        ) {
            return ArchiveFormat.RAR4
        }
        return ArchiveFormat.UNKNOWN
    }

    fun detect(file: File): ArchiveFormat {
        if (!file.exists() || !file.isFile) return ArchiveFormat.UNKNOWN
        return runCatching {
            FileInputStream(file).use { detect(it) }
        }.getOrDefault(ArchiveFormat.UNKNOWN)
    }

    fun isFmodAudioHeader(header: ByteArray, length: Int = header.size): Boolean {
        val len = minOf(length, header.size)
        if (len < 4) return false
        val isRiff = header[0] == 0x52.toByte() &&
            header[1] == 0x49.toByte() &&
            header[2] == 0x46.toByte() &&
            header[3] == 0x46.toByte()
        if (isRiff) {
            val isWebp = len >= 12 &&
                header[8] == 0x57.toByte() &&
                header[9] == 0x45.toByte() &&
                header[10] == 0x42.toByte() &&
                header[11] == 0x50.toByte()
            return !isWebp
        }
        return header[0] == 0x46.toByte() &&
            header[1] == 0x53.toByte() &&
            header[2] == 0x42.toByte() &&
            header[3] == 0x35.toByte()
    }

    fun readHeader(stream: InputStream, maxBytes: Int = 12): Pair<ByteArray, Int> {
        val size = maxBytes.coerceAtLeast(0)
        val header = ByteArray(size)
        var totalRead = 0
        while (totalRead < header.size) {
            val r = stream.read(header, totalRead, header.size - totalRead)
            if (r <= 0) break
            totalRead += r
        }
        return header to totalRead
    }

    fun detect(stream: InputStream): ArchiveFormat {
        val (header, totalRead) = readHeader(stream)
        return detect(header, totalRead)
    }

    fun isSplitRarFileName(fileName: String?): Boolean {
        val clean = fileName?.trim().orEmpty()
        if (clean.isEmpty()) return false
        return SPLIT_RAR_PART_REGEX.containsMatchIn(clean) || SPLIT_RAR_LEGACY_REGEX.containsMatchIn(clean)
    }
}
