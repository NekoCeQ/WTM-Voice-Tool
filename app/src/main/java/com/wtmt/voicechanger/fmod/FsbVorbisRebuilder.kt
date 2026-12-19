package com.wtmt.voicechanger.fmod

import android.content.Context
import com.wtmt.voicechanger.R
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.InputStream
import java.io.PushbackInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream

/**
 * Reconstructs standard playable .ogg (Ogg Vorbis) files from FMOD FSB5 Mode-15 (VORBIS) samples.
 *
 * FMOD strips standard Ogg page framing and the 3 Vorbis header packets, leaving only:
 *   - Extra chunk type 11 (VORBISDATA): uint32_le CRC32 setup_id referencing FMOD's codebook table
 *   - Sample data stream: sequence of [uint16_le packetSize][raw Vorbis audio packet bytes]
 *
 * Using the open-source FSB Vorbis setup codebook lookup table (derived from vgmstream / python-fsb5),
 * this class rebuilds standard Ogg Vorbis streams playable by Android MediaPlayer and decodable by MediaCodec.
 */
object FsbVorbisRebuilder {

    private const val TABLE_MAGIC = 0x42435646 // "FVCB" little-endian
    private const val CHUNK_TYPE_VORBIS_DATA = 11

    @Volatile
    private var codebooks: Map<Int, ByteArray>? = null

    @Volatile
    private var lastLoadError: String? = null

    private val loadLock = Any()

    // Standard Ogg CRC32 table (polynomial 0x04C11DB7, MSB-first / non-reflected, init=0, no final xor)
    private val oggCrcTable: IntArray = IntArray(256) { i ->
        var r = i shl 24
        repeat(8) {
            r = if ((r and Int.MIN_VALUE) != 0) {
                (r shl 1) xor 0x04C11DB7
            } else {
                r shl 1
            }
        }
        r
    }

    fun ensureLoaded(context: Context): Boolean {
        if (codebooks != null) return true
        return synchronized(loadLock) {
            if (codebooks != null) return@synchronized true
            try {
                context.resources.openRawResource(R.raw.fsb_vorbis_codebooks).use { ins ->
                    loadCodebooksFromStream(ins)
                }
                lastLoadError = null
                true
            } catch (t: Throwable) {
                lastLoadError = "${t.javaClass.simpleName}: ${t.message}"
                false
            }
        }
    }

    fun loadCodebooksFromGzipStream(gzipStream: InputStream): Int = loadCodebooksFromStream(gzipStream)

    fun loadCodebooksFromStream(inputStream: InputStream): Int {
        val map = HashMap<Int, ByteArray>(200)
        val pbis = PushbackInputStream(BufferedInputStream(inputStream, 32 * 1024), 2)
        val probe = ByteArray(2)
        val readCount = pbis.read(probe)
        require(readCount == 2) { "Vorbis 码本资源为空" }
        pbis.unread(probe, 0, readCount)

        val isGzip = (probe[0].toInt() and 0xFF) == 0x1F && (probe[1].toInt() and 0xFF) == 0x8B
        val decodedStream: InputStream = if (isGzip) GZIPInputStream(pbis) else pbis

        decodedStream.use { raw ->
            val dis = DataInputStream(BufferedInputStream(raw, 32 * 1024))
            val header = ByteArray(8)
            dis.readFully(header)
            val hb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            val magic = hb.int
            val count = hb.int
            require(magic == TABLE_MAGIC && count in 1..4096) { "Invalid FSB Vorbis codebook archive" }

            val entryHdr = ByteArray(8)
            repeat(count) {
                dis.readFully(entryHdr)
                val eb = ByteBuffer.wrap(entryHdr).order(ByteOrder.LITTLE_ENDIAN)
                val crc = eb.int
                val len = eb.int
                require(len in 1..65536) { "Invalid codebook entry size: $len" }
                val payload = ByteArray(len)
                dis.readFully(payload)
                map[crc] = payload
            }
        }
        codebooks = map
        lastLoadError = null
        return map.size
    }

