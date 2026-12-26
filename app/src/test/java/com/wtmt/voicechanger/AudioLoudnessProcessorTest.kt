package com.wtmt.voicechanger

import com.wtmt.voicechanger.fmod.AudioLoudnessProcessor
import com.wtmt.voicechanger.fmod.VolumeBoostPreset
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class AudioLoudnessProcessorTest {

    private fun generateSine(frames: Int, amplitude: Double, freqHz: Double = 440.0, sr: Int = 44100): ShortArray {
        return ShortArray(frames) { i ->
            val v = sin(2.0 * PI * freqHz * i / sr) * amplitude * 32767.0
            v.toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    @Test
    fun `ORIGINAL preset passes audio through untouched`() {
        val src = generateSine(4410, 0.25)
        val out = AudioLoudnessProcessor.processPcm16(src, VolumeBoostPreset.ORIGINAL)
        assertArrayEquals(src, out)
    }

    @Test
    fun `fixed +6dB boost raises quiet signal cleanly by approximately 6 dB`() {
        val quiet = generateSine(4410, 0.08) // ~ -25 dBFS RMS
        val beforeDb = AudioLoudnessProcessor.measureRmsDbfs(quiet)
        val boosted = AudioLoudnessProcessor.processPcm16(quiet, VolumeBoostPreset.BOOST_6DB)
        val afterDb = AudioLoudnessProcessor.measureRmsDbfs(boosted)
        val delta = afterDb - beforeDb
        assertTrue("Expected ~+6dB boost, got ${delta}dB", delta in 5.7f..6.3f)
    }

    @Test
    fun `AUTO_BALANCE lifts quiet speech with silence padding toward target loudness`() {
        val silence = ShortArray(4410)
        val quietVoice = generateSine(8820, 0.06) // quiet voice ~ -27.4 dBFS
        val combined = silence + quietVoice + silence

        val boosted = AudioLoudnessProcessor.processPcm16(combined, VolumeBoostPreset.AUTO_BALANCE)
        val voiceSliceBefore = AudioLoudnessProcessor.measureRmsDbfs(quietVoice)
        val voiceSliceAfter = AudioLoudnessProcessor.measureRmsDbfs(boosted.copyOfRange(4410, 4410 + 8820))

        assertTrue(
            "Expected quiet voice to be lifted significantly (before=$voiceSliceBefore, after=$voiceSliceAfter)",
            voiceSliceAfter > voiceSliceBefore + 10.0f && voiceSliceAfter in -15.5f..-11.5f
        )
    }

    @Test
    fun `soft-knee limiter prevents hard clipping even under +12dB boost on loud signal`() {
        val loud = generateSine(4410, 0.85)
        val boosted = AudioLoudnessProcessor.processPcm16(loud, VolumeBoostPreset.BOOST_12DB)
        val maxAbs = boosted.maxOf { abs(it.toInt()) }
        assertTrue("Soft limiter ceiling (0.90) should stay <= 29600, got $maxAbs", maxAbs <= 29600)
        // Verify polarity preserved (no sign wrap-around overflow)
        for (i in loud.indices) {
            if (loud[i] > 100) assertTrue(boosted[i] > 0)
            if (loud[i] < -100) assertTrue(boosted[i] < 0)
        }
    }

    @Test
    fun `pure silence is never amplified`() {
        val silent = ShortArray(2048)
        val out = AudioLoudnessProcessor.processPcm16(silent, VolumeBoostPreset.AUTO_BALANCE)
        assertArrayEquals(silent, out)
    }
}
