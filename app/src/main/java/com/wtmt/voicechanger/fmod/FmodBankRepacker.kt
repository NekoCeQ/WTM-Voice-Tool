package com.wtmt.voicechanger.fmod

import java.io.ByteArrayOutputStream
import java.io.File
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
    val codecMode: Fsb5Mode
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
        isCancelled: () -> Boolean = { false },
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<BankRepackResult> = runCatching {
        require(outputMode == Fsb5Mode.PCM16 || outputMode == Fsb5Mode.FADPCM) {
            "仅支持打包为 PCM16 或 FADPCM 格式"
        }
        val targetBlock = bankInfo.fsb5Blocks.getOrNull(targetBlockIndex)
            ?: error("目标 FSB5 数据块不存在: #$targetBlockIndex")

        val totalSamples = targetBlock.samples.size
        onProgress(0.03f, "正在读取原始音频数据...")

        // Pre-read all needed raw sample slices in a single sequential file pass (avoids concurrent file seeks)
        val rawSlices = arrayOfNulls<ByteArray>(totalSamples)
        if (totalSamples > 0) {
            RandomAccessFile(sourceBankFile, "r").use { raf ->
                for (i in 0 until totalSamples) {
                    val sampleInfo = targetBlock.samples[i]
                    if (replacements[sampleInfo.index] == null && sampleInfo.dataSize > 0) {
                        val absOff = targetBlock.dataFileOffset + sampleInfo.dataOffsetInFsbData
                        val len = sampleInfo.dataSize.toInt()
                        if (absOff >= 0 && len > 0 && absOff + len <= raf.length()) {
                            val buf = ByteArray(len)
                            raf.seek(absOff)
                            raf.readFully(buf)
                            rawSlices[i] = buf
                        }
                    }
                }
            }
        }

        val builtArray = arrayOfNulls<BuiltSample>(totalSamples)
        val replacedCount = AtomicInteger(0)
        val preservedCount = AtomicInteger(0)
        val silenceFallbackCount = AtomicInteger(0)
        val completedCount = AtomicInteger(0)

        fun processOne(idx: Int, session: SampleDecoderSession?) {
            if (isCancelled()) throw CancellationException("操作已终止")
            val sampleInfo = targetBlock.samples[idx]
            val customAudio = replacements[sampleInfo.index]
            val built: BuiltSample = if (customAudio != null) {
                val converted = AudioDecoder.convertFormat(
                    audio = customAudio,
                    targetSampleRate = sampleInfo.sampleRate,
                    targetChannels = sampleInfo.channels
                )
                val finalPcm = AudioLoudnessProcessor.processPcm16(converted.pcm, volumeBoost)
                val encoded = FsbAudioCodec.encodeFromPcm16(finalPcm, converted.channels, outputMode)
                replacedCount.incrementAndGet()
                BuiltSample(
                    name = sampleInfo.name,
                    sampleRate = converted.sampleRate,
                    channels = converted.channels,
                    numFrames = converted.numFrames.toLong(),
                    loopStart = sampleInfo.loopStart,
                    loopEnd = sampleInfo.loopEnd,
                    encodedBytes = encoded
                )
            } else {
                val raw = rawSlices[idx]
                if (!volumeBoost.isActive && targetBlock.mode == outputMode && raw != null) {
                    preservedCount.incrementAndGet()
                    BuiltSample(
                        name = sampleInfo.name,
                        sampleRate = sampleInfo.sampleRate,
                        channels = sampleInfo.channels,
                        numFrames = sampleInfo.numSamples,
                        loopStart = sampleInfo.loopStart,
                        loopEnd = sampleInfo.loopEnd,
                        encodedBytes = raw
                    )
                } else if (targetBlock.mode.canDecodeToPcm && raw != null) {
                    val pcm = FsbAudioCodec.decodeToPcm16(
                        rawBytes = raw,
                        mode = targetBlock.mode,
                        channels = sampleInfo.channels,
                        numFrames = sampleInfo.numSamples.toInt()
                    ).getOrThrow()
                    val finalPcm = AudioLoudnessProcessor.processPcm16(pcm, volumeBoost)
                    val encoded = FsbAudioCodec.encodeFromPcm16(finalPcm, sampleInfo.channels, outputMode)
                    preservedCount.incrementAndGet()
                    BuiltSample(
                        name = sampleInfo.name,
                        sampleRate = sampleInfo.sampleRate,
                        channels = sampleInfo.channels,
                        numFrames = (finalPcm.size / sampleInfo.channels.coerceAtLeast(1)).toLong(),
                        loopStart = sampleInfo.loopStart,
                        loopEnd = sampleInfo.loopEnd,
                        encodedBytes = encoded
                    )
                } else {
                    val decodedViaExternal = if (raw != null) {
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
                        val finalPcm = AudioLoudnessProcessor.processPcm16(converted.pcm, volumeBoost)
                        val encoded = FsbAudioCodec.encodeFromPcm16(finalPcm, converted.channels, outputMode)
                        preservedCount.incrementAndGet()
                        BuiltSample(
                            name = sampleInfo.name,
                            sampleRate = converted.sampleRate,
                            channels = converted.channels,
                            numFrames = converted.numFrames.toLong(),
                            loopStart = sampleInfo.loopStart,
                            loopEnd = sampleInfo.loopEnd,
                            encodedBytes = encoded
                        )
                    } else {
                        val ch = sampleInfo.channels.coerceAtLeast(1)
                        val silenceFrames = 256
                        val silentPcm = ShortArray(silenceFrames * ch)
                        val encoded = FsbAudioCodec.encodeFromPcm16(silentPcm, ch, outputMode)
                        silenceFallbackCount.incrementAndGet()
                        BuiltSample(
                            name = sampleInfo.name,
                            sampleRate = sampleInfo.sampleRate,
                            channels = ch,
                            numFrames = silenceFrames.toLong(),
                            loopStart = null,
                            loopEnd = null,
                            encodedBytes = encoded
                        )
                    }
                }
            }
            builtArray[idx] = built
            rawSlices[idx] = null // Free raw bytes immediately to keep RAM usage low

            val done = completedCount.incrementAndGet()
            val progressStep = maxOf(8, totalSamples / 100)
            if (done % progressStep == 0 || done == totalSamples) {
                val progress = 0.05f + 0.72f * (done.toFloat() / maxOf(1, totalSamples))
                onProgress(progress, "多核处理槽位 $done/$totalSamples: ${sampleInfo.name}")
            }
        }

        val shouldParallelize = totalSamples >= 8 &&
            (volumeBoost.isActive || externalSampleDecoderFactory != null || targetBlock.mode != outputMode)

        if (shouldParallelize) {
            val workerCount = minOf(
                6,
                Runtime.getRuntime().availableProcessors().coerceAtLeast(2),
                totalSamples
            )
            val nextIdx = AtomicInteger(0)
            val firstError = AtomicReference<Throwable?>(null)
            val pool = Executors.newFixedThreadPool(workerCount)
            try {
                val futures = (0 until workerCount).map {
                    pool.submit {
                        val session = externalSampleDecoderFactory?.invoke()
                        try {
                            while (firstError.get() == null && !isCancelled()) {
                                val idx = nextIdx.getAndIncrement()
                                if (idx >= totalSamples) break
                                processOne(idx, session)
                            }
                        } catch (t: Throwable) {
                            firstError.compareAndSet(null, t)
                        } finally {
                            runCatching { session?.close() }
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
            val session = externalSampleDecoderFactory?.invoke()
            try {
                for (i in 0 until totalSamples) {
                    if (isCancelled()) throw CancellationException("操作已终止")
                    processOne(i, session)
                }
            } finally {
                runCatching { session?.close() }
            }
        }
        if (isCancelled()) throw CancellationException("操作已终止")

        val builtSamples = ArrayList<BuiltSample>(totalSamples)
        for (i in 0 until totalSamples) {
            builtSamples.add(builtArray[i] ?: error("音轨 #$i 处理缺失"))
        }

        onProgress(0.80f, "正在组装 FSB5 容器...")
        val rebuiltFsb5 = buildFsb5Bytes(
            samples = builtSamples,
            mode = outputMode,
            version = targetBlock.version,
            originalHash = targetBlock.hashBytes,
            headerTailBytes = targetBlock.headerTailBytes.takeIf { it.isNotEmpty() },
            includeNames = targetBlock.nameTableSize > 0
        )

        onProgress(0.90f, "正在写入目标 Bank 文件...")
        outputFile.parentFile?.mkdirs()

        if (!bankInfo.isRiffFev) {
            FileOutputStream(outputFile).use { it.write(rebuiltFsb5) }
        } else {
            rebuildRiffBank(
                sourceFile = sourceBankFile,
                bankInfo = bankInfo,
                replacedBlockIndex = targetBlockIndex,
                rebuiltFsb5 = rebuiltFsb5,
                outputFile = outputFile
            )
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
        isCancelled: () -> Boolean = { false },
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<Int> = runCatching {
        val initialInfo = FmodBankParser.parse(sourceBankFile).getOrThrow()
        val blockIndices = initialInfo.fsb5Blocks.indices.filter {
            initialInfo.fsb5Blocks[it].samples.isNotEmpty()
        }
        if (blockIndices.isEmpty()) {
            outputFile.parentFile?.mkdirs()
            sourceBankFile.copyTo(outputFile, overwrite = true)
            return@runCatching 0
        }

        var currentInput = sourceBankFile
        var currentInfo = initialInfo
        var totalTracks = 0
        val tempFiles = mutableListOf<File>()

        try {
            blockIndices.forEachIndexed { pos, blkIdx ->
                if (isCancelled()) throw CancellationException("操作已终止")
                val isLast = pos == blockIndices.lastIndex
                val stepOut = if (isLast) {
                    outputFile
                } else {
                    File(outputFile.parentFile, ".tmp_blk_${pos}_${System.nanoTime()}.bank").also {
                        tempFiles.add(it)
                    }
                }
                val baseP = pos.toFloat() / blockIndices.size
                val span = 1f / blockIndices.size

                val res = repackBank(
                    sourceBankFile = currentInput,
                    bankInfo = currentInfo,
                    targetBlockIndex = blkIdx,
                    replacements = emptyMap(),
                    outputMode = outputMode,
                    outputFile = stepOut,
                    volumeBoost = volumeBoost,
                    externalSampleDecoder = externalSampleDecoder,
                    externalSampleDecoderFactory = externalSampleDecoderFactory,
                    isCancelled = isCancelled,
                    onProgress = { subP, subMsg ->
                        onProgress(baseP + span * subP, subMsg)
                    }
                ).getOrThrow()

                totalTracks += res.preservedCount
                if (!isLast) {
                    currentInput = stepOut
                    currentInfo = FmodBankParser.parse(currentInput).getOrThrow()
                }
            }
        } finally {
            tempFiles.forEach { runCatching { it.delete() } }
        }
        totalTracks
    }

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
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<BankTransplantResult> = runCatching {
        onProgress(0.05f, "正在解析手游模板与 PC 语音包结构...")
        val mobileInfo = FmodBankParser.parse(mobileTemplateFile).getOrThrow()
        val pcInfo = FmodBankParser.parse(pcSourceFile).getOrThrow()

        val mobileBlock = mobileInfo.fsb5Blocks.firstOrNull()
            ?: error("手游模板 Bank 中未找到 FSB5 音频容器: ${mobileTemplateFile.name}")
        require(pcInfo.fsb5Blocks.isNotEmpty()) {
            "PC 源 Bank 中未找到 FSB5 音频容器: ${pcSourceFile.name}"
        }

        // Index all PC samples by lowercase sample name (keep first occurrence for duplicated PC entries)
        val pcSampleMap = LinkedHashMap<String, Pair<Fsb5ContainerInfo, Fsb5SampleInfo>>()
        for (block in pcInfo.fsb5Blocks) {
            for (s in block.samples) {
                val key = s.name.trim().lowercase()
                if (key.isNotEmpty() && key !in pcSampleMap) {
                    pcSampleMap[key] = block to s
                }
            }
        }

        val totalSlots = mobileBlock.samples.size
        val builtSamples = ArrayList<BuiltSample>(totalSlots)
        var matchedCount = 0
        var preservedCount = 0

        RandomAccessFile(mobileTemplateFile, "r").use { mobRaf ->
            RandomAccessFile(pcSourceFile, "r").use { pcRaf ->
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

                mobileBlock.samples.forEachIndexed { idx, mobSample ->
                    if (idx % 24 == 0) {
                        val p = 0.10f + 0.65f * (idx.toFloat() / maxOf(1, totalSlots))
                        onProgress(p, "无损移植音轨 ${idx + 1}/$totalSlots...")
                    }

                    val pcMatch = pcSampleMap[mobSample.name.trim().lowercase()]
                    if (pcMatch != null && pcMatch.first.mode == mobileBlock.mode && pcMatch.second.dataSize > 0L) {
                        val (pcBlock, pcSample) = pcMatch
                        val rawAudio = readSlice(pcRaf, pcBlock, pcSample)
                        builtSamples.add(
                            BuiltSample(
                                name = mobSample.name,
                                sampleRate = pcSample.sampleRate,
                                channels = pcSample.channels,
                                numFrames = pcSample.numSamples,
                                loopStart = pcSample.loopStart,
                                loopEnd = pcSample.loopEnd,
                                encodedBytes = rawAudio,
                                rawExtraChunks = pcSample.rawExtraChunks
                            )
                        )
                        matchedCount++
                    } else if (pcMatch != null &&
                        pcMatch.first.mode.canDecodeToPcm &&
                        (mobileBlock.mode == Fsb5Mode.PCM16 || mobileBlock.mode == Fsb5Mode.FADPCM) &&
                        pcMatch.second.dataSize > 0L
                    ) {
                        val (pcBlock, pcSample) = pcMatch
                        val rawAudio = readSlice(pcRaf, pcBlock, pcSample)
                        val pcm = FsbAudioCodec.decodeToPcm16(
                            rawBytes = rawAudio,
                            mode = pcBlock.mode,
                            channels = pcSample.channels,
                            numFrames = pcSample.numSamples.toInt()
                        ).getOrThrow()
                        val reencoded = FsbAudioCodec.encodeFromPcm16(pcm, pcSample.channels, mobileBlock.mode)
                        builtSamples.add(
                            BuiltSample(
                                name = mobSample.name,
                                sampleRate = pcSample.sampleRate,
                                channels = pcSample.channels,
                                numFrames = (pcm.size / pcSample.channels.coerceAtLeast(1)).toLong(),
                                loopStart = pcSample.loopStart,
                                loopEnd = pcSample.loopEnd,
                                encodedBytes = reencoded
                            )
                        )
                        matchedCount++
                    } else {
                        val rawAudio = readSlice(mobRaf, mobileBlock, mobSample)
                        builtSamples.add(
                            BuiltSample(
                                name = mobSample.name,
                                sampleRate = mobSample.sampleRate,
                                channels = mobSample.channels,
                                numFrames = mobSample.numSamples,
                                loopStart = mobSample.loopStart,
                                loopEnd = mobSample.loopEnd,
                                encodedBytes = rawAudio,
                                rawExtraChunks = mobSample.rawExtraChunks
                            )
                        )
                        preservedCount++
                    }
                }
            }
        }

        onProgress(0.80f, "正在重建手游 FSB5 容器（已匹配 $matchedCount/$totalSlots 条）...")
        val rebuiltFsb5 = buildFsb5Bytes(
            samples = builtSamples,
            mode = mobileBlock.mode,
            version = mobileBlock.version,
            originalHash = mobileBlock.hashBytes,
            headerTailBytes = mobileBlock.headerTailBytes.takeIf { it.isNotEmpty() },
            rawNameTableBytes = mobileBlock.rawNameTableBytes.takeIf { it.isNotEmpty() },
            includeNames = mobileBlock.nameTableSize > 0
        )

        onProgress(0.90f, "正在封装手游 Bank 元数据与 SNDH 索引...")
        outputFile.parentFile?.mkdirs()
        if (!mobileInfo.isRiffFev) {
            FileOutputStream(outputFile).use { it.write(rebuiltFsb5) }
        } else {
            rebuildRiffBank(
                sourceFile = mobileTemplateFile,
                bankInfo = mobileInfo,
                replacedBlockIndex = 0,
                rebuiltFsb5 = rebuiltFsb5,
                outputFile = outputFile
            )
        }

        onProgress(1.0f, "移植完成（$matchedCount/$totalSlots 条音轨已替换）")
        BankTransplantResult(
            outputFile = outputFile,
            matchedCount = matchedCount,
            preservedOriginalCount = preservedCount,
            totalMobileSlots = totalSlots,
            codecMode = mobileBlock.mode
        )
    }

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

        // Build or preserve name table
        val nameTableBytes = if (rawNameTableBytes != null && rawNameTableBytes.isNotEmpty()) {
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
