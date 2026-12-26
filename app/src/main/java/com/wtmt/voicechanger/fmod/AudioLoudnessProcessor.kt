package com.wtmt.voicechanger.fmod

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sqrt
import kotlin.math.tanh

enum class VolumeBoostPreset(
    val label: String,
    val shortLabel: String,
    val description: String,
    val gainDb: Float,
    val autoNormalize: Boolean
) {
    ORIGINAL(
        label = "保持原音量 (0 dB)",
        shortLabel = "原音量",
        description = "不做音量修改，保持原始音频波形",
        gainDb = 0f,
        autoNormalize = false
    ),
    AUTO_BALANCE(
        label = "智能响度均衡 (推荐)",
        shortLabel = "智能均衡",
        description = "自动检测人声响度并提亮至手游原版人声水平，自带软限幅防破音",
        gainDb = 0f,
        autoNormalize = true
    ),
    BOOST_3DB(
        label = "+3 dB 轻度提亮",
        shortLabel = "+3 dB",
        description = "温和放大约 1.4 倍，适合略微偏小的语音包",
        gainDb = 3f,
        autoNormalize = false
    ),
    BOOST_6DB(
        label = "+6 dB 明显放大",
        shortLabel = "+6 dB",
        description = "放大约 2.0 倍，适合大多数偏小的端游/动漫语音包",
        gainDb = 6f,
        autoNormalize = false
    ),
    BOOST_9DB(
        label = "+9 dB 强力放大",
        shortLabel = "+9 dB",
        description = "放大约 2.8 倍，适合外放或佩戴耳机仍明显偏小的语音包",
        gainDb = 9f,
        autoNormalize = false
    ),
    BOOST_12DB(
        label = "+12 dB 强效放大",
        shortLabel = "+12 dB",
        description = "放大约 4.0 倍，小音量语音包常用，全程软限幅保护防爆音",
        gainDb = 12f,
        autoNormalize = false
    ),
    BOOST_15DB(
        label = "+15 dB 超强放大",
        shortLabel = "+15 dB",
        description = "放大约 5.6 倍，适合极小音量或容易被引擎/炮声盖过的语音包",
        gainDb = 15f,
        autoNormalize = false
    ),
    BOOST_18DB(
        label = "+18 dB 极强放大",
        shortLabel = "+18 dB",
        description = "放大约 7.9 倍，适合特别轻声的语音包（可能轻微放大底噪）",
        gainDb = 18f,
        autoNormalize = false
    ),
    BOOST_21DB(
        label = "+21 dB 满载放大",
        shortLabel = "+21 dB",
        description = "放大约 11.2 倍，仅建议极端微弱音轨使用（可能明显放大底噪或带来压缩感）",
        gainDb = 21f,
        autoNormalize = false
    );

    val isActive: Boolean
        get() = this != ORIGINAL
}

/**
 * Pure-Kotlin PCM16 speech loudness normalizer and gain booster with a smooth soft-knee brickwall limiter.
 *
 * Designed specifically for War Thunder Mobile crew voice banks:
 *  - Measures active-speech RMS (ignoring leading/trailing silence below -45 dBFS)
 *  - Targets -13.5 dBFS active speech RMS in AUTO_BALANCE mode (matching official WTM crew clarity)
 *  - Applies smooth tanh soft-knee saturation above -2.2 dBFS (0.78) capped at -0.92 dBFS (0.90) so loud peaks never clip after FADPCM quantization
 */
object AudioLoudnessProcessor {

    private const val TARGET_ACTIVE_RMS = 0.211f       // ~ -13.5 dBFS
    private const val SILENCE_GATE_AMPLITUDE = 0.0056f // ~ -45 dBFS
    private const val MIN_MEANINGFUL_RMS = 0.002f      // ~ -54 dBFS (skip pure silence)
    private const val AUTO_MIN_GAIN_DB = -3.0f
    private const val AUTO_MAX_GAIN_DB = 18.0f

    private const val LIMITER_THRESHOLD = 0.78f        // -2.16 dBFS linear threshold
    private const val LIMITER_CEILING = 0.90f          // -0.92 dBFS headroom to avoid post-FADPCM clipping
    private const val LIMITER_HEADROOM = LIMITER_CEILING - LIMITER_THRESHOLD

    fun processPcm16(
        pcm: ShortArray,
        preset: VolumeBoostPreset
    ): ShortArray {
        if (!preset.isActive || pcm.isEmpty()) return pcm

        val linearGain = if (preset.autoNormalize) {
            computeAutoNormalizeGain(pcm)
        } else {
            10.0.pow(preset.gainDb.toDouble() / 20.0).toFloat()
        }

        if (abs(linearGain - 1.0f) < 0.01f) {
            return pcm
        }

        val out = ShortArray(pcm.size)
        for (i in pcm.indices) {
            val sampleNorm = pcm[i].toFloat() / 32768f
            val boosted = sampleNorm * linearGain
            val limited = softLimit(boosted)
            out[i] = (limited * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    /**
     * Computes the linear gain needed to bring active speech RMS to TARGET_ACTIVE_RMS.
     * Returns 1.0f if the clip is near-silent so background noise floors aren't amplified.
     */
    internal fun computeAutoNormalizeGain(pcm: ShortArray): Float {
        var activeSumSq = 0.0
        var activeCount = 0L
        var totalSumSq = 0.0

        for (s in pcm) {
            val x = s.toDouble() / 32768.0
            val sq = x * x
            totalSumSq += sq
            if (abs(x) >= SILENCE_GATE_AMPLITUDE) {
                activeSumSq += sq
                activeCount++
            }
        }

        val rms = if (activeCount >= 64) {
            sqrt(activeSumSq / activeCount.toDouble()).toFloat()
        } else {
            sqrt(totalSumSq / maxOf(1, pcm.size).toDouble()).toFloat()
        }

        if (rms < MIN_MEANINGFUL_RMS) return 1.0f

        val rawGainDb = (20.0 * log10((TARGET_ACTIVE_RMS / rms).toDouble())).toFloat()
        val clampedDb = rawGainDb.coerceIn(AUTO_MIN_GAIN_DB, AUTO_MAX_GAIN_DB)
        return 10.0.pow(clampedDb.toDouble() / 20.0).toFloat()
    }

    /**
     * Smooth soft-knee limiter:
     *  - |x| <= 0.80: linear (zero distortion)
     *  - |x| >  0.80: asymptotic tanh curve converging smoothly toward 0.985 (zero hard clipping)
     */
    internal fun softLimit(x: Float): Float {
        val ax = abs(x)
        if (ax <= LIMITER_THRESHOLD) return x
        val excess = (ax - LIMITER_THRESHOLD) / LIMITER_HEADROOM
        val compressed = LIMITER_THRESHOLD + LIMITER_HEADROOM * tanh(excess.toDouble()).toFloat()
        return sign(x) * compressed.coerceAtMost(LIMITER_CEILING)
    }

    fun measureRmsDbfs(pcm: ShortArray): Float {
        if (pcm.isEmpty()) return -96f
        var sumSq = 0.0
        for (s in pcm) {
            val x = s.toDouble() / 32768.0
            sumSq += x * x
        }
        val rms = sqrt(sumSq / pcm.size.toDouble())
        if (rms <= 1e-6) return -96f
        return (20.0 * log10(rms)).toFloat()
    }
}
