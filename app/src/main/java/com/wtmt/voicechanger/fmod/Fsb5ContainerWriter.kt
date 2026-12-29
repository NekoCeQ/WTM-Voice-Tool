package com.wtmt.voicechanger.fmod

import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * FSB5 / RIFF-FEV container serialization extracted from [FmodBankRepacker].
 *
 * Owns sample header assembly, name table alignment, magic/hash tails and streaming disk
 * writes so the repacker stays focused on the audio processing pipeline.
 */
internal object Fsb5ContainerWriter {

    private fun padNameTableToAlign32(baseHeaderSize: Int, shdrSize: Int, nameTable: ByteArray): ByteArray {
        if (nameTable.isEmpty()) return nameTable
        val total = baseHeaderSize + shdrSize + nameTable.size
        val rem = total % 32
        if (rem == 0) return nameTable
        return nameTable.copyOf(nameTable.size + (32 - rem))
    }

    /**
     * Streams a complete FSB5 container directly to [outputFile] by reading encoded sample payloads
     * from [spoolFile] in 64 KB chunks — keeping Java heap usage under ~200 KB even for 300+ MB banks.
     */
    fun writeFsb5ToFile(
        samples: List<FmodBankRepacker.SpooledSample>,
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
    fun rebuildRiffBankFromFile(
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
                if (newSndhPayload.size.toLong() > effectiveSndhChunk.size) {
                    error("嵌套 SNDH 索引块超出原块容量 (${newSndhPayload.size} > ${effectiveSndhChunk.size})")
                }
                if (effectiveSndhChunk.dataOffset + effectiveSndhChunk.size <= outRaf.length()) {
                    outRaf.seek(effectiveSndhChunk.dataOffset)
                    outRaf.write(newSndhPayload)
                    val padLen = (effectiveSndhChunk.size - newSndhPayload.size.toLong()).toInt()
                    if (padLen > 0) {
                        outRaf.write(ByteArray(padLen))
                    }
                }
            }
            val riffSize = (outRaf.length() - 8L).toInt()
            val szBuf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(riffSize).array()
            outRaf.seek(4)
            outRaf.write(szBuf)
        }
    }

    fun buildFsb5Bytes(
        samples: List<FmodBankRepacker.BuiltSample>,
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
}
