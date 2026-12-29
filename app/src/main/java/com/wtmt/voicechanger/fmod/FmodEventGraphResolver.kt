package com.wtmt.voicechanger.fmod

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Resolved mapping from FMOD PC event leaf names (e.g. "voice_message_commander_we_won")
 * to FSB5 sample indices inside a custom event-graph assets bank (e.g. crew_dialogs_ground.assets.bank).
 */
data class ResolvedEventOverrides(
    val assetsBankFile: File,
    val assetsBankInfo: FmodBankInfo,
    val eventLeafToSampleIndices: Map<String, List<Int>>,
    val resolvedEventCount: Int,
    val uniqueClipCount: Int
) {
    /**
     * Finds the candidate FSB5 sample indices in [assetsBankFile] for a mobile slot name
     * (e.g. "voice_message_loader_weve_been_hit_v2" matches event "voice_message_loader_weve_been_hit").
     */
    fun findSampleIndicesForMobileSlot(mobileSlotName: String): List<Int>? {
        val low = mobileSlotName.trim().lowercase()
        if (low.isEmpty()) return null

        eventLeafToSampleIndices[low]?.let { return it }

        // Longest prefix match where mobile slot is a numbered/lettered variant of the PC event
        var bestKey: String? = null
        var bestList: List<Int>? = null
        for ((leaf, indices) in eventLeafToSampleIndices) {
            if (indices.isEmpty()) continue
            val isPrefixMatch = low.startsWith("${leaf}_") || leaf.startsWith("${low}_")
            if (isPrefixMatch) {
                if (bestKey == null || leaf.length > bestKey.length) {
                    bestKey = leaf
                    bestList = indices
                }
            }
        }
        return bestList
    }
}

/**
 * Pure-Kotlin FMOD Studio FEV event-graph resolver.
 *
 * Traces the GUID reference chain across PC War Thunder FMOD banks:
 *   masterbank.strings.bank (STDT v1 radix tree / v0 table): Event GUID -> Event Path
 *   crew_dialogs_ground.bank (EVTS -> TLNS / PMLS -> MUIS / WAIS): Event GUID -> Wave Asset GUID(s)
 *   crew_dialogs_ground.assets.bank (WAVS): Wave Asset GUID -> FSB5 Sample Index
 *
 * This allows custom-event-graph PC voice mods (which place custom-named anime clips in
 * crew_dialogs_ground.assets.bank and rewire crew_dialogs_ground.bank instead of editing
 * _crew_dialogs_ground_<lang>.assets.bank) to be automatically transplanted into mobile slots.
 */
object FmodEventGraphResolver {

    private data class SubChunk(
        val fourCC: String,
        val dataOffset: Int,
        val size: Int
    )

    fun resolveCustomEventOverrides(
        eventBankFile: File,
        assetsBankFile: File,
        stringsBankFile: File
    ): ResolvedEventOverrides? = runCatching {
        if (!eventBankFile.isFile || !assetsBankFile.isFile || !stringsBankFile.isFile) return null
        val assetsInfo = FmodBankParser.parse(assetsBankFile).getOrNull() ?: return null
        val primaryBlock = assetsInfo.fsb5Blocks.firstOrNull() ?: return null
        if (primaryBlock.samples.isEmpty()) return null

        // Only needed when the assets bank actually has non-standard (non-voice_message_) clips
        val customNamedCount = primaryBlock.samples.count {
            !it.name.lowercase().startsWith("voice_message_")
        }
        if (customNamedCount == 0) return null

        val maxStringsBankBytes = 32L * 1024L * 1024L
        if (stringsBankFile.length() > maxStringsBankBytes) return null
        val stringsBytes = stringsBankFile.readBytes()
        val guidToPath = parseStringsBankBytes(stringsBytes)
        if (guidToPath.isEmpty()) return null

        val wavGuidToSampleIdx = parseWavsTableFromFile(assetsBankFile, primaryBlock.samples.size)
        if (wavGuidToSampleIdx.isEmpty()) return null

        val eventToSampleIndices = parseEventBankGraphFromFile(eventBankFile, wavGuidToSampleIdx)
        if (eventToSampleIndices.isEmpty()) return null

        val leafMap = LinkedHashMap<String, LinkedHashSet<Int>>()
        val referencedClips = HashSet<Int>()
        var resolvedEvents = 0

        for ((eventGuidHex, sampleIndices) in eventToSampleIndices) {
            val eventPath = guidToPath[eventGuidHex] ?: continue
            val leaf = eventPath.substringAfterLast('/').trim().lowercase()
            if (leaf.isEmpty()) continue
            val bucket = leafMap.getOrPut(leaf) { LinkedHashSet() }
            bucket.addAll(sampleIndices)
            referencedClips.addAll(sampleIndices)
            resolvedEvents++
        }

        if (leafMap.isEmpty() || referencedClips.isEmpty()) return null

        ResolvedEventOverrides(
            assetsBankFile = assetsBankFile,
            assetsBankInfo = assetsInfo,
            eventLeafToSampleIndices = leafMap.mapValues { it.value.toList() },
            resolvedEventCount = resolvedEvents,
            uniqueClipCount = referencedClips.size
        )
    }.getOrNull()

