package com.wtmt.voicechanger.fmod

import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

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
    val eventOverrideCount: Int = 0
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
                    val off = spoolCursor
                    spoolOut.write(bytes)
                    spoolCursor += bytes.size.toLong()
                    off to bytes.size
                }

                fun readRawFromRaf(raf: RandomAccessFile, sampleInfo: Fsb5SampleInfo): ByteArray? {
                    if (sampleInfo.dataSize <= 0L) return null
                    val absOff = targetBlock.dataFileOffset + sampleInfo.dataOffsetInFsbData
                    val len = sampleInfo.dataSize.toInt()
                    if (absOff < 0L || len <= 0 || absOff + len > raf.length()) return null
                    val buf = ByteArray(len)
                    raf.seek(absOff)
                    raf.readFully(buf)
                    return buf
                }

                fun encodeBoostedPcm(pcm: ShortArray, channels: Int): ByteArray {
                    if (NativeAudioBridge.isAvailable) {
                        NativeAudioBridge.boostAndEncodePcm16(pcm, channels, volumeBoost, outputMode)
                            ?.let { return it }
                    }
                    val finalPcm = AudioLoudnessProcessor.processPcm16(pcm, volumeBoost)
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
                        val encoded = encodeBoostedPcm(converted.pcm, converted.channels)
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
                            val encoded = encodeBoostedPcm(pcm, sampleInfo.channels)
                            val (off, len) = appendToSpool(encoded)
                            preservedCount.incrementAndGet()
                            val rawFrames = (pcm.size / sampleInfo.channels.coerceAtLeast(1)).toLong()
                            SpooledSample(
                                name = sampleInfo.name,
                                sampleRate = sampleInfo.sampleRate,
                                channels = sampleInfo.channels,
                                numFrames = alignFramesForMode(rawFrames, outputMode),
                                loopStart = sampleInfo.loopStart,
                                loopEnd = sampleInfo.loopEnd,
                                spoolOffset = off,
                                encodedLength = len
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
                                        outputMode = outputMode
                                    )
                                }
                            } else {
                                null
                            }

                            if (nativeVorbisRes != null) {
                                val (off, len) = appendToSpool(nativeVorbisRes.encodedBytes)
                                preservedCount.incrementAndGet()
                                SpooledSample(
                                    name = sampleInfo.name,
                                    sampleRate = nativeVorbisRes.sampleRate,
                                    channels = nativeVorbisRes.channels,
                                    numFrames = alignFramesForMode(nativeVorbisRes.numFrames.toLong(), outputMode),
                                    loopStart = sampleInfo.loopStart,
                                    loopEnd = sampleInfo.loopEnd,
                                    spoolOffset = off,
                                    encodedLength = len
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
                                    val encoded = encodeBoostedPcm(converted.pcm, converted.channels)
                                    val (off, len) = appendToSpool(encoded)
                                    preservedCount.incrementAndGet()
                                    SpooledSample(
                                        name = sampleInfo.name,
                                        sampleRate = converted.sampleRate,
                                        channels = converted.channels,
                                        numFrames = alignFramesForMode(converted.numFrames.toLong(), outputMode),
                                        loopStart = sampleInfo.loopStart,
                                        loopEnd = sampleInfo.loopEnd,
                                        spoolOffset = off,
                                        encodedLength = len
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
                    val nextIdx = AtomicInteger(0)
                    val firstError = AtomicReference<Throwable?>(null)
                    val pool = Executors.newFixedThreadPool(workerCount)
                    try {
                        val futures = (0 until workerCount).map {
                            pool.submit {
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
                                    while (firstError.get() == null && !isCancelled()) {
                                        val idx = nextIdx.getAndIncrement()
                                        if (idx >= totalSamples) break
                                        processOne(idx, raf, getFallback)
                                    }
                                } catch (t: Throwable) {
                                    firstError.compareAndSet(null, t)
                                } finally {
                                    runCatching { raf.close() }
                                    runCatching { lazySession?.close() }
                                }
                            }
                        }
                        futures.forEach { it.get() }
                        if (isCancelled()) throw CancellationException("操作已终止")
                        firstError.get()?.let { throw it }
                    } finally {
                        pool.shutdownNow()
                    }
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
            writeFsb5ToFile(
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
                rebuildRiffBankFromFile(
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
                    val off = spoolCursor
                    spoolOut.write(bytes)
                    spoolCursor += bytes.size.toLong()
                    off to bytes.size
                }

                fun readSlice(raf: RandomAccessFile, container: Fsb5ContainerInfo, sample: Fsb5SampleInfo): ByteArray {
                    if (sample.dataSize <= 0L) return ByteArray(0)
                    val absOffset = container.dataFileOffset + sample.dataOffsetInFsbData
                    require(absOffset >= 0L && absOffset + sample.dataSize <= raf.length()) {
                        "音轨偏移越界: ${sample.name} (offset=$absOffset, size=${sample.dataSize})"
                    }
                    val bytes = ByteArray(sample.dataSize.toInt())
                    raf.seek(absOffset)
                    raf.readFully(bytes)
                    return bytes
                }

                fun tryTransplantSample(
                    mobSample: Fsb5SampleInfo,
                    srcRaf: RandomAccessFile,
                    srcBlock: Fsb5ContainerInfo,
                    srcSample: Fsb5SampleInfo,
                    getDecoder: () -> SampleDecoderSession?
                ): SpooledSample? {
                    if (srcSample.dataSize <= 0L) return null
                    // Case 1: Identical codec (lossless raw copy)
                    if (srcBlock.mode == mobileBlock.mode) {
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
                    // Case 2: PCM/ADPCM -> PCM16/FADPCM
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
                        val reencoded = FsbAudioCodec.encodeFromPcm16(converted.pcm, converted.channels, mobileBlock.mode)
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
                    // Case 3: Vorbis -> FADPCM / PCM16 (e.g. PC / legacy Vorbis cannon & SFX packs -> WTM FADPCM banks)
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
                                    preset = VolumeBoostPreset.ORIGINAL,
                                    outputMode = mobileBlock.mode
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
                            val reencoded = FsbAudioCodec.encodeFromPcm16(
                                converted.pcm,
                                converted.channels,
                                mobileBlock.mode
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
                    val nextIdx = AtomicInteger(0)
                    val firstError = AtomicReference<Throwable?>(null)
                    val pool = Executors.newFixedThreadPool(workerCount)
                    try {
                        val futures = (0 until workerCount).map {
                            pool.submit {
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
                                        while (firstError.get() == null) {
                                            if (isCancelled()) {
                                                firstError.compareAndSet(null, CancellationException("用户已终止移植任务"))
                                                break
                                            }
                                            val idx = nextIdx.getAndIncrement()
                                            if (idx >= totalSlots) break
                                            try {
                                                processSlot(idx, mobRaf, ::getSourceRaf, ovRaf, ::getDecoder)
                                            } catch (t: Throwable) {
                                                firstError.compareAndSet(null, t)
                                                break
                                            }
                                        }
                                    } finally {
                                        srcRafs.values.forEach { runCatching { it.close() } }
                                        runCatching { ovRaf?.close() }
                                        runCatching { lazyDecoder?.close() }
                                    }
                                }
                            }
                        }
                        futures.forEach { it.get() }
                    } finally {
                        pool.shutdownNow()
                    }
                    firstError.get()?.let { throw it }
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
            writeFsb5ToFile(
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
                rebuildRiffBankFromFile(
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
                eventOverrideCount = eventOverrideCount.get()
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
                                    outputMode = Fsb5Mode.FADPCM
                                )
                            } else {
                                null
                            } ?: run {
                                val boostedPcm = if (volumeBoost != VolumeBoostPreset.ORIGINAL) {
                                    AudioLoudnessProcessor.processPcm16(fittedPcm, volumeBoost)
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
                val nextIdx = AtomicInteger(0)
                val firstError = AtomicReference<Throwable?>(null)
                val pool = Executors.newFixedThreadPool(workerCount)
                try {
                    val futures = (0 until workerCount).map {
                        pool.submit {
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
                                while (firstError.get() == null) {
                                    if (isCancelled()) {
                                        firstError.compareAndSet(null, CancellationException("用户已终止移植任务"))
                                        break
                                    }
                                    val idx = nextIdx.getAndIncrement()
                                    if (idx >= totalSlots) break
                                    try {
                                        processSlot(idx, ::getSourceRaf, ovRaf, ::getDecoder)
                                    } catch (t: Throwable) {
                                        firstError.compareAndSet(null, t)
                                        break
                                    }
                                }
                            } finally {
                                srcRafs.values.forEach { runCatching { it.close() } }
                                runCatching { ovRaf?.close() }
                                runCatching { lazyDecoder?.close() }
                            }
                        }
                    }
                    futures.forEach { it.get() }
                } finally {
                    pool.shutdownNow()
                }
                firstError.get()?.let { throw it }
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
            eventOverrideCount = eventOverrideCount.get()
        )
    }

    private fun repackInPlaceFixedOffset(
        sourceBankFile: File,
        targetBlock: Fsb5ContainerInfo,
        replacements: Map<Int, DecodedAudio>,
        replacementLoader: ((Int) -> DecodedAudio?)?,
        volumeBoost: VolumeBoostPreset,
        outputFile: File,
        isCancelled: () -> Boolean,
        onProgress: (Float, String) -> Unit
    ): BankRepackResult {
        onProgress(0.05f, "正在复制母版以保持全部偏移不变...")
        outputFile.parentFile?.mkdirs()
        sourceBankFile.copyTo(outputFile, overwrite = true)

        val totalSamples = targetBlock.samples.size
        var replacedCount = 0
        var preservedCount = 0
        val zeroPad = ByteArray(64)

        fun encodeFadpcmBoosted(pcm: ShortArray, channels: Int): ByteArray {
            if (NativeAudioBridge.isAvailable) {
                NativeAudioBridge.boostAndEncodePcm16(pcm, channels, volumeBoost, Fsb5Mode.FADPCM)
                    ?.let { return it }
            }
            val boosted = if (volumeBoost.isActive) {
                AudioLoudnessProcessor.processPcm16(pcm, volumeBoost)
            } else {
                pcm
            }
            return FsbAudioCodec.encodeFromPcm16(boosted, channels, Fsb5Mode.FADPCM)
        }

        RandomAccessFile(outputFile, "rw").use { outRaf ->
            val outLen = outRaf.length()
            targetBlock.samples.forEachIndexed { idx, sampleInfo ->
                if (isCancelled()) throw CancellationException("操作已终止")
                val targetFrames = sampleInfo.numSamples.toInt()
                val frameAligned = targetFrames > 0 &&
                    (targetFrames % FsbAudioCodec.FADPCM_SAMPLES_PER_FRAME == 0)
                val customAudio = replacements[sampleInfo.index]
                    ?: replacementLoader?.invoke(sampleInfo.index)

                var patched = false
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
                    val encoded = encodeFadpcmBoosted(fittedPcm, sampleInfo.channels)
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
                    outRaf.seek(absOffset)
                    outRaf.write(encoded)
                    var padRem = (sampleInfo.dataSize - encoded.size.toLong()).toInt()
                    while (padRem > 0) {
                        val chunk = minOf(zeroPad.size, padRem)
                        outRaf.write(zeroPad, 0, chunk)
                        padRem -= chunk
                    }
                    replacedCount++
                    patched = true
                } else if (volumeBoost.isActive &&
                    frameAligned &&
                    !isLobbyUiSampleName(sampleInfo.name) &&
                    sampleInfo.dataSize > 0L
                ) {
                    val absOffset = targetBlock.dataFileOffset + sampleInfo.dataOffsetInFsbData
                    val len = sampleInfo.dataSize.toInt()
                    if (absOffset >= 0L && len > 0 && absOffset + len <= outLen) {
                        val raw = ByteArray(len)
                        outRaf.seek(absOffset)
                        outRaf.readFully(raw)
                        val pcm = FsbAudioCodec.decodeToPcm16(
                            rawBytes = raw,
                            mode = Fsb5Mode.FADPCM,
                            channels = sampleInfo.channels,
                            numFrames = targetFrames
                        ).getOrNull()
                        if (pcm != null) {
                            val fitted = fitPcmToExactFrames(pcm, sampleInfo.channels, targetFrames, sampleInfo.sampleRate)
                            val encoded = encodeFadpcmBoosted(fitted, sampleInfo.channels)
                            val expectedBytes = (targetFrames / FsbAudioCodec.FADPCM_SAMPLES_PER_FRAME) *
                                sampleInfo.channels * FsbAudioCodec.FADPCM_FRAME_BYTES
                            if (encoded.size == expectedBytes && encoded.size.toLong() <= sampleInfo.dataSize) {
                                outRaf.seek(absOffset)
                                outRaf.write(encoded)
                                var padRem = (sampleInfo.dataSize - encoded.size.toLong()).toInt()
                                while (padRem > 0) {
                                    val chunk = minOf(zeroPad.size, padRem)
                                    outRaf.write(zeroPad, 0, chunk)
                                    padRem -= chunk
                                }
                                patched = true
                            }
                        }
                    }
                    preservedCount++
                }

                if (!patched && customAudio == null && !(volumeBoost.isActive && frameAligned && !isLobbyUiSampleName(sampleInfo.name) && sampleInfo.dataSize > 0L)) {
                    preservedCount++
                }

                val progress = 0.08f + 0.88f * ((idx + 1).toFloat() / maxOf(1, totalSamples))
                if (idx == totalSamples - 1 || idx % 8 == 0) {
                    onProgress(progress, "原位处理 ${idx + 1}/$totalSamples: ${sampleInfo.name}")
                }
            }
        }

        onProgress(1.0f, "原位等长打包完成（保持文件大小与偏移不变）")
        return BankRepackResult(
            outputFile = outputFile,
            replacedCount = replacedCount,
            preservedCount = preservedCount,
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

    private fun padNameTableToAlign32(baseHeaderSize: Int, shdrSize: Int, nameTable: ByteArray): ByteArray {
        if (nameTable.isEmpty()) return nameTable
        val total = baseHeaderSize + shdrSize + nameTable.size
        val rem = total % 32
        if (rem == 0) return nameTable
        return nameTable.copyOf(nameTable.size + (32 - rem))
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

    /**
     * Streams a complete FSB5 container directly to [outputFile] by reading encoded sample payloads
     * from [spoolFile] in 64 KB chunks — keeping Java heap usage under ~200 KB even for 300+ MB banks.
     */
    private fun writeFsb5ToFile(
        samples: List<SpooledSample>,
        spoolFile: File,
        mode: Fsb5Mode,
        version: Int = 1,
        originalHash: ByteArray = ByteArray(16),
        headerTailBytes: ByteArray? = null,
        rawNameTableBytes: ByteArray? = null,
        includeNames: Boolean = true,
        outputFile: File
    ) {
        val safeVersion = if (version == 0) 0 else 1
        val baseHeaderSize = if (safeVersion == 0) 64 else 60

        val dataOffsets = LongArray(samples.size)
        var dataCursor = 0L
        for (i in samples.indices) {
            val rem = (dataCursor % 32L).toInt()
            if (rem != 0) dataCursor += (32 - rem).toLong()
            dataOffsets[i] = dataCursor
            dataCursor += samples[i].encodedLength.toLong()
        }
        val tailRem = (dataCursor % 32L).toInt()
        if (tailRem != 0) dataCursor += (32 - tailRem).toLong()
        val totalSampleDataSize = dataCursor

        val shdrStream = ByteArrayOutputStream()
        val tmp8 = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        val tmp4 = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)

        for (i in samples.indices) {
            val s = samples[i]
            val freqIdx = FmodBankParser.frequencyToIndex(s.sampleRate)
            val extraChunks: List<Pair<Int, ByteArray>> = if (s.rawExtraChunks != null) {
                s.rawExtraChunks.map { it.type to it.data }
            } else {
                buildList {
                    if (s.channels > 2) add(1 to byteArrayOf(s.channels.toByte()))
                    if (freqIdx == 0) {
                        tmp4.clear()
                        tmp4.putInt(s.sampleRate)
                        add(2 to tmp4.array().copyOf())
                    }
                    if (s.loopStart != null && s.loopEnd != null && s.loopEnd <= s.numFrames) {
                        tmp8.clear()
                        tmp8.putInt(s.loopStart.toInt())
                        tmp8.putInt(s.loopEnd.toInt())
                        add(3 to tmp8.array().copyOf())
                    }
                }
            }

            val hasExtra = extraChunks.isNotEmpty()
            val twoChBit = if (s.channels == 2) 1L else 0L
            val offsetUnits = (dataOffsets[i] / 16L) and 0x0FFFFFFFL
            val sampleCountBits = s.numFrames and 0x3FFFFFFFL

            val packed = (if (hasExtra) 1L else 0L) or
                ((freqIdx.toLong() and 0x0FL) shl 1) or
                (twoChBit shl 5) or
                (offsetUnits shl 6) or
                (sampleCountBits shl 34)

            tmp8.clear()
            tmp8.putLong(packed)
            shdrStream.write(tmp8.array())

            extraChunks.forEachIndexed { idx, (type, payload) ->
                val isLast = idx == extraChunks.lastIndex
                val headerInt = (if (!isLast) 1 else 0) or
                    ((payload.size and 0x00FFFFFF) shl 1) or
                    ((type and 0x7F) shl 25)
                tmp4.clear()
                tmp4.putInt(headerInt)
                shdrStream.write(tmp4.array())
                shdrStream.write(payload)
            }
        }
        val shdrBytes = shdrStream.toByteArray()

        val rawNameBytes = if (rawNameTableBytes != null && rawNameTableBytes.isNotEmpty()) {
            rawNameTableBytes
        } else if (includeNames && samples.isNotEmpty()) {
            val headerTableSize = samples.size * 4
            val strBytesStream = ByteArrayOutputStream()
            val offsets = IntArray(samples.size)
            for (i in samples.indices) {
                offsets[i] = headerTableSize + strBytesStream.size()
                strBytesStream.write(samples[i].name.toByteArray(Charsets.UTF_8))
                strBytesStream.write(0)
            }
            val tableOut = ByteArrayOutputStream(headerTableSize + strBytesStream.size())
            for (off in offsets) {
                tmp4.clear()
                tmp4.putInt(off)
                tableOut.write(tmp4.array())
            }
            tableOut.write(strBytesStream.toByteArray())
            while (tableOut.size() % 4 != 0) tableOut.write(0)
            tableOut.toByteArray()
        } else {
            ByteArray(0)
        }
        // FMOD Studio aligns (baseHeader + sampleHeaders + nameTable) to a 32-byte boundary
        val nameTableBytes = padNameTableToAlign32(baseHeaderSize, shdrBytes.size, rawNameBytes)

        val headerBytes = ByteArray(baseHeaderSize)
        val bb = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("FSB5".toByteArray(Charsets.US_ASCII))
        bb.putInt(safeVersion)
        bb.putInt(samples.size)
        bb.putInt(shdrBytes.size)
        bb.putInt(nameTableBytes.size)
        bb.putInt(totalSampleDataSize.toInt())
        bb.putInt(mode.id)
        val tailExpected = baseHeaderSize - 28
        if (headerTailBytes != null && headerTailBytes.size == tailExpected) {
            bb.put(headerTailBytes)
        } else {
            if (safeVersion == 0) bb.putInt(0)
            bb.put(ByteArray(8))
            val hash16 = ByteArray(16)
            System.arraycopy(originalHash, 0, hash16, 0, minOf(16, originalHash.size))
            bb.put(hash16)
            bb.put(ByteArray(8))
        }

        val zeroPad = ByteArray(32)
        val copyBuf = ByteArray(64 * 1024)
        RandomAccessFile(spoolFile, "r").use { spoolRaf ->
            BufferedOutputStream(FileOutputStream(outputFile), 64 * 1024).use { out ->
                out.write(headerBytes)
                out.write(shdrBytes)
                out.write(nameTableBytes)

                var writtenData = 0L
                for (i in samples.indices) {
                    val s = samples[i]
                    val padNeeded = (dataOffsets[i] - writtenData).toInt()
                    if (padNeeded > 0) {
                        out.write(zeroPad, 0, padNeeded)
                        writtenData += padNeeded
                    }
                    spoolRaf.seek(s.spoolOffset)
                    var rem = s.encodedLength
                    while (rem > 0) {
                        val toRead = minOf(copyBuf.size, rem)
                        spoolRaf.readFully(copyBuf, 0, toRead)
                        out.write(copyBuf, 0, toRead)
                        rem -= toRead
                        writtenData += toRead
                    }
                }
                val finalPad = (totalSampleDataSize - writtenData).toInt()
                if (finalPad > 0) {
                    out.write(zeroPad, 0, finalPad)
                }
                out.flush()
            }
        }
    }

    /**
     * Streams a complete RIFF/FEV bank to [outputFile] using 64 KB disk copies without buffering
     * the SND chunk or FSB5 blocks in RAM.
     */
    private fun rebuildRiffBankFromFile(
        sourceFile: File,
        bankInfo: FmodBankInfo,
        replacedBlockIndex: Int,
        rebuiltFsb5File: File,
        outputFile: File
    ) {
        val sndChunks = bankInfo.chunks.filter { it.fourCC == "SND " }
        val firstSndChunk = sndChunks.firstOrNull()
            ?: error("Bank 中不存在 SND 数据块")
        val lastSndChunk = sndChunks.last()
        val topSndhChunk = bankInfo.chunks.firstOrNull { it.fourCC == "SNDH" }
        val effectiveSndhChunk = topSndhChunk ?: bankInfo.sndhChunk
        val isNestedSndh = topSndhChunk == null && effectiveSndhChunk != null

        val blockCount = bankInfo.fsb5Blocks.size
        val blockSizes = LongArray(blockCount) { idx ->
            if (idx == replacedBlockIndex) rebuiltFsb5File.length() else bankInfo.fsb5Blocks[idx].totalSize
        }
        val separateSndPerBlock = sndChunks.size > 1 && bankInfo.sndhMode != SndhOffsetMode.RELATIVE_TO_SND

        val chunksBeforeSnd = bankInfo.chunks.filter { it.headerOffset < firstSndChunk.headerOffset }
        val chunksAfterSnd = if (bankInfo.fsb5Blocks.any { it.fileOffset + it.totalSize > lastSndChunk.dataOffset + lastSndChunk.size }) {
            emptyList()
        } else {
            bankInfo.chunks.filter { it.headerOffset > lastSndChunk.headerOffset }
        }

        val hasTopRebuiltSndh = topSndhChunk != null && bankInfo.sndhMode != SndhOffsetMode.NONE
        val rebuiltSndhSize = (4 + blockCount * 8).toLong()
        var preSndFileOffset = 12L
        for (c in chunksBeforeSnd) {
            val effectiveSize = if (c.fourCC == "SNDH" && hasTopRebuiltSndh) rebuiltSndhSize else c.size
            val padded = if ((effectiveSize and 1L) != 0L) effectiveSize + 1 else effectiveSize
            preSndFileOffset += 8L + padded
        }

        val newBlockFileOffsets = LongArray(blockCount)
        val newBlockRelOffsets = LongArray(blockCount)
        val preBlockPads = IntArray(blockCount)
        val separateSndPayloadLens = LongArray(blockCount)
        var combinedSndPayloadLen = 0L

        if (separateSndPerBlock) {
            var cursor = preSndFileOffset
            for (i in 0 until blockCount) {
                cursor += 8L // "SND " + size
                val rem = (cursor % 32L).toInt()
                val pad = if (rem != 0) 32 - rem else 0
                preBlockPads[i] = pad
                newBlockFileOffsets[i] = cursor + pad.toLong()
                newBlockRelOffsets[i] = pad.toLong()
                val payloadLen = pad.toLong() + blockSizes[i]
                separateSndPayloadLens[i] = payloadLen
                val paddedLen = if ((payloadLen and 1L) != 0L) payloadLen + 1L else payloadLen
                cursor += paddedLen
            }
        } else {
            val sndPayloadFileOffset = preSndFileOffset + 8L // "SND " + size
            for (i in 0 until blockCount) {
                val currentFilePos = sndPayloadFileOffset + combinedSndPayloadLen
                val rem = (currentFilePos % 32L).toInt()
                val pad = if (rem != 0) 32 - rem else 0
                preBlockPads[i] = pad
                combinedSndPayloadLen += pad.toLong()
                newBlockFileOffsets[i] = sndPayloadFileOffset + combinedSndPayloadLen
                newBlockRelOffsets[i] = combinedSndPayloadLen
                combinedSndPayloadLen += blockSizes[i]
            }
        }

        val newSndhPayload: ByteArray? = if (effectiveSndhChunk != null && bankInfo.sndhMode != SndhOffsetMode.NONE) {
            val buf = ByteBuffer.allocate(4 + blockCount * 8).order(ByteOrder.LITTLE_ENDIAN)
            buf.putInt(bankInfo.sndhHeaderValue ?: 0)
            for (i in 0 until blockCount) {
                val off = when (bankInfo.sndhMode) {
                    SndhOffsetMode.ABSOLUTE_FILE -> newBlockFileOffsets[i].toInt()
                    SndhOffsetMode.RELATIVE_TO_SND -> newBlockRelOffsets[i].toInt()
                    SndhOffsetMode.NONE -> 0
                }
                buf.putInt(off)
                buf.putInt(blockSizes[i].toInt())
            }
            buf.array()
        } else {
            null
        }

        val copyBuf = ByteArray(64 * 1024)
        val zeroPad = ByteArray(32)

        RandomAccessFile(sourceFile, "r").use { srcRaf ->
            BufferedOutputStream(FileOutputStream(outputFile), 64 * 1024).use { fos ->
                val riffHdr = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
                riffHdr.put("RIFF".toByteArray(Charsets.US_ASCII))
                riffHdr.putInt(0)
                riffHdr.put("FEV ".toByteArray(Charsets.US_ASCII))
                fos.write(riffHdr.array())

                fun writeSmallChunk(fourCC: String, payload: ByteArray) {
                    val hdr = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
                    hdr.put(fourCC.toByteArray(Charsets.US_ASCII))
                    hdr.putInt(payload.size)
                    fos.write(hdr.array())
                    fos.write(payload)
                    if ((payload.size and 1) != 0) fos.write(0)
                }

                fun copyFromSrcRaf(offset: Long, size: Long) {
                    srcRaf.seek(offset)
                    var remaining = size
                    while (remaining > 0L) {
                        val toRead = minOf(copyBuf.size.toLong(), remaining).toInt()
                        srcRaf.readFully(copyBuf, 0, toRead)
                        fos.write(copyBuf, 0, toRead)
                        remaining -= toRead
                    }
                }

                fun copyOriginalChunk(c: RiffChunkInfo) {
                    val hdr = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
                    hdr.put(c.fourCC.toByteArray(Charsets.US_ASCII))
                    hdr.putInt(c.size.toInt())
                    fos.write(hdr.array())
                    copyFromSrcRaf(c.dataOffset, c.size)
                    if ((c.size and 1L) != 0L) fos.write(0)
                }

                for (c in chunksBeforeSnd) {
                    if (c.fourCC == "SNDH" && !isNestedSndh && newSndhPayload != null) {
                        writeSmallChunk("SNDH", newSndhPayload)
                    } else {
                        copyOriginalChunk(c)
                    }
                }

                // Stream SND chunk(s) + all FSB5 blocks straight from disk
                fun writeBlockPayload(blockIdx: Int) {
                    if (preBlockPads[blockIdx] > 0) {
                        fos.write(zeroPad, 0, preBlockPads[blockIdx])
                    }
                    if (blockIdx == replacedBlockIndex) {
                        FileInputStream(rebuiltFsb5File).use { fis ->
                            while (true) {
                                val r = fis.read(copyBuf)
                                if (r <= 0) break
                                fos.write(copyBuf, 0, r)
                            }
                        }
                    } else {
                        val blk = bankInfo.fsb5Blocks[blockIdx]
                        copyFromSrcRaf(blk.fileOffset, blk.totalSize)
                    }
                }

                if (separateSndPerBlock) {
                    val sndHdr = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until blockCount) {
                        sndHdr.clear()
                        sndHdr.put("SND ".toByteArray(Charsets.US_ASCII))
                        sndHdr.putInt(separateSndPayloadLens[i].toInt())
                        fos.write(sndHdr.array())
                        writeBlockPayload(i)
                        if ((separateSndPayloadLens[i] and 1L) != 0L) fos.write(0)
                    }
                } else {
                    val sndHdr = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
                    sndHdr.put("SND ".toByteArray(Charsets.US_ASCII))
                    sndHdr.putInt(combinedSndPayloadLen.toInt())
                    fos.write(sndHdr.array())
                    for (i in 0 until blockCount) {
                        writeBlockPayload(i)
                    }
                    if ((combinedSndPayloadLen and 1L) != 0L) fos.write(0)
                }

                for (c in chunksAfterSnd) {
                    copyOriginalChunk(c)
                }
                fos.flush()
            }
        }

        // Patch nested SNDH in-place inside LIST/PROJ and outer RIFF size
        RandomAccessFile(outputFile, "rw").use { outRaf ->
            if (isNestedSndh && effectiveSndhChunk != null && newSndhPayload != null) {
                if (newSndhPayload.size.toLong() == effectiveSndhChunk.size &&
                    effectiveSndhChunk.dataOffset + newSndhPayload.size <= outRaf.length()
                ) {
                    outRaf.seek(effectiveSndhChunk.dataOffset)
                    outRaf.write(newSndhPayload)
                }
            }
            val riffSize = (outRaf.length() - 8L).toInt()
            val szBuf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(riffSize).array()
            outRaf.seek(4)
            outRaf.write(szBuf)
        }
    }

    internal fun buildFsb5Bytes(
        samples: List<BuiltSample>,
        mode: Fsb5Mode,
        version: Int = 1,
        originalHash: ByteArray = ByteArray(16),
        headerTailBytes: ByteArray? = null,
        rawNameTableBytes: ByteArray? = null,
        includeNames: Boolean = true
    ): ByteArray {
        val safeVersion = if (version == 0) 0 else 1
        val baseHeaderSize = if (safeVersion == 0) 64 else 60

        val dataStream = ByteArrayOutputStream()
        val dataOffsets = LongArray(samples.size)

        for (i in samples.indices) {
            // Align each sample payload to 32-byte boundary (native FMOD Studio alignment)
            while (dataStream.size() % 32 != 0) {
                dataStream.write(0)
            }
            dataOffsets[i] = dataStream.size().toLong()
            dataStream.write(samples[i].encodedBytes)
        }
        while (dataStream.size() % 32 != 0) {
            dataStream.write(0)
        }
        val sampleDataBytes = dataStream.toByteArray()

        // Build sample headers
        val shdrStream = ByteArrayOutputStream()
        val tmp8 = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        val tmp4 = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)

        for (i in samples.indices) {
            val s = samples[i]
            val freqIdx = FmodBankParser.frequencyToIndex(s.sampleRate)
            val extraChunks: List<Pair<Int, ByteArray>> = if (s.rawExtraChunks != null) {
                s.rawExtraChunks.map { it.type to it.data }
            } else {
                buildList {
                    if (s.channels > 2) {
                        add(1 to byteArrayOf(s.channels.toByte()))
                    }
                    if (freqIdx == 0) {
                        tmp4.clear()
                        tmp4.putInt(s.sampleRate)
                        add(2 to tmp4.array().copyOf())
                    }
                    if (s.loopStart != null && s.loopEnd != null && s.loopEnd <= s.numFrames) {
                        tmp8.clear()
                        tmp8.putInt(s.loopStart.toInt())
                        tmp8.putInt(s.loopEnd.toInt())
                        add(3 to tmp8.array().copyOf())
                    }
                }
            }

            val hasExtra = extraChunks.isNotEmpty()
            val twoChBit = if (s.channels == 2) 1L else 0L
            val offsetUnits = (dataOffsets[i] / 16L) and 0x0FFFFFFFL
            val sampleCountBits = s.numFrames and 0x3FFFFFFFL

            val packed = (if (hasExtra) 1L else 0L) or
                ((freqIdx.toLong() and 0x0FL) shl 1) or
                (twoChBit shl 5) or
                (offsetUnits shl 6) or
                (sampleCountBits shl 34)

            tmp8.clear()
            tmp8.putLong(packed)
            shdrStream.write(tmp8.array())

            extraChunks.forEachIndexed { idx, (type, payload) ->
                val isLast = idx == extraChunks.lastIndex
                val headerInt = (if (!isLast) 1 else 0) or
                    ((payload.size and 0x00FFFFFF) shl 1) or
                    ((type and 0x7F) shl 25)
                tmp4.clear()
                tmp4.putInt(headerInt)
                shdrStream.write(tmp4.array())
                shdrStream.write(payload)
            }
        }
        val shdrBytes = shdrStream.toByteArray()

        // Build or preserve name table, padded to 32-byte FSB5 dataStart alignment
        val rawNameBytes = if (rawNameTableBytes != null && rawNameTableBytes.isNotEmpty()) {
            rawNameTableBytes
        } else if (includeNames && samples.isNotEmpty()) {
            val headerTableSize = samples.size * 4
            val strBytesStream = ByteArrayOutputStream()
            val offsets = IntArray(samples.size)
            for (i in samples.indices) {
                offsets[i] = headerTableSize + strBytesStream.size()
                strBytesStream.write(samples[i].name.toByteArray(Charsets.UTF_8))
                strBytesStream.write(0)
            }
            val tableOut = ByteArrayOutputStream(headerTableSize + strBytesStream.size())
            for (off in offsets) {
                tmp4.clear()
                tmp4.putInt(off)
                tableOut.write(tmp4.array())
            }
            tableOut.write(strBytesStream.toByteArray())
            // Align name table to 4 bytes
            while (tableOut.size() % 4 != 0) tableOut.write(0)
            tableOut.toByteArray()
        } else {
            ByteArray(0)
        }
        val nameTableBytes = padNameTableToAlign32(baseHeaderSize, shdrBytes.size, rawNameBytes)

        // Assemble FSB5 header + sections
        val totalSize = baseHeaderSize + shdrBytes.size + nameTableBytes.size + sampleDataBytes.size
        val out = ByteArray(totalSize)
        val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("FSB5".toByteArray(Charsets.US_ASCII))
        bb.putInt(safeVersion)
        bb.putInt(samples.size)
        bb.putInt(shdrBytes.size)
        bb.putInt(nameTableBytes.size)
        bb.putInt(sampleDataBytes.size)
        bb.putInt(mode.id)
        val tailExpected = baseHeaderSize - 28
        if (headerTailBytes != null && headerTailBytes.size == tailExpected) {
            bb.put(headerTailBytes)
        } else {
            if (safeVersion == 0) {
                bb.putInt(0) // subversion
            }
            bb.put(ByteArray(8)) // zero reserved
            val hash16 = ByteArray(16)
            System.arraycopy(originalHash, 0, hash16, 0, minOf(16, originalHash.size))
            bb.put(hash16)
            bb.put(ByteArray(8)) // dummy/hash2
        }
        bb.put(shdrBytes)
        bb.put(nameTableBytes)
        bb.put(sampleDataBytes)
        return out
    }

    private fun rebuildRiffBank(
        sourceFile: File,
        bankInfo: FmodBankInfo,
        replacedBlockIndex: Int,
        rebuiltFsb5: ByteArray,
        outputFile: File
    ) {
        val sndChunk = bankInfo.chunks.firstOrNull { it.fourCC == "SND " }
            ?: error("Bank 中不存在 SND 数据块")
        val topSndhChunk = bankInfo.chunks.firstOrNull { it.fourCC == "SNDH" }
        val effectiveSndhChunk = topSndhChunk ?: bankInfo.sndhChunk
        val isNestedSndh = topSndhChunk == null && effectiveSndhChunk != null

        // Prepare every FSB5 block inside SND
        val allBlocksData = ArrayList<ByteArray>(bankInfo.fsb5Blocks.size)
        RandomAccessFile(sourceFile, "r").use { raf ->
            bankInfo.fsb5Blocks.forEachIndexed { idx, block ->
                if (idx == replacedBlockIndex) {
                    allBlocksData.add(rebuiltFsb5)
                } else {
                    val raw = ByteArray(block.totalSize.toInt())
                    raf.seek(block.fileOffset)
                    raf.readFully(raw)
                    allBlocksData.add(raw)
                }
            }
        }

        // Top-level chunks before SND (note: if SND had a stale size in a previously modded bank,
        // there are no real chunks after SND; only preserve chunks strictly before SND or genuinely valid after).
        val chunksBeforeSnd = bankInfo.chunks.filter { it.headerOffset < sndChunk.headerOffset }
        val chunksAfterSnd = if (bankInfo.fsb5Blocks.any { it.fileOffset + it.totalSize > sndChunk.dataOffset + sndChunk.size }) {
            emptyList()
        } else {
            bankInfo.chunks.filter { it.headerOffset > sndChunk.headerOffset }
        }

        // Calculate exact file offset where SND payload starts
        val hasTopRebuiltSndh = topSndhChunk != null && bankInfo.sndhMode != SndhOffsetMode.NONE
        val rebuiltSndhSize = (4 + allBlocksData.size * 8).toLong()
        var sndPayloadFileOffset = 12L
        for (c in chunksBeforeSnd) {
            val effectiveSize = if (c.fourCC == "SNDH" && hasTopRebuiltSndh) rebuiltSndhSize else c.size
            val padded = if ((effectiveSize and 1L) != 0L) effectiveSize + 1 else effectiveSize
            sndPayloadFileOffset += 8L + padded
        }
        sndPayloadFileOffset += 8L // "SND " + size

        // Build SND payload with 32-byte file alignment for each FSB5 block
        val sndPayloadStream = ByteArrayOutputStream()
        val newBlockFileOffsets = LongArray(allBlocksData.size)
        val newBlockRelOffsets = LongArray(allBlocksData.size)

        for (i in allBlocksData.indices) {
            var currentFilePos = sndPayloadFileOffset + sndPayloadStream.size()
            val rem = (currentFilePos % 32L).toInt()
            if (rem != 0) {
                val pad = 32 - rem
                sndPayloadStream.write(ByteArray(pad))
                currentFilePos += pad
            }
            newBlockFileOffsets[i] = currentFilePos
            newBlockRelOffsets[i] = sndPayloadStream.size().toLong()
            sndPayloadStream.write(allBlocksData[i])
        }
        val newSndPayload = sndPayloadStream.toByteArray()

        // Rebuild SNDH payload if present and matched
        val newSndhPayload: ByteArray? = if (effectiveSndhChunk != null && bankInfo.sndhMode != SndhOffsetMode.NONE) {
            val buf = ByteBuffer.allocate(4 + allBlocksData.size * 8).order(ByteOrder.LITTLE_ENDIAN)
            buf.putInt(bankInfo.sndhHeaderValue ?: 0)
            for (i in allBlocksData.indices) {
                val off = when (bankInfo.sndhMode) {
                    SndhOffsetMode.ABSOLUTE_FILE -> newBlockFileOffsets[i].toInt()
                    SndhOffsetMode.RELATIVE_TO_SND -> newBlockRelOffsets[i].toInt()
                    SndhOffsetMode.NONE -> 0
                }
                buf.putInt(off)
                buf.putInt(allBlocksData[i].size)
            }
            buf.array()
        } else {
            null
        }

        // Write complete RIFF file
        RandomAccessFile(sourceFile, "r").use { srcRaf ->
            FileOutputStream(outputFile).use { fos ->
                val riffHdr = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
                riffHdr.put("RIFF".toByteArray(Charsets.US_ASCII))
                riffHdr.putInt(0)
                riffHdr.put("FEV ".toByteArray(Charsets.US_ASCII))
                fos.write(riffHdr.array())

                fun writeChunk(fourCC: String, payload: ByteArray) {
                    val hdr = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
                    hdr.put(fourCC.toByteArray(Charsets.US_ASCII))
                    hdr.putInt(payload.size)
                    fos.write(hdr.array())
                    fos.write(payload)
                    if ((payload.size and 1) != 0) fos.write(0)
                }

                fun copyOriginalChunk(c: RiffChunkInfo) {
                    val hdr = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
                    hdr.put(c.fourCC.toByteArray(Charsets.US_ASCII))
                    hdr.putInt(c.size.toInt())
                    fos.write(hdr.array())
                    srcRaf.seek(c.dataOffset)
                    val buf = ByteArray(64 * 1024)
                    var remaining = c.size
                    while (remaining > 0) {
                        val toRead = minOf(buf.size.toLong(), remaining).toInt()
                        srcRaf.readFully(buf, 0, toRead)
                        fos.write(buf, 0, toRead)
                        remaining -= toRead
                    }
                    if ((c.size and 1L) != 0L) fos.write(0)
                }

                for (c in chunksBeforeSnd) {
                    if (c.fourCC == "SNDH" && !isNestedSndh && newSndhPayload != null) {
                        writeChunk("SNDH", newSndhPayload)
                    } else {
                        copyOriginalChunk(c)
                    }
                }

                writeChunk("SND ", newSndPayload)

                for (c in chunksAfterSnd) {
                    copyOriginalChunk(c)
                }
            }
        }

        // Patch nested SNDH in-place inside LIST/PROJ (same size!) and outer RIFF size
        RandomAccessFile(outputFile, "rw").use { outRaf ->
            if (isNestedSndh && effectiveSndhChunk != null && newSndhPayload != null) {
                if (newSndhPayload.size.toLong() == effectiveSndhChunk.size &&
                    effectiveSndhChunk.dataOffset + newSndhPayload.size <= outRaf.length()
                ) {
                    outRaf.seek(effectiveSndhChunk.dataOffset)
                    outRaf.write(newSndhPayload)
                }
            }
            val riffSize = (outRaf.length() - 8L).toInt()
            val szBuf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(riffSize).array()
            outRaf.seek(4)
            outRaf.write(szBuf)
        }
    }
}
