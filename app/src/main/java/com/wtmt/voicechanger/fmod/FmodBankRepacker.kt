package com.wtmt.voicechanger.fmod

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class BankRepackResult(
    val outputFile: File,
    val replacedCount: Int,
    val preservedCount: Int,
    val silenceFallbackCount: Int,
    val outputMode: Fsb5Mode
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
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<BankRepackResult> = runCatching {
        require(outputMode == Fsb5Mode.PCM16 || outputMode == Fsb5Mode.FADPCM) {
            "仅支持打包为 PCM16 或 FADPCM 格式"
        }
        val targetBlock = bankInfo.fsb5Blocks.getOrNull(targetBlockIndex)
            ?: error("目标 FSB5 数据块不存在: #$targetBlockIndex")

        onProgress(0.05f, "正在编码替换音轨...")

        var replacedCount = 0
        var preservedCount = 0
        var silenceFallbackCount = 0

        val builtSamples = ArrayList<BuiltSample>(targetBlock.samples.size)

        targetBlock.samples.forEachIndexed { idx, sampleInfo ->
            val progress = 0.05f + 0.70f * (idx.toFloat() / maxOf(1, targetBlock.samples.size))
            if (idx % 8 == 0) {
                onProgress(progress, "处理槽位 ${idx + 1}/${targetBlock.samples.size}: ${sampleInfo.name}")
            }

            val customAudio = replacements[sampleInfo.index]
            if (customAudio != null) {
                val converted = AudioDecoder.convertFormat(
                    audio = customAudio,
                    targetSampleRate = sampleInfo.sampleRate,
                    targetChannels = sampleInfo.channels
                )
                val encoded = FsbAudioCodec.encodeFromPcm16(converted.pcm, converted.channels, outputMode)
                builtSamples.add(
                    BuiltSample(
                        name = sampleInfo.name,
                        sampleRate = converted.sampleRate,
                        channels = converted.channels,
                        numFrames = converted.numFrames.toLong(),
                        loopStart = sampleInfo.loopStart,
                        loopEnd = sampleInfo.loopEnd,
                        encodedBytes = encoded
                    )
                )
                replacedCount++
            } else {
                // Keep original audio when possible
                if (targetBlock.mode == outputMode && sampleInfo.dataSize > 0) {
                    val raw = FmodBankParser.extractSampleRawBytes(sourceBankFile, targetBlock, sampleInfo)
                        .getOrThrow()
                    builtSamples.add(
                        BuiltSample(
                            name = sampleInfo.name,
                            sampleRate = sampleInfo.sampleRate,
                            channels = sampleInfo.channels,
                            numFrames = sampleInfo.numSamples,
                            loopStart = sampleInfo.loopStart,
                            loopEnd = sampleInfo.loopEnd,
                            encodedBytes = raw
                        )
                    )
                    preservedCount++
                } else if (targetBlock.mode.canDecodeToPcm && sampleInfo.dataSize > 0) {
                    val raw = FmodBankParser.extractSampleRawBytes(sourceBankFile, targetBlock, sampleInfo)
                        .getOrThrow()
                    val pcm = FsbAudioCodec.decodeToPcm16(
                        rawBytes = raw,
                        mode = targetBlock.mode,
                        channels = sampleInfo.channels,
                        numFrames = sampleInfo.numSamples.toInt()
                    ).getOrThrow()
                    val encoded = FsbAudioCodec.encodeFromPcm16(pcm, sampleInfo.channels, outputMode)
                    builtSamples.add(
                        BuiltSample(
                            name = sampleInfo.name,
                            sampleRate = sampleInfo.sampleRate,
                            channels = sampleInfo.channels,
                            numFrames = (pcm.size / sampleInfo.channels.coerceAtLeast(1)).toLong(),
                            loopStart = sampleInfo.loopStart,
                            loopEnd = sampleInfo.loopEnd,
                            encodedBytes = encoded
                        )
                    )
                    preservedCount++
                } else {
                    // Fallback for Vorbis/Opus unreplaced slots when rebuilding whole container
                    val ch = sampleInfo.channels.coerceAtLeast(1)
                    val silenceFrames = 256
                    val silentPcm = ShortArray(silenceFrames * ch)
                    val encoded = FsbAudioCodec.encodeFromPcm16(silentPcm, ch, outputMode)
                    builtSamples.add(
                        BuiltSample(
                            name = sampleInfo.name,
                            sampleRate = sampleInfo.sampleRate,
                            channels = ch,
                            numFrames = silenceFrames.toLong(),
                            loopStart = null,
                            loopEnd = null,
                            encodedBytes = encoded
                        )
                    )
                    silenceFallbackCount++
                }
            }
        }

        onProgress(0.80f, "正在组装 FSB5 容器...")
        val rebuiltFsb5 = buildFsb5Bytes(
            samples = builtSamples,
            mode = outputMode,
            version = targetBlock.version,
            originalHash = targetBlock.hashBytes,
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
            replacedCount = replacedCount,
            preservedCount = preservedCount,
            silenceFallbackCount = silenceFallbackCount,
            outputMode = outputMode
        )
    }

    internal data class BuiltSample(
        val name: String,
        val sampleRate: Int,
        val channels: Int,
        val numFrames: Long,
        val loopStart: Long?,
        val loopEnd: Long?,
        val encodedBytes: ByteArray
    )

    internal fun buildFsb5Bytes(
        samples: List<BuiltSample>,
        mode: Fsb5Mode,
        version: Int = 1,
        originalHash: ByteArray = ByteArray(16),
        includeNames: Boolean = true
    ): ByteArray {
        val safeVersion = if (version == 0) 0 else 1
        val baseHeaderSize = if (safeVersion == 0) 64 else 60

        val dataStream = ByteArrayOutputStream()
        val dataOffsets = LongArray(samples.size)

        for (i in samples.indices) {
            // Align each sample payload to 16-byte boundary
            while (dataStream.size() % 16 != 0) {
                dataStream.write(0)
            }
            dataOffsets[i] = dataStream.size().toLong()
            dataStream.write(samples[i].encodedBytes)
        }
        while (dataStream.size() % 16 != 0) {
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
            val extraChunks = mutableListOf<Pair<Int, ByteArray>>()

            if (s.channels > 2) {
                extraChunks.add(1 to byteArrayOf(s.channels.toByte()))
            }
            if (freqIdx == 0) {
                tmp4.clear()
                tmp4.putInt(s.sampleRate)
                extraChunks.add(2 to tmp4.array().copyOf())
            }
            if (s.loopStart != null && s.loopEnd != null && s.loopEnd <= s.numFrames) {
                tmp8.clear()
                tmp8.putInt(s.loopStart.toInt())
                tmp8.putInt(s.loopEnd.toInt())
                extraChunks.add(3 to tmp8.array().copyOf())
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

        // Build name table
        val nameTableBytes = if (includeNames && samples.isNotEmpty()) {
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
        if (safeVersion == 0) {
            bb.putInt(0) // subversion
        }
        bb.put(ByteArray(8)) // zero reserved
        val hash16 = ByteArray(16)
        System.arraycopy(originalHash, 0, hash16, 0, minOf(16, originalHash.size))
        bb.put(hash16)
        bb.put(ByteArray(8)) // dummy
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
        val sndhChunk = bankInfo.chunks.firstOrNull { it.fourCC == "SNDH" }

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

        // Assemble pre-SND chunks, SNDH (if present), SND chunk, and post-SND chunks
        // Note: We compute exact file position of SND chunk data to align FSB5 blocks to 32-byte boundaries
        val chunksBeforeSnd = bankInfo.chunks.filter { it.headerOffset < sndChunk.headerOffset }
        val chunksAfterSnd = bankInfo.chunks.filter { it.headerOffset > sndChunk.headerOffset }

        // Calculate exact file offset where SND payload starts (12 bytes RIFF+size+FEV + all chunks before SND + 8 bytes SND header)
        val hasRebuiltSndh = sndhChunk != null && bankInfo.sndhMode != SndhOffsetMode.NONE
        val rebuiltSndhSize = (4 + allBlocksData.size * 8).toLong()
        var sndPayloadFileOffset = 12L
        for (c in chunksBeforeSnd) {
            val effectiveSize = if (c.fourCC == "SNDH" && hasRebuiltSndh) rebuiltSndhSize else c.size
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
        val newSndhPayload: ByteArray? = if (sndhChunk != null && bankInfo.sndhMode != SndhOffsetMode.NONE) {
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
                // Placeholder 12-byte RIFF header (size patched at end)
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
                    if (c.fourCC == "SNDH" && newSndhPayload != null) {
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

        // Patch outer RIFF size (totalFileSize - 8)
        RandomAccessFile(outputFile, "rw").use { outRaf ->
            val riffSize = (outRaf.length() - 8L).toInt()
            val szBuf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(riffSize).array()
            outRaf.seek(4)
            outRaf.write(szBuf)
        }
    }
}
