package com.wtmt.voicechanger.adb

import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import java.util.concurrent.TimeoutException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLProtocolException

enum class AdbErrorCategory {
    SERVICE_NOT_FOUND,
    PAIRING_REQUIRED,
    TLS_HANDSHAKE_FAILED,
    CONNECTION_REFUSED,
    PAIRING_CODE_INVALID,
    NETWORK_ISSUE,
    SECURITY_BLOCKED,
    DAEMON_SURVIVAL_FAILED,
    UNKNOWN
}

enum class AdbRecoveryAction(val label: String) {
    OPEN_WIRELESS_DEBUG("打开无线调试"),
    RE_PAIR("重新配对"),
    ENTER_PORT("填写端口")
}

data class AdbMappedError(
    val category: AdbErrorCategory,
    val userMessage: String,
    val primaryAction: AdbRecoveryAction,
    val secondaryAction: AdbRecoveryAction? = null,
    val rawDetail: String
)

class AdbMappedException(
    val mapped: AdbMappedError,
    cause: Throwable? = null
) : Exception(mapped.userMessage, cause)

object AdbErrorMapper {

    fun map(error: Throwable, isPairingStage: Boolean = false): AdbMappedError {
        if (error is AdbMappedException) return error.mapped

        val chain = collectCauseChain(error)
        val rawDetail = chain.joinToString(" <- ") { t ->
            val name = t.javaClass.simpleName.ifBlank { t.javaClass.name }
            val msg = t.message?.trim().orEmpty()
            if (msg.isNotEmpty()) "$name: $msg" else name
        }

        // 1. Check explicit Chinese security / daemon survival messages first
        for (t in chain) {
            val msg = t.message?.trim().orEmpty()
            if (msg.startsWith("安全拦截：")) {
                return AdbMappedError(
                    category = AdbErrorCategory.SECURITY_BLOCKED,
                    userMessage = msg,
                    primaryAction = AdbRecoveryAction.ENTER_PORT,
                    secondaryAction = null,
                    rawDetail = rawDetail
                )
            }
            if (msg.contains("未能保活") || msg.contains("无法定位应用 APK 路径")) {
                return AdbMappedError(
                    category = AdbErrorCategory.DAEMON_SURVIVAL_FAILED,
                    userMessage = msg,
                    primaryAction = AdbRecoveryAction.OPEN_WIRELESS_DEBUG,
                    secondaryAction = AdbRecoveryAction.ENTER_PORT,
                    rawDetail = rawDetail
                )
            }
        }

        // 2. Network issues
        if (chain.any { t ->
                t is UnknownHostException ||
                    t is NoRouteToHostException ||
                    containsAnyIgnoreCase(
                        t.message,
                        "network is unreachable",
                        "enetunreach",
                        "请先连接 wi-fi",
                        "no wifi"
                    )
            }
        ) {
            val isWifiRequired = chain.any { t ->
                containsAnyIgnoreCase(t.message, "请先连接 wi-fi")
            }
            return AdbMappedError(
                category = AdbErrorCategory.NETWORK_ISSUE,
                userMessage = if (isWifiRequired) {
                    "请先连接 Wi-Fi 后再进行无线调试配对或激活"
                } else {
                    "网络连接异常，请确认手机已连接 Wi-Fi 且未开启局域网隔离后重试"
                },
                primaryAction = AdbRecoveryAction.OPEN_WIRELESS_DEBUG,
                secondaryAction = AdbRecoveryAction.ENTER_PORT,
                rawDetail = rawDetail
            )
        }

        // 3. Pairing stage errors (invalid code, expired port, handshake/EOF/timeout during pair)
        if (isPairingStage && chain.any { t ->
                t is SSLHandshakeException ||
                    t is SSLProtocolException ||
                    t is CertificateException ||
                    t is ConnectException ||
                    t is SocketTimeoutException ||
                    t is TimeoutException ||
                    containsAnyIgnoreCase(
                        t.message,
                        "配对未通过",
                        "配对码",
                        "spake",
                        "bad_record_mac",
                        "decrypt",
                        "wrong",
                        "invalid",
                        "eof",
                        "closed",
                        "refused",
                        "timed out",
                        "timeout",
                        "handshake"
                    )
            }
        ) {
            return AdbMappedError(
                category = AdbErrorCategory.PAIRING_CODE_INVALID,
                userMessage = "配对失败：配对码可能输入有误，或配对端口已过期，请重新打开系统配对弹窗后填写新端口",
                primaryAction = AdbRecoveryAction.ENTER_PORT,
                secondaryAction = AdbRecoveryAction.OPEN_WIRELESS_DEBUG,
                rawDetail = rawDetail
            )
        }

        // 4. Pairing required / explicit unauthorized / certificate rejected (non-pairing stage)
        if (chain.any { t ->
                val className = t.javaClass.simpleName
                className.contains("AdbPairingRequiredException", ignoreCase = true) ||
                    className.contains("AuthenticationFailed", ignoreCase = true) ||
                    containsAnyIgnoreCase(
                        t.message,
                        "pairing required",
                        "not paired",
                        "unauthorized",
                        "unauthorised",
                        "bad_certificate",
                        "bad certificate",
                        "certificate_unknown",
                        "certificate unknown",
                        "unknown_ca",
                        "unknown ca",
                        "cert_revoked",
                        "certificate_revoked",
                        "certificate_required",
                        "access_denied",
                        "certificate rejected",
                        "public key rejected",
                        "key rejected"
                    )
            }
        ) {
            return AdbMappedError(
                category = AdbErrorCategory.PAIRING_REQUIRED,
                userMessage = "无线调试授权已失效或尚未配对，请重新进行配对",
                primaryAction = AdbRecoveryAction.RE_PAIR,
                secondaryAction = AdbRecoveryAction.OPEN_WIRELESS_DEBUG,
                rawDetail = rawDetail
            )
        }

        // 5. Connection refused / reset
        if (chain.any { t ->
                t is ConnectException ||
                    containsAnyIgnoreCase(
                        t.message,
                        "econnrefused",
                        "connection refused",
                        "connection reset",
                        "econnreset",
                        "broken pipe"
                    )
            }
        ) {
            return AdbMappedError(
                category = AdbErrorCategory.CONNECTION_REFUSED,
                userMessage = "连接被拒绝，无线调试端口可能已变化或尚未开启，请打开无线调试查看当前端口后手动填写",
                primaryAction = AdbRecoveryAction.ENTER_PORT,
                secondaryAction = AdbRecoveryAction.OPEN_WIRELESS_DEBUG,
                rawDetail = rawDetail
            )
        }

        // 6. Service not found / discovery timeout
        if (chain.any { t ->
                t is SocketTimeoutException ||
                    t is TimeoutException ||
                    containsAnyIgnoreCase(
                        t.message,
                        "timed out",
                        "timeout",
                        "find a valid host address and port",
                        "未检测到本机无线调试服务"
                    )
            }
        ) {
            return AdbMappedError(
                category = AdbErrorCategory.SERVICE_NOT_FOUND,
                userMessage = "未找到本机无线调试服务，请确认已开启「无线调试」，或直接填写无线调试页面显示的连接端口",
                primaryAction = AdbRecoveryAction.OPEN_WIRELESS_DEBUG,
                secondaryAction = AdbRecoveryAction.ENTER_PORT,
                rawDetail = rawDetail
            )
        }

        // 7. Transient TLS handshake failure (do not force re-pairing immediately)
        if (chain.any { t ->
                t is SSLHandshakeException ||
                    t is SSLProtocolException ||
                    t is SSLException ||
                    t is CertificateException ||
                    containsAnyIgnoreCase(t.message, "handshake", "ssl", "tls")
            }
        ) {
            return AdbMappedError(
                category = AdbErrorCategory.TLS_HANDSHAKE_FAILED,
                userMessage = "TLS 安全握手失败，可能是无线调试端口刚刷新或连接临时中断。请确认「无线调试」仍开启后重试或手动填写当前端口；若已在系统设置中撤销授权，请点「重新配对」",
                primaryAction = AdbRecoveryAction.ENTER_PORT,
                secondaryAction = AdbRecoveryAction.RE_PAIR,
                rawDetail = rawDetail
            )
        }

        // 8. Unknown fallback
        return AdbMappedError(
            category = AdbErrorCategory.UNKNOWN,
            userMessage = "无线调试操作失败，请检查无线调试状态或改用手动填写端口重试",
            primaryAction = AdbRecoveryAction.OPEN_WIRELESS_DEBUG,
            secondaryAction = AdbRecoveryAction.ENTER_PORT,
            rawDetail = rawDetail
        )
    }

    private fun collectCauseChain(error: Throwable): List<Throwable> {
        val result = ArrayList<Throwable>(4)
        var current: Throwable? = error
        val seen = HashSet<Throwable>()
        while (current != null && seen.add(current) && result.size < 8) {
            result.add(current)
            current = current.cause
        }
        return result
    }

    private fun containsAnyIgnoreCase(text: String?, vararg needles: String): Boolean {
        if (text.isNullOrBlank()) return false
        val lower = text.lowercase()
        return needles.any { lower.contains(it.lowercase()) }
    }
}
