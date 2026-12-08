package com.wtmt.voicechanger.adapter

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.wtmt.voicechanger.data.ConfigStore
import com.wtmt.voicechanger.data.PackSourceType
import com.wtmt.voicechanger.data.VoicePack
import com.wtmt.voicechanger.data.VoicePackRepository
import com.wtmt.voicechanger.fmod.FmodBankInfo
import com.wtmt.voicechanger.fmod.FmodBankParser
import com.wtmt.voicechanger.storage.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipInputStream

enum class LanguageTarget(val label: String, val code: String?) {
    AUTO_MATCH("智能匹配手机游戏目录", null),
    ZH("强制映射中文 (_zh)", "zh"),
    EN("强制映射英文 (_en)", "en"),
    RU("强制映射俄文 (_ru)", "ru"),
    DE("强制映射德文 (_de)", "de"),
    JA("强制映射日文 (_ja)", "ja"),
    KEEP_ORIGINAL("保持原文件名", "")
}

enum class MatchConfidence(val label: String) {
    EXACT("精确匹配"),
    NORMALIZED("命名规范化匹配"),
    LANGUAGE_REMAPPED("语言槽位重映射"),
    UNMATCHED("未在游戏目录找到（将直接复制）")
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
    val languageTarget: LanguageTarget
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
            val extracted = mutableListOf<Pair<String, File>>()
            var skipped = 0

            val ins = context.contentResolver.openInputStream(uri)
                ?: error("无法读取所选 ZIP 文件")

