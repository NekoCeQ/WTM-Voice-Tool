package com.wtmt.voicechanger

import com.wtmt.voicechanger.fmod.AudioDecoder
import com.wtmt.voicechanger.fmod.DecodedAudio
import com.wtmt.voicechanger.fmod.FmodBankParser
import com.wtmt.voicechanger.fmod.FmodBankRepacker
import com.wtmt.voicechanger.fmod.Fsb5Mode
import com.wtmt.voicechanger.fmod.FsbAudioCodec
import com.wtmt.voicechanger.fmod.SndhOffsetMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

class FmodEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun generateSinePcm(freqHz: Double, sampleRate: Int, frames: Int, channels: Int): ShortArray {
        val pcm = ShortArray(frames * channels)
        for (i in 0 until frames) {
            val v = (sin(2.0 * PI * freqHz * i / sampleRate) * 20000.0).roundToInt().toShort()
            for (c in 0 until channels) {
                pcm[i * channels + c] = v
            }
        }
        return pcm
    }

    @Test
    fun fadpcmEncodeDecodeRoundTripPreservesWaveform() {
        val sampleRate = 24000
        val frames = 1024
        val original = generateSinePcm(440.0, sampleRate, frames, channels = 1)

        val encoded = FsbAudioCodec.encodeFadpcm(original, channels = 1)
        assertEquals(4 * FsbAudioCodec.FADPCM_FRAME_BYTES, encoded.size)

        val decoded = FsbAudioCodec.decodeFadpcm(encoded, channels = 1, numFrames = frames)
        assertEquals(frames, decoded.size)

        var errSum = 0.0
        var sigSum = 0.0
        for (i in 0 until frames) {
            val diff = (original[i] - decoded[i]).toDouble()
            errSum += diff * diff
            sigSum += original[i].toDouble() * original[i].toDouble()
        }
        val snrRatio = sigSum / (errSum + 1.0)
        // High fidelity SNR > 100 (~20dB+) for ADPCM sine wave
        assertTrue("Expected high SNR on FADPCM round-trip, got ratio=$snrRatio", snrRatio > 100.0)
    }

    @Test
    fun wavWriteAndParseRoundTrip() {
        val pcm = generateSinePcm(660.0, 44100, 512, channels = 2)
        val wavFile = File(tempFolder.root, "test.wav")
        FsbAudioCodec.writeWavFile(pcm, 44100, 2, wavFile)

        val parsed = AudioDecoder.tryParsePcmWav(wavFile)
        assertTrue(parsed != null)
        assertEquals(44100, parsed!!.sampleRate)
        assertEquals(2, parsed.channels)
        assertEquals(pcm.size, parsed.pcm.size)
        for (i in pcm.indices) {
            assertEquals(pcm[i], parsed.pcm[i])
        }
    }

    @Test
    fun riffFevBankParseAndRepackPreservesStructureAndReplacesTargetSlot() {
        val slot0Pcm = generateSinePcm(300.0, 24000, 512, channels = 1)
        val slot1Pcm = generateSinePcm(800.0, 24000, 512, channels = 1)
        val customReplacementPcm = generateSinePcm(1200.0, 48000, 1024, channels = 2)

        val expectedHash = ByteArray(16) { (it + 1).toByte() }
        val originalFsb = FmodBankRepacker.buildFsb5Bytes(
            samples = listOf(
                FmodBankRepacker.BuiltSample(
                    name = "crew_hit_01",
                    sampleRate = 24000,
                    channels = 1,
                    numFrames = 512L,
                    loopStart = null,
                    loopEnd = null,
                    encodedBytes = FsbAudioCodec.encodeFadpcm(slot0Pcm, 1)
                ),
                FmodBankRepacker.BuiltSample(
                    name = "crew_reload_01",
                    sampleRate = 24000,
                    channels = 1,
                    numFrames = 512L,
                    loopStart = null,
                    loopEnd = null,
                    encodedBytes = FsbAudioCodec.encodeFadpcm(slot1Pcm, 1)
                )
            ),
            mode = Fsb5Mode.FADPCM,
            version = 1,
            originalHash = expectedHash,
            includeNames = true
        )

        val sourceBankFile = File(tempFolder.root, "crew_dialogs_ground_zh.assets.bank")
        writeSyntheticRiffFevBank(sourceBankFile, originalFsb)

        val parsed = FmodBankParser.parse(sourceBankFile).getOrThrow()
        assertTrue(parsed.isRiffFev)
        assertEquals(135, parsed.fmodVersion)
        assertEquals(SndhOffsetMode.ABSOLUTE_FILE, parsed.sndhMode)
        assertEquals(1, parsed.fsb5Blocks.size)
        assertEquals(2, parsed.totalSubsounds)
        assertEquals("crew_hit_01", parsed.fsb5Blocks[0].samples[0].name)
        assertEquals("crew_reload_01", parsed.fsb5Blocks[0].samples[1].name)

        // Repack replacing only slot #1 with a 48kHz stereo clip (should auto-resample to 24kHz mono)
        val repackedFile = File(tempFolder.root, "repacked.assets.bank")
        val repackRes = FmodBankRepacker.repackBank(
            sourceBankFile = sourceBankFile,
            bankInfo = parsed,
            targetBlockIndex = 0,
            replacements = mapOf(1 to DecodedAudio(customReplacementPcm, 48000, 2)),
            outputMode = Fsb5Mode.FADPCM,
            outputFile = repackedFile
        ).getOrThrow()

        assertEquals(1, repackRes.replacedCount)
        assertEquals(1, repackRes.preservedCount)
        assertEquals(0, repackRes.silenceFallbackCount)

        // Re-parse the repacked bank and verify structural integrity
        val reparsed = FmodBankParser.parse(repackedFile).getOrThrow()
        assertTrue(reparsed.isRiffFev)
        assertEquals(SndhOffsetMode.ABSOLUTE_FILE, reparsed.sndhMode)
        assertEquals(1, reparsed.fsb5Blocks.size)
        val block = reparsed.fsb5Blocks[0]
        assertEquals(Fsb5Mode.FADPCM, block.mode)
        assertEquals(2, block.samples.size)
        assertEquals("crew_hit_01", block.samples[0].name)
        assertEquals("crew_reload_01", block.samples[1].name)
        assertEquals(24000, block.samples[1].sampleRate)
        assertEquals(1, block.samples[1].channels)
        assertTrue(block.hashBytes.contentEquals(expectedHash))

        // Verify slot 0 raw bytes were preserved identically
        val origSlot0 = FmodBankParser.extractSampleRawBytes(sourceBankFile, parsed.fsb5Blocks[0], parsed.fsb5Blocks[0].samples[0]).getOrThrow()
        val newSlot0 = FmodBankParser.extractSampleRawBytes(repackedFile, block, block.samples[0]).getOrThrow()
        assertTrue(origSlot0.contentEquals(newSlot0))
    }

    private fun writeSyntheticRiffFevBank(dest: File, fsb5Bytes: ByteArray) {
        val baos = ByteArrayOutputStream()
        fun writeU32(v: Int) {
            baos.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array())
        }

        // RIFF header placeholder (12 bytes)
        baos.write("RIFF".toByteArray(Charsets.US_ASCII))
        writeU32(0)
        baos.write("FEV ".toByteArray(Charsets.US_ASCII))

        // FMT chunk (8 + 8 = 16 bytes -> pos 28)
        baos.write("FMT ".toByteArray(Charsets.US_ASCII))
        writeU32(8)
        writeU32(135) // fmodVersion
        writeU32(135) // compatVersion

        // SNDH chunk (8 + 12 = 20 bytes -> pos 48)
        val sndhPos = baos.size()
        baos.write("SNDH".toByteArray(Charsets.US_ASCII))
        writeU32(12)
        writeU32(0) // headerVal
        writeU32(0) // placeholder fsb offset
        writeU32(fsb5Bytes.size)

        // SND chunk header (8 bytes -> pos 56)
        baos.write("SND ".toByteArray(Charsets.US_ASCII))
        val sndPayloadStart = baos.size() + 4
        val pad = (32 - (sndPayloadStart % 32)) % 32
        writeU32(pad + fsb5Bytes.size)
        baos.write(ByteArray(pad))
        val fsbAbsOffset = baos.size()
        baos.write(fsb5Bytes)

        val full = baos.toByteArray()
        val bb = ByteBuffer.wrap(full).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(4, full.size - 8) // RIFF size
        bb.putInt(sndhPos + 12, fsbAbsOffset) // patch SNDH absolute offset
        dest.writeBytes(full)
    }
}
