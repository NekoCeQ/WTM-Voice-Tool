package com.wtmt.voicechanger.fmod

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure-Kotlin codecs for FMOD FSB5 PCM variants, IMA-ADPCM, and FMOD FADPCM (140-byte / 256-sample frames).
 */
object FsbAudioCodec {

    const val FADPCM_FRAME_BYTES = 140 // 0x8C bytes per channel -> 256 samples
    const val FADPCM_SAMPLES_PER_FRAME = 256

    private val FADPCM_COEF1 = intArrayOf(0, 60, 122, 115, 98, 0, 0, 0)
    private val FADPCM_COEF2 = intArrayOf(0, 0, 60, 52, 55, 0, 0, 0)

    private val IMA_INDEX_TABLE = intArrayOf(
        -1, -1, -1, -1, 2, 4, 6, 8,
        -1, -1, -1, -1, 2, 4, 6, 8
    )

    private val IMA_STEP_TABLE = intArrayOf(
        7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31,
        34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130, 143,
        157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658,
        724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024,
        3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899,
        15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767
    )

    fun decodeToPcm16(
        rawBytes: ByteArray,
        mode: Fsb5Mode,
        channels: Int,
        numFrames: Int
    ): Result<ShortArray> = runCatching {
        val ch = channels.coerceAtLeast(1)
        when (mode) {
            Fsb5Mode.PCM8 -> decodePcm8(rawBytes, ch, numFrames)
            Fsb5Mode.PCM16 -> decodePcm16(rawBytes, ch, numFrames)
            Fsb5Mode.PCM24 -> decodePcm24(rawBytes, ch, numFrames)
            Fsb5Mode.PCM32 -> decodePcm32(rawBytes, ch, numFrames)
            Fsb5Mode.PCMFLOAT -> decodePcmFloat(rawBytes, ch, numFrames)
            Fsb5Mode.FADPCM -> decodeFadpcm(rawBytes, ch, numFrames)
            Fsb5Mode.IMAADPCM -> decodeImaAdpcm(rawBytes, ch, numFrames)
            else -> error("不支持直接解码为 PCM 的格式: ${mode.label}")
        }
    }

    fun encodeFromPcm16(pcm: ShortArray, channels: Int, targetMode: Fsb5Mode): ByteArray {
        val ch = channels.coerceAtLeast(1)
        return when (targetMode) {
            Fsb5Mode.PCM16 -> encodePcm16(pcm)
            Fsb5Mode.FADPCM -> encodeFadpcm(pcm, ch)
            else -> error("不支持编码目标格式: ${targetMode.label}")
        }
    }

    fun encodePcm16(pcm: ShortArray): ByteArray {
        val out = ByteArray(pcm.size * 2)
        val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        for (s in pcm) {
            bb.putShort(s)
        }
        return out
    }

    private fun decodePcm8(raw: ByteArray, channels: Int, numFrames: Int): ShortArray {
        val total = minOf(raw.size, numFrames * channels)
        val out = ShortArray(total)
        for (i in 0 until total) {
            val u = (raw[i].toInt() and 0xFF) - 128
            out[i] = (u shl 8).toShort()
        }
        return out
    }

