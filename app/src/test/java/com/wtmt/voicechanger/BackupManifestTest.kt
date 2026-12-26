package com.wtmt.voicechanger

import com.wtmt.voicechanger.data.BackupEntry
import com.wtmt.voicechanger.data.PreloadedBankGuard
import com.wtmt.voicechanger.data.VoicePackRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupManifestTest {

    @Test
    fun `preloaded bank guard matches paths case-insensitively across nested paths`() {
        assertTrue(PreloadedBankGuard.isPreloadedBankPath("mobile_base.assets.bank"))
        assertTrue(PreloadedBankGuard.isPreloadedBankPath("sound\\MOBILE.ASSETS.BANK"))
        assertTrue(PreloadedBankGuard.isPreloadedBankPath("files/sound/Mobile_Base.assets.bank"))
        assertFalse(PreloadedBankGuard.isPreloadedBankPath("mobile_tanks.assets.bank"))
        assertFalse(PreloadedBankGuard.isPreloadedBankPath("_crew_dialogs_ground_new_zh.assets.bank"))
    }

    @Test
    fun `case-insensitive backup manifest lookup prevents duplicate backup and stale cleanup misses`() {
        val originalEntry = BackupEntry(
            relativePath = "Crew_Dialogs_ZH.assets.bank",
            originalSha256 = "orig_sha_1",
            originalSize = 1024L,
            backedUpAt = 1000L
        )
        val entries = mapOf(originalEntry.relativePath to originalEntry)

        // Exact match and different-case lookup both resolve the same backup entry
        val matched = VoicePackRepository.findBackupEntryIgnoreCase(entries, "crew_dialogs_zh.assets.bank")
        assertNotNull(matched)
        assertEquals("Crew_Dialogs_ZH.assets.bank", matched?.first)
        assertEquals("orig_sha_1", matched?.second?.originalSha256)
        assertNull(VoicePackRepository.findBackupEntryIgnoreCase(entries, "other.assets.bank"))

        // Second apply with different casing must NOT treat first-apply file as stale
        val staleAfterSameFileDiffCase = VoicePackRepository.findStaleInstalledPathsIgnoreCase(
            installedKeys = setOf("Crew_Dialogs_ZH.assets.bank", "Extra_Old.bank"),
            newPackRelPaths = listOf("crew_dialogs_zh.assets.bank")
        )
        assertEquals(listOf("Extra_Old.bank"), staleAfterSameFileDiffCase)

        // Re-applying with a different-case path does NOT re-backup an existing valid original
        assertFalse(
            VoicePackRepository.shouldBackupGameFile(
                relativePath = "crew_dialogs_zh.assets.bank",
                existingBackup = matched?.second,
                existingBackupFileExists = true,
                currentGameFileHash = "orig_sha_1",
                addedFiles = emptySet(),
                knownModHashes = emptySet()
            )
        )

        // Added-file guard is also case-insensitive across two applies
        assertFalse(
            VoicePackRepository.shouldBackupGameFile(
                relativePath = "custom_extra.assets.bank",
                existingBackup = null,
                existingBackupFileExists = false,
                currentGameFileHash = "new_hash",
                addedFiles = setOf("Custom_Extra.assets.bank"),
                knownModHashes = emptySet()
            )
        )
    }
}
