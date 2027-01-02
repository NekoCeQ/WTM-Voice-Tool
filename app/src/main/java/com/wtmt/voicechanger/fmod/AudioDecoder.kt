package com.wtmt.voicechanger.fmod

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt

object AudioDecoder {

    const val MAX_STUDIO_AUDIO_FILE_BYTES: Long = 64L * 1024L * 1024L
    const val MAX_DECODED_PCM_SAMPLES: Int = 64 * 1024 * 1024

    /**
     * Decodes a WAV/MP3/OGG/M4A/FLAC/AAC audio Uri into 16-bit signed interleaved PCM.
     */
    suspend fun decodeUri(context: Context, uri: Uri): Result<DecodedAudio> =
        withContext(Dispatchers.IO) {
            runCatching {
                val declaredSize = runCatching {
                    context.contentResolver.query(
                        uri,
                        arrayOf(android.provider.OpenableColumns.SIZE),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idx = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                            if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else -1L
                        } else -1L
                    } ?: -1L
                }.getOrDefault(-1L)
                if (declaredSize > MAX_STUDIO_AUDIO_FILE_BYTES) {
                    error("所选音频文件超过 64 MB 安全上限，请压缩或裁剪后重试")
                }

                val tempFile = File(context.cacheDir, "decode_${System.nanoTime()}.audio")
                try {
                    val ins = context.contentResolver.openInputStream(uri)
                        ?: error("无法读取所选音频文件")
                    ins.use { input ->
                        tempFile.outputStream().use { output ->
                            val buf = ByteArray(64 * 1024)
                            var copied = 0L
                            while (true) {
                                val r = input.read(buf)
                                if (r <= 0) break
                                copied += r
                                if (copied > MAX_STUDIO_AUDIO_FILE_BYTES) {
                                    error("所选音频文件超过 64 MB 安全上限，请压缩或裁剪后重试")
                                }
                                output.write(buf, 0, r)
                            }
                        }
                    }
                    decodeFile(tempFile).getOrThrow()
                } finally {
                    tempFile.delete()
                }
            }
        }

    fun decodeFile(file: File): Result<DecodedAudio> = runCatching {
        // Fast path for uncompressed PCM WAV files (also works on JVM unit tests without MediaCodec)
        tryParsePcmWav(file)?.let { return@runCatching it }
        decodeWithMediaCodec { extractor -> extractor.setDataSource(file.absolutePath) }
    }

    /**
     * Decodes an in-memory OGG/MP3/M4A byte array directly via MediaDataSource without temp disk files.
     */
    fun decodeBytesInMemory(bytes: ByteArray): Result<DecodedAudio> = runCatching {
        val dataSource = object : MediaDataSource() {
            override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
                if (position >= bytes.size) return -1
                val avail = (bytes.size - position.toInt()).coerceAtMost(size)
                System.arraycopy(bytes, position.toInt(), buffer, offset, avail)
                return avail
            }

            override fun getSize(): Long = bytes.size.toLong()
            override fun close() = Unit
        }
        decodeWithMediaCodec { extractor -> extractor.setDataSource(dataSource) }
    }

    fun tryParsePcmWav(file: File): DecodedAudio? {
        if (!file.exists() || !file.isFile) return null
        val fileLen = file.length()
        if (fileLen < 44L) return null

        RandomAccessFile(file, "r").use { raf ->
            val header12 = ByteArray(12)
            raf.seek(0L)
            raf.readFully(header12)
            val riff = String(header12, 0, 4, Charsets.US_ASCII)
            val wave = String(header12, 8, 4, Charsets.US_ASCII)
            if (riff != "RIFF" || wave != "WAVE") return null

            var pos = 12L
            var audioFormat = 0
            var channels = 0
            var sampleRate = 0
            var bitsPerSample = 0
            var dataStart = -1L
            var dataLen = 0L
            val chunkHdr = ByteArray(8)

            while (pos + 8L <= fileLen) {
                raf.seek(pos)
                raf.readFully(chunkHdr)
                val id = String(chunkHdr, 0, 4, Charsets.US_ASCII)
                val size = ByteBuffer.wrap(chunkHdr, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                val payload = pos + 8L
                if (payload + size > fileLen) break
                when (id) {
                    "fmt " -> if (size >= 16L) {
                        val fmtBytes = ByteArray(16)
                        raf.readFully(fmtBytes)
                        val fmtBb = ByteBuffer.wrap(fmtBytes).order(ByteOrder.LITTLE_ENDIAN)
                        audioFormat = fmtBb.getShort(0).toInt() and 0xFFFF
                        channels = fmtBb.getShort(2).toInt() and 0xFFFF
                        sampleRate = fmtBb.getInt(4)
                        bitsPerSample = fmtBb.getShort(14).toInt() and 0xFFFF
                    }
                    "data" -> {
                        dataStart = payload
                        dataLen = size
                    }
                }
                val padded = if ((size and 1L) != 0L) size + 1L else size
                pos = payload + padded
                if (audioFormat != 0 && dataStart >= 0L) break
            }

            if (audioFormat != 1 || dataStart < 0L || dataLen <= 0L || channels <= 0 || sampleRate <= 0) {
                return null
            }
            val bytesPerSample = when (bitsPerSample) {
                8 -> 1
                16 -> 2
                24 -> 3
                else -> return null
            }
            val totalSamplesLong = dataLen / bytesPerSample
            if (totalSamplesLong <= 0L) return null
            if (totalSamplesLong > MAX_DECODED_PCM_SAMPLES.toLong()) {
                error("音频文件过长，解码后采样数超过安全上限，请裁剪后重试")
            }
            val totalSamples = totalSamplesLong.toInt()
            val pcm = ShortArray(totalSamples)
            val bufSamples = 16 * 1024
            val ioBuf = ByteArray(bufSamples * bytesPerSample)

            raf.seek(dataStart)
            var outIdx = 0
            while (outIdx < totalSamples) {
                val samplesToRead = minOf(bufSamples, totalSamples - outIdx)
                val bytesToRead = samplesToRead * bytesPerSample
                raf.readFully(ioBuf, 0, bytesToRead)
                when (bitsPerSample) {
                    16 -> {
                        var bi = 0
                        for (i in 0 until samplesToRead) {
                            val lo = ioBuf[bi].toInt() and 0xFF
                            val hi = ioBuf[bi + 1].toInt()
                            pcm[outIdx++] = ((hi shl 8) or lo).toShort()
                            bi += 2
                        }
                    }
                    8 -> {
                        for (i in 0 until samplesToRead) {
                            pcm[outIdx++] = (((ioBuf[i].toInt() and 0xFF) - 128) shl 8).toShort()
                        }
                    }
                    24 -> {
                        var bi = 0
                        for (i in 0 until samplesToRead) {
                            val b1 = ioBuf[bi + 1].toInt() and 0xFF
                            val b2 = ioBuf[bi + 2].toInt()
                            pcm[outIdx++] = ((b2 shl 8) or b1).toShort()
                            bi += 3
                        }
                    }
                }
            }
            return DecodedAudio(pcm = pcm, sampleRate = sampleRate, channels = channels)
        }
    }

    private fun decodeWithMediaCodec(configureSource: (MediaExtractor) -> Unit): DecodedAudio {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            configureSource(extractor)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            if (trackIndex < 0 || format == null) {
                error("文件中未找到音轨")
            }

            extractor.selectTrack(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: error("未知音频 MIME 类型")
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val pcmChunks = ArrayList<ShortArray>(32)
            var totalShorts = 0
            var scratch = ByteArray(16 * 1024)
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val timeoutUs = 2_000L
            var stallCycles = 0
            val maxStallCycles = 2_000

            while (!outputDone && stallCycles < maxStallCycles) {
                var madeProgress = false
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(timeoutUs)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val read = extractor.readSampleData(inBuf, 0)
                            if (read < 0) {
                                codec.queueInputBuffer(
                                    inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                            madeProgress = true
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
                when {
                    outIdx >= 0 -> {
                        madeProgress = true
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val byteCount = bufferInfo.size and 1.inv()
                            if (byteCount > 0) {
                                if (scratch.size < byteCount) {
                                    scratch = ByteArray(byteCount)
                                }
                                outBuf.get(scratch, 0, byteCount)
                                val shortCount = byteCount / 2
                                if (totalShorts.toLong() + shortCount.toLong() > MAX_DECODED_PCM_SAMPLES.toLong()) {
                                    error("音频文件过长，解码后采样数超过安全上限，请裁剪后重试")
                                }
                                val chunk = ShortArray(shortCount)
                                var bi = 0
                                for (si in 0 until shortCount) {
                                    val lo = scratch[bi].toInt() and 0xFF
                                    val hi = scratch[bi + 1].toInt()
                                    chunk[si] = ((hi shl 8) or lo).toShort()
                                    bi += 2
                                }
                                pcmChunks.add(chunk)
                                totalShorts += shortCount
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        madeProgress = true
                        val newFmt = codec.outputFormat
                        if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                }
                stallCycles = if (madeProgress) 0 else stallCycles + 1
            }

            val shorts = ShortArray(totalShorts)
            var dstPos = 0
            for (chunk in pcmChunks) {
                System.arraycopy(chunk, 0, shorts, dstPos, chunk.size)
                dstPos += chunk.size
            }
            return DecodedAudio(pcm = shorts, sampleRate = sampleRate, channels = channels)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Converts channel layout and resamples PCM16 via linear interpolation to match target rate & channels.
     */
    fun convertFormat(
        audio: DecodedAudio,
        targetSampleRate: Int,
        targetChannels: Int
    ): DecodedAudio {
        val dstCh = targetChannels.coerceIn(1, 2)
        val dstRate = targetSampleRate.coerceIn(8000, 96000)

        val chConverted = convertChannels(audio.pcm, audio.channels, dstCh)
        if (audio.sampleRate == dstRate) {
            return DecodedAudio(chConverted, dstRate, dstCh)
        }

        val srcFrames = chConverted.size / dstCh
        if (srcFrames <= 1) {
            return DecodedAudio(chConverted, dstRate, dstCh)
        }

        val dstFrames = ((srcFrames.toDouble() * dstRate) / audio.sampleRate).roundToInt().coerceAtLeast(1)
        val out = ShortArray(dstFrames * dstCh)
        val srcPerDst = audio.sampleRate.toDouble() / dstRate.toDouble()

        if (srcPerDst > 1.05) {
            // Anti-aliasing Hann-windowed low-pass filter during downsampling (e.g. 48kHz -> 24kHz)
            val halfWidth = ceil(srcPerDst).toInt().coerceIn(1, 8)
            val invHalf = 1.0 / (halfWidth + 1).toDouble()
            val acc = DoubleArray(dstCh)
            for (f in 0 until dstFrames) {
                val center = f * srcPerDst
                val centerIdx = floor(center + 0.5).toInt()
                val kStart = (centerIdx - halfWidth).coerceAtLeast(0)
                val kEnd = (centerIdx + halfWidth).coerceAtMost(srcFrames - 1)
                var wSum = 0.0
                for (c in 0 until dstCh) acc[c] = 0.0
                for (k in kStart..kEnd) {
                    val dist = abs(k.toDouble() - center) * invHalf
                    if (dist >= 1.0) continue
                    val w = 0.5 * (1.0 + cos(PI * dist))
                    wSum += w
                    val base = k * dstCh
                    for (c in 0 until dstCh) {
                        acc[c] += chConverted[base + c].toDouble() * w
                    }
                }
                val dstBase = f * dstCh
                if (wSum <= 1e-9) {
                    val clamped = centerIdx.coerceIn(0, srcFrames - 1)
                    for (c in 0 until dstCh) {
                        out[dstBase + c] = chConverted[clamped * dstCh + c]
                    }
                } else {
                    val invW = 1.0 / wSum
                    for (c in 0 until dstCh) {
                        out[dstBase + c] = (acc[c] * invW).roundToInt().coerceIn(-32768, 32767).toShort()
                    }
                }
            }
        } else {
            val ratio = (srcFrames - 1).toDouble() / maxOf(1, dstFrames - 1).toDouble()
            for (f in 0 until dstFrames) {
                val pos = f * ratio
                val idx0 = pos.toInt().coerceIn(0, srcFrames - 1)
                val idx1 = (idx0 + 1).coerceAtMost(srcFrames - 1)
                val frac = pos - idx0
                for (c in 0 until dstCh) {
                    val s0 = chConverted[idx0 * dstCh + c].toInt()
                    val s1 = chConverted[idx1 * dstCh + c].toInt()
                    val v = (s0 + (s1 - s0) * frac).roundToInt().coerceIn(-32768, 32767)
                    out[f * dstCh + c] = v.toShort()
                }
            }
        }
        return DecodedAudio(out, dstRate, dstCh)
    }

    private fun convertChannels(pcm: ShortArray, srcCh: Int, dstCh: Int): ShortArray {
        val safeSrc = srcCh.coerceAtLeast(1)
        if (safeSrc == dstCh) return pcm
        val frames = pcm.size / safeSrc
        val out = ShortArray(frames * dstCh)
        when {
            dstCh == 1 -> {
                for (f in 0 until frames) {
                    var sum = 0
                    for (c in 0 until safeSrc) sum += pcm[f * safeSrc + c].toInt()
                    out[f] = (sum / safeSrc).coerceIn(-32768, 32767).toShort()
                }
            }
            safeSrc == 1 && dstCh == 2 -> {
                for (f in 0 until frames) {
                    val s = pcm[f]
                    out[f * 2] = s
                    out[f * 2 + 1] = s
                }
            }
            else -> {
                for (f in 0 until frames) {
                    for (c in 0 until dstCh) {
                        out[f * dstCh + c] = pcm[f * safeSrc + (c % safeSrc)]
                    }
                }
            }
        }
        return out
    }
}

/**
 * High-speed reusable direct MediaCodec Vorbis decoder for batch FSB5 sample decoding.
 *
 * Instead of writing 600+ temp .ogg files and creating/destroying 600+ MediaExtractor + MediaCodec
 * instances (~60s), each worker thread holds one MediaCodec configured directly with csd-0/csd-1
 * and calls codec.flush() (< 0.3ms) between tracks sharing the same (sampleRate, channels, setupCrc32).
 * Automatically falls back to in-memory MediaDataSource Ogg decoding if direct decoding ever fails.
 */
class FsbVorbisBatchDecoder : SampleDecoderSession {

    private data class CodecKey(val sampleRate: Int, val channels: Int, val setupCrc: Int)

    private enum class DirectMode { WITH_TRAILER, NO_TRAILER, DISABLED }

    private var codec: MediaCodec? = null
    private var currentKey: CodecKey? = null
    private var outputSampleRate: Int = 44100
    private var outputChannels: Int = 1
    private var directMode: DirectMode = DirectMode.WITH_TRAILER
    private var scratch = ByteArray(32 * 1024)
    private val bufferInfo = MediaCodec.BufferInfo()

    override fun decode(sample: Fsb5SampleInfo, rawBytes: ByteArray): DecodedAudio? {
        // Validate Vorbis metadata first so a single corrupt/non-Vorbis sample never downgrades directMode
        val setupCrc = FsbVorbisRebuilder.extractSetupCrc32(sample)
        val setupPacket = if (setupCrc != null) FsbVorbisRebuilder.getSetupPacket(sample) else null
        val packets = if (setupPacket != null) FsbVorbisRebuilder.parseFsbVorbisPackets(rawBytes) else emptyList()

        if (setupCrc != null && setupPacket != null && packets.isNotEmpty()) {
            if (directMode == DirectMode.WITH_TRAILER) {
                val res = runCatching {
                    decodeDirect(sample, setupCrc, setupPacket, packets, appendTrailer = true)
                }.getOrNull()
                if (res != null && res.pcm.isNotEmpty()) return res
                // Probe raw packet mode without 4-byte trailer on devices whose MediaCodec handles framing internally
                releaseCodec()
                directMode = DirectMode.NO_TRAILER
            }
            if (directMode == DirectMode.NO_TRAILER) {
                val res = runCatching {
                    decodeDirect(sample, setupCrc, setupPacket, packets, appendTrailer = false)
                }.getOrNull()
                if (res != null && res.pcm.isNotEmpty()) return res
                releaseCodec()
                directMode = DirectMode.DISABLED
            }
        }
        return runCatching {
            val ogg = FsbVorbisRebuilder.rebuildOggVorbis(sample, rawBytes).getOrThrow()
            AudioDecoder.decodeBytesInMemory(ogg).getOrThrow()
        }.getOrNull()
    }

    private fun decodeDirect(
        sample: Fsb5SampleInfo,
        setupCrc: Int,
        setupPacket: ByteArray,
        packets: List<ByteArray>,
        appendTrailer: Boolean
    ): DecodedAudio? {
        if (packets.isEmpty()) return null

        val channels = sample.channels.coerceIn(1, 8)
        val sampleRate = sample.sampleRate.coerceAtLeast(8000)
        val key = CodecKey(sampleRate, channels, setupCrc)

        val dec = ensureCodec(key, setupPacket)
        val pcmChunks = ArrayList<ShortArray>(32)
        var totalShorts = 0

        var pktIdx = 0
        var inputDone = false
        var outputDone = false
        var stallCycles = 0

        while (!outputDone && stallCycles < 500) {
            var progressed = false
            val waitUs = if (stallCycles == 0) 0L else 1_000L

            if (!inputDone) {
                val inIdx = dec.dequeueInputBuffer(waitUs)
                if (inIdx >= 0) {
                    progressed = true
                    val inBuf = dec.getInputBuffer(inIdx)
                    if (inBuf != null) {
                        inBuf.clear()
                        if (pktIdx < packets.size) {
                            val pkt = packets[pktIdx]
                            val extra = if (appendTrailer) 4 else 0
                            if (pkt.size + extra > inBuf.capacity()) return null
                            inBuf.put(pkt)
                            if (appendTrailer) {
                                // Android C2SoftVorbisDec / SoftVorbis 4-byte LE int32 numPageSamples (-1) trailer
                                inBuf.put(0xFF.toByte())
                                inBuf.put(0xFF.toByte())
                                inBuf.put(0xFF.toByte())
                                inBuf.put(0xFF.toByte())
                            }
                            dec.queueInputBuffer(inIdx, 0, pkt.size + extra, pktIdx * 1000L, 0)
                            pktIdx++
                        } else {
                            dec.queueInputBuffer(inIdx, 0, 0, pktIdx * 1000L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        }
                    }
                }
            }

            val outIdx = dec.dequeueOutputBuffer(bufferInfo, if (progressed) 0L else 1_000L)
            when {
                outIdx >= 0 -> {
                    progressed = true
                    val outBuf = dec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size >= 2) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val byteCount = bufferInfo.size and 0x7FFFFFFE
                        val shortCount = byteCount ushr 1
                        if (scratch.size < byteCount) {
                            scratch = ByteArray(byteCount)
                        }
                        outBuf.get(scratch, 0, byteCount)
                        val chunkShorts = ShortArray(shortCount)
                        var bi = 0
                        for (si in 0 until shortCount) {
                            val lo = scratch[bi].toInt() and 0xFF
                            val hi = scratch[bi + 1].toInt()
                            chunkShorts[si] = ((hi shl 8) or lo).toShort()
                            bi += 2
                        }
                        pcmChunks.add(chunkShorts)
                        totalShorts += shortCount
                    }
                    dec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    progressed = true
                    val newFmt = dec.outputFormat
                    if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        outputSampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        outputChannels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                }
            }

            if (progressed) stallCycles = 0 else stallCycles++
        }

        // Flush immediately so the next track starts with clean Vorbis MDCT overlap state
        dec.flush()

        if (totalShorts <= 0) return null
        val shorts = ShortArray(totalShorts)
        var dstOff = 0
        for (i in pcmChunks.indices) {
            val c = pcmChunks[i]
            System.arraycopy(c, 0, shorts, dstOff, c.size)
            dstOff += c.size
        }
        pcmChunks.clear()
        return DecodedAudio(pcm = shorts, sampleRate = outputSampleRate, channels = outputChannels)
    }

    private fun ensureCodec(key: CodecKey, setupPacket: ByteArray): MediaCodec {
        val existing = codec
        if (existing != null && currentKey == key) {
            return existing
        }
        releaseCodec()

        val identPacket = FsbVorbisRebuilder.buildIdentificationPacket(key.channels, key.sampleRate)
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_VORBIS, key.sampleRate, key.channels).apply {
            setByteBuffer("csd-0", ByteBuffer.wrap(identPacket))
            setByteBuffer("csd-1", ByteBuffer.wrap(setupPacket))
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 65536)
        }

        val created = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_VORBIS)
        created.configure(format, null, null, 0)
        created.start()
        codec = created
        currentKey = key
        outputSampleRate = key.sampleRate
        outputChannels = key.channels
        return created
    }

    private fun releaseCodec() {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        codec = null
        currentKey = null
    }

    override fun close() {
        releaseCodec()
    }
}

class AudioPreviewPlayer {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val playbackGen = AtomicInteger(0)

    private class ActivePcmSession(
        val track: AudioTrack,
        val gen: Int,
        val cancelled: AtomicBoolean = AtomicBoolean(false),
        val released: AtomicBoolean = AtomicBoolean(false)
    ) {
        @Volatile
        var writerThread: Thread? = null

        fun releaseOnce() {
            if (released.compareAndSet(false, true)) {
                runCatching { track.release() }
            }
        }
    }

    private class ActiveMediaSession(
        val player: MediaPlayer,
        val gen: Int,
        val released: AtomicBoolean = AtomicBoolean(false)
    ) {
        fun stopAndReleaseOnce() {
            if (released.compareAndSet(false, true)) {
                runCatching { if (player.isPlaying) player.stop() }
                runCatching { player.release() }
            }
        }
    }

    @Volatile
    private var activePcm: ActivePcmSession? = null

    @Volatile
    private var activeMedia: ActiveMediaSession? = null

    fun playPcm(audio: DecodedAudio, onComplete: () -> Unit = {}) {
        stop()
        val gen = playbackGen.incrementAndGet()
        val channelMask = if (audio.channels <= 1) {
            AudioFormat.CHANNEL_OUT_MONO
        } else {
            AudioFormat.CHANNEL_OUT_STEREO
        }
        val safeAudio = if (audio.channels > 2) {
            AudioDecoder.convertFormat(audio, audio.sampleRate, 2)
        } else {
            audio
        }
        val pcmBytes = FsbAudioCodec.encodePcm16(safeAudio.pcm)
        if (pcmBytes.isEmpty()) {
            mainHandler.post { onComplete() }
            return
        }

        val safeRate = safeAudio.sampleRate.coerceIn(8000, 96000)
        val totalFrames = safeAudio.numFrames
        val minBuf = AudioTrack.getMinBufferSize(safeRate, channelMask, AudioFormat.ENCODING_PCM_16BIT)
            .coerceAtLeast(4096)
        val streamBufSize = maxOf(minBuf * 2, 16 * 1024)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(safeRate)
                    .setChannelMask(channelMask)
                    .build()
            )
            .setBufferSizeInBytes(streamBufSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        val session = ActivePcmSession(track = track, gen = gen)
        activePcm = session

        val writer = Thread({
            try {
                if (session.cancelled.get() || playbackGen.get() != gen) return@Thread
                track.play()
                var offset = 0
                val chunkSize = 16 * 1024
                while (offset < pcmBytes.size && !session.cancelled.get() && playbackGen.get() == gen) {
                    val toWrite = minOf(chunkSize, pcmBytes.size - offset)
                    val written = track.write(pcmBytes, offset, toWrite)
                    if (written <= 0) break
                    offset += written
                }

                // Drain buffered tail before stop/release so short or trailing speech is never clipped
                if (!session.cancelled.get() && playbackGen.get() == gen && totalFrames > 0) {
                    val bytesPerFrame = (if (channelMask == AudioFormat.CHANNEL_OUT_MONO) 1 else 2) * 2
                    val maxTailWaitMs = ((streamBufSize / bytesPerFrame) * 1000L / safeRate) + 180L
                    val deadlineMs = System.currentTimeMillis() + maxTailWaitMs
                    var lastHead = -1
                    var stagnantChecks = 0
                    while (!session.cancelled.get() && playbackGen.get() == gen) {
                        val head = runCatching { track.playbackHeadPosition }.getOrDefault(totalFrames)
                        if (head >= totalFrames || System.currentTimeMillis() >= deadlineMs) break
                        stagnantChecks = if (head == lastHead) stagnantChecks + 1 else 0
                        lastHead = head
                        if (stagnantChecks >= 8) break
                        Thread.sleep(15L)
                    }
                    if (!session.cancelled.get() && playbackGen.get() == gen) {
                        runCatching { track.stop() }
                    }
                }
            } catch (_: Throwable) {
                // Interrupted or stopped concurrently
            } finally {
                // Single-owner lifecycle: writer thread always releases once started
                session.releaseOnce()
                if (activePcm === session) {
                    activePcm = null
                }
                if (!session.cancelled.get() && playbackGen.get() == gen) {
                    mainHandler.post { onComplete() }
                }
            }
        }, "wtm-pcm-preview").apply {
            isDaemon = true
        }
        session.writerThread = writer
        try {
            writer.start()
        } catch (_: Throwable) {
            if (activePcm === session) activePcm = null
            session.releaseOnce()
            mainHandler.post { onComplete() }
        }
    }

    fun playFile(file: File, onComplete: () -> Unit = {}) {
        stop()
        val gen = playbackGen.incrementAndGet()
        val mp = MediaPlayer()
        val session = ActiveMediaSession(player = mp, gen = gen)
        activeMedia = session
        try {
            mp.setDataSource(file.absolutePath)
            mp.setOnPreparedListener { player ->
                if (!session.released.get() && playbackGen.get() == gen && activeMedia === session) {
                    runCatching { player.start() }
                } else {
                    session.stopAndReleaseOnce()
                }
            }
            mp.setOnCompletionListener {
                if (playbackGen.get() == gen && activeMedia === session) {
                    stop()
                    onComplete()
                }
            }
            mp.setOnErrorListener { _, _, _ ->
                if (playbackGen.get() == gen && activeMedia === session) {
                    stop()
                    onComplete()
                }
                true
            }
            mp.prepareAsync()
        } catch (_: Throwable) {
            if (activeMedia === session) activeMedia = null
            session.stopAndReleaseOnce()
            mainHandler.post { onComplete() }
        }
    }

    fun stop() {
        playbackGen.incrementAndGet()
        val prevPcm = activePcm
        activePcm = null
        if (prevPcm != null) {
            prevPcm.cancelled.set(true)
            runCatching {
                val t = prevPcm.track
                if (t.state == AudioTrack.STATE_INITIALIZED) {
                    t.pause()
                    t.flush()
                    t.stop()
                }
            }
            val writer = prevPcm.writerThread
            runCatching { writer?.interrupt() }
            // Only release on caller thread if writer never started; otherwise writer finally owns release
            if (writer == null) {
                prevPcm.releaseOnce()
            }
        }
        val prevMedia = activeMedia
        activeMedia = null
        prevMedia?.stopAndReleaseOnce()
    }
}
