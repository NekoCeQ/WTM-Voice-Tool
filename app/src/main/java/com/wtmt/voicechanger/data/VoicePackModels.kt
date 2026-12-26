package com.wtmt.voicechanger.data

import com.wtmt.voicechanger.storage.GameFileEntry
import kotlinx.serialization.Serializable

@Serializable
enum class PackSourceType(val label: String) {
    MOBILE_IMPORT("手游语音包"),
    PC_ADAPTED("PC 端游适配"),
    CUSTOM_STUDIO("自制工坊")
}

enum class PackContentCategory(val label: String) {
    GROUND("陆战"),
    AIR("空战"),
    NAVAL("海战"),
    CANNON("音效")
}

object PackContentDetector {
    fun detectFromPackFiles(files: Collection<VoicePackFile>): Set<PackContentCategory> {
        if (files.isEmpty()) return emptySet()
        val activePaths = files.mapNotNull { pf ->
            val low = pf.relativePath.lowercase()
            // Skip 0-byte / tiny metadata-only stubs (e.g. 494-byte empty .assets.bank or non-audio .bank)
            if (pf.size < 4096L) return@mapNotNull null
            if (!low.endsWith(".assets.bank") && !low.endsWith(".fsb")) {
                // Pure event-graph .bank files only count if FMOD parser actually found audio tracks inside
                if (!pf.fmodSummary.contains("条音频") || pf.fmodSummary.contains(" 0 条音频")) {
                    return@mapNotNull null
                }
            }
            if (pf.fmodSummary.contains(" 0 条音频") || pf.fmodSummary.startsWith("0 条音频")) {
                return@mapNotNull null
            }
            pf.relativePath
        }
        return detectFromPaths(activePaths)
    }

    fun detectFromPaths(relativePaths: Collection<String>): Set<PackContentCategory> {
        if (relativePaths.isEmpty()) return emptySet()
        val found = linkedSetOf<PackContentCategory>()
        for (raw in relativePaths) {
            val base = raw.replace('\\', '/').substringAfterLast('/').lowercase()
            if (base.isBlank()) continue
            if (base.startsWith("masterbank") || base.startsWith("launcher")) continue

            val isMusicOrRadio = base.contains("music") || base.contains("radio")

            if (base.contains("crew_dialogs_ground") || base.contains("crew_dialog_ground")) {
                found.add(PackContentCategory.GROUND)
            }
            if (base.contains("crew_dialogs_common") ||
                base.contains("crew_dialog_common") ||
                base.contains("dialogs_wopl") ||
                base.startsWith("aircraft_gui") ||
                base.startsWith("aircraft_guns") ||
                base.startsWith("_aircraft_gui") ||
                base.startsWith("_aircraft_guns")
            ) {
                found.add(PackContentCategory.AIR)
            }
            if (base.contains("crew_dialogs_naval") ||
                base.contains("crew_dialog_naval") ||
                base.startsWith("mobile_ships") ||
                base.startsWith("ships_") ||
                base.startsWith("_ships_")
            ) {
                found.add(PackContentCategory.NAVAL)
            }
            if (!isMusicOrRadio && !base.contains("gui") && (
                base.startsWith("mobile_base.") ||
                    base.startsWith("mobile_tanks") ||
                    base == "mobile.assets.bank" ||
                    base == "mobile.bank" ||
                    base.contains("weapons") ||
                    base.contains("cannon") ||
                    base.contains("explosion") ||
                    base.contains("aircraft_guns")
                )
            ) {
                found.add(PackContentCategory.CANNON)
            }
        }
        return PackContentCategory.entries.filter { it in found }.toSet()
    }

    fun formatSummary(categories: Set<PackContentCategory>): String? {
        if (categories.isEmpty()) return null
        return PackContentCategory.entries
            .filter { it in categories }
            .joinToString("/") { it.label }
    }

    /**
     * Pure cannon/SFX pack (e.g. mobile_base / mobile_tanks / mobile) without crew voice tracks.
     * Can be stacked simultaneously alongside a regular voice pack in the dual-slot launcher.
     */
    fun isCannonOnlyPack(pack: VoicePack): Boolean {
        val cats = detectFromPackFiles(pack.files)
        return PackContentCategory.CANNON in cats &&
            PackContentCategory.GROUND !in cats &&
            PackContentCategory.AIR !in cats &&
            PackContentCategory.NAVAL !in cats
    }

