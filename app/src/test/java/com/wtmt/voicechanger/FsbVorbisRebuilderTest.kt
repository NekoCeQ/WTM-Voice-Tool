package com.wtmt.voicechanger

import com.wtmt.voicechanger.fmod.Fsb5ExtraChunk
import com.wtmt.voicechanger.fmod.Fsb5SampleInfo
import com.wtmt.voicechanger.fmod.FsbVorbisRebuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class FsbVorbisRebuilderTest {

    private fun locateCodebookAsset(): File {
        val candidates = listOf(
            File("src/main/res/raw/fsb_vorbis_codebooks.fvcbz"),
            File("app/src/main/res/raw/fsb_vorbis_codebooks.fvcbz")
        )
        return candidates.first { it.exists() }
    }

    @Test
    fun `loads bundled FSB5 Vorbis codebooks and rebuilds valid RFC3533 Ogg stream`() {
        val asset = locateCodebookAsset()
        val count = FileInputStream(asset).use { FsbVorbisRebuilder.loadCodebooksFromGzipStream(it) }
        assertTrue("Expected >= 160 FSB Vorbis codebooks, got $count", count >= 160)

        // Build synthetic FSB5 Vorbis sample using War Thunder Mobile's primary setup CRC32 (0x56e8ad09)
        val crcBytes = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0x56E8AD09)
            .putInt(0)
            .array()

        val sample = Fsb5SampleInfo(
            index = 0,
            name = "voice_message_artillery_1",
            sampleRate = 44100,
            channels = 1,
            numSamples = 21623L,
            dataOffsetInFsbData = 0L,
            dataSize = 200L,
            rawExtraChunks = listOf(Fsb5ExtraChunk(type = 11, data = crcBytes))
        )
        assertTrue(FsbVorbisRebuilder.hasCodebookFor(sample))

        // Assemble 3 synthetic FSB5 Vorbis packets ([u16 len][payload]...) + 0x0000 terminator
        val rawStream = ByteArrayOutputStream()
        fun writePkt(size: Int, fill: Byte) {
            rawStream.write(size and 0xFF)
            rawStream.write((size ushr 8) and 0xFF)
            rawStream.write(ByteArray(size) { fill })
        }
        writePkt(51, 0x12)
        writePkt(310, 0x34) // > 255 bytes to verify multi-segment lacing
        writePkt(64, 0x56)
        rawStream.write(0)
        rawStream.write(0)

        val ogg = FsbVorbisRebuilder.rebuildOggVorbis(sample, rawStream.toByteArray()).getOrThrow()

        // Parse every Ogg page and verify magic, page sequence, CRC32, BOS, EOS, and Vorbis headers
        val bb = ByteBuffer.wrap(ogg).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 0
        var pageIndex = 0
        var sawBos = false
        var sawEos = false
        var finalGranule = -1L

        while (pos < ogg.size) {
            assertEquals("OggS", String(ogg, pos, 4, Charsets.US_ASCII))
            assertEquals(0, ogg[pos + 4].toInt())
            val headerType = ogg[pos + 5].toInt() and 0xFF
            val granule = bb.getLong(pos + 6)
            val seq = bb.getInt(pos + 18)
            val storedCrc = bb.getInt(pos + 22)
            val numSegs = ogg[pos + 26].toInt() and 0xFF

            var bodyLen = 0
            for (i in 0 until numSegs) {
                bodyLen += ogg[pos + 27 + i].toInt() and 0xFF
            }
            val pageLen = 27 + numSegs + bodyLen
            val pageCopy = ogg.copyOfRange(pos, pos + pageLen)
            pageCopy[22] = 0; pageCopy[23] = 0; pageCopy[24] = 0; pageCopy[25] = 0
            val calcCrc = FsbVorbisRebuilder.computeOggCrc(pageCopy)
            assertEquals("Ogg CRC32 mismatch on page $pageIndex", storedCrc, calcCrc)
            assertEquals(pageIndex, seq)

            val bodyStart = pos + 27 + numSegs
            if (pageIndex == 0) {
                assertTrue((headerType and 0x02) != 0)
                sawBos = true
                assertEquals(30, bodyLen)
                assertEquals(1, ogg[bodyStart].toInt())
                assertEquals("vorbis", String(ogg, bodyStart + 1, 6, Charsets.US_ASCII))
                assertEquals(1, ogg[bodyStart + 11].toInt()) // channels
                assertEquals(44100, bb.getInt(bodyStart + 12)) // sampleRate
                assertEquals(0xB8, ogg[bodyStart + 28].toInt() and 0xFF) // blocksize 256/2048
            } else if (pageIndex == 1) {
                assertEquals(3, ogg[bodyStart].toInt())
                assertEquals("vorbis", String(ogg, bodyStart + 1, 6, Charsets.US_ASCII))
            }

            if ((headerType and 0x04) != 0) {
                sawEos = true
                finalGranule = granule
            } else {
                assertTrue(
                    "Intermediate Ogg page $pageIndex must have non-negative monotonic granule, got $granule",
                    granule in 0L..21623L
                )
            }

            pos += pageLen
            pageIndex++
        }

        assertEquals(ogg.size, pos)
        assertTrue(sawBos)
        assertTrue(sawEos)
        assertEquals(21623L, finalGranule)
    }
}