    /**
     * Parses an FMOD Studio strings bank (`masterbank.strings.bank`) into a `guidHex -> path` map.
     * Supports both STDT v1 (compressed Radix Tree) and STDT v0 (flat table).
     */
    internal fun parseStringsBankBytes(data: ByteArray): Map<String, String> {
        val stdt = findChunkInRiffOrProj(data, "STDT") ?: return emptyMap()
        if (stdt.size < 8 || stdt.dataOffset + stdt.size > data.size) return emptyMap()

        val start = stdt.dataOffset
        val end = start + stdt.size
        val version = readI32Le(data, start)
        return when (version) {
            1 -> parseStdtV1(data, start, end)
            0 -> parseStdtV0(data, start, end)
            else -> emptyMap()
        }
    }

    private fun parseStdtV1(buf: ByteArray, start: Int, end: Int): Map<String, String> {
        val pos = intArrayOf(start + 4)

        // 1. Radix tree nodes array
        val rawNodeCount = readFmodPackedUInt(buf, pos, end) ?: return emptyMap()
        val nodeHasElemSize = (rawNodeCount and 1) != 0
        val numNodes = rawNodeCount ushr 1
        val nodeElemSize = if (nodeHasElemSize) {
            if (pos[0] + 2 > end) return emptyMap()
            val sz = readU16Le(buf, pos[0])
            pos[0] += 2
            sz
        } else 8
        if (numNodes <= 0 || nodeElemSize < 4) return emptyMap()
        val nodesOff = pos[0]
        val nodesBytes = numNodes.toLong() * nodeElemSize.toLong()
        if (nodesOff + nodesBytes > end) return emptyMap()
        pos[0] = (nodesOff + nodesBytes).toInt()

        // 2. Sorted 16-byte GUID table
        val rawGuidCount = readFmodPackedUInt(buf, pos, end) ?: return emptyMap()
        val guidHasElemSize = (rawGuidCount and 1) != 0
        val numGuids = rawGuidCount ushr 1
        val guidElemSize = if (guidHasElemSize) {
            if (pos[0] + 2 > end) return emptyMap()
            val sz = readU16Le(buf, pos[0])
            pos[0] += 2
            sz
        } else 16
        if (numGuids <= 0 || guidElemSize < 16) return emptyMap()
        val guidsOff = pos[0]
        val guidsBytes = numGuids.toLong() * guidElemSize.toLong()
        if (guidsOff + guidsBytes > end) return emptyMap()
        pos[0] = (guidsOff + guidsBytes).toInt()

        // 3. Null-terminated string pool
        val strPoolLen = readFmodPackedUInt(buf, pos, end) ?: return emptyMap()
        val strOff = pos[0]
        if (strPoolLen <= 0 || strOff + strPoolLen > end) return emptyMap()
        pos[0] = strOff + strPoolLen

        // 4. Leaf node index per GUID (uint24_le each)
        val leafCount = readFmodPackedUInt(buf, pos, end) ?: return emptyMap()
        val leafOff = pos[0]
        if (leafCount < numGuids || leafOff + leafCount.toLong() * 3L > end) return emptyMap()
        pos[0] = leafOff + leafCount * 3

        // 5. Parent node index per Node (uint24_le each)
        val parentCount = readFmodPackedUInt(buf, pos, end) ?: return emptyMap()
        val parOff = pos[0]
        if (parentCount < numNodes || parOff + parentCount.toLong() * 3L > end) return emptyMap()

        val strEnd = strOff + strPoolLen
        val pathCache = arrayOfNulls<String>(numNodes)

        fun resolveNodePath(nodeIdx: Int): String {
            if (nodeIdx < 0 || nodeIdx >= numNodes) return ""
            pathCache[nodeIdx]?.let { return it }

            val segments = ArrayList<String>(8)
            var cur = nodeIdx
            var guard = 0
            while (cur != 0xFFFFFF && cur in 0 until numNodes && guard < 128) {
                guard++
                val cached = pathCache[cur]
                if (cached != null) {
                    if (cached.isNotEmpty()) segments.add(cached)
                    break
                }
                val sRel = readU24Le(buf, nodesOff + cur * nodeElemSize)
                if (sRel != 0xFFFFFF && sRel < strPoolLen) {
                    val sStart = strOff + sRel
                    var sEnd = sStart
                    while (sEnd < strEnd && buf[sEnd] != 0.toByte()) sEnd++
                    if (sEnd > sStart) {
                        segments.add(String(buf, sStart, sEnd - sStart, Charsets.UTF_8))
                    }
                }
                cur = readU24Le(buf, parOff + cur * 3)
            }
            val sb = StringBuilder()
            for (i in segments.lastIndex downTo 0) {
                sb.append(segments[i])
            }
            val full = sb.toString()
            pathCache[nodeIdx] = full
            return full
        }

        val result = HashMap<String, String>(numGuids)
        for (i in 0 until numGuids) {
            val gHex = guidHexAt(buf, guidsOff + i * guidElemSize)
            val leafNode = readU24Le(buf, leafOff + i * 3)
            val path = resolveNodePath(leafNode)
            if (path.isNotEmpty()) {
                result[gHex] = path
            }
        }
        return result
    }

