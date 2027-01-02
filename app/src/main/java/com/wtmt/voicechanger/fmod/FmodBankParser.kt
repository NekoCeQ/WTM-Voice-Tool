package com.wtmt.voicechanger.fmod

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

object FmodBankParser {

    private const val MAX_SNDH_CHUNK_BYTES = 4L * 1024L * 1024L
    private const val MAX_FSB5_SHDR_BYTES = 32L * 1024L * 1024L
    private const val MAX_FSB5_NAME_TABLE_BYTES = 32L * 1024L * 1024L
    const val MAX_SINGLE_SAMPLE_BYTES: Long = 64L * 1024L * 1024L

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
            require(sample.dataSize in 0L..MAX_SINGLE_SAMPLE_BYTES) {
                "样本大小异常或超过安全上限 (${sample.dataSize} B)"
            }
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
        var sndChunkDeclaredOverflow = false

        val chunkHdr = ByteArray(8)
        while (pos + 8 <= fileSize) {
            raf.seek(pos)
            raf.readFully(chunkHdr)
            val fourCC = String(chunkHdr, 0, 4, Charsets.US_ASCII)
            val size = readU32Le(chunkHdr, 4)
            val dataOffset = pos + 8
            if (dataOffset > fileSize) break
            if (fourCC == "SND " && dataOffset + size > fileSize) {
                sndChunkDeclaredOverflow = true
            }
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
            ?: findNestedChunk(raf, chunks, "SNDH", fileSize)
        val sndChunk = chunks.firstOrNull { it.fourCC == "SND " }

        var sndhMode = SndhOffsetMode.NONE
        var sndhHeaderVal: Int? = null
        val sndhEntries = mutableListOf<SndhEntry>()
        val fsbBlocks = mutableListOf<Fsb5ContainerInfo>()
        var sndhSizeOverflowReason: String? = null
        var sndhFirstMagicMismatch = false

        if (sndhChunk != null && sndhChunk.size > MAX_SNDH_CHUNK_BYTES) {
            sndhSizeOverflowReason = "SNDH 索引块体积异常（超过 4 MB 上限）"
        } else if (sndhChunk != null && sndhChunk.size >= 12) {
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
                    else -> {
                        // Fall back to ABSOLUTE_FILE so validateSndhIntegrity catches corrupted/OOB offsets
                        sndhMode = SndhOffsetMode.ABSOLUTE_FILE
                        sndhFirstMagicMismatch = true
                    }
                }
            }
        }

        // Fallback: scan from SND chunk payload to EOF for embedded FSB5 containers if SNDH absent or didn't match
        if (fsbBlocks.isEmpty() && sndChunk != null && fileSize - sndChunk.dataOffset >= 60) {
            val scanStart = sndChunk.dataOffset
            val scanEnd = maxOf(sndChunk.dataOffset + sndChunk.size, fileSize).coerceAtMost(fileSize)
            val found = scanForFsb5Blocks(raf, scanStart, scanEnd, fileSize)
            fsbBlocks.addAll(found)
        }

        val sndhCorruptionReason = sndhSizeOverflowReason
            ?: validateSndhIntegrity(
                sndhEntries = sndhEntries,
                sndhMode = sndhMode,
                sndDataOffset = sndChunk?.dataOffset ?: 0L,
                fileSize = fileSize,
                parsedBlockCount = fsbBlocks.size
            )
            ?: if (sndhFirstMagicMismatch) "SNDH 首块偏移无效（未指向 FSB5 容器）" else null
            ?: if (sndChunkDeclaredOverflow) "SND 音频块体积越界" else null

        return FmodBankInfo(
            fileName = fileName,
            fileSize = fileSize,
            isRiffFev = true,
            fmodVersion = fmodVersion,
            compatVersion = compatVersion,
            chunks = chunks,
            sndhChunk = sndhChunk,
            sndhMode = sndhMode,
            sndhHeaderValue = sndhHeaderVal,
            sndhEntries = sndhEntries,
            fsb5Blocks = fsbBlocks,
            sndhCorruptionReason = sndhCorruptionReason
        )
    }

    /**
     * Fast prefix-only SNDH integrity check (reads only the first <= 256 KB of a `.bank` stream,
     * e.g. while scanning a ZIP without decompressing 60 MB audio payloads).
     * Returns a non-null Chinese corruption reason if SNDH declares out-of-bounds or overlapping blocks.
     */
    fun inspectHeaderSndhCorruption(prefixBytes: ByteArray, declaredFileSize: Long): String? {
        if (prefixBytes.size < 20) return null
        if (String(prefixBytes, 0, 4, Charsets.US_ASCII) != "RIFF") return null
        val riffSize = readU32Le(prefixBytes, 4)
        val effectiveFileSize = when {
            declaredFileSize > 0L -> declaredFileSize
            riffSize > 0L -> riffSize + 8L
            else -> prefixBytes.size.toLong()
        }

        // Scan top-level chunks (and nested LIST/PROJ) available inside prefixBytes
        var sndDataOffset: Long? = null
        var sndChunkDeclaredOverflow = false
        var sndhDataOffset: Int? = null
        var sndhDataSize: Int = 0

        fun scanChunks(start: Int, end: Int, depth: Int) {
            var pos = start
            while (pos + 8 <= end) {
                val cid = String(prefixBytes, pos, 4, Charsets.US_ASCII)
                val csz = readU32Le(prefixBytes, pos + 4)
                val dataOff = pos + 8
                if (cid == "SND ") {
                    sndDataOffset = dataOff.toLong()
                    if (declaredFileSize > 0L && dataOff.toLong() + csz > effectiveFileSize) {
                        sndChunkDeclaredOverflow = true
                    }
                    return
                }
                if (cid == "SNDH" && csz >= 12L && dataOff + csz <= prefixBytes.size) {
                    sndhDataOffset = dataOff
                    sndhDataSize = csz.toInt()
                } else if (cid == "LIST" && depth < 4 && dataOff + 4 <= end) {
                    val subEnd = minOf(end.toLong(), dataOff.toLong() + csz).toInt()
                    scanChunks(dataOff + 4, subEnd, depth + 1)
                }
                val padded = if ((csz and 1L) != 0L) csz + 1L else csz
                val next = dataOff.toLong() + padded
                if (next <= pos || next > end) break
                pos = next.toInt()
            }
        }
        scanChunks(12, prefixBytes.size, 0)

        val sOff = sndhDataOffset ?: return if (sndChunkDeclaredOverflow) "SND 音频块体积越界" else null
        if (sndhDataSize < 12) return null
        val entries = mutableListOf<SndhEntry>()
        var p = sOff + 4
        while (p + 8 <= sOff + sndhDataSize) {
            val off = readU32Le(prefixBytes, p)
            val sz = readU32Le(prefixBytes, p + 4)
            if (sz > 0L) entries.add(SndhEntry(off, sz))
            p += 8
        }
        if (entries.isEmpty()) return null

        fun hasFsb5Magic(offset: Long): Boolean {
            if (offset < 0L || offset + 4 > prefixBytes.size) return false
            val i = offset.toInt()
            return prefixBytes[i] == 'F'.code.toByte() &&
                prefixBytes[i + 1] == 'S'.code.toByte() &&
                prefixBytes[i + 2] == 'B'.code.toByte() &&
                prefixBytes[i + 3] == '5'.code.toByte()
        }

        val first = entries.first()
        val sndOff = sndDataOffset ?: 0L
        val mode = when {
            hasFsb5Magic(first.offset) -> SndhOffsetMode.ABSOLUTE_FILE
            sndDataOffset != null && hasFsb5Magic(sndOff + first.offset) -> SndhOffsetMode.RELATIVE_TO_SND
            else -> SndhOffsetMode.ABSOLUTE_FILE
        }
        val sndhReason = validateSndhIntegrity(
            sndhEntries = entries,
            sndhMode = mode,
            sndDataOffset = sndOff,
            fileSize = effectiveFileSize,
            parsedBlockCount = null
        )
        return sndhReason ?: if (sndChunkDeclaredOverflow) "SND 音频块体积越界" else null
    }

    private fun validateSndhIntegrity(
        sndhEntries: List<SndhEntry>,
        sndhMode: SndhOffsetMode,
        sndDataOffset: Long,
        fileSize: Long,
        parsedBlockCount: Int?
    ): String? {
        if (sndhEntries.isEmpty() || sndhMode == SndhOffsetMode.NONE) return null

        val intervals = mutableListOf<Pair<Long, Long>>()
        for ((idx, entry) in sndhEntries.withIndex()) {
            val absOff = if (sndhMode == SndhOffsetMode.RELATIVE_TO_SND) {
                sndDataOffset + entry.offset
            } else {
                entry.offset
            }
            val end = absOff + entry.size
            if (absOff < 0L || end > fileSize) {
                return "SNDH 第 ${idx + 1} 块偏移越界"
            }
            intervals.add(absOff to end)
        }

        val sorted = intervals.sortedBy { it.first }
        for (i in 0 until sorted.size - 1) {
            if (sorted[i].second > sorted[i + 1].first) {
                return "SNDH 数据块偏移重叠"
            }
        }

        if (parsedBlockCount != null && parsedBlockCount < sndhEntries.size) {
            return "SNDH 音频块缺失"
        }
        return null
    }

    /**
     * Recursively searches inside RIFF LIST chunks (e.g. LIST/PROJ in FMOD Studio 2.02+)
     * for a nested sub-chunk such as SNDH.
     */
    private fun findNestedChunk(
        raf: RandomAccessFile,
        topChunks: List<RiffChunkInfo>,
        targetFourCC: String,
        fileSize: Long
    ): RiffChunkInfo? {
        fun searchInsideList(listChunk: RiffChunkInfo, depth: Int): RiffChunkInfo? {
            if (depth > 6 || listChunk.size < 12) return null
            var pos = listChunk.dataOffset + 4L // skip 4-byte list type (e.g. "PROJ")
            val end = minOf(listChunk.dataOffset + listChunk.size, fileSize)
            val hdr = ByteArray(8)
            while (pos + 8 <= end) {
                raf.seek(pos)
                raf.readFully(hdr)
                val cid = String(hdr, 0, 4, Charsets.US_ASCII)
                val csz = readU32Le(hdr, 4)
                val dataOff = pos + 8L
                if (dataOff > end) break
                val clamped = csz.coerceAtMost(end - dataOff)
                val info = RiffChunkInfo(cid, pos, dataOff, clamped)
                if (cid == targetFourCC) return info
                if (cid == "LIST") {
                    searchInsideList(info, depth + 1)?.let { return it }
                }
                val padded = if ((clamped and 1L) != 0L) clamped + 1L else clamped
                pos = dataOff + padded
            }
            return null
        }

        for (c in topChunks) {
            if (c.fourCC == "LIST") {
                searchInsideList(c, 0)?.let { return it }
            }
        }
        return null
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
        if (shdrSize > MAX_FSB5_SHDR_BYTES || nameTableSize > MAX_FSB5_NAME_TABLE_BYTES) return null
        val totalSize = baseHeaderSize.toLong() + shdrSize + nameTableSize + dataSize
        if (totalSize <= baseHeaderSize || offset + totalSize > fileSize) return null

        val hashOffset = if (version == 0) 40 else 36
        val hashBytes = hdr.copyOfRange(hashOffset, hashOffset + 16)
        val headerTailBytes = hdr.copyOfRange(28, baseHeaderSize)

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
            val rawExtraChunks = mutableListOf<Fsb5ExtraChunk>()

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
                    val payloadBytes = ByteArray(chunkSize)
                    shdrBuf.get(payloadBytes)
                    rawExtraChunks.add(Fsb5ExtraChunk(chunkType, payloadBytes))

                    val payloadBuf = ByteBuffer.wrap(payloadBytes).order(ByteOrder.LITTLE_ENDIAN)
                    when (chunkType) {
                        1 -> if (chunkSize >= 1) {
                            channels = payloadBytes[0].toInt() and 0xFF
                        }
                        2 -> if (chunkSize >= 4) {
                            sampleRate = payloadBuf.int
                        }
                        3 -> if (chunkSize >= 8) {
                            loopStart = payloadBuf.int.toLong() and 0xFFFFFFFFL
                            loopEnd = payloadBuf.int.toLong() and 0xFFFFFFFFL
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
                    loopEnd = loopEnd,
                    rawExtraChunks = rawExtraChunks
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
                loopEnd = meta.loopEnd,
                rawExtraChunks = meta.rawExtraChunks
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
            headerTailBytes = headerTailBytes,
            rawNameTableBytes = nameBytes,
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
        val loopEnd: Long?,
        val rawExtraChunks: List<Fsb5ExtraChunk>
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
