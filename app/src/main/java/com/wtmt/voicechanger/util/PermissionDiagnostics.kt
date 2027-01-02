package com.wtmt.voicechanger.util

data class PermissionDiagnosticsSnapshot(
    val deviceModel: String,
    val manufacturer: String,
    val androidVersion: String,
    val sdkInt: Int,
    val currentEngine: String,
    val failedStep: String,
    val notificationPermissionGranted: Boolean,
    val wifiConnected: Boolean,
    val mdnsPortDiscovered: Boolean,
    val shizukuInstalled: Boolean,
    val shizukuRunning: Boolean,
    val shizukuAuthorized: Boolean,
    val shizukuBinderAlive: Boolean,
    val lastRawException: String?
)

object PermissionDiagnosticsFormatter {

    private val sensitiveKeyValueRegex =
        Regex("(?i)\\b(token|password|secret|auth|pairing[_-]?code|wtmt_daemon_token)\\s*[:=]\\s*\\S+")
    private val longHexRegex = Regex("\\b[0-9a-fA-F]{32,}\\b")

    fun sanitize(raw: String?, sensitiveValues: Collection<String> = emptyList()): String {
        if (raw.isNullOrBlank()) return "无"
        var sanitized = raw.trim()
        for (secret in sensitiveValues) {
            val trimmed = secret.trim()
            if (trimmed.length >= 4) {
                sanitized = sanitized.replace(trimmed, "[REDACTED]")
            }
        }
        sanitized = sensitiveKeyValueRegex.replace(sanitized) { match ->
            "${match.groupValues[1]}=[REDACTED]"
        }
        sanitized = longHexRegex.replace(sanitized, "[REDACTED]")
        return sanitized
    }

    fun format(
        snapshot: PermissionDiagnosticsSnapshot,
        sensitiveValues: Collection<String> = emptyList()
    ): String {
        val notifText = if (snapshot.notificationPermissionGranted) "已授予" else "未授予"
        val wifiText = if (snapshot.wifiConnected) "已连接" else "未连接"
        val mdnsText = if (snapshot.mdnsPortDiscovered) "是" else "否"
        val shizukuText = buildString {
            append("安装=${yesNo(snapshot.shizukuInstalled)}")
            append(" / 运行=${yesNo(snapshot.shizukuRunning)}")
            append(" / 授权=${yesNo(snapshot.shizukuAuthorized)}")
            append(" / binder=${if (snapshot.shizukuBinderAlive) "存活" else "断开"}")
        }
        val rawErr = sanitize(snapshot.lastRawException, sensitiveValues)
        return buildString {
            appendLine("=== WTMVoiceTool 权限诊断信息 ===")
            appendLine("机型：${snapshot.deviceModel}")
            appendLine("厂商：${snapshot.manufacturer}")
            appendLine("Android 版本：${snapshot.androidVersion}")
            appendLine("SDK：${snapshot.sdkInt}")
            appendLine("当前引擎：${snapshot.currentEngine}")
            appendLine("卡在哪一步：${snapshot.failedStep.ifBlank { "未记录" }}")
            appendLine("通知权限：$notifText")
            appendLine("Wi-Fi 状态：$wifiText")
            appendLine("mDNS 是否发现端口：$mdnsText")
            appendLine("Shizuku 状态：$shizukuText")
            append("最近一次原始异常：$rawErr")
        }
    }

    private fun yesNo(flag: Boolean): String = if (flag) "是" else "否"
}