    private fun decodePcm16(raw: ByteArray, channels: Int, numFrames: Int): ShortArray {
        val total = minOf(raw.size / 2, numFrames * channels)
        val out = ShortArray(total)
        val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until total) {
            out[i] = bb.short
        }
        return out
    }

    private fun decodePcm24(raw: ByteArray, channels: Int, numFrames: Int): ShortArray {
        val total = minOf(raw.size / 3, numFrames * channels)
        val out = ShortArray(total)
        for (i in 0 until total) {
            val b1 = raw[i * 3 + 1].toInt() and 0xFF
            val b2 = raw[i * 3 + 2].toInt()
            out[i] = ((b2 shl 8) or b1).toShort()
        }
        return out
    }

    private fun decodePcm32(raw: ByteArray, channels: Int, numFrames: Int): ShortArray {
        val total = minOf(raw.size / 4, numFrames * channels)
        val out = ShortArray(total)
        val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until total) {
            out[i] = (bb.int shr 16).toShort()
        }
        return out
    }

    private fun decodePcmFloat(raw: ByteArray, channels: Int, numFrames: Int): ShortArray {
        val total = minOf(raw.size / 4, numFrames * channels)
        val out = ShortArray(total)
        val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until total) {
            val f = bb.float.coerceIn(-1f, 1f)
            out[i] = (f * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    /**
     * Decodes FMOD FADPCM frames (0x8C bytes per channel per 256 samples).
     */
    fun decodeFadpcm(raw: ByteArray, channels: Int, numFrames: Int): ShortArray {
        val ch = channels.coerceAtLeast(1)
        val totalOutFrames = if (numFrames > 0) {
            numFrames
        } else {
            (raw.size / (FADPCM_FRAME_BYTES * ch)) * FADPCM_SAMPLES_PER_FRAME
        }
        val out = ShortArray(totalOutFrames * ch)
        val blockBytesAllChannels = FADPCM_FRAME_BYTES * ch
        val totalBlocks = raw.size / blockBytesAllChannels

        val channelBuf = ShortArray(FADPCM_SAMPLES_PER_FRAME)
        for (block in 0 until totalBlocks) {
            val baseFrame = block * FADPCM_SAMPLES_PER_FRAME
            if (baseFrame >= totalOutFrames) break

            for (c in 0 until ch) {
                val frameOffset = block * blockBytesAllChannels + c * FADPCM_FRAME_BYTES
                decodeFadpcmSingleFrame(raw, frameOffset, channelBuf)
                val framesToCopy = minOf(FADPCM_SAMPLES_PER_FRAME, totalOutFrames - baseFrame)
                for (s in 0 until framesToCopy) {
                    out[(baseFrame + s) * ch + c] = channelBuf[s]
                }
            }
        }
        return out
    }

    private fun decodeFadpcmSingleFrame(raw: ByteArray, offset: Int, dst: ShortArray) {
        val coefsWord = readI32Le(raw, offset)
        val shiftsWord = readI32Le(raw, offset + 4)
        var hist1 = readS16Le(raw, offset + 8)
        var hist2 = readS16Le(raw, offset + 10)

        var outPos = 0
        var dataPos = offset + 12

        for (group in 0 until 8) {
            val coefIdx = (coefsWord ushr (group * 4)) and 0x07
            val rawShift = (shiftsWord ushr (group * 4)) and 0x0F
            val shift = (22 - rawShift).coerceIn(6, 22)
            val c1 = FADPCM_COEF1[coefIdx]
            val c2 = FADPCM_COEF2[coefIdx]

            // 4 uint32 words = 16 bytes = 32 nibbles per group
            for (w in 0 until 4) {
                var nibbles = readI32Le(raw, dataPos)
                dataPos += 4
                for (n in 0 until 8) {
                    val sample = (nibbles shl 28) shr shift
                    val predicted = (sample + hist1 * c1 - hist2 * c2 + 32) shr 6
                    val clamped = predicted.coerceIn(-32768, 32767)
                    dst[outPos++] = clamped.toShort()
                    hist2 = hist1
                    hist1 = clamped
                    nibbles = nibbles ushr 4
                }
            }
        }
    }

    /**
     * Encodes interleaved 16-bit PCM into FMOD FADPCM (0x8C bytes per channel per 256 samples).
     * Picks the best predictor coefficient (0..4) and shift (0..12) per 32-sample sub-block via MSE search.
     */
    fun encodeFadpcm(pcm: ShortArray, channels: Int): ByteArray {
        val ch = channels.coerceAtLeast(1)
        val totalFrames = pcm.size / ch
        val numBlocks = (totalFrames + FADPCM_SAMPLES_PER_FRAME - 1) / FADPCM_SAMPLES_PER_FRAME
        val out = ByteArray(numBlocks * ch * FADPCM_FRAME_BYTES)

        val channelSlice = ShortArray(FADPCM_SAMPLES_PER_FRAME)
        val hist1PerCh = IntArray(ch)
        val hist2PerCh = IntArray(ch)
        val bestNibbles = IntArray(32)
        val trialNibbles = IntArray(32)

        for (block in 0 until numBlocks) {
            val baseFrame = block * FADPCM_SAMPLES_PER_FRAME
            for (c in 0 until ch) {
                if (ch == 1) {
                    val copyLen = minOf(FADPCM_SAMPLES_PER_FRAME, totalFrames - baseFrame)
                    if (copyLen > 0) {
                        System.arraycopy(pcm, baseFrame, channelSlice, 0, copyLen)
                    }
                    if (copyLen < FADPCM_SAMPLES_PER_FRAME) {
                        channelSlice.fill(0, copyLen.coerceAtLeast(0), FADPCM_SAMPLES_PER_FRAME)
                    }
                } else {
                    for (s in 0 until FADPCM_SAMPLES_PER_FRAME) {
                        val f = baseFrame + s
                        channelSlice[s] = if (f < totalFrames) pcm[f * ch + c] else 0
                    }
                }
                val frameOffset = block * ch * FADPCM_FRAME_BYTES + c * FADPCM_FRAME_BYTES
                encodeFadpcmSingleFrame(
                    samples = channelSlice,
                    hist1Arr = hist1PerCh,
                    hist2Arr = hist2PerCh,
                    chIndex = c,
                    bestNibbles = bestNibbles,
                    trialNibbles = trialNibbles,
                    dst = out,
                    dstOffset = frameOffset
                )
            }
        }
        return out
    }

    private fun encodeFadpcmSingleFrame(
        samples: ShortArray,
        hist1Arr: IntArray,
        hist2Arr: IntArray,
        chIndex: Int,
        bestNibbles: IntArray,
        trialNibbles: IntArray,
        dst: ByteArray,
        dstOffset: Int
    ) {
        var coefsWord = 0
        var shiftsWord = 0
        var hist1 = hist1Arr[chIndex]
        var hist2 = hist2Arr[chIndex]

        writeS16Le(dst, dstOffset + 8, hist1)
        writeS16Le(dst, dstOffset + 10, hist2)

        var dataPos = dstOffset + 12

        for (group in 0 until 8) {
            val groupStart = group * 32
            var bestErr = Long.MAX_VALUE
            var bestCoefIdx = 0
            var bestRawShift = 0
            var bestEndH1 = hist1
            var bestEndH2 = hist2

            for (coefIdx in 0..4) {
                val c1 = FADPCM_COEF1[coefIdx]
                val c2 = FADPCM_COEF2[coefIdx]

                // Estimate max residual to select candidate shift range
                var maxAbsRes = 0
                var ph1 = hist1
                var ph2 = hist2
                for (i in 0 until 32) {
                    val target = samples[groupStart + i].toInt()
                    val pred = (ph1 * c1 - ph2 * c2 + 32) shr 6
                    val diff = abs(target - pred)
                    if (diff > maxAbsRes) maxAbsRes = diff
                    ph2 = ph1
                    ph1 = target
                }

                // Step size = 2^rawShift; residual covered up to 7 * step
                var estShift = 0
                while (estShift < 12 && (7 shl estShift) < maxAbsRes) {
                    estShift++
                }

                val minTry = (estShift - 1).coerceAtLeast(0)
                val maxTry = (estShift + 1).coerceAtMost(12)

                for (rawShift in minTry..maxTry) {
                    val shift = 22 - rawShift
                    val halfStep = if (rawShift > 0) 1 shl (rawShift - 1) else 0
                    var th1 = hist1
                    var th2 = hist2
                    var errSum = 0L

                    for (i in 0 until 32) {
                        val target = samples[groupStart + i].toInt()
                        val predBase = th1 * c1 - th2 * c2 + 32
                        val pred = predBase shr 6
                        val res = target - pred
                        var q = if (res >= 0) {
                            (res + halfStep) shr rawShift
                        } else {
                            -(((-res) + halfStep) shr rawShift)
                        }
                        if (q < -8) q = -8 else if (q > 7) q = 7

                        val nibble4 = q and 0x0F
                        trialNibbles[i] = nibble4
                        val reconStep = (nibble4 shl 28) shr shift
                        var recon = (reconStep + predBase) shr 6
                        if (recon < -32768) recon = -32768 else if (recon > 32767) recon = 32767
                        val e = (target - recon).toLong()
                        errSum += e * e
                        if (errSum >= bestErr) break
                        th2 = th1
                        th1 = recon
                    }

                    if (errSum < bestErr) {
                        bestErr = errSum
                        bestCoefIdx = coefIdx
                        bestRawShift = rawShift
                        bestEndH1 = th1
                        bestEndH2 = th2
                        System.arraycopy(trialNibbles, 0, bestNibbles, 0, 32)
                    }
                }
            }

            coefsWord = coefsWord or ((bestCoefIdx and 0x07) shl (group * 4))
            shiftsWord = shiftsWord or ((bestRawShift and 0x0F) shl (group * 4))
            hist1 = bestEndH1
            hist2 = bestEndH2

            for (w in 0 until 4) {
                var packed = 0
                val baseN = w * 8
                for (n in 0 until 8) {
                    packed = packed or ((bestNibbles[baseN + n] and 0x0F) shl (n * 4))
                }
                writeI32Le(dst, dataPos, packed)
                dataPos += 4
            }
        }

        writeI32Le(dst, dstOffset, coefsWord)
        writeI32Le(dst, dstOffset + 4, shiftsWord)
        hist1Arr[chIndex] = hist1
        hist2Arr[chIndex] = hist2
    }

    /**
     * Decodes FMOD FSB5 IMA-ADPCM (36-byte blocks per channel: 4-byte header + 32 bytes = 64 nibbles + 1 header sample = 65 samples).
     */
    private fun decodeImaAdpcm(raw: ByteArray, channels: Int, numFrames: Int): ShortArray {
        val ch = channels.coerceAtLeast(1)
        val blockPerCh = 36
        val samplesPerBlock = 65
        val fullBlockBytes = blockPerCh * ch
        val totalBlocks = raw.size / fullBlockBytes
        val outFrames = if (numFrames > 0) numFrames else totalBlocks * samplesPerBlock
        val out = ShortArray(outFrames * ch)

        for (b in 0 until totalBlocks) {
            val baseFrame = b * samplesPerBlock
            if (baseFrame >= outFrames) break

            for (c in 0 until ch) {
                val off = b * fullBlockBytes + c * blockPerCh
                var predictor = readS16Le(raw, off)
                var stepIdx = (raw[off + 2].toInt() and 0xFF).coerceIn(0, 88)

                if (baseFrame < outFrames) {
                    out[baseFrame * ch + c] = predictor.toShort()
                }
                var outIdx = 1
                for (byteIdx in 0 until 32) {
                    val byteVal = raw[off + 4 + byteIdx].toInt() and 0xFF
                    for (nibbleIdx in 0..1) {
                        if (baseFrame + outIdx >= outFrames) break
                        val code = if (nibbleIdx == 0) (byteVal and 0x0F) else ((byteVal ushr 4) and 0x0F)
                        val step = IMA_STEP_TABLE[stepIdx]
                        var diff = step shr 3
                        if ((code and 1) != 0) diff += step shr 2
                        if ((code and 2) != 0) diff += step shr 1
                        if ((code and 4) != 0) diff += step
                        predictor = if ((code and 8) != 0) predictor - diff else predictor + diff
                        predictor = predictor.coerceIn(-32768, 32767)
                        stepIdx = (stepIdx + IMA_INDEX_TABLE[code]).coerceIn(0, 88)
                        out[(baseFrame + outIdx) * ch + c] = predictor.toShort()
                        outIdx++
                    }
                }
            }
        }
        return out
    }

    fun writeWavFile(pcm: ShortArray, sampleRate: Int, channels: Int, outFile: File) {
        outFile.parentFile?.mkdirs()
        FileOutputStream(outFile).use { fos ->
            fos.write(buildWavBytes(pcm, sampleRate, channels))
        }
    }

    fun buildWavBytes(pcm: ShortArray, sampleRate: Int, channels: Int): ByteArray {
        val dataSize = pcm.size * 2
        val baos = ByteArrayOutputStream(44 + dataSize)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(sampleRate * channels * 2)
        header.putShort((channels * 2).toShort())
        header.putShort(16)
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSize)
        baos.write(header.array())
        baos.write(encodePcm16(pcm))
        return baos.toByteArray()
    }

    private fun readI32Le(b: ByteArray, off: Int): Int {
        return (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)
    }

    private fun readS16Le(b: ByteArray, off: Int): Int {
        val u = (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)
        return u.toShort().toInt()
    }

    private fun writeI32Le(b: ByteArray, off: Int, v: Int) {
        b[off] = (v and 0xFF).toByte()
        b[off + 1] = ((v ushr 8) and 0xFF).toByte()
        b[off + 2] = ((v ushr 16) and 0xFF).toByte()
        b[off + 3] = ((v ushr 24) and 0xFF).toByte()
    }

    private fun writeS16Le(b: ByteArray, off: Int, v: Int) {
        b[off] = (v and 0xFF).toByte()
        b[off + 1] = ((v ushr 8) and 0xFF).toByte()
    }
}
