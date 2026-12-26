package com.wtmt.voicechanger

import com.wtmt.voicechanger.fmod.AudioDecoder
import com.wtmt.voicechanger.fmod.DecodedAudio
import com.wtmt.voicechanger.fmod.FmodEventGraphResolver
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class StreamingAudioAndGraphTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun writeWav(target: File, sampleRate: Int, channels: Int, bitsPerSample: Int, pcmData: ByteArray): File {
        val blockAlign = channels * (bitsPerSample / 8)
        val byteRate = sampleRate * blockAlign
        val bb = ByteBuffer.allocate(44 + pcmData.size).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray(Charsets.US_ASCII))
        bb.putInt(36 + pcmData.size)
        bb.put("WAVE".toByteArray(Charsets.US_ASCII))
        bb.put("fmt ".toByteArray(Charsets.US_ASCII))
        bb.putInt(16)
        bb.putShort(1) // PCM
        bb.putShort(channels.toShort())
        bb.putInt(sampleRate)
        bb.putInt(byteRate)
        bb.putShort(blockAlign.toShort())
        bb.putShort(bitsPerSample.toShort())
        bb.put("data".toByteArray(Charsets.US_ASCII))
        bb.putInt(pcmData.size)
        bb.put(pcmData)
        target.writeBytes(bb.array())
        return target
    }

    @Test
    fun `tryParsePcmWav streams 8 16 and 24 bit PCM and rejects invalid files`() {
        val samples16 = shortArrayOf(0, 1000, -1000, 12345, -23456, 32767)
        val raw16 = ByteBuffer.allocate(samples16.size * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
            samples16.forEach { putShort(it) }
        }.array()
        val wav16 = writeWav(tempFolder.newFile("s16.wav"), 44100, 1, 16, raw16)
        val dec16 = AudioDecoder.tryParsePcmWav(wav16)
        assertNotNull(dec16)
        assertEquals(44100, dec16!!.sampleRate)
        assertEquals(1, dec16.channels)
        assertArrayEquals(samples16, dec16.pcm)

        val raw8 = byteArrayOf(128.toByte(), 255.toByte(), 0.toByte())
        val wav8 = writeWav(tempFolder.newFile("s8.wav"), 22050, 1, 8, raw8)
        val dec8 = AudioDecoder.tryParsePcmWav(wav8)
        assertNotNull(dec8)
        assertEquals(0.toShort(), dec8!!.pcm[0])
        assertTrue(dec8.pcm[1] > 30000)
        assertTrue(dec8.pcm[2] < -30000)

        val raw24 = byteArrayOf(0x00, 0x10, 0x20, 0x00, 0x00, 0x80.toByte())
        val wav24 = writeWav(tempFolder.newFile("s24.wav"), 48000, 1, 24, raw24)
        val dec24 = AudioDecoder.tryParsePcmWav(wav24)
        assertNotNull(dec24)
        assertEquals(0x2010.toShort(), dec24!!.pcm[0])
        assertEquals((-32768).toShort(), dec24.pcm[1])

        val badFile = tempFolder.newFile("not_wav.bin").apply { writeBytes(ByteArray(64) { 0x11 }) }
        assertNull(AudioDecoder.tryParsePcmWav(badFile))
    }

    @Test
    fun `convertFormat downsamples 48kHz to 24kHz cleanly with anti-aliasing filter`() {
        val frames48k = 4800
        val highFreq = ShortArray(frames48k) { i ->
            (sin(2.0 * PI * 18000.0 * i / 48000.0) * 24000.0).toInt().toShort()
        }
        val lowFreq = ShortArray(frames48k) { i ->
            (sin(2.0 * PI * 440.0 * i / 48000.0) * 24000.0).toInt().toShort()
        }
        val outHigh = AudioDecoder.convertFormat(DecodedAudio(highFreq, 48000, 1), 24000, 1)
        val outLow = AudioDecoder.convertFormat(DecodedAudio(lowFreq, 48000, 1), 24000, 1)
        assertEquals(24000, outHigh.sampleRate)
        assertEquals(2400, outHigh.numFrames)
        assertEquals(2400, outLow.numFrames)
        val highPeak = outHigh.pcm.maxOf { abs(it.toInt()) }
        val lowPeak = outLow.pcm.maxOf { abs(it.toInt()) }
        assertTrue("Expected anti-aliasing filter to attenuate 18kHz below 440Hz (high=$highPeak, low=$lowPeak)", highPeak < lowPeak)
    }

    @Test
    fun `parseWavsTableFromFile streams PROJ chunk without loading SND payload`() {
        fun u32(v: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()

        val guid = ByteArray(16) { (it + 1).toByte() }
        val expectedHex = guid.joinToString("") { "%02x".format(it) }

        val wavEntry = ByteArrayOutputStream().apply {
            write(guid)
            write(ByteArray(6)) // flags / reserved
            write(u32(2)) // sample index 2
        }.toByteArray()

        val wavsBody = ByteArrayOutputStream().apply {
            write("WAVS".toByteArray(Charsets.US_ASCII))
            write("WAV ".toByteArray(Charsets.US_ASCII))
            write(u32(wavEntry.size))
            write(wavEntry)
        }.toByteArray()

        val projBody = ByteArrayOutputStream().apply {
            write("PROJ".toByteArray(Charsets.US_ASCII))
            write("LIST".toByteArray(Charsets.US_ASCII))
            write(u32(wavsBody.size))
            write(wavsBody)
        }.toByteArray()

        val sndPayload = ByteArray(256 * 1024) { 0x55 }
        val riffBody = ByteArrayOutputStream().apply {
            write("FEV ".toByteArray(Charsets.US_ASCII))
            write("LIST".toByteArray(Charsets.US_ASCII))
            write(u32(projBody.size))
            write(projBody)
            write("SND ".toByteArray(Charsets.US_ASCII))
            write(u32(sndPayload.size))
            write(sndPayload)
        }.toByteArray()

        val bankFile = tempFolder.newFile("streamed_event_graph.assets.bank")
        val full = ByteArrayOutputStream().apply {
            write("RIFF".toByteArray(Charsets.US_ASCII))
            write(u32(riffBody.size))
            write(riffBody)
        }.toByteArray()
        bankFile.writeBytes(full)

        val map = FmodEventGraphResolver.parseWavsTableFromFile(bankFile, sampleCount = 5)
        assertEquals(1, map.size)
        assertEquals(2, map[expectedHex])
    }
}
