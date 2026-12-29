package com.wtmt.voicechanger

import com.wtmt.voicechanger.util.AppIntegrityVerifier
import com.wtmt.voicechanger.util.IntegrityStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIntegrityVerifierTest {

    private val sampleOfficialSha = "0123456789ABCDEF0123456789ABCDEF0123456789ABCDEF0123456789ABCDEF"

    @Test
    fun officialReleasePassesVerification() {
        val r = AppIntegrityVerifier.evaluate(
            isDebugBuild = false,
            expectedSigningSha256 = sampleOfficialSha,
            actualSigningSha256 = sampleOfficialSha.lowercase(),
            actualPackageName = "com.wtmt.voicechanger",
            actualAppLabel = "WTMVoiceTool"
        )
        assertEquals(IntegrityStatus.OFFICIAL_VERIFIED, r.status)
        assertTrue(r.isOfficial)
        assertFalse(r.isUnofficialRelease)
        assertTrue(r.reasons.isEmpty())
    }

    @Test
    fun detectsRepackagedSignatureAndRenamedApp() {
        val r = AppIntegrityVerifier.evaluate(
            isDebugBuild = false,
            expectedSigningSha256 = sampleOfficialSha,
            actualSigningSha256 = "FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFF",
            actualPackageName = "com.fake.box",
            actualAppLabel = "某改名语音盒"
        )
        assertEquals(IntegrityStatus.UNOFFICIAL_REPACKAGED, r.status)
        assertTrue(r.isUnofficialRelease)
        assertEquals(3, r.reasons.size)
    }

    @Test
    fun debugBuildIsNeverFlaggedAsRepackaged() {
        val r = AppIntegrityVerifier.evaluate(
            isDebugBuild = true,
            expectedSigningSha256 = sampleOfficialSha,
            actualSigningSha256 = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
            actualPackageName = "com.wtmt.voicechanger.debug",
            actualAppLabel = "WTMVoiceTool"
        )
        assertEquals(IntegrityStatus.DEBUG_BUILD, r.status)
        assertFalse(r.isUnofficialRelease)
    }

    @Test
    fun formatsColonSeparatedSha256Fingerprint() {
        assertEquals("AA:BB:CC:DD", AppIntegrityVerifier.formatColonHex("aabbccdd"))
    }

    @Test
    fun officialBetaBuildPassesVerificationWithMatchingOfficialSignature() {
        val ok = AppIntegrityVerifier.evaluate(
            isDebugBuild = false,
            expectedSigningSha256 = sampleOfficialSha,
            actualSigningSha256 = sampleOfficialSha,
            actualPackageName = "com.wtmt.voicechanger.beta",
            actualAppLabel = "WTMVoiceTool Beta",
            versionName = "2.12.5.6-beta"
        )
        assertEquals(IntegrityStatus.OFFICIAL_VERIFIED, ok.status)
        assertTrue(ok.isOfficial)

        val badSig = AppIntegrityVerifier.evaluate(
            isDebugBuild = false,
            expectedSigningSha256 = sampleOfficialSha,
            actualSigningSha256 = "FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFF",
            actualPackageName = "com.wtmt.voicechanger.beta",
            actualAppLabel = "WTMVoiceTool Beta",
            versionName = "2.12.5.6-beta"
        )
        assertEquals(IntegrityStatus.UNOFFICIAL_REPACKAGED, badSig.status)

        val emptyExpected = AppIntegrityVerifier.evaluate(
            isDebugBuild = false,
            expectedSigningSha256 = "",
            actualSigningSha256 = sampleOfficialSha,
            actualPackageName = "com.wtmt.voicechanger.beta",
            actualAppLabel = "WTMVoiceTool Beta",
            versionName = "2.12.5.6-beta"
        )
        assertEquals(IntegrityStatus.UNOFFICIAL_REPACKAGED, emptyExpected.status)
    }
}
