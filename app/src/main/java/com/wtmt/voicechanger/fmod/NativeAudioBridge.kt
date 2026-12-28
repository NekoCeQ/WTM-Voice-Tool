package com.wtmt.voicechanger.fmod

/**
 * Optional JNI bridge to native C audio acceleration library (libwtm_audio.so: stb_vorbis + C soft-limiter + C FADPCM).
 * Gracefully degrades to Kotlin / MediaCodec implementations when running in host JVM unit tests or unsupported ABIs.
 */
object NativeAudioBridge {

    val isAvailable: Boolean by lazy {
        try {
            System.loadLibrary("wtm_audio")
            true
        } catch (_: Throwable) {
            false
        }
    }

    data class NativeTranscodeResult(
        val encodedBytes: ByteArray,
        val sampleRate: Int,
        val channels: Int,
        val numFrames: Int
    )

    fun decodeOggVorbis(oggBytes: ByteArray): DecodedAudio? {
        if (!isAvailable || oggBytes.isEmpty()) return null
        val meta = IntArray(2)
        val pcm = nativeDecodeOggVorbisToPcm16(oggBytes, meta) ?: return null
        val sr = meta[0]
        val ch = meta[1]
        if (pcm.isEmpty() || sr <= 0 || ch <= 0) return null
        return DecodedAudio(pcm = pcm, sampleRate = sr, channels = ch)
    }

    fun transcodeOggVorbisBoosted(
        oggBytes: ByteArray,
        targetSampleRate: Int,
        targetChannels: Int,
        preset: VolumeBoostPreset,
        outputMode: Fsb5Mode,
        suppressNoise: Boolean = true
    ): NativeTranscodeResult? {
        if (!isAvailable || oggBytes.isEmpty()) return null
        val modeCode = when (outputMode) {
            Fsb5Mode.PCM16 -> 2
            Fsb5Mode.FADPCM -> 16
            else -> return null
        }
        val meta = IntArray(3)
        val encoded = nativeTranscodeOggVorbisBoosted(
            oggBytes = oggBytes,
            targetSampleRate = targetSampleRate,
            targetChannels = targetChannels,
            gainDb = if (preset.isActive) preset.gainDb else 0f,
            autoNormalize = preset.isActive && preset.autoNormalize,
            suppressNoise = suppressNoise,
            outputMode = modeCode,
            outMeta = meta
        ) ?: return null
        val sr = meta[0]
        val ch = meta[1]
        val frames = meta[2]
        if (encoded.isEmpty() || sr <= 0 || ch <= 0 || frames <= 0) return null
        return NativeTranscodeResult(
            encodedBytes = encoded,
            sampleRate = sr,
            channels = ch,
            numFrames = frames
        )
    }

    fun boostAndEncodePcm16(
        pcm: ShortArray,
        channels: Int,
        preset: VolumeBoostPreset,
        outputMode: Fsb5Mode,
        suppressNoise: Boolean = true,
        sampleRate: Int = 44100
    ): ByteArray? {
        if (!isAvailable || pcm.isEmpty()) return null
        val modeCode = when (outputMode) {
            Fsb5Mode.PCM16 -> 2
            Fsb5Mode.FADPCM -> 16
            else -> return null
        }
        return nativeBoostAndEncodePcm16(
            pcmArray = pcm,
            channels = channels.coerceAtLeast(1),
            sampleRate = if (sampleRate > 0) sampleRate else 44100,
            gainDb = if (preset.isActive) preset.gainDb else 0f,
            autoNormalize = preset.isActive && preset.autoNormalize,
            suppressNoise = suppressNoise,
            outputMode = modeCode
        )
    }

    private external fun nativeDecodeOggVorbisToPcm16(
        oggBytes: ByteArray,
        outMeta: IntArray
    ): ShortArray?

    private external fun nativeTranscodeOggVorbisBoosted(
        oggBytes: ByteArray,
        targetSampleRate: Int,
        targetChannels: Int,
        gainDb: Float,
        autoNormalize: Boolean,
        suppressNoise: Boolean,
        outputMode: Int,
        outMeta: IntArray
    ): ByteArray?

    private external fun nativeBoostAndEncodePcm16(
        pcmArray: ShortArray,
        channels: Int,
        sampleRate: Int,
        gainDb: Float,
        autoNormalize: Boolean,
        suppressNoise: Boolean,
        outputMode: Int
    ): ByteArray?
}
