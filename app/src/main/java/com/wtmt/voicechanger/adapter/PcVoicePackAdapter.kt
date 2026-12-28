package com.wtmt.voicechanger.adapter

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.wtmt.voicechanger.data.ConfigStore
import com.wtmt.voicechanger.data.PackSourceType
import com.wtmt.voicechanger.data.PreloadedBankGuard
import com.wtmt.voicechanger.data.SafeZipExtractor
import com.wtmt.voicechanger.data.VoicePack
import com.wtmt.voicechanger.data.VoicePackRepository
import com.wtmt.voicechanger.fmod.AudioDecoder
import com.wtmt.voicechanger.fmod.DecodedAudio
import com.wtmt.voicechanger.fmod.FmodBankInfo
import com.wtmt.voicechanger.fmod.FmodBankParser
import com.wtmt.voicechanger.fmod.FmodBankRepacker
import com.wtmt.voicechanger.fmod.FmodEventGraphResolver
import com.wtmt.voicechanger.fmod.Fsb5Mode
import com.wtmt.voicechanger.fmod.Fsb5SampleInfo
import com.wtmt.voicechanger.fmod.FsbVorbisBatchDecoder
import com.wtmt.voicechanger.fmod.FsbVorbisRebuilder
import com.wtmt.voicechanger.fmod.ResolvedEventOverrides
import com.wtmt.voicechanger.fmod.SampleDecoderSession
import com.wtmt.voicechanger.fmod.VolumeBoostPreset
import com.wtmt.voicechanger.storage.GameFileEntry
import com.wtmt.voicechanger.storage.PathSafetyGuard
import com.wtmt.voicechanger.storage.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.CancellationException
import java.util.zip.ZipInputStream

enum class LanguageTarget(val label: String, val code: String?) {
    AUTO_MATCH("智能匹配手机游戏目录", null),
    ZH("强制映射中文 (_zh)", "zh"),
    EN("强制映射英文 (_en)", "en"),
    RU("强制映射俄文 (_ru)", "ru"),
    DE("强制映射德文 (_de)", "de"),
    JA("强制映射日文 (_ja)", "ja"),
    FR("强制映射法文 (_fr)", "fr"),
    KEEP_ORIGINAL("保持原文件名", "")
}

enum class MatchConfidence(val label: String) {
    EXACT("精确匹配"),
    NORMALIZED("命名规范化匹配"),
    LANGUAGE_REMAPPED("语言槽位重映射"),
    POOLED_SFX("端游分拆音效池"),
    UNMATCHED("手游目录无此文件（默认跳过）")
}

data class BankMappingItem(
    val id: String = UUID.randomUUID().toString().take(8),
    val sourceRelativePath: String,
    val sourceFile: File,
    val targetRelativePath: String,
    val confidence: MatchConfidence,
    val bankInfo: FmodBankInfo?,
    val enabled: Boolean = true,
    val note: String = ""
)

data class PcAdaptSession(
    val sourceName: String,
    val stagingDir: File,
    val items: List<BankMappingItem>,
    val detectedGameBanks: List<String>,
    val skippedFilesCount: Int,
    val languageTarget: LanguageTarget,
    val volumeBoost: VolumeBoostPreset = VolumeBoostPreset.ORIGINAL,
    val eventOverrides: ResolvedEventOverrides? = null,
    val customEventNotice: String? = null,
    val strippedNameTableNotice: String? = null,
    val pooledSfxNotice: String? = null,
    val sfxPoolTargetPaths: List<String> = emptyList(),
    val likelyHealthyMobilePackNotice: String? = null,
    val preloadedReferenceSizes: Map<String, Long> = emptyMap()
)

