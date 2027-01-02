package com.wtmt.voicechanger

import com.wtmt.voicechanger.data.ArchiveFormat
import com.wtmt.voicechanger.data.ArchiveFormatDetector
import com.wtmt.voicechanger.util.ARCHIVE_PICKER_MIME_TYPES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class ArchiveFormatDetectorTest {

    @Test
    fun `archive picker mime types include all 5 expected types and exclude wildcard`() {
        val expected = setOf(
            "application/zip",
            "application/x-zip-compressed",
            "application/vnd.rar",
            "application/x-rar-compressed",
            "application/octet-stream"
        )
        assertEquals(expected, ARCHIVE_PICKER_MIME_TYPES.toSet())
        assertEquals(5, ARCHIVE_PICKER_MIME_TYPES.size)
        assertFalse(ARCHIVE_PICKER_MIME_TYPES.contains("*/*"))
    }

    @Test
    fun `detect archive format strictly by magic bytes regardless of extension`() {
        val zipHeader = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00, 0x00, 0x00)
        val rar4Header = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00, 0x00)
        val rar5Header = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)

        assertEquals(ArchiveFormat.ZIP, ArchiveFormatDetector.detect(zipHeader))
        assertEquals(ArchiveFormat.RAR4, ArchiveFormatDetector.detect(rar4Header))
        assertEquals(ArchiveFormat.RAR5, ArchiveFormatDetector.detect(rar5Header))

        val (buf, n) = ArchiveFormatDetector.readHeader(ByteArrayInputStream(rar5Header), 12)
        assertEquals(8, n)
        assertEquals(ArchiveFormat.RAR5, ArchiveFormatDetector.detect(buf, n))
    }

    @Test
    fun `reject images 7z text and empty bytes as unknown and do not misclassify webp as riff bank`() {
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val jpegHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val webpHeader = "RIFF\u0024\u0000\u0000\u0000WEBP".toByteArray(Charsets.ISO_8859_1)
        val sevenZHeader = byteArrayOf(0x37, 0x7A, 0xBC.toByte(), 0xAF.toByte(), 0x27, 0x1C)
        val plainText = "hello world".toByteArray(Charsets.UTF_8)
        val empty = ByteArray(0)
        val riffBankHeader = "RIFF\u0024\u0000\u0000\u0000FEV ".toByteArray(Charsets.ISO_8859_1)
        val fsb5Header = "FSB5\u0001\u0000\u0000\u0000".toByteArray(Charsets.ISO_8859_1)

        assertEquals(ArchiveFormat.UNKNOWN, ArchiveFormatDetector.detect(pngHeader))
        assertEquals(ArchiveFormat.UNKNOWN, ArchiveFormatDetector.detect(jpegHeader))
        assertEquals(ArchiveFormat.UNKNOWN, ArchiveFormatDetector.detect(webpHeader))
        assertEquals(ArchiveFormat.UNKNOWN, ArchiveFormatDetector.detect(sevenZHeader))
        assertEquals(ArchiveFormat.UNKNOWN, ArchiveFormatDetector.detect(plainText))
        assertEquals(ArchiveFormat.UNKNOWN, ArchiveFormatDetector.detect(empty))

        assertFalse(ArchiveFormatDetector.isFmodAudioHeader(webpHeader))
        assertFalse(ArchiveFormatDetector.isFmodAudioHeader(pngHeader))
        assertTrue(ArchiveFormatDetector.isFmodAudioHeader(riffBankHeader))
        assertTrue(ArchiveFormatDetector.isFmodAudioHeader(fsb5Header))

        assertEquals(
            "这不是语音包压缩包，请选择 .zip 或 .rar 文件",
            ArchiveFormatDetector.NOT_ARCHIVE_ERROR_MESSAGE
        )
    }
}
