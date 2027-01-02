package com.wtmt.voicechanger

import com.wtmt.voicechanger.util.PermissionDiagnosticsFormatter
import com.wtmt.voicechanger.util.PermissionDiagnosticsSnapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionDiagnosticsTest {

    @Test
    fun formatsAllElevenFieldsAndRedactsSecrets() {
        val fakeToken = "0123456789abcdef0123456789abcdef0123456789abcdef"
        val snapshot = PermissionDiagnosticsSnapshot(
            deviceModel = "Pixel 8",
            manufacturer = "Google",
            androidVersion = "14",
            sdkInt = 34,
            currentEngine = "内置无线 ADB",
            failedStep = "无线 ADB 一键激活",
            notificationPermissionGranted = true,
            wifiConnected = false,
            mdnsPortDiscovered = false,
            shizukuInstalled = true,
            shizukuRunning = false,
            shizukuAuthorized = false,
            shizukuBinderAlive = false,
            lastRawException = "SSLHandshakeException: token=$fakeToken WTMT_DAEMON_TOKEN=$fakeToken pairingCode=123456"
        )

        val output = PermissionDiagnosticsFormatter.format(
            snapshot = snapshot,
            sensitiveValues = listOf(fakeToken)
        )

        assertTrue(output.contains("机型：Pixel 8"))
        assertTrue(output.contains("厂商：Google"))
        assertTrue(output.contains("Android 版本：14"))
        assertTrue(output.contains("SDK：34"))
        assertTrue(output.contains("当前引擎：内置无线 ADB"))
        assertTrue(output.contains("卡在哪一步：无线 ADB 一键激活"))
        assertTrue(output.contains("通知权限：已授予"))
        assertTrue(output.contains("Wi-Fi 状态：未连接"))
        assertTrue(output.contains("mDNS 是否发现端口：否"))
        assertTrue(output.contains("Shizuku 状态：安装=是 / 运行=否 / 授权=否 / binder=断开"))
        assertTrue(output.contains("最近一次原始异常："))

        assertFalse(output.contains(fakeToken))
        assertFalse(output.contains("123456"))
        assertTrue(output.contains("[REDACTED]"))
    }
}
