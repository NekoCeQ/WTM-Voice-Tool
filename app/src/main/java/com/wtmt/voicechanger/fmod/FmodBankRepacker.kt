package com.wtmt.voicechanger.fmod

import com.wtmt.voicechanger.storage.PathSafetyGuard
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicInteger

/**
 * Per-worker reusable sample decoder session (e.g. holding a reusable MediaCodec Vorbis decoder).
 * Each worker thread creates one instance, decodes many tracks via flush(), and closes it on exit.
 */
interface SampleDecoderSession : AutoCloseable {
    fun decode(sample: Fsb5SampleInfo, rawBytes: ByteArray): DecodedAudio?
}

data class BankRepackResult(
    val outputFile: File,
    val replacedCount: Int,
    val preservedCount: Int,
    val silenceFallbackCount: Int,
    val outputMode: Fsb5Mode
)

data class BankTransplantResult(
    val outputFile: File,
    val matchedCount: Int,
    val preservedOriginalCount: Int,
    val totalMobileSlots: Int,
    val codecMode: Fsb5Mode,
    val eventOverrideCount: Int = 0,
    val appliedVolumeBoost: Boolean = false
)

/**
 * Rebuilds FSB5 container(s) inside an FMOD Studio .bank / .assets.bank file (or raw FSB5),
 * preserving RIFF/FEV metadata chunks, FSB5 name table, compatibility hash, and updating SND/SNDH/RIFF sizes.
 */
object FmodBankRepacker {

