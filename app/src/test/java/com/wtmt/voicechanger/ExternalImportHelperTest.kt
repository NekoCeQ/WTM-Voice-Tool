package com.wtmt.voicechanger

import com.wtmt.voicechanger.util.ExternalImportHelper
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalImportHelperTest {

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
}
