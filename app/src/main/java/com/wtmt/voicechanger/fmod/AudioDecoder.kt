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
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

object AudioDecoder {

    /**
     * Decodes a WAV/MP3/OGG/M4A/FLAC/AAC audio Uri into 16-bit signed interleaved PCM.
     */
    suspend fun decodeUri(context: Context, uri: Uri): Result<DecodedAudio> =
        withContext(Dispatchers.IO) {
            runCatching {
                val tempFile = File(context.cacheDir, "decode_${System.nanoTime()}.audio")
                try {
                    val ins = context.contentResolver.openInputStream(uri)
                        ?: error("无法读取所选音频文件")
                    ins.use { input ->
                        tempFile.outputStream().use { output ->
                            input.copyTo(output, 64 * 1024)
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
        if (!file.exists() || file.length() < 44) return null
        val bytes = FileInputStream(file).use { it.readBytes() }
        if (bytes.size < 44) return null
        val riff = String(bytes, 0, 4, Charsets.US_ASCII)
        val wave = String(bytes, 8, 4, Charsets.US_ASCII)
        if (riff != "RIFF" || wave != "WAVE") return null

        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        var audioFormat = 0
        var channels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var dataStart = -1
        var dataLen = 0

        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = bb.getInt(pos + 4)
            val payload = pos + 8
            if (size < 0 || payload + size > bytes.size) break
            when (id) {
                "fmt " -> if (size >= 16) {
                    audioFormat = bb.getShort(payload).toInt() and 0xFFFF
                    channels = bb.getShort(payload + 2).toInt() and 0xFFFF
                    sampleRate = bb.getInt(payload + 4)
                    bitsPerSample = bb.getShort(payload + 14).toInt() and 0xFFFF
                }
                "data" -> {
                    dataStart = payload
                    dataLen = size
                }
            }
            pos = payload + size + (size and 1)
        }

        if (audioFormat != 1 || dataStart < 0 || channels <= 0 || sampleRate <= 0) return null
        val pcm: ShortArray = when (bitsPerSample) {
            16 -> {
                val count = dataLen / 2
                ShortArray(count) { i -> bb.getShort(dataStart + i * 2) }
            }
            8 -> {
                ShortArray(dataLen) { i -> (((bytes[dataStart + i].toInt() and 0xFF) - 128) shl 8).toShort() }
            }
            24 -> {
                val count = dataLen / 3
                ShortArray(count) { i ->
                    val base = dataStart + i * 3
                    val b1 = bytes[base + 1].toInt() and 0xFF
                    val b2 = bytes[base + 2].toInt()
                    ((b2 shl 8) or b1).toShort()
                }
            }
            else -> return null
        }
        return DecodedAudio(pcm = pcm, sampleRate = sampleRate, channels = channels)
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

            val pcmBytes = ByteArrayOutputStream(128 * 1024)
            var scratch = ByteArray(16 * 1024)
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val timeoutUs = 2_000L

            while (!outputDone) {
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
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
                when {
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            if (scratch.size < bufferInfo.size) {
                                scratch = ByteArray(bufferInfo.size)
                            }
                            outBuf.get(scratch, 0, bufferInfo.size)
                            pcmBytes.write(scratch, 0, bufferInfo.size)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val newFmt = codec.outputFormat
                        if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                }
            }

            val raw = pcmBytes.toByteArray()
            val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
            val shorts = ShortArray(raw.size / 2) { bb.short }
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
        if (directMode == DirectMode.WITH_TRAILER) {
            val res = runCatching { decodeDirect(sample, rawBytes, appendTrailer = true) }.getOrNull()
            if (res != null && res.pcm.isNotEmpty()) return res
            // Probe raw packet mode without 4-byte trailer on devices whose MediaCodec handles framing internally
            releaseCodec()
            directMode = DirectMode.NO_TRAILER
        }
        if (directMode == DirectMode.NO_TRAILER) {
            val res = runCatching { decodeDirect(sample, rawBytes, appendTrailer = false) }.getOrNull()
            if (res != null && res.pcm.isNotEmpty()) return res
            releaseCodec()
            directMode = DirectMode.DISABLED
        }
        return runCatching {
            val ogg = FsbVorbisRebuilder.rebuildOggVorbis(sample, rawBytes).getOrThrow()
            AudioDecoder.decodeBytesInMemory(ogg).getOrThrow()
        }.getOrNull()
    }

    private fun decodeDirect(
        sample: Fsb5SampleInfo,
        rawFsbBytes: ByteArray,
        appendTrailer: Boolean
    ): DecodedAudio? {
        val setupCrc = FsbVorbisRebuilder.extractSetupCrc32(sample) ?: return null
        val setupPacket = FsbVorbisRebuilder.getSetupPacket(sample) ?: return null
        val packets = FsbVorbisRebuilder.parseFsbVorbisPackets(rawFsbBytes)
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
    @Volatile
    private var audioTrack: AudioTrack? = null

    @Volatile
    private var mediaPlayer: MediaPlayer? = null

    fun playPcm(audio: DecodedAudio, onComplete: () -> Unit = {}) {
        stop()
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
            onComplete()
            return
        }

        val safeRate = safeAudio.sampleRate.coerceIn(8000, 96000)
        val minBuf = AudioTrack.getMinBufferSize(safeRate, channelMask, AudioFormat.ENCODING_PCM_16BIT)
            .coerceAtLeast(4096)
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
            .setBufferSizeInBytes(maxOf(pcmBytes.size, minBuf))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        track.write(pcmBytes, 0, pcmBytes.size)
        track.setNotificationMarkerPosition(safeAudio.numFrames)
        track.setPlaybackPositionUpdateListener(
            object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(t: AudioTrack?) {
                    onComplete()
                }

                override fun onPeriodicNotification(t: AudioTrack?) = Unit
            },
            Handler(Looper.getMainLooper())
        )
        audioTrack = track
        track.play()
    }

    fun playFile(file: File, onComplete: () -> Unit = {}) {
        stop()
        val mp = MediaPlayer()
        mp.setDataSource(file.absolutePath)
        mp.setOnCompletionListener {
            stop()
            onComplete()
        }
        mp.setOnErrorListener { _, _, _ ->
            stop()
            onComplete()
            true
        }
        mp.prepare()
        mediaPlayer = mp
        mp.start()
    }

    fun stop() {
        runCatching {
            audioTrack?.let {
                if (it.playState == AudioTrack.PLAYSTATE_PLAYING) it.stop()
                it.release()
            }
        }
        audioTrack = null
        runCatching {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        mediaPlayer = null
    }
}