class PcVoicePackAdapter(
    private val context: Context,
    private val storageManager: StorageManager,
    private val configStore: ConfigStore,
    private val repository: VoicePackRepository
) {
    suspend fun inspectZip(
        uri: Uri,
        languageTarget: LanguageTarget = LanguageTarget.AUTO_MATCH
    ): Result<PcAdaptSession> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceName = queryDisplayName(uri) ?: "PC语音包.zip"
            val stagingDir = File(context.cacheDir, "pc_adapt_${System.nanoTime()}").apply { mkdirs() }

            val ins = context.contentResolver.openInputStream(uri)
                ?: error("无法读取所选 ZIP 文件")

            val extractRes = ins.use { rawIn ->
                SafeZipExtractor.extractFromStream(
                    inputStream = rawIn,
                    stagingDir = stagingDir,
                    entryFilter = { norm -> norm.lowercase().endsWith(".bank") }
                )
            }
            val extracted = extractRes.extracted
            val skipped = extractRes.skippedCount

            if (extracted.isEmpty()) {
                stagingDir.deleteRecursively()
                error("未在压缩包中找到任何 .bank 音频文件")
            }

            buildSession(sourceName, stagingDir, extracted, skipped, languageTarget)
        }
    }

    suspend fun inspectLocalZipFile(
        zipFile: File,
        displayName: String,
        target: LanguageTarget = LanguageTarget.AUTO_MATCH
    ): Result<PcAdaptSession> = withContext(Dispatchers.IO) {
        runCatching {
            if (!zipFile.exists() || zipFile.length() <= 0L) {
                error("本地压缩包不存在或为空")
            }
            val sourceName = displayName.trim().ifEmpty { zipFile.name.ifEmpty { "WT_Live.zip" } }
            val stagingDir = File(context.cacheDir, "pc_adapt_${System.nanoTime()}").apply { mkdirs() }
            val extractRes = SafeZipExtractor.extractFromFile(
                zipFile = zipFile,
                stagingDir = stagingDir,
                entryFilter = { norm -> norm.lowercase().endsWith(".bank") }
            )
            val extracted = extractRes.extracted
            val skipped = extractRes.skippedCount

            if (extracted.isEmpty()) {
                stagingDir.deleteRecursively()
                error("未在压缩包中找到任何 .bank 音频文件")
            }

            buildSession(sourceName, stagingDir, extracted, skipped, target)
        }
    }

    suspend fun inspectFolder(
        treeUri: Uri,
        languageTarget: LanguageTarget = LanguageTarget.AUTO_MATCH
    ): Result<PcAdaptSession> = withContext(Dispatchers.IO) {
        runCatching {
            val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
                ?: error("无法访问所选文件夹")
            val sourceName = rootDoc.name ?: "PC语音包文件夹"
            val stagingDir = File(context.cacheDir, "pc_adapt_${System.nanoTime()}").apply { mkdirs() }
            val extracted = mutableListOf<Pair<String, File>>()
            var skipped = 0
            var visitedEntries = 0
            var totalBytes = 0L
            val canonicalRoot = stagingDir.canonicalPath + File.separator

            fun walk(doc: DocumentFile, prefix: String, depth: Int) {
                if (depth > PathSafetyGuard.MAX_SCAN_DEPTH) return
                for (child in doc.listFiles()) {
                    visitedEntries++
                    if (visitedEntries > PathSafetyGuard.MAX_VISITED_ENTRIES) {
                        stagingDir.deleteRecursively()
                        error(
                            "安全熔断：所选文件夹包含超过 ${PathSafetyGuard.MAX_VISITED_ENTRIES} 个项目，疑似误选大目录，请直接选择端游语音包所在子目录"
                        )
                    }
                    val name = child.name ?: continue
                    val rawRel = if (prefix.isEmpty()) name else "$prefix/$name"
                    if (child.isDirectory) {
                        walk(child, rawRel, depth + 1)
                    } else if (child.isFile) {
                        if (!name.lowercase().endsWith(".bank")) {
                            skipped++
                            continue
                        }
                        val rel = PathSafetyGuard.sanitizeRelativePath(rawRel) ?: continue
                        PathSafetyGuard.checkImportFileQuota(
                            currentFileCount = extracted.size,
                            currentTotalBytes = totalBytes,
                            nextFileBytes = child.length().coerceAtLeast(0L),
                            fileName = name
                        ).getOrThrow()

                        val outFile = File(stagingDir, rel)
                        if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                            error("非法路径: $rel")
                        }
                        outFile.parentFile?.mkdirs()
                        context.contentResolver.openInputStream(child.uri)?.use { input ->
                            FileOutputStream(outFile).use { output ->
                                input.copyTo(output, 64 * 1024)
                            }
                        }
                        if (outFile.exists()) {
                            totalBytes += outFile.length()
                            if (totalBytes > PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES) {
                                stagingDir.deleteRecursively()
                                error("安全熔断：端游语音包总大小超过 ${PathSafetyGuard.formatByteLimit(PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES)} 上限")
                            }
                            extracted.add(rel to outFile)
                        }
                    }
                }
            }
            walk(rootDoc, "", 0)

            if (extracted.isEmpty()) {
                stagingDir.deleteRecursively()
                error("文件夹内未找到任何 .bank 文件")
            }

            buildSession(sourceName, stagingDir, extracted, skipped, languageTarget)
        }
    }

    suspend fun inspectBankUris(
        uris: List<Uri>,
        packName: String,
        languageTarget: LanguageTarget = LanguageTarget.AUTO_MATCH
    ): Result<PcAdaptSession> = withContext(Dispatchers.IO) {
        runCatching {
            val stagingDir = File(context.cacheDir, "pc_adapt_${System.nanoTime()}").apply { mkdirs() }
            val extracted = mutableListOf<Pair<String, File>>()
            var skipped = 0
            var totalBytes = 0L
            val canonicalRoot = stagingDir.canonicalPath + File.separator

            for ((idx, uri) in uris.withIndex()) {
                val rawName = queryDisplayName(uri) ?: DocumentFile.fromSingleUri(context, uri)?.name ?: "bank_$idx.bank"
                if (!rawName.lowercase().endsWith(".bank")) {
                    skipped++
                    continue
                }
                val safeName = PathSafetyGuard.sanitizeRelativePath(rawName.substringAfterLast('/').substringAfterLast('\\'))
                    ?: continue
                val fileSize = DocumentFile.fromSingleUri(context, uri)?.length()?.coerceAtLeast(0L) ?: 0L
                PathSafetyGuard.checkImportFileQuota(
                    currentFileCount = extracted.size,
                    currentTotalBytes = totalBytes,
                    nextFileBytes = fileSize,
                    fileName = safeName
                ).getOrThrow()

                val outFile = File(stagingDir, safeName)
                if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                    error("非法路径: $safeName")
                }
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output, 64 * 1024)
                    }
                }
                if (outFile.exists()) {
                    totalBytes += outFile.length()
                    if (totalBytes > PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES) {
                        stagingDir.deleteRecursively()
                        error("安全熔断：端游语音包总大小超过 ${PathSafetyGuard.formatByteLimit(PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES)} 上限")
                    }
                    extracted.add(safeName to outFile)
                }
            }

            if (extracted.isEmpty()) {
                stagingDir.deleteRecursively()
                error("所选文件中未找到任何 .bank 文件")
            }

            buildSession(packName, stagingDir, extracted, skipped, languageTarget)
        }
    }

    private suspend fun buildSession(
        sourceName: String,
        stagingDir: File,
        extracted: List<Pair<String, File>>,
        skipped: Int,
        languageTarget: LanguageTarget
    ): PcAdaptSession {
        val gameFileEntries = fetchInstalledGameBankEntries()
        val gameBanks = gameFileEntries.map { it.relativePath }
        val cfg = configStore.current
        val preloadedRefSizes = PreloadedBankGuard.buildReferenceSizes(
            backupManifest = repository.backupManifest.value,
            gameFiles = gameFileEntries,
            hasActivePack = cfg.activePackId != null || cfg.activeCannonPackId != null
        )
        val parsedList = extracted.map { (srcRel, file) ->
            Triple(srcRel, file, FmodBankParser.parse(file).getOrNull())
        }

        // Detect custom-event-graph PC mods (e.g. crew_dialogs_ground.bank + crew_dialogs_ground.assets.bank + masterbank.strings.bank)
        val groundEventFile = parsedList.firstOrNull {
            it.second.name.equals("crew_dialogs_ground.bank", ignoreCase = true) && it.second.length() > 10_000L
        }?.second
        val groundCustomAssetsTriple = parsedList.firstOrNull {
            it.second.name.equals("crew_dialogs_ground.assets.bank", ignoreCase = true) &&
                (it.third?.totalSubsounds ?: 0) > 0
        }
        val stringsBankFile = parsedList.firstOrNull {
            it.second.name.equals("masterbank.strings.bank", ignoreCase = true)
        }?.second

        val eventOverrides = if (groundEventFile != null && groundCustomAssetsTriple != null && stringsBankFile != null) {
            FmodEventGraphResolver.resolveCustomEventOverrides(
                eventBankFile = groundEventFile,
                assetsBankFile = groundCustomAssetsTriple.second,
                stringsBankFile = stringsBankFile
            )
        } else {
            null
        }

        val customEventNotice: String? = when {
            eventOverrides != null ->
                "已自动解析端游事件图：识别到 ${eventOverrides.uniqueClipCount} 条自定义事件语音（关联 ${eventOverrides.resolvedEventCount} 个车组事件），生成时将自动优先无损移植进手游车组槽位；若不想混入端游自带的其他语种语音，可取消勾选 _de/_en/_ru 等文件并改勾 crew_dialogs_ground.assets.bank。"
            groundEventFile != null && groundCustomAssetsTriple != null -> {
                val hasCustomNames = groundCustomAssetsTriple.third?.fsb5Blocks?.firstOrNull()?.samples?.any {
                    !it.name.lowercase().startsWith("voice_message_")
                } == true
                if (hasCustomNames) {
                    "检测到改事件图型端游语音包，但缺少 masterbank.strings.bank，无法自动反查自定义事件；可在自制工坊打开 crew_dialogs_ground.assets.bank 试听提取。"
                } else null
            }
            else -> null
        }

        val rawItems = parsedList.map { (srcRel, file, bankInfo) ->
            buildMappingItem(
                srcRel = srcRel,
                file = file,
                bankInfo = bankInfo,
                gameBanks = gameBanks,
                languageTarget = languageTarget
            )
        }
        val items = deduplicateTargetCollisions(rawItems).sortedWith(
            compareByDescending<BankMappingItem> { it.enabled }
                .thenByDescending { (it.bankInfo?.totalSubsounds ?: 0) > 0 }
                .thenBy { it.sourceRelativePath.lowercase() }
        )

        val sfxPoolTargetPaths = resolveAvailableSfxPoolTargets(gameBanks)
        val strippedNameTableNotice = buildStrippedNameTableNotice(
            items = items,
            hasCustomEventOverrides = eventOverrides != null
        )
        val pooledSfxNotice = buildPooledSfxNotice(
            items = items,
            sfxPoolTargetPaths = sfxPoolTargetPaths
        )
        val likelyHealthyMobilePackNotice = detectLikelyHealthyMobilePackNotice(
            items = items,
            hasDetectedGameDir = gameBanks.isNotEmpty(),
            hasCustomEventOverrides = eventOverrides != null,
            preloadedReferenceSizes = preloadedRefSizes
        )

        return PcAdaptSession(
            sourceName = sourceName.substringBeforeLast('.'),
            stagingDir = stagingDir,
            items = items,
            detectedGameBanks = gameBanks,
            skippedFilesCount = skipped,
            languageTarget = languageTarget,
            eventOverrides = eventOverrides,
            customEventNotice = customEventNotice,
            strippedNameTableNotice = strippedNameTableNotice,
            pooledSfxNotice = pooledSfxNotice,
            sfxPoolTargetPaths = sfxPoolTargetPaths,
            likelyHealthyMobilePackNotice = likelyHealthyMobilePackNotice,
            preloadedReferenceSizes = preloadedRefSizes
        )
    }

    fun rematchSession(session: PcAdaptSession, newTarget: LanguageTarget): PcAdaptSession {
        val rawRematched = session.items.map { item ->
            buildMappingItem(
                srcRel = item.sourceRelativePath,
                file = item.sourceFile,
                bankInfo = item.bankInfo,
                gameBanks = session.detectedGameBanks,
                languageTarget = newTarget,
                existingId = item.id
            )
        }
        val rematched = deduplicateTargetCollisions(rawRematched).sortedWith(
            compareByDescending<BankMappingItem> { it.enabled }
                .thenByDescending { (it.bankInfo?.totalSubsounds ?: 0) > 0 }
                .thenBy { it.sourceRelativePath.lowercase() }
        )
        val sfxPoolTargetPaths = resolveAvailableSfxPoolTargets(session.detectedGameBanks)
        return session.copy(
            items = rematched,
            languageTarget = newTarget,
            strippedNameTableNotice = buildStrippedNameTableNotice(
                items = rematched,
                hasCustomEventOverrides = session.eventOverrides != null
            ),
            pooledSfxNotice = buildPooledSfxNotice(
                items = rematched,
                sfxPoolTargetPaths = sfxPoolTargetPaths
            ),
            sfxPoolTargetPaths = sfxPoolTargetPaths,
            likelyHealthyMobilePackNotice = detectLikelyHealthyMobilePackNotice(
                items = rematched,
                hasDetectedGameDir = session.detectedGameBanks.isNotEmpty(),
                hasCustomEventOverrides = session.eventOverrides != null,
                preloadedReferenceSizes = session.preloadedReferenceSizes
            )
        )
    }

    /**
     * Imports the enabled files of an already-healthy mobile pack session directly into the
     * voice pack library without running PC-to-Mobile FMOD re-transplantation.
     */
    suspend fun importSessionDirectlyAsMobilePack(
        session: PcAdaptSession,
        packName: String,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<VoicePack> = withContext(Dispatchers.IO) {
        runCatching {
            val enabledItems = session.items.filter { it.enabled && it.sourceFile.exists() }
            require(enabledItems.isNotEmpty()) { "请至少勾选一个需要导入的 .bank 文件" }

            val rawList = enabledItems.map { item ->
                val targetName = item.targetRelativePath
                    .replace('\\', '/')
                    .trim('/')
                    .substringAfterLast('/')
                    .ifBlank { stripDuplicateDownloadSuffix(item.sourceFile.name) }
                targetName to item.sourceFile
            }
            val normalizedMap = VoicePackRepository.normalizeRelativePaths(rawList)
            val installedLower = session.detectedGameBanks
                .map { it.substringAfterLast('/').lowercase() }
                .toSet()
            val filtered = VoicePackRepository.filterImportedBankEntries(normalizedMap, installedLower)
            require(filtered.kept.isNotEmpty()) { "没有可导入的有效手游音频文件" }

            repository.createPackFromStagedFiles(
                name = packName.trim().ifEmpty { session.sourceName },
                author = "本地导入",
                description = "直接作为手游已适配语音包导入 (${filtered.kept.size} 个文件)",
                sourceType = PackSourceType.MOBILE_IMPORT,
                stagedMap = filtered.kept,
                onProgress = onProgress
            ).getOrThrow()
        }
    }

    private fun buildMappingItem(
        srcRel: String,
        file: File,
        bankInfo: FmodBankInfo?,
        gameBanks: List<String>,
        languageTarget: LanguageTarget,
        existingId: String? = null
    ): BankMappingItem {
        val cleanSourceName = stripDuplicateDownloadSuffix(file.name)
        val match = matchPcBankFilename(cleanSourceName, gameBanks, languageTarget)
        val isMasterBank = cleanSourceName.lowercase().startsWith("masterbank")
        val isAssetsBank = cleanSourceName.lowercase().endsWith(".assets.bank")
        val isEmptyAudioBank = bankInfo != null &&
            bankInfo.isRiffFev &&
            bankInfo.totalSubsounds == 0
        val isStrippedNameTable = bankInfo?.hasStrippedNameTable == true
        val isUnmatchedInKnownGameDir = gameBanks.isNotEmpty() && match.confidence == MatchConfidence.UNMATCHED
        val targetLang = detectLanguageFromFilename(match.targetRelativePath)
        val isUnsupportedMobileCrewLang = match.confidence == MatchConfidence.UNMATCHED &&
            targetLang != null &&
            targetLang.canonicalCode !in MOBILE_SUPPORTED_CREW_LANG_SET &&
            file.name.lowercase().contains("crew_dialog")
        val autoEnabled = !isUnsupportedMobileCrewLang && shouldAutoEnableMapping(
            sourceFileName = file.name,
            isValidFmodFile = bankInfo?.isValidFmodFile != false,
            isMetadataOnlyStub = isEmptyAudioBank,
            confidence = match.confidence,
            hasScannedGameDir = gameBanks.isNotEmpty(),
            hasStrippedNameTable = isStrippedNameTable
        )

        val warningNote = buildString {
            if (bankInfo == null || !bankInfo.isValidFmodFile) {
                append("警告: 不是标准 FMOD Bank 头; ")
            }
            if (isMasterBank) {
                append("端游 masterbank 与手游事件图不兼容，已自动取消勾选; ")
            } else if (isEmptyAudioBank && isAssetsBank) {
                append("空占位文件（0 条音频），已自动跳过，避免覆盖手游原版导致无声; ")
            } else if (isEmptyAudioBank) {
                append("仅 PC 事件元数据（无音轨），手游须保留原版 .bank 索引，已自动取消勾选; ")
            } else if (isStrippedNameTable) {
                append("作者打包时剥离了 FSB5 音轨名称表（nameSize = 0），无法自动对齐手游槽位，已自动取消勾选")
            } else if (match.confidence == MatchConfidence.POOLED_SFX) {
                append("端游分拆音效池 -> 聚合移植到 ${match.targetRelativePath}")
            } else if (isUnsupportedMobileCrewLang) {
                append("手游成员组当前仅支持中/英/俄/德/日/法 6 种语言，已自动跳过（可点击上方强制映射到中文等槽位）")
            } else if (isUnmatchedInKnownGameDir) {
                append("手游 sound 目录无对应文件，已自动跳过（如需强行保留或改名映射可手动勾选）")
            }
            if (!isUnmatchedInKnownGameDir &&
                !isEmptyAudioBank &&
                !isStrippedNameTable &&
                !isUnsupportedMobileCrewLang &&
                match.confidence != MatchConfidence.POOLED_SFX &&
                match.note.isNotBlank()
            ) {
                append(match.note)
            }
            if (!isMasterBank &&
                !isEmptyAudioBank &&
                !isStrippedNameTable &&
                !isUnsupportedMobileCrewLang &&
                match.confidence != MatchConfidence.POOLED_SFX &&
                (bankInfo?.totalSubsounds ?: 0) > 0 &&
                match.confidence != MatchConfidence.UNMATCHED
            ) {
                if (isNotEmpty()) append(" · ")
                val targetBase = match.targetRelativePath.substringAfterLast('/')
                val isPreloadedLobbyBank =
                    targetBase.equals("mobile_base.assets.bank", ignoreCase = true) ||
                        targetBase.equals("mobile.assets.bank", ignoreCase = true)
                if (isPreloadedLobbyBank) {
                    append("原位等长替换（保留大厅与空战偏移防爆音）")
                } else {
                    append("将以手游原版为模板无损移植音轨")
                }
            }
        }.trim()

        return BankMappingItem(
            id = existingId ?: UUID.randomUUID().toString().take(8),
            sourceRelativePath = srcRel,
            sourceFile = file,
            targetRelativePath = match.targetRelativePath,
            confidence = match.confidence,
            bankInfo = bankInfo,
            enabled = autoEnabled,
            note = warningNote
        )
    }

    suspend fun buildMobilePack(
        session: PcAdaptSession,
        packName: String,
        author: String = "PC 端游适配",
        isCancelled: () -> Boolean = { false },
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<VoicePack> = withContext(Dispatchers.IO) {
        runCatching {
            val enabledItems = session.items.filter { it.enabled && it.targetRelativePath.isNotBlank() }
            require(enabledItems.isNotEmpty()) { "请至少勾选一个要转换的 .bank 文件" }

            val templateCacheDir = File(session.stagingDir, "mobile_templates").apply { mkdirs() }
            val transplantedDir = File(session.stagingDir, "transplanted").apply { mkdirs() }
            val provider = storageManager.requireActiveProvider().getOrNull()
            val soundRoot = configStore.current.resolvedSoundDir.trimEnd('/')

            val boostedDir = File(session.stagingDir, "boosted").apply { mkdirs() }
            val boostActive = session.volumeBoost.isActive
            val hasVorbisSource = enabledItems.any { item ->
                item.bankInfo?.fsb5Blocks?.any { it.mode == com.wtmt.voicechanger.fmod.Fsb5Mode.VORBIS } == true
            } || session.eventOverrides?.assetsBankInfo?.fsb5Blocks?.any {
                it.mode == com.wtmt.voicechanger.fmod.Fsb5Mode.VORBIS
            } == true
            val vorbisDecoderFactory: (() -> SampleDecoderSession)? = if (boostActive || hasVorbisSource) {
                FsbVorbisRebuilder.ensureLoaded(context)
                val factory: () -> SampleDecoderSession = { FsbVorbisBatchDecoder() }
                factory
            } else {
                null
            }

            val stagedMap = linkedMapOf<String, File>()
            val stagedMatchScore = mutableMapOf<String, Int>()
            var transplantedBanks = 0
            var pooledTransplantedBanks = 0
            var totalMatchedTracks = 0
            var totalEventOverrideTracks = 0
            var totalMobileSlots = 0
            var rawCopiedBanks = 0
            var zeroMatchSkippedBanks = 0
            var emptySkippedBanks = 0
            var strippedNameTableSkippedBanks = 0
            var missingPoolTemplateCount = 0
            var lastPoolErrorMessage: String? = null
            var boostedTracksCount = 0

            val regularItems = enabledItems.filter { it.confidence != MatchConfidence.POOLED_SFX }
            val rawPooledItems = enabledItems.filter { it.confidence == MatchConfidence.POOLED_SFX }
            val validPooledFiles = mutableListOf<File>()
            for (item in rawPooledItems) {
                when {
                    (item.bankInfo?.totalSubsounds ?: 0) <= 0 -> emptySkippedBanks++
                    item.bankInfo?.hasStrippedNameTable == true -> strippedNameTableSkippedBanks++
                    else -> validPooledFiles.add(item.sourceFile)
                }
            }
            val poolTargets = if (validPooledFiles.isNotEmpty()) {
                session.sfxPoolTargetPaths.ifEmpty {
                    resolveAvailableSfxPoolTargets(session.detectedGameBanks)
                }.ifEmpty { MOBILE_SFX_POOL_TARGETS }
            } else {
                emptyList()
            }
            val totalWorkSteps = maxOf(1, regularItems.size + poolTargets.size)

            regularItems.forEachIndexed { idx, item ->
                if (isCancelled()) throw CancellationException("用户已终止生成")
                val target = item.targetRelativePath.replace('\\', '/').trimStart('/')
                val baseP = 0.05f + 0.70f * (idx.toFloat() / totalWorkSteps)
                val stepSpan = 0.70f / totalWorkSteps
                val transplantSpan = if (boostActive) stepSpan * 0.35f else stepSpan

                val hasAudioTracks = (item.bankInfo?.totalSubsounds ?: 0) > 0
                if (!hasAudioTracks) {
                    emptySkippedBanks++
                    return@forEachIndexed
                }

                val applicableOverrides = if (target.lowercase().contains("crew_dialogs_ground")) {
                    session.eventOverrides
                } else {
                    null
                }

                if (item.bankInfo?.hasStrippedNameTable == true && applicableOverrides == null) {
                    strippedNameTableSkippedBanks++
                    return@forEachIndexed
                }

                val templateFile: File? = resolveMobileTemplateBank(
                    targetRelativePath = target,
                    provider = provider,
                    soundRoot = soundRoot,
                    cacheDir = templateCacheDir
                )

                val targetFileName = target.substringAfterLast('/')
                val isPreloadedLobbyBank = PreloadedBankGuard.isPreloadedBankPath(target)
                var producedFile: File? = item.sourceFile
                var matchScore = 0
                var didInPlaceBoost = false
                if (templateFile != null) {
                    onProgress(
                        baseP,
                        if (isPreloadedLobbyBank) {
                            "正在原位替换 $targetFileName（防大厅与空战爆音）..."
                        } else {
                            "正在无损移植 $targetFileName..."
                        }
                    )
                    val outBank = File(transplantedDir, "${idx}_${target.replace('/', '_')}")
                    val transplantRes = FmodBankRepacker.transplantMatchingSamples(
                        mobileTemplateFile = templateFile,
                        pcSourceFile = item.sourceFile,
                        outputFile = outBank,
                        eventOverrides = applicableOverrides,
                        externalSampleDecoderFactory = vorbisDecoderFactory,
                        preserveFixedOffsets = isPreloadedLobbyBank,
                        volumeBoost = if (isPreloadedLobbyBank) session.volumeBoost else VolumeBoostPreset.ORIGINAL,
                        isCancelled = isCancelled,
                        onProgress = { subP, subMsg ->
                            onProgress(baseP + transplantSpan * subP, subMsg)
                        }
                    )

                    if (transplantRes.isSuccess) {
                        val tr = transplantRes.getOrThrow()
                        if (tr.matchedCount > 0) {
                            producedFile = outBank
                            matchScore = tr.matchedCount
                            transplantedBanks++
                            totalMatchedTracks += tr.matchedCount
                            totalEventOverrideTracks += tr.eventOverrideCount
                            totalMobileSlots += tr.totalMobileSlots
                            if (isPreloadedLobbyBank && boostActive) {
                                didInPlaceBoost = true
                                boostedTracksCount += tr.matchedCount
                            }
                        } else {
                            // 0 matching track names against mobile template: copying raw PC bank would silence the game
                            producedFile = null
                            zeroMatchSkippedBanks++
                        }
                    } else {
                        val err = transplantRes.exceptionOrNull()
                        if (err is CancellationException) throw err
                        if (item.bankInfo?.hasCorruptedSndh == true) {
                            val errMsg = err?.message ?: "重铸失败"
                            throw IllegalStateException(
                                "${target.substringAfterLast('/')} 结构已损坏且重铸失败（$errMsg），已拦截直接复制，避免游戏爆音"
                            )
                        }
                        // Fallback only if template itself could not be parsed as FMOD FSB5
                        rawCopiedBanks++
                    }
                } else {
                    if (item.bankInfo?.hasCorruptedSndh == true) {
                        throw IllegalStateException(
                            "未读取到手游原版 ${target.substringAfterLast('/')} 模板，已拦截直接复制损坏文件（请确认存储权限已就绪）"
                        )
                    }
                    rawCopiedBanks++
                }

                val candidateFile = producedFile ?: return@forEachIndexed
                val existingScore = stagedMatchScore[target]
                if (existingScore != null && matchScore < existingScore) {
                    return@forEachIndexed
                }

                var finalFile = candidateFile
                if (boostActive && !didInPlaceBoost && !isPreloadedLobbyBank) {
                    val boostOut = File(boostedDir, "${idx}_${target.replace('/', '_')}")
                    boostOut.parentFile?.mkdirs()
                    val boostStart = baseP + transplantSpan
                    val boostSpan = stepSpan - transplantSpan
                    val boostedCount = FmodBankRepacker.repackAllAudioBlocks(
                        sourceBankFile = finalFile,
                        outputMode = Fsb5Mode.FADPCM,
                        outputFile = boostOut,
                        volumeBoost = session.volumeBoost,
                        externalSampleDecoderFactory = vorbisDecoderFactory,
                        isCancelled = isCancelled,
                        onProgress = { subP, subMsg ->
                            onProgress(
                                boostStart + boostSpan * subP,
                                "音量增强 (${session.volumeBoost.shortLabel}): $subMsg"
                            )
                        }
                    ).getOrThrow()
                    if (boostedCount > 0 && boostOut.exists()) {
                        finalFile = boostOut
                        boostedTracksCount += boostedCount
                    }
                }

                stagedMap[target] = finalFile
                stagedMatchScore[target] = matchScore
            }

            // Multi-source pool aggregation for PC split SFX banks (tanks_* / aircraft_* -> mobile_tanks / mobile_base / mobile)
            poolTargets.forEachIndexed { poolIdx, rawTarget ->
                if (isCancelled()) throw CancellationException("用户已终止生成")
                val target = rawTarget.replace('\\', '/').trimStart('/')
                if (target in stagedMap) return@forEachIndexed

                val stepIndex = regularItems.size + poolIdx
                val baseP = 0.05f + 0.70f * (stepIndex.toFloat() / totalWorkSteps)
                val stepSpan = 0.70f / totalWorkSteps
                val transplantSpan = if (boostActive) stepSpan * 0.35f else stepSpan

                val templateFile = resolveMobileTemplateBank(
                    targetRelativePath = target,
                    provider = provider,
                    soundRoot = soundRoot,
                    cacheDir = templateCacheDir
                )
                if (templateFile == null) {
                    missingPoolTemplateCount++
                    return@forEachIndexed
                }

                val targetFileName = target.substringAfterLast('/')
                val isPreloadedLobbyBank = PreloadedBankGuard.isPreloadedBankPath(target)

                onProgress(
                    baseP,
                    if (isPreloadedLobbyBank) {
                        "正在聚合原位替换 $targetFileName（${validPooledFiles.size} 个源池 · 防爆音）..."
                    } else {
                        "正在聚合重铸 $targetFileName（${validPooledFiles.size} 个源池）..."
                    }
                )
                val outBank = File(transplantedDir, "pool_${poolIdx}_${target.replace('/', '_')}")
                val transplantRes = FmodBankRepacker.transplantMatchingSamplesFromPool(
                    mobileTemplateFile = templateFile,
                    pcSourceFiles = validPooledFiles,
                    outputFile = outBank,
                    externalSampleDecoderFactory = vorbisDecoderFactory,
                    preserveFixedOffsets = isPreloadedLobbyBank,
                    volumeBoost = if (isPreloadedLobbyBank) session.volumeBoost else VolumeBoostPreset.ORIGINAL,
                    isCancelled = isCancelled,
                    onProgress = { subP, subMsg ->
                        onProgress(baseP + transplantSpan * subP, "$targetFileName: $subMsg")
                    }
                )
                if (transplantRes.isFailure) {
                    val err = transplantRes.exceptionOrNull()
                    if (err is CancellationException) throw err
                    lastPoolErrorMessage = err?.message?.takeIf { it.isNotBlank() } ?: lastPoolErrorMessage
                    return@forEachIndexed
                }
                val tr = transplantRes.getOrThrow()
                if (tr.matchedCount <= 0) {
                    zeroMatchSkippedBanks++
                    runCatching { outBank.delete() }
                    return@forEachIndexed
                }

                var finalFile = outBank
                var didInPlaceBoost = false
                if (isPreloadedLobbyBank && boostActive) {
                    didInPlaceBoost = true
                    boostedTracksCount += tr.matchedCount
                }
                if (boostActive && !didInPlaceBoost && !isPreloadedLobbyBank) {
                    val boostOut = File(boostedDir, "pool_${poolIdx}_${target.replace('/', '_')}")
                    boostOut.parentFile?.mkdirs()
                    val boostStart = baseP + transplantSpan
                    val boostSpan = stepSpan - transplantSpan
                    val boostedCount = FmodBankRepacker.repackAllAudioBlocks(
                        sourceBankFile = finalFile,
                        outputMode = Fsb5Mode.FADPCM,
                        outputFile = boostOut,
                        volumeBoost = session.volumeBoost,
                        externalSampleDecoderFactory = vorbisDecoderFactory,
                        isCancelled = isCancelled,
                        onProgress = { subP, subMsg ->
                            onProgress(
                                boostStart + boostSpan * subP,
                                "音量增强 (${session.volumeBoost.shortLabel}): $subMsg"
                            )
                        }
                    ).getOrThrow()
                    if (boostedCount > 0 && boostOut.exists()) {
                        finalFile = boostOut
                        boostedTracksCount += boostedCount
                    }
                }

                stagedMap[target] = finalFile
                stagedMatchScore[target] = tr.matchedCount
                transplantedBanks++
                pooledTransplantedBanks++
                totalMatchedTracks += tr.matchedCount
                totalMobileSlots += tr.totalMobileSlots
            }

            if (isCancelled()) throw CancellationException("用户已终止生成")
            require(stagedMap.isNotEmpty()) {
                buildEmptyStageErrorMessage(
                    zeroMatchSkippedBanks = zeroMatchSkippedBanks,
                    emptySkippedBanks = emptySkippedBanks,
                    strippedNameTableSkippedBanks = strippedNameTableSkippedBanks,
                    missingPoolTemplateCount = missingPoolTemplateCount,
                    lastPoolErrorMessage = lastPoolErrorMessage
                )
            }

            val skippedHint = buildList {
                if (strippedNameTableSkippedBanks > 0) add("跳过 $strippedNameTableSkippedBanks 个无音轨名表文件")
                if (zeroMatchSkippedBanks > 0) add("跳过 $zeroMatchSkippedBanks 个无匹配音轨文件")
                if (emptySkippedBanks > 0) add("跳过 $emptySkippedBanks 个空占位文件")
            }.joinToString("、")
            val overrideHint = if (totalEventOverrideTracks > 0) "（含事件图还原 $totalEventOverrideTracks 条自定义语音）" else ""
            val poolHint = if (pooledTransplantedBanks > 0) "（${validPooledFiles.size} 个分拆源聚合至 $pooledTransplantedBanks 个手游大 Bank）" else ""
            val baseDesc = when {
                transplantedBanks > 0 && rawCopiedBanks == 0 ->
                    "PC 端游无损音轨移植 · 匹配 $totalMatchedTracks/$totalMobileSlots 条音轨$overrideHint$poolHint"
                transplantedBanks > 0 ->
                    "无损移植 $transplantedBanks 个 Bank（$totalMatchedTracks/$totalMobileSlots 条音轨$overrideHint$poolHint），另直接映射 $rawCopiedBanks 个"
                else ->
                    "由 PC 端游语音包转换，共 ${stagedMap.size} 个 Bank（未读取到手游原版模板，仅做文件名映射）"
            }.let { if (skippedHint.isNotBlank()) "$it · $skippedHint" else it }
            val desc = if (boostActive && boostedTracksCount > 0) {
                "$baseDesc · 音量增强: ${session.volumeBoost.shortLabel}"
            } else {
                baseDesc
            }

            repository.createPackFromStagedFiles(
                name = packName.trim().ifEmpty { "${session.sourceName} (手游适配)" },
                author = author,
                description = desc,
                sourceType = PackSourceType.PC_ADAPTED,
                stagedMap = stagedMap,
                adapterEngineVersion = CURRENT_ADAPTER_ENGINE_VERSION,
                onProgress = { p, msg -> onProgress(0.75f + p * 0.25f, msg) }
            ).getOrThrow()
        }
    }

    private suspend fun resolveMobileTemplateBank(
        targetRelativePath: String,
        provider: com.wtmt.voicechanger.storage.StorageProvider?,
        soundRoot: String,
        cacheDir: File
    ): File? {
        // 1. Prefer untouched original mobile bank from our local Backup Vault
        repository.getOriginalBackupFile(targetRelativePath)?.let { return it }

        // 2. Otherwise copy from the installed game /files/sound/ directory
        if (provider == null) return null
        val gameAbsPath = "$soundRoot/$targetRelativePath"
        if (!provider.exists(gameAbsPath)) return null

        val localCopy = File(cacheDir, targetRelativePath)
        localCopy.parentFile?.mkdirs()
        return if (provider.copyFromGame(gameAbsPath, localCopy).isSuccess && localCopy.exists() && localCopy.length() > 0L) {
            localCopy
        } else {
            null
        }
    }

    fun disposeSession(session: PcAdaptSession?) {
        val dir = session?.stagingDir ?: return
        if (!dir.exists()) return
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            Thread({ runCatching { dir.deleteRecursively() } }, "wtm-cleanup-pc-staging").apply {
                isDaemon = true
                start()
            }
        } else {
            runCatching { dir.deleteRecursively() }
        }
    }

    private suspend fun fetchInstalledGameBankEntries(): List<GameFileEntry> {
        val provider = storageManager.requireActiveProvider().getOrNull() ?: return emptyList()
        val root = configStore.current.resolvedSoundDir
        return provider.listFiles(root, recursive = true)
            .getOrDefault(emptyList())
            .filter { !it.isDirectory && it.name.lowercase().endsWith(".bank") }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    data class MatchDecision(
        val targetRelativePath: String,
        val confidence: MatchConfidence,
        val note: String = ""
    )

    data class DetectedLanguage(
        val canonicalCode: String,
        val displayName: String,
        val supportedByMobile: Boolean = canonicalCode in MOBILE_SUPPORTED_CREW_LANG_SET
    ) {
        val chipLabel: String get() = "$displayName (_$canonicalCode)"
    }

    data class CoveredLanguagesSummary(
        val languages: List<DetectedLanguage>,
        val nonLanguageFileCount: Int
    ) {
        val coversChinese: Boolean get() = languages.any { it.canonicalCode == "zh" }
        val unsupportedMobileLanguages: List<DetectedLanguage>
            get() = languages.filter { !it.supportedByMobile }
    }

    companion object {
        val MOBILE_SFX_POOL_TARGETS = listOf(
            "mobile_tanks.assets.bank",
            "mobile_base.assets.bank",
            "mobile.assets.bank"
        )

        private val PC_SPLIT_SFX_PREFIXES = listOf(
            "tanks_",
            "aircraft_",
            "ships_",
            "weapons_",
            "explosions_",
            "engines_",
            "effects_",
            "ambient_",
            "objects_",
            "helicopters_"
        )

        fun isPcSplitSfxBank(fileName: String): Boolean {
            val clean = stripDuplicateDownloadSuffix(fileName).lowercase()
            if (!clean.endsWith(".assets.bank")) return false
            if (clean.startsWith("masterbank") || clean.contains("crew_dialog")) return false
            return PC_SPLIT_SFX_PREFIXES.any { prefix ->
                clean.startsWith(prefix) || clean.startsWith("_$prefix")
            }
        }

        fun resolveAvailableSfxPoolTargets(installedGameBanks: List<String>): List<String> {
            if (installedGameBanks.isEmpty()) return emptyList()
            val byFileNameLower = installedGameBanks.associateBy { it.substringAfterLast('/').lowercase() }
            return MOBILE_SFX_POOL_TARGETS.mapNotNull { byFileNameLower[it] }
        }

        fun buildStrippedNameTableNotice(
            items: List<BankMappingItem>,
            hasCustomEventOverrides: Boolean
        ): String? {
            if (hasCustomEventOverrides) return null
            val audioItems = items.filter { (it.bankInfo?.totalSubsounds ?: 0) > 0 }
            if (audioItems.isEmpty()) return null
            val strippedCount = audioItems.count { it.bankInfo?.hasStrippedNameTable == true }
            if (strippedCount == 0) return null
            return if (strippedCount == audioItems.size) {
                "检测到该端游包内 $strippedCount 个音频文件在打包时均被作者剥离了 FSB5 音轨名称表（nameSize = 0），无法自动按名称对齐手游槽位，暂不支持自动无损移植。"
            } else {
                "检测到包内有 $strippedCount 个音频文件在打包时被剥离了 FSB5 音轨名称表（nameSize = 0），无法自动对齐手游槽位，已自动取消勾选。"
            }
        }

        fun buildPooledSfxNotice(
            items: List<BankMappingItem>,
            sfxPoolTargetPaths: List<String>
        ): String? {
            val pooledCount = items.count { it.confidence == MatchConfidence.POOLED_SFX && it.enabled }
            if (pooledCount <= 0) return null
            if (sfxPoolTargetPaths.isEmpty()) {
                return "已识别 $pooledCount 个端游分拆音效 Bank，请先在「设置」授予游戏目录权限以读取 mobile_tanks / mobile_base / mobile 模板后再聚合移植。"
            }
            val targetsText = sfxPoolTargetPaths.joinToString(" / ") { it.substringAfterLast('/') }
            return "已识别 $pooledCount 个端游分拆音效 Bank，将合并构建统一音轨样本池并按精确音轨名聚合移植到 $targetsText（mobile_base 与 mobile 保持原位等长替换防爆音）。"
        }

        fun buildEmptyStageErrorMessage(
            zeroMatchSkippedBanks: Int,
            emptySkippedBanks: Int,
            strippedNameTableSkippedBanks: Int,
            missingPoolTemplateCount: Int = 0,
            lastPoolErrorMessage: String? = null
        ): String = when {
            strippedNameTableSkippedBanks > 0 ->
                "所选 Bank 在打包时被作者剥离了 FSB5 音轨名称表（nameSize = 0），无法自动对齐手游槽位，暂不支持无损移植"
            missingPoolTemplateCount > 0 ->
                "未读取到手游原版音效模板（mobile_tanks / mobile_base / mobile），请先在「设置」授予游戏目录权限后再进行聚合移植"
            !lastPoolErrorMessage.isNullOrBlank() ->
                "音效池聚合移植失败：$lastPoolErrorMessage"
            zeroMatchSkippedBanks > 0 ->
                "所选 Bank 与手游原版音轨名均无匹配（已拦截空替换），请勾选包含车组语音的语言文件（如 _de / _en / _ru / _zh）"
            emptySkippedBanks > 0 ->
                "所选 Bank 均为 0 音频空占位文件，请改勾选包含实际音轨的语言文件"
            else -> "未能生成有效的手游 .bank 文件"
        }

        fun shouldAutoEnableMapping(
            sourceFileName: String,
            isValidFmodFile: Boolean,
            isMetadataOnlyStub: Boolean,
            confidence: MatchConfidence,
            hasScannedGameDir: Boolean,
            hasStrippedNameTable: Boolean = false
        ): Boolean {
            if (!isValidFmodFile) return false
            if (sourceFileName.lowercase().startsWith("masterbank")) return false
            if (isMetadataOnlyStub) return false
            if (hasStrippedNameTable) return false
            if (hasScannedGameDir && confidence == MatchConfidence.UNMATCHED) return false
            return true
        }

        /**
         * When multiple enabled source banks map to the same mobile target path (e.g. under a forced
         * language target like ZH where _de, _en, _ru all map to _crew_dialogs_ground_new_zh.assets.bank),
         * keep only the highest-quality candidate checked so later files never silently overwrite earlier ones.
         */
        fun deduplicateTargetCollisions(items: List<BankMappingItem>): List<BankMappingItem> {
            val enabledByTarget = items
                .filter {
                    it.enabled &&
                        it.confidence != MatchConfidence.POOLED_SFX &&
                        it.targetRelativePath.isNotBlank()
                }
                .groupBy { it.targetRelativePath.replace('\\', '/').trimStart('/').lowercase() }

            val winnersByTarget = mutableMapOf<String, BankMappingItem>()
            for ((targetKey, group) in enabledByTarget) {
                if (group.size <= 1) continue
                val winner = group.maxWithOrNull(
                    compareBy<BankMappingItem> { (it.bankInfo?.totalSubsounds ?: 0) > 0 }
                        .thenBy { it.confidence == MatchConfidence.EXACT || it.confidence == MatchConfidence.NORMALIZED }
                        .thenBy { item ->
                            item.bankInfo?.fsb5Blocks?.any { block ->
                                block.samples.any { it.name.startsWith("voice_message_", ignoreCase = true) }
                            } == true
                        }
                        .thenBy { it.bankInfo?.totalSubsounds ?: 0 }
                        .thenBy { it.sourceFile.length() }
                ) ?: continue
                winnersByTarget[targetKey] = winner
            }

            if (winnersByTarget.isEmpty()) return items

            return items.map { item ->
                if (!item.enabled || item.targetRelativePath.isBlank()) return@map item
                val key = item.targetRelativePath.replace('\\', '/').trimStart('/').lowercase()
                val winner = winnersByTarget[key] ?: return@map item
                if (item.id == winner.id) {
                    item
                } else {
                    val winnerName = winner.sourceRelativePath.substringAfterLast('/')
                    item.copy(
                        enabled = false,
                        note = "与「$winnerName」映射到同一手游目标，已自动取消勾选防覆盖（如需改用此语言版本，取消另一项后勾选即可）"
                    )
                }
            }
        }

        val MOBILE_SUPPORTED_CREW_LANGS = listOf("zh", "en", "ru", "de", "ja", "fr")
        val MOBILE_SUPPORTED_CREW_LANG_SET = MOBILE_SUPPORTED_CREW_LANGS.toSet()

        private val LANG_ALIASES = mapOf(
            "en_us" to "en",
            "en_gb" to "en",
            "en_au" to "en",
            "en_za" to "en",
            "us" to "en",
            "uk" to "en",
            "ur" to "ru",
            "su" to "ru",
            "cn" to "zh",
            "zh_cn" to "zh",
            "zh_tw" to "zh",
            "zh_hk" to "zh",
            "jp" to "ja",
            "kr" to "ko",
            "se" to "sv",
            "cz" to "cs",
            "sp" to "es",
            "he" to "il",
            "nw" to "no"
        )

        private val LANG_DISPLAY_NAMES = mapOf(
            "zh" to "中文",
            "en" to "英语",
            "ru" to "俄语",
            "de" to "德语",
            "ja" to "日语",
            "fr" to "法语",
            "it" to "意大利语",
            "sv" to "瑞典语",
            "pl" to "波兰语",
            "ko" to "韩语",
            "il" to "希伯来语",
            "cs" to "捷克语",
            "hu" to "匈牙利语",
            "tr" to "土耳其语",
            "es" to "西班牙语",
            "pt" to "葡萄牙语",
            "fi" to "芬兰语",
            "nl" to "荷兰语",
            "no" to "挪威语",
            "ar" to "阿拉伯语",
            "el" to "希腊语",
            "hi" to "印地语",
            "id" to "印尼语",
            "lt" to "立陶宛语",
            "sr" to "塞尔维亚语",
            "th" to "泰语",
            "vi" to "越南语"
        )

        private const val LANG_CODE_GROUP =
            "en_us|en_gb|en_au|en_za|zh_cn|zh_tw|zh_hk|en|us|uk|zh|cn|ru|ur|su|de|ja|jp|fr|it|pl|ko|kr|sv|se|il|he|cs|cz|hu|tr|es|sp|pt|fi|nl|no|nw|ar|el|hi|id|lt|sr|th|vi"

        private val LANG_SUFFIX_REGEX = Regex(
            "^(.+?)_($LANG_CODE_GROUP)$",
            RegexOption.IGNORE_CASE
        )

        private val LANG_MID_NEW_REGEX = Regex(
            "^(.+?)_($LANG_CODE_GROUP)_new$",
            RegexOption.IGNORE_CASE
        )

        private val DUPLICATE_DOWNLOAD_SUFFIX_REGEX =
            Regex("\\s*\\(\\d+\\)(?=\\.assets\\.bank$|\\.bank$|\\.fsb$)", RegexOption.IGNORE_CASE)

        /**
         * Strips browser/QQ/WeChat duplicate-download suffixes like `(1)`, `(4)`, ` (2)` right before
         * `.bank` / `.assets.bank` / `.fsb` (e.g. `mobile_base.assets(4).bank` -> `mobile_base.assets.bank`).
         */
        fun stripDuplicateDownloadSuffix(fileName: String): String {
            val base = fileName.replace('\\', '/').substringAfterLast('/')
            return DUPLICATE_DOWNLOAD_SUFFIX_REGEX.replace(base, "")
        }

        /**
         * Detects when a pack opened in the PC Adapter is already a healthy, mobile-ready pack
         * (no corrupted SNDH/SND chunks, no Vorbis cannon banks requiring FADPCM cross-codec rebuild,
         * no PC custom event graph, and all enabled audio items already exact-match installed game files).
         */
        fun detectLikelyHealthyMobilePackNotice(
            items: List<BankMappingItem>,
            hasDetectedGameDir: Boolean,
            hasCustomEventOverrides: Boolean,
            preloadedReferenceSizes: Map<String, Long> = emptyMap()
        ): String? {
            if (!hasDetectedGameDir || hasCustomEventOverrides) return null
            val activeAudioItems = items.filter { it.enabled && (it.bankInfo?.totalSubsounds ?: 0) > 0 }
            if (activeAudioItems.isEmpty()) return null
            if (activeAudioItems.any { it.bankInfo?.hasCorruptedSndh == true }) return null
            if (activeAudioItems.any { it.bankInfo?.hasStrippedNameTable == true }) return null
            if (preloadedReferenceSizes.isNotEmpty()) {
                val hasOffsetMismatch = activeAudioItems.any { item ->
                    val targetLow = item.targetRelativePath.substringAfterLast('/').lowercase()
                    val refSize = preloadedReferenceSizes[targetLow] ?: return@any false
                    val srcLen = item.sourceFile.length()
                    srcLen > 0L && srcLen != refSize
                }
                if (hasOffsetMismatch) return null
            }

            val hasVorbisCannonBank = activeAudioItems.any { item ->
                val targetLow = item.targetRelativePath.substringAfterLast('/').lowercase()
                val isCannonBank = targetLow == "mobile_base.assets.bank" ||
                    targetLow == "mobile_tanks.assets.bank" ||
                    targetLow == "mobile.assets.bank"
                isCannonBank && item.bankInfo?.primaryMode == Fsb5Mode.VORBIS
            }
            if (hasVorbisCannonBank) return null

            val allExact = activeAudioItems.all { it.confidence == MatchConfidence.EXACT }
            if (!allExact) return null

            return "检测到这可能已是完好的「手游已适配语音包」（文件名与结构均已匹配手游），无需重复适配转换。建议直接点击下方「直接作为手游包导入」更快且保留原包结构；仅在需要强改语言槽位或叠加音量增强时才需继续转换。"
        }

        fun detectLanguageFromFilename(fileName: String): DetectedLanguage? {
            val baseName = stripDuplicateDownloadSuffix(fileName)
            val low = baseName.lowercase()
            val stem = when {
                low.endsWith(".assets.bank") -> baseName.dropLast(".assets.bank".length)
                low.endsWith(".bank") -> baseName.dropLast(".bank".length)
                low.endsWith(".fsb") -> baseName.dropLast(".fsb".length)
                else -> baseName
            }.trimStart('_')

            val rawLang = LANG_SUFFIX_REGEX.matchEntire(stem)?.groupValues?.get(2)?.lowercase()
                ?: LANG_MID_NEW_REGEX.matchEntire(stem)?.groupValues?.get(2)?.lowercase()
                ?: return null
            val canonical = LANG_ALIASES[rawLang] ?: rawLang
            val display = LANG_DISPLAY_NAMES[canonical] ?: canonical.uppercase()
            return DetectedLanguage(canonicalCode = canonical, displayName = display)
        }

        /**
         * Increment ONLY when a PC-to-Mobile bank adaptation/transplantation bugfix materially
         * improves generated `.bank` compatibility so previously converted packs from older app
         * versions display a dismissible "建议重新适配" hint.
         *
         * History:
         * - 0: Legacy packs built before v2.11.0
         * - 1: v2.11.0+ (event-graph resolver, empty-stub filter, collision deduplication, 6-lang slots)
         */
        const val CURRENT_ADAPTER_ENGINE_VERSION: Int = 1

        fun summarizeCoveredLanguages(items: List<BankMappingItem>): CoveredLanguagesSummary {
            val activePaths = items
                .filter { it.enabled && it.targetRelativePath.isNotBlank() }
                .map { it.targetRelativePath }
            return summarizePackCoveredLanguages(activePaths)
        }

        fun summarizePackCoveredLanguages(relativePaths: Collection<String>): CoveredLanguagesSummary {
            val seen = LinkedHashMap<String, DetectedLanguage>()
            var nonLangCount = 0
            for (rel in relativePaths) {
                if (rel.isBlank()) continue
                val detected = detectLanguageFromFilename(rel)
                if (detected != null) {
                    seen.putIfAbsent(detected.canonicalCode, detected)
                } else {
                    nonLangCount++
                }
            }
            val ordered = seen.values.sortedWith(
                compareBy<DetectedLanguage> {
                    val idx = MOBILE_SUPPORTED_CREW_LANGS.indexOf(it.canonicalCode)
                    if (idx >= 0) idx else 100
                }.thenBy { it.canonicalCode }
            )
            return CoveredLanguagesSummary(
                languages = ordered,
                nonLanguageFileCount = nonLangCount
            )
        }

        fun formatPackLanguagesBadge(relativePaths: Collection<String>): String? {
            val langs = summarizePackCoveredLanguages(relativePaths).languages
            return when (langs.size) {
                0 -> null
                1 -> "${langs[0].displayName} (_${langs[0].canonicalCode})"
                2 -> "${langs[0].displayName} / ${langs[1].displayName}"
                else -> "${langs[0].displayName} / ${langs[1].displayName} 等${langs.size}语"
            }
        }

        /**
         * Matches a PC War Thunder .bank filename against actual installed WTM files in /files/sound/,
         * applying leading-underscore normalization, .assets.bank pairing, and language remapping.
         */
        fun matchPcBankFilename(
            sourceFileName: String,
            installedGameBanks: List<String>,
            languageTarget: LanguageTarget
        ): MatchDecision {
            val normalizedFileName = stripDuplicateDownloadSuffix(sourceFileName)
            val isAssetsBank = normalizedFileName.lowercase().endsWith(".assets.bank")
            val ext = if (isAssetsBank) ".assets.bank" else ".bank"
            val stem = normalizedFileName.dropLast(ext.length)

            // Build lookup maps of installed game banks (case-insensitive)
            val byFileNameLower = installedGameBanks.associateBy { it.substringAfterLast('/').lowercase() }

            if (languageTarget == LanguageTarget.KEEP_ORIGINAL) {
                if (installedGameBanks.isEmpty()) {
                    return MatchDecision(normalizedFileName, MatchConfidence.EXACT)
                }
                byFileNameLower[normalizedFileName.lowercase()]?.let { exactPath ->
                    return MatchDecision(exactPath, MatchConfidence.EXACT)
                }
                return MatchDecision(
                    targetRelativePath = normalizedFileName,
                    confidence = MatchConfidence.UNMATCHED,
                    note = "游戏目录未找到同名文件，可点击手动指定"
                )
            }

            // Parse stem into (baseWithoutLeadingUnderscore, langCode?)
            val cleanStem = stem.trimStart('_')
            val suffixMatch = LANG_SUFFIX_REGEX.matchEntire(cleanStem)
            val midNewMatch = if (suffixMatch == null) LANG_MID_NEW_REGEX.matchEntire(cleanStem) else null
            val coreBase = suffixMatch?.groupValues?.get(1)
                ?: midNewMatch?.groupValues?.get(1)
                ?: cleanStem
            val rawLang = (suffixMatch?.groupValues?.get(2) ?: midNewMatch?.groupValues?.get(2))?.lowercase()
            val normalizedLang = rawLang?.let { LANG_ALIASES[it] ?: it }

            // Determine desired language suffix
            val desiredLang = when {
                !languageTarget.code.isNullOrEmpty() && rawLang != null -> languageTarget.code
                !languageTarget.code.isNullOrEmpty() && coreBase.lowercase().contains("crew_dialog") -> languageTarget.code
                else -> normalizedLang
            }

            // 1. Exact filename match (when AUTO_MATCH)
            if (languageTarget == LanguageTarget.AUTO_MATCH) {
                byFileNameLower[normalizedFileName.lowercase()]?.let { exactPath ->
                    val langLabel = detectLanguageFromFilename(exactPath)?.displayName
                    val strippedNote = if (!normalizedFileName.equals(sourceFileName.substringAfterLast('/'), ignoreCase = true)) {
                        "已自动忽略重复下载后缀 · "
                    } else ""
                    val noteText = if (langLabel != null) "${strippedNote}文件名精确匹配 ($langLabel)" else strippedNote.trimEnd(' ', '·')
                    return MatchDecision(exactPath, MatchConfidence.EXACT, noteText)
                }
            }

            // 2. Try candidate variations against installed game banks
            // Include bidirectional War Thunder PC <-> Mobile stem aliases (e.g. crew_dialogs_ground <-> crew_dialogs_ground_new)
            val baseVariants = buildList {
                add(coreBase)
                if (coreBase.equals("crew_dialogs_ground", ignoreCase = true)) {
                    add("crew_dialogs_ground_new")
                } else if (coreBase.lowercase().endsWith("_new")) {
                    add(coreBase.dropLast(4))
                } else {
                    add("${coreBase}_new")
                }
                if (coreBase.contains("dialogs")) {
                    val alt = coreBase.replace("dialogs", "dialog")
                    add(alt)
                    if (alt.lowercase().endsWith("_new")) add(alt.dropLast(4)) else add("${alt}_new")
                } else if (coreBase.contains("dialog")) {
                    val alt = coreBase.replace("dialog", "dialogs")
                    add(alt)
                    if (alt.lowercase().endsWith("_new")) add(alt.dropLast(4)) else add("${alt}_new")
                }
            }.distinct()

            val candidateStems = buildList {
                if (desiredLang != null) {
                    for (base in baseVariants) {
                        add("${base}_$desiredLang")
                        add("_${base}_$desiredLang")
                        // Also check aliases in reverse (e.g. zh -> cn, ja -> jp, ru -> ur, en -> en_us, cs -> cz, es -> sp)
                        for ((alias, canonical) in LANG_ALIASES) {
                            if (canonical == desiredLang) {
                                add("${base}_$alias")
                                add("_${base}_$alias")
                            }
                        }
                    }
                } else {
                    for (base in baseVariants) {
                        add(base)
                        add("_$base")
                    }
                }
            }.distinct()

            for (cand in candidateStems) {
                val candFull = "$cand$ext".lowercase()
                byFileNameLower[candFull]?.let { matchedPath ->
                    val conf = if (!languageTarget.code.isNullOrEmpty() && rawLang != desiredLang) {
                        MatchConfidence.LANGUAGE_REMAPPED
                    } else {
                        MatchConfidence.NORMALIZED
                    }
                    val detectedLabel = detectLanguageFromFilename(matchedPath)?.displayName
                    val langSuffix = if (detectedLabel != null) " ($detectedLabel)" else ""
                    val noteText = when {
                        coreBase.equals("crew_dialogs_ground", ignoreCase = true) &&
                            matchedPath.lowercase().contains("ground_new") ->
                            "自动匹配手游 ground_new 槽位$langSuffix"
                        matchedPath.substringAfterLast('/').lowercase() != sourceFileName.lowercase() ->
                            "自动映射为游戏目录文件$langSuffix"
                        else -> ""
                    }
                    return MatchDecision(
                        targetRelativePath = matchedPath,
                        confidence = conf,
                        note = noteText
                    )
                }
            }

            // 2.5. PC split SFX banks (e.g. tanks_*, aircraft_*) -> aggregate pool into mobile_tanks / mobile_base / mobile
            if (isPcSplitSfxBank(normalizedFileName)) {
                val availablePoolTargets = if (installedGameBanks.isNotEmpty()) {
                    resolveAvailableSfxPoolTargets(installedGameBanks)
                } else {
                    MOBILE_SFX_POOL_TARGETS
                }
                if (availablePoolTargets.isNotEmpty()) {
                    val targetSummary = availablePoolTargets.joinToString(" / ") { it.substringAfterLast('/') }
                    return MatchDecision(
                        targetRelativePath = targetSummary,
                        confidence = MatchConfidence.POOLED_SFX,
                        note = if (installedGameBanks.isNotEmpty()) {
                            "端游分拆音效池 -> 聚合移植到 $targetSummary"
                        } else {
                            "端游分拆音效池 -> 需先授予游戏目录权限以聚合移植到 $targetSummary"
                        }
                    )
                }
            }

            // 3. No exact match in installed dir (or game dir not scanned yet): construct smart mobile target filename
            val prefix = if (stem.startsWith("_")) "_" else ""
            val smartBase = if (isAssetsBank && coreBase.equals("crew_dialogs_ground", ignoreCase = true)) {
                "crew_dialogs_ground_new"
            } else {
                coreBase
            }
            val fallbackName = if (desiredLang != null) {
                "$prefix${smartBase}_$desiredLang$ext"
            } else {
                sourceFileName
            }

            // When game directory was scanned and Step 1/2 found no matching mobile bank,
            // it MUST stay UNMATCHED (even under forced language targets like ZH/EN) so it defaults to skipped.
            val conf = if (installedGameBanks.isEmpty() && !languageTarget.code.isNullOrEmpty() && desiredLang != rawLang) {
                MatchConfidence.LANGUAGE_REMAPPED
            } else {
                MatchConfidence.UNMATCHED
            }
            return MatchDecision(
                targetRelativePath = fallbackName,
                confidence = conf,
                note = if (installedGameBanks.isEmpty()) "未读取游戏目录，请先授权以启用原版模板无损移植" else "游戏目录未找到同名文件，可点击手动指定"
            )
        }
    }
}
