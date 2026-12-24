package com.wtmt.voicechanger.fmod

enum class Fsb5Mode(val id: Int, val label: String) {
    NONE(0, "NONE"),
    PCM8(1, "PCM8"),
    PCM16(2, "PCM16"),
    PCM24(3, "PCM24"),
    PCM32(4, "PCM32"),
    PCMFLOAT(5, "PCMFLOAT"),
    GCADPCM(6, "GCADPCM"),
    IMAADPCM(7, "IMA-ADPCM"),
    VAG(8, "VAG"),
    HEVAG(9, "HEVAG"),
    XMA(10, "XMA"),
    MPEG(11, "MPEG/MP3"),
    CELT(12, "CELT"),
    AT9(13, "AT9"),
    XWMA(14, "XWMA"),
    VORBIS(15, "Vorbis"),
    FADPCM(16, "FADPCM"),
    OPUS(17, "Opus"),
    UNKNOWN(-1, "未知");

    val canDecodeToPcm: Boolean
        get() = this == PCM8 || this == PCM16 || this == PCM24 ||
            this == PCM32 || this == PCMFLOAT || this == FADPCM || this == IMAADPCM

    val canDirectPlayRaw: Boolean
        get() = this == MPEG

    val canRebuildToOgg: Boolean
        get() = this == VORBIS

    val canPreviewAudio: Boolean
        get() = canDecodeToPcm || canDirectPlayRaw || canRebuildToOgg

    val canExportWav: Boolean
        get() = canDecodeToPcm || canRebuildToOgg

    companion object {
        fun fromId(id: Int): Fsb5Mode = entries.firstOrNull { it.id == id } ?: UNKNOWN
    }
}

enum class SndhOffsetMode {
    NONE,
    ABSOLUTE_FILE,
    RELATIVE_TO_SND
}

data class RiffChunkInfo(
    val fourCC: String,
    val headerOffset: Long,
    val dataOffset: Long,
    val size: Long
)

data class SndhEntry(
    val offset: Long,
    val size: Long
)

data class Fsb5ExtraChunk(
    val type: Int,
    val data: ByteArray
)

data class Fsb5SampleInfo(
    val index: Int,
    val name: String,
    val sampleRate: Int,
    val channels: Int,
    val numSamples: Long,
    val dataOffsetInFsbData: Long,
    val dataSize: Long,
    val loopStart: Long? = null,
    val loopEnd: Long? = null,
    val rawExtraChunks: List<Fsb5ExtraChunk> = emptyList()
) {
    val durationSec: Double
        get() = if (sampleRate > 0) numSamples.toDouble() / sampleRate.toDouble() else 0.0
}

data class Fsb5ContainerInfo(
    val blockIndex: Int,
    val fileOffset: Long,
    val totalSize: Long,
    val version: Int,
    val baseHeaderSize: Int,
    val mode: Fsb5Mode,
    val numSamples: Int,
    val sampleHeaderSize: Long,
    val nameTableSize: Long,
    val dataSize: Long,
    val dataFileOffset: Long,
    val hashBytes: ByteArray,
    val headerTailBytes: ByteArray = ByteArray(32),
    val rawNameTableBytes: ByteArray = ByteArray(0),
    val samples: List<Fsb5SampleInfo>
) {
    val hashHex: String
        get() = hashBytes.joinToString("") { "%02x".format(it) }
    val hasStrippedNameTable: Boolean
        get() = numSamples > 0 && nameTableSize == 0L
}

data class FmodBankInfo(
    val fileName: String,
    val fileSize: Long,
    val isRiffFev: Boolean,
    val fmodVersion: Int?,
    val compatVersion: Int?,
    val chunks: List<RiffChunkInfo>,
    val sndhChunk: RiffChunkInfo? = null,
    val sndhMode: SndhOffsetMode,
    val sndhHeaderValue: Int?,
    val sndhEntries: List<SndhEntry>,
    val fsb5Blocks: List<Fsb5ContainerInfo>,
    val sndhCorruptionReason: String? = null
) {
    val totalSubsounds: Int get() = fsb5Blocks.sumOf { it.samples.size }
    val primaryMode: Fsb5Mode? get() = fsb5Blocks.firstOrNull()?.mode
    val isValidFmodFile: Boolean get() = isRiffFev || fsb5Blocks.isNotEmpty()
    val hasCorruptedSndh: Boolean get() = !sndhCorruptionReason.isNullOrBlank()
    val hasStrippedNameTable: Boolean
        get() = totalSubsounds > 0 &&
            fsb5Blocks.filter { it.numSamples > 0 }.let { blocks ->
                blocks.isNotEmpty() && blocks.all { it.hasStrippedNameTable }
            }

    fun summaryLine(): String {
        if (!isValidFmodFile) return "非 FMOD Bank 文件"
        val ver = fmodVersion?.let { "FEV v$it" } ?: "FSB5"
        val mode = primaryMode?.label ?: "仅事件元数据"
        val base = if (totalSubsounds > 0) {
            "$ver · $mode · $totalSubsounds 条音频"
        } else {
            "$ver · $mode"
        }
        val withNameFlag = if (hasStrippedNameTable) "$base · 无音轨名表" else base
        return if (hasCorruptedSndh) "$withNameFlag · 偏移表损坏 · 可能爆音" else withNameFlag
    }
}

data class DecodedAudio(
    val pcm: ShortArray,
    val sampleRate: Int,
    val channels: Int
) {
    val numFrames: Int get() = if (channels > 0) pcm.size / channels else 0
    val durationSec: Double get() = if (sampleRate > 0) numFrames.toDouble() / sampleRate.toDouble() else 0.0
}