            ins.use { rawIn ->
                ZipInputStream(BufferedInputStream(rawIn)).use { zis ->
                    val canonicalRoot = stagingDir.canonicalPath + File.separator
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        if (entry.isDirectory) {
                            zis.closeEntry()
                            continue
                        }
                        val norm = entry.name.replace('\\', '/').trimStart('/')
                        if (norm.contains("__MACOSX/") || !norm.lowercase().endsWith(".bank")) {
                            skipped++
                            zis.closeEntry()
                            continue
                        }
                        val outFile = File(stagingDir, norm)
                        if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                            error("非法 ZIP 路径: $norm")
                        }
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            while (true) {
                                val r = zis.read(buf)
                                if (r <= 0) break
                                fos.write(buf, 0, r)
                            }
                        }
                        extracted.add(norm to outFile)
                        zis.closeEntry()
                    }
                }
            }

            if (extracted.isEmpty()) {
                stagingDir.deleteRecursively()
                error("未在压缩包中找到任何 .bank 音频文件")
            }

            buildSession(sourceName, stagingDir, extracted, skipped, languageTarget)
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

            fun walk(doc: DocumentFile, prefix: String) {
                for (child in doc.listFiles()) {
                    val name = child.name ?: continue
                    val rel = if (prefix.isEmpty()) name else "$prefix/$name"
                    if (child.isDirectory) {
                        walk(child, rel)
                    } else if (child.isFile) {
                        if (!name.lowercase().endsWith(".bank")) {
                            skipped++
                            continue
                        }
                        val outFile = File(stagingDir, rel)
                        outFile.parentFile?.mkdirs()
                        context.contentResolver.openInputStream(child.uri)?.use { input ->
                            FileOutputStream(outFile).use { output ->
                                input.copyTo(output, 64 * 1024)
                            }
                        }
                        if (outFile.exists()) extracted.add(rel to outFile)
                    }
                }
            }
            walk(rootDoc, "")

            if (extracted.isEmpty()) {
                stagingDir.deleteRecursively()
                error("文件夹内未找到任何 .bank 文件")
            }

            buildSession(sourceName, stagingDir, extracted, skipped, languageTarget)
        }
    }

    private suspend fun buildSession(
        sourceName: String,
        stagingDir: File,
        extracted: List<Pair<String, File>>,
        skipped: Int,
        languageTarget: LanguageTarget
    ): PcAdaptSession {
        val gameBanks = fetchInstalledGameBankNames()
        val items = extracted.map { (srcRel, file) ->
            val bankInfo = FmodBankParser.parse(file).getOrNull()
            val match = matchPcBankFilename(file.name, gameBanks, languageTarget)
            val isMasterBank = file.name.lowercase().startsWith("masterbank")
            val warningNote = buildString {
                if (bankInfo == null || !bankInfo.isValidFmodFile) {
                    append("警告: 不是标准 FMOD Bank 头; ")
                }
                if (isMasterBank) {
                    append("提示: 端游 masterbank 通常与手游事件版本不同，建议默认关闭勾选; ")
                }
                if (match.note.isNotBlank()) append(match.note)
            }.trim()

            BankMappingItem(
                sourceRelativePath = srcRel,
                sourceFile = file,
                targetRelativePath = match.targetRelativePath,
                confidence = match.confidence,
                bankInfo = bankInfo,
                enabled = !isMasterBank && (bankInfo?.isValidFmodFile != false),
                note = warningNote
            )
        }.sortedBy { it.sourceRelativePath.lowercase() }

        return PcAdaptSession(
            sourceName = sourceName.substringBeforeLast('.'),
            stagingDir = stagingDir,
            items = items,
            detectedGameBanks = gameBanks,
            skippedFilesCount = skipped,
            languageTarget = languageTarget
        )
    }

    fun rematchSession(session: PcAdaptSession, newTarget: LanguageTarget): PcAdaptSession {
        val rematched = session.items.map { item ->
            val match = matchPcBankFilename(item.sourceFile.name, session.detectedGameBanks, newTarget)
            item.copy(
                targetRelativePath = match.targetRelativePath,
                confidence = match.confidence
            )
        }
        return session.copy(items = rematched, languageTarget = newTarget)
    }

    suspend fun buildMobilePack(
        session: PcAdaptSession,
        packName: String,
        author: String = "PC 端游适配",
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<VoicePack> = withContext(Dispatchers.IO) {
        runCatching {
            val enabledItems = session.items.filter { it.enabled && it.targetRelativePath.isNotBlank() }
            require(enabledItems.isNotEmpty()) { "请至少勾选一个要转换的 .bank 文件" }

            val stagedMap = linkedMapOf<String, File>()
            for (item in enabledItems) {
                val target = item.targetRelativePath.replace('\\', '/').trimStart('/')
                stagedMap[target] = item.sourceFile
            }

            repository.createPackFromStagedFiles(
                name = packName.trim().ifEmpty { "${session.sourceName} (手游适配)" },
                author = author,
                description = "由 PC 端游语音包转换，共 ${stagedMap.size} 个 Bank（${session.languageTarget.label}）",
                sourceType = PackSourceType.PC_ADAPTED,
                stagedMap = stagedMap,
                onProgress = onProgress
            ).getOrThrow()
        }
    }

    fun disposeSession(session: PcAdaptSession?) {
        runCatching { session?.stagingDir?.deleteRecursively() }
    }

    private suspend fun fetchInstalledGameBankNames(): List<String> {
        val provider = storageManager.requireActiveProvider().getOrNull() ?: return emptyList()
        val root = configStore.current.resolvedSoundDir
        return provider.listFiles(root, recursive = true)
            .getOrDefault(emptyList())
            .filter { !it.isDirectory && it.name.lowercase().endsWith(".bank") }
            .map { it.relativePath }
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

    companion object {
        private val LANG_ALIASES = mapOf(
            "en_us" to "en",
            "en_gb" to "en",
            "us" to "en",
            "uk" to "en",
            "ur" to "ru",
            "su" to "ru",
            "cn" to "zh",
            "zh_cn" to "zh",
            "zh_tw" to "zh",
            "jp" to "ja",
            "kr" to "ko",
            "se" to "sv"
        )

        private val LANG_SUFFIX_REGEX = Regex(
            "^(.+?)_(en_us|en_gb|zh_cn|zh_tw|en|us|uk|zh|cn|ru|ur|su|de|ja|jp|fr|it|pl|ko|kr|sv|se|il|cs|hu|tr|es|pt)$",
            RegexOption.IGNORE_CASE
        )

        /**
         * Matches a PC War Thunder .bank filename against actual installed WTM files in /files/sound/,
         * applying leading-underscore normalization, .assets.bank pairing, and language remapping.
         */
        fun matchPcBankFilename(
            sourceFileName: String,
            installedGameBanks: List<String>,
            languageTarget: LanguageTarget
        ): MatchDecision {
            val isAssetsBank = sourceFileName.lowercase().endsWith(".assets.bank")
            val ext = if (isAssetsBank) ".assets.bank" else ".bank"
            val stem = sourceFileName.dropLast(ext.length)

            if (languageTarget == LanguageTarget.KEEP_ORIGINAL) {
                return MatchDecision(sourceFileName, MatchConfidence.EXACT)
            }

            // Build lookup maps of installed game banks (case-insensitive)
            val byFileNameLower = installedGameBanks.associateBy { it.substringAfterLast('/').lowercase() }

            // Parse stem into (baseWithoutLeadingUnderscore, langCode?)
            val cleanStem = stem.trimStart('_')
            val langMatch = LANG_SUFFIX_REGEX.matchEntire(cleanStem)
            val coreBase = langMatch?.groupValues?.get(1) ?: cleanStem
            val rawLang = langMatch?.groupValues?.get(2)?.lowercase()
            val normalizedLang = rawLang?.let { LANG_ALIASES[it] ?: it }

            // Determine desired language suffix
            val desiredLang = when {
                !languageTarget.code.isNullOrEmpty() && rawLang != null -> languageTarget.code
                !languageTarget.code.isNullOrEmpty() && coreBase.lowercase().contains("crew_dialog") -> languageTarget.code
                else -> normalizedLang
            }

            // 1. Exact filename match (when AUTO_MATCH)
            if (languageTarget == LanguageTarget.AUTO_MATCH) {
                byFileNameLower[sourceFileName.lowercase()]?.let { exactPath ->
                    return MatchDecision(exactPath, MatchConfidence.EXACT)
                }
            }

            // 2. Try candidate variations against installed game banks
            val candidateStems = buildList {
                if (desiredLang != null) {
                    add("${coreBase}_$desiredLang")
                    add("_${coreBase}_$desiredLang")
                    // Also check aliases in reverse (e.g. zh -> cn, ja -> jp, ru -> ur, en -> en_us)
                    for ((alias, canonical) in LANG_ALIASES) {
                        if (canonical == desiredLang) {
                            add("${coreBase}_$alias")
                            add("_${coreBase}_$alias")
                        }
                    }
                    // Handle singular/plural dialog vs dialogs variation across WT updates
                    if (coreBase.contains("dialogs")) {
                        val alt = coreBase.replace("dialogs", "dialog")
                        add("${alt}_$desiredLang")
                        add("_${alt}_$desiredLang")
                    } else if (coreBase.contains("dialog")) {
                        val alt = coreBase.replace("dialog", "dialogs")
                        add("${alt}_$desiredLang")
                        add("_${alt}_$desiredLang")
                    }
                } else {
                    add(cleanStem)
                    add("_$cleanStem")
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
                    return MatchDecision(
                        targetRelativePath = matchedPath,
                        confidence = conf,
                        note = if (matchedPath.substringAfterLast('/').lowercase() != sourceFileName.lowercase()) {
                            "自动映射为游戏目录文件"
                        } else ""
                    )
                }
            }

            // 3. No exact match in installed dir (or game dir not scanned yet): construct clean target filename
            val prefix = if (stem.startsWith("_")) "_" else ""
            val fallbackName = if (desiredLang != null) {
                "$prefix${coreBase}_$desiredLang$ext"
            } else {
                sourceFileName
            }

            val conf = if (!languageTarget.code.isNullOrEmpty() && desiredLang != rawLang) {
                MatchConfidence.LANGUAGE_REMAPPED
            } else {
                MatchConfidence.UNMATCHED
            }
            return MatchDecision(
                targetRelativePath = fallbackName,
                confidence = conf,
                note = if (installedGameBanks.isEmpty()) "未读取游戏目录，可手动调整目标名" else "游戏目录未找到同名文件，可点击手动指定"
            )
        }
    }
}