    private fun parseStdtV0(buf: ByteArray, start: Int, end: Int): Map<String, String> {
        if (start + 8 > end) return emptyMap()
        val count = readI32Le(buf, start + 4)
        if (count <= 0 || count > 200_000) return emptyMap()
        val entriesStart = start + 8
        val strBase = entriesStart + count * 20
        if (strBase > end) return emptyMap()

        val result = HashMap<String, String>(count)
        for (i in 0 until count) {
            val eo = entriesStart + i * 20
            val gHex = guidHexAt(buf, eo)
            val strRel = readI32Le(buf, eo + 16)
            val sStart = strBase + strRel
            if (sStart in strBase until end) {
                var sEnd = sStart
                while (sEnd < end && buf[sEnd] != 0.toByte()) sEnd++
                if (sEnd > sStart) {
                    result[gHex] = String(buf, sStart, sEnd - sStart, Charsets.UTF_8)
                }
            }
        }
        return result
    }

    /**
     * Streams only the `LIST 'PROJ'` chunk from an `.assets.bank` file via RandomAccessFile,
     * avoiding loading 100~300 MB `SND ` audio payloads into Java heap memory.
     */
    internal fun parseWavsTableFromFile(assetsBankFile: File, sampleCount: Int): Map<String, Int> {
        val projPayload = readProjListPayloadFromFile(assetsBankFile) ?: return emptyMap()
        return parseWavsTableFromProjPayload(projPayload, 0, projPayload.size, sampleCount)
    }

    /**
     * Parses `LIST 'WAVS'` inside an `.assets.bank` to map Wave Asset GUID -> FSB5 sample index.
     */
    internal fun parseWavsTable(assetsBytes: ByteArray, sampleCount: Int): Map<String, Int> {
        val proj = findProjListPayload(assetsBytes) ?: return emptyMap()
        return parseWavsTableFromProjPayload(assetsBytes, proj.first, proj.second, sampleCount)
    }

    private fun parseWavsTableFromProjPayload(
        buf: ByteArray,
        start: Int,
        end: Int,
        sampleCount: Int
    ): Map<String, Int> {
        val result = HashMap<String, Int>()
        for (sub in readSubChunks(buf, start, end)) {
            if (sub.fourCC == "LIST" && sub.size >= 4 && readFourCC(buf, sub.dataOffset) == "WAVS") {
                for (item in readSubChunks(buf, sub.dataOffset + 4, sub.dataOffset + sub.size)) {
                    if (item.fourCC == "WAV " && item.size >= 26) {
                        val gHex = guidHexAt(buf, item.dataOffset)
                        val sampleIdx = readI32Le(buf, item.dataOffset + 22)
                        if (sampleIdx in 0 until sampleCount) {
                            result[gHex] = sampleIdx
                        }
                    }
                }
            }
        }
        return result
    }