    fun repackBank(
        sourceBankFile: File,
        bankInfo: FmodBankInfo,
        targetBlockIndex: Int,
        replacements: Map<Int, DecodedAudio>,
        outputMode: Fsb5Mode,
        outputFile: File,
        volumeBoost: VolumeBoostPreset = VolumeBoostPreset.ORIGINAL,
        suppressNoise: Boolean = true,
        externalSampleDecoder: ((Fsb5SampleInfo, ByteArray) -> DecodedAudio?)? = null,
        externalSampleDecoderFactory: (() -> SampleDecoderSession)? = null,
        preserveFixedOffsets: Boolean = false,
        replacementLoader: ((Int) -> DecodedAudio?)? = null,
        isCancelled: () -> Boolean = { false },
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<BankRepackResult> = runCatching {
        val targetBlock = bankInfo.fsb5Blocks.getOrNull(targetBlockIndex)
            ?: error("目标 FSB5 数据块不存在: #$targetBlockIndex")

        if (preserveFixedOffsets) {
            require(targetBlock.mode == Fsb5Mode.FADPCM) {
                "预加载 Bank 原位等长替换仅支持 FADPCM 编码数据块（当前为 ${targetBlock.mode.label}），已拦截以免破坏偏移导致爆音"
            }
            require(outputMode == Fsb5Mode.FADPCM) {
                "预加载 Bank 必须保持 FADPCM 输出格式以维持固定偏移，不支持切换为 ${outputMode.label}"
            }
            return@runCatching repackInPlaceFixedOffset(
                sourceBankFile = sourceBankFile,
                targetBlock = targetBlock,
                replacements = replacements,
                replacementLoader = replacementLoader,
                volumeBoost = volumeBoost,
                suppressNoise = suppressNoise,
                outputFile = outputFile,
                isCancelled = isCancelled,
                onProgress = onProgress
            )
        }

        require(outputMode == Fsb5Mode.PCM16 || outputMode == Fsb5Mode.FADPCM) {
            "仅支持打包为 PCM16 或 FADPCM 格式"
        }

        val totalSamples = targetBlock.samples.size
        onProgress(0.03f, "正在准备流式音频管线...")

        outputFile.parentFile?.mkdirs()
        val workDir = outputFile.parentFile ?: sourceBankFile.parentFile ?: File(".")
        val spoolFile = File(workDir, ".tmp_spool_${System.nanoTime()}.bin")
        val fsb5TmpFile = File(workDir, ".tmp_fsb5_${System.nanoTime()}.fsb")

        val spooledArray = arrayOfNulls<SpooledSample>(totalSamples)
        val replacedCount = AtomicInteger(0)
        val preservedCount = AtomicInteger(0)
        val silenceFallbackCount = AtomicInteger(0)
        val completedCount = AtomicInteger(0)

        try {
            val spoolLock = Any()
            var spoolCursor = 0L

            BufferedOutputStream(FileOutputStream(spoolFile), 64 * 1024).use { spoolOut ->
                fun appendToSpool(bytes: ByteArray): Pair<Long, Int> = synchronized(spoolLock) {
                    require(spoolCursor + bytes.size.toLong() <= PathSafetyGuard.MAX_SINGLE_FILE_BYTES) {
                        "重打包输出音频总大小超过 1 GB 安全上限，已中止"
                    }
                    val off = spoolCursor
                    spoolOut.write(bytes)
                    spoolCursor += bytes.size.toLong()
                    off to bytes.size
                }

                fun readRawFromRaf(raf: RandomAccessFile, sampleInfo: Fsb5SampleInfo): ByteArray? {
                    if (sampleInfo.dataSize <= 0L) return null
                    require(sampleInfo.dataSize <= FmodBankParser.MAX_SINGLE_SAMPLE_BYTES) {
                        "音轨样本大小超过 64 MB 安全上限: ${sampleInfo.name} (${sampleInfo.dataSize} B)"
                    }
                    val absOff = targetBlock.dataFileOffset + sampleInfo.dataOffsetInFsbData
                    val len = sampleInfo.dataSize.toInt()
                    if (absOff < 0L || len <= 0 || absOff + len > raf.length()) return null
                    val buf = ByteArray(len)
                    raf.seek(absOff)
                    raf.readFully(buf)
                    return buf
                }

                fun encodeBoostedPcm(pcm: ShortArray, channels: Int, sampleRate: Int): ByteArray {
                    if (NativeAudioBridge.isAvailable) {
                        NativeAudioBridge.boostAndEncodePcm16(
                            pcm = pcm,
                            channels = channels,
                            preset = volumeBoost,
                            outputMode = outputMode,
                            suppressNoise = suppressNoise,
                            sampleRate = sampleRate
                        )?.let { return it }
                    }
                    val finalPcm = AudioLoudnessProcessor.processPcm16(
                        pcm = pcm,
                        preset = volumeBoost,
                        sampleRate = sampleRate,
                        channels = channels,
                        suppressNoise = suppressNoise
                    )
                    return FsbAudioCodec.encodeFromPcm16(finalPcm, channels, outputMode)
                }

                fun processOne(idx: Int, raf: RandomAccessFile, getFallbackSession: () -> SampleDecoderSession?) {
                    if (isCancelled()) throw CancellationException("操作已终止")
                    val sampleInfo = targetBlock.samples[idx]
                    val customAudio = replacements[sampleInfo.index]
                        ?: replacementLoader?.invoke(sampleInfo.index)

                    val spooled: SpooledSample = if (customAudio != null) {
                        val converted = AudioDecoder.convertFormat(
                            audio = customAudio,
                            targetSampleRate = sampleInfo.sampleRate,
                            targetChannels = sampleInfo.channels
                        )
                        val encoded = encodeBoostedPcm(converted.pcm, converted.channels, converted.sampleRate)
                        val (off, len) = appendToSpool(encoded)
                        replacedCount.incrementAndGet()
                        SpooledSample(
                            name = sampleInfo.name,
                            sampleRate = converted.sampleRate,
                            channels = converted.channels,
                            numFrames = alignFramesForMode(converted.numFrames.toLong(), outputMode),
                            loopStart = sampleInfo.loopStart,
                            loopEnd = sampleInfo.loopEnd,
                            spoolOffset = off,
                            encodedLength = len,
                            rawExtraChunks = buildCrossCodecExtraChunks(
                                mobSample = sampleInfo,
                                sampleRate = converted.sampleRate,
                                channels = converted.channels,
                                numFrames = alignFramesForMode(converted.numFrames.toLong(), outputMode),
                                loopStart = sampleInfo.loopStart,
                                loopEnd = sampleInfo.loopEnd
                            )
                        )
                    } else {
                        val raw = readRawFromRaf(raf, sampleInfo)
                        if (!volumeBoost.isActive && targetBlock.mode == outputMode && raw != null) {
                            val (off, len) = appendToSpool(raw)
                            preservedCount.incrementAndGet()
                            SpooledSample(
                                name = sampleInfo.name,
                                sampleRate = sampleInfo.sampleRate,
                                channels = sampleInfo.channels,
                                numFrames = sampleInfo.numSamples,
                                loopStart = sampleInfo.loopStart,
                                loopEnd = sampleInfo.loopEnd,
                                spoolOffset = off,
                                encodedLength = len,
                                rawExtraChunks = sampleInfo.rawExtraChunks
                            )
                        } else if (targetBlock.mode.canDecodeToPcm && raw != null) {
                            val pcm = FsbAudioCodec.decodeToPcm16(
                                rawBytes = raw,
                                mode = targetBlock.mode,
                                channels = sampleInfo.channels,
                                numFrames = sampleInfo.numSamples.toInt()
                            ).getOrThrow()
                            val encoded = encodeBoostedPcm(pcm, sampleInfo.channels, sampleInfo.sampleRate)
                            val (off, len) = appendToSpool(encoded)
                            preservedCount.incrementAndGet()
                            val rawFrames = (pcm.size / sampleInfo.channels.coerceAtLeast(1)).toLong()
                            val alignedFrames = alignFramesForMode(rawFrames, outputMode)
                            SpooledSample(
                                name = sampleInfo.name,
                                sampleRate = sampleInfo.sampleRate,
                                channels = sampleInfo.channels,
                                numFrames = alignedFrames,
                                loopStart = sampleInfo.loopStart,
                                loopEnd = sampleInfo.loopEnd,
                                spoolOffset = off,
                                encodedLength = len,
                                rawExtraChunks = buildCrossCodecExtraChunks(
                                    mobSample = sampleInfo,
                                    sampleRate = sampleInfo.sampleRate,
                                    channels = sampleInfo.channels,
                                    numFrames = alignedFrames,
                                    loopStart = sampleInfo.loopStart,
                                    loopEnd = sampleInfo.loopEnd
                                )
                            )
                        } else {
                            // Fast fused C/JNI path for FSB5 Vorbis (stb_vorbis -> limiter -> FADPCM/PCM16)
                            val nativeVorbisRes = if (
                                raw != null &&
                                targetBlock.mode == Fsb5Mode.VORBIS &&
                                NativeAudioBridge.isAvailable &&
                                FsbVorbisRebuilder.hasCodebookFor(sampleInfo)
                            ) {
                                FsbVorbisRebuilder.rebuildOggVorbis(sampleInfo, raw).getOrNull()?.let { oggBytes ->
                                    NativeAudioBridge.transcodeOggVorbisBoosted(
                                        oggBytes = oggBytes,
                                        targetSampleRate = sampleInfo.sampleRate,
                                        targetChannels = sampleInfo.channels,
                                        preset = volumeBoost,
                                        outputMode = outputMode,
                                        suppressNoise = suppressNoise
                                    )
                                }
                            } else {
                                null
                            }

                            if (nativeVorbisRes != null) {
                                val (off, len) = appendToSpool(nativeVorbisRes.encodedBytes)
                                preservedCount.incrementAndGet()
                                val alignedFrames = alignFramesForMode(nativeVorbisRes.numFrames.toLong(), outputMode)
                                SpooledSample(
                                    name = sampleInfo.name,
                                    sampleRate = nativeVorbisRes.sampleRate,
                                    channels = nativeVorbisRes.channels,
                                    numFrames = alignedFrames,
                                    loopStart = sampleInfo.loopStart,
                                    loopEnd = sampleInfo.loopEnd,
                                    spoolOffset = off,
                                    encodedLength = len,
                                    rawExtraChunks = buildCrossCodecExtraChunks(
                                        mobSample = sampleInfo,
                                        sampleRate = nativeVorbisRes.sampleRate,
                                        channels = nativeVorbisRes.channels,
                                        numFrames = alignedFrames,
                                        loopStart = sampleInfo.loopStart,
                                        loopEnd = sampleInfo.loopEnd
                                    )
                                )
                            } else {
                                val decodedViaExternal = if (raw != null) {
                                    val session = getFallbackSession()
                                    when {
                                        session != null -> runCatching { session.decode(sampleInfo, raw) }.getOrNull()
                                        externalSampleDecoder != null -> runCatching { externalSampleDecoder(sampleInfo, raw) }.getOrNull()
                                        else -> null
                                    }
                                } else null

                                if (decodedViaExternal != null && decodedViaExternal.pcm.isNotEmpty()) {
                                    val converted = AudioDecoder.convertFormat(
                                        audio = decodedViaExternal,
                                        targetSampleRate = sampleInfo.sampleRate,
                                        targetChannels = sampleInfo.channels
                                    )
                                    val encoded = encodeBoostedPcm(converted.pcm, converted.channels, converted.sampleRate)
                                    val (off, len) = appendToSpool(encoded)
                                    preservedCount.incrementAndGet()
                                    val alignedFrames = alignFramesForMode(converted.numFrames.toLong(), outputMode)
                                    SpooledSample(
                                        name = sampleInfo.name,
                                        sampleRate = converted.sampleRate,
                                        channels = converted.channels,
                                        numFrames = alignedFrames,
                                        loopStart = sampleInfo.loopStart,
                                        loopEnd = sampleInfo.loopEnd,
                                        spoolOffset = off,
                                        encodedLength = len,
                                        rawExtraChunks = buildCrossCodecExtraChunks(
                                            mobSample = sampleInfo,
                                            sampleRate = converted.sampleRate,
                                            channels = converted.channels,
                                            numFrames = alignedFrames,
                                            loopStart = sampleInfo.loopStart,
                                            loopEnd = sampleInfo.loopEnd
                                        )
                                    )
                                } else {
                                    val ch = sampleInfo.channels.coerceAtLeast(1)
                                    val silenceFrames = 256
                                    val silentPcm = ShortArray(silenceFrames * ch)
                                    val encoded = FsbAudioCodec.encodeFromPcm16(silentPcm, ch, outputMode)
                                    val (off, len) = appendToSpool(encoded)
                                    silenceFallbackCount.incrementAndGet()
                                    SpooledSample(
                                        name = sampleInfo.name,
                                        sampleRate = sampleInfo.sampleRate,
                                        channels = ch,
                                        numFrames = silenceFrames.toLong(),
                                        loopStart = null,
                                        loopEnd = null,
                                        spoolOffset = off,
                                        encodedLength = len
                                    )
                                }
                            }
                        }
                    }

                    spooledArray[idx] = spooled

                    val done = completedCount.incrementAndGet()
                    val progressStep = maxOf(8, totalSamples / 100)
                    if (done % progressStep == 0 || done == totalSamples) {
                        val progress = 0.05f + 0.72f * (done.toFloat() / maxOf(1, totalSamples))
                        val engineTag = if (NativeAudioBridge.isAvailable) "原生加速处理" else "多核流式处理"
                        onProgress(progress, "$engineTag $done/$totalSamples: ${sampleInfo.name}")
                    }
                }

                val shouldParallelize = totalSamples >= 8 &&
                    (volumeBoost.isActive || externalSampleDecoderFactory != null || targetBlock.mode != outputMode)

                if (shouldParallelize) {
                    val maxWorkers = if (NativeAudioBridge.isAvailable) 6 else 4
                    val workerCount = minOf(
                        maxWorkers,
                        Runtime.getRuntime().availableProcessors().coerceAtLeast(2),
                        totalSamples
                    )
                    val parallelError = FmodParallelExecutor.runInterleaved(
                        totalItems = totalSamples,
                        workerCount = workerCount,
                        isCancelled = isCancelled,
                        cancelMessage = "操作已终止",
                        recordCancellation = false
                    ) { nextIndex ->
                        var lazySession: SampleDecoderSession? = null
                        var sessionInitAttempted = false
                        val getFallback: () -> SampleDecoderSession? = {
                            if (!sessionInitAttempted) {
                                sessionInitAttempted = true
                                lazySession = externalSampleDecoderFactory?.invoke()
                            }
                            lazySession
                        }
                        val raf = RandomAccessFile(sourceBankFile, "r")
                        try {
                            while (true) {
                                val idx = nextIndex()
                                if (idx < 0) break
                                processOne(idx, raf, getFallback)
                            }
                        } finally {
                            runCatching { raf.close() }
                            runCatching { lazySession?.close() }
                        }
                    }
                    if (isCancelled()) throw CancellationException("操作已终止")
                    parallelError?.let { throw it }
                } else {
                    var lazySession: SampleDecoderSession? = null
                    var sessionInitAttempted = false
                    val getFallback: () -> SampleDecoderSession? = {
                        if (!sessionInitAttempted) {
                            sessionInitAttempted = true
                            lazySession = externalSampleDecoderFactory?.invoke()
                        }
                        lazySession
                    }
                    val raf = RandomAccessFile(sourceBankFile, "r")
                    try {
                        for (i in 0 until totalSamples) {
                            if (isCancelled()) throw CancellationException("操作已终止")
                            processOne(i, raf, getFallback)
                        }
                    } finally {
                        runCatching { raf.close() }
                        runCatching { lazySession?.close() }
                    }
                }
                spoolOut.flush()
            }

            if (isCancelled()) throw CancellationException("操作已终止")

            val spooledSamples = ArrayList<SpooledSample>(totalSamples)
            for (i in 0 until totalSamples) {
                spooledSamples.add(spooledArray[i] ?: error("音轨 #$i 处理缺失"))
            }

            onProgress(0.80f, "正在流式封装 FSB5 容器...")
            val fsb5Target = if (!bankInfo.isRiffFev) outputFile else fsb5TmpFile
            Fsb5ContainerWriter.writeFsb5ToFile(
                samples = spooledSamples,
                spoolFile = spoolFile,
                mode = outputMode,
                version = targetBlock.version,
                originalHash = targetBlock.hashBytes,
                headerTailBytes = targetBlock.headerTailBytes.takeIf { it.isNotEmpty() },
                includeNames = targetBlock.nameTableSize > 0,
                outputFile = fsb5Target
            )

            // Spool file no longer needed once FSB5 is assembled
            spoolFile.delete()

            if (bankInfo.isRiffFev) {
                onProgress(0.90f, "正在流式写入目标 Bank 文件...")
                Fsb5ContainerWriter.rebuildRiffBankFromFile(
                    sourceFile = sourceBankFile,
                    bankInfo = bankInfo,
                    replacedBlockIndex = targetBlockIndex,
                    rebuiltFsb5File = fsb5TmpFile,
                    outputFile = outputFile
                )
            }
        } finally {
            runCatching { spoolFile.delete() }
            runCatching { fsb5TmpFile.delete() }
        }

        onProgress(1.0f, "打包完成")
        BankRepackResult(
            outputFile = outputFile,
            replacedCount = replacedCount.get(),
            preservedCount = preservedCount.get(),
            silenceFallbackCount = silenceFallbackCount.get(),
            outputMode = outputMode
        )
    }

    /**
     * Re-encodes every audio FSB5 block inside [sourceBankFile] with [volumeBoost] applied,
     * preserving non-audio RIFF/FEV chunks and SNDH indices. Returns total boosted audio tracks.
     */
    fun repackAllAudioBlocks(
        sourceBankFile: File,
        outputMode: Fsb5Mode,
        outputFile: File,
        volumeBoost: VolumeBoostPreset,
        suppressNoise: Boolean = true,
        externalSampleDecoder: ((Fsb5SampleInfo, ByteArray) -> DecodedAudio?)? = null,
        externalSampleDecoderFactory: (() -> SampleDecoderSession)? = null,
        preserveFixedOffsets: Boolean = false,
        isCancelled: () -> Boolean = { false },
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<Int> = runCatching {
        val initialInfo = FmodBankParser.parse(sourceBankFile).getOrThrow()
        val blockIndices = initialInfo.fsb5Blocks.indices.filter { idx ->
            val blk = initialInfo.fsb5Blocks[idx]
            blk.samples.isNotEmpty() && (!preserveFixedOffsets || blk.mode == Fsb5Mode.FADPCM)
        }
        if (blockIndices.isEmpty()) {
            outputFile.parentFile?.mkdirs()
            sourceBankFile.copyTo(outputFile, overwrite = true)
            return@runCatching 0
        }

        val res = repackMultipleBlocks(
            sourceBankFile = sourceBankFile,
            bankInfo = initialInfo,
            targetBlockIndices = blockIndices,
            replacementsByBlock = emptyMap(),
            outputMode = outputMode,
            outputFile = outputFile,
            volumeBoost = volumeBoost,
            suppressNoise = suppressNoise,
            externalSampleDecoder = externalSampleDecoder,
            externalSampleDecoderFactory = externalSampleDecoderFactory,
            preserveFixedOffsets = preserveFixedOffsets,
            isCancelled = isCancelled,
            onProgress = onProgress
        ).getOrThrow()
        res.preservedCount
    }

    /**
     * Chained multi-block repack helper used by both whole-bank volume boost and Studio multi-block
     * editing. Each target FSB5 block is repacked sequentially into a temporary file, writing the
     * final block directly to [outputFile].
     *
     * When [preserveFixedOffsets] is true, non-FADPCM blocks with NO replacements are skipped so
     * preloaded Vorbis BGM blocks remain untouched, while non-FADPCM blocks WITH replacements are
     * passed through to [repackBank] so they fail loudly instead of silently dropping user edits.
     */
    fun repackMultipleBlocks(
        sourceBankFile: File,
        bankInfo: FmodBankInfo,
        targetBlockIndices: List<Int>,
        replacementsByBlock: Map<Int, Map<Int, DecodedAudio>> = emptyMap(),
        replacementLoaderByBlock: ((Int, Int) -> DecodedAudio?)? = null,
        hasReplacementsInBlock: (Int) -> Boolean = { blkIdx -> !replacementsByBlock[blkIdx].isNullOrEmpty() },
        outputMode: Fsb5Mode,
        outputFile: File,
        volumeBoost: VolumeBoostPreset = VolumeBoostPreset.ORIGINAL,
        suppressNoise: Boolean = true,
        externalSampleDecoder: ((Fsb5SampleInfo, ByteArray) -> DecodedAudio?)? = null,
        externalSampleDecoderFactory: (() -> SampleDecoderSession)? = null,
        preserveFixedOffsets: Boolean = false,
        isCancelled: () -> Boolean = { false },
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<BankRepackResult> = runCatching {
        val orderedBlocks = targetBlockIndices
            .distinct()
            .sorted()
            .filter { blkIdx ->
                val blk = bankInfo.fsb5Blocks.getOrNull(blkIdx)
                    ?: error("目标 FSB5 数据块不存在: #$blkIdx")
                val hasEdits = hasReplacementsInBlock(blkIdx)
                !preserveFixedOffsets || blk.mode == Fsb5Mode.FADPCM || hasEdits
            }
        if (orderedBlocks.isEmpty()) {
            outputFile.parentFile?.mkdirs()
            sourceBankFile.copyTo(outputFile, overwrite = true)
            val totalPreserved = bankInfo.fsb5Blocks.sumOf { it.samples.size }
            return@runCatching BankRepackResult(
                outputFile = outputFile,
                replacedCount = 0,
                preservedCount = totalPreserved,
                silenceFallbackCount = 0,
                outputMode = outputMode
            )
        }

        var currentInput = sourceBankFile
        var currentInfo = bankInfo
        var totalReplaced = 0
        var totalPreserved = 0
        var totalSilenceFallback = 0
        val tempFiles = mutableListOf<File>()

        try {
            orderedBlocks.forEachIndexed { pos, blkIdx ->
                if (isCancelled()) throw CancellationException("操作已终止")
                val isLast = pos == orderedBlocks.lastIndex
                val stepOut = if (isLast) {
                    outputFile
                } else {
                    File(outputFile.parentFile, ".tmp_blk_${pos}_${System.nanoTime()}.bank").also {
                        tempFiles.add(it)
                    }
                }
                val baseP = pos.toFloat() / orderedBlocks.size
                val span = 1f / orderedBlocks.size
                val blockLoader: ((Int) -> DecodedAudio?)? = replacementLoaderByBlock?.let { loader ->
                    { slotIdx -> loader(blkIdx, slotIdx) }
                }

                val res = repackBank(
                    sourceBankFile = currentInput,
                    bankInfo = currentInfo,
                    targetBlockIndex = blkIdx,
                    replacements = replacementsByBlock[blkIdx].orEmpty(),
                    outputMode = outputMode,
                    outputFile = stepOut,
                    volumeBoost = volumeBoost,
                    suppressNoise = suppressNoise,
                    externalSampleDecoder = externalSampleDecoder,
                    externalSampleDecoderFactory = externalSampleDecoderFactory,
                    preserveFixedOffsets = preserveFixedOffsets,
                    replacementLoader = blockLoader,
                    isCancelled = isCancelled,
                    onProgress = { subP, subMsg ->
                        onProgress(baseP + span * subP, subMsg)
                    }
                ).getOrThrow()

                totalReplaced += res.replacedCount
                totalPreserved += res.preservedCount
                totalSilenceFallback += res.silenceFallbackCount
                if (!isLast) {
                    currentInput = stepOut
                    currentInfo = FmodBankParser.parse(currentInput).getOrThrow()
                }
            }
        } finally {
            tempFiles.forEach { runCatching { it.delete() } }
        }
        BankRepackResult(
            outputFile = outputFile,
            replacedCount = totalReplaced,
            preservedCount = totalPreserved,
            silenceFallbackCount = totalSilenceFallback,
            outputMode = outputMode
        )
    }

    private data class PoolSampleEntry(
        val sourceIndex: Int,
        val block: Fsb5ContainerInfo,
        val sample: Fsb5SampleInfo
    )

    /**
     * Losslessly transplants matching audio slots (by sample name) from a PC War Thunder .assets.bank
     * into an original War Thunder Mobile .assets.bank template, preserving Mobile's exact RIFF/FEV,
     * LIST/PROJ (BNKI GUID + STBL Sound Table), FSB5 slot count/order, and patching nested SNDH.
     *
     * Supports zero-reencode binary splicing for Vorbis (mode 15), FADPCM (mode 16), PCM, etc.
     */
    fun transplantMatchingSamples(
        mobileTemplateFile: File,
        pcSourceFile: File,
        outputFile: File,
        eventOverrides: ResolvedEventOverrides? = null,
        externalSampleDecoderFactory: (() -> SampleDecoderSession)? = null,
        preserveFixedOffsets: Boolean = false,
        volumeBoost: VolumeBoostPreset = VolumeBoostPreset.ORIGINAL,
        suppressNoise: Boolean = true,
        isCancelled: () -> Boolean = { false },
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<BankTransplantResult> = transplantMatchingSamplesFromPool(
        mobileTemplateFile = mobileTemplateFile,
        pcSourceFiles = listOf(pcSourceFile),
        outputFile = outputFile,
        eventOverrides = eventOverrides,
        externalSampleDecoderFactory = externalSampleDecoderFactory,
        preserveFixedOffsets = preserveFixedOffsets,
        volumeBoost = volumeBoost,
        suppressNoise = suppressNoise,
        isCancelled = isCancelled,
        onProgress = onProgress
    )

    /**
     * Multi-source pool variant of [transplantMatchingSamples]: merges named samples from multiple
     * PC split-SFX `.assets.bank` files (e.g. `tanks_weapons`, `tanks_effects`, `aircraft_guns`)
     * into a unified lowercase name index, then transplants all matching slots into a single
     * mobile target bank (`mobile_tanks.assets.bank`, `mobile_base.assets.bank`, or `mobile.assets.bank`).
     */
    fun transplantMatchingSamplesFromPool(
        mobileTemplateFile: File,
        pcSourceFiles: List<File>,
        outputFile: File,
        eventOverrides: ResolvedEventOverrides? = null,
        externalSampleDecoderFactory: (() -> SampleDecoderSession)? = null,
        preserveFixedOffsets: Boolean = false,
        volumeBoost: VolumeBoostPreset = VolumeBoostPreset.ORIGINAL,
        suppressNoise: Boolean = true,
        isCancelled: () -> Boolean = { false },
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<BankTransplantResult> = runCatching {
        onProgress(0.05f, "正在解析手游模板与源 Bank 结构...")
        val mobileInfo = FmodBankParser.parse(mobileTemplateFile).getOrThrow()
        val mobileBlock = mobileInfo.fsb5Blocks.firstOrNull()
            ?: error("手游模板 Bank 中未找到 FSB5 音频容器: ${mobileTemplateFile.name}")

        val parsedSources = ArrayList<Pair<File, FmodBankInfo>>(pcSourceFiles.size)
        for (srcFile in pcSourceFiles) {
            if (isCancelled()) throw CancellationException("用户已终止移植任务")
            val info = if (pcSourceFiles.size == 1) {
                FmodBankParser.parse(srcFile).getOrThrow()
            } else {
                FmodBankParser.parse(srcFile).getOrNull() ?: continue
            }
            if (info.fsb5Blocks.isNotEmpty()) {
                parsedSources.add(srcFile to info)
            }
        }
        require(parsedSources.isNotEmpty() || eventOverrides != null) {
            val label = pcSourceFiles.firstOrNull()?.name ?: "源样本池"
            "源 Bank 中未找到 FSB5 音频容器: $label"
        }

        // Index all named PC/source samples across the pool by lowercase sample name (first occurrence wins)
        val pcSampleMap = LinkedHashMap<String, PoolSampleEntry>()
        for ((srcIdx, pair) in parsedSources.withIndex()) {
            val pcInfo = pair.second
            for (block in pcInfo.fsb5Blocks) {
                if (block.hasStrippedNameTable) continue
                for (s in block.samples) {
                    val key = s.name.trim().lowercase()
                    if (key.isNotEmpty() && key !in pcSampleMap) {
                        pcSampleMap[key] = PoolSampleEntry(srcIdx, block, s)
                    }
                }
            }
        }

        if (preserveFixedOffsets) {
            val fixedOffsetBlocks = mobileInfo.fsb5Blocks.filter {
                it.mode == Fsb5Mode.FADPCM && it.samples.isNotEmpty()
            }
            if (fixedOffsetBlocks.isNotEmpty()) {
                return@runCatching transplantInPlaceFixedOffsetFromPool(
                    mobileTemplateFile = mobileTemplateFile,
                    mobileBlocks = fixedOffsetBlocks,
                    parsedSources = parsedSources,
                    pcSampleMap = pcSampleMap,
                    outputFile = outputFile,
                    eventOverrides = eventOverrides,
                    externalSampleDecoderFactory = externalSampleDecoderFactory,
                    volumeBoost = volumeBoost,
                    suppressNoise = suppressNoise,
                    isCancelled = isCancelled,
                    onProgress = onProgress
                )
            }
        }

        // Preserve only extra chunk types known to be compatible with the mobile FMOD runtime
        // (strips FMOD 2.02+ chunk 13 PeakVolume if absent from the mobile template)
        val allowedExtraChunkTypes = HashSet<Int>(
            listOf(1, 2, 3, 4, 6, 7, 9, 10, 11)
        ).apply {
            mobileBlock.samples.forEach { s ->
                s.rawExtraChunks.forEach { add(it.type) }
            }
        }
        fun sanitizeExtraChunks(chunks: List<Fsb5ExtraChunk>): List<Fsb5ExtraChunk> =
            chunks.filter { it.type in allowedExtraChunkTypes }

        val overrideBlock = eventOverrides?.assetsBankInfo?.fsb5Blocks?.firstOrNull()
        val overrideFile = eventOverrides?.assetsBankFile?.takeIf { it.isFile }

        // Precompute deterministic event-override slot choices before potential parallel execution
        val totalSlots = mobileBlock.samples.size
        val chosenOverrideBySlot = arrayOfNulls<Fsb5SampleInfo>(totalSlots)
        if (eventOverrides != null && overrideBlock != null && overrideFile != null) {
            val eventCycleCounter = HashMap<List<Int>, Int>()
            mobileBlock.samples.forEachIndexed { idx, mobSample ->
                val candidateIndices = eventOverrides.findSampleIndicesForMobileSlot(mobSample.name)
                if (!candidateIndices.isNullOrEmpty()) {
                    val turn = eventCycleCounter[candidateIndices] ?: 0
                    eventCycleCounter[candidateIndices] = turn + 1
                    val chosenIdx = candidateIndices[turn % candidateIndices.size]
                    val ovSample = overrideBlock.samples.getOrNull(chosenIdx)
                    if (ovSample != null && ovSample.dataSize > 0L) {
                        chosenOverrideBySlot[idx] = ovSample
                    }
                }
            }
        }

        val needsVorbisCrossCodec = (mobileBlock.mode == Fsb5Mode.FADPCM || mobileBlock.mode == Fsb5Mode.PCM16) &&
            (parsedSources.any { (_, info) -> info.fsb5Blocks.any { it.mode == Fsb5Mode.VORBIS } } ||
                overrideBlock?.mode == Fsb5Mode.VORBIS)

        outputFile.parentFile?.mkdirs()
        val workDir = outputFile.parentFile ?: File(System.getProperty("java.io.tmpdir") ?: ".")
        val spoolFile = File(workDir, "transplant_spool_${System.nanoTime()}.bin")
        val rebuiltFsb5File = File(workDir, "transplant_fsb5_${System.nanoTime()}.fsb")

        val spooledArray = arrayOfNulls<SpooledSample>(totalSlots)
        val matchedCount = AtomicInteger(0)
        val eventOverrideCount = AtomicInteger(0)
        val preservedCount = AtomicInteger(0)
        val completedCount = AtomicInteger(0)
        val spoolLock = Any()
        var spoolCursor = 0L

        try {
            BufferedOutputStream(FileOutputStream(spoolFile), 256 * 1024).use { spoolOut ->
                fun appendToSpool(bytes: ByteArray): Pair<Long, Int> = synchronized(spoolLock) {
                    require(spoolCursor + bytes.size.toLong() <= PathSafetyGuard.MAX_SINGLE_FILE_BYTES) {
                        "重打包输出音频总大小超过 1 GB 安全上限，已中止"
                    }
                    val off = spoolCursor
                    spoolOut.write(bytes)
                    spoolCursor += bytes.size.toLong()
                    off to bytes.size
                }

                fun readSlice(raf: RandomAccessFile, container: Fsb5ContainerInfo, sample: Fsb5SampleInfo): ByteArray {
                    if (sample.dataSize <= 0L) return ByteArray(0)
                    require(sample.dataSize <= FmodBankParser.MAX_SINGLE_SAMPLE_BYTES) {
                        "音轨样本大小超过 64 MB 安全上限: ${sample.name} (${sample.dataSize} B)"
                    }
                    val absOffset = container.dataFileOffset + sample.dataOffsetInFsbData
                    require(absOffset >= 0L && absOffset + sample.dataSize <= raf.length()) {
                        "音轨偏移越界: ${sample.name} (offset=$absOffset, size=${sample.dataSize})"
                    }
                    val bytes = ByteArray(sample.dataSize.toInt())
                    raf.seek(absOffset)
                    raf.readFully(bytes)
                    return bytes
                }

                fun encodeTargetPcm(pcm: ShortArray, channels: Int, sampleRate: Int): ByteArray {
                    if (NativeAudioBridge.isAvailable) {
                        NativeAudioBridge.boostAndEncodePcm16(
                            pcm = pcm,
                            channels = channels,
                            preset = volumeBoost,
                            outputMode = mobileBlock.mode,
                            suppressNoise = suppressNoise,
                            sampleRate = sampleRate
                        )?.let { return it }
                    }
                    val processed = if (volumeBoost.isActive) {
                        AudioLoudnessProcessor.processPcm16(
                            pcm = pcm,
                            preset = volumeBoost,
                            sampleRate = sampleRate,
                            channels = channels,
                            suppressNoise = suppressNoise
                        )
                    } else {
                        pcm
                    }
                    return FsbAudioCodec.encodeFromPcm16(processed, channels, mobileBlock.mode)
                }

                fun tryTransplantSample(
                    mobSample: Fsb5SampleInfo,
                    srcRaf: RandomAccessFile,
                    srcBlock: Fsb5ContainerInfo,
                    srcSample: Fsb5SampleInfo,
                    getDecoder: () -> SampleDecoderSession?
                ): SpooledSample? {
                    if (srcSample.dataSize <= 0L) return null
                    // Case 1: Identical codec (lossless raw copy when no boost or non-PCM-decodable target)
                    val shouldBoostSameCodec = volumeBoost.isActive &&
                        srcBlock.mode.canDecodeToPcm &&
                        (mobileBlock.mode == Fsb5Mode.PCM16 || mobileBlock.mode == Fsb5Mode.FADPCM)
                    if (srcBlock.mode == mobileBlock.mode && !shouldBoostSameCodec) {
                        val rawAudio = readSlice(srcRaf, srcBlock, srcSample)
                        val (off, len) = appendToSpool(rawAudio)
                        return SpooledSample(
                            name = mobSample.name,
                            sampleRate = srcSample.sampleRate,
                            channels = srcSample.channels,
                            numFrames = srcSample.numSamples,
                            loopStart = srcSample.loopStart,
                            loopEnd = srcSample.loopEnd,
                            spoolOffset = off,
                            encodedLength = len,
                            rawExtraChunks = sanitizeExtraChunks(srcSample.rawExtraChunks)
                        )
                    }
                    // Case 2: PCM/ADPCM -> PCM16/FADPCM (single-pass boost when volumeBoost is active)
                    if (srcBlock.mode.canDecodeToPcm &&
                        (mobileBlock.mode == Fsb5Mode.PCM16 || mobileBlock.mode == Fsb5Mode.FADPCM)
                    ) {
                        val rawAudio = readSlice(srcRaf, srcBlock, srcSample)
                        val pcm = FsbAudioCodec.decodeToPcm16(
                            rawBytes = rawAudio,
                            mode = srcBlock.mode,
                            channels = srcSample.channels,
                            numFrames = srcSample.numSamples.toInt()
                        ).getOrNull() ?: return null
                        val converted = AudioDecoder.convertFormat(
                            audio = DecodedAudio(pcm, srcSample.sampleRate, srcSample.channels),
                            targetSampleRate = mobSample.sampleRate,
                            targetChannels = mobSample.channels
                        )
                        val reencoded = encodeTargetPcm(converted.pcm, converted.channels, converted.sampleRate)
                        val (off, len) = appendToSpool(reencoded)
                        val alignedFrames = alignFramesForMode(converted.numFrames.toLong(), mobileBlock.mode)
                        val loopS = if (srcSample.sampleRate == converted.sampleRate) srcSample.loopStart else null
                        val loopE = if (srcSample.sampleRate == converted.sampleRate) srcSample.loopEnd else null
                        return SpooledSample(
                            name = mobSample.name,
                            sampleRate = converted.sampleRate,
                            channels = converted.channels,
                            numFrames = alignedFrames,
                            loopStart = loopS,
                            loopEnd = loopE,
                            spoolOffset = off,
                            encodedLength = len,
                            rawExtraChunks = buildCrossCodecExtraChunks(
                                mobSample = mobSample,
                                sampleRate = converted.sampleRate,
                                channels = converted.channels,
                                numFrames = alignedFrames,
                                loopStart = loopS,
                                loopEnd = loopE
                            )
                        )
                    }
                    // Case 3: Vorbis -> FADPCM / PCM16 (single-pass fused decode + boost + encode)
                    if (srcBlock.mode == Fsb5Mode.VORBIS &&
                        (mobileBlock.mode == Fsb5Mode.FADPCM || mobileBlock.mode == Fsb5Mode.PCM16)
                    ) {
                        val rawAudio = readSlice(srcRaf, srcBlock, srcSample)
                        val targetSr = mobSample.sampleRate
                        val targetCh = mobSample.channels
                        val nativeRes = if (NativeAudioBridge.isAvailable && FsbVorbisRebuilder.hasCodebookFor(srcSample)) {
                            FsbVorbisRebuilder.rebuildOggVorbis(srcSample, rawAudio).getOrNull()?.let { oggBytes ->
                                NativeAudioBridge.transcodeOggVorbisBoosted(
                                    oggBytes = oggBytes,
                                    targetSampleRate = targetSr,
                                    targetChannels = targetCh,
                                    preset = volumeBoost,
                                    outputMode = mobileBlock.mode,
                                    suppressNoise = suppressNoise
                                )
                            }
                        } else null

                        if (nativeRes != null) {
                            val (off, len) = appendToSpool(nativeRes.encodedBytes)
                            val alignedFrames = alignFramesForMode(nativeRes.numFrames.toLong(), mobileBlock.mode)
                            val loopS = if (srcSample.sampleRate == nativeRes.sampleRate) srcSample.loopStart else null
                            val loopE = if (srcSample.sampleRate == nativeRes.sampleRate) srcSample.loopEnd else null
                            return SpooledSample(
                                name = mobSample.name,
                                sampleRate = nativeRes.sampleRate,
                                channels = nativeRes.channels,
                                numFrames = alignedFrames,
                                loopStart = loopS,
                                loopEnd = loopE,
                                spoolOffset = off,
                                encodedLength = len,
                                rawExtraChunks = buildCrossCodecExtraChunks(
                                    mobSample = mobSample,
                                    sampleRate = nativeRes.sampleRate,
                                    channels = nativeRes.channels,
                                    numFrames = alignedFrames,
                                    loopStart = loopS,
                                    loopEnd = loopE
                                )
                            )
                        }

                        val decoded = getDecoder()?.let { sess ->
                            runCatching { sess.decode(srcSample, rawAudio) }.getOrNull()
                        }
                        if (decoded != null && decoded.pcm.isNotEmpty()) {
                            val converted = AudioDecoder.convertFormat(
                                audio = decoded,
                                targetSampleRate = targetSr,
                                targetChannels = targetCh
                            )
                            val reencoded = encodeTargetPcm(
                                converted.pcm,
                                converted.channels,
                                converted.sampleRate
                            )
                            val (off, len) = appendToSpool(reencoded)
                            val alignedFrames = alignFramesForMode(converted.numFrames.toLong(), mobileBlock.mode)
                            val loopS = if (srcSample.sampleRate == converted.sampleRate) srcSample.loopStart else null
                            val loopE = if (srcSample.sampleRate == converted.sampleRate) srcSample.loopEnd else null
                            return SpooledSample(
                                name = mobSample.name,
                                sampleRate = converted.sampleRate,
                                channels = converted.channels,
                                numFrames = alignedFrames,
                                loopStart = loopS,
                                loopEnd = loopE,
                                spoolOffset = off,
                                encodedLength = len,
                                rawExtraChunks = buildCrossCodecExtraChunks(
                                    mobSample = mobSample,
                                    sampleRate = converted.sampleRate,
                                    channels = converted.channels,
                                    numFrames = alignedFrames,
                                    loopStart = loopS,
                                    loopEnd = loopE
                                )
                            )
                        }
                    }
                    return null
                }

                fun processSlot(
                    idx: Int,
                    mobRaf: RandomAccessFile,
                    getSourceRaf: (Int) -> RandomAccessFile,
                    ovRaf: RandomAccessFile?,
                    getDecoder: () -> SampleDecoderSession?
                ) {
                    if (isCancelled()) throw CancellationException("用户已终止移植任务")
                    val mobSample = mobileBlock.samples[idx]

                    var spooled: SpooledSample? = null
                    val ovSample = chosenOverrideBySlot[idx]
                    if (ovSample != null && overrideBlock != null && ovRaf != null) {
                        spooled = tryTransplantSample(mobSample, ovRaf, overrideBlock, ovSample, getDecoder)
                        if (spooled != null) {
                            matchedCount.incrementAndGet()
                            eventOverrideCount.incrementAndGet()
                        }
                    }

                    if (spooled == null) {
                        val pcMatch = pcSampleMap[mobSample.name.trim().lowercase()]
                        if (pcMatch != null) {
                            val srcRaf = getSourceRaf(pcMatch.sourceIndex)
                            spooled = tryTransplantSample(mobSample, srcRaf, pcMatch.block, pcMatch.sample, getDecoder)
                            if (spooled != null) {
                                matchedCount.incrementAndGet()
                            }
                        }
                    }

                    if (spooled == null) {
                        val rawAudio = readSlice(mobRaf, mobileBlock, mobSample)
                        val (off, len) = appendToSpool(rawAudio)
                        spooled = SpooledSample(
                            name = mobSample.name,
                            sampleRate = mobSample.sampleRate,
                            channels = mobSample.channels,
                            numFrames = mobSample.numSamples,
                            loopStart = mobSample.loopStart,
                            loopEnd = mobSample.loopEnd,
                            spoolOffset = off,
                            encodedLength = len,
                            rawExtraChunks = mobSample.rawExtraChunks
                        )
                        preservedCount.incrementAndGet()
                    }

                    spooledArray[idx] = spooled
                    val done = completedCount.incrementAndGet()
                    val step = maxOf(8, totalSlots / 80)
                    if (done % step == 0 || done == totalSlots) {
                        val p = 0.08f + 0.70f * (done.toFloat() / maxOf(1, totalSlots))
                        val modeHint = if (needsVorbisCrossCodec) {
                            if (NativeAudioBridge.isAvailable) "原生跨编码重铸" else "跨编码重铸"
                        } else {
                            "无损移植音轨"
                        }
                        onProgress(p, "$modeHint $done/$totalSlots...")
                    }
                }

                if (needsVorbisCrossCodec && totalSlots >= 8) {
                    val maxWorkers = if (NativeAudioBridge.isAvailable) 6 else 4
                    val workerCount = minOf(
                        maxWorkers,
                        Runtime.getRuntime().availableProcessors().coerceAtLeast(2),
                        totalSlots
                    )
                    val parallelError = FmodParallelExecutor.runInterleaved(
                        totalItems = totalSlots,
                        workerCount = workerCount,
                        isCancelled = isCancelled,
                        cancelMessage = "用户已终止移植任务"
                    ) { nextIndex ->
                        var lazyDecoder: SampleDecoderSession? = null
                        fun getDecoder(): SampleDecoderSession? {
                            if (lazyDecoder == null && externalSampleDecoderFactory != null) {
                                lazyDecoder = runCatching { externalSampleDecoderFactory() }.getOrNull()
                            }
                            return lazyDecoder
                        }
                        RandomAccessFile(mobileTemplateFile, "r").use { mobRaf ->
                            val srcRafs = HashMap<Int, RandomAccessFile>()
                            fun getSourceRaf(srcIdx: Int): RandomAccessFile =
                                srcRafs.getOrPut(srcIdx) { RandomAccessFile(parsedSources[srcIdx].first, "r") }
                            val ovRaf = overrideFile?.let { RandomAccessFile(it, "r") }
                            try {
                                while (true) {
                                    val idx = nextIndex()
                                    if (idx < 0) break
                                    processSlot(idx, mobRaf, ::getSourceRaf, ovRaf, ::getDecoder)
                                }
                            } finally {
                                srcRafs.values.forEach { runCatching { it.close() } }
                                runCatching { ovRaf?.close() }
                                runCatching { lazyDecoder?.close() }
                            }
                        }
                    }
                    parallelError?.let { throw it }
                } else {
                    var lazyDecoder: SampleDecoderSession? = null
                    fun getDecoder(): SampleDecoderSession? {
                        if (lazyDecoder == null && externalSampleDecoderFactory != null) {
                            lazyDecoder = runCatching { externalSampleDecoderFactory() }.getOrNull()
                        }
                        return lazyDecoder
                    }
                    RandomAccessFile(mobileTemplateFile, "r").use { mobRaf ->
                        val srcRafs = HashMap<Int, RandomAccessFile>()
                        fun getSourceRaf(srcIdx: Int): RandomAccessFile =
                            srcRafs.getOrPut(srcIdx) { RandomAccessFile(parsedSources[srcIdx].first, "r") }
                        val ovRaf = overrideFile?.let { RandomAccessFile(it, "r") }
                        try {
                            for (idx in 0 until totalSlots) {
                                processSlot(idx, mobRaf, ::getSourceRaf, ovRaf, ::getDecoder)
                            }
                        } finally {
                            srcRafs.values.forEach { runCatching { it.close() } }
                            runCatching { ovRaf?.close() }
                            runCatching { lazyDecoder?.close() }
                        }
                    }
                }
                spoolOut.flush()
            }

            if (isCancelled()) throw CancellationException("用户已终止移植任务")

            val spooledSamples = spooledArray.map { it!! }
            onProgress(0.82f, "正在流式重建手游 FSB5 容器（已匹配 ${matchedCount.get()}/$totalSlots 条）...")
            Fsb5ContainerWriter.writeFsb5ToFile(
                samples = spooledSamples,
                spoolFile = spoolFile,
                mode = mobileBlock.mode,
                version = mobileBlock.version,
                originalHash = mobileBlock.hashBytes,
                headerTailBytes = mobileBlock.headerTailBytes.takeIf { it.isNotEmpty() },
                rawNameTableBytes = mobileBlock.rawNameTableBytes.takeIf { it.isNotEmpty() },
                includeNames = mobileBlock.nameTableSize > 0,
                outputFile = rebuiltFsb5File
            )

            onProgress(0.92f, "正在封装手游 Bank 元数据与双块 SNDH 索引...")
            if (!mobileInfo.isRiffFev) {
                rebuiltFsb5File.copyTo(outputFile, overwrite = true)
            } else {
                Fsb5ContainerWriter.rebuildRiffBankFromFile(
                    sourceFile = mobileTemplateFile,
                    bankInfo = mobileInfo,
                    replacedBlockIndex = 0,
                    rebuiltFsb5File = rebuiltFsb5File,
                    outputFile = outputFile
                )
            }

            onProgress(1.0f, "移植完成（${matchedCount.get()}/$totalSlots 条音轨已替换）")
            BankTransplantResult(
                outputFile = outputFile,
                matchedCount = matchedCount.get(),
                preservedOriginalCount = preservedCount.get(),
                totalMobileSlots = totalSlots,
                codecMode = mobileBlock.mode,
                eventOverrideCount = eventOverrideCount.get(),
                appliedVolumeBoost = volumeBoost.isActive &&
                    (mobileBlock.mode == Fsb5Mode.FADPCM || mobileBlock.mode == Fsb5Mode.PCM16)
            )
        } finally {
            spoolFile.delete()
            rebuiltFsb5File.delete()
        }
    }

    /**
     * In-place fixed-offset FADPCM transplant for banks pre-loaded by WTM before entering the lobby
     * (such as mobile_base.assets.bank / mobile.assets.bank). Copies the untouched mobile template
     * verbatim so every RIFF/SNDH/FSB5 header and sample byte offset remains 100% identical to what
     * FMOD cached at startup, keeps lobby UI sounds completely untouched, and patches combat/weapon/
     * explosion slots in-place with exact frame-count fit from single or pooled PC sources.
     */
    private fun transplantInPlaceFixedOffsetFromPool(
        mobileTemplateFile: File,
        mobileBlocks: List<Fsb5ContainerInfo>,
        parsedSources: List<Pair<File, FmodBankInfo>>,
        pcSampleMap: Map<String, PoolSampleEntry>,
        outputFile: File,
        eventOverrides: ResolvedEventOverrides?,
        externalSampleDecoderFactory: (() -> SampleDecoderSession)?,
        volumeBoost: VolumeBoostPreset = VolumeBoostPreset.ORIGINAL,
        suppressNoise: Boolean = true,
        isCancelled: () -> Boolean,
        onProgress: (Float, String) -> Unit
    ): BankTransplantResult {

        val overrideBlock = eventOverrides?.assetsBankInfo?.fsb5Blocks?.firstOrNull()
        val overrideFile = eventOverrides?.assetsBankFile?.takeIf { it.isFile }
        val slotEntries = mobileBlocks.flatMap { block ->
            block.samples.map { sample -> block to sample }
        }
        val totalSlots = slotEntries.size
        val chosenOverrideBySlot = arrayOfNulls<Fsb5SampleInfo>(totalSlots)
        if (eventOverrides != null && overrideBlock != null && overrideFile != null) {
            val eventCycleCounter = HashMap<List<Int>, Int>()
            slotEntries.forEachIndexed { idx, (_, mobSample) ->
                val candidateIndices = eventOverrides.findSampleIndicesForMobileSlot(mobSample.name)
                if (!candidateIndices.isNullOrEmpty()) {
                    val turn = eventCycleCounter[candidateIndices] ?: 0
                    eventCycleCounter[candidateIndices] = turn + 1
                    val chosenIdx = candidateIndices[turn % candidateIndices.size]
                    val ovSample = overrideBlock.samples.getOrNull(chosenIdx)
                    if (ovSample != null && ovSample.dataSize > 0L) {
                        chosenOverrideBySlot[idx] = ovSample
                    }
                }
            }
        }

        onProgress(0.08f, "正在复制原版模板以保持全部偏移不变...")
        outputFile.parentFile?.mkdirs()
        mobileTemplateFile.copyTo(outputFile, overwrite = true)

        val matchedCount = AtomicInteger(0)
        val eventOverrideCount = AtomicInteger(0)
        val preservedCount = AtomicInteger(0)
        val completedCount = AtomicInteger(0)
        val outLock = Any()

        fun readSlice(raf: RandomAccessFile, container: Fsb5ContainerInfo, sample: Fsb5SampleInfo): ByteArray {
            if (sample.dataSize <= 0L) return ByteArray(0)
            require(sample.dataSize <= FmodBankParser.MAX_SINGLE_SAMPLE_BYTES) {
                "音轨样本大小超过 64 MB 安全上限: ${sample.name} (${sample.dataSize} B)"
            }
            val absOffset = container.dataFileOffset + sample.dataOffsetInFsbData
            require(absOffset >= 0L && absOffset + sample.dataSize <= raf.length()) {
                "音轨偏移越界: ${sample.name} (offset=$absOffset, size=${sample.dataSize})"
            }
            val bytes = ByteArray(sample.dataSize.toInt())
            raf.seek(absOffset)
            raf.readFully(bytes)
            return bytes
        }

        fun decodeSourceToPcm(
            srcRaf: RandomAccessFile,
            srcBlock: Fsb5ContainerInfo,
            srcSample: Fsb5SampleInfo,
            getDecoder: () -> SampleDecoderSession?
        ): DecodedAudio? {
            if (srcSample.dataSize <= 0L) return null
            val rawAudio = readSlice(srcRaf, srcBlock, srcSample)
            if (srcBlock.mode == Fsb5Mode.VORBIS) {
                if (NativeAudioBridge.isAvailable && FsbVorbisRebuilder.hasCodebookFor(srcSample)) {
                    val ogg = FsbVorbisRebuilder.rebuildOggVorbis(srcSample, rawAudio).getOrNull()
                    if (ogg != null) {
                        NativeAudioBridge.decodeOggVorbis(ogg)?.let { return it }
                    }
                }
                return getDecoder()?.let { sess ->
                    runCatching { sess.decode(srcSample, rawAudio) }.getOrNull()
                }
            }
            if (srcBlock.mode.canDecodeToPcm) {
                val pcm = FsbAudioCodec.decodeToPcm16(
                    rawBytes = rawAudio,
                    mode = srcBlock.mode,
                    channels = srcSample.channels,
                    numFrames = srcSample.numSamples.toInt()
                ).getOrNull() ?: return null
                return DecodedAudio(pcm, srcSample.sampleRate, srcSample.channels)
            }
            return null
        }

        try {
            RandomAccessFile(outputFile, "rw").use { outRaf ->
                val outLen = outRaf.length()
                val zeroPad = ByteArray(64)

                fun processSlot(
                    idx: Int,
                    getSourceRaf: (Int) -> RandomAccessFile,
                    ovRaf: RandomAccessFile?,
                    getDecoder: () -> SampleDecoderSession?
                ) {
                    if (isCancelled()) throw CancellationException("用户已终止移植任务")
                    val (targetBlock, mobSample) = slotEntries[idx]
                    val targetFrames = mobSample.numSamples.toInt()
                    val canPatchInPlace = !isLobbyUiSampleName(mobSample.name) &&
                        targetFrames > 0 &&
                        (targetFrames % FsbAudioCodec.FADPCM_SAMPLES_PER_FRAME == 0)

                    var patched = false
                    if (canPatchInPlace) {
                        var decoded: DecodedAudio? = null
                        var usedOverride = false
                        val ovSample = chosenOverrideBySlot[idx]
                        if (ovSample != null && overrideBlock != null && ovRaf != null) {
                            decoded = decodeSourceToPcm(ovRaf, overrideBlock, ovSample, getDecoder)
                            if (decoded != null && decoded.pcm.isNotEmpty()) usedOverride = true
                        }
                        if (decoded == null || decoded.pcm.isEmpty()) {
                            val pcMatch = pcSampleMap[mobSample.name.trim().lowercase()]
                            if (pcMatch != null) {
                                val srcRaf = getSourceRaf(pcMatch.sourceIndex)
                                decoded = decodeSourceToPcm(srcRaf, pcMatch.block, pcMatch.sample, getDecoder)
                            }
                        }

                        if (decoded != null && decoded.pcm.isNotEmpty()) {
                            val converted = AudioDecoder.convertFormat(
                                audio = decoded,
                                targetSampleRate = mobSample.sampleRate,
                                targetChannels = mobSample.channels
                            )
                            val fittedPcm = fitPcmToExactFrames(
                                pcm = converted.pcm,
                                channels = mobSample.channels,
                                targetFrames = targetFrames,
                                sampleRate = mobSample.sampleRate
                            )
                            val encoded = if (NativeAudioBridge.isAvailable) {
                                NativeAudioBridge.boostAndEncodePcm16(
                                    pcm = fittedPcm,
                                    channels = mobSample.channels,
                                    preset = volumeBoost,
                                    outputMode = Fsb5Mode.FADPCM,
                                    suppressNoise = suppressNoise,
                                    sampleRate = mobSample.sampleRate
                                )
                            } else {
                                null
                            } ?: run {
                                val boostedPcm = if (volumeBoost != VolumeBoostPreset.ORIGINAL) {
                                    AudioLoudnessProcessor.processPcm16(
                                        pcm = fittedPcm,
                                        preset = volumeBoost,
                                        sampleRate = mobSample.sampleRate,
                                        channels = mobSample.channels,
                                        suppressNoise = suppressNoise
                                    )
                                } else {
                                    fittedPcm
                                }
                                FsbAudioCodec.encodeFromPcm16(boostedPcm, mobSample.channels, Fsb5Mode.FADPCM)
                            }

                            val expectedBytes = (targetFrames / FsbAudioCodec.FADPCM_SAMPLES_PER_FRAME) *
                                mobSample.channels * FsbAudioCodec.FADPCM_FRAME_BYTES
                            val absOffset = targetBlock.dataFileOffset + mobSample.dataOffsetInFsbData
                            if (encoded.size == expectedBytes &&
                                encoded.size.toLong() <= mobSample.dataSize &&
                                absOffset >= 0L &&
                                absOffset + mobSample.dataSize <= outLen
                            ) {
                                synchronized(outLock) {
                                    outRaf.seek(absOffset)
                                    outRaf.write(encoded)
                                    var padRem = (mobSample.dataSize - encoded.size.toLong()).toInt()
                                    while (padRem > 0) {
                                        val chunk = minOf(zeroPad.size, padRem)
                                        outRaf.write(zeroPad, 0, chunk)
                                        padRem -= chunk
                                    }
                                }
                                matchedCount.incrementAndGet()
                                if (usedOverride) eventOverrideCount.incrementAndGet()
                                patched = true
                            }
                        }
                    }

                    if (!patched) {
                        preservedCount.incrementAndGet()
                    }
                    val done = completedCount.incrementAndGet()
                    val step = maxOf(8, totalSlots / 80)
                    if (done % step == 0 || done == totalSlots) {
                        val p = 0.10f + 0.88f * (done.toFloat() / maxOf(1, totalSlots))
                        onProgress(p, "原位等长替换（防大厅爆音）$done/$totalSlots...")
                    }
                }

                val maxWorkers = if (NativeAudioBridge.isAvailable) 6 else 4
                val workerCount = minOf(
                    maxWorkers,
                    Runtime.getRuntime().availableProcessors().coerceAtLeast(2),
                    maxOf(1, totalSlots)
                )
                val parallelError = FmodParallelExecutor.runInterleaved(
                    totalItems = totalSlots,
                    workerCount = workerCount,
                    isCancelled = isCancelled,
                    cancelMessage = "用户已终止移植任务"
                ) { nextIndex ->
                    var lazyDecoder: SampleDecoderSession? = null
                    fun getDecoder(): SampleDecoderSession? {
                        if (lazyDecoder == null && externalSampleDecoderFactory != null) {
                            lazyDecoder = runCatching { externalSampleDecoderFactory() }.getOrNull()
                        }
                        return lazyDecoder
                    }
                    val srcRafs = HashMap<Int, RandomAccessFile>()
                    fun getSourceRaf(srcIdx: Int): RandomAccessFile =
                        srcRafs.getOrPut(srcIdx) { RandomAccessFile(parsedSources[srcIdx].first, "r") }
                    val ovRaf = overrideFile?.let { RandomAccessFile(it, "r") }
                    try {
                        while (true) {
                            val idx = nextIndex()
                            if (idx < 0) break
                            processSlot(idx, ::getSourceRaf, ovRaf, ::getDecoder)
                        }
                    } finally {
                        srcRafs.values.forEach { runCatching { it.close() } }
                        runCatching { ovRaf?.close() }
                        runCatching { lazyDecoder?.close() }
                    }
                }
                parallelError?.let { throw it }
            }
        } catch (t: Throwable) {
            runCatching { outputFile.delete() }
            throw t
        }

        if (isCancelled()) {
            runCatching { outputFile.delete() }
            throw CancellationException("用户已终止移植任务")
        }

        onProgress(1.0f, "原位替换完成（${matchedCount.get()}/$totalSlots 条实战音效已替换，大厅 UI 保持原版）")
        return BankTransplantResult(
            outputFile = outputFile,
            matchedCount = matchedCount.get(),
            preservedOriginalCount = preservedCount.get(),
            totalMobileSlots = totalSlots,
            codecMode = mobileBlocks.first().mode,
            eventOverrideCount = eventOverrideCount.get(),
            appliedVolumeBoost = volumeBoost.isActive
        )
    }

    private fun repackInPlaceFixedOffset(
        sourceBankFile: File,
        targetBlock: Fsb5ContainerInfo,
        replacements: Map<Int, DecodedAudio>,
        replacementLoader: ((Int) -> DecodedAudio?)?,
        volumeBoost: VolumeBoostPreset,
        suppressNoise: Boolean = true,
        outputFile: File,
        isCancelled: () -> Boolean,
        onProgress: (Float, String) -> Unit
    ): BankRepackResult {
        onProgress(0.05f, "正在复制母版以保持全部偏移不变...")
        outputFile.parentFile?.mkdirs()
        sourceBankFile.copyTo(outputFile, overwrite = true)

        val totalSamples = targetBlock.samples.size
        val replacedCount = AtomicInteger(0)
        val preservedCount = AtomicInteger(0)
        val completedCount = AtomicInteger(0)
        val rafLock = Any()
        val zeroPad = ByteArray(64)

        fun encodeFadpcmBoosted(pcm: ShortArray, channels: Int, sampleRate: Int): ByteArray {
            if (NativeAudioBridge.isAvailable) {
                NativeAudioBridge.boostAndEncodePcm16(
                    pcm = pcm,
                    channels = channels,
                    preset = volumeBoost,
                    outputMode = Fsb5Mode.FADPCM,
                    suppressNoise = suppressNoise,
                    sampleRate = sampleRate
                )?.let { return it }
            }
            val boosted = if (volumeBoost.isActive) {
                AudioLoudnessProcessor.processPcm16(
                    pcm = pcm,
                    preset = volumeBoost,
                    sampleRate = sampleRate,
                    channels = channels,
                    suppressNoise = suppressNoise
                )
            } else {
                pcm
            }
            return FsbAudioCodec.encodeFromPcm16(boosted, channels, Fsb5Mode.FADPCM)
        }

        try {
            RandomAccessFile(outputFile, "rw").use { outRaf ->
                val outLen = outRaf.length()

                fun writeInPlace(absOffset: Long, encoded: ByteArray, slotDataSize: Long) {
                    synchronized(rafLock) {
                        outRaf.seek(absOffset)
                        outRaf.write(encoded)
                        var padRem = (slotDataSize - encoded.size.toLong()).toInt()
                        while (padRem > 0) {
                            val chunk = minOf(zeroPad.size, padRem)
                            outRaf.write(zeroPad, 0, chunk)
                            padRem -= chunk
                        }
                    }
                }

                fun processSlot(idx: Int) {
                    if (isCancelled()) throw CancellationException("操作已终止")
                    val sampleInfo = targetBlock.samples[idx]
                    val targetFrames = sampleInfo.numSamples.toInt()
                    val frameAligned = targetFrames > 0 &&
                        (targetFrames % FsbAudioCodec.FADPCM_SAMPLES_PER_FRAME == 0)
                    val customAudio = replacements[sampleInfo.index]
                        ?: replacementLoader?.invoke(sampleInfo.index)

                    if (customAudio != null && customAudio.pcm.isNotEmpty()) {
                        require(frameAligned) {
                            "槽位 #${sampleInfo.index + 1}（${sampleInfo.name}）帧数未按 256 对齐，无法原位等长替换"
                        }
                        val converted = AudioDecoder.convertFormat(
                            audio = customAudio,
                            targetSampleRate = sampleInfo.sampleRate,
                            targetChannels = sampleInfo.channels
                        )
                        val fittedPcm = fitPcmToExactFrames(
                            pcm = converted.pcm,
                            channels = sampleInfo.channels,
                            targetFrames = targetFrames,
                            sampleRate = sampleInfo.sampleRate
                        )
                        val encoded = encodeFadpcmBoosted(fittedPcm, sampleInfo.channels, sampleInfo.sampleRate)
                        val expectedBytes = (targetFrames / FsbAudioCodec.FADPCM_SAMPLES_PER_FRAME) *
                            sampleInfo.channels * FsbAudioCodec.FADPCM_FRAME_BYTES
                        val absOffset = targetBlock.dataFileOffset + sampleInfo.dataOffsetInFsbData
                        require(
                            encoded.size == expectedBytes &&
                                encoded.size.toLong() <= sampleInfo.dataSize &&
                                absOffset >= 0L &&
                                absOffset + sampleInfo.dataSize <= outLen
                        ) {
                            "槽位 #${sampleInfo.index + 1}（${sampleInfo.name}）原位写入校验失败，已中止以防越界"
                        }
                        writeInPlace(absOffset, encoded, sampleInfo.dataSize)
                        replacedCount.incrementAndGet()
                    } else if (volumeBoost.isActive &&
                        frameAligned &&
                        !isLobbyUiSampleName(sampleInfo.name) &&
                        sampleInfo.dataSize > 0L
                    ) {
                        val absOffset = targetBlock.dataFileOffset + sampleInfo.dataOffsetInFsbData
                        require(sampleInfo.dataSize <= FmodBankParser.MAX_SINGLE_SAMPLE_BYTES) {
                            "音轨样本大小超过 64 MB 安全上限: ${sampleInfo.name} (${sampleInfo.dataSize} B)"
                        }
                        val len = sampleInfo.dataSize.toInt()
                        if (absOffset >= 0L && len > 0 && absOffset + len <= outLen) {
                            val raw = ByteArray(len)
                            synchronized(rafLock) {
                                outRaf.seek(absOffset)
                                outRaf.readFully(raw)
                            }
                            val pcm = FsbAudioCodec.decodeToPcm16(
                                rawBytes = raw,
                                mode = Fsb5Mode.FADPCM,
                                channels = sampleInfo.channels,
                                numFrames = targetFrames
                            ).getOrNull()
                            if (pcm != null) {
                                val fitted = fitPcmToExactFrames(pcm, sampleInfo.channels, targetFrames, sampleInfo.sampleRate)
                                val encoded = encodeFadpcmBoosted(fitted, sampleInfo.channels, sampleInfo.sampleRate)
                                val expectedBytes = (targetFrames / FsbAudioCodec.FADPCM_SAMPLES_PER_FRAME) *
                                    sampleInfo.channels * FsbAudioCodec.FADPCM_FRAME_BYTES
                                if (encoded.size == expectedBytes && encoded.size.toLong() <= sampleInfo.dataSize) {
                                    writeInPlace(absOffset, encoded, sampleInfo.dataSize)
                                }
                            }
                        }
                        preservedCount.incrementAndGet()
                    } else {
                        preservedCount.incrementAndGet()
                    }

                    val done = completedCount.incrementAndGet()
                    if (done == totalSamples || done % 8 == 0) {
                        val progress = 0.08f + 0.88f * (done.toFloat() / maxOf(1, totalSamples))
                        onProgress(progress, "原位处理 $done/$totalSamples: ${sampleInfo.name}")
                    }
                }

                val workerCount = if (totalSamples >= 4 && (volumeBoost.isActive || replacements.isNotEmpty() || replacementLoader != null)) {
                    minOf(Runtime.getRuntime().availableProcessors().coerceIn(2, 6), totalSamples)
                } else {
                    1
                }
                if (workerCount <= 1) {
                    for (idx in 0 until totalSamples) {
                        processSlot(idx)
                    }
                } else {
                    val parallelError = FmodParallelExecutor.runInterleaved(
                        totalItems = totalSamples,
                        workerCount = workerCount,
                        isCancelled = isCancelled,
                        cancelMessage = "操作已终止"
                    ) { nextIndex ->
                        while (true) {
                            val idx = nextIndex()
                            if (idx < 0) break
                            processSlot(idx)
                        }
                    }
                    parallelError?.let { throw it }
                }
            }
        } catch (t: Throwable) {
            if (outputFile.canonicalFile != sourceBankFile.canonicalFile) {
                runCatching { outputFile.delete() }
            }
            throw t
        }

        onProgress(1.0f, "原位等长打包完成（保持文件大小与偏移不变）")
        return BankRepackResult(
            outputFile = outputFile,
            replacedCount = replacedCount.get(),
            preservedCount = preservedCount.get(),
            silenceFallbackCount = 0,
            outputMode = Fsb5Mode.FADPCM
        )
    }

    internal fun isLobbyUiSampleName(name: String): Boolean {
        val low = name.trim().lowercase()
        if (low.isEmpty()) return false
        return low == "click" ||
            low.contains("click") ||
            low.contains("menu") ||
            low.contains("meta_") ||
            low.startsWith("gui_") ||
            low.startsWith("ui_") ||
            low.contains("button") ||
            low.contains("btn") ||
            low.contains("hover") ||
            low.contains("roulette") ||
            low.contains("select_ammo") ||
            low.contains("build_unit") ||
            low.contains("offer_") ||
            low.contains("reward") ||
            low.contains("hangar") ||
            low.contains("garage")
    }

    internal fun fitPcmToExactFrames(
        pcm: ShortArray,
        channels: Int,
        targetFrames: Int,
        sampleRate: Int
    ): ShortArray {
        val ch = channels.coerceAtLeast(1)
        val safeTarget = targetFrames.coerceAtLeast(1)
        val out = ShortArray(safeTarget * ch)
        val srcFrames = pcm.size / ch
        val copyFrames = minOf(srcFrames, safeTarget)
        if (copyFrames > 0) {
            System.arraycopy(pcm, 0, out, 0, copyFrames * ch)
        }
        if (srcFrames > safeTarget) {
            // Smooth ~30 ms fade-out when trimming a slightly longer source clip so playback ends cleanly
            val fadeFrames = minOf(safeTarget / 4, (sampleRate * 30 / 1000).coerceAtLeast(16))
            val fadeStart = safeTarget - fadeFrames
            for (f in fadeStart until safeTarget) {
                val gain = (safeTarget - 1 - f).toFloat() / maxOf(1, fadeFrames).toFloat()
                val base = f * ch
                for (c in 0 until ch) {
                    out[base + c] = (out[base + c] * gain).toInt().coerceIn(-32768, 32767).toShort()
                }
            }
        }
        return out
    }

    internal fun alignFramesForMode(rawFrames: Long, mode: Fsb5Mode): Long {
        val safe = rawFrames.coerceAtLeast(1L)
        return if (mode == Fsb5Mode.FADPCM) {
            ((safe + FsbAudioCodec.FADPCM_SAMPLES_PER_FRAME - 1L) / FsbAudioCodec.FADPCM_SAMPLES_PER_FRAME) *
                FsbAudioCodec.FADPCM_SAMPLES_PER_FRAME
        } else {
            safe
        }
    }

    /**
     * Preserves template-compatible metadata chunks (such as FMOD 2.02+ Chunk 13 PEAKVOLUME)
     * alongside any required channel/frequency/loop chunks when cross-codec transcoding into a mobile template.
     */
    private fun buildCrossCodecExtraChunks(
        mobSample: Fsb5SampleInfo,
        sampleRate: Int,
        channels: Int,
        numFrames: Long,
        loopStart: Long?,
        loopEnd: Long?
    ): List<Fsb5ExtraChunk>? {
        val peakChunk = mobSample.rawExtraChunks.firstOrNull { it.type == 13 } ?: return null
        val list = ArrayList<Fsb5ExtraChunk>(4)
        if (channels > 2) {
            list.add(Fsb5ExtraChunk(1, byteArrayOf(channels.toByte())))
        }
        if (FmodBankParser.frequencyToIndex(sampleRate) == 0) {
            val b = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(sampleRate).array()
            list.add(Fsb5ExtraChunk(2, b))
        }
        if (loopStart != null && loopEnd != null && loopEnd <= numFrames) {
            val b = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(loopStart.toInt())
                .putInt(loopEnd.toInt())
                .array()
            list.add(Fsb5ExtraChunk(3, b))
        }
        list.add(peakChunk)
        return list
    }

    internal data class SpooledSample(
        val name: String,
        val sampleRate: Int,
        val channels: Int,
        val numFrames: Long,
        val loopStart: Long?,
        val loopEnd: Long?,
        val spoolOffset: Long,
        val encodedLength: Int,
        val rawExtraChunks: List<Fsb5ExtraChunk>? = null
    )

    internal data class BuiltSample(
        val name: String,
        val sampleRate: Int,
        val channels: Int,
        val numFrames: Long,
        val loopStart: Long?,
        val loopEnd: Long?,
        val encodedBytes: ByteArray,
        val rawExtraChunks: List<Fsb5ExtraChunk>? = null
    )

    internal fun buildFsb5Bytes(
        samples: List<BuiltSample>,
        mode: Fsb5Mode,
        version: Int = 1,
        originalHash: ByteArray = ByteArray(16),
        headerTailBytes: ByteArray? = null,
        rawNameTableBytes: ByteArray? = null,
        includeNames: Boolean = true
    ): ByteArray = Fsb5ContainerWriter.buildFsb5Bytes(
        samples = samples,
        mode = mode,
        version = version,
        originalHash = originalHash,
        headerTailBytes = headerTailBytes,
        rawNameTableBytes = rawNameTableBytes,
        includeNames = includeNames
    )
}
