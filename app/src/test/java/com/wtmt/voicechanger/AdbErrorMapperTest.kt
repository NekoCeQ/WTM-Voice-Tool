package com.wtmt.voicechanger

import com.wtmt.voicechanger.adb.AdbErrorCategory
import com.wtmt.voicechanger.adb.AdbErrorMapper
import com.wtmt.voicechanger.adb.AdbRecoveryAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class AdbErrorMapperTest {

    @Test
    fun mapsServiceDiscoveryTimeoutWithoutLeakingEnglish() {
        val raw = "Timed out while trying to find a valid host address and port"
        val mapped = AdbErrorMapper.map(IOException(raw), isPairingStage = false)
        assertEquals(AdbErrorCategory.SERVICE_NOT_FOUND, mapped.category)
        assertEquals(AdbRecoveryAction.OPEN_WIRELESS_DEBUG, mapped.primaryAction)
        assertFalse(mapped.userMessage.contains("Timed out"))
        assertFalse(mapped.userMessage.contains("Exception"))
        assertTrue(mapped.rawDetail.contains(raw))
    }

    @Test
    fun mapsTransientTlsHandshakeWithoutForcingRepair() {
        val sslMapped = AdbErrorMapper.map(SSLHandshakeException("handshake failed"), isPairingStage = false)
        assertEquals(AdbErrorCategory.TLS_HANDSHAKE_FAILED, sslMapped.category)
        assertEquals(AdbRecoveryAction.ENTER_PORT, sslMapped.primaryAction)
        assertEquals(AdbRecoveryAction.RE_PAIR, sslMapped.secondaryAction)
        assertFalse(sslMapped.userMessage.contains("handshake"))

        val peerClosed = AdbErrorMapper.map(SSLHandshakeException("Connection closed by peer"), isPairingStage = false)
        assertEquals(AdbErrorCategory.TLS_HANDSHAKE_FAILED, peerClosed.category)
        assertEquals(AdbRecoveryAction.ENTER_PORT, peerClosed.primaryAction)
        assertEquals(AdbRecoveryAction.RE_PAIR, peerClosed.secondaryAction)
        assertFalse(peerClosed.userMessage.contains("Connection closed"))
    }

    @Test
    fun mapsPairingRequiredFromExplicitCertRejectionAndUnauthorized() {
        val badCert = AdbErrorMapper.map(SSLHandshakeException("SSLV3_ALERT_BAD_CERTIFICATE"), isPairingStage = false)
        assertEquals(AdbErrorCategory.PAIRING_REQUIRED, badCert.category)
        assertEquals(AdbRecoveryAction.RE_PAIR, badCert.primaryAction)

        val unknownCa = AdbErrorMapper.map(SSLHandshakeException("TLSV1_ALERT_UNKNOWN_CA"), isPairingStage = false)
        assertEquals(AdbErrorCategory.PAIRING_REQUIRED, unknownCa.category)
        assertEquals(AdbRecoveryAction.RE_PAIR, unknownCa.primaryAction)

        val msgMapped = AdbErrorMapper.map(IllegalStateException("pairing required"), isPairingStage = false)
        assertEquals(AdbErrorCategory.PAIRING_REQUIRED, msgMapped.category)
        assertEquals(AdbRecoveryAction.RE_PAIR, msgMapped.primaryAction)
        assertFalse(msgMapped.userMessage.contains("pairing required"))

        val unauthMapped = AdbErrorMapper.map(IllegalStateException("unauthorized"), isPairingStage = false)
        assertEquals(AdbErrorCategory.PAIRING_REQUIRED, unauthMapped.category)
        assertEquals(AdbRecoveryAction.RE_PAIR, unauthMapped.primaryAction)
    }

    @Test
    fun mapsConnectionRefusedWithoutLeakingEnglish() {
        val mapped = AdbErrorMapper.map(ConnectException("ECONNREFUSED"), isPairingStage = false)
        assertEquals(AdbErrorCategory.CONNECTION_REFUSED, mapped.category)
        assertEquals(AdbRecoveryAction.ENTER_PORT, mapped.primaryAction)
        assertFalse(mapped.userMessage.contains("ECONNREFUSED"))
        assertTrue(mapped.rawDetail.contains("ECONNREFUSED"))
    }

    @Test
    fun mapsPairingStageInvalidCodeOrExpiredPort() {
        val mapped = AdbErrorMapper.map(RuntimeException("wrong pairing code / bad_record_mac"), isPairingStage = true)
        assertEquals(AdbErrorCategory.PAIRING_CODE_INVALID, mapped.category)
        assertEquals(AdbRecoveryAction.ENTER_PORT, mapped.primaryAction)
        assertFalse(mapped.userMessage.contains("bad_record_mac"))
    }

    @Test
    fun mapsNetworkIssueWithoutLeakingEnglish() {
        val mapped = AdbErrorMapper.map(UnknownHostException("Unable to resolve host"), isPairingStage = false)
        assertEquals(AdbErrorCategory.NETWORK_ISSUE, mapped.category)
        assertEquals(AdbRecoveryAction.OPEN_WIRELESS_DEBUG, mapped.primaryAction)
        assertFalse(mapped.userMessage.contains("UnknownHostException"))

        val wifiMapped = AdbErrorMapper.map(IllegalStateException("请先连接 Wi-Fi"), isPairingStage = true)
        assertEquals(AdbErrorCategory.NETWORK_ISSUE, wifiMapped.category)
        assertEquals("请先连接 Wi-Fi 后再进行无线调试配对或激活", wifiMapped.userMessage)
    }

    @Test
    fun mapsUnknownEnglishExceptionToChineseFallback() {
        val mapped = AdbErrorMapper.map(RuntimeException("Unexpected native failure XYZ"), isPairingStage = false)
        assertEquals(AdbErrorCategory.UNKNOWN, mapped.category)
        assertEquals(AdbRecoveryAction.OPEN_WIRELESS_DEBUG, mapped.primaryAction)
        assertFalse(mapped.userMessage.contains("Unexpected"))
        assertFalse(mapped.userMessage.contains("Exception"))
        assertTrue(mapped.rawDetail.contains("Unexpected native failure XYZ"))
    }
}
