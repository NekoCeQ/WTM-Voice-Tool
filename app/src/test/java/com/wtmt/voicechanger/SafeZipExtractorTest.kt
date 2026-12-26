package com.wtmt.voicechanger

import com.wtmt.voicechanger.data.SafeZipExtractor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SafeZipExtractorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun le16(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
    }

    private fun le32(out: ByteArrayOutputStream, v: Long) {
        val bb = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v.toInt())
        out.write(bb.array())
    }

    private fun le64(out: ByteArrayOutputStream, v: Long) {
        val bb = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(v)
        out.write(bb.array())
    }

    private fun rawDeflate(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        return try {
            deflater.setInput(input)
            deflater.finish()
            val out = ByteArrayOutputStream()
            val buf = ByteArray(1024)
            while (!deflater.finished()) {
                val n = deflater.deflate(buf)
                if (n > 0) out.write(buf, 0, n)
            }
            out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private fun buildSyntheticZip(
        target: File,
        entries: List<Triple<String, ByteArray, Boolean>>,
        useZip64Eocd: Boolean = false,
        deflatedEntryNames: Set<String> = emptySet()
    ): File {
        val out = ByteArrayOutputStream()
        val cd = ByteArrayOutputStream()
        val offsets = mutableListOf<Int>()

        for ((name, payload, encrypted) in entries) {
            val nameBytes = name.toByteArray(Charsets.UTF_8)
            val crc = CRC32().apply { update(payload) }.value
            val useDeflate = name in deflatedEntryNames && !encrypted
            val method = if (useDeflate) 8 else 0
            val storedBytes = if (useDeflate) rawDeflate(payload) else payload
            val flags = 0x0800 or (if (encrypted) 0x0001 else 0)
            offsets.add(out.size())

            // Local file header
            le32(out, 0x04034B50L)
            le16(out, 20)
            le16(out, flags)
            le16(out, method)
            le16(out, 0)
            le16(out, 0)
            le32(out, crc)
            le32(out, storedBytes.size.toLong())
            le32(out, payload.size.toLong())
            le16(out, nameBytes.size)
            le16(out, 0)
            out.write(nameBytes)
            out.write(storedBytes)

            // Central directory entry
            le32(cd, 0x02014B50L)
            le16(cd, 20)
            le16(cd, 20)
            le16(cd, flags)
            le16(cd, method)
            le16(cd, 0)
            le16(cd, 0)
            le32(cd, crc)
            le32(cd, storedBytes.size.toLong())
            le32(cd, payload.size.toLong())
            le16(cd, nameBytes.size)
            le16(cd, 0)
            le16(cd, 0)
            le16(cd, 0)
            le16(cd, 0)
            le32(cd, 0L)
            le32(cd, offsets.last().toLong())
            cd.write(nameBytes)
        }

        val cdOffset = out.size().toLong()
        val cdBytes = cd.toByteArray()
        out.write(cdBytes)

        if (useZip64Eocd) {
            val zip64EocdOffset = out.size().toLong()
            // ZIP64 EOCD record (56 bytes total)
            le32(out, 0x06064B50L)
            le64(out, 44L)
            le16(out, 45)
            le16(out, 45)
            le32(out, 0L)
            le32(out, 0L)
            le64(out, entries.size.toLong())
            le64(out, entries.size.toLong())
            le64(out, cdBytes.size.toLong())
            le64(out, cdOffset)

            // ZIP64 EOCD Locator (20 bytes)
            le32(out, 0x07064B50L)
            le32(out, 0L)
            le64(out, zip64EocdOffset)
            le32(out, 1L)
        }

        // Standard EOCD (sentinel 0xFFFFFFFF when useZip64Eocd=true)
        le32(out, 0x06054B50L)
        le16(out, 0)
        le16(out, 0)
        le16(out, entries.size)
        le16(out, entries.size)
        le32(out, if (useZip64Eocd) 0xFFFFFFFFL else cdBytes.size.toLong())
        le32(out, if (useZip64Eocd) 0xFFFFFFFFL else cdOffset)
        le16(out, 0)

        target.writeBytes(out.toByteArray())
        return target
    }

    @Test
    fun `ignores encrypted non-selected file and extracts plain bank`() {
        val zipFile = buildSyntheticZip(
            target = tempFolder.newFile("mixed_encrypted_readme.zip"),
            entries = listOf(
                Triple("README.txt", "secret".toByteArray(), true),
                Triple("voice_zh.assets.bank", "RIFFTEST".toByteArray(), false)
            )
        )
        val encrypted = SafeZipExtractor.findEncryptedEntryNames(zipFile)
        assertTrue("readme.txt" in encrypted)
        assertFalse("voice_zh.assets.bank" in encrypted)

        val stage = tempFolder.newFolder("stage_ok")
        val res = SafeZipExtractor.extractFromFile(
            zipFile = zipFile,
            stagingDir = stage,
            entryFilter = { it.endsWith(".bank") }
        )
        assertEquals(1, res.extracted.size)
        assertEquals(1, res.skippedCount)
        assertEquals("voice_zh.assets.bank", res.extracted[0].first)
        assertEquals("RIFFTEST", res.extracted[0].second.readText())
    }

    @Test
    fun `extracts deflated bank from mixed archive with encrypted readme`() {
        val plainBank = ByteArray(8192) { i -> ((i * 31 + 7) and 0xFF).toByte() }
        val zipFile = buildSyntheticZip(
            target = tempFolder.newFile("mixed_encrypted_deflate.zip"),
            entries = listOf(
                Triple("README.txt", "secret-note".toByteArray(), true),
                Triple("sound/voice_zh.assets.bank", plainBank, false)
            ),
            deflatedEntryNames = setOf("sound/voice_zh.assets.bank")
        )
        val stage = tempFolder.newFolder("stage_deflate_ok")
        val res = SafeZipExtractor.extractFromFile(
            zipFile = zipFile,
            stagingDir = stage,
            entryFilter = { it.endsWith(".bank") }
        )
        assertEquals(1, res.extracted.size)
        assertEquals(1, res.skippedCount)
        assertEquals("sound/voice_zh.assets.bank", res.extracted[0].first)
        assertArrayEquals(plainBank, res.extracted[0].second.readBytes())
    }

    @Test
    fun `rejects encrypted selected bank with Chinese error message`() {
        val zipFile = buildSyntheticZip(
            target = tempFolder.newFile("encrypted_bank.zip"),
            entries = listOf(
                Triple("mod/voice_zh.assets.bank", "CIPHER".toByteArray(), true)
            )
        )
        val stage = tempFolder.newFolder("stage_fail")
        val err = runCatching {
            SafeZipExtractor.extractFromFile(
                zipFile = zipFile,
                stagingDir = stage,
                entryFilter = { it.endsWith(".bank") }
            )
        }.exceptionOrNull()
        val msg = err?.message.orEmpty()
        assertTrue("Expected encrypted error, got: $err", msg.contains("加密"))
        assertTrue("Expected target entry name in error, got: $err", msg.contains("voice_zh.assets.bank"))
    }

    @Test
    fun `detects encrypted entry inside ZIP64 central directory`() {
        val zip64File = buildSyntheticZip(
            target = tempFolder.newFile("zip64_encrypted.zip"),
            entries = listOf(
                Triple("sound/secret_mod.bank", "DATA".toByteArray(), true)
            ),
            useZip64Eocd = true
        )
        val encrypted = SafeZipExtractor.findEncryptedEntryNames(zip64File)
        assertTrue("sound/secret_mod.bank" in encrypted)
        assertTrue(SafeZipExtractor.containsEncryptedZipEntry(zip64File))
    }

    @Test
    fun `throws CancellationException when cancelled before extraction`() {
        val zipFile = tempFolder.newFile("plain.zip")
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            zos.putNextEntry(ZipEntry("test.bank"))
            zos.write("hello".toByteArray())
            zos.closeEntry()
        }
        val stage = tempFolder.newFolder("stage_cancel")
        val err = runCatching {
            SafeZipExtractor.extractFromFile(
                zipFile = zipFile,
                stagingDir = stage,
                entryFilter = { it.endsWith(".bank") },
                isCancelled = { true }
            )
        }.exceptionOrNull()
        assertTrue("Expected CancellationException, got $err", err is CancellationException)
    }
}