    fun hasCannonContent(pack: VoicePack): Boolean =
        PackContentCategory.CANNON in detectFromPackFiles(pack.files)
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
    val files: List<VoicePackFile> = emptyList(),
    val adapterEngineVersion: Int = 0,
    val builtByAppVersion: String = "",
    val dismissedReAdaptVersion: Int = 0
) {
    /**
     * Returns true when this pack was generated by an older PC adapter engine version
     * and the user has not dismissed the re-adapt suggestion for [currentAdapterEngineVersion].
     */
    fun needsReAdaptPrompt(currentAdapterEngineVersion: Int): Boolean {
        return sourceType == PackSourceType.PC_ADAPTED &&
            adapterEngineVersion < currentAdapterEngineVersion &&
            dismissedReAdaptVersion < currentAdapterEngineVersion
    }

    val corruptedFiles: List<VoicePackFile>
        get() = files.filter {
            it.fmodSummary.contains("损坏") ||
                it.fmodSummary.contains("可能爆音") ||
                it.fmodSummary.contains("越界")
        }

    val hasCorruptedFiles: Boolean
        get() = corruptedFiles.isNotEmpty()
}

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
    val bankCount: Int = 0,
    val hasCorruptedBank: Boolean = false
)

/**
 * Checks whether pre-loaded WTM banks (mobile_base.assets.bank / mobile.assets.bank) match the
 * exact byte size of the installed game's untouched originals (in-place fixed-offset requirement).
 */
object PreloadedBankGuard {
    val PRELOADED_BANK_NAMES: Set<String> = setOf(
        "mobile_base.assets.bank",
        "mobile.assets.bank"
    )

    fun isPreloadedBankPath(path: String): Boolean {
        val fileName = path.replace('\\', '/').substringAfterLast('/').lowercase()
        return fileName in PRELOADED_BANK_NAMES
    }

    fun buildReferenceSizes(
        backupManifest: BackupManifest,
        gameFiles: List<GameFileEntry>,
        hasActivePack: Boolean
    ): Map<String, Long> {
        val map = LinkedHashMap<String, Long>()
        backupManifest.entries.values.forEach { entry ->
            val fileName = entry.relativePath.replace('\\', '/').substringAfterLast('/').lowercase()
            if (isPreloadedBankPath(fileName) && entry.originalSize > 0L) {
                map[fileName] = entry.originalSize
            }
        }
        if (!hasActivePack) {
            gameFiles.forEach { gf ->
                val fileName = gf.relativePath.replace('\\', '/').substringAfterLast('/').lowercase()
                if (isPreloadedBankPath(fileName) && gf.size > 0L && fileName !in map) {
                    map[fileName] = gf.size
                }
            }
        }
        return map
    }

    fun findOffsetMismatchFiles(
        pack: VoicePack,
        referenceSizes: Map<String, Long>
    ): List<VoicePackFile> {
        if (referenceSizes.isEmpty()) return emptyList()
        return pack.files.filter { pf ->
            val fileName = pf.relativePath.replace('\\', '/').substringAfterLast('/').lowercase()
            val refSize = referenceSizes[fileName] ?: return@filter false
            pf.size > 0L && pf.size != refSize
        }
    }
}

/**
 * Shared signature detector for PC voice packs and corrupted/non-in-place banks across
 * ZIP archives, extracted folders, and multi-selected `.bank` files.
 */
