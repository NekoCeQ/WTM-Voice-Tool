package com.wtmt.voicechanger

import com.wtmt.voicechanger.adapter.LanguageTarget
import com.wtmt.voicechanger.adapter.MatchConfidence
import com.wtmt.voicechanger.adapter.PcVoicePackAdapter
import com.wtmt.voicechanger.data.VoicePackRepository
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
}
