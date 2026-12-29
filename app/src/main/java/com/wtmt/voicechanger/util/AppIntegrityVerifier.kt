package com.wtmt.voicechanger.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.wtmt.voicechanger.BuildConfig
import java.security.MessageDigest

enum class IntegrityStatus {
    OFFICIAL_VERIFIED,
    DEBUG_BUILD,
    UNOFFICIAL_REPACKAGED
}

data class AppIntegrityReport(
    val status: IntegrityStatus,
    val actualSha256: String,
    val formattedSha256: String,
    val packageName: String,
    val appLabel: String,
    val reasons: List<String>
) {
    val isOfficial: Boolean get() = status == IntegrityStatus.OFFICIAL_VERIFIED
    val isUnofficialRelease: Boolean get() = status == IntegrityStatus.UNOFFICIAL_REPACKAGED
}

/**
 * Verifies APK signing certificate SHA-256, package name, and display label against official release metadata.
 * Purely informational & GPL-3.0 friendly: never blocks self-built or modified forks from running,
 * while alerting end users if a renamed/repacked APK was redistributed unofficially.
 */
object AppIntegrityVerifier {

    private const val EXPECTED_PACKAGE_NAME = "com.wtmt.voicechanger"
    private const val EXPECTED_APP_LABEL = "WTMVoiceTool"
    private const val EXPECTED_BETA_PACKAGE_NAME = "com.wtmt.voicechanger.beta"
    private const val EXPECTED_BETA_APP_LABEL = "WTMVoiceTool Beta"

    fun verify(context: Context): AppIntegrityReport {
        val pkgName = context.packageName
        val label = runCatching {
            context.applicationInfo.loadLabel(context.packageManager).toString()
        }.getOrDefault("")

        val actualSha256 = readSigningCertSha256(context).orEmpty()
        val formatted = formatColonHex(actualSha256)

        return evaluate(
            isDebugBuild = BuildConfig.DEBUG,
            expectedSigningSha256 = BuildConfig.OFFICIAL_SIGNING_SHA256,
            actualSigningSha256 = actualSha256,
            actualPackageName = pkgName,
            actualAppLabel = label,
            versionName = BuildConfig.VERSION_NAME
        ).copy(formattedSha256 = formatted)
    }

    internal fun evaluate(
        isDebugBuild: Boolean,
        expectedSigningSha256: String,
        actualSigningSha256: String,
        actualPackageName: String,
        actualAppLabel: String,
        versionName: String = ""
    ): AppIntegrityReport {
        val cleanExpected = expectedSigningSha256.trim().replace(":", "").uppercase()
        val cleanActual = actualSigningSha256.trim().replace(":", "").uppercase()

        if (isDebugBuild) {
            return AppIntegrityReport(
                status = IntegrityStatus.DEBUG_BUILD,
                actualSha256 = cleanActual,
                formattedSha256 = formatColonHex(cleanActual),
                packageName = actualPackageName,
                appLabel = actualAppLabel,
                reasons = listOf("开发调试构建 (Debug)")
            )
        }

        val isOfficialBetaVariant = versionName.endsWith("-beta", ignoreCase = true) &&
            actualPackageName == EXPECTED_BETA_PACKAGE_NAME &&
            actualAppLabel == EXPECTED_BETA_APP_LABEL

        val reasons = mutableListOf<String>()
        if (!isOfficialBetaVariant) {
            if (actualPackageName != EXPECTED_PACKAGE_NAME) {
                reasons.add("包名已被修改（当前：$actualPackageName）")
            }
            if (actualAppLabel != EXPECTED_APP_LABEL) {
                reasons.add("应用名称已被修改（当前：$actualAppLabel）")
            }
        }
        when {
            cleanExpected.isEmpty() ->
                reasons.add("未包含官方签名指纹（自行编译或非官方构建）")
            cleanActual.isEmpty() ->
                reasons.add("无法读取当前安装包签名证书")
            !cleanActual.equals(cleanExpected, ignoreCase = true) ->
                reasons.add("APK 签名证书与官方发布版不一致（已被第三方重打包签名）")
        }

        val status = if (reasons.isEmpty()) {
            IntegrityStatus.OFFICIAL_VERIFIED
        } else {
            IntegrityStatus.UNOFFICIAL_REPACKAGED
        }

        return AppIntegrityReport(
            status = status,
            actualSha256 = cleanActual,
            formattedSha256 = formatColonHex(cleanActual),
            packageName = actualPackageName,
            appLabel = actualAppLabel,
            reasons = reasons
        )
    }

    @Suppress("DEPRECATION")
    private fun readSigningCertSha256(context: Context): String? = runCatching {
        val pm = context.packageManager
        val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo
            val sigs = if (signingInfo != null) {
                if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
                else signingInfo.signingCertificateHistory
            } else null
            sigs?.firstOrNull()?.toByteArray()
        } else {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            info.signatures?.firstOrNull()?.toByteArray()
        }
        certBytes?.let { bytes ->
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            digest.joinToString("") { "%02X".format(it) }
        }
    }.getOrNull()

    fun formatColonHex(hex: String): String {
        val clean = hex.trim().replace(":", "").uppercase()
        if (clean.length < 4) return clean
        return clean.chunked(2).joinToString(":")
    }
}