    fun extractSetupCrc32(sample: Fsb5SampleInfo): Int? {
        val chunk = sample.rawExtraChunks.firstOrNull { it.type == CHUNK_TYPE_VORBIS_DATA } ?: return null
        if (chunk.data.size < 4) return null
        return ByteBuffer.wrap(chunk.data, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int
    }

    internal fun getSetupPacket(sample: Fsb5SampleInfo): ByteArray? {
        val crc = extractSetupCrc32(sample) ?: return null
        return codebooks?.get(crc)
    }

    fun hasCodebookFor(sample: Fsb5SampleInfo): Boolean {
        val crc = extractSetupCrc32(sample) ?: return false
        return codebooks?.containsKey(crc) == true
    }

    /**
     * Reconstructs a complete standard .ogg file byte array from an FSB5 Vorbis sample.
     */
    fun rebuildOggVorbis(
        sample: Fsb5SampleInfo,
        rawFsbSampleBytes: ByteArray
    ): Result<ByteArray> = runCatching {
        val tbl = codebooks ?: error(
            lastLoadError?.let { "Vorbis 码本表加载失败: $it" } ?: "Vorbis 码本表尚未加载"
        )
        val setupCrc = extractSetupCrc32(sample)
            ?: error("该槽位缺少 VORBISDATA (chunk 11) 头部信息")
        val setupPacket = tbl[setupCrc]
            ?: error("未找到对应的 Vorbis 码本 (0x${"%08x".format(setupCrc)})")

        val channels = sample.channels.coerceIn(1, 8)
        val sampleRate = sample.sampleRate.coerceAtLeast(8000)

        val identPacket = buildIdentificationPacket(channels, sampleRate)
        val commentPacket = buildCommentPacket()
        val audioPackets = parseFsbVorbisPackets(rawFsbSampleBytes)
        require(audioPackets.isNotEmpty()) { "该槽位未包含有效的 Vorbis 音频帧" }

        val out = ByteArrayOutputStream(rawFsbSampleBytes.size + setupPacket.size + 2048)
        val serial = 0x57544D54 // "WTMT"
        var pageSeq = 0

        // Page 0: BOS containing Identification Header ONLY (per Ogg Vorbis I spec)
        writeOggPage(
            out = out,
            headerType = 0x02, // BOS
            granulePos = 0L,
            serial = serial,
            pageSeq = pageSeq++,
            packets = listOf(identPacket)
        )

        // Page 1: Comment Header + Setup Header (split into separate pages if lacing exceeds 255 segments)
        val commentSegs = segmentCountFor(commentPacket.size)
        val setupSegs = segmentCountFor(setupPacket.size)
        if (commentSegs + setupSegs <= 255) {
            writeOggPage(
                out = out,
                headerType = 0x00,
                granulePos = 0L,
                serial = serial,
                pageSeq = pageSeq++,
                packets = listOf(commentPacket, setupPacket)
            )
        } else {
            writeOggPage(out, 0x00, 0L, serial, pageSeq++, listOf(commentPacket))
            writeOggPage(out, 0x00, 0L, serial, pageSeq++, listOf(setupPacket))
        }

        // Audio pages: batch packets into Ogg pages (<= 240 segments per page, single packet never split unless > 65025B)
        val totalPackets = audioPackets.size
        val totalSamples = sample.numSamples.coerceAtLeast(1L)
        var packetCursor = 0
        while (packetCursor < totalPackets) {
            val batch = ArrayList<ByteArray>(16)
            var segCount = 0
            while (packetCursor < totalPackets && batch.size < 16) {
                val pkt = audioPackets[packetCursor]
                val needed = segmentCountFor(pkt.size)
                if (batch.isNotEmpty() && segCount + needed > 240) break
                batch.add(pkt)
                segCount += needed
                packetCursor++
            }
            val isLastPage = packetCursor >= totalPackets
            // Per Ogg Vorbis spec, intermediate pages without an exact decoded sample count must use -1L
            // so decoders don't chase fabricated linear timestamps across variable block sizes (256 vs 2048).
            val granule = if (isLastPage) totalSamples else -1L
            writeOggPage(
                out = out,
                headerType = if (isLastPage) 0x04 else 0x00, // EOS on last page
                granulePos = granule,
                serial = serial,
                pageSeq = pageSeq++,
                packets = batch
            )
        }

        out.toByteArray()
    }

    internal fun buildIdentificationPacket(channels: Int, sampleRate: Int): ByteArray {
        val buf = ByteBuffer.allocate(30).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(0x01.toByte())
        buf.put("vorbis".toByteArray(Charsets.US_ASCII))
        buf.putInt(0) // vorbis_version
        buf.put(channels.toByte())
        buf.putInt(sampleRate)
        buf.putInt(0) // bitrate_maximum
        buf.putInt(0) // bitrate_nominal
        buf.putInt(0) // bitrate_minimum
        // blocksize_0 = 2^8 (256) in low 4 bits, blocksize_1 = 2^11 (2048) in high 4 bits -> 0xB8
        buf.put(0xB8.toByte())
        buf.put(0x01.toByte()) // framing_flag
        return buf.array()
    }

    private fun buildCommentPacket(): ByteArray {
        val vendor = "WTMVoiceTool".toByteArray(Charsets.UTF_8)
        val buf = ByteBuffer.allocate(7 + 4 + vendor.size + 4 + 1).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(0x03.toByte())
        buf.put("vorbis".toByteArray(Charsets.US_ASCII))
        buf.putInt(vendor.size)
        buf.put(vendor)
        buf.putInt(0) // user_comment_list_length
        buf.put(0x01.toByte()) // framing_bit
        return buf.array()
    }

    internal fun parseFsbVorbisPackets(raw: ByteArray): List<ByteArray> {
        val packets = ArrayList<ByteArray>()
        val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 0
        while (pos + 2 <= raw.size) {
            val pktLen = bb.getShort(pos).toInt() and 0xFFFF
            pos += 2
            if (pktLen == 0 || pktLen == 0xFFFF || pos + pktLen > raw.size) {
                break
            }
            val pkt = ByteArray(pktLen)
            System.arraycopy(raw, pos, pkt, 0, pktLen)
            packets.add(pkt)
            pos += pktLen
        }
        return packets
    }

    private fun segmentCountFor(packetSize: Int): Int {
        return (packetSize / 255) + 1
    }

    private fun writeOggPage(
        out: ByteArrayOutputStream,
        headerType: Int,
        granulePos: Long,
        serial: Int,
        pageSeq: Int,
        packets: List<ByteArray>
    ) {
        val lacing = ByteArrayOutputStream()
        var payloadSize = 0
        for (pkt in packets) {
            var rem = pkt.size
            while (rem >= 255) {
                lacing.write(255)
                rem -= 255
            }
            lacing.write(rem)
            payloadSize += pkt.size
        }
        val lacingBytes = lacing.toByteArray()
        require(lacingBytes.size <= 255) { "Ogg page segment overflow: ${lacingBytes.size}" }

        val page = ByteArray(27 + lacingBytes.size + payloadSize)
        val bb = ByteBuffer.wrap(page).order(ByteOrder.LITTLE_ENDIAN)
        bb.put('O'.code.toByte())
        bb.put('g'.code.toByte())
        bb.put('g'.code.toByte())
        bb.put('S'.code.toByte())
        bb.put(0) // capture_pattern version
        bb.put(headerType.toByte())
        bb.putLong(granulePos)
        bb.putInt(serial)
        bb.putInt(pageSeq)
        bb.putInt(0) // CRC placeholder at offset 22
        bb.put(lacingBytes.size.toByte())
        System.arraycopy(lacingBytes, 0, page, 27, lacingBytes.size)

        var bodyOff = 27 + lacingBytes.size
        for (pkt in packets) {
            System.arraycopy(pkt, 0, page, bodyOff, pkt.size)
            bodyOff += pkt.size
        }

        val crc = computeOggCrc(page)
        bb.putInt(22, crc)
        out.write(page)
    }

    internal fun computeOggCrc(data: ByteArray): Int {
        var crc = 0
        for (b in data) {
            val idx = ((crc ushr 24) xor (b.toInt() and 0xFF)) and 0xFF
            crc = (crc shl 8) xor oggCrcTable[idx]
        }
        return crc
    }
}
