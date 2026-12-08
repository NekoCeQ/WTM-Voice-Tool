package com.wtmt.voicechanger.fmod

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

object FmodBankParser {

    private val FREQ_TABLE = intArrayOf(
        0, 8000, 11000, 11025, 16000, 22050, 24000, 32000, 44100, 48000, 96000
    )

    fun frequencyToIndex(sampleRate: Int): Int {
        for (i in 1 until FREQ_TABLE.size) {
            if (FREQ_TABLE[i] == sampleRate) return i
        }
        return 0
    }

    fun indexToFrequency(index: Int): Int {
        return if (index in FREQ_TABLE.indices && FREQ_TABLE[index] > 0) {
            FREQ_TABLE[index]
        } else {
            44100
        }
    }

    fun parse(file: File): Result<FmodBankInfo> = runCatching {
        require(file.exists() && file.isFile) { "文件不存在: ${file.absolutePath}" }
        RandomAccessFile(file, "r").use { raf ->
            parseRandomAccess(raf, file.name, file.length())
        }
    }

    fun extractSampleRawBytes(file: File, container: Fsb5ContainerInfo, sample: Fsb5SampleInfo): Result<ByteArray> =
        runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val absOffset = container.dataFileOffset + sample.dataOffsetInFsbData
                require(absOffset >= 0 && absOffset + sample.dataSize <= raf.length()) {
                    "样本偏移越界: offset=$absOffset size=${sample.dataSize} fileLen=${raf.length()}"
                }
                val bytes = ByteArray(sample.dataSize.toInt())
                raf.seek(absOffset)
                raf.readFully(bytes)
                bytes
            }
        }

    private fun parseRandomAccess(raf: RandomAccessFile, fileName: String, fileSize: Long): FmodBankInfo {
        if (fileSize < 12) {
            return FmodBankInfo(
                fileName = fileName,
                fileSize = fileSize,
                isRiffFev = false,
                fmodVersion = null,
                compatVersion = null,
                chunks = emptyList(),
                sndhMode = SndhOffsetMode.NONE,
                sndhHeaderValue = null,
                sndhEntries = emptyList(),
                fsb5Blocks = emptyList()
            )
        }

        val header12 = ByteArray(12)
        raf.seek(0)
        raf.readFully(header12)
        val magic = String(header12, 0, 4, Charsets.US_ASCII)

        if (magic == "FSB5") {
            val block = parseFsb5At(raf, 0L, fileSize, 0)
            return FmodBankInfo(
                fileName = fileName,
                fileSize = fileSize,
                isRiffFev = false,
                fmodVersion = null,
                compatVersion = null,
                chunks = emptyList(),
                sndhMode = SndhOffsetMode.NONE,
                sndhHeaderValue = null,
                sndhEntries = emptyList(),
                fsb5Blocks = listOfNotNull(block)
            )
        }

        val formType = String(header12, 8, 4, Charsets.US_ASCII)
        if (magic != "RIFF" || formType != "FEV ") {
            return FmodBankInfo(
                fileName = fileName,
                fileSize = fileSize,
                isRiffFev = false,
                fmodVersion = null,
                compatVersion = null,
                chunks = emptyList(),
                sndhMode = SndhOffsetMode.NONE,
                sndhHeaderValue = null,
                sndhEntries = emptyList(),
                fsb5Blocks = emptyList()
            )
        }

        val chunks = mutableListOf<RiffChunkInfo>()
        var pos = 12L
        var fmodVersion: Int? = null
        var compatVersion: Int? = null

        val chunkHdr = ByteArray(8)
        while (pos + 8 <= fileSize) {
            raf.seek(pos)
            raf.readFully(chunkHdr)
            val fourCC = String(chunkHdr, 0, 4, Charsets.US_ASCII)
            val size = readU32Le(chunkHdr, 4)
            val dataOffset = pos + 8
            if (dataOffset > fileSize) break
            val clampedSize = size.coerceAtMost(fileSize - dataOffset)
            chunks.add(RiffChunkInfo(fourCC, pos, dataOffset, clampedSize))

            if (fourCC == "FMT " && clampedSize >= 8) {
                val fmtBytes = ByteArray(8)
                raf.seek(dataOffset)
                raf.readFully(fmtBytes)
                fmodVersion = readI32Le(fmtBytes, 0)
                compatVersion = readI32Le(fmtBytes, 4)
            }

            // RIFF chunks are padded to 2-byte alignment
            val paddedSize = if ((clampedSize and 1L) != 0L) clampedSize + 1 else clampedSize
            pos = dataOffset + paddedSize
        }

        val sndhChunk = chunks.firstOrNull { it.fourCC == "SNDH" }
        val sndChunk = chunks.firstOrNull { it.fourCC == "SND " }

        var sndhMode = SndhOffsetMode.NONE
        var sndhHeaderVal: Int? = null
        val sndhEntries = mutableListOf<SndhEntry>()
        val fsbBlocks = mutableListOf<Fsb5ContainerInfo>()

        if (sndhChunk != null && sndhChunk.size >= 12) {
            val sndhBytes = ByteArray(sndhChunk.size.toInt())
            raf.seek(sndhChunk.dataOffset)
            raf.readFully(sndhBytes)
            sndhHeaderVal = readI32Le(sndhBytes, 0)
            var off = 4
            while (off + 8 <= sndhBytes.size) {
                val entryOffset = readU32Le(sndhBytes, off)
                val entrySize = readU32Le(sndhBytes, off + 4)
                if (entrySize > 0) {
                    sndhEntries.add(SndhEntry(entryOffset, entrySize))
                }
                off += 8
            }

            // Detect whether SNDH offsets are absolute file offsets or relative to SND chunk data
            if (sndhEntries.isNotEmpty()) {
                val first = sndhEntries.first()
                when {
                    isFsb5MagicAt(raf, first.offset, fileSize) -> {
                        sndhMode = SndhOffsetMode.ABSOLUTE_FILE
                        sndhEntries.forEachIndexed { idx, entry ->
                            parseFsb5At(raf, entry.offset, fileSize, idx)?.let { fsbBlocks.add(it) }
                        }
                    }
                    sndChunk != null && isFsb5MagicAt(raf, sndChunk.dataOffset + first.offset, fileSize) -> {
                        sndhMode = SndhOffsetMode.RELATIVE_TO_SND
                        sndhEntries.forEachIndexed { idx, entry ->
                            parseFsb5At(raf, sndChunk.dataOffset + entry.offset, fileSize, idx)?.let {
                                fsbBlocks.add(it)
                            }
                        }
                    }
                }
            }
        }

        // Fallback: scan SND chunk for embedded FSB5 containers if SNDH absent or didn't match
        if (fsbBlocks.isEmpty() && sndChunk != null && sndChunk.size >= 60) {
            val scanStart = sndChunk.dataOffset
            val scanEnd = sndChunk.dataOffset + sndChunk.size
            val found = scanForFsb5Blocks(raf, scanStart, scanEnd, fileSize)
            fsbBlocks.addAll(found)
        }

        return FmodBankInfo(
            fileName = fileName,
            fileSize = fileSize,
            isRiffFev = true,
            fmodVersion = fmodVersion,
            compatVersion = compatVersion,
            chunks = chunks,
            sndhMode = sndhMode,
            sndhHeaderValue = sndhHeaderVal,
            sndhEntries = sndhEntries,
            fsb5Blocks = fsbBlocks
        )
    }

    private fun isFsb5MagicAt(raf: RandomAccessFile, offset: Long, fileSize: Long): Boolean {
        if (offset < 0 || offset + 4 > fileSize) return false
        val b = ByteArray(4)
        raf.seek(offset)
        raf.readFully(b)
        return b[0] == 'F'.code.toByte() &&
            b[1] == 'S'.code.toByte() &&
            b[2] == 'B'.code.toByte() &&
            b[3] == '5'.code.toByte()
    }

    private fun scanForFsb5Blocks(
        raf: RandomAccessFile,
        startOffset: Long,
        endOffset: Long,
        fileSize: Long
    ): List<Fsb5ContainerInfo> {
        val result = mutableListOf<Fsb5ContainerInfo>()
        val buf = ByteArray(64 * 1024)
        var pos = startOffset
        var blockIdx = 0

        while (pos + 60 <= endOffset) {
            val toRead = minOf(buf.size.toLong(), endOffset - pos).toInt()
            raf.seek(pos)
            raf.readFully(buf, 0, toRead)

            var foundAt: Long? = null
            var i = 0
            while (i + 4 <= toRead) {
                if (buf[i] == 'F'.code.toByte() &&
                    buf[i + 1] == 'S'.code.toByte() &&
                    buf[i + 2] == 'B'.code.toByte() &&
                    buf[i + 3] == '5'.code.toByte()
                ) {
                    val candidate = pos + i
                    val parsed = parseFsb5At(raf, candidate, fileSize, blockIdx)
                    if (parsed != null) {
                        result.add(parsed)
                        blockIdx++
                        foundAt = candidate + parsed.totalSize
                        break
                    }
                }
                i++
            }

            if (foundAt != null) {
                pos = foundAt
            } else {
                pos += maxOf(1, toRead - 3)
            }
        }
        return result
    }

    private fun parseFsb5At(
        raf: RandomAccessFile,
        offset: Long,
        fileSize: Long,
        blockIndex: Int
    ): Fsb5ContainerInfo? {
        if (offset < 0 || offset + 60 > fileSize) return null
        val hdr = ByteArray(64)
        val avail = minOf(64L, fileSize - offset).toInt()
        raf.seek(offset)
        raf.readFully(hdr, 0, avail)

        if (hdr[0] != 'F'.code.toByte() ||
            hdr[1] != 'S'.code.toByte() ||
            hdr[2] != 'B'.code.toByte() ||
            hdr[3] != '5'.code.toByte()
        ) return null

        val version = readI32Le(hdr, 4)
        if (version != 0 && version != 1) return null
        val baseHeaderSize = if (version == 0) 64 else 60
        if (offset + baseHeaderSize > fileSize) return null

        val numSamples = readI32Le(hdr, 8)
        val shdrSize = readU32Le(hdr, 12)
        val nameTableSize = readU32Le(hdr, 16)
        val dataSize = readU32Le(hdr, 20)
        val modeId = readI32Le(hdr, 24)

        if (numSamples < 0 || numSamples > 100_000) return null
        val totalSize = baseHeaderSize.toLong() + shdrSize + nameTableSize + dataSize
        if (totalSize <= baseHeaderSize || offset + totalSize > fileSize) return null

        val hashOffset = if (version == 0) 40 else 36
        val hashBytes = hdr.copyOfRange(hashOffset, hashOffset + 16)

        val shdrBytes = ByteArray(shdrSize.toInt())
        if (shdrSize > 0) {
            raf.seek(offset + baseHeaderSize)
            raf.readFully(shdrBytes)
        }

        val nameBytes = ByteArray(nameTableSize.toInt())
        if (nameTableSize > 0) {
            raf.seek(offset + baseHeaderSize + shdrSize)
            raf.readFully(nameBytes)
        }

        val names = parseNameTable(nameBytes, numSamples)
        val rawSamples = mutableListOf<RawSampleMeta>()
        val shdrBuf = ByteBuffer.wrap(shdrBytes).order(ByteOrder.LITTLE_ENDIAN)

        for (i in 0 until numSamples) {
            if (shdrBuf.remaining() < 8) break
            val packed = shdrBuf.long
            val hasExtra = (packed and 1L) != 0L
            val freqIdx = ((packed ushr 1) and 0x0FL).toInt()
            var sampleRate = indexToFrequency(freqIdx)
            var channels = if (((packed ushr 5) and 1L) != 0L) 2 else 1
            val dataOffset = ((packed ushr 6) and 0x0FFFFFFFL) * 16L
            val sampleCount = (packed ushr 34) and 0x3FFFFFFFL
            var loopStart: Long? = null
            var loopEnd: Long? = null

            if (hasExtra) {
                var nextChunk = true
                while (nextChunk && shdrBuf.remaining() >= 4) {
                    val chunkVal = shdrBuf.int
                    nextChunk = (chunkVal and 1) != 0
                    val chunkSize = (chunkVal ushr 1) and 0x00FFFFFF
                    val chunkType = (chunkVal ushr 25) and 0x7F
                    if (chunkSize < 0 || shdrBuf.remaining() < chunkSize) {
                        shdrBuf.position(shdrBuf.limit())
                        break
                    }
                    val startPos = shdrBuf.position()
                    when (chunkType) {
                        1 -> if (chunkSize >= 1) {
                            channels = shdrBuf.get().toInt() and 0xFF
                        }
                        2 -> if (chunkSize >= 4) {
                            sampleRate = shdrBuf.int
                        }
                        3 -> if (chunkSize >= 8) {
                            loopStart = shdrBuf.int.toLong() and 0xFFFFFFFFL
                            loopEnd = shdrBuf.int.toLong() and 0xFFFFFFFFL
                        }
                    }
                    shdrBuf.position(startPos + chunkSize)
                }
            }

            rawSamples.add(
                RawSampleMeta(
                    index = i,
                    name = names.getOrNull(i).orEmpty().ifBlank { "track_${"%03d".format(i + 1)}" },
                    sampleRate = sampleRate,
                    channels = channels.coerceAtLeast(1),
                    numSamples = sampleCount,
                    dataOffset = dataOffset,
                    loopStart = loopStart,
                    loopEnd = loopEnd
                )
            )
        }

        val samples = rawSamples.mapIndexed { idx, meta ->
            val nextOffset = if (idx + 1 < rawSamples.size) {
                rawSamples[idx + 1].dataOffset
            } else {
                dataSize
            }
            val size = (nextOffset - meta.dataOffset).coerceAtLeast(0L)
            Fsb5SampleInfo(
                index = meta.index,
                name = meta.name,
                sampleRate = meta.sampleRate,
                channels = meta.channels,
                numSamples = meta.numSamples,
                dataOffsetInFsbData = meta.dataOffset,
                dataSize = size,
                loopStart = meta.loopStart,
                loopEnd = meta.loopEnd
            )
        }

        return Fsb5ContainerInfo(
            blockIndex = blockIndex,
            fileOffset = offset,
            totalSize = totalSize,
            version = version,
            baseHeaderSize = baseHeaderSize,
            mode = Fsb5Mode.fromId(modeId),
            numSamples = numSamples,
            sampleHeaderSize = shdrSize,
            nameTableSize = nameTableSize,
            dataSize = dataSize,
            dataFileOffset = offset + baseHeaderSize + shdrSize + nameTableSize,
            hashBytes = hashBytes,
            samples = samples
        )
    }

    private fun parseNameTable(nameBytes: ByteArray, numSamples: Int): List<String> {
        if (nameBytes.isEmpty() || numSamples <= 0 || nameBytes.size < numSamples * 4) {
            return emptyList()
        }
        val names = ArrayList<String>(numSamples)
        for (i in 0 until numSamples) {
            val strOffset = readU32Le(nameBytes, i * 4).toInt()
            if (strOffset < 0 || strOffset >= nameBytes.size) {
                names.add("")
                continue
            }
            var end = strOffset
            while (end < nameBytes.size && nameBytes[end] != 0.toByte()) {
                end++
            }
            names.add(String(nameBytes, strOffset, end - strOffset, Charsets.UTF_8))
        }
        return names
    }

    private data class RawSampleMeta(
        val index: Int,
        val name: String,
        val sampleRate: Int,
        val channels: Int,
        val numSamples: Long,
        val dataOffset: Long,
        val loopStart: Long?,
        val loopEnd: Long?
    )

    private fun readI32Le(b: ByteArray, offset: Int): Int {
        return (b[offset].toInt() and 0xFF) or
            ((b[offset + 1].toInt() and 0xFF) shl 8) or
            ((b[offset + 2].toInt() and 0xFF) shl 16) or
            ((b[offset + 3].toInt() and 0xFF) shl 24)
    }

    private fun readU32Le(b: ByteArray, offset: Int): Long {
        return readI32Le(b, offset).toLong() and 0xFFFFFFFFL
    }
}
