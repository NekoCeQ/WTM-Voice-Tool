package com.wtmt.voicechanger

import com.wtmt.voicechanger.fmod.AudioLoudnessProcessor
import com.wtmt.voicechanger.fmod.DecodedAudio
import com.wtmt.voicechanger.fmod.FmodBankParser
import com.wtmt.voicechanger.fmod.FmodBankRepacker
import com.wtmt.voicechanger.fmod.Fsb5ExtraChunk
import com.wtmt.voicechanger.fmod.Fsb5Mode
import com.wtmt.voicechanger.fmod.Fsb5SampleInfo
import com.wtmt.voicechanger.fmod.FsbAudioCodec
import com.wtmt.voicechanger.fmod.SampleDecoderSession
import com.wtmt.voicechanger.fmod.SndhOffsetMode
import com.wtmt.voicechanger.fmod.VolumeBoostPreset
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class FmodTransplantTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `transplants matching Vorbis samples into nested LIST-PROJ-SNDH mobile bank`() {
        val mobileBnki = ByteArray(32) { (0xA0 + it).toByte() }
        val pcBnki = ByteArray(32) { (0x10 + it).toByte() }

        val mobAudio0 = ByteArray(64) { 0x11 }
        val mobAudio1 = ByteArray(96) { 0x22 }
        val mobAudio2 = ByteArray(64) { 0x33 }
        val mobChunk11 = byteArrayOf(0x09, 0xAD.toByte(), 0xE8.toByte(), 0x56, 0, 0, 0, 0)

        val pcAudio1 = ByteArray(160) { 0x77 }
        val pcChunk11 = byteArrayOf(0xCA.toByte(), 0x95.toByte(), 0x52, 0x35, 0x10, 0, 0, 0)
        val pcChunk13 = byteArrayOf(0x00, 0xFE.toByte(), 0x7F, 0x3F)

        val mobFsb = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("voice_message_artillery_1", 44100, 1, 21000, null, null, mobAudio0, listOf(Fsb5ExtraChunk(11, mobChunk11))),
                FmodBankRepacker.BuiltSample("voice_message_artillery_open_fire_v1", 44100, 1, 65000, null, null, mobAudio1, listOf(Fsb5ExtraChunk(11, mobChunk11))),
                FmodBankRepacker.BuiltSample("voice_message_artillery_2", 44100, 1, 16000, null, null, mobAudio2, listOf(Fsb5ExtraChunk(11, mobChunk11)))
            ),
            mode = Fsb5Mode.VORBIS,
            version = 1,
            headerTailBytes = ByteArray(32) { (0x50 + it).toByte() }
        )

        val pcFsb = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("voice_message_artillery_open_fire_v1", 48000, 1, 135609, null, null, pcAudio1, listOf(Fsb5ExtraChunk(11, pcChunk11), Fsb5ExtraChunk(13, pcChunk13))),
                FmodBankRepacker.BuiltSample("pc_only_drone_line", 48000, 1, 40000, null, null, ByteArray(64) { 0x66 }, listOf(Fsb5ExtraChunk(11, pcChunk11)))
            ),
            mode = Fsb5Mode.VORBIS,
            version = 1,
            headerTailBytes = ByteArray(32) { (0x20 + it).toByte() }
        )

        val mobileBankFile = buildFmod202Bank(tempFolder.newFile("mobile.assets.bank"), mobileBnki, mobFsb)
        val pcBankFile = buildFmod202Bank(tempFolder.newFile("pc.assets.bank"), pcBnki, pcFsb)
        val outputFile = tempFolder.newFile("transplanted.assets.bank")

        // Verify parser detects nested SNDH inside LIST/PROJ
        val parsedMob = FmodBankParser.parse(mobileBankFile).getOrThrow()
        assertNotNull(parsedMob.sndhChunk)
        assertEquals(SndhOffsetMode.ABSOLUTE_FILE, parsedMob.sndhMode)
        assertEquals(3, parsedMob.totalSubsounds)

        // Execute lossless sample transplant
        val result = FmodBankRepacker.transplantMatchingSamples(
            mobileTemplateFile = mobileBankFile,
            pcSourceFile = pcBankFile,
            outputFile = outputFile
        ).getOrThrow()

        assertEquals(1, result.matchedCount)
        assertEquals(2, result.preservedOriginalCount)
        assertEquals(3, result.totalMobileSlots)
        assertEquals(Fsb5Mode.VORBIS, result.codecMode)

        // Re-parse transplanted bank and verify nested SNDH, alignment, GUID preservation, and audio slices
        val outInfo = FmodBankParser.parse(outputFile).getOrThrow()
        assertNotNull(outInfo.sndhChunk)
        assertEquals(SndhOffsetMode.ABSOLUTE_FILE, outInfo.sndhMode)
        assertEquals(1, outInfo.fsb5Blocks.size)

        val outBlock = outInfo.fsb5Blocks[0]
        assertEquals(0L, outBlock.fileOffset % 32L)
        assertEquals(outBlock.fileOffset, outInfo.sndhEntries[0].offset)
        assertEquals(outBlock.totalSize, outInfo.sndhEntries[0].size)
        assertEquals(3, outBlock.samples.size)

        // Slot 0 preserved from Mobile
        assertEquals("voice_message_artillery_1", outBlock.samples[0].name)
        assertEquals(21000L, outBlock.samples[0].numSamples)
        assertArrayEquals(mobAudio0, FmodBankParser.extractSampleRawBytes(outputFile, outBlock, outBlock.samples[0]).getOrThrow())

        // Slot 1 transplanted losslessly from PC (preserving VORBISDATA chunk 11 and raw payload; stripping chunk 13 absent from mobile template)
        assertEquals("voice_message_artillery_open_fire_v1", outBlock.samples[1].name)
        assertEquals(48000, outBlock.samples[1].sampleRate)
        assertEquals(135609L, outBlock.samples[1].numSamples)
        assertEquals(listOf(11), outBlock.samples[1].rawExtraChunks.map { it.type })
        assertArrayEquals(pcChunk11, outBlock.samples[1].rawExtraChunks[0].data)
        assertArrayEquals(pcAudio1, FmodBankParser.extractSampleRawBytes(outputFile, outBlock, outBlock.samples[1]).getOrThrow())

        // Slot 2 preserved from Mobile
        assertEquals("voice_message_artillery_2", outBlock.samples[2].name)
        assertArrayEquals(mobAudio2, FmodBankParser.extractSampleRawBytes(outputFile, outBlock, outBlock.samples[2]).getOrThrow())

        // Verify Mobile BNKI GUID is intact inside output file
        val outBytes = outputFile.readBytes()
        val bnkiIndex = indexOfBytes(outBytes, "BNKI".toByteArray(Charsets.US_ASCII))
        assertTrue(bnkiIndex > 0)
        assertArrayEquals(mobileBnki, outBytes.copyOfRange(bnkiIndex + 8, bnkiIndex + 40))
    }

    @Test
    fun `transplants Vorbis source into dual-block FADPCM+Vorbis mobile template and preserves block 2`() {
        val mobileBnki = ByteArray(32) { (0xB0 + it).toByte() }
        val srcBnki = ByteArray(32) { (0x20 + it).toByte() }

        val origFadpcm0 = FsbAudioCodec.encodeFromPcm16(ShortArray(256) { 1000 }, 1, Fsb5Mode.FADPCM)
        val origFadpcm1 = FsbAudioCodec.encodeFromPcm16(ShortArray(256) { -1000 }, 1, Fsb5Mode.FADPCM)
        val peakChunk0 = Fsb5ExtraChunk(13, byteArrayOf(0x00, 0x28, 0xA7.toByte(), 0x3E))
        val peakChunk1 = Fsb5ExtraChunk(13, byteArrayOf(0x00, 0xFA.toByte(), 0x07, 0x3F))
        val mobBlock0 = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("cannon_mid_close-001", 44100, 1, 256, null, null, origFadpcm0, listOf(peakChunk0)),
                FmodBankRepacker.BuiltSample("gunner_reload_1", 44100, 1, 256, null, null, origFadpcm1, listOf(peakChunk1))
            ),
            mode = Fsb5Mode.FADPCM,
            version = 1
        )
        val block1Payload = ByteArray(96) { 0x44 }
        val mobBlock1 = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("ambient_wind_loop", 44100, 1, 12000, null, null, block1Payload)
            ),
            mode = Fsb5Mode.VORBIS,
            version = 1
        )
        // Stereo 48kHz Vorbis source with non-256 frame count (like SEROKOV click: ch=2, num_s=12474 -> mobile ch=1)
        val srcVorbisBlock = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("cannon_mid_close-001", 48000, 2, 300, null, null, ByteArray(128) { 0x55 })
            ),
            mode = Fsb5Mode.VORBIS,
            version = 1
        )

        val mobileFile = buildMultiBlockFmod202Bank(
            tempFolder.newFile("mobile_base.assets.bank"),
            mobileBnki,
            listOf(mobBlock0, mobBlock1)
        )
        val srcFile = buildFmod202Bank(tempFolder.newFile("serokov_base.assets.bank"), srcBnki, srcVorbisBlock)
        val outputFile = tempFolder.newFile("rebuilt_base.assets.bank")

        val parsedMob = FmodBankParser.parse(mobileFile).getOrThrow()
        assertEquals(2, parsedMob.chunks.count { it.fourCC == "SND " })
        assertEquals(2, parsedMob.fsb5Blocks.size)
        assertFalse(parsedMob.hasCorruptedSndh)
        assertNull(FmodBankParser.inspectHeaderSndhCorruption(mobileFile.readBytes(), mobileFile.length()))

        val mockDecoderFactory: () -> SampleDecoderSession = {
            object : SampleDecoderSession {
                override fun decode(sample: Fsb5SampleInfo, rawBytes: ByteArray): DecodedAudio {
                    // 300 stereo frames at 48kHz -> resampled to ~275 mono frames at 44.1kHz -> aligned to 512 FADPCM frames
                    return DecodedAudio(ShortArray(300 * 2) { (it * 30).toShort() }, 48000, 2)
                }
                override fun close() {}
            }
        }

        val res = FmodBankRepacker.transplantMatchingSamples(
            mobileTemplateFile = mobileFile,
            pcSourceFile = srcFile,
            outputFile = outputFile,
            externalSampleDecoderFactory = mockDecoderFactory
        ).getOrThrow()

        assertEquals(1, res.matchedCount)
        assertEquals(1, res.preservedOriginalCount)
        assertEquals(Fsb5Mode.FADPCM, res.codecMode)

        val outInfo = FmodBankParser.parse(outputFile).getOrThrow()
        assertFalse(outInfo.hasCorruptedSndh)
        assertEquals(2, outInfo.chunks.count { it.fourCC == "SND " })
        assertEquals(2, outInfo.fsb5Blocks.size)
        val b0 = outInfo.fsb5Blocks[0]
        val b1 = outInfo.fsb5Blocks[1]
        assertEquals(Fsb5Mode.FADPCM, b0.mode)
        assertEquals(Fsb5Mode.VORBIS, b1.mode)
        assertEquals(0L, b0.fileOffset % 32L)
        assertEquals(0L, b1.fileOffset % 32L)
        assertEquals(0L, (b0.baseHeaderSize + b0.sampleHeaderSize + b0.nameTableSize) % 32L)
        assertEquals(b0.fileOffset, outInfo.sndhEntries[0].offset)
        assertEquals(b1.fileOffset, outInfo.sndhEntries[1].offset)
        assertEquals(44100, b0.samples[0].sampleRate)
        assertEquals(1, b0.samples[0].channels)
        assertEquals(0L, b0.samples[0].numSamples % 256L)
        assertEquals(512L, b0.samples[0].numSamples)
        assertTrue(b0.samples[0].rawExtraChunks.any { it.type == 13 })
        assertArrayEquals(
            block1Payload,
            FmodBankParser.extractSampleRawBytes(outputFile, b1, b1.samples[0]).getOrThrow()
        )
    }

    @Test
    fun `in-place fixed-offset transplant keeps mobile_base offsets and lobby UI identical while patching combat sounds`() {
        val mobileBnki = ByteArray(32) { (0xC0 + it).toByte() }
        val srcBnki = ByteArray(32) { (0x30 + it).toByte() }

        val origCannonFadpcm = FsbAudioCodec.encodeFromPcm16(ShortArray(512) { 1000 }, 1, Fsb5Mode.FADPCM)
        val origClickFadpcm = FsbAudioCodec.encodeFromPcm16(ShortArray(256) { -2000 }, 1, Fsb5Mode.FADPCM)
        val mobBlock0 = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("cannon_mid_close-001", 44100, 1, 512, null, null, origCannonFadpcm),
                FmodBankRepacker.BuiltSample("click", 44100, 1, 256, null, null, origClickFadpcm)
            ),
            mode = Fsb5Mode.FADPCM,
            version = 1
        )
        val block1Payload = ByteArray(96) { 0x44 }
        val mobBlock1 = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("garage_amb_loop", 44100, 1, 12000, null, null, block1Payload)
            ),
            mode = Fsb5Mode.VORBIS,
            version = 1
        )
        val srcVorbisBlock = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("cannon_mid_close-001", 48000, 2, 800, null, null, ByteArray(128) { 0x55 }),
                FmodBankRepacker.BuiltSample("click", 44100, 2, 600, null, null, ByteArray(128) { 0x66 })
            ),
            mode = Fsb5Mode.VORBIS,
            version = 1
        )

        val mobileFile = buildMultiBlockFmod202Bank(
            tempFolder.newFile("mobile_base_inplace.assets.bank"),
            mobileBnki,
            listOf(mobBlock0, mobBlock1)
        )
        val srcFile = buildFmod202Bank(tempFolder.newFile("src_inplace.assets.bank"), srcBnki, srcVorbisBlock)
        val outputFile = tempFolder.newFile("out_inplace.assets.bank")

        val mockDecoderFactory: () -> SampleDecoderSession = {
            object : SampleDecoderSession {
                override fun decode(sample: Fsb5SampleInfo, rawBytes: ByteArray): DecodedAudio {
                    return DecodedAudio(ShortArray(800 * 2) { 12000 }, 48000, 2)
                }
                override fun close() {}
            }
        }

        val res = FmodBankRepacker.transplantMatchingSamples(
            mobileTemplateFile = mobileFile,
            pcSourceFile = srcFile,
            outputFile = outputFile,
            externalSampleDecoderFactory = mockDecoderFactory,
            preserveFixedOffsets = true
        ).getOrThrow()

        // Only cannon_mid_close-001 patched; click preserved untouched
        assertEquals(1, res.matchedCount)
        assertEquals(1, res.preservedOriginalCount)

        val origBytes = mobileFile.readBytes()
        val outBytes = outputFile.readBytes()
        assertEquals(origBytes.size, outBytes.size)

        val origInfo = FmodBankParser.parse(mobileFile).getOrThrow()
        val outInfo = FmodBankParser.parse(outputFile).getOrThrow()
        assertFalse(outInfo.hasCorruptedSndh)
        assertEquals(origInfo.fsb5Blocks[0].dataFileOffset, outInfo.fsb5Blocks[0].dataFileOffset)
        assertEquals(origInfo.fsb5Blocks[1].fileOffset, outInfo.fsb5Blocks[1].fileOffset)

        // All RIFF + LIST + SNDH + FSB5 headers/nameTable bytes before audio data are bit-for-bit identical
        val dataStart = origInfo.fsb5Blocks[0].dataFileOffset.toInt()
        assertArrayEquals(origBytes.copyOfRange(0, dataStart), outBytes.copyOfRange(0, dataStart))

        // Lobby UI 'click' audio bytes are bit-for-bit identical to original
        val origClickRaw = FmodBankParser.extractSampleRawBytes(mobileFile, origInfo.fsb5Blocks[0], origInfo.fsb5Blocks[0].samples[1]).getOrThrow()
        val outClickRaw = FmodBankParser.extractSampleRawBytes(outputFile, outInfo.fsb5Blocks[0], outInfo.fsb5Blocks[0].samples[1]).getOrThrow()
        assertArrayEquals(origClickRaw, outClickRaw)

        // Combat 'cannon_mid_close-001' audio bytes were patched in-place at the exact same offset & size
        val origCannonRaw = FmodBankParser.extractSampleRawBytes(mobileFile, origInfo.fsb5Blocks[0], origInfo.fsb5Blocks[0].samples[0]).getOrThrow()
        val outCannonRaw = FmodBankParser.extractSampleRawBytes(outputFile, outInfo.fsb5Blocks[0], outInfo.fsb5Blocks[0].samples[0]).getOrThrow()
        assertEquals(origCannonRaw.size, outCannonRaw.size)
        assertFalse(origCannonRaw.contentEquals(outCannonRaw))

        // Block 1 (garage ambience) is bit-for-bit identical
        assertArrayEquals(
            block1Payload,
            FmodBankParser.extractSampleRawBytes(outputFile, outInfo.fsb5Blocks[1], outInfo.fsb5Blocks[1].samples[0]).getOrThrow()
        )
    }

    @Test
    fun `detects out-of-bounds and overlapping SNDH corruption`() {
        val bnki = ByteArray(32) { 0x33 }
        val block0 = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(FmodBankRepacker.BuiltSample("shot_01", 44100, 1, 256, null, null, ByteArray(256) { 0x12 })),
            mode = Fsb5Mode.VORBIS,
            version = 1
        )
        val block1 = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(FmodBankRepacker.BuiltSample("amb_01", 44100, 1, 256, null, null, ByteArray(128) { 0x34 })),
            mode = Fsb5Mode.VORBIS,
            version = 1
        )
        val healthyFile = buildMultiBlockFmod202Bank(tempFolder.newFile("healthy.assets.bank"), bnki, listOf(block0, block1))
        val healthyBytes = healthyFile.readBytes()
        assertNull(FmodBankParser.inspectHeaderSndhCorruption(healthyBytes, healthyBytes.size.toLong()))

        val sndhIdx = indexOfBytes(healthyBytes, "SNDH".toByteArray(Charsets.US_ASCII))
        assertTrue(sndhIdx > 0)

        // 1. Out-of-bounds entry 2 (points past EOF, like SEROKOV mobile_base)
        val oobBytes = healthyBytes.copyOf()
        val oobBb = ByteBuffer.wrap(oobBytes).order(ByteOrder.LITTLE_ENDIAN)
        oobBb.putInt(sndhIdx + 8 + 4 + 8, oobBytes.size + 4096)
        val oobFile = tempFolder.newFile("oob.assets.bank").apply { writeBytes(oobBytes) }
        assertNotNull(FmodBankParser.inspectHeaderSndhCorruption(oobBytes, oobBytes.size.toLong()))
        assertTrue(FmodBankParser.parse(oobFile).getOrThrow().hasCorruptedSndh)

        // 2. Overlapping entry 2 (points into the middle of block 0, like SEROKOV mobile)
        val overlapBytes = healthyBytes.copyOf()
        val ovBb = ByteBuffer.wrap(overlapBytes).order(ByteOrder.LITTLE_ENDIAN)
        val block0Off = ovBb.getInt(sndhIdx + 8 + 4)
        ovBb.putInt(sndhIdx + 8 + 4 + 8, block0Off + 64)
        assertNotNull(FmodBankParser.inspectHeaderSndhCorruption(overlapBytes, overlapBytes.size.toLong()))
    }

    private fun buildMultiBlockFmod202Bank(target: File, bnkiPayload: ByteArray, blocks: List<ByteArray>): File {
        fun u32(v: Int): ByteArray = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()

        val sndhSize = 4 + blocks.size * 8
        val projBody = ByteArrayOutputStream()
        projBody.write("PROJ".toByteArray(Charsets.US_ASCII))
        projBody.write("BNKI".toByteArray(Charsets.US_ASCII))
        projBody.write(u32(bnkiPayload.size))
        projBody.write(bnkiPayload)
        val sndhRelOffsetInProj = projBody.size()
        projBody.write("SNDH".toByteArray(Charsets.US_ASCII))
        projBody.write(u32(sndhSize))
        projBody.write(u32(524293))
        repeat(blocks.size) {
            projBody.write(u32(0))
            projBody.write(u32(0))
        }
        val projBytes = projBody.toByteArray()

        val out = ByteArrayOutputStream()
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        out.write(u32(0))
        out.write("FEV ".toByteArray(Charsets.US_ASCII))
        out.write("FMT ".toByteArray(Charsets.US_ASCII))
        out.write(u32(8))
        out.write(u32(142))
        out.write(u32(140))
        val listDataOffset = out.size() + 8
        out.write("LIST".toByteArray(Charsets.US_ASCII))
        out.write(u32(projBytes.size))
        out.write(projBytes)
        if (projBytes.size % 2 != 0) out.write(0)

        val absOffsets = IntArray(blocks.size)
        for (i in blocks.indices) {
            val payloadStart = out.size() + 8
            val pad = (32 - (payloadStart % 32)) % 32
            absOffsets[i] = payloadStart + pad
            val chunkSize = pad + blocks[i].size
            out.write("SND ".toByteArray(Charsets.US_ASCII))
            out.write(u32(chunkSize))
            if (pad > 0) out.write(ByteArray(pad))
            out.write(blocks[i])
            if (chunkSize % 2 != 0) out.write(0)
        }

        val full = out.toByteArray()
        val bb = ByteBuffer.wrap(full).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(4, full.size - 8)
        val sndhDataAbs = listDataOffset + sndhRelOffsetInProj + 8
        for (i in blocks.indices) {
            bb.putInt(sndhDataAbs + 4 + i * 8, absOffsets[i])
            bb.putInt(sndhDataAbs + 8 + i * 8, blocks[i].size)
        }
        target.writeBytes(full)
        return target
    }

    private fun buildFmod202Bank(target: File, bnkiPayload: ByteArray, fsb5Bytes: ByteArray): File {
        fun u32(v: Int): ByteArray = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()

        // Build LIST/PROJ containing BNKI + SNDH (12 bytes)
        val projBody = ByteArrayOutputStream()
        projBody.write("PROJ".toByteArray(Charsets.US_ASCII))
        projBody.write("BNKI".toByteArray(Charsets.US_ASCII))
        projBody.write(u32(bnkiPayload.size))
        projBody.write(bnkiPayload)
        val sndhRelOffsetInProj = projBody.size()
        projBody.write("SNDH".toByteArray(Charsets.US_ASCII))
        projBody.write(u32(12))
        projBody.write(u32(524291))
        projBody.write(u32(0)) // placeholder fsb offset
        projBody.write(u32(0)) // placeholder fsb size
        val projBytes = projBody.toByteArray()

        val out = ByteArrayOutputStream()
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        out.write(u32(0))
        out.write("FEV ".toByteArray(Charsets.US_ASCII))
        // FMT chunk
        out.write("FMT ".toByteArray(Charsets.US_ASCII))
        out.write(u32(8))
        out.write(u32(142))
        out.write(u32(140))
        // LIST/PROJ chunk
        val listDataOffset = out.size() + 8
        out.write("LIST".toByteArray(Charsets.US_ASCII))
        out.write(u32(projBytes.size))
        out.write(projBytes)
        if (projBytes.size % 2 != 0) out.write(0)

        // SND chunk with 32-byte aligned FSB5
        val sndPayloadStart = out.size() + 8
        val pad = (32 - (sndPayloadStart % 32)) % 32
        val fsbAbs = sndPayloadStart + pad
        out.write("SND ".toByteArray(Charsets.US_ASCII))
        out.write(u32(pad + fsb5Bytes.size))
        out.write(ByteArray(pad))
        out.write(fsb5Bytes)

        val full = out.toByteArray()
        val bb = ByteBuffer.wrap(full).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(4, full.size - 8)
        val sndhDataAbs = listDataOffset + sndhRelOffsetInProj + 8
        bb.putInt(sndhDataAbs + 4, fsbAbs)
        bb.putInt(sndhDataAbs + 8, fsb5Bytes.size)
        target.writeBytes(full)
        return target
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray): Int {
        outer@ for (i in 0..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    @Test
    fun `in-place fixed-offset repack keeps file size and untouched slots identical while truncating long replacements`() {
        val bnki = ByteArray(32) { (0xA0 + it).toByte() }
        val origCannon = FsbAudioCodec.encodeFromPcm16(ShortArray(512) { 1000 }, 1, Fsb5Mode.FADPCM)
        val origClick = FsbAudioCodec.encodeFromPcm16(ShortArray(256) { -2000 }, 1, Fsb5Mode.FADPCM)
        val block0 = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("cannon_mid_close-001", 44100, 1, 512, null, null, origCannon),
                FmodBankRepacker.BuiltSample("click", 44100, 1, 256, null, null, origClick)
            ),
            mode = Fsb5Mode.FADPCM,
            version = 1
        )
        val block1Payload = ByteArray(96) { 0x33 }
        val block1 = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("garage_amb_loop", 44100, 1, 12000, null, null, block1Payload)
            ),
            mode = Fsb5Mode.VORBIS,
            version = 1
        )

        val srcFile = buildMultiBlockFmod202Bank(
            tempFolder.newFile("mobile_base_studio.assets.bank"),
            bnki,
            listOf(block0, block1)
        )
        val outFile = tempFolder.newFile("out_studio_inplace.assets.bank")
        val srcInfo = FmodBankParser.parse(srcFile).getOrThrow()

        // Replacement is much longer than slot 0 (1200 stereo frames @ 48kHz vs 512 mono frames @ 44.1kHz)
        val longReplacement = DecodedAudio(ShortArray(1200 * 2) { 15000 }, 48000, 2)
        val res = FmodBankRepacker.repackBank(
            sourceBankFile = srcFile,
            bankInfo = srcInfo,
            targetBlockIndex = 0,
            replacements = mapOf(0 to longReplacement),
            outputMode = Fsb5Mode.FADPCM,
            outputFile = outFile,
            volumeBoost = VolumeBoostPreset.ORIGINAL,
            preserveFixedOffsets = true
        ).getOrThrow()

        assertEquals(1, res.replacedCount)
        assertEquals(1, res.preservedCount)
        assertEquals(srcFile.length(), outFile.length())

        val outInfo = FmodBankParser.parse(outFile).getOrThrow()
        assertFalse(outInfo.hasCorruptedSndh)
        assertEquals(srcInfo.fsb5Blocks[0].fileOffset, outInfo.fsb5Blocks[0].fileOffset)
        assertEquals(srcInfo.fsb5Blocks[1].fileOffset, outInfo.fsb5Blocks[1].fileOffset)
        assertEquals(
            srcInfo.fsb5Blocks[0].samples[0].dataOffsetInFsbData,
            outInfo.fsb5Blocks[0].samples[0].dataOffsetInFsbData
        )
        assertEquals(
            srcInfo.fsb5Blocks[0].samples[1].dataOffsetInFsbData,
            outInfo.fsb5Blocks[0].samples[1].dataOffsetInFsbData
        )
        // Untouched slot 1 (click) and block 1 (Vorbis) remain byte-for-byte identical
        assertArrayEquals(
            FmodBankParser.extractSampleRawBytes(srcFile, srcInfo.fsb5Blocks[0], srcInfo.fsb5Blocks[0].samples[1]).getOrThrow(),
            FmodBankParser.extractSampleRawBytes(outFile, outInfo.fsb5Blocks[0], outInfo.fsb5Blocks[0].samples[1]).getOrThrow()
        )
        assertArrayEquals(
            block1Payload,
            FmodBankParser.extractSampleRawBytes(outFile, outInfo.fsb5Blocks[1], outInfo.fsb5Blocks[1].samples[0]).getOrThrow()
        )
        // Replaced slot 0 bytes changed
        assertFalse(
            FmodBankParser.extractSampleRawBytes(srcFile, srcInfo.fsb5Blocks[0], srcInfo.fsb5Blocks[0].samples[0]).getOrThrow()
                .contentEquals(
                    FmodBankParser.extractSampleRawBytes(outFile, outInfo.fsb5Blocks[0], outInfo.fsb5Blocks[0].samples[0]).getOrThrow()
                )
        )

        // Switching outputMode to PCM16 under preserveFixedOffsets must fail clearly
        val rejected = FmodBankRepacker.repackBank(
            sourceBankFile = srcFile,
            bankInfo = srcInfo,
            targetBlockIndex = 0,
            replacements = mapOf(0 to longReplacement),
            outputMode = Fsb5Mode.PCM16,
            outputFile = tempFolder.newFile("out_studio_pcm_rejected.bank"),
            preserveFixedOffsets = true
        )
        assertTrue(rejected.isFailure)
    }

    @Test
    fun `transplants matching samples from multi-source split SFX pool and ignores stripped-name-table bank`() {
        val mobileBnki = ByteArray(32) { (0xD0 + it).toByte() }
        val srcBnki = ByteArray(32) { (0x40 + it).toByte() }

        val origShot = FsbAudioCodec.encodeFromPcm16(ShortArray(256) { 500 }, 1, Fsb5Mode.FADPCM)
        val origCrash = FsbAudioCodec.encodeFromPcm16(ShortArray(256) { -500 }, 1, Fsb5Mode.FADPCM)
        val origGun = FsbAudioCodec.encodeFromPcm16(ShortArray(256) { 700 }, 1, Fsb5Mode.FADPCM)
        val origUntouched = FsbAudioCodec.encodeFromPcm16(ShortArray(256) { -900 }, 1, Fsb5Mode.FADPCM)

        val mobFsb = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("cannon_120mm_shot", 44100, 1, 256, null, null, origShot),
                FmodBankRepacker.BuiltSample("object_crash_wood", 44100, 1, 256, null, null, origCrash),
                FmodBankRepacker.BuiltSample("aircraft_20mm_burst", 44100, 1, 256, null, null, origGun),
                FmodBankRepacker.BuiltSample("track_001", 44100, 1, 256, null, null, origUntouched)
            ),
            mode = Fsb5Mode.FADPCM,
            version = 1
        )

        // Source 1: FADPCM tanks_weapons.assets.bank
        val pcShotFadpcm = FsbAudioCodec.encodeFromPcm16(ShortArray(256) { 12000 }, 1, Fsb5Mode.FADPCM)
        val srcWeaponsFsb = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("cannon_120mm_shot", 44100, 1, 256, null, null, pcShotFadpcm)
            ),
            mode = Fsb5Mode.FADPCM,
            version = 1
        )
        // Source 2: Vorbis tanks_object_crash.assets.bank
        val srcCrashFsb = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("object_crash_wood", 48000, 2, 320, null, null, ByteArray(128) { 0x51 })
            ),
            mode = Fsb5Mode.VORBIS,
            version = 1
        )
        // Source 3: Vorbis aircraft_guns.assets.bank
        val srcGunsFsb = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("aircraft_20mm_burst", 44100, 1, 256, null, null, ByteArray(128) { 0x52 })
            ),
            mode = Fsb5Mode.VORBIS,
            version = 1
        )
        // Source 4: Stripped name table (nameTableSize == 0) -> parser synthesizes "track_001" but pool must ignore it
        val strippedFsb = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("ignored_name", 44100, 1, 256, null, null, ByteArray(128) { 0x53 })
            ),
            mode = Fsb5Mode.FADPCM,
            version = 1,
            includeNames = false
        )

        val mobileFile = buildFmod202Bank(tempFolder.newFile("mobile_tanks_pool.assets.bank"), mobileBnki, mobFsb)
        val weaponsFile = buildFmod202Bank(tempFolder.newFile("tanks_weapons.assets.bank"), srcBnki, srcWeaponsFsb)
        val crashFile = buildFmod202Bank(tempFolder.newFile("tanks_object_crash.assets.bank"), srcBnki, srcCrashFsb)
        val gunsFile = buildFmod202Bank(tempFolder.newFile("aircraft_guns.assets.bank"), srcBnki, srcGunsFsb)
        val strippedFile = buildFmod202Bank(tempFolder.newFile("rtcm_stripped.assets.bank"), srcBnki, strippedFsb)
        val outFile = tempFolder.newFile("out_mobile_tanks_pool.assets.bank")

        val strippedInfo = FmodBankParser.parse(strippedFile).getOrThrow()
        assertTrue(strippedInfo.hasStrippedNameTable)
        assertTrue(strippedInfo.summaryLine().contains("无音轨名表"))

        val mockDecoderFactory: () -> SampleDecoderSession = {
            object : SampleDecoderSession {
                override fun decode(sample: Fsb5SampleInfo, rawBytes: ByteArray): DecodedAudio {
                    val frames = sample.numSamples.toInt().coerceAtLeast(256)
                    val ch = sample.channels.coerceAtLeast(1)
                    return DecodedAudio(ShortArray(frames * ch) { 9000 }, sample.sampleRate, ch)
                }
                override fun close() {}
            }
        }

        val res = FmodBankRepacker.transplantMatchingSamplesFromPool(
            mobileTemplateFile = mobileFile,
            pcSourceFiles = listOf(weaponsFile, crashFile, gunsFile, strippedFile),
            outputFile = outFile,
            externalSampleDecoderFactory = mockDecoderFactory
        ).getOrThrow()

        assertEquals(3, res.matchedCount)
        assertEquals(1, res.preservedOriginalCount)
        assertEquals(4, res.totalMobileSlots)
        assertEquals(Fsb5Mode.FADPCM, res.codecMode)

        val mobInfo = FmodBankParser.parse(mobileFile).getOrThrow()
        val weaponsInfo = FmodBankParser.parse(weaponsFile).getOrThrow()
        val outInfo = FmodBankParser.parse(outFile).getOrThrow()
        assertFalse(outInfo.hasCorruptedSndh)
        val mobBlock = mobInfo.fsb5Blocks[0]
        val weaponsBlock = weaponsInfo.fsb5Blocks[0]
        val outBlock = outInfo.fsb5Blocks[0]
        val outShotRaw = FmodBankParser.extractSampleRawBytes(outFile, outBlock, outBlock.samples[0]).getOrThrow()
        assertArrayEquals(
            FmodBankParser.extractSampleRawBytes(weaponsFile, weaponsBlock, weaponsBlock.samples[0]).getOrThrow(),
            outShotRaw
        )
        assertArrayEquals(pcShotFadpcm, outShotRaw.copyOf(pcShotFadpcm.size))
        assertTrue(outShotRaw.drop(pcShotFadpcm.size).all { it == 0.toByte() })
        assertFalse(
            FmodBankParser.extractSampleRawBytes(mobileFile, mobBlock, mobBlock.samples[1]).getOrThrow()
                .contentEquals(
                    FmodBankParser.extractSampleRawBytes(outFile, outBlock, outBlock.samples[1]).getOrThrow()
                )
        )
        assertFalse(
            FmodBankParser.extractSampleRawBytes(mobileFile, mobBlock, mobBlock.samples[2]).getOrThrow()
                .contentEquals(
                    FmodBankParser.extractSampleRawBytes(outFile, outBlock, outBlock.samples[2]).getOrThrow()
                )
        )
        // Slot 3 ("track_001") was NOT polluted by strippedFile
        val outUntouchedRaw = FmodBankParser.extractSampleRawBytes(outFile, outBlock, outBlock.samples[3]).getOrThrow()
        assertArrayEquals(
            FmodBankParser.extractSampleRawBytes(mobileFile, mobBlock, mobBlock.samples[3]).getOrThrow(),
            outUntouchedRaw
        )
        assertArrayEquals(origUntouched, outUntouchedRaw.copyOf(origUntouched.size))
        assertTrue(outUntouchedRaw.drop(origUntouched.size).all { it == 0.toByte() })
    }

    @Test
    fun `in-place fixed-offset pooled transplant patches combat slots from multiple sources while keeping lobby UI untouched`() {
        val mobileBnki = ByteArray(32) { (0xE0 + it).toByte() }
        val srcBnki = ByteArray(32) { (0x45 + it).toByte() }

        val origCannon = FsbAudioCodec.encodeFromPcm16(ShortArray(512) { 1000 }, 1, Fsb5Mode.FADPCM)
        val origExpl = FsbAudioCodec.encodeFromPcm16(ShortArray(256) { -1500 }, 1, Fsb5Mode.FADPCM)
        val origClick = FsbAudioCodec.encodeFromPcm16(ShortArray(256) { -2000 }, 1, Fsb5Mode.FADPCM)
        val mobBlock0 = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("cannon_mid_close-001", 44100, 1, 512, null, null, origCannon),
                FmodBankRepacker.BuiltSample("explosion_tank_01", 44100, 1, 256, null, null, origExpl),
                FmodBankRepacker.BuiltSample("click", 44100, 1, 256, null, null, origClick)
            ),
            mode = Fsb5Mode.FADPCM,
            version = 1
        )
        val mobFile = buildFmod202Bank(tempFolder.newFile("mobile_base_pool_inplace.assets.bank"), mobileBnki, mobBlock0)

        val src1Fsb = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("cannon_mid_close-001", 48000, 2, 700, null, null, ByteArray(128) { 0x61 }),
                FmodBankRepacker.BuiltSample("click", 44100, 1, 256, null, null, ByteArray(128) { 0x62 })
            ),
            mode = Fsb5Mode.VORBIS,
            version = 1
        )
        val src2Fsb = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("explosion_tank_01", 44100, 1, 256, null, null, FsbAudioCodec.encodeFromPcm16(ShortArray(256) { 14000 }, 1, Fsb5Mode.FADPCM))
            ),
            mode = Fsb5Mode.FADPCM,
            version = 1
        )
        val src1File = buildFmod202Bank(tempFolder.newFile("tanks_weapons_inplace.assets.bank"), srcBnki, src1Fsb)
        val src2File = buildFmod202Bank(tempFolder.newFile("tanks_explosions_inplace.assets.bank"), srcBnki, src2Fsb)
        val outFile = tempFolder.newFile("out_mobile_base_pool_inplace.assets.bank")

        val mockDecoderFactory: () -> SampleDecoderSession = {
            object : SampleDecoderSession {
                override fun decode(sample: Fsb5SampleInfo, rawBytes: ByteArray): DecodedAudio {
                    return DecodedAudio(ShortArray(700 * 2) { 11000 }, 48000, 2)
                }
                override fun close() {}
            }
        }

        val res = FmodBankRepacker.transplantMatchingSamplesFromPool(
            mobileTemplateFile = mobFile,
            pcSourceFiles = listOf(src1File, src2File),
            outputFile = outFile,
            externalSampleDecoderFactory = mockDecoderFactory,
            preserveFixedOffsets = true
        ).getOrThrow()

        assertEquals(2, res.matchedCount)
        assertEquals(1, res.preservedOriginalCount)
        assertEquals(mobFile.length(), outFile.length())

        val origInfo = FmodBankParser.parse(mobFile).getOrThrow()
        val outInfo = FmodBankParser.parse(outFile).getOrThrow()
        assertEquals(origInfo.fsb5Blocks[0].dataFileOffset, outInfo.fsb5Blocks[0].dataFileOffset)
        assertArrayEquals(
            FmodBankParser.extractSampleRawBytes(mobFile, origInfo.fsb5Blocks[0], origInfo.fsb5Blocks[0].samples[2]).getOrThrow(),
            FmodBankParser.extractSampleRawBytes(outFile, outInfo.fsb5Blocks[0], outInfo.fsb5Blocks[0].samples[2]).getOrThrow()
        )
        assertFalse(
            FmodBankParser.extractSampleRawBytes(mobFile, origInfo.fsb5Blocks[0], origInfo.fsb5Blocks[0].samples[0]).getOrThrow()
                .contentEquals(
                    FmodBankParser.extractSampleRawBytes(outFile, outInfo.fsb5Blocks[0], outInfo.fsb5Blocks[0].samples[0]).getOrThrow()
                )
        )
        assertFalse(
            FmodBankParser.extractSampleRawBytes(mobFile, origInfo.fsb5Blocks[0], origInfo.fsb5Blocks[0].samples[1]).getOrThrow()
                .contentEquals(
                    FmodBankParser.extractSampleRawBytes(outFile, outInfo.fsb5Blocks[0], outInfo.fsb5Blocks[0].samples[1]).getOrThrow()
                )
        )
    }

    @Test
    fun `in-place fixed-offset pooled transplant patches combat slots across multiple FSB5 blocks`() {
        val mobileBnki = ByteArray(32) { (0xE8 + it).toByte() }
        val srcBnki = ByteArray(32) { (0x55 + it).toByte() }

        val origBlock0Combat = FsbAudioCodec.encodeFromPcm16(ShortArray(512) { 1000 }, 1, Fsb5Mode.FADPCM)
        val origBlock0Ui = FsbAudioCodec.encodeFromPcm16(ShortArray(256) { -2000 }, 1, Fsb5Mode.FADPCM)
        val origBlock1Combat = FsbAudioCodec.encodeFromPcm16(ShortArray(256) { 1500 }, 1, Fsb5Mode.FADPCM)
        val origBlock1Ui = FsbAudioCodec.encodeFromPcm16(ShortArray(256) { -1800 }, 1, Fsb5Mode.FADPCM)

        val mobBlock0 = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("cannon_mid_close-001", 44100, 1, 512, null, null, origBlock0Combat),
                FmodBankRepacker.BuiltSample("click", 44100, 1, 256, null, null, origBlock0Ui)
            ),
            mode = Fsb5Mode.FADPCM,
            version = 1
        )
        val mobBlock1 = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("aircraft_20mm_burst", 44100, 1, 256, null, null, origBlock1Combat),
                FmodBankRepacker.BuiltSample("ui_button_hover", 44100, 1, 256, null, null, origBlock1Ui)
            ),
            mode = Fsb5Mode.FADPCM,
            version = 1
        )
        val mobFile = buildMultiBlockFmod202Bank(
            target = tempFolder.newFile("mobile_dual_pool_inplace.assets.bank"),
            bnkiPayload = mobileBnki,
            blocks = listOf(mobBlock0, mobBlock1)
        )

        val srcFsb = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("cannon_mid_close-001", 44100, 1, 512, null, null, FsbAudioCodec.encodeFromPcm16(ShortArray(512) { 13000 }, 1, Fsb5Mode.FADPCM)),
                FmodBankRepacker.BuiltSample("aircraft_20mm_burst", 44100, 1, 256, null, null, FsbAudioCodec.encodeFromPcm16(ShortArray(256) { 14500 }, 1, Fsb5Mode.FADPCM)),
                FmodBankRepacker.BuiltSample("click", 44100, 1, 256, null, null, FsbAudioCodec.encodeFromPcm16(ShortArray(256) { 16000 }, 1, Fsb5Mode.FADPCM)),
                FmodBankRepacker.BuiltSample("ui_button_hover", 44100, 1, 256, null, null, FsbAudioCodec.encodeFromPcm16(ShortArray(256) { 16000 }, 1, Fsb5Mode.FADPCM))
            ),
            mode = Fsb5Mode.FADPCM,
            version = 1
        )
        val srcFile = buildFmod202Bank(tempFolder.newFile("rcsm_dual_src.assets.bank"), srcBnki, srcFsb)
        val outFile = tempFolder.newFile("out_mobile_dual_pool_inplace.assets.bank")

        val res = FmodBankRepacker.transplantMatchingSamplesFromPool(
            mobileTemplateFile = mobFile,
            pcSourceFiles = listOf(srcFile),
            outputFile = outFile,
            preserveFixedOffsets = true
        ).getOrThrow()

        assertEquals(2, res.matchedCount)
        assertEquals(2, res.preservedOriginalCount)
        assertEquals(4, res.totalMobileSlots)
        assertEquals(mobFile.length(), outFile.length())

        val origInfo = FmodBankParser.parse(mobFile).getOrThrow()
        val outInfo = FmodBankParser.parse(outFile).getOrThrow()
        assertEquals(2, outInfo.fsb5Blocks.size)
        for (b in 0..1) {
            assertEquals(origInfo.fsb5Blocks[b].dataFileOffset, outInfo.fsb5Blocks[b].dataFileOffset)
            // Slot 0 (combat) replaced in-place
            assertFalse(
                FmodBankParser.extractSampleRawBytes(mobFile, origInfo.fsb5Blocks[b], origInfo.fsb5Blocks[b].samples[0]).getOrThrow()
                    .contentEquals(
                        FmodBankParser.extractSampleRawBytes(outFile, outInfo.fsb5Blocks[b], outInfo.fsb5Blocks[b].samples[0]).getOrThrow()
                    )
            )
            // Slot 1 (UI) untouched byte-for-byte
            assertArrayEquals(
                FmodBankParser.extractSampleRawBytes(mobFile, origInfo.fsb5Blocks[b], origInfo.fsb5Blocks[b].samples[1]).getOrThrow(),
                FmodBankParser.extractSampleRawBytes(outFile, outInfo.fsb5Blocks[b], outInfo.fsb5Blocks[b].samples[1]).getOrThrow()
            )
        }
    }

    @Test
    fun `repackAllAudioBlocks with preserveFixedOffsets boosts combat FADPCM and skips UI and Vorbis blocks`() {
        val bnki = ByteArray(32) { (0xC1 + it).toByte() }
        val combatPcm = ShortArray(512) { i -> ((i % 32) * 180 - 2800).toShort() }
        val uiPcm = ShortArray(256) { i -> ((i % 16) * 220 - 1600).toShort() }
        val vorbisBgmPayload = ByteArray(96) { (0x41 + (it % 29)).toByte() }

        val block0 = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample(
                    name = "cannon_mid_close-001",
                    sampleRate = 44100,
                    channels = 1,
                    numFrames = 512,
                    loopStart = null,
                    loopEnd = null,
                    encodedBytes = FsbAudioCodec.encodeFromPcm16(combatPcm, 1, Fsb5Mode.FADPCM)
                ),
                FmodBankRepacker.BuiltSample(
                    name = "click",
                    sampleRate = 44100,
                    channels = 1,
                    numFrames = 256,
                    loopStart = null,
                    loopEnd = null,
                    encodedBytes = FsbAudioCodec.encodeFromPcm16(uiPcm, 1, Fsb5Mode.FADPCM)
                )
            ),
            mode = Fsb5Mode.FADPCM,
            version = 1
        )
        val block1 = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample(
                    name = "hangar_theme_loop",
                    sampleRate = 48000,
                    channels = 2,
                    numFrames = 48000,
                    loopStart = null,
                    loopEnd = null,
                    encodedBytes = vorbisBgmPayload
                )
            ),
            mode = Fsb5Mode.VORBIS,
            version = 1
        )
        val srcFile = buildMultiBlockFmod202Bank(
            target = tempFolder.newFile("mobile_boost_inplace.assets.bank"),
            bnkiPayload = bnki,
            blocks = listOf(block0, block1)
        )
        val outFile = tempFolder.newFile("out_mobile_boost_inplace.assets.bank")

        val processedTracks = FmodBankRepacker.repackAllAudioBlocks(
            sourceBankFile = srcFile,
            outputMode = Fsb5Mode.FADPCM,
            outputFile = outFile,
            volumeBoost = VolumeBoostPreset.BOOST_6DB,
            preserveFixedOffsets = true
        ).getOrThrow()

        assertEquals(2, processedTracks)
        assertEquals(srcFile.length(), outFile.length())

        val origInfo = FmodBankParser.parse(srcFile).getOrThrow()
        val outInfo = FmodBankParser.parse(outFile).getOrThrow()
        assertEquals(2, outInfo.fsb5Blocks.size)
        for (b in 0..1) {
            assertEquals(origInfo.fsb5Blocks[b].dataFileOffset, outInfo.fsb5Blocks[b].dataFileOffset)
            assertEquals(origInfo.fsb5Blocks[b].samples.size, outInfo.fsb5Blocks[b].samples.size)
            for (s in origInfo.fsb5Blocks[b].samples.indices) {
                assertEquals(
                    origInfo.fsb5Blocks[b].samples[s].dataOffsetInFsbData,
                    outInfo.fsb5Blocks[b].samples[s].dataOffsetInFsbData
                )
            }
        }

        // Block 0 slot 0 (combat) must be boosted in-place
        val origCombatRaw = FmodBankParser.extractSampleRawBytes(srcFile, origInfo.fsb5Blocks[0], origInfo.fsb5Blocks[0].samples[0]).getOrThrow()
        val outCombatRaw = FmodBankParser.extractSampleRawBytes(outFile, outInfo.fsb5Blocks[0], outInfo.fsb5Blocks[0].samples[0]).getOrThrow()
        assertFalse(origCombatRaw.contentEquals(outCombatRaw))

        // Block 0 slot 1 (lobby UI "click") must remain byte-for-byte untouched
        assertArrayEquals(
            FmodBankParser.extractSampleRawBytes(srcFile, origInfo.fsb5Blocks[0], origInfo.fsb5Blocks[0].samples[1]).getOrThrow(),
            FmodBankParser.extractSampleRawBytes(outFile, outInfo.fsb5Blocks[0], outInfo.fsb5Blocks[0].samples[1]).getOrThrow()
        )
        // Block 1 (VORBIS BGM) must remain byte-for-byte untouched
        assertArrayEquals(
            FmodBankParser.extractSampleRawBytes(srcFile, origInfo.fsb5Blocks[1], origInfo.fsb5Blocks[1].samples[0]).getOrThrow(),
            FmodBankParser.extractSampleRawBytes(outFile, outInfo.fsb5Blocks[1], outInfo.fsb5Blocks[1].samples[0]).getOrThrow()
        )
    }

    @Test
    fun `repackMultipleBlocks updates edits across multiple blocks and guards preloaded Vorbis edits`() {
        val bnki = ByteArray(32) { (0x93 + it).toByte() }
        val block0 = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("slot_a_0", 44100, 1, 256, null, null, FsbAudioCodec.encodeFromPcm16(ShortArray(256) { 1000 }, 1, Fsb5Mode.FADPCM)),
                FmodBankRepacker.BuiltSample("slot_a_1", 44100, 1, 256, null, null, FsbAudioCodec.encodeFromPcm16(ShortArray(256) { -1200 }, 1, Fsb5Mode.FADPCM))
            ),
            mode = Fsb5Mode.FADPCM,
            version = 1
        )
        val block1 = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("slot_b_0", 44100, 1, 256, null, null, FsbAudioCodec.encodeFromPcm16(ShortArray(256) { 800 }, 1, Fsb5Mode.FADPCM)),
                FmodBankRepacker.BuiltSample("slot_b_1", 44100, 1, 256, null, null, FsbAudioCodec.encodeFromPcm16(ShortArray(256) { -900 }, 1, Fsb5Mode.FADPCM))
            ),
            mode = Fsb5Mode.FADPCM,
            version = 1
        )
        val srcFile = buildMultiBlockFmod202Bank(
            target = tempFolder.newFile("studio_dual_blocks.assets.bank"),
            bnkiPayload = bnki,
            blocks = listOf(block0, block1)
        )
        val srcInfo = FmodBankParser.parse(srcFile).getOrThrow()
        val replacementA = DecodedAudio(ShortArray(256) { 12000 }, 44100, 1)
        val replacementB = DecodedAudio(ShortArray(256) { -13500 }, 44100, 1)
        val outMulti = tempFolder.newFile("out_studio_dual_blocks.assets.bank")

        val multiRes = FmodBankRepacker.repackMultipleBlocks(
            sourceBankFile = srcFile,
            bankInfo = srcInfo,
            targetBlockIndices = listOf(0, 1),
            replacementsByBlock = mapOf(
                0 to mapOf(0 to replacementA),
                1 to mapOf(1 to replacementB)
            ),
            outputMode = Fsb5Mode.FADPCM,
            outputFile = outMulti
        ).getOrThrow()

        assertEquals(2, multiRes.replacedCount)
        assertEquals(2, multiRes.preservedCount)

        val outInfo = FmodBankParser.parse(outMulti).getOrThrow()
        assertEquals(2, outInfo.fsb5Blocks.size)
        // Block 0 slot 0 updated, slot 1 preserved
        assertFalse(
            FmodBankParser.extractSampleRawBytes(srcFile, srcInfo.fsb5Blocks[0], srcInfo.fsb5Blocks[0].samples[0]).getOrThrow()
                .contentEquals(
                    FmodBankParser.extractSampleRawBytes(outMulti, outInfo.fsb5Blocks[0], outInfo.fsb5Blocks[0].samples[0]).getOrThrow()
                )
        )
        assertArrayEquals(
            FmodBankParser.extractSampleRawBytes(srcFile, srcInfo.fsb5Blocks[0], srcInfo.fsb5Blocks[0].samples[1]).getOrThrow(),
            FmodBankParser.extractSampleRawBytes(outMulti, outInfo.fsb5Blocks[0], outInfo.fsb5Blocks[0].samples[1]).getOrThrow()
        )
        // Block 1 slot 0 preserved, slot 1 updated
        assertArrayEquals(
            FmodBankParser.extractSampleRawBytes(srcFile, srcInfo.fsb5Blocks[1], srcInfo.fsb5Blocks[1].samples[0]).getOrThrow(),
            FmodBankParser.extractSampleRawBytes(outMulti, outInfo.fsb5Blocks[1], outInfo.fsb5Blocks[1].samples[0]).getOrThrow()
        )
        assertFalse(
            FmodBankParser.extractSampleRawBytes(srcFile, srcInfo.fsb5Blocks[1], srcInfo.fsb5Blocks[1].samples[1]).getOrThrow()
                .contentEquals(
                    FmodBankParser.extractSampleRawBytes(outMulti, outInfo.fsb5Blocks[1], outInfo.fsb5Blocks[1].samples[1]).getOrThrow()
                )
        )

        // Preloaded mixed bank: unedited Vorbis block is skipped; edited Vorbis block fails loudly
        val mixedVorbisBlock = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("bgm_vorbis", 48000, 1, 256, null, null, ByteArray(64) { 0x5A })
            ),
            mode = Fsb5Mode.VORBIS,
            version = 1
        )
        val mixedFile = buildMultiBlockFmod202Bank(
            target = tempFolder.newFile("studio_mixed_preloaded.assets.bank"),
            bnkiPayload = bnki,
            blocks = listOf(block0, mixedVorbisBlock)
        )
        val mixedInfo = FmodBankParser.parse(mixedFile).getOrThrow()
        val mixedSkipOut = tempFolder.newFile("out_studio_mixed_skip.assets.bank")
        val skipRes = FmodBankRepacker.repackMultipleBlocks(
            sourceBankFile = mixedFile,
            bankInfo = mixedInfo,
            targetBlockIndices = listOf(0, 1),
            replacementsByBlock = mapOf(0 to mapOf(0 to replacementA)),
            outputMode = Fsb5Mode.FADPCM,
            outputFile = mixedSkipOut,
            preserveFixedOffsets = true
        ).getOrThrow()
        assertEquals(1, skipRes.replacedCount)
        assertEquals(mixedFile.length(), mixedSkipOut.length())
        val skipOutInfo = FmodBankParser.parse(mixedSkipOut).getOrThrow()
        assertArrayEquals(
            FmodBankParser.extractSampleRawBytes(mixedFile, mixedInfo.fsb5Blocks[1], mixedInfo.fsb5Blocks[1].samples[0]).getOrThrow(),
            FmodBankParser.extractSampleRawBytes(mixedSkipOut, skipOutInfo.fsb5Blocks[1], skipOutInfo.fsb5Blocks[1].samples[0]).getOrThrow()
        )

        val mixedFailOut = tempFolder.newFile("out_studio_mixed_fail.assets.bank")
        val failRes = FmodBankRepacker.repackMultipleBlocks(
            sourceBankFile = mixedFile,
            bankInfo = mixedInfo,
            targetBlockIndices = listOf(0, 1),
            replacementsByBlock = mapOf(
                0 to mapOf(0 to replacementA),
                1 to mapOf(0 to replacementB)
            ),
            outputMode = Fsb5Mode.FADPCM,
            outputFile = mixedFailOut,
            preserveFixedOffsets = true
        )
        assertTrue("Expected failure when editing a Vorbis block under preserveFixedOffsets", failRes.isFailure)
    }

    @Test
    fun `parse detects corrupted first SNDH offset and rejects oversized FSB5 header`() {
        val bnki = ByteArray(32) { (0x55 + it).toByte() }
        val block0 = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample("voice_0", 44100, 1, 256, null, null, FsbAudioCodec.encodeFromPcm16(ShortArray(256) { 500 }, 1, Fsb5Mode.FADPCM))
            ),
            mode = Fsb5Mode.FADPCM,
            version = 1
        )
        val validBank = buildMultiBlockFmod202Bank(
            target = tempFolder.newFile("t34_sndh_corrupt.assets.bank"),
            bnkiPayload = bnki,
            blocks = listOf(block0)
        )
        val parsedValid = FmodBankParser.parse(validBank).getOrThrow()
        assertFalse(parsedValid.hasCorruptedSndh)

        // Corrupt the first SNDH entry offset so it points past EOF
        val sndhChunk = parsedValid.sndhChunk!!
        java.io.RandomAccessFile(validBank, "rw").use { raf ->
            raf.seek(sndhChunk.dataOffset + 4L)
            val badOff = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0x3FFFFFFF).array()
            raf.write(badOff)
        }
        val parsedCorrupt = FmodBankParser.parse(validBank).getOrThrow()
        assertTrue("Corrupted first SNDH offset must be flagged", parsedCorrupt.hasCorruptedSndh)

        // Verify oversized shdrSize (> 32 MB) in an FSB5 header is safely rejected without OOM
        val fakeFsb = ByteArray(128)
        fakeFsb[0] = 'F'.code.toByte()
        fakeFsb[1] = 'S'.code.toByte()
        fakeFsb[2] = 'B'.code.toByte()
        fakeFsb[3] = '5'.code.toByte()
        ByteBuffer.wrap(fakeFsb).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(4, 1) // version
            putInt(8, 1) // numSamples
            putInt(12, 40 * 1024 * 1024) // shdrSize = 40 MB (> 32 MB cap)
            putInt(16, 0)
            putInt(20, 16)
            putInt(24, Fsb5Mode.FADPCM.id)
        }
        val badFsbFile = tempFolder.newFile("t34_huge_shdr.fsb").apply { writeBytes(fakeFsb) }
        val badInfo = FmodBankParser.parse(badFsbFile).getOrThrow()
        assertTrue("Oversized shdrSize must be safely rejected", badInfo.fsb5Blocks.isEmpty())
    }

    @Test
    fun `repackBank preserves Chunk 13 PEAKVOLUME and transplant applies single-pass volume boost`() {
        val peakPayload = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(0.85f).array()
        val chunk13 = listOf(Fsb5ExtraChunk(13, peakPayload))
        val softSine = ShortArray(512) { i ->
            (kotlin.math.sin(2.0 * kotlin.math.PI * 440.0 * i / 44100.0) * 3000.0).toInt().toShort()
        }
        val block0 = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample(
                    name = "tank_fire_01",
                    sampleRate = 44100,
                    channels = 1,
                    numFrames = 512,
                    loopStart = null,
                    loopEnd = null,
                    encodedBytes = FsbAudioCodec.encodeFromPcm16(softSine, 1, Fsb5Mode.FADPCM),
                    rawExtraChunks = chunk13
                )
            ),
            mode = Fsb5Mode.FADPCM,
            version = 1
        )
        val srcBank = buildMultiBlockFmod202Bank(
            target = tempFolder.newFile("t35_chunk13_src.assets.bank"),
            bnkiPayload = ByteArray(32) { 0x42 },
            blocks = listOf(block0)
        )
        val srcInfo = FmodBankParser.parse(srcBank).getOrThrow()
        val boostedOut = tempFolder.newFile("t35_chunk13_boosted.assets.bank")
        FmodBankRepacker.repackBank(
            sourceBankFile = srcBank,
            bankInfo = srcInfo,
            targetBlockIndex = 0,
            replacements = emptyMap(),
            outputMode = Fsb5Mode.FADPCM,
            outputFile = boostedOut,
            volumeBoost = VolumeBoostPreset.BOOST_6DB,
            suppressNoise = true
        ).getOrThrow()

        val boostedInfo = FmodBankParser.parse(boostedOut).getOrThrow()
        val sampleAfterBoost = boostedInfo.fsb5Blocks.single().samples.single()
        assertTrue(
            "repackBank re-encode must preserve Chunk 13 (PEAKVOLUME)",
            sampleAfterBoost.rawExtraChunks.any { it.type == 13 }
        )

        // Single-pass volume boost during non-preloaded FADPCM transplant
        val transplantOut = tempFolder.newFile("t35_single_pass_transplant.assets.bank")
        val tr = FmodBankRepacker.transplantMatchingSamplesFromPool(
            mobileTemplateFile = srcBank,
            pcSourceFiles = listOf(srcBank),
            outputFile = transplantOut,
            preserveFixedOffsets = false,
            volumeBoost = VolumeBoostPreset.BOOST_6DB,
            suppressNoise = true
        ).getOrThrow()
        assertTrue("Expected appliedVolumeBoost=true for FADPCM single-pass transplant", tr.appliedVolumeBoost)
        val trInfo = FmodBankParser.parse(transplantOut).getOrThrow()
        val trSample = trInfo.fsb5Blocks.single().samples.single()
        val trRaw = FmodBankParser.extractSampleRawBytes(transplantOut, trInfo.fsb5Blocks.single(), trSample).getOrThrow()
        val trPcm = FsbAudioCodec.decodeToPcm16(trRaw, Fsb5Mode.FADPCM, 1, trSample.numSamples.toInt()).getOrThrow()
        assertTrue(
            "Single-pass boosted transplant RMS should exceed original soft sine",
            AudioLoudnessProcessor.measureRmsDbfs(trPcm) > AudioLoudnessProcessor.measureRmsDbfs(softSine) + 3.0f
        )
    }
}