class PcSignatureAccumulator(
    private val displayName: String,
    private val referencePreloadedBankSizes: Map<String, Long> = emptyMap()
) {
    private var hasConfigBlk = false
    private var hasSoundModDir = false
    private var hasMasterBank = false
    private var hasPcGroundNaming = false
    private var hasMobileGroundNewNaming = false
    private var hasPcSplitSfxBank = false
    private var hasMobileAggregateSfxBank = false
    private var hasMetadataBankStub = false
    private var corruptedBankInfo: String? = null
    private var offsetMismatchInfo: String? = null
    private var bankCount = 0

    fun shouldInspectHeader(fileNameLower: String): Boolean {
        if (!fileNameLower.endsWith(".assets.bank")) return false
        val hasRef = fileNameLower in PreloadedBankGuard.PRELOADED_BANK_NAMES &&
            referencePreloadedBankSizes[fileNameLower] != null
        return corruptedBankInfo == null || (hasRef && offsetMismatchInfo == null)
    }

    fun needsExactSizeForOffsetCheck(fileNameLower: String): Boolean {
        return fileNameLower in PreloadedBankGuard.PRELOADED_BANK_NAMES &&
            referencePreloadedBankSizes[fileNameLower] != null
    }

    fun recordEntry(
        relativePath: String,
        sizeBytes: Long,
        headerPrefixBytes: ByteArray? = null
    ) {
        val norm = relativePath.replace('\\', '/').lowercase()
        val fileName = norm.substringAfterLast('/')
        if (fileName == "config.blk") hasConfigBlk = true
        if (norm.contains("sound/mod/") || norm.startsWith("mod/") || norm.contains("/mod/")) {
            hasSoundModDir = true
        }
        if (!fileName.endsWith(".bank")) return

        bankCount++
        if (fileName.startsWith("masterbank")) hasMasterBank = true
        if (fileName.contains("crew_dialogs_ground_new")) {
            hasMobileGroundNewNaming = true
        } else if (fileName.contains("crew_dialogs_ground_") || fileName == "crew_dialogs_ground.bank") {
            hasPcGroundNaming = true
        }
        if (!fileName.endsWith(".assets.bank") && sizeBytes in 1L..32_768L) {
            hasMetadataBankStub = true
        }
        if (fileName.endsWith(".assets.bank")) {
            if (fileName == "mobile_tanks.assets.bank" ||
                fileName == "mobile_base.assets.bank" ||
                fileName == "mobile.assets.bank"
            ) {
                hasMobileAggregateSfxBank = true
            } else if (com.wtmt.voicechanger.adapter.PcVoicePackAdapter.isPcSplitSfxBank(fileName)) {
                hasPcSplitSfxBank = true
            }
            if (corruptedBankInfo == null && headerPrefixBytes != null && headerPrefixBytes.size >= 20) {
                val err = com.wtmt.voicechanger.fmod.FmodBankParser.inspectHeaderSndhCorruption(
                    headerPrefixBytes,
                    sizeBytes
                )
                if (err != null) {
                    corruptedBankInfo = "$fileName（$err）"
                }
            }
            val refSize = if (fileName in PreloadedBankGuard.PRELOADED_BANK_NAMES) {
                referencePreloadedBankSizes[fileName]
            } else {
                null
            }
            if (offsetMismatchInfo == null && refSize != null && sizeBytes > 0L && sizeBytes != refSize) {
                offsetMismatchInfo = "$fileName（非原位固定偏移，易导致大厅或空战爆音）"
            }
        }
    }

    fun buildHint(): PcPackHint {
        val reasons = buildList {
            if (corruptedBankInfo != null) add("检测到结构损坏文件 $corruptedBankInfo")
            if (offsetMismatchInfo != null) add("检测到旧版非原位适配文件 $offsetMismatchInfo")
            if (hasSoundModDir) add("包含 sound/mod 目录")
            if (hasConfigBlk) add("包含端游 config.blk")
            if (hasMasterBank) add("包含端游 masterbank")
            if (hasPcGroundNaming && !hasMobileGroundNewNaming) {
                add("包含端游 crew_dialogs_ground 命名（手游需移植至 ground_new）")
            }
            if (hasPcSplitSfxBank && !hasMobileAggregateSfxBank) {
                add("包含端游分拆音效 Bank（tanks_* / aircraft_*，需聚合移植至手游音效大 Bank）")
            }
            if (hasMetadataBankStub && !hasMobileGroundNewNaming) add("包含端游索引 .bank 文件")
        }
        return PcPackHint(
            displayName = displayName,
            isLikelyPcPack = bankCount > 0 && reasons.isNotEmpty(),
            reason = reasons.joinToString("、"),
            bankCount = bankCount,
            hasCorruptedBank = corruptedBankInfo != null || offsetMismatchInfo != null
        )
    }
}
