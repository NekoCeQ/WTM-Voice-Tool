package com.wtmt.voicechanger.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.concurrent.CancellationException

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long,
    val publishedAt: String
)

sealed class UpdateCheckOutcome {
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckOutcome()
    data class UpToDate(val currentVersion: String, val latestVersion: String) : UpdateCheckOutcome()
    data class Error(val message: String) : UpdateCheckOutcome()
}

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAssetDto> = emptyList()
)

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = ""
)

object UpdateChecker {

    const val REPO_OWNER = "NekoCeQ"
    const val REPO_NAME = "WTM-Voice-Tool"
    const val REPO_URL = "https://github.com/$REPO_OWNER/$REPO_NAME"
    const val RELEASES_PAGE_URL = "$REPO_URL/releases"
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"

    internal fun isTrustedReleaseUrl(rawUrl: String, requireDownloadPath: Boolean = false): Boolean {
        val trimmed = rawUrl.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        if (!"https".equals(uri.scheme, ignoreCase = true)) return false
        if (uri.rawUserInfo != null) return false
        val host = uri.host?.lowercase() ?: return false
        if (host != "github.com") return false
        val path = uri.normalize().path?.lowercase() ?: return false
        if (path.contains("..")) return false
        return if (requireDownloadPath) {
            path.startsWith("/nekoceq/wtm-voice-tool/releases/download/") ||
                path.startsWith("/nekoqura/wtm-voice-tool/releases/download/")
        } else {
            path == "/nekoceq/wtm-voice-tool" ||
                path == "/nekoqura/wtm-voice-tool" ||
                path == "/nekoceq/wtm-voice-tool/releases" ||
                path == "/nekoqura/wtm-voice-tool/releases" ||
                path.startsWith("/nekoceq/wtm-voice-tool/releases/") ||
                path.startsWith("/nekoqura/wtm-voice-tool/releases/")
        }
    }

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cachedEtag: String? = null

    @Volatile
    private var cachedBody: String? = null

    suspend fun checkLatestRelease(currentVersion: String): UpdateCheckOutcome =
        withContext(Dispatchers.IO) {
            val attempts = listOf(6000 to 8000, 10000 to 12000)
            var lastError = UpdateCheckOutcome.Error("网络连接失败，请检查网络或代理设置")
            for ((index, timeouts) in attempts.withIndex()) {
                var connection: HttpURLConnection? = null
                try {
                    val url = URL(LATEST_RELEASE_API)
                    connection = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = timeouts.first
                        readTimeout = timeouts.second
                        setRequestProperty("Accept", "application/vnd.github+json")
                        setRequestProperty("User-Agent", "WTMVoiceTool/$currentVersion")
                        cachedEtag?.let { setRequestProperty("If-None-Match", it) }
                    }

                    val code = connection.responseCode
                    return@withContext when (code) {
                        in 200..299 -> {
                            val body = BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8)).use {
                                it.readText()
                            }
                            cachedEtag = connection.getHeaderField("ETag")
                            cachedBody = body
                            parseAndCompare(body, currentVersion)
                        }
                        HttpURLConnection.HTTP_NOT_MODIFIED -> {
                            val body = cachedBody
                            if (!body.isNullOrBlank()) {
                                parseAndCompare(body, currentVersion)
                            } else {
                                cachedEtag = null
                                UpdateCheckOutcome.Error("检查更新缓存失效，请重试")
                            }
                        }
                        404 -> UpdateCheckOutcome.Error("暂未检测到公开 Release（尚未发版或仓库为私有）")
                        403 -> {
                            val remaining = connection.getHeaderField("X-RateLimit-Remaining")
                            if (remaining == "0") {
                                UpdateCheckOutcome.Error("GitHub API 请求次数已达上限，请稍后再试或直接访问发布页")
                            } else {
                                UpdateCheckOutcome.Error("GitHub API 请求受限，请稍后再试或直接访问发布页")
                            }
                        }
                        else -> UpdateCheckOutcome.Error("检查更新失败（HTTP $code）")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    lastError = UpdateCheckOutcome.Error("网络连接失败，请检查网络或代理设置")
                } finally {
                    connection?.disconnect()
                }
            }
            lastError
        }

    internal fun parseAndCompare(jsonBody: String, currentVersion: String): UpdateCheckOutcome {
        val dto = runCatching { json.decodeFromString<GitHubReleaseDto>(jsonBody) }.getOrNull()
            ?: return UpdateCheckOutcome.Error("解析更新信息失败")

        val remoteVersion = normalizeVersion(dto.tagName.ifBlank { dto.name })
        val localVersion = normalizeVersion(currentVersion)
        if (remoteVersion.isBlank()) {
            return UpdateCheckOutcome.Error("未获取到有效版本号")
        }

        if (compareVersions(remoteVersion, localVersion) > 0) {
            val preferredApk = selectPreferredApkAsset(dto.assets)
            val release = AppReleaseInfo(
                tagName = dto.tagName.ifBlank { "v$remoteVersion" },
                versionName = remoteVersion,
                releaseTitle = dto.name.ifBlank { "WTMVoiceTool v$remoteVersion" },
                releaseNotes = dto.body.trim().ifBlank { "包含功能优化与问题修复。" },
                htmlUrl = dto.htmlUrl.trim().takeIf { isTrustedReleaseUrl(it, requireDownloadPath = false) } ?: RELEASES_PAGE_URL,
                apkDownloadUrl = preferredApk?.browserDownloadUrl?.trim()?.takeIf { isTrustedReleaseUrl(it, requireDownloadPath = true) },
                apkFileName = preferredApk?.name?.takeIf { it.isNotBlank() },
                apkSizeBytes = preferredApk?.size ?: 0L,
                publishedAt = dto.publishedAt.take(10)
            )
            return UpdateCheckOutcome.UpdateAvailable(release)
        }

        return UpdateCheckOutcome.UpToDate(
            currentVersion = localVersion.ifBlank { currentVersion },
            latestVersion = remoteVersion
        )
    }

    private fun selectPreferredApkAsset(assets: List<GitHubAssetDto>): GitHubAssetDto? {
        val apkAssets = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apkAssets.isEmpty()) return null
        return apkAssets.firstOrNull {
            it.name.contains("release", ignoreCase = true) && !it.name.contains("debug", ignoreCase = true)
        } ?: apkAssets.firstOrNull {
            !it.name.contains("debug", ignoreCase = true)
        } ?: apkAssets.first()
    }

    /**
     * Strips leading 'v'/'V' and any suffix like '-debug', '-beta.1', '+build'.
     */
    fun normalizeVersion(raw: String): String {
        return raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .trim()
    }

    /**
     * Compares two dot-separated version strings.
     * Returns > 0 if [remote] is newer than [local], 0 if equal, < 0 if older.
     */
    fun compareVersions(remote: String, local: String): Int {
        val rParts = normalizeVersion(remote).split('.').map { it.toIntOrNull() ?: 0 }
        val lParts = normalizeVersion(local).split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }
}