    private fun readProjListPayloadFromFile(file: File): ByteArray? {
        val fileLen = file.length()
        if (fileLen < 24L) return null
        RandomAccessFile(file, "r").use { raf ->
            val header12 = ByteArray(12)
            raf.seek(0L)
            raf.readFully(header12)
            if (readFourCC(header12, 0) != "RIFF") return null

            val chunkHdr = ByteArray(8)
            val listType = ByteArray(4)
            var pos = 12L
            while (pos + 8L <= fileLen) {
                raf.seek(pos)
                raf.readFully(chunkHdr)
                val cid = readFourCC(chunkHdr, 0)
                val csz = readI32Le(chunkHdr, 4).toLong() and 0xFFFFFFFFL
                val dataOff = pos + 8L
                if (dataOff + csz > fileLen) break
                if (cid == "LIST" && csz >= 4L) {
                    raf.readFully(listType)
                    if (readFourCC(listType, 0) == "PROJ") {
                        val payloadLen = (csz - 4L).toInt()
                        if (payloadLen <= 0 || payloadLen > 32 * 1024 * 1024) return null
                        val payload = ByteArray(payloadLen)
                        raf.readFully(payload)
                        return payload
                    }
                }
                val padded = if ((csz and 1L) != 0L) csz + 1L else csz
                pos = dataOff + padded
            }
        }
        return null
    }

    /**
     * Streams only the `LIST 'PROJ'` chunk from an event `.bank` file so bundled audio payloads never cause OOM.
     */
    internal fun parseEventBankGraphFromFile(
        eventBankFile: File,
        wavGuidToSampleIdx: Map<String, Int>
    ): Map<String, List<Int>> {
        val projPayload = readProjListPayloadFromFile(eventBankFile) ?: return emptyMap()
        return parseEventBankGraphFromProjPayload(projPayload, 0, projPayload.size, wavGuidToSampleIdx)
    }

    /**
     * Traces `EVTS -> (TLNS | PMLS) -> (MUIS | WAIS) -> WAVS` inside an event `.bank` file.
     */
    private fun parseEventBankGraph(
        eventBytes: ByteArray,
        wavGuidToSampleIdx: Map<String, Int>
    ): Map<String, List<Int>> {
        val proj = findProjListPayload(eventBytes) ?: return emptyMap()
        return parseEventBankGraphFromProjPayload(eventBytes, proj.first, proj.second, wavGuidToSampleIdx)
    }

