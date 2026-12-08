package com.wtmt.voicechanger.data

import com.wtmt.voicechanger.storage.GameFileEntry
import kotlinx.serialization.Serializable

@Serializable
enum class PackSourceType(val label: String) {
    MOBILE_IMPORT("手游语音包"),
    PC_ADAPTED("PC 端游适配"),
    CUSTOM_STUDIO("自制工坊")
}

@Serializable
data class VoicePackFile(
    val relativePath: String,
    val size: Long,
    val sha256: String,
    val fmodSummary: String = "",
    val isFmodValid: Boolean = false
)

@Serializable
data class VoicePack(
    val id: String,
    val name: String,
    val author: String = "未知作者",
    val version: String = "1.0",
    val description: String = "",
    val sourceType: PackSourceType = PackSourceType.MOBILE_IMPORT,
    val createdAt: Long = System.currentTimeMillis(),
    val totalSize: Long = 0L,
    val files: List<VoicePackFile> = emptyList()
)

@Serializable
data class BackupEntry(
    val relativePath: String,
    val originalSha256: String,
    val originalSize: Long,
    val backedUpAt: Long
)

@Serializable
data class BackupManifest(
    val entries: Map<String, BackupEntry> = emptyMap(),
    val addedFiles: Set<String> = emptySet(),
    val installedFileHashes: Map<String, String> = emptyMap()
) {
    val totalBackupSize: Long get() = entries.values.sumOf { it.originalSize }
    val hasBackupOrChanges: Boolean get() = entries.isNotEmpty() || addedFiles.isNotEmpty() || installedFileHashes.isNotEmpty()
}

enum class GameFileStatus(val label: String) {
    ORIGINAL("原版"),
    MODDED("已替换"),
    ADDED("语音包新增"),
    GAME_UPDATED("疑似游戏更新"),
    UNKNOWN("普通文件")
}

data class GameSoundItem(
    val entry: GameFileEntry,
    val status: GameFileStatus,
    val hasBackup: Boolean
)

data class ApplyPackResult(
    val packName: String,
    val replacedCount: Int,
    val backedUpCount: Int,
    val cleanedOldCount: Int
)

data class RestoreOriginalResult(
    val restoredCount: Int,
    val deletedAddedCount: Int
)

data class PcPackHint(
    val displayName: String,
    val isLikelyPcPack: Boolean,
    val reason: String,
    val bankCount: Int = 0
)
