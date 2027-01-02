package com.wtmt.voicechanger

import com.wtmt.voicechanger.update.UpdateCheckOutcome
import com.wtmt.voicechanger.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun `version comparison handles v prefix and suffixes`() {
        assertTrue(UpdateChecker.compareVersions("v2.3.0", "2.2.0") > 0)
        assertTrue(UpdateChecker.compareVersions("2.2.1", "2.2.0-debug") > 0)
        assertTrue(UpdateChecker.compareVersions("v2.10.0", "2.2.9") > 0)
        assertEquals(0, UpdateChecker.compareVersions("v2.2.0", "2.2.0-debug"))
        assertTrue(UpdateChecker.compareVersions("2.1.1", "2.2.0") < 0)
    }

    @Test
    fun `parseAndCompare detects newer release and prefers release apk`() {
        val sampleJson = """
            {
              "tag_name": "v2.3.0",
              "name": "WTMVoiceTool v2.3.0",
              "body": "- 新增更新检查\n- 优化液态玻璃性能",
              "html_url": "https://github.com/NekoCeQ/WTM-Voice-Tool/releases/tag/v2.3.0",
              "published_at": "2026-12-10T10:00:00Z",
              "assets": [
                {
                  "name": "WTMVoiceTool-debug-2.3.0.apk",
                  "size": 12000000,
                  "browser_download_url": "https://github.com/NekoCeQ/WTM-Voice-Tool/releases/download/v2.3.0/WTMVoiceTool-debug-2.3.0.apk"
                },
                {
                  "name": "WTMVoiceTool-release-2.3.0.apk",
                  "size": 10500000,
                  "browser_download_url": "https://github.com/NekoCeQ/WTM-Voice-Tool/releases/download/v2.3.0/WTMVoiceTool-release-2.3.0.apk"
                }
              ]
            }
        """.trimIndent()

        val outcome = UpdateChecker.parseAndCompare(sampleJson, "2.2.0")
        assertTrue(outcome is UpdateCheckOutcome.UpdateAvailable)
        val release = (outcome as UpdateCheckOutcome.UpdateAvailable).release
        assertEquals("2.3.0", release.versionName)
        assertEquals("WTMVoiceTool-release-2.3.0.apk", release.apkFileName)
        assertEquals(
            "https://github.com/NekoCeQ/WTM-Voice-Tool/releases/download/v2.3.0/WTMVoiceTool-release-2.3.0.apk",
            release.apkDownloadUrl
        )
        assertEquals("2026-12-10", release.publishedAt)
    }

    @Test
    fun `parseAndCompare reports up to date when local equals or exceeds remote`() {
        val sampleJson = """
            {
              "tag_name": "v2.2.0",
              "name": "WTMVoiceTool v2.2.0",
              "body": "Initial",
              "html_url": "https://github.com/NekoCeQ/WTM-Voice-Tool/releases/tag/v2.2.0",
              "assets": []
            }
        """.trimIndent()

        val equalOutcome = UpdateChecker.parseAndCompare(sampleJson, "2.2.0-debug")
        assertTrue(equalOutcome is UpdateCheckOutcome.UpToDate)

        val newerLocalOutcome = UpdateChecker.parseAndCompare(sampleJson, "2.3.0")
        assertTrue(newerLocalOutcome is UpdateCheckOutcome.UpToDate)
    }

    @Test
    fun `parseAndCompare rejects untrusted or http release urls`() {
        val sampleJson = """
            {
              "tag_name": "v2.4.0",
              "name": "WTMVoiceTool v2.4.0",
              "body": "Security test",
              "html_url": "https://evil.example.com/release",
              "assets": [
                {
                  "name": "WTMVoiceTool-release-2.4.0.apk",
                  "size": 10500000,
                  "browser_download_url": "http://github.com/NekoCeQ/WTM-Voice-Tool/releases/download/v2.4.0/app.apk"
                }
              ]
            }
        """.trimIndent()

        val outcome = UpdateChecker.parseAndCompare(sampleJson, "2.3.0")
        assertTrue(outcome is UpdateCheckOutcome.UpdateAvailable)
        val release = (outcome as UpdateCheckOutcome.UpdateAvailable).release
        assertEquals(UpdateChecker.RELEASES_PAGE_URL, release.htmlUrl)
        assertNull(release.apkDownloadUrl)
    }

    @Test
    fun `isTrustedReleaseUrl rejects broad githubusercontent hosts and non-release paths`() {
        val rejected = listOf(
            "https://objects.githubusercontent.com/github-production-release-asset-2e65be/app.apk",
            "https://release-assets.githubusercontent.com/github-production-release-asset/app.apk",
            "https://github.com/NekoCeQ/WTM-Voice-Tool/blob/main/fake.apk"
        )
        for (url in rejected) {
            assertTrue(
                "Expected rejected download url: $url",
                !UpdateChecker.isTrustedReleaseUrl(url, requireDownloadPath = true)
            )
        }
        assertTrue(
            UpdateChecker.isTrustedReleaseUrl(
                "https://github.com/NekoCeQ/WTM-Voice-Tool/releases/download/v2.12.6/WTMVoiceTool.apk",
                requireDownloadPath = true
            )
        )
    }
}
