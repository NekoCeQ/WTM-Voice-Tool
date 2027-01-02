package com.wtmt.voicechanger

import com.wtmt.voicechanger.data.ArchiveFormat
import com.wtmt.voicechanger.data.ArchiveFormatDetector
import com.wtmt.voicechanger.data.SafeArchiveExtractor
import com.wtmt.voicechanger.data.SafeRarExtractor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.CRC32

class SafeRarExtractorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun extractValidRar4() {
        val payload = "RAR4_TEST_BANK_CONTENT".toByteArray(Charsets.UTF_8)
        val rarFile = tempFolder.newFile("valid_v4.rar").apply {
            writeBytes(buildRar4(listOf(RarEntrySpec("sound/voice_zh.assets.bank", payload))))
        }
        val stagingDir = tempFolder.newFolder("out_v4")

        val result = SafeRarExtractor.extractFromFile(
            rarFile = rarFile,
            stagingDir = stagingDir,
            entryFilter = { it.endsWith(".bank") }
        )

        assertEquals(1, result.extracted.size)
        assertEquals("sound/voice_zh.assets.bank", result.extracted[0].first)
        assertArrayEquals(payload, result.extracted[0].second.readBytes())
    }

    @Test
    fun extractValidRar5WithChinesePath() {
        val payload = "RAR5_CHINESE_BANK_CONTENT".toByteArray(Charsets.UTF_8)
        val rarFile = tempFolder.newFile("valid_v5.rar").apply {
            writeBytes(buildRar5(listOf(RarEntrySpec("语音包/voice_zh.assets.bank", payload))))
        }
        val stagingDir = tempFolder.newFolder("out_v5")

        val result = SafeRarExtractor.extractFromFile(
            rarFile = rarFile,
            stagingDir = stagingDir,
            entryFilter = { it.endsWith(".bank") }
        )

        assertEquals(1, result.extracted.size)
        assertEquals("语音包/voice_zh.assets.bank", result.extracted[0].first)
        assertArrayEquals(payload, result.extracted[0].second.readBytes())
    }

    @Test
    fun rejectPathTraversalInRar4AndRar5() {
        val payload = "EVIL".toByteArray(Charsets.UTF_8)

        val rar4File = tempFolder.newFile("evil_v4.rar").apply {
            writeBytes(buildRar4(listOf(RarEntrySpec("../evil.bank", payload))))
        }
        val staging4 = tempFolder.newFolder("out_evil_v4")
        val evilOut4 = File(staging4.parentFile, "evil.bank")
        try {
            SafeRarExtractor.extractFromFile(rar4File, staging4, { true })
            fail("Expected RAR4 path traversal rejection")
        } catch (e: Throwable) {
            assertTrue("Unexpected message: ${e.message}", e.message.orEmpty().contains("非法路径穿越"))
            assertFalse(evilOut4.exists())
        }

        val rar5File = tempFolder.newFile("evil_v5.rar").apply {
            writeBytes(buildRar5(listOf(RarEntrySpec("../evil.bank", payload))))
        }
        val staging5 = tempFolder.newFolder("out_evil_v5")
        val evilOut5 = File(staging5.parentFile, "evil.bank")
        try {
            SafeRarExtractor.extractFromFile(rar5File, staging5, { true })
            fail("Expected RAR5 path traversal rejection")
        } catch (e: Throwable) {
            assertTrue("Unexpected message: ${e.message}", e.message.orEmpty().contains("非法路径穿越"))
            assertFalse(evilOut5.exists())
        }
    }

    @Test
    fun rejectEncryptedRar5HeaderAndEntry() {
        val encHeaderFile = tempFolder.newFile("enc_header_v5.rar").apply {
            writeBytes(buildRar5(emptyList(), encryptArchiveHeader = true))
        }
        val staging1 = tempFolder.newFolder("out_enc_header")
        try {
            SafeRarExtractor.extractFromFile(encHeaderFile, staging1, { true })
            fail("Expected encrypted header rejection")
        } catch (e: Throwable) {
            assertEquals(ArchiveFormatDetector.ENCRYPTED_ARCHIVE_ERROR_MESSAGE, e.message)
        }

        val payload = "SECRET".toByteArray(Charsets.UTF_8)
        val encEntryFile = tempFolder.newFile("enc_entry_v5.rar").apply {
            writeBytes(buildRar5(listOf(RarEntrySpec("voice.bank", payload, encrypted = true))))
        }
        val staging2 = tempFolder.newFolder("out_enc_entry")
        try {
            SafeRarExtractor.extractFromFile(encEntryFile, staging2, { true })
            fail("Expected encrypted entry rejection")
        } catch (e: Throwable) {
            assertEquals(ArchiveFormatDetector.ENCRYPTED_ARCHIVE_ERROR_MESSAGE, e.message)
        }
    }

    @Test
    fun rejectSplitRar5ByFlagAndFileName() {
        val payload = "SPLIT".toByteArray(Charsets.UTF_8)
        val splitFlagFile = tempFolder.newFile("split_flag_v5.rar").apply {
            writeBytes(buildRar5(listOf(RarEntrySpec("voice.bank", payload)), multiVolume = true))
        }
        val staging1 = tempFolder.newFolder("out_split_flag")
        try {
            SafeRarExtractor.extractFromFile(splitFlagFile, staging1, { true })
            fail("Expected split volume flag rejection")
        } catch (e: Throwable) {
            assertEquals(ArchiveFormatDetector.SPLIT_RAR_ERROR_MESSAGE, e.message)
        }

        val normalRar5 = tempFolder.newFile("pack.part1.rar").apply {
            writeBytes(buildRar5(listOf(RarEntrySpec("voice.bank", payload))))
        }
        val staging2 = tempFolder.newFolder("out_split_name")
        try {
            SafeArchiveExtractor.extractFromFile(normalRar5, staging2, { true }, sourceName = "pack.part1.rar")
            fail("Expected split volume filename rejection")
        } catch (e: Throwable) {
            assertEquals(ArchiveFormatDetector.SPLIT_RAR_ERROR_MESSAGE, e.message)
        }
    }

    @Test
    fun rejectOversizedDeclaredUnpackedSizeInRar5() {
        val rarFile = tempFolder.newFile("huge_v5.rar").apply {
            writeBytes(
                buildRar5(
                    listOf(
                        RarEntrySpec(
                            name = "huge.bank",
                            data = byteArrayOf(1, 2, 3, 4),
                            declaredUnpackedSize = 2L * 1024L * 1024L * 1024L
                        )
                    )
                )
            )
        }
        val staging = tempFolder.newFolder("out_huge")
        try {
            SafeRarExtractor.extractFromFile(rarFile, staging, { true })
            fail("Expected oversized declared size rejection")
        } catch (e: Throwable) {
            assertTrue("Unexpected message: ${e.message}", e.message.orEmpty().contains("安全熔断"))
        }
    }

    @Test
    fun rejectOverlyDeepDirectoryInRar5() {
        val payload = "DEEP".toByteArray(Charsets.UTF_8)
        val rarFile = tempFolder.newFile("deep_v5.rar").apply {
            writeBytes(buildRar5(listOf(RarEntrySpec("a/b/c/d/e/f/g/voice.bank", payload))))
        }
        val staging = tempFolder.newFolder("out_deep")
        try {
            SafeRarExtractor.extractFromFile(rarFile, staging, { true })
            fail("Expected deep directory rejection")
        } catch (e: Throwable) {
            assertTrue("Unexpected message: ${e.message}", e.message.orEmpty().contains("层级超过"))
        }
    }

    @Test
    fun detectArchiveFormatsAndRejectDisguisedPng() {
        val zipSig = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00, 0x00, 0x00)
        val rar4Sig = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00)
        val rar5Sig = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)
        val pngSig = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

        assertEquals(ArchiveFormat.ZIP, ArchiveFormatDetector.detect(zipSig))
        assertEquals(ArchiveFormat.RAR4, ArchiveFormatDetector.detect(rar4Sig))
        assertEquals(ArchiveFormat.RAR5, ArchiveFormatDetector.detect(rar5Sig))
        assertEquals(ArchiveFormat.UNKNOWN, ArchiveFormatDetector.detect(pngSig))

        val disguisedFile = tempFolder.newFile("fake.rar").apply { writeBytes(pngSig) }
        val staging = tempFolder.newFolder("out_fake")
        try {
            SafeArchiveExtractor.extractFromFile(disguisedFile, staging, { true })
            fail("Expected unknown archive rejection")
        } catch (e: Throwable) {
            assertEquals(ArchiveFormatDetector.NOT_ARCHIVE_ERROR_MESSAGE, e.message)
        }
    }

    private data class RarEntrySpec(
        val name: String,
        val data: ByteArray,
        val declaredUnpackedSize: Long = data.size.toLong(),
        val encrypted: Boolean = false
    )

    // --- Synthetic RAR4 builder (Store method 0x30) ---
    private fun buildRar4(entries: List<RarEntrySpec>): ByteArray {
        val out = ByteArrayOutputStream()
        // Marker block: Rar!\x1a\x07\x00
        out.write(byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00))

        // Main archive header (type 0x73)
        val mainBody = ByteArrayOutputStream()
        writeU8(mainBody, 0x73) // head_type
        writeU16LE(mainBody, 0x0000) // head_flags
        writeU16LE(mainBody, 13) // head_size
        mainBody.write(ByteArray(6)) // reserved1 + reserved2
        out.write(wrapRar4Block(mainBody.toByteArray()))

        for (entry in entries) {
            val nameBytes = entry.name.toByteArray(Charsets.US_ASCII)
            val dataCrc = crc32(entry.data)
            val headerSize = 32 + nameBytes.size

            val body = ByteArrayOutputStream()
            writeU8(body, 0x74) // file header type
            writeU16LE(body, 0x8000) // LONG_BLOCK flag
            writeU16LE(body, headerSize)
            writeU32LE(body, entry.data.size.toLong()) // pack_size
            writeU32LE(body, entry.declaredUnpackedSize) // unp_size
            writeU8(body, 0) // host_os (MS-DOS)
            writeU32LE(body, dataCrc) // file_crc
            writeU32LE(body, 0L) // ftime
            writeU8(body, 29) // unp_ver (2.9)
            writeU8(body, 0x30) // method (Store)
            writeU16LE(body, nameBytes.size) // name_size
            writeU32LE(body, 0x20L) // file_attr
            body.write(nameBytes)

            out.write(wrapRar4Block(body.toByteArray()))
            out.write(entry.data)
        }

        // End of archive block (type 0x7B)
        val endBody = ByteArrayOutputStream()
        writeU8(endBody, 0x7B)
        writeU16LE(endBody, 0x4000)
        writeU16LE(endBody, 7)
        out.write(wrapRar4Block(endBody.toByteArray()))

        return out.toByteArray()
    }

    private fun wrapRar4Block(bodyWithoutCrc: ByteArray): ByteArray {
        val crc16 = (crc32(bodyWithoutCrc) and 0xFFFFL).toInt()
        val out = ByteArrayOutputStream(2 + bodyWithoutCrc.size)
        writeU16LE(out, crc16)
        out.write(bodyWithoutCrc)
        return out.toByteArray()
    }

    // --- Synthetic RAR5 builder (Store method 0) ---
    private fun buildRar5(
        entries: List<RarEntrySpec>,
        multiVolume: Boolean = false,
        encryptArchiveHeader: Boolean = false
    ): ByteArray {
        val out = ByteArrayOutputStream()
        // RAR5 signature: Rar!\x1a\x07\x01\x00
        out.write(byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00))

        if (encryptArchiveHeader) {
            val encBody = ByteArrayOutputStream()
            writeVInt(encBody, 4L) // BLOCK_TYPE_ARC_ENCRYPT
            writeVInt(encBody, 0L) // header flags
            writeVInt(encBody, 0L) // encryption version
            writeVInt(encBody, 0L) // encryption flags
            encBody.write(0) // KDF count
            encBody.write(ByteArray(16)) // salt
            out.write(wrapRar5Block(encBody.toByteArray()))
            return out.toByteArray()
        }

        // Main archive header (type 1)
        val mainBody = ByteArrayOutputStream()
        writeVInt(mainBody, 1L) // BLOCK_TYPE_MAIN
        writeVInt(mainBody, 0L) // header flags
        val arcFlags = if (multiVolume) 0x01L else 0x00L
        writeVInt(mainBody, arcFlags)
        out.write(wrapRar5Block(mainBody.toByteArray()))

        for (entry in entries) {
            val nameBytes = entry.name.toByteArray(Charsets.UTF_8)
            val extra = ByteArrayOutputStream()
            if (entry.encrypted) {
                val cryptoPayload = ByteArrayOutputStream()
                writeVInt(cryptoPayload, 0L) // version
                writeVInt(cryptoPayload, 0L) // flags
                cryptoPayload.write(0) // KDF count
                cryptoPayload.write(ByteArray(16)) // salt
                cryptoPayload.write(ByteArray(16)) // IV
                val cpBytes = cryptoPayload.toByteArray()
                writeVInt(extra, 1L + cpBytes.size.toLong()) // field size = type vint + payload
                writeVInt(extra, 1L) // EXTRA_ID_CRYPTO
                extra.write(cpBytes)
            }
            val extraBytes = extra.toByteArray()

            val headerFlags = 0x02L or (if (extraBytes.isNotEmpty()) 0x01L else 0x00L) // HFL_DATA | optional HFL_EXTRA
            val body = ByteArrayOutputStream()
            writeVInt(body, 2L) // BLOCK_TYPE_FILE
            writeVInt(body, headerFlags)
            if (extraBytes.isNotEmpty()) {
                writeVInt(body, extraBytes.size.toLong())
            }
            writeVInt(body, entry.data.size.toLong()) // data area size
            writeVInt(body, 0x04L) // file flags: CRC32 present
            writeVInt(body, entry.declaredUnpackedSize)
            writeVInt(body, 0x20L) // attributes
            writeU32LE(body, crc32(entry.data))
            writeVInt(body, 0L) // compression info: Store (v0, method 0, dict 0)
            writeVInt(body, 0L) // host OS (Windows)
            writeVInt(body, nameBytes.size.toLong())
            body.write(nameBytes)
            if (extraBytes.isNotEmpty()) {
                body.write(extraBytes)
            }

            out.write(wrapRar5Block(body.toByteArray()))
            out.write(entry.data)
        }

        // End of archive block (type 5)
        val endBody = ByteArrayOutputStream()
        writeVInt(endBody, 5L) // BLOCK_TYPE_ENDARC
        writeVInt(endBody, 0L)
        writeVInt(endBody, 0L)
        out.write(wrapRar5Block(endBody.toByteArray()))

        return out.toByteArray()
    }

    private fun wrapRar5Block(headerBody: ByteArray): ByteArray {
        val sizeAndBody = ByteArrayOutputStream()
        writeVInt(sizeAndBody, headerBody.size.toLong())
        sizeAndBody.write(headerBody)
        val payload = sizeAndBody.toByteArray()
        val crc = crc32(payload)

        val out = ByteArrayOutputStream(4 + payload.size)
        writeU32LE(out, crc)
        out.write(payload)
        return out.toByteArray()
    }

    private fun writeVInt(out: ByteArrayOutputStream, value: Long) {
        var v = value
        while (true) {
            var b = (v and 0x7FL).toInt()
            v = v ushr 7
            if (v != 0L) {
                b = b or 0x80
                out.write(b)
            } else {
                out.write(b)
                break
            }
        }
    }

    private fun writeU8(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
    }

    private fun writeU16LE(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
    }

    private fun writeU32LE(out: ByteArrayOutputStream, value: Long) {
        out.write((value and 0xFFL).toInt())
        out.write(((value ushr 8) and 0xFFL).toInt())
        out.write(((value ushr 16) and 0xFFL).toInt())
        out.write(((value ushr 24) and 0xFFL).toInt())
    }

    private fun crc32(data: ByteArray): Long {
        val c = CRC32()
        c.update(data)
        return c.value
    }
}