    private fun parseEventBankGraphFromProjPayload(
        eventBytes: ByteArray,
        projStart: Int,
        projEnd: Int,
        wavGuidToSampleIdx: Map<String, Int>
    ): Map<String, List<Int>> {
        val waisToSampleIdx = HashMap<String, Int>()
        val muisToChildren = HashMap<String, List<String>>()
        val tlnsBlobs = HashMap<String, Pair<Int, Int>>() // guidHex -> (offset, length)
        val pmlsBlobs = HashMap<String, Pair<Int, Int>>()
        val evtsBlobs = HashMap<String, Pair<Int, Int>>()

        for (sub in readSubChunks(eventBytes, projStart, projEnd)) {
            if (sub.fourCC != "LIST" || sub.size <= 4) continue
            val listType = readFourCC(eventBytes, sub.dataOffset)
            if (listType !in setOf("WAIS", "MUIS", "TLNS", "PMLS", "EVTS")) continue

            for (item in readSubChunks(eventBytes, sub.dataOffset + 4, sub.dataOffset + sub.size)) {
                if (item.fourCC != "LIST" || item.size < 4) continue
                val innerChunks = readSubChunks(eventBytes, item.dataOffset + 4, item.dataOffset + item.size)
                when (listType) {
                    "WAIS" -> {
                        for (ic in innerChunks) {
                            if (ic.fourCC == "WAIB" && ic.size >= 32) {
                                val waisGuid = guidHexAt(eventBytes, ic.dataOffset)
                                val wavGuid = guidHexAt(eventBytes, ic.dataOffset + 16)
                                wavGuidToSampleIdx[wavGuid]?.let { sIdx ->
                                    waisToSampleIdx[waisGuid] = sIdx
                                }
                            }
                        }
                    }
                    "MUIS" -> {
                        var muiGuid: String? = null
                        val children = ArrayList<String>()
                        for (ic in innerChunks) {
                            if (ic.fourCC == "MUIB" && ic.size >= 16) {
                                muiGuid = guidHexAt(eventBytes, ic.dataOffset)
                            } else if (ic.fourCC == "PLST" && ic.size >= 12) {
                                val count = readU16Le(eventBytes, ic.dataOffset + 8)
                                val stride = readU16Le(eventBytes, ic.dataOffset + 10)
                                if (stride >= 16 && count > 0) {
                                    for (k in 0 until count) {
                                        val eo = ic.dataOffset + 12 + k * stride
                                        if (eo + 16 <= ic.dataOffset + ic.size) {
                                            children.add(guidHexAt(eventBytes, eo))
                                        }
                                    }
                                }
                            }
                        }
                        if (muiGuid != null && children.isNotEmpty()) {
                            muisToChildren[muiGuid] = children
                        }
                    }
                    "TLNS" -> {
                        for (ic in innerChunks) {
                            if (ic.fourCC == "TLNB" && ic.size >= 16) {
                                tlnsBlobs[guidHexAt(eventBytes, ic.dataOffset)] = ic.dataOffset to ic.size
                            }
                        }
                    }
                    "PMLS" -> {
                        for (ic in innerChunks) {
                            if (ic.fourCC == "PMLB" && ic.size >= 16) {
                                pmlsBlobs[guidHexAt(eventBytes, ic.dataOffset)] = ic.dataOffset to ic.size
                            }
                        }
                    }
                    "EVTS" -> {
                        for (ic in innerChunks) {
                            if (ic.fourCC == "EVTB" && ic.size >= 16) {
                                evtsBlobs[guidHexAt(eventBytes, ic.dataOffset)] = ic.dataOffset to ic.size
                            }
                        }
                    }
                }
            }
        }

        if (waisToSampleIdx.isEmpty() || evtsBlobs.isEmpty()) return emptyMap()

        // Fast 4-byte prefix index so scanning 16-byte GUIDs inside EVTB/TLNB/PMLB is O(blobLen)
        val tlnAndPmlKeys = HashSet<String>(tlnsBlobs.size + pmlsBlobs.size).apply {
            addAll(tlnsBlobs.keys)
            addAll(pmlsBlobs.keys)
        }
        val tlnPmlFirst4 = buildFirst4Set(tlnAndPmlKeys)

        val instKeys = HashSet<String>(muisToChildren.size + waisToSampleIdx.size).apply {
            addAll(muisToChildren.keys)
            addAll(waisToSampleIdx.keys)
        }
        val instFirst4 = buildFirst4Set(instKeys)

        fun collectClipsFromInstrument(instGuid: String, out: LinkedHashSet<Int>, depth: Int = 0) {
            if (depth > 4) return
            waisToSampleIdx[instGuid]?.let { out.add(it) }
            muisToChildren[instGuid]?.forEach { child ->
                collectClipsFromInstrument(child, out, depth + 1)
            }
        }

        val eventToSamples = LinkedHashMap<String, List<Int>>()
        for ((evtGuid, range) in evtsBlobs) {
            val clips = LinkedHashSet<Int>()

            // Direct instrument references or timeline/parameter-sheet references
            val sheetRefs = scanGuidRefs(eventBytes, range.first + 16, range.first + range.second, tlnAndPmlKeys, tlnPmlFirst4)
            for (sheetGuid in sheetRefs) {
                val sRange = tlnsBlobs[sheetGuid] ?: pmlsBlobs[sheetGuid] ?: continue
                val instRefs = scanGuidRefs(eventBytes, sRange.first + 16, sRange.first + sRange.second, instKeys, instFirst4)
                for (instGuid in instRefs) {
                    collectClipsFromInstrument(instGuid, clips)
                }
            }
            if (clips.isEmpty()) {
                val directInstRefs = scanGuidRefs(eventBytes, range.first + 16, range.first + range.second, instKeys, instFirst4)
                for (instGuid in directInstRefs) {
                    collectClipsFromInstrument(instGuid, clips)
                }
            }

            if (clips.isNotEmpty()) {
                eventToSamples[evtGuid] = clips.toList()
            }
        }
        return eventToSamples
    }

