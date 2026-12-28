package com.wtmt.voicechanger

import com.wtmt.voicechanger.adapter.BankMappingItem
import com.wtmt.voicechanger.adapter.LanguageTarget
import com.wtmt.voicechanger.adapter.MatchConfidence
import com.wtmt.voicechanger.adapter.PcVoicePackAdapter
import com.wtmt.voicechanger.data.PackContentCategory
import com.wtmt.voicechanger.data.PackContentDetector
import com.wtmt.voicechanger.data.PackSourceType
import com.wtmt.voicechanger.data.VoicePack
import com.wtmt.voicechanger.data.VoicePackFile
import com.wtmt.voicechanger.data.VoicePackRepository
import com.wtmt.voicechanger.fmod.FmodBankInfo
import com.wtmt.voicechanger.fmod.Fsb5ContainerInfo
import com.wtmt.voicechanger.fmod.Fsb5Mode
import com.wtmt.voicechanger.fmod.Fsb5SampleInfo
import com.wtmt.voicechanger.fmod.ResolvedEventOverrides
import com.wtmt.voicechanger.fmod.SndhOffsetMode
import com.wtmt.voicechanger.storage.PathSafetyGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PcAdapterAndPathTest {

    private val sampleInstalledWtmBanks = listOf(
        "crew_dialogs_ground_zh.assets.bank",
        "crew_dialogs_ground_en.assets.bank",
        "crew_dialogs_ground_ru.assets.bank",
        "crew_dialogs_naval_zh.assets.bank",
        "crew_dialogs_common_zh.assets.bank"
    )

    @Test
    fun matchesLeadingUnderscoreAndLanguageAliasesAutomatically() {
        val m1 = PcVoicePackAdapter.matchPcBankFilename(
            sourceFileName = "_crew_dialogs_ground_zh.assets.bank",
            installedGameBanks = sampleInstalledWtmBanks,
            languageTarget = LanguageTarget.AUTO_MATCH
        )
        assertEquals("crew_dialogs_ground_zh.assets.bank", m1.targetRelativePath)
        assertEquals(MatchConfidence.NORMALIZED, m1.confidence)

        val m2 = PcVoicePackAdapter.matchPcBankFilename(
            sourceFileName = "_crew_dialogs_ground_en_us.assets.bank",
            installedGameBanks = sampleInstalledWtmBanks,
            languageTarget = LanguageTarget.AUTO_MATCH
        )
        assertEquals("crew_dialogs_ground_en.assets.bank", m2.targetRelativePath)
        assertEquals(MatchConfidence.NORMALIZED, m2.confidence)

        val m3 = PcVoicePackAdapter.matchPcBankFilename(
            sourceFileName = "_crew_dialogs_ground_ur.assets.bank",
            installedGameBanks = sampleInstalledWtmBanks,
            languageTarget = LanguageTarget.AUTO_MATCH
        )
        assertEquals("crew_dialogs_ground_ru.assets.bank", m3.targetRelativePath)
        assertEquals(MatchConfidence.NORMALIZED, m3.confidence)
    }

    @Test
    fun remapsForeignPcVoicePackToChineseSlot() {
        val remapped = PcVoicePackAdapter.matchPcBankFilename(
            sourceFileName = "_crew_dialogs_ground_de.assets.bank",
            installedGameBanks = sampleInstalledWtmBanks,
            languageTarget = LanguageTarget.ZH
        )
        assertEquals("crew_dialogs_ground_zh.assets.bank", remapped.targetRelativePath)
        assertEquals(MatchConfidence.LANGUAGE_REMAPPED, remapped.confidence)
    }

    @Test
    fun mapsPcGroundBankToMobileGroundNewBank() {
        val wtm2026Installed = listOf(
            "_crew_dialogs_common_zh.assets.bank",
            "_crew_dialogs_ground_new_zh.assets.bank",
            "_crew_dialogs_ground_new_en.assets.bank"
        )
        val m1 = PcVoicePackAdapter.matchPcBankFilename(
            sourceFileName = "_crew_dialogs_ground_zh.assets.bank",
            installedGameBanks = wtm2026Installed,
            languageTarget = LanguageTarget.AUTO_MATCH
        )
        assertEquals("_crew_dialogs_ground_new_zh.assets.bank", m1.targetRelativePath)
        assertEquals(MatchConfidence.NORMALIZED, m1.confidence)

        val m2 = PcVoicePackAdapter.matchPcBankFilename(
            sourceFileName = "_crew_dialogs_ground_en.assets.bank",
            installedGameBanks = wtm2026Installed,
            languageTarget = LanguageTarget.ZH
        )
        assertEquals("_crew_dialogs_ground_new_zh.assets.bank", m2.targetRelativePath)
        assertEquals(MatchConfidence.LANGUAGE_REMAPPED, m2.confidence)
    }

    @Test
    fun normalizesNestedSoundModZipPaths() {
        val dummy1 = File("a.bank")
        val dummy2 = File("b.bank")
        val normalized = VoicePackRepository.normalizeRelativePaths(
            listOf(
                "GuP_VoicePack/sound/mod/crew_dialogs_ground_zh.assets.bank" to dummy1,
                "GuP_VoicePack/sound/mod/crew_dialogs_naval_zh.assets.bank" to dummy2
            )
        )
        assertEquals(
            setOf("crew_dialogs_ground_zh.assets.bank", "crew_dialogs_naval_zh.assets.bank"),
            normalized.keys
        )

        // Arbitrary nested folders (e.g. 主包/副包/deep/nested) are flattened directly to bare bank filenames
        val tmpDir = kotlin.io.path.createTempDirectory("wtm_norm_test").toFile()
        try {
            val fBase = File(tmpDir, "base.bank").apply { writeBytes(ByteArray(2048)) }
            val fTanks = File(tmpDir, "tanks.bank").apply { writeBytes(ByteArray(1024)) }
            val fMobile = File(tmpDir, "mobile.bank").apply { writeBytes(ByteArray(4096)) }
            val fStubDup = File(tmpDir, "dup_small.bank").apply { writeBytes(ByteArray(64)) }
            val flattened = VoicePackRepository.normalizeRelativePaths(
                listOf(
                    "SEROKOV/主包/mobile_base.assets.bank" to fBase,
                    "SEROKOV/副包/mobile_tanks.assets.bank" to fTanks,
                    "任意目录/深层/mobile.assets.bank" to fMobile,
                    "其他目录/mobile_base.assets.bank" to fStubDup
                )
            )
            assertEquals(
                setOf("mobile_base.assets.bank", "mobile_tanks.assets.bank", "mobile.assets.bank"),
                flattened.keys
            )
            assertEquals(fBase, flattened["mobile_base.assets.bank"])
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun autoSkipsUnmatchedPcBanksWhenGameDirectoryIsScanned() {
        // When mobile sound directory was scanned, PC-only unmatched banks default to skipped
        assertFalse(
            PcVoicePackAdapter.shouldAutoEnableMapping(
                sourceFileName = "_crew_dialogs_aircraft_zh.assets.bank",
                isValidFmodFile = true,
                isMetadataOnlyStub = false,
                confidence = MatchConfidence.UNMATCHED,
                hasScannedGameDir = true
            )
        )
        // Matched banks remain auto-enabled
        assertTrue(
            PcVoicePackAdapter.shouldAutoEnableMapping(
                sourceFileName = "_crew_dialogs_ground_zh.assets.bank",
                isValidFmodFile = true,
                isMetadataOnlyStub = false,
                confidence = MatchConfidence.NORMALIZED,
                hasScannedGameDir = true
            )
        )
        // If user hasn't connected game dir yet (offline conversion), valid audio banks stay enabled
        assertTrue(
            PcVoicePackAdapter.shouldAutoEnableMapping(
                sourceFileName = "_crew_dialogs_ground_zh.assets.bank",
                isValidFmodFile = true,
                isMetadataOnlyStub = false,
                confidence = MatchConfidence.UNMATCHED,
                hasScannedGameDir = false
            )
        )
    }

    @Test
    fun unmatchedPcBankStaysUnmatchedAndSkippedUnderForcedLanguageOrKeepOriginal() {
        val wtmInstalled = listOf(
            "_crew_dialogs_common_zh.assets.bank",
            "_crew_dialogs_ground_new_zh.assets.bank"
        )
        // PC-only file under forced ZH language target must still be UNMATCHED when absent from mobile dir
        val forcedZhUnmatched = PcVoicePackAdapter.matchPcBankFilename(
            sourceFileName = "_crew_dialogs_aircraft_en.assets.bank",
            installedGameBanks = wtmInstalled,
            languageTarget = LanguageTarget.ZH
        )
        assertEquals(MatchConfidence.UNMATCHED, forcedZhUnmatched.confidence)
        assertFalse(
            PcVoicePackAdapter.shouldAutoEnableMapping(
                sourceFileName = "_crew_dialogs_aircraft_en.assets.bank",
                isValidFmodFile = true,
                isMetadataOnlyStub = false,
                confidence = forcedZhUnmatched.confidence,
                hasScannedGameDir = true
            )
        )

        // KEEP_ORIGINAL must also detect missing files as UNMATCHED
        val keepOrigUnmatched = PcVoicePackAdapter.matchPcBankFilename(
            sourceFileName = "_crew_dialogs_aircraft_zh.assets.bank",
            installedGameBanks = wtmInstalled,
            languageTarget = LanguageTarget.KEEP_ORIGINAL
        )
        assertEquals(MatchConfidence.UNMATCHED, keepOrigUnmatched.confidence)
        assertFalse(
            PcVoicePackAdapter.shouldAutoEnableMapping(
                sourceFileName = "_crew_dialogs_aircraft_zh.assets.bank",
                isValidFmodFile = true,
                isMetadataOnlyStub = false,
                confidence = keepOrigUnmatched.confidence,
                hasScannedGameDir = true
            )
        )

        // KEEP_ORIGINAL still matches exact files present in mobile dir
        val keepOrigExact = PcVoicePackAdapter.matchPcBankFilename(
            sourceFileName = "_crew_dialogs_common_zh.assets.bank",
            installedGameBanks = wtmInstalled,
            languageTarget = LanguageTarget.KEEP_ORIGINAL
        )
        assertEquals(MatchConfidence.EXACT, keepOrigExact.confidence)
        assertTrue(
            PcVoicePackAdapter.shouldAutoEnableMapping(
                sourceFileName = "_crew_dialogs_common_zh.assets.bank",
                isValidFmodFile = true,
                isMetadataOnlyStub = false,
                confidence = keepOrigExact.confidence,
                hasScannedGameDir = true
            )
        )
    }

    @Test
    fun deduplicatesCollidingTargetsPreferringRichestVoiceBank() {
        fun fakeBank(name: String, sampleNames: List<String>): FmodBankInfo {
            val samples = sampleNames.mapIndexed { idx, sName ->
                Fsb5SampleInfo(
                    index = idx,
                    name = sName,
                    sampleRate = 44100,
                    channels = 1,
                    numSamples = 44100,
                    dataOffsetInFsbData = 0L,
                    dataSize = 1024L
                )
            }
            val blocks = if (samples.isEmpty()) emptyList() else listOf(
                Fsb5ContainerInfo(
                    blockIndex = 0,
                    fileOffset = 0L,
                    totalSize = 1024L,
                    version = 1,
                    baseHeaderSize = 60,
                    mode = Fsb5Mode.VORBIS,
                    numSamples = samples.size,
                    sampleHeaderSize = 16L,
                    nameTableSize = 32L,
                    dataSize = 1024L,
                    dataFileOffset = 108L,
                    hashBytes = ByteArray(16),
                    samples = samples
                )
            )
            return FmodBankInfo(
                fileName = name,
                fileSize = 4096L,
                isRiffFev = true,
                fmodVersion = 142,
                compatVersion = 1,
                chunks = emptyList(),
                sndhMode = SndhOffsetMode.NONE,
                sndhHeaderValue = null,
                sndhEntries = emptyList(),
                fsb5Blocks = blocks
            )
        }

        val target = "_crew_dialogs_ground_new_zh.assets.bank"
        val items = listOf(
            BankMappingItem(
                id = "de",
                sourceRelativePath = "_crew_dialogs_ground_de.assets.bank",
                sourceFile = File("_crew_dialogs_ground_de.assets.bank"),
                targetRelativePath = target,
                confidence = MatchConfidence.LANGUAGE_REMAPPED,
                bankInfo = fakeBank("_crew_dialogs_ground_de.assets.bank", List(1502) { "voice_message_$it" }),
                enabled = true
            ),
            BankMappingItem(
                id = "ru",
                sourceRelativePath = "_crew_dialogs_ground_ru.assets.bank",
                sourceFile = File("_crew_dialogs_ground_ru.assets.bank"),
                targetRelativePath = target,
                confidence = MatchConfidence.LANGUAGE_REMAPPED,
                bankInfo = fakeBank("_crew_dialogs_ground_ru.assets.bank", List(1242) { "voice_message_$it" }),
                enabled = true
            ),
            BankMappingItem(
                id = "aux",
                sourceRelativePath = "crew_dialogs_ground.assets.bank",
                sourceFile = File("crew_dialogs_ground.assets.bank"),
                targetRelativePath = target,
                confidence = MatchConfidence.LANGUAGE_REMAPPED,
                bankInfo = fakeBank("crew_dialogs_ground.assets.bank", List(113) { "Koleda_Voice_$it" }),
                enabled = true
            ),
            BankMappingItem(
                id = "zh_empty",
                sourceRelativePath = "_crew_dialogs_ground_zh.assets.bank",
                sourceFile = File("_crew_dialogs_ground_zh.assets.bank"),
                targetRelativePath = target,
                confidence = MatchConfidence.NORMALIZED,
                bankInfo = fakeBank("_crew_dialogs_ground_zh.assets.bank", emptyList()),
                enabled = true
            )
        )

        val deduped = PcVoicePackAdapter.deduplicateTargetCollisions(items).associateBy { it.id }
        assertTrue(deduped.getValue("de").enabled)
        assertFalse(deduped.getValue("ru").enabled)
        assertFalse(deduped.getValue("aux").enabled)
        assertFalse(deduped.getValue("zh_empty").enabled)
    }

    @Test
    fun matchesCustomEventOverridesToMobileVariantSlots() {
        val dummyInfo = FmodBankInfo(
            fileName = "crew_dialogs_ground.assets.bank",
            fileSize = 1024L,
            isRiffFev = true,
            fmodVersion = 142,
            compatVersion = 140,
            chunks = emptyList(),
            sndhMode = SndhOffsetMode.NONE,
            sndhHeaderValue = null,
            sndhEntries = emptyList(),
            fsb5Blocks = emptyList()
        )
        val overrides = ResolvedEventOverrides(
            assetsBankFile = File("crew_dialogs_ground.assets.bank"),
            assetsBankInfo = dummyInfo,
            eventLeafToSampleIndices = mapOf(
                "voice_message_commander_target" to listOf(1, 2),
                "voice_message_commander_target_tank" to listOf(10, 11, 12),
                "voice_message_loader_weve_been_hit" to listOf(20, 21)
            ),
            resolvedEventCount = 3,
            uniqueClipCount = 7
        )

        // Exact match
        assertEquals(listOf(20, 21), overrides.findSampleIndicesForMobileSlot("voice_message_loader_weve_been_hit"))
        // Variant suffix match (_v1, _v2)
        assertEquals(listOf(20, 21), overrides.findSampleIndicesForMobileSlot("voice_message_loader_weve_been_hit_v2"))
        // Longest prefix wins (target_tank beats target)
        assertEquals(listOf(10, 11, 12), overrides.findSampleIndicesForMobileSlot("voice_message_commander_target_tank_v1"))
        // Unrelated slot returns null
        assertEquals(null, overrides.findSampleIndicesForMobileSlot("voice_message_driver_reverse_v1"))
    }

    @Test
    fun detectsLanguagesFromFilenamesAndSummarizesCoveredLanguages() {
        assertEquals("zh", PcVoicePackAdapter.detectLanguageFromFilename("_crew_dialogs_ground_new_zh.assets.bank")?.canonicalCode)
        assertEquals("中文", PcVoicePackAdapter.detectLanguageFromFilename("_crew_dialogs_ground_zh_cn.assets.bank")?.displayName)
        assertEquals("en", PcVoicePackAdapter.detectLanguageFromFilename("_crew_dialogs_ground_en_au.assets.bank")?.canonicalCode)
        assertEquals("de", PcVoicePackAdapter.detectLanguageFromFilename("_crew_dialogs_ground_de.assets.bank")?.canonicalCode)
        assertEquals("cs", PcVoicePackAdapter.detectLanguageFromFilename("_crew_dialogs_ground_cz.assets.bank")?.canonicalCode)
        assertEquals("es", PcVoicePackAdapter.detectLanguageFromFilename("_crew_dialogs_ground_sp.assets.bank")?.canonicalCode)
        assertEquals("il", PcVoicePackAdapter.detectLanguageFromFilename("_crew_dialogs_ground_he.assets.bank")?.canonicalCode)
        assertEquals("zh", PcVoicePackAdapter.detectLanguageFromFilename("_crew_dialogs_ground_zh_new.assets.bank")?.canonicalCode)
        assertEquals(null, PcVoicePackAdapter.detectLanguageFromFilename("aircraft_gui.assets.bank"))

        // Bidirectional _new matching in AUTO_MATCH
        val reverseMatch = PcVoicePackAdapter.matchPcBankFilename(
            sourceFileName = "_crew_dialogs_ground_new_zh.assets.bank",
            installedGameBanks = sampleInstalledWtmBanks,
            languageTarget = LanguageTarget.AUTO_MATCH
        )
        assertEquals("crew_dialogs_ground_zh.assets.bank", reverseMatch.targetRelativePath)
        assertEquals(MatchConfidence.NORMALIZED, reverseMatch.confidence)

        // Covered language summary respects enabled items only and orders zh first
        val summary = PcVoicePackAdapter.summarizeCoveredLanguages(
            listOf(
                BankMappingItem(
                    id = "1",
                    sourceRelativePath = "_crew_dialogs_ground_de.assets.bank",
                    sourceFile = File("de.bank"),
                    targetRelativePath = "_crew_dialogs_ground_new_de.assets.bank",
                    confidence = MatchConfidence.NORMALIZED,
                    bankInfo = null,
                    enabled = true
                ),
                BankMappingItem(
                    id = "2",
                    sourceRelativePath = "_crew_dialogs_ground_zh.assets.bank",
                    sourceFile = File("zh.bank"),
                    targetRelativePath = "_crew_dialogs_ground_new_zh.assets.bank",
                    confidence = MatchConfidence.EXACT,
                    bankInfo = null,
                    enabled = true
                ),
                BankMappingItem(
                    id = "3",
                    sourceRelativePath = "_crew_dialogs_ground_ru.assets.bank",
                    sourceFile = File("ru.bank"),
                    targetRelativePath = "_crew_dialogs_ground_new_ru.assets.bank",
                    confidence = MatchConfidence.NORMALIZED,
                    bankInfo = null,
                    enabled = false
                ),
                BankMappingItem(
                    id = "4",
                    sourceRelativePath = "aircraft_gui.assets.bank",
                    sourceFile = File("gui.bank"),
                    targetRelativePath = "aircraft_gui.assets.bank",
                    confidence = MatchConfidence.EXACT,
                    bankInfo = null,
                    enabled = true
                )
            )
        )
        assertEquals(listOf("zh", "de"), summary.languages.map { it.canonicalCode })
        assertTrue(summary.coversChinese)
        assertEquals(1, summary.nonLanguageFileCount)
    }

    @Test
    fun formatsPackLanguageBadgesAndTracksAdapterEngineUpgradePrompts() {
        assertEquals(
            "中文 (_zh)",
            PcVoicePackAdapter.formatPackLanguagesBadge(listOf("_crew_dialogs_ground_new_zh.assets.bank"))
        )
        assertEquals(
            "德语 (_de)",
            PcVoicePackAdapter.formatPackLanguagesBadge(listOf("_crew_dialogs_ground_new_de.assets.bank"))
        )
        assertEquals(
            "中文 / 德语",
            PcVoicePackAdapter.formatPackLanguagesBadge(
                listOf("_crew_dialogs_ground_new_de.assets.bank", "_crew_dialogs_ground_new_zh.assets.bank")
            )
        )
        assertEquals(
            "中文 / 英语 等3语",
            PcVoicePackAdapter.formatPackLanguagesBadge(
                listOf(
                    "_crew_dialogs_ground_new_de.assets.bank",
                    "_crew_dialogs_ground_new_en.assets.bank",
                    "_crew_dialogs_ground_new_zh.assets.bank"
                )
            )
        )
        assertEquals(
            null,
            PcVoicePackAdapter.formatPackLanguagesBadge(listOf("aircraft_gui.assets.bank"))
        )

        val legacyPcPack = VoicePack(
            id = "p1",
            name = "Legacy PC Pack",
            sourceType = PackSourceType.PC_ADAPTED,
            adapterEngineVersion = 0
        )
        assertTrue(legacyPcPack.needsReAdaptPrompt(1))
        assertFalse(legacyPcPack.copy(dismissedReAdaptVersion = 1).needsReAdaptPrompt(1))
        assertTrue(legacyPcPack.copy(dismissedReAdaptVersion = 1).needsReAdaptPrompt(2))

        val freshPcPack = legacyPcPack.copy(adapterEngineVersion = 1)
        assertFalse(freshPcPack.needsReAdaptPrompt(1))
        assertTrue(freshPcPack.needsReAdaptPrompt(2))

        val mobilePack = VoicePack(
            id = "p2",
            name = "Mobile Pack",
            sourceType = PackSourceType.MOBILE_IMPORT,
            adapterEngineVersion = 0
        )
        assertFalse(mobilePack.needsReAdaptPrompt(1))
        assertFalse(mobilePack.needsReAdaptPrompt(2))
    }

    @Test
    fun detectsPackContentCategoriesForGroundAirNavalAndCannon() {
        val serokov = PackContentDetector.detectFromPaths(
            listOf("mobile_base.assets.bank", "mobile_tanks.assets.bank", "mobile.assets.bank")
        )
        assertEquals(setOf(PackContentCategory.CANNON), serokov)
        assertEquals("音效", PackContentDetector.formatSummary(serokov))

        val triService = PackContentDetector.detectFromPaths(
            listOf(
                "_crew_dialogs_ground_new_zh.assets.bank",
                "_crew_dialogs_common_zh.assets.bank",
                "_crew_dialogs_naval_new_en.assets.bank"
            )
        )
        assertEquals(
            setOf(PackContentCategory.GROUND, PackContentCategory.AIR, PackContentCategory.NAVAL),
            triService
        )
        assertEquals("陆战/空战/海战", PackContentDetector.formatSummary(triService))

        val groundAndCannon = PackContentDetector.detectFromPaths(
            listOf("_crew_dialogs_ground_new_de.assets.bank", "mobile_tanks_88mm_kwk36.assets.bank")
        )
        assertEquals(setOf(PackContentCategory.GROUND, PackContentCategory.CANNON), groundAndCannon)
        assertEquals("陆战/音效", PackContentDetector.formatSummary(groundAndCannon))

        // Real ATRI-like pack with 0-byte naval stub, metadata-only naval.bank, aircraft_music, and tanks_effects_radio
        // must ONLY light up GROUND + AIR (never NAVAL or CANNON).
        val atriLike = PackContentDetector.detectFromPackFiles(
            listOf(
                VoicePackFile("_crew_dialogs_ground_zh.assets.bank", 10_000_000L, "h1", "FEV v142 · Vorbis · 1204 条音频", true),
                VoicePackFile("_crew_dialogs_common_zh.assets.bank", 20_000_000L, "h2", "FEV v142 · Vorbis · 1965 条音频", true),
                VoicePackFile("crew_dialogs_naval.assets.bank", 494L, "h3", "FEV v142 · 0 条音频", true),
                VoicePackFile("crew_dialogs_naval.bank", 1_980_000L, "h4", "FEV v142 · 0 条音频", true),
                VoicePackFile("aircraft_music.assets.bank", 60_000_000L, "h5", "FEV v142 · Vorbis · 39 条音频", true),
                VoicePackFile("tanks_effects_radio.assets.bank", 70_000L, "h6", "FEV v142 · Vorbis · 11 条音频", true)
            )
        )
        assertEquals(setOf(PackContentCategory.GROUND, PackContentCategory.AIR), atriLike)
    }

    @Test
    fun filtersImportedBankEntriesAgainstInstalledGameDir() {
        val tmpDir = kotlin.io.path.createTempDirectory("wtm_import_filter").toFile()
        try {
            val fCommon = File(tmpDir, "common.bank").apply { writeBytes(ByteArray(2048)) }
            val fMusic = File(tmpDir, "music.bank").apply { writeBytes(ByteArray(4096)) }
            val fMaster = File(tmpDir, "master.bank").apply { writeBytes(ByteArray(1024)) }
            val fEmpty = File(tmpDir, "empty.bank").apply { writeBytes(ByteArray(0)) }

            val input = linkedMapOf(
                "_crew_dialogs_common_zh.assets.bank" to fCommon,
                "aircraft_music.assets.bank" to fMusic,
                "masterbank.bank" to fMaster,
                "empty.assets.bank" to fEmpty
            )
            val installed = setOf(
                "_crew_dialogs_common_zh.assets.bank",
                "_crew_dialogs_ground_new_zh.assets.bank",
                "mobile_base.assets.bank"
            )

            val res = VoicePackRepository.filterImportedBankEntries(input, installed)
            assertEquals(setOf("_crew_dialogs_common_zh.assets.bank"), res.kept.keys)
            assertEquals(2, res.skippedSystemOrEmptyCount)
            assertEquals(1, res.skippedNotInGameCount)
            assertFalse(res.fallbackKeptAll)

            // Fallback when none match installed game dir (still excludes masterbank & empty)
            val fallback = VoicePackRepository.filterImportedBankEntries(input, setOf("other.assets.bank"))
            assertEquals(setOf("_crew_dialogs_common_zh.assets.bank", "aircraft_music.assets.bank"), fallback.kept.keys)
            assertTrue(fallback.fallbackKeptAll)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun `classifies cannon-only packs for dual-slot stacking alongside voice packs`() {
        val cannonPack = com.wtmt.voicechanger.data.VoicePack(
            id = "p_cannon",
            name = "SEROKOV",
            files = listOf(
                com.wtmt.voicechanger.data.VoicePackFile("mobile_base.assets.bank", 50_000_000L, "h1", "FEV v142 · FADPCM · 821 条音频", true),
                com.wtmt.voicechanger.data.VoicePackFile("mobile_tanks.assets.bank", 48_000_000L, "h2", "FEV v142 · FADPCM · 1069 条音频", true),
                com.wtmt.voicechanger.data.VoicePackFile("mobile.assets.bank", 66_000_000L, "h3", "FEV v142 · FADPCM · 1089 条音频", true)
            )
        )
        val voicePack = com.wtmt.voicechanger.data.VoicePack(
            id = "p_voice",
            name = "ATRI",
            files = listOf(
                com.wtmt.voicechanger.data.VoicePackFile("_crew_dialogs_ground_new_zh.assets.bank", 15_000_000L, "h4", "FEV v142 · Vorbis · 655 条音频", true)
            )
        )
        val hybridPack = com.wtmt.voicechanger.data.VoicePack(
            id = "p_hybrid",
            name = "ALL_IN_ONE",
            files = cannonPack.files + voicePack.files
        )

        assertTrue(com.wtmt.voicechanger.data.PackContentDetector.isCannonOnlyPack(cannonPack))
        assertFalse(com.wtmt.voicechanger.data.PackContentDetector.isCannonOnlyPack(voicePack))
        assertFalse(com.wtmt.voicechanger.data.PackContentDetector.isCannonOnlyPack(hybridPack))
        assertTrue(com.wtmt.voicechanger.data.PackContentDetector.hasCannonContent(hybridPack))
    }

    @Test
    fun `strips duplicate download suffix and matches installed game bank`() {
        assertEquals(
            "mobile_base.assets.bank",
            PcVoicePackAdapter.stripDuplicateDownloadSuffix("mobile_base.assets(4).bank")
        )
        assertEquals(
            "mobile_tanks.assets.bank",
            PcVoicePackAdapter.stripDuplicateDownloadSuffix("mobile_tanks (2).assets.bank")
        )
        val installed = listOf("mobile_base.assets.bank", "mobile_tanks.assets.bank")
        val match = PcVoicePackAdapter.matchPcBankFilename(
            sourceFileName = "mobile_base.assets(4).bank",
            installedGameBanks = installed,
            languageTarget = LanguageTarget.AUTO_MATCH
        )
        assertEquals("mobile_base.assets.bank", match.targetRelativePath)
        assertEquals(MatchConfidence.EXACT, match.confidence)
    }

    @Test
    fun `healthy mobile pack notice skips corrupted and Vorbis cannon banks`() {
        val dummyFile = File("dummy.bank")
        fun fakeBank(mode: Fsb5Mode, corrupted: String? = null): FmodBankInfo = FmodBankInfo(
            fileName = "test.assets.bank",
            fileSize = 1024L,
            isRiffFev = true,
            fmodVersion = 142,
            compatVersion = 142,
            chunks = emptyList(),
            sndhMode = SndhOffsetMode.ABSOLUTE_FILE,
            sndhHeaderValue = 0,
            sndhEntries = emptyList(),
            fsb5Blocks = listOf(
                Fsb5ContainerInfo(
                    blockIndex = 0,
                    fileOffset = 0L,
                    totalSize = 196L,
                    version = 1,
                    baseHeaderSize = 60,
                    mode = mode,
                    numSamples = 1,
                    sampleHeaderSize = 8L,
                    nameTableSize = 32L,
                    dataSize = 128L,
                    dataFileOffset = 100L,
                    hashBytes = ByteArray(16),
                    samples = listOf(
                        Fsb5SampleInfo(
                            index = 0,
                            name = "voice_message_1",
                            sampleRate = 44100,
                            channels = 1,
                            numSamples = 1000L,
                            dataOffsetInFsbData = 0L,
                            dataSize = 128L
                        )
                    )
                )
            ),
            sndhCorruptionReason = corrupted
        )

        val healthyVoice = listOf(
            BankMappingItem(
                sourceRelativePath = "_crew_dialogs_ground_new_zh.assets.bank",
                sourceFile = dummyFile,
                targetRelativePath = "_crew_dialogs_ground_new_zh.assets.bank",
                confidence = MatchConfidence.EXACT,
                bankInfo = fakeBank(Fsb5Mode.VORBIS),
                enabled = true
            )
        )
        assertTrue(
            PcVoicePackAdapter.detectLikelyHealthyMobilePackNotice(
                items = healthyVoice,
                hasDetectedGameDir = true,
                hasCustomEventOverrides = false
            ) != null
        )

        // Old Vorbis cannon pack must NOT trigger "already healthy mobile pack"
        val vorbisCannon = listOf(
            BankMappingItem(
                sourceRelativePath = "mobile_tanks.assets.bank",
                sourceFile = dummyFile,
                targetRelativePath = "mobile_tanks.assets.bank",
                confidence = MatchConfidence.EXACT,
                bankInfo = fakeBank(Fsb5Mode.VORBIS),
                enabled = true
            )
        )
        assertEquals(
            null,
            PcVoicePackAdapter.detectLikelyHealthyMobilePackNotice(
                items = vorbisCannon,
                hasDetectedGameDir = true,
                hasCustomEventOverrides = false
            )
        )

        // Corrupted bank must NOT trigger "already healthy mobile pack"
        val corrupted = listOf(
            BankMappingItem(
                sourceRelativePath = "_crew_dialogs_ground_new_zh.assets.bank",
                sourceFile = dummyFile,
                targetRelativePath = "_crew_dialogs_ground_new_zh.assets.bank",
                confidence = MatchConfidence.EXACT,
                bankInfo = fakeBank(Fsb5Mode.VORBIS, corrupted = "SND 音频块体积越界"),
                enabled = true
            )
        )
        assertEquals(
            null,
            PcVoicePackAdapter.detectLikelyHealthyMobilePackNotice(
                items = corrupted,
                hasDetectedGameDir = true,
                hasCustomEventOverrides = false
            )
        )
    }

    @Test
    fun `safe zip extractor translates invalid block type and rejects disguised rar`() {
        val translated = com.wtmt.voicechanger.data.SafeZipExtractor.translateZipException(
            java.util.zip.ZipException("invalid block type")
        )
        assertTrue(translated.message.orEmpty().contains("导入文件夹"))

        val tmpDir = File.createTempFile("safe_zip_test_", "").apply { delete(); mkdirs() }
        try {
            val fakeRar = File(tmpDir, "fake.zip").apply {
                writeBytes(byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00, 0x00, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
            }
            val err = runCatching {
                com.wtmt.voicechanger.data.SafeZipExtractor.extractFromFile(
                    fakeRar,
                    File(tmpDir, "out"),
                    entryFilter = { true }
                )
            }.exceptionOrNull()
            assertTrue(err?.message.orEmpty().contains("RAR"))
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun `pc signature accumulator detects extracted mod folder with pc ground naming and masterbank`() {
        val acc = com.wtmt.voicechanger.data.PcSignatureAccumulator("mod")
        listOf(
            "mod/crew_dialogs_common.bank" to 1_267_136L,
            "mod/crew_dialogs_ground.bank" to 1_361_322L,
            "mod/masterbank.assets.bank" to 24_384L,
            "mod/masterbank.bank" to 1_592_044L,
            "mod/masterbank.strings.bank" to 535_986L,
            "mod/_crew_dialogs_common_en.assets.bank" to 31_811_040L,
            "mod/_crew_dialogs_common_zh.assets.bank" to 31_811_040L,
            "mod/_crew_dialogs_ground_en.assets.bank" to 18_776_832L,
            "mod/_crew_dialogs_ground_zh.assets.bank" to 18_776_832L
        ).forEach { (rel, sz) -> acc.recordEntry(rel, sz) }

        val hint = acc.buildHint()
        assertTrue(hint.isLikelyPcPack)
        assertEquals(9, hint.bankCount)
        assertTrue(hint.reason.contains("masterbank"))
        assertTrue(hint.reason.contains("crew_dialogs_ground"))

        val mobileAcc = com.wtmt.voicechanger.data.PcSignatureAccumulator("wtm_mobile")
        mobileAcc.recordEntry("_crew_dialogs_ground_new_zh.assets.bank", 4_531_782L)
        mobileAcc.recordEntry("_crew_dialogs_common_zh.assets.bank", 16_676_580L)
        assertFalse(mobileAcc.buildHint().isLikelyPcPack)
    }

    @Test
    fun `recognizes stripped name table banks and reports clear Chinese notice instead of misleading crew prompt`() {
        val strippedBank = FmodBankInfo(
            fileName = "_crew_dialogs_ground_zh.assets.bank",
            fileSize = 18_000_000L,
            isRiffFev = true,
            fmodVersion = 142,
            compatVersion = 142,
            chunks = emptyList(),
            sndhMode = SndhOffsetMode.ABSOLUTE_FILE,
            sndhHeaderValue = 0,
            sndhEntries = emptyList(),
            fsb5Blocks = listOf(
                Fsb5ContainerInfo(
                    blockIndex = 0,
                    fileOffset = 0L,
                    totalSize = 1024L,
                    version = 1,
                    baseHeaderSize = 60,
                    mode = Fsb5Mode.VORBIS,
                    numSamples = 708,
                    sampleHeaderSize = 5664L,
                    nameTableSize = 0L,
                    dataSize = 1024L,
                    dataFileOffset = 5724L,
                    hashBytes = ByteArray(16),
                    samples = listOf(
                        Fsb5SampleInfo(0, "track_001", 44100, 1, 44100L, 0L, 512L)
                    )
                )
            )
        )
        assertTrue(strippedBank.hasStrippedNameTable)
        assertTrue(strippedBank.summaryLine().contains("无音轨名表"))

        assertFalse(
            PcVoicePackAdapter.shouldAutoEnableMapping(
                sourceFileName = "_crew_dialogs_ground_zh.assets.bank",
                isValidFmodFile = true,
                isMetadataOnlyStub = false,
                confidence = MatchConfidence.NORMALIZED,
                hasScannedGameDir = true,
                hasStrippedNameTable = true
            )
        )

        val item = BankMappingItem(
            sourceRelativePath = "_crew_dialogs_ground_zh.assets.bank",
            sourceFile = File("_crew_dialogs_ground_zh.assets.bank"),
            targetRelativePath = "_crew_dialogs_ground_new_zh.assets.bank",
            confidence = MatchConfidence.NORMALIZED,
            bankInfo = strippedBank,
            enabled = false
        )
        val notice = PcVoicePackAdapter.buildStrippedNameTableNotice(listOf(item), hasCustomEventOverrides = false)
        assertTrue(notice != null && notice.contains("剥离") && notice.contains("nameSize = 0"))

        assertEquals(
            null,
            PcVoicePackAdapter.detectLikelyHealthyMobilePackNotice(
                items = listOf(item.copy(enabled = true, confidence = MatchConfidence.EXACT)),
                hasDetectedGameDir = true,
                hasCustomEventOverrides = false
            )
        )

        val errMsg = PcVoicePackAdapter.buildEmptyStageErrorMessage(
            zeroMatchSkippedBanks = 0,
            emptySkippedBanks = 0,
            strippedNameTableSkippedBanks = 1
        )
        assertTrue(errMsg.contains("剥离") && errMsg.contains("音轨名称表"))
        assertFalse(errMsg.contains("请勾选包含车组语音的语言文件"))
    }

    @Test
    fun `maps PC split SFX banks to pooled mobile targets and keeps all pooled items enabled without deduplication`() {
        assertTrue(PcVoicePackAdapter.isPcSplitSfxBank("tanks_effects.assets.bank"))
        assertTrue(PcVoicePackAdapter.isPcSplitSfxBank("tanks_object_crash.assets.bank"))
        assertTrue(PcVoicePackAdapter.isPcSplitSfxBank("aircraft_guns.assets.bank"))
        assertFalse(PcVoicePackAdapter.isPcSplitSfxBank("tanks_effects.bank"))
        assertFalse(PcVoicePackAdapter.isPcSplitSfxBank("_crew_dialogs_ground_zh.assets.bank"))
        assertFalse(PcVoicePackAdapter.isPcSplitSfxBank("masterbank.assets.bank"))

        val installed = listOf(
            "_crew_dialogs_ground_new_zh.assets.bank",
            "mobile_tanks.assets.bank",
            "mobile_base.assets.bank",
            "mobile.assets.bank"
        )
        val matchEffects = PcVoicePackAdapter.matchPcBankFilename(
            sourceFileName = "tanks_effects.assets.bank",
            installedGameBanks = installed,
            languageTarget = LanguageTarget.AUTO_MATCH
        )
        val matchGuns = PcVoicePackAdapter.matchPcBankFilename(
            sourceFileName = "aircraft_guns.assets.bank",
            installedGameBanks = installed,
            languageTarget = LanguageTarget.AUTO_MATCH
        )
        assertEquals(MatchConfidence.POOLED_SFX, matchEffects.confidence)
        assertEquals(MatchConfidence.POOLED_SFX, matchGuns.confidence)
        assertEquals(
            "mobile_tanks.assets.bank / mobile_base.assets.bank / mobile.assets.bank",
            matchEffects.targetRelativePath
        )
        assertTrue(
            PcVoicePackAdapter.shouldAutoEnableMapping(
                sourceFileName = "tanks_effects.assets.bank",
                isValidFmodFile = true,
                isMetadataOnlyStub = false,
                confidence = MatchConfidence.POOLED_SFX,
                hasScannedGameDir = true
            )
        )

        val pooledItems = listOf(
            BankMappingItem(
                id = "fx",
                sourceRelativePath = "tanks_effects.assets.bank",
                sourceFile = File("tanks_effects.assets.bank"),
                targetRelativePath = matchEffects.targetRelativePath,
                confidence = MatchConfidence.POOLED_SFX,
                bankInfo = null,
                enabled = true
            ),
            BankMappingItem(
                id = "guns",
                sourceRelativePath = "aircraft_guns.assets.bank",
                sourceFile = File("aircraft_guns.assets.bank"),
                targetRelativePath = matchGuns.targetRelativePath,
                confidence = MatchConfidence.POOLED_SFX,
                bankInfo = null,
                enabled = true
            )
        )
        val deduped = PcVoicePackAdapter.deduplicateTargetCollisions(pooledItems)
        assertTrue(deduped.all { it.enabled })

        val poolNotice = PcVoicePackAdapter.buildPooledSfxNotice(
            items = deduped,
            sfxPoolTargetPaths = PcVoicePackAdapter.resolveAvailableSfxPoolTargets(installed)
        )
        assertTrue(poolNotice != null && poolNotice.contains("2 个端游分拆音效 Bank") && poolNotice.contains("mobile_tanks.assets.bank"))

        // PcSignatureAccumulator detects RCSM-like split SFX zip/folder as PC pack
        val rcsmAcc = com.wtmt.voicechanger.data.PcSignatureAccumulator("RCSM_Build")
        rcsmAcc.recordEntry("tanks_effects.assets.bank", 12_000_000L)
        rcsmAcc.recordEntry("tanks_weapons.assets.bank", 9_000_000L)
        rcsmAcc.recordEntry("aircraft_guns.assets.bank", 6_000_000L)
        val rcsmHint = rcsmAcc.buildHint()
        assertTrue(rcsmHint.isLikelyPcPack)
        assertTrue(rcsmHint.reason.contains("分拆音效"))
    }

    @Test
    fun `split SFX banks still classify as POOLED_SFX without game dir permission and empty stage surfaces pool error`() {
        val matchNoPerm = PcVoicePackAdapter.matchPcBankFilename(
            sourceFileName = "tanks_effects.assets.bank",
            installedGameBanks = emptyList(),
            languageTarget = LanguageTarget.AUTO_MATCH
        )
        assertEquals(MatchConfidence.POOLED_SFX, matchNoPerm.confidence)
        assertEquals(
            "mobile_tanks.assets.bank / mobile_base.assets.bank / mobile.assets.bank",
            matchNoPerm.targetRelativePath
        )

        val item = BankMappingItem(
            id = "fx-no-perm",
            sourceRelativePath = "tanks_effects.assets.bank",
            sourceFile = File("tanks_effects.assets.bank"),
            targetRelativePath = matchNoPerm.targetRelativePath,
            confidence = MatchConfidence.POOLED_SFX,
            bankInfo = null,
            enabled = true
        )
        val noPermNotice = PcVoicePackAdapter.buildPooledSfxNotice(
            items = listOf(item),
            sfxPoolTargetPaths = emptyList()
        )
        assertTrue(noPermNotice != null && noPermNotice.contains("授予游戏目录权限"))

        val errMsg = PcVoicePackAdapter.buildEmptyStageErrorMessage(
            zeroMatchSkippedBanks = 1,
            emptySkippedBanks = 0,
            strippedNameTableSkippedBanks = 0,
            missingPoolTemplateCount = 0,
            lastPoolErrorMessage = "模板 FSB5 解码异常"
        )
        assertTrue(errMsg.contains("音效池聚合移植失败") && errMsg.contains("模板 FSB5 解码异常"))
    }

    @Test
    fun `formatByteLimit and import quota support large packs up to 4GB and block over quota`() {
        assertEquals("4 GB", PathSafetyGuard.formatByteLimit(PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES))
        assertEquals("1 GB", PathSafetyGuard.formatByteLimit(PathSafetyGuard.MAX_SINGLE_FILE_BYTES))
        assertEquals("512 MB", PathSafetyGuard.formatByteLimit(512L * 1024L * 1024L))
        assertEquals("1.5 GB", PathSafetyGuard.formatByteLimit(1536L * 1024L * 1024L))

        val mb = 1024L * 1024L
        assertTrue(PathSafetyGuard.checkImportFileQuota(0, 0L, 1740L * mb, "big_1_7g.bank").isFailure)
        assertTrue(PathSafetyGuard.checkImportFileQuota(0, 900L * mb, 850L * mb, "part2.bank").isSuccess)
        assertTrue(PathSafetyGuard.checkImportFileQuota(0, 3000L * mb, 890L * mb, "part3.bank").isSuccess)
        assertTrue(PathSafetyGuard.checkImportFileQuota(399, 100L * mb, 10L * mb, "f400.bank").isSuccess)

        val overTotal = PathSafetyGuard.checkImportFileQuota(10, 3500L * mb, 700L * mb, "overflow.bank")
        assertTrue(overTotal.isFailure)
        assertTrue(overTotal.exceptionOrNull()?.message.orEmpty().contains("4 GB"))

        val overSingle = PathSafetyGuard.checkImportFileQuota(0, 0L, 1100L * mb, "huge.bank")
        assertTrue(overSingle.isFailure)
        assertTrue(overSingle.exceptionOrNull()?.message.orEmpty().contains("1 GB"))

        val overCount = PathSafetyGuard.checkImportFileQuota(500, 10L * mb, 1L * mb, "f501.bank")
        assertTrue(overCount.isFailure)
        assertTrue(overCount.exceptionOrNull()?.message.orEmpty().contains("500"))
    }
}
