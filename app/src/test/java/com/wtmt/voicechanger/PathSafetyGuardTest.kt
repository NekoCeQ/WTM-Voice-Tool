package com.wtmt.voicechanger

import com.wtmt.voicechanger.data.BackupEntry
import com.wtmt.voicechanger.data.VoicePackRepository
import com.wtmt.voicechanger.storage.GameFileEntry
import com.wtmt.voicechanger.storage.PathSafetyGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class PathSafetyGuardTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `accepts legitimate War Thunder Mobile sound directories`() {
        val valid = listOf(
            "/storage/emulated/0/Android/data/com.gaijingames.wtm/files/sound",
            "/storage/emulated/0/Android/data/com.gaijingames.wtm/files/sound/",
            "/storage/emulated/0/Android/data/com.gaijingames.wtm.test/files/sound/mod"
        )
        for (p in valid) {
            assertTrue("Expected valid path: $p", PathSafetyGuard.validateGameSoundPath(p).isSuccess)
        }
    }

    @Test
    fun `rejects dangerous system, storage root, media, and top-level app data directories`() {
        val blocked = listOf(
            "/",
            "/system",
            "/system/bin",
            "/storage/emulated/0",
            "/storage/emulated/0/Download",
            "/storage/emulated/0/DCIM",
            "/storage/emulated/0/DCIM/Camera",
            "/storage/emulated/0/Pictures/Screenshots",
            "/storage/emulated/0/Android/data",
            "/storage/emulated/0/Android/data/com.gaijingames.wtm",
            "/storage/emulated/0/Android/data/com.gaijingames.wtm/../../Download",
            "/storage/emulated/0/CustomRandomDir/sound",
            "/data/local/tmp/sound",
            "/storage/emulated/0/Android/data/notapackage/files/sound",
            "relative/sound"
        )
        for (p in blocked) {
            assertTrue("Expected blocked path: $p", PathSafetyGuard.validateGameSoundPath(p).isFailure)
        }

        // Package name enforcement when expectedPackageName is provided
        assertTrue(
            PathSafetyGuard.validateGameSoundPath(
                "/storage/emulated/0/Android/data/com.gaijingames.wtm/files/sound",
                expectedPackageName = "com.gaijingames.wtm"
            ).isSuccess
        )
        assertTrue(
            PathSafetyGuard.validateGameSoundPath(
                "/storage/emulated/0/Android/data/com.other.app/files/sound",
                expectedPackageName = "com.gaijingames.wtm"
            ).isFailure
        )
    }

    @Test
    fun `validates android package names and extracts package from data paths`() {
        assertTrue(PathSafetyGuard.isValidAndroidPackageName("com.gaijingames.wtm"))
        assertTrue(PathSafetyGuard.isValidAndroidPackageName("com.gaijingames.wtm_beta"))
        assertFalse(PathSafetyGuard.isValidAndroidPackageName(""))
        assertFalse(PathSafetyGuard.isValidAndroidPackageName("notapackage"))
        assertFalse(PathSafetyGuard.isValidAndroidPackageName("com.gaijin..wtm"))
        assertFalse(PathSafetyGuard.isValidAndroidPackageName("com.gaijin;rm -rf /"))

        assertEquals(
            "com.gaijingames.wtm",
            PathSafetyGuard.extractAndroidDataPackage("/storage/emulated/0/Android/data/com.gaijingames.wtm/files/sound")
        )
        assertEquals(
            "com.gaijingames.wtm",
            PathSafetyGuard.extractAndroidDataPackage("/sdcard/Android/data/com.gaijingames.wtm/files/sound/")
        )
        assertNull(
            PathSafetyGuard.extractAndroidDataPackage("/storage/emulated/0/Download/files/sound")
        )
        assertNull(
            PathSafetyGuard.extractAndroidDataPackage("/storage/emulated/0/Android/data/com.gaijingames.wtm/../other/files")
        )
    }

    @Test
    fun `verifies backup file existence, size, and SHA-256 before restore`() {
        val backupFile = tempFolder.newFile("orig.bank")
        val content = "original-fmod-bank-bytes".toByteArray()
        backupFile.writeBytes(content)
        val expectedSha = VoicePackRepository.computeFileSha256(backupFile)

        val validEntry = BackupEntry(
            relativePath = "orig.bank",
            originalSha256 = expectedSha,
            originalSize = content.size.toLong(),
            backedUpAt = 1000L
        )
        assertTrue(VoicePackRepository.verifyBackupFileIntegrity(backupFile, validEntry).isSuccess)

        // Size mismatch must fail
        val wrongSizeEntry = validEntry.copy(originalSize = content.size.toLong() + 10L)
        assertTrue(VoicePackRepository.verifyBackupFileIntegrity(backupFile, wrongSizeEntry).isFailure)

        // SHA-256 mismatch must fail
        val wrongHashEntry = validEntry.copy(originalSha256 = "0".repeat(64))
        assertTrue(VoicePackRepository.verifyBackupFileIntegrity(backupFile, wrongHashEntry).isFailure)

        // Missing file must fail
        val missingFile = File(tempFolder.root, "missing.bank")
        assertTrue(VoicePackRepository.verifyBackupFileIntegrity(missingFile, validEntry).isFailure)
    }

    @Test
    fun `blocks pre-write into directory containing unrelated files without any bank audio`() {
        val target = "/storage/emulated/0/Android/data/com.gaijingames.wtm/files/sound"
        val unrelated = listOf(
            GameFileEntry("photo.jpg", "$target/photo.jpg", "photo.jpg", 1024L, 0L, false),
            GameFileEntry("movie.mp4", "$target/movie.mp4", "movie.mp4", 4096L, 0L, false)
        )
        assertTrue(PathSafetyGuard.validateTargetSoundDirBeforeWrite(target, unrelated).isFailure)

        val validBanks = listOf(
            GameFileEntry("_crew_dialogs_common_zh.assets.bank", "$target/_crew_dialogs_common_zh.assets.bank", "_crew_dialogs_common_zh.assets.bank", 50000L, 0L, false)
        )
        assertTrue(PathSafetyGuard.validateTargetSoundDirBeforeWrite(target, validBanks).isSuccess)
        assertTrue(
            PathSafetyGuard.validateTargetSoundDirBeforeWrite(
                target,
                validBanks,
                expectedPackageName = "com.gaijingames.wtm"
            ).isSuccess
        )
        assertTrue(
            PathSafetyGuard.validateTargetSoundDirBeforeWrite(
                target,
                validBanks,
                expectedPackageName = "com.other.game"
            ).isFailure
        )
    }

    @Test
    fun `resolveSafePrivilegedFile rejects symlink target when enabled`() {
        val allowedRoot = tempFolder.newFolder("allowed_symlink_root")
        val targetFile = File(allowedRoot, "real.bank").apply { writeText("ok") }
        val symlinkFile = File(allowedRoot, "link.bank")
        try {
            Files.createSymbolicLink(symlinkFile.toPath(), targetFile.toPath())
        } catch (e: Throwable) {
            Assume.assumeNoException("Current OS environment does not allow creating symlinks", e)
        }

        val res = PathSafetyGuard.resolveSafePrivilegedFile(
            symlinkFile.absolutePath,
            allowedRoots = listOf(allowedRoot.canonicalPath),
            rejectSymlinkTarget = true
        )
        assertTrue(res.isFailure)
    }

    @Test
    fun `sanitizes relative paths and blocks traversal`() {
        assertEquals("mod/_crew.assets.bank", PathSafetyGuard.sanitizeRelativePath("mod\\_crew.assets.bank"))
        assertNull(PathSafetyGuard.sanitizeRelativePath("../secret.bank"))
        assertNull(PathSafetyGuard.sanitizeRelativePath("/etc/passwd"))
        assertNull(PathSafetyGuard.sanitizeRelativePath("C:\\Windows\\a.bank"))
        assertNull(PathSafetyGuard.sanitizeRelativePath("a/../../b.bank"))
    }

    @Test
    fun `enforces import count and size circuit breakers`() {
        assertTrue(PathSafetyGuard.checkImportFileQuota(10, 50_000_000L, 12_000_000L, "a.bank").isSuccess)
        assertTrue(PathSafetyGuard.checkImportFileQuota(PathSafetyGuard.MAX_IMPORT_FILES, 10_000L, 1000L, "overflow.bank").isFailure)
        assertTrue(PathSafetyGuard.checkImportFileQuota(1, 0L, PathSafetyGuard.MAX_SINGLE_FILE_BYTES + 1L, "huge.bank").isFailure)
        assertTrue(PathSafetyGuard.checkImportFileQuota(5, PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES - 100L, 200L, "too_much.bank").isFailure)
    }

    @Test
    fun `prevents backup vault pollution across consecutive pack switches and added files`() {
        val origEntry = BackupEntry(
            relativePath = "_crew_dialogs_ground_new_zh.assets.bank",
            originalSha256 = "hash_orig_v1",
            originalSize = 12_000_000L,
            backedUpAt = 1000L
        )
        val knownMods = setOf("hash_pack_a", "hash_pack_b", "hash_pack_a_added")

        // 1. First-time backup of a genuine original file -> MUST back up
        assertTrue(
            VoicePackRepository.shouldBackupGameFile(
                relativePath = "_crew_dialogs_ground_new_zh.assets.bank",
                existingBackup = null,
                existingBackupFileExists = false,
                currentGameFileHash = "hash_orig_v1",
                addedFiles = emptySet(),
                knownModHashes = knownMods
            )
        )

        // 2. Switching Pack A -> Pack B while game is in background -> MUST NOT overwrite original backup
        assertFalse(
            VoicePackRepository.shouldBackupGameFile(
                relativePath = "_crew_dialogs_ground_new_zh.assets.bank",
                existingBackup = origEntry,
                existingBackupFileExists = true,
                currentGameFileHash = "hash_pack_a",
                addedFiles = emptySet(),
                knownModHashes = knownMods
            )
        )

        // 3. Added file Z from Pack A also present in Pack B -> MUST NOT back up Pack A's added file as original
        assertFalse(
            VoicePackRepository.shouldBackupGameFile(
                relativePath = "extra_custom_voice.assets.bank",
                existingBackup = null,
                existingBackupFileExists = false,
                currentGameFileHash = "hash_pack_a_added",
                addedFiles = setOf("extra_custom_voice.assets.bank"),
                knownModHashes = knownMods
            )
        )

        // 4. Backup vault cleared while Pack A is still active in game -> MUST NOT back up Pack A as original
        assertFalse(
            VoicePackRepository.shouldBackupGameFile(
                relativePath = "_crew_dialogs_ground_new_zh.assets.bank",
                existingBackup = null,
                existingBackupFileExists = false,
                currentGameFileHash = "hash_pack_a",
                addedFiles = emptySet(),
                knownModHashes = knownMods
            )
        )

        // 5. Official game update replaces original file with a brand new hash -> SHOULD refresh backup
        assertTrue(
            VoicePackRepository.shouldBackupGameFile(
                relativePath = "_crew_dialogs_ground_new_zh.assets.bank",
                existingBackup = origEntry,
                existingBackupFileExists = true,
                currentGameFileHash = "hash_orig_v2_official_update",
                addedFiles = emptySet(),
                knownModHashes = knownMods
            )
        )
    }
}