    private fun buildFirst4Set(guidHexSet: Set<String>): HashSet<Int> {
        val set = HashSet<Int>(guidHexSet.size * 2)
        for (hex in guidHexSet) {
            if (hex.length >= 8) {
                val b0 = hexNibble(hex[0], hex[1])
                val b1 = hexNibble(hex[2], hex[3])
                val b2 = hexNibble(hex[4], hex[5])
                val b3 = hexNibble(hex[6], hex[7])
                set.add(b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24))
            }
        }
        return set
    }

    private fun scanGuidRefs(
        buf: ByteArray,
        start: Int,
        end: Int,
        lookup: Set<String>,
        first4Set: HashSet<Int>
    ): List<String> {
        if (end - start < 16 || lookup.isEmpty()) return emptyList()
        val hits = ArrayList<String>()
        val limit = end - 16
        var i = start
        while (i <= limit) {
            val w0 = (buf[i].toInt() and 0xFF) or
                ((buf[i + 1].toInt() and 0xFF) shl 8) or
                ((buf[i + 2].toInt() and 0xFF) shl 16) or
                ((buf[i + 3].toInt() and 0xFF) shl 24)
            if (w0 in first4Set) {
                val cand = guidHexAt(buf, i)
                if (cand in lookup) {
                    hits.add(cand)
                    i += 16
                    continue
                }
            }
            i++
        }
        return hits
    }

    private fun findProjListPayload(data: ByteArray): Pair<Int, Int>? {
        if (data.size < 24 || readFourCC(data, 0) != "RIFF") return null
        for (top in readSubChunks(data, 12, data.size)) {
            if (top.fourCC == "LIST" && top.size >= 4 && readFourCC(data, top.dataOffset) == "PROJ") {
                return (top.dataOffset + 4) to (top.dataOffset + top.size)
            }
        }
        return null
    }

    private fun findChunkInRiffOrProj(data: ByteArray, targetFourCC: String): SubChunk? {
        if (data.size < 20 || readFourCC(data, 0) != "RIFF") return null
        for (top in readSubChunks(data, 12, data.size)) {
            if (top.fourCC == targetFourCC) return top
            if (top.fourCC == "LIST" && top.size >= 4 && readFourCC(data, top.dataOffset) == "PROJ") {
                for (sub in readSubChunks(data, top.dataOffset + 4, top.dataOffset + top.size)) {
                    if (sub.fourCC == targetFourCC) return sub
                }
            }
        }
        return null
    }

    private fun readSubChunks(data: ByteArray, start: Int, end: Int): List<SubChunk> {
        val out = ArrayList<SubChunk>()
        var pos = start
        val safeEnd = minOf(end, data.size)
        while (pos + 8 <= safeEnd) {
            val cid = readFourCC(data, pos)
            val sz = readI32Le(data, pos + 4)
            if (sz < 0 || pos + 8L + sz.toLong() > safeEnd.toLong()) break
            out.add(SubChunk(cid, pos + 8, sz))
            pos += 8 + sz
            if ((pos and 1) != 0 && pos < safeEnd) pos++
        }
        return out
    }

    private fun readFmodPackedUInt(buf: ByteArray, pos: IntArray, end: Int): Int? {
        if (pos[0] + 2 > end) return null
        val lo = readU16Le(buf, pos[0])
        pos[0] += 2
        if ((lo and 0x8000) == 0) return lo
        if (pos[0] + 2 > end) return null
        val hi = readU16Le(buf, pos[0])
        pos[0] += 2
        return (lo and 0x7FFF) or (hi shl 15)
    }

    private fun readFourCC(buf: ByteArray, off: Int): String =
        String(buf, off, 4, Charsets.ISO_8859_1)

    private fun readU16Le(buf: ByteArray, off: Int): Int =
        (buf[off].toInt() and 0xFF) or ((buf[off + 1].toInt() and 0xFF) shl 8)

    private fun readU24Le(buf: ByteArray, off: Int): Int =
        (buf[off].toInt() and 0xFF) or
            ((buf[off + 1].toInt() and 0xFF) shl 8) or
            ((buf[off + 2].toInt() and 0xFF) shl 16)

    private fun readI32Le(buf: ByteArray, off: Int): Int =
        ByteBuffer.wrap(buf, off, 4).order(ByteOrder.LITTLE_ENDIAN).int

    private val HEX_CHARS = "0123456789abcdef".toCharArray()

    private fun guidHexAt(buf: ByteArray, off: Int): String {
        val chars = CharArray(32)
        for (i in 0 until 16) {
            val v = buf[off + i].toInt() and 0xFF
            chars[i * 2] = HEX_CHARS[v ushr 4]
            chars[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return String(chars)
    }

    private fun hexNibble(hi: Char, lo: Char): Int {
        val h = if (hi in '0'..'9') hi - '0' else hi - 'a' + 10
        val l = if (lo in '0'..'9') lo - '0' else lo - 'a' + 10
        return (h shl 4) or l
    }
}
