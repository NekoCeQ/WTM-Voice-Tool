package com.wtmt.voicechanger

import com.wtmt.voicechanger.fmod.AudioLoudnessProcessor
import com.wtmt.voicechanger.fmod.FsbAudioCodec
import com.wtmt.voicechanger.fmod.VolumeBoostPreset
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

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
            voiceSliceAfter > voiceSliceBefore + 10.0f && voiceSliceAfter in -16.5f..-11.5f
        )
    }

    @Test
    fun `soft-knee limiter prevents hard clipping even under +12dB boost on loud signal`() {
        val loud = generateSine(4410, 0.85)
        val boosted = AudioLoudnessProcessor.processPcm16(loud, VolumeBoostPreset.BOOST_12DB, suppressNoise = false)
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

    @Test
    fun `suppressNoise reduces noise floor in gaps while keeping speech RMS stable`() {
        val sr = 44100
        val noiseAmp = 0.007 // ~ -46 dBFS RMS
        val rng = java.util.Random(42L)
        fun noiseBed(frames: Int): ShortArray = ShortArray(frames) {
            val w = (rng.nextDouble() * 2.0 - 1.0) * noiseAmp * 32767.0
            w.toInt().coerceIn(-32768, 32767).toShort()
        }
        val gap1 = noiseBed(sr / 2)
        val gap2 = noiseBed(sr / 2)
        val voice = ShortArray(sr / 2) { i ->
            val v = sin(2.0 * PI * 440.0 * i / sr) * 0.14 * 32767.0
            val n = (rng.nextDouble() * 2.0 - 1.0) * noiseAmp * 32767.0
            (v + n).toInt().coerceIn(-32768, 32767).toShort()
        }
        val input = gap1 + voice + gap2

        val denoised = AudioLoudnessProcessor.processPcm16(input, VolumeBoostPreset.BOOST_12DB, sampleRate = sr, channels = 1, suppressNoise = true)
        val rawBoosted = AudioLoudnessProcessor.processPcm16(input, VolumeBoostPreset.BOOST_12DB, sampleRate = sr, channels = 1, suppressNoise = false)

        // Compare middle of trailing gap (well after envelope release settles)
        val gapStart = sr + sr / 4
        val gapEnd = input.size
        val gapDbDenoised = AudioLoudnessProcessor.measureRmsDbfs(denoised.copyOfRange(gapStart, gapEnd))
        val gapDbRaw = AudioLoudnessProcessor.measureRmsDbfs(rawBoosted.copyOfRange(gapStart, gapEnd))
        assertTrue(
            "Expected denoised gap RMS < raw gap RMS by > 6 dB (denoised=$gapDbDenoised, raw=$gapDbRaw)",
            gapDbDenoised < gapDbRaw - 6.0f
        )

        // Compare middle of speech segment (well after attack settles)
        val spStart = sr / 2 + sr / 8
        val spEnd = sr - sr / 16
        val spDbDenoised = AudioLoudnessProcessor.measureRmsDbfs(denoised.copyOfRange(spStart, spEnd))
        val spDbRaw = AudioLoudnessProcessor.measureRmsDbfs(rawBoosted.copyOfRange(spStart, spEnd))
        assertTrue(
            "Expected speech RMS delta < 1.5 dB (denoised=$spDbDenoised, raw=$spDbRaw)",
            abs(spDbDenoised - spDbRaw) < 1.5f
        )
    }

    @Test
    fun `AUTO_BALANCE leaves weak -50dBFS noise track untouched`() {
        val rng = java.util.Random(7L)
        val weakNoise = ShortArray(4410) {
            val w = (rng.nextDouble() * 2.0 - 1.0) * 0.005 * 32767.0 // RMS ~ 0.0029 (~ -50.8 dBFS)
            w.toInt().coerceIn(-32768, 32767).toShort()
        }
        val out = AudioLoudnessProcessor.processPcm16(weakNoise, VolumeBoostPreset.AUTO_BALANCE)
        assertArrayEquals(weakNoise, out)
    }

    @Test
    fun `closed-loop FADPCM outputs zero hiss on silence and achieves SNR at least 38dB on sine`() {
        val silence = ShortArray(1024)
        val encodedSilence = FsbAudioCodec.encodeFadpcm(silence, 1)
        val decodedSilence = FsbAudioCodec.decodeFadpcm(encodedSilence, 1, silence.size)
        assertTrue(decodedSilence.all { it.toInt() == 0 })

        val sine = generateSine(4096, 0.45, freqHz = 520.0, sr = 44100)
        val encodedSine = FsbAudioCodec.encodeFadpcm(sine, 1)
        val decodedSine = FsbAudioCodec.decodeFadpcm(encodedSine, 1, sine.size)
        var sigSq = 0.0
        var errSq = 0.0
        for (i in sine.indices) {
            val s = sine[i].toDouble()
            val e = s - decodedSine[i].toDouble()
            sigSq += s * s
            errSq += e * e
        }
        val snrDb = 10.0 * log10(sigSq / maxOf(1e-9, errSq))
        assertTrue("Expected closed-loop FADPCM SNR >= 38 dB, got ${snrDb} dB", snrDb >= 38.0)
    }

    @Test
    fun `two-pass streaming high-pass denoise handles stereo signal cleanly`() {
        val sr = 48000
        val frames = sr // 1s stereo
        val stereo = ShortArray(frames * 2)
        val rng = java.util.Random(99L)
        for (f in 0 until frames) {
            val isSpeech = f in (sr / 4) until (sr * 3 / 4)
            val l = if (isSpeech) (kotlin.math.sin(2.0 * kotlin.math.PI * 330.0 * f / sr) * 0.14 * 32767.0) else 0.0
            val r = if (isSpeech) (kotlin.math.sin(2.0 * kotlin.math.PI * 550.0 * f / sr) * 0.14 * 32767.0) else 0.0
            val nl = (rng.nextDouble() * 2.0 - 1.0) * 0.004 * 32767.0
            val nr = (rng.nextDouble() * 2.0 - 1.0) * 0.004 * 32767.0
            stereo[f * 2] = (l + nl).toInt().coerceIn(-32768, 32767).toShort()
            stereo[f * 2 + 1] = (r + nr).toInt().coerceIn(-32768, 32767).toShort()
        }
        val denoised = AudioLoudnessProcessor.processPcm16(
            pcm = stereo,
            preset = VolumeBoostPreset.BOOST_12DB,
            sampleRate = sr,
            channels = 2,
            suppressNoise = true
        )
        val rawBoosted = AudioLoudnessProcessor.processPcm16(
            pcm = stereo,
            preset = VolumeBoostPreset.BOOST_12DB,
            sampleRate = sr,
            channels = 2,
            suppressNoise = false
        )
        val tailStart = (sr * 7 / 8) * 2
        val tailDenoised = AudioLoudnessProcessor.measureRmsDbfs(denoised.copyOfRange(tailStart, denoised.size))
        val tailRaw = AudioLoudnessProcessor.measureRmsDbfs(rawBoosted.copyOfRange(tailStart, rawBoosted.size))
        assertTrue("Expected stereo gap noise suppression > 5 dB", tailDenoised < tailRaw - 5.0f)
    }
}
