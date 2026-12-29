package com.wtmt.voicechanger.adapter

/**
 * Pure Kotlin PC -> Mobile bank filename matching, language detection and pool target helpers,
 * extracted from [PcVoicePackAdapter]. No Android, storage or repository dependencies live here.
 */
object PcBankFilenameMatcher {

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

    data class MatchDecision(
        val targetRelativePath: String,
        val confidence: MatchConfidence,
        val note: String = ""
    )

    data class DetectedLanguage(
        val canonicalCode: String,
        val displayName: String,
        val supportedByMobile: Boolean = canonicalCode in PcBankFilenameMatcher.MOBILE_SUPPORTED_CREW_LANG_SET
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

    /**
     * Strips browser/QQ/WeChat duplicate-download suffixes like `(1)`, `(4)`, ` (2)` right before
     * `.bank` / `.assets.bank` / `.fsb` (e.g. `mobile_base.assets(4).bank` -> `mobile_base.assets.bank`).
     */
    fun stripDuplicateDownloadSuffix(fileName: String): String {
        val base = fileName.replace('\\', '/').substringAfterLast('/')
        return DUPLICATE_DOWNLOAD_SUFFIX_REGEX.replace(base, "")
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
        languageTarget: LanguageTarget,
        precomputedByFileNameLower: Map<String, String>? = null
    ): MatchDecision {
        val normalizedFileName = stripDuplicateDownloadSuffix(sourceFileName)
        val isAssetsBank = normalizedFileName.lowercase().endsWith(".assets.bank")
        val ext = if (isAssetsBank) ".assets.bank" else ".bank"
        val stem = normalizedFileName.dropLast(ext.length)

        // Build lookup maps of installed game banks (case-insensitive)
        val byFileNameLower = precomputedByFileNameLower
            ?: installedGameBanks.associateBy { it.substringAfterLast('/').lowercase() }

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
