package com.wtmt.voicechanger

import com.wtmt.voicechanger.storage.GameFileEntry
import com.wtmt.voicechanger.storage.PathSafetyGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PathSafetyGuardTest {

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
            "relative/sound"
        )
        for (p in blocked) {
            assertTrue("Expected blocked path: $p", PathSafetyGuard.validateGameSoundPath(p).isFailure)
        }
    }

    @Test
    fun `validates SAF directory URIs and blocks wrong folders`() {
        val goodUri = "content://com.android.externalstorage.documents/tree/primary%3AAndroid%2Fdata%2Fcom.gaijingames.wtm%2Ffiles%2Fsound"
        assertTrue(
            PathSafetyGuard.validateSafDirectory(
                uriString = goodUri,
                docName = "sound",
                topLevelChildNames = listOf("_crew_dialogs_ground_new_zh.assets.bank"),
                expectedPackageName = "com.gaijingames.wtm"
            ).isSuccess
        )

        val downloadUri = "content://com.android.externalstorage.documents/tree/primary%3ADownload"
        assertTrue(
            PathSafetyGuard.validateSafDirectory(
                uriString = downloadUri,
                docName = "Download",
                topLevelChildNames = listOf("photo.jpg", "app.apk"),
                expectedPackageName = "com.gaijingames.wtm"
            ).isFailure
        )

        val randomFolderUri = "content://com.android.externalstorage.documents/tree/primary%3AMyDocs"
        assertTrue(
            PathSafetyGuard.validateSafDirectory(
                uriString = randomFolderUri,
                docName = "MyDocs",
                topLevelChildNames = listOf("notes.txt", "resume.pdf"),
                expectedPackageName = "com.gaijingames.wtm"
            ).isFailure
        )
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
        assertTrue(PathSafetyGuard.checkImportFileQuota(300, 10_000L, 1000L, "overflow.bank").isFailure)
        assertTrue(PathSafetyGuard.checkImportFileQuota(1, 0L, 600L * 1024 * 1024, "huge.bank").isFailure)
        assertTrue(PathSafetyGuard.checkImportFileQuota(5, 1500L * 1024 * 1024, 100L * 1024 * 1024, "too_much.bank").isFailure)
    }
}
