package com.wtmt.voicechanger

import com.wtmt.voicechanger.util.ExternalImportHelper
import com.wtmt.voicechanger.util.PendingExternalImportStore
import com.wtmt.voicechanger.util.PersistedExternalImport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ExternalImportHelperTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val appDataDirs = listOf(
        "/data/user/0/com.wtmt.voicechanger",
        "/data/user/0/com.wtmt.voicechanger/files",
        "/data/user/0/com.wtmt.voicechanger/cache",
        "/storage/emulated/0/Android/data/com.wtmt.voicechanger/cache"
    )

    @Test
    fun allowsSharedDownloadPaths() {
        assertTrue(
            ExternalImportHelper.isSafeFilePathForExternalImport(
                "/storage/emulated/0/Download/mod.rar",
                appDataDirs
            )
        )
        assertTrue(
            ExternalImportHelper.isSafeFilePathForExternalImport(
                "/sdcard/Download/pack.zip",
                appDataDirs
            )
        )
    }

    @Test
    fun rejectsPrivateAppDirsAndSystemPaths() {
        assertFalse(
            ExternalImportHelper.isSafeFilePathForExternalImport(
                "/data/user/0/com.wtmt.voicechanger/files/x.zip",
                appDataDirs
            )
        )
        assertFalse(
            ExternalImportHelper.isSafeFilePathForExternalImport(
                "/data/data/com.wtmt.voicechanger/cache/x",
                appDataDirs
            )
        )
        assertFalse(
            ExternalImportHelper.isSafeFilePathForExternalImport(
                "/proc/self/cmdline",
                appDataDirs
            )
        )
        assertFalse(
            ExternalImportHelper.isSafeFilePathForExternalImport(
                "/sys/kernel",
                appDataDirs
            )
        )
        assertFalse(
            ExternalImportHelper.isSafeFilePathForExternalImport(
                "/dev/zero",
                appDataDirs
            )
        )
        assertFalse(
            ExternalImportHelper.isSafeFilePathForExternalImport(
                "",
                appDataDirs
            )
        )
    }

    @Test
    fun rejectsTraversalAndMultiSegmentFileNames() {
        assertTrue(PendingExternalImportStore.isValidSingleSegmentFileName("ext_12345.bin"))
        assertFalse(PendingExternalImportStore.isValidSingleSegmentFileName(""))
        assertFalse(PendingExternalImportStore.isValidSingleSegmentFileName("../ext_12345.bin"))
        assertFalse(PendingExternalImportStore.isValidSingleSegmentFileName("a/b.bin"))
        assertFalse(PendingExternalImportStore.isValidSingleSegmentFileName("a\\b.bin"))
        assertFalse(PendingExternalImportStore.isValidSingleSegmentFileName("a..b.bin"))
    }

    @Test
    fun saveLoadAndClearPersistedImport() {
        val baseDir = tempFolder.newFolder("files")
        val dir = PendingExternalImportStore.getDir(baseDir).apply { mkdirs() }
        val oldStaged = File(dir, "ext_old.bin").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val currentStaged = File(dir, "ext_new.bin").apply { writeBytes(byteArrayOf(4, 5, 6, 7)) }
        val now = 1_700_000_000_000L

        val saved = PendingExternalImportStore.saveManifest(
            baseDir,
            PersistedExternalImport(
                stagedFileName = currentStaged.name,
                displayName = "voice_pack.zip",
                fileSizeBytes = 4L,
                createdAtMs = now
            )
        )
        assertTrue(saved)
        assertFalse(oldStaged.exists())
        assertTrue(currentStaged.exists())

        val loaded = PendingExternalImportStore.loadValid(baseDir, nowMs = now + 1000L)
        assertNotNull(loaded)
        assertEquals("voice_pack.zip", loaded!!.first.displayName)
        assertEquals(currentStaged.canonicalPath, loaded.second.canonicalPath)

        PendingExternalImportStore.clearManifestOnly(baseDir)
        assertNull(PendingExternalImportStore.loadValid(baseDir, nowMs = now + 2000L))
        assertTrue(currentStaged.exists())

        PendingExternalImportStore.saveManifest(
            baseDir,
            PersistedExternalImport(
                stagedFileName = currentStaged.name,
                displayName = "voice_pack.zip",
                fileSizeBytes = 4L,
                createdAtMs = now
            )
        )
        PendingExternalImportStore.clear(baseDir)
        assertFalse(currentStaged.exists())
        assertFalse(File(dir, PendingExternalImportStore.MANIFEST_FILE_NAME).exists())
    }

    @Test
    fun expiredPersistedImportIsClearedAutomatically() {
        val baseDir = tempFolder.newFolder("files_expired")
        val dir = PendingExternalImportStore.getDir(baseDir).apply { mkdirs() }
        val staged = File(dir, "ext_expired.bin").apply { writeBytes(byteArrayOf(9, 8, 7)) }
        val createdAt = 1_700_000_000_000L
        assertTrue(
            PendingExternalImportStore.saveManifest(
                baseDir,
                PersistedExternalImport(
                    stagedFileName = staged.name,
                    displayName = "old.zip",
                    fileSizeBytes = 3L,
                    createdAtMs = createdAt
                )
            )
        )

        val expiredLoaded = PendingExternalImportStore.loadValid(
            baseDir,
            nowMs = createdAt + PendingExternalImportStore.EXPIRATION_MS + 1L
        )
        assertNull(expiredLoaded)
        assertFalse(staged.exists())
    }
}
