package com.wtmt.voicechanger.network

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import com.wtmt.voicechanger.storage.PathSafetyGuard
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

enum class WtLiveSort(val label: String, val apiValue: String) {
    DOWNLOADS("最多下载", "downloads"),
    RATING("最多点赞", "rating"),
    CREATED("最新发布", "created")
}

enum class WtLiveCategory(val label: String) {
    GROUND("陆战"),
    AIR("空战"),
    NAVAL("海战"),
    CREW("车组"),
    RWR("RWR")
}

data class WtLiveSoundItem(
    val id: Long,
    val postUrl: String,
    val authorName: String,
    val fileName: String,
    val downloadUrl: String,
    val fileSizeBytes: Long,
    val downloads: Int,
    val likes: Int,
    val createdEpochSec: Long,
    val summary: String,
    val thumbnailUrl: String?,
    val categories: Set<WtLiveCategory>,
    val views: Int = 0,
    val fullDescription: String = "",
    val imageUrls: List<String> = emptyList(),
    val tags: List<String> = emptyList()
)

data class WtLiveFeedPage(
    val items: List<WtLiveSoundItem>,
    val page: Int,
    val hasMore: Boolean
)

object WtLiveClient {
    const val FEED_SOUNDS_URL = "https://live.warthunder.com/feed/sounds/"
    const val MAX_ARCHIVE_DOWNLOAD_BYTES: Long = PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES
    private const val GET_REGULAR_URL = "https://live.warthunder.com/api/feed/get_regular/"
    private const val DEFAULT_PAGE_SIZE = 25
    private const val MAX_REDIRECTS = 5
    private const val FEED_CONNECT_TIMEOUT_SEC = 7L
    private const val FEED_READ_TIMEOUT_SEC = 10L
    private const val FEED_WRITE_TIMEOUT_SEC = 10L
    private const val FEED_CALL_TIMEOUT_SEC = 18L
    private const val IMAGE_CONNECT_TIMEOUT_SEC = 7L
    private const val IMAGE_READ_TIMEOUT_SEC = 10L
    private const val IMAGE_CALL_TIMEOUT_SEC = 16L
    private const val DOWNLOAD_CONNECT_TIMEOUT_SEC = 12L
    private const val DOWNLOAD_READ_TIMEOUT_SEC = 20L
    private const val FEED_RETRY_DELAY_MS = 600L
    private val RETRYABLE_HTTP_CODES = setOf(429, 502, 503, 504)
    private val FORM_MEDIA_TYPE = "application/x-www-form-urlencoded; charset=UTF-8".toMediaType()
    private val sharedConnectionPool = ConnectionPool(8, 5, TimeUnit.MINUTES)
    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(sharedConnectionPool)
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .retryOnConnectionFailure(true)
        .build()

    fun feedHttpClient(): OkHttpClient = baseClient.newBuilder()
        .connectTimeout(FEED_CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
        .readTimeout(FEED_READ_TIMEOUT_SEC, TimeUnit.SECONDS)
        .writeTimeout(FEED_WRITE_TIMEOUT_SEC, TimeUnit.SECONDS)
        .callTimeout(FEED_CALL_TIMEOUT_SEC, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun imageHttpClient(): OkHttpClient = baseClient.newBuilder()
        .connectTimeout(IMAGE_CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
        .readTimeout(IMAGE_READ_TIMEOUT_SEC, TimeUnit.SECONDS)
        .callTimeout(IMAGE_CALL_TIMEOUT_SEC, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun downloadHttpClient(followRedirects: Boolean): OkHttpClient = baseClient.newBuilder()
        .connectTimeout(DOWNLOAD_CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
        .readTimeout(DOWNLOAD_READ_TIMEOUT_SEC, TimeUnit.SECONDS)
        .followRedirects(followRedirects)
        .followSslRedirects(followRedirects)
        .build()
    private const val PROGRESS_BYTE_INTERVAL = 128L * 1024L
    private const val PROGRESS_TIME_INTERVAL_MS = 120L
    private const val MULTI_THREAD_COUNT = 4
    private const val MULTI_THREAD_THRESHOLD_BYTES = 4L * 1024L * 1024L
    private const val MAX_CHUNK_RETRIES = 2
    private const val CHUNK_RETRY_DELAY_MS = 600L
    private const val MAX_EXTRACTED_TAGS = 20
    private const val MOBILE_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private class RangeUnsupportedException(message: String) : IOException(message)

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val htmlTagRegex = Regex("<[^>]+>")
    private val htmlBreakRegex = Regex("(?i)<br\\s*/?>|</p>|</div>|</li>")
    private val whitespaceRegex = Regex("\\s+")
    private val multipleNewlinesRegex = Regex("\\n{3,}")
    private val hashtagRegex = Regex("#([A-Za-z0-9_\\u4e00-\\u9fa5]+)")
    private val contentRangeRegex = Regex("bytes\\s+\\d+-\\d+/(\\d+)", RegexOption.IGNORE_CASE)
    private val illegalFileNameRegex = Regex("[^A-Za-z0-9._\\-\\u4e00-\\u9fa5]+")

    private val groundKeywords = listOf("tank", "ground", "ground_forces", "陆战", "坦克")
    private val airKeywords = listOf("aircraft", "air_forces", "plane", "jet", "missile", "空战", "导弹")
    private val rwrKeywords = listOf("rwr", "radar warning")
    private val navalKeywords = listOf("naval", "ship", "海战", "战舰")
    private val crewKeywords = listOf("crew", "voice", "dialog", "语音", "车组")

    fun normalizeSearchQuery(rawQuery: String): String {
        val tokens = rawQuery.trim().split(whitespaceRegex).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return ""
        return tokens.joinToString(" ") { token ->
            if (token.startsWith("#")) token else "#$token"
        }
    }

    fun buildFormBody(page: Int, sort: WtLiveSort, rawQuery: String): String {
        val safePage = page.coerceAtLeast(0)
        val normalized = normalizeSearchQuery(rawQuery)
        val sb = StringBuilder()
        sb.append("content=sound")
        sb.append("&page=").append(safePage)
        sb.append("&sort=").append(URLEncoder.encode(sort.apiValue, StandardCharsets.UTF_8.name()))
        if (normalized.isNotEmpty()) {
            sb.append("&searchString=").append(URLEncoder.encode(normalized, StandardCharsets.UTF_8.name()))
        }
        return sb.toString()
    }

    fun cleanHtmlSummary(raw: String?, maxLength: Int = 140): String {
        if (raw.isNullOrBlank()) return ""
        val decoded = decodeHtmlEntities(
            raw
                .replace(Regex("(?i)<br\\s*/?>"), " ")
                .replace(Regex("(?i)</p>"), " ")
                .replace(htmlTagRegex, " ")
        )
            .replace(whitespaceRegex, " ")
            .trim()
        if (decoded.length <= maxLength) return decoded
        return decoded.take(maxLength).trimEnd() + "..."
    }

    fun cleanHtmlDescription(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val withBreaks = decodeHtmlEntities(
            raw
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .replace(htmlBreakRegex, "\n")
                .replace(htmlTagRegex, "")
        )
        return withBreaks
            .lines()
            .joinToString("\n") { it.trim() }
            .replace(multipleNewlinesRegex, "\n\n")
            .trim()
    }

    fun extractHashtags(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val seen = linkedSetOf<String>()
        for (match in hashtagRegex.findAll(raw)) {
            val tag = "#${match.groupValues[1]}"
            if (seen.add(tag) && seen.size >= MAX_EXTRACTED_TAGS) break
        }
        return seen.toList()
    }

    fun parseContentRangeTotal(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        val total = contentRangeRegex.find(header)?.groupValues?.getOrNull(1)?.toLongOrNull()
        return total?.takeIf { it > 0L }
    }

    fun splitDownloadRanges(totalBytes: Long, threadCount: Int): List<LongRange> {
        if (totalBytes <= 0L) return emptyList()
        val safeThreads = threadCount.coerceAtLeast(1)
        if (safeThreads == 1 || totalBytes < safeThreads.toLong()) {
            return listOf(0L..(totalBytes - 1L))
        }
        val baseSize = totalBytes / safeThreads
        val remainder = totalBytes % safeThreads
        val ranges = mutableListOf<LongRange>()
        var start = 0L
        for (i in 0 until safeThreads) {
            val chunkSize = baseSize + if (i < remainder) 1L else 0L
            val end = start + chunkSize - 1L
            ranges.add(start..end)
            start = end + 1L
        }
        return ranges
    }

    private fun decodeHtmlEntities(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
    }

    fun detectCategories(fileName: String, description: String): Set<WtLiveCategory> {
        val haystack = "${fileName.lowercase()} ${description.lowercase()}"
        val result = linkedSetOf<WtLiveCategory>()
        if (groundKeywords.any { haystack.contains(it) }) {
            result.add(WtLiveCategory.GROUND)
        }
        if (airKeywords.any { haystack.contains(it) }) {
            result.add(WtLiveCategory.AIR)
        }
        if (rwrKeywords.any { haystack.contains(it) }) {
            result.add(WtLiveCategory.RWR)
            result.add(WtLiveCategory.AIR)
        }
        if (navalKeywords.any { haystack.contains(it) }) {
            result.add(WtLiveCategory.NAVAL)
        }
        if (crewKeywords.any { haystack.contains(it) }) {
            result.add(WtLiveCategory.CREW)
        }
        return result
    }

    fun sanitizeFileName(rawName: String, fallbackId: Long = 0L): String {
        val trimmed = rawName.trim().substringAfterLast('/').substringAfterLast('\\')
        val cleaned = trimmed.replace(illegalFileNameRegex, "_").trim('_', '.')
        if (cleaned.isNotEmpty()) return cleaned
        return if (fallbackId > 0L) "sound_mod_$fallbackId.zip" else "sound_mod.zip"
    }

    internal fun validateSafeHttpsUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: throw IllegalArgumentException("下载链接格式无效")
        if (!"https".equals(uri.scheme, ignoreCase = true)) {
            throw IllegalArgumentException("安全拦截：仅允许 HTTPS 下载链接")
        }
        if (!uri.rawUserInfo.isNullOrEmpty()) {
            throw IllegalArgumentException("安全拦截：下载链接禁止包含用户信息")
        }
        val rawHost = uri.host ?: throw IllegalArgumentException("下载链接缺少主机名")
        val host = rawHost.trim().removePrefix("[").removeSuffix("]").substringBefore('%').lowercase()
        if (host.isEmpty() || host == "localhost" || host.endsWith(".local")) {
            throw IllegalArgumentException("安全拦截：禁止访问本机或本地主机地址")
        }
        if (isDisallowedLiteralIp(host)) {
            throw IllegalArgumentException("安全拦截：禁止向回环或内网地址发起下载请求")
        }
        return trimmed
    }

    internal fun validateWtLiveEntryUrl(rawUrl: String): String {
        val safe = validateSafeHttpsUrl(rawUrl)
        val host = URI(safe).host
            ?.trim()
            ?.removePrefix("[")
            ?.removeSuffix("]")
            ?.substringBefore('%')
            ?.lowercase()
            .orEmpty()
        val allowed = host == "warthunder.com" ||
            host.endsWith(".warthunder.com") ||
            host == "gaijin.net" ||
            host.endsWith(".gaijin.net")
        if (!allowed) {
            throw IllegalArgumentException("安全拦截：WT Live 下载入口仅允许官方域名（warthunder.com / gaijin.net）")
        }
        return safe
    }

    private fun isDisallowedLiteralIp(host: String): Boolean {
        val ipv4Parts = host.split('.')
        if (ipv4Parts.size == 4 && ipv4Parts.all { part ->
                part.isNotEmpty() && part.all { it.isDigit() } && part.toIntOrNull() in 0..255
            }
        ) {
            val a = ipv4Parts[0].toInt()
            val b = ipv4Parts[1].toInt()
            if (a == 127 || a == 0 || a == 10) return true
            if (a == 169 && b == 254) return true
            if (a == 192 && b == 168) return true
            if (a == 172 && b in 16..31) return true
            // Intentionally allow 198.18.0.0/15 (Clash/TUN Fake-IP range)
            return false
        }
        if (host.contains(':')) {
            if (host == "::1" || host == "::") return true
            if (host.startsWith("fc") || host.startsWith("fd")) return true
            if (host.startsWith("fe8") || host.startsWith("fe9") || host.startsWith("fea") || host.startsWith("feb")) {
                return true
            }
        }
        return false
    }

    private fun ensureHostNotLocalAddress(safeUrl: String) {
        val rawHost = runCatching { URI(safeUrl).host }.getOrNull() ?: return
        val host = rawHost.trim().removePrefix("[").removeSuffix("]").substringBefore('%')
        val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull() ?: return
        if (addresses.any {
                it.isLoopbackAddress || it.isAnyLocalAddress || it.isLinkLocalAddress || it.isSiteLocalAddress
            }
        ) {
            error("安全拦截：禁止向本机或内网地址发起下载请求")
        }
    }

    fun parseFeedResponse(rawJson: String, page: Int): WtLiveFeedPage {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val status = root["status"].asStringOrNull()
        if (status != null && !status.equals("ok", ignoreCase = true)) {
            val msg = root["message"].asStringOrNull()
                ?: root["error"].asStringOrNull()
                ?: "接口返回状态异常: $status"
            error(msg)
        }
        val dataObj = root["data"] as? JsonObject
        val listArray = dataObj?.get("list") as? JsonArray ?: JsonArray(emptyList())
        val items = mutableListOf<WtLiveSoundItem>()
        for (el in listArray) {
            val obj = el as? JsonObject ?: continue
            val id = obj["id"].asLongOrNull() ?: continue
            val authorObj = obj["author"] as? JsonObject
            val authorName = authorObj?.get("nickname").asStringOrNull()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: "WT Live 作者"
            val fileObj = obj["file"] as? JsonObject
            val downloadUrl = fileObj?.get("link").asStringOrNull()
                ?.trim()
                ?.let { raw -> runCatching { validateWtLiveEntryUrl(raw) }.getOrNull() }
                ?: continue
            val fileName = fileObj?.get("name").asStringOrNull()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: "sound_mod_$id.zip"
            val fileSizeBytes = fileObj?.get("size").asLongOrNull() ?: 0L
            val downloads = obj["downloads"].asIntOrNull() ?: 0
            val likes = obj["likes"].asIntOrNull() ?: 0
            val views = obj["views"].asIntOrNull() ?: 0
            val createdEpochSec = obj["created"].asLongOrNull() ?: 0L
            val rawDesc = obj["description"].asStringOrNull().orEmpty()
            val summary = cleanHtmlSummary(rawDesc)
            val fullDescription = cleanHtmlDescription(rawDesc)
            val imageUrls = extractImageUrls(obj["images"])
            val thumbnailUrl = extractThumbnailUrl(obj["images"]) ?: imageUrls.firstOrNull()
            val tags = extractHashtags(fullDescription)
            val categories = detectCategories(fileName, fullDescription.ifEmpty { summary })
            items.add(
                WtLiveSoundItem(
                    id = id,
                    postUrl = "https://live.warthunder.com/post/$id/",
                    authorName = authorName,
                    fileName = fileName,
                    downloadUrl = downloadUrl,
                    fileSizeBytes = fileSizeBytes.coerceAtLeast(0L),
                    downloads = downloads.coerceAtLeast(0),
                    likes = likes.coerceAtLeast(0),
                    createdEpochSec = createdEpochSec.coerceAtLeast(0L),
                    summary = summary,
                    thumbnailUrl = thumbnailUrl,
                    categories = categories,
                    views = views.coerceAtLeast(0),
                    fullDescription = fullDescription,
                    imageUrls = imageUrls,
                    tags = tags
                )
            )
        }
        val hasMore = listArray.size >= DEFAULT_PAGE_SIZE
        return WtLiveFeedPage(
            items = items,
            page = page.coerceAtLeast(0),
            hasMore = hasMore
        )
    }

    suspend fun fetchSoundFeed(
        page: Int,
        sort: WtLiveSort,
        rawQuery: String = "",
        onRawJson: ((String) -> Unit)? = null
    ): Result<WtLiveFeedPage> = withContext(Dispatchers.IO) {
        try {
            val formBody = buildFormBody(page, sort, rawQuery)
            val request = Request.Builder()
                .url(GET_REGULAR_URL)
                .post(formBody.toRequestBody(FORM_MEDIA_TYPE))
                .header("User-Agent", MOBILE_USER_AGENT)
                .header("Referer", FEED_SOUNDS_URL)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Accept", "application/json, text/javascript, */*; q=0.01")
                .build()

            val client = feedHttpClient()
            var lastError: Throwable? = null
            for (attempt in 0..1) {
                currentCoroutineContext().ensureActive()
                val call = client.newCall(request)
                val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                    if (cause != null) runCatching { call.cancel() }
                }
                try {
                    call.execute().use { response ->
                        val code = response.code
                        val text = response.body?.string().orEmpty()
                        if (!response.isSuccessful) {
                            if (attempt == 0 && code in RETRYABLE_HTTP_CODES) {
                                lastError = IllegalStateException("请求 WT Live 失败 (HTTP $code)")
                                delay(FEED_RETRY_DELAY_MS)
                                return@use
                            }
                            error("请求 WT Live 失败 (HTTP $code)")
                        }
                        val parsed = parseFeedResponse(text, page)
                        onRawJson?.invoke(text)
                        return@withContext Result.success(parsed)
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (io: IOException) {
                    currentCoroutineContext().ensureActive()
                    lastError = io
                    if (attempt == 0) {
                        delay(FEED_RETRY_DELAY_MS)
                    } else {
                        throw io
                    }
                } finally {
                    cancelHandle?.dispose()
                }
            }
            Result.failure(lastError ?: IOException("请求 WT Live 失败"))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            currentCoroutineContext().ensureActive()
            Result.failure(t)
        }
    }

    suspend fun downloadArchive(
        url: String,
        destFile: File,
        expectedSize: Long,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val parentDir = destFile.parentFile
        if (parentDir != null && !parentDir.exists()) {
            parentDir.mkdirs()
        }
        val partFile = File(destFile.parentFile, "${destFile.name}.part")
        try {
            val safeInitialUrl = validateWtLiveEntryUrl(url)
            if (expectedSize > MAX_ARCHIVE_DOWNLOAD_BYTES) {
                error("安全熔断：文件超过 ${PathSafetyGuard.formatByteLimit(MAX_ARCHIVE_DOWNLOAD_BYTES)} 下载上限，已中止")
            }
            val probe = probeDownloadTarget(safeInitialUrl, expectedSize)
            val resolvedUrl = probe.resolvedUrl
            val totalBytes = probe.totalBytes
            if (totalBytes > MAX_ARCHIVE_DOWNLOAD_BYTES) {
                error("安全熔断：文件超过 ${PathSafetyGuard.formatByteLimit(MAX_ARCHIVE_DOWNLOAD_BYTES)} 下载上限，已中止")
            }

            if (totalBytes > 0L) {
                val reserveBytes = 64L * 1024L * 1024L
                val requiredBytes = totalBytes + reserveBytes
                val checkDir = destFile.parentFile ?: destFile
                val usableBytes = checkDir.usableSpace
                if (usableBytes > 0L && usableBytes < requiredBytes) {
                    val availMb = usableBytes / (1024L * 1024L)
                    val needMb = (requiredBytes + 1024L * 1024L - 1L) / (1024L * 1024L)
                    error("手机剩余存储空间不足（当前可用约 $availMb MB，建议至少预留 $needMb MB），请清理空间后重试")
                }
            }

            var completedMultiThread = false
            if (probe.supportsRange && totalBytes >= MULTI_THREAD_THRESHOLD_BYTES) {
                try {
                    downloadMultiThread(
                        resolvedUrl = resolvedUrl,
                        partFile = partFile,
                        totalBytes = totalBytes,
                        onProgress = onProgress
                    )
                    completedMultiThread = true
                } catch (_: RangeUnsupportedException) {
                    runCatching { if (partFile.exists()) partFile.delete() }
                }
            }

            if (!completedMultiThread) {
                downloadSingleThread(
                    resolvedUrl = resolvedUrl,
                    partFile = partFile,
                    expectedSize = totalBytes.takeIf { it > 0L } ?: expectedSize,
                    onProgress = onProgress
                )
            }

            if (partFile.length() <= 0L) {
                error("下载到的文件为空")
            }
            if (destFile.exists()) destFile.delete()
            val renamed = partFile.renameTo(destFile)
            if (!renamed) {
                partFile.copyTo(destFile, overwrite = true)
                partFile.delete()
            }
            Result.success(destFile)
        } catch (ce: CancellationException) {
            runCatching { if (partFile.exists()) partFile.delete() }
            throw ce
        } catch (t: Throwable) {
            runCatching { if (partFile.exists()) partFile.delete() }
            currentCoroutineContext().ensureActive()
            Result.failure(t)
        }
    }

    private data class DownloadProbe(
        val resolvedUrl: String,
        val supportsRange: Boolean,
        val totalBytes: Long
    )

    private suspend fun probeDownloadTarget(url: String, expectedSize: Long): DownloadProbe {
        var currentUrl = url
        var redirects = 0
        val client = downloadHttpClient(followRedirects = false)
        while (true) {
            if (!currentCoroutineContext().isActive) {
                throw CancellationException("已取消下载")
            }
            currentUrl = validateSafeHttpsUrl(currentUrl)
            ensureHostNotLocalAddress(currentUrl)
            val request = Request.Builder()
                .url(currentUrl)
                .get()
                .header("User-Agent", MOBILE_USER_AGENT)
                .header("Referer", FEED_SOUNDS_URL)
                .header("Accept", "*/*")
                .header("Range", "bytes=0-0")
                .build()
            val call = client.newCall(request)
            val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                if (cause != null) runCatching { call.cancel() }
            }
            try {
                call.execute().use { response ->
                    val code = response.code
                    if (code in listOf(301, 302, 303, 307, 308)) {
                        val location = response.header("Location")
                        if (location.isNullOrBlank()) {
                            error("下载重定向缺少目标地址 (HTTP $code)")
                        }
                        if (++redirects > MAX_REDIRECTS) {
                            error("下载重定向次数过多")
                        }
                        val nextUrl = URL(URL(currentUrl), location).toString()
                        currentUrl = validateSafeHttpsUrl(nextUrl)
                        return@use
                    }
                    val contentRangeTotal = parseContentRangeTotal(response.header("Content-Range"))
                    val contentLength = response.body?.contentLength() ?: -1L
                    val totalBytes = when {
                        contentRangeTotal != null && contentRangeTotal > 0L -> contentRangeTotal
                        contentLength > 0L -> contentLength
                        expectedSize > 0L -> expectedSize
                        else -> -1L
                    }
                    return DownloadProbe(
                        resolvedUrl = currentUrl,
                        supportsRange = code == 206 && totalBytes > 0L,
                        totalBytes = totalBytes
                    )
                }
            } finally {
                cancelHandle?.dispose()
            }
        }
    }

    private suspend fun downloadMultiThread(
        resolvedUrl: String,
        partFile: File,
        totalBytes: Long,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ) {
        if (totalBytes !in 1L..MAX_ARCHIVE_DOWNLOAD_BYTES) {
            error("安全熔断：文件超过 ${PathSafetyGuard.formatByteLimit(MAX_ARCHIVE_DOWNLOAD_BYTES)} 下载上限，已中止")
        }
        val safeUrl = validateSafeHttpsUrl(resolvedUrl)
        ensureHostNotLocalAddress(safeUrl)
        if (partFile.exists()) partFile.delete()
        RandomAccessFile(partFile, "rw").use { raf ->
            raf.setLength(totalBytes)
        }
        val ranges = splitDownloadRanges(totalBytes, MULTI_THREAD_COUNT)
        val downloaded = AtomicLong(0L)
        val progressLock = Any()
        var lastEmitBytes = 0L
        var lastEmitTime = 0L
        var highWaterBytes = 0L

        val client = downloadHttpClient(followRedirects = false)
        coroutineScope {
            val jobs = ranges.map { range ->
                async(Dispatchers.IO) {
                    var cursor = range.first
                    var retries = 0
                    while (cursor <= range.last) {
                        if (!currentCoroutineContext().isActive) {
                            throw CancellationException("已取消下载")
                        }
                        val request = Request.Builder()
                            .url(safeUrl)
                            .get()
                            .header("User-Agent", MOBILE_USER_AGENT)
                            .header("Referer", FEED_SOUNDS_URL)
                            .header("Accept", "*/*")
                            .header("Range", "bytes=$cursor-${range.last}")
                            .build()
                        val call = client.newCall(request)
                        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                            if (cause != null) runCatching { call.cancel() }
                        }
                        try {
                            call.execute().use { response ->
                                val code = response.code
                                if (code != 206) {
                                    throw RangeUnsupportedException("服务端未返回 206 分片响应 (HTTP $code)")
                                }
                                val body = response.body ?: throw IOException("分片响应体为空")
                                val buffer = ByteArray(32 * 1024)
                                body.byteStream().use { input ->
                                    RandomAccessFile(partFile, "rw").use { raf ->
                                        raf.seek(cursor)
                                        while (cursor <= range.last) {
                                            if (!currentCoroutineContext().isActive) {
                                                throw CancellationException("已取消下载")
                                            }
                                            val remaining = (range.last - cursor + 1L)
                                                .coerceAtMost(buffer.size.toLong())
                                                .toInt()
                                            val read = input.read(buffer, 0, remaining)
                                            if (read <= 0) break
                                            raf.write(buffer, 0, read)
                                            cursor += read
                                            val totalDone = downloaded.addAndGet(read.toLong())
                                            val activeNow = currentCoroutineContext().isActive
                                            if (activeNow) {
                                                val now = System.currentTimeMillis()
                                                synchronized(progressLock) {
                                                    if (totalDone > highWaterBytes) {
                                                        highWaterBytes = totalDone
                                                    }
                                                    if (highWaterBytes - lastEmitBytes >= PROGRESS_BYTE_INTERVAL ||
                                                        now - lastEmitTime >= PROGRESS_TIME_INTERVAL_MS
                                                    ) {
                                                        lastEmitBytes = highWaterBytes
                                                        lastEmitTime = now
                                                        onProgress(highWaterBytes, totalBytes)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (cursor <= range.last) {
                                    throw IOException("分片连接提前结束")
                                }
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (re: RangeUnsupportedException) {
                            throw re
                        } catch (io: IOException) {
                            if (!currentCoroutineContext().isActive) {
                                throw CancellationException("已取消下载")
                            }
                            if (++retries > MAX_CHUNK_RETRIES) {
                                throw io
                            }
                            delay(CHUNK_RETRY_DELAY_MS)
                        } finally {
                            cancelHandle?.dispose()
                        }
                    }
                }
            }
            jobs.awaitAll()
        }

        if (downloaded.get() != totalBytes || partFile.length() != totalBytes) {
            error("分片下载字节校验不一致")
        }
        if (currentCoroutineContext().isActive) {
            synchronized(progressLock) {
                if (totalBytes >= highWaterBytes) {
                    highWaterBytes = totalBytes
                    lastEmitBytes = totalBytes
                    onProgress(totalBytes, totalBytes)
                }
            }
        }
    }

    private suspend fun downloadSingleThread(
        resolvedUrl: String,
        partFile: File,
        expectedSize: Long,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ) {
        var currentUrl = resolvedUrl
        var redirects = 0
        val client = downloadHttpClient(followRedirects = false)
        while (true) {
            if (!currentCoroutineContext().isActive) {
                throw CancellationException("已取消下载")
            }
            currentUrl = validateSafeHttpsUrl(currentUrl)
            ensureHostNotLocalAddress(currentUrl)
            val request = Request.Builder()
                .url(currentUrl)
                .get()
                .header("User-Agent", MOBILE_USER_AGENT)
                .header("Referer", FEED_SOUNDS_URL)
                .header("Accept", "*/*")
                .build()
            val call = client.newCall(request)
            val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                if (cause != null) runCatching { call.cancel() }
            }
            try {
                val shouldRetryRedirect = call.execute().use { response ->
                    val code = response.code
                    if (code in listOf(301, 302, 303, 307, 308)) {
                        val location = response.header("Location")
                        if (location.isNullOrBlank()) {
                            error("下载重定向缺少目标地址 (HTTP $code)")
                        }
                        if (++redirects > MAX_REDIRECTS) {
                            error("下载重定向次数过多")
                        }
                        val nextUrl = URL(URL(currentUrl), location).toString()
                        currentUrl = validateSafeHttpsUrl(nextUrl)
                        return@use true
                    }
                    if (!response.isSuccessful) {
                        error("下载失败 (HTTP $code)")
                    }
                    val body = response.body ?: error("下载到的文件为空")
                    val contentLength = body.contentLength()
                    if (contentLength > MAX_ARCHIVE_DOWNLOAD_BYTES) {
                        error("安全熔断：文件超过 ${PathSafetyGuard.formatByteLimit(MAX_ARCHIVE_DOWNLOAD_BYTES)} 下载上限，已中止")
                    }
                    val totalBytes = when {
                        contentLength > 0L -> contentLength
                        expectedSize > 0L -> expectedSize
                        else -> -1L
                    }
                    if (partFile.exists()) partFile.delete()
                    var downloaded = 0L
                    var lastEmitBytes = 0L
                    var lastEmitTime = 0L
                    val buffer = ByteArray(32 * 1024)
                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            while (true) {
                                if (!currentCoroutineContext().isActive) {
                                    throw CancellationException("已取消下载")
                                }
                                val read = input.read(buffer)
                                if (read <= 0) break
                                downloaded += read
                                if (downloaded > MAX_ARCHIVE_DOWNLOAD_BYTES) {
                                    error("安全熔断：下载数据超过 ${PathSafetyGuard.formatByteLimit(MAX_ARCHIVE_DOWNLOAD_BYTES)} 上限，已中止")
                                }
                                output.write(buffer, 0, read)
                                val now = System.currentTimeMillis()
                                if (downloaded - lastEmitBytes >= PROGRESS_BYTE_INTERVAL ||
                                    now - lastEmitTime >= PROGRESS_TIME_INTERVAL_MS
                                ) {
                                    lastEmitBytes = downloaded
                                    lastEmitTime = now
                                    if (currentCoroutineContext().isActive) {
                                        onProgress(downloaded, totalBytes)
                                    }
                                }
                            }
                            output.flush()
                        }
                    }
                    if (downloaded <= 0L || partFile.length() <= 0L) {
                        error("下载到的文件为空")
                    }
                    if (currentCoroutineContext().isActive) {
                        onProgress(downloaded, totalBytes.takeIf { it > 0L } ?: downloaded)
                    }
                    false
                }
                if (!shouldRetryRedirect) return
            } finally {
                cancelHandle?.dispose()
            }
        }
    }

    private fun extractThumbnailUrl(imagesEl: JsonElement?): String? {
        val arr = imagesEl as? JsonArray ?: return null
        for (el in arr) {
            val obj = el as? JsonObject ?: continue
            val candidate = obj["preview"].asStringOrNull()
                ?: obj["thumbnail"].asStringOrNull()
                ?: obj["src"].asStringOrNull()
                ?: continue
            val trimmed = candidate.trim()
            if (trimmed.startsWith("https://", ignoreCase = true)) {
                return trimmed
            }
        }
        return null
    }

    private fun extractImageUrls(imagesEl: JsonElement?): List<String> {
        val arr = imagesEl as? JsonArray ?: return emptyList()
        val urls = linkedSetOf<String>()
        for (el in arr) {
            val obj = el as? JsonObject ?: continue
            val candidate = obj["src"].asStringOrNull()
                ?: obj["preview"].asStringOrNull()
                ?: obj["thumbnail"].asStringOrNull()
                ?: continue
            val trimmed = candidate.trim()
            if (trimmed.startsWith("https://", ignoreCase = true)) {
                urls.add(trimmed)
            }
        }
        return urls.toList()
    }

    private fun JsonElement?.asStringOrNull(): String? {
        val prim = this as? JsonPrimitive ?: return null
        if (!prim.isString && prim.content == "null") return null
        return prim.content
    }

    private fun JsonElement?.asLongOrNull(): Long? {
        val prim = this as? JsonPrimitive ?: return null
        return prim.longOrNull ?: prim.content.toLongOrNull()
    }

    private fun JsonElement?.asIntOrNull(): Int? {
        val prim = this as? JsonPrimitive ?: return null
        return prim.intOrNull ?: prim.content.toIntOrNull()
    }
}

object WtLiveFeedDiskCache {
    private const val CACHE_DIR_NAME = "wtlive_feed_cache"

    private fun cacheFile(cacheDir: File, sort: WtLiveSort): File {
        val dir = File(cacheDir, CACHE_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "feed_${sort.apiValue}.json")
    }

    fun readCachedFeed(cacheDir: File, sort: WtLiveSort): WtLiveFeedPage? {
        return runCatching {
            val file = File(File(cacheDir, CACHE_DIR_NAME), "feed_${sort.apiValue}.json")
            if (!file.exists() || file.length() <= 0L) return null
            WtLiveClient.parseFeedResponse(file.readText(StandardCharsets.UTF_8), page = 0)
        }.getOrNull()
    }

    fun writeCachedFeed(cacheDir: File, sort: WtLiveSort, rawJson: String) {
        if (rawJson.isBlank()) return
        runCatching {
            val target = cacheFile(cacheDir, sort)
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(rawJson, StandardCharsets.UTF_8)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }
}

object WtLiveImageLoader {
    private const val MAX_CACHE_BYTES = 10 * 1024 * 1024
    private const val MAX_DISK_CACHE_BYTES = 30L * 1024L * 1024L
    private const val TRIM_TARGET_DISK_CACHE_BYTES = 24L * 1024L * 1024L
    private const val DISK_CACHE_DIR_NAME = "wtlive_img_cache"
    private const val MAX_DOWNLOAD_BYTES = 4 * 1024 * 1024
    private const val TARGET_MAX_WIDTH = 720

    private val loaderScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val concurrencySemaphore = Semaphore(4)
    private val inFlight = java.util.concurrent.ConcurrentHashMap<String, Deferred<ImageBitmap?>>()
    private val diskTrimLock = Any()
    @Volatile
    private var diskCacheDir: File? = null

    private val cache = object : LruCache<String, ImageBitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return (value.width.toLong() * value.height.toLong() * 4L)
                .coerceIn(1L, Int.MAX_VALUE.toLong())
                .toInt()
        }
    }

    fun initDiskCache(cacheDir: File) {
        val dir = File(cacheDir, DISK_CACHE_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        diskCacheDir = dir
    }

    private fun diskCacheKey(url: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(url.toByteArray(StandardCharsets.UTF_8))
        val hex = StringBuilder(32)
        for (i in 0 until 16) {
            val b = digest[i].toInt() and 0xFF
            hex.append(Character.forDigit(b ushr 4, 16))
            hex.append(Character.forDigit(b and 0x0F, 16))
        }
        return hex.toString()
    }

    private fun readFromDisk(url: String): ByteArray? {
        val dir = diskCacheDir ?: return null
        val file = File(dir, diskCacheKey(url))
        if (!file.exists() || file.length() <= 0L) return null
        return runCatching {
            file.setLastModified(System.currentTimeMillis())
            file.readBytes()
        }.getOrNull()
    }

    private fun writeToDisk(url: String, bytes: ByteArray) {
        val dir = diskCacheDir ?: return
        if (bytes.isEmpty() || bytes.size > MAX_DOWNLOAD_BYTES) return
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            val target = File(dir, diskCacheKey(url))
            val tmp = File(dir, "${target.name}.tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            trimDiskCacheIfNeeded(dir)
        }
    }

    private fun trimDiskCacheIfNeeded(dir: File) {
        synchronized(diskTrimLock) {
            val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") } ?: return
            var totalBytes = files.sumOf { it.length() }
            if (totalBytes <= MAX_DISK_CACHE_BYTES) return
            for (file in files.sortedBy { it.lastModified() }) {
                if (totalBytes <= TRIM_TARGET_DISK_CACHE_BYTES) break
                val size = file.length()
                if (file.delete()) {
                    totalBytes -= size
                }
            }
        }
    }

    fun getCached(url: String): ImageBitmap? = cache.get(url)

    suspend fun load(url: String): ImageBitmap? {
        if (!url.startsWith("https://", ignoreCase = true)) return null
        cache.get(url)?.let { return it }
        val deferred = inFlight.computeIfAbsent(url) {
            loaderScope.async {
                try {
                    concurrencySemaphore.withPermit {
                        cache.get(url)?.let { return@withPermit it }
                        readFromDisk(url)?.let { diskBytes ->
                            decodeBitmap(diskBytes)?.let { bmp ->
                                cache.put(url, bmp)
                                return@withPermit bmp
                            }
                        }
                        fetchAndDecode(url)?.also { cache.put(url, it) }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    null
                } finally {
                    inFlight.remove(url)
                }
            }
        }
        return deferred.await()
    }

    private suspend fun fetchAndDecode(url: String): ImageBitmap? {
        currentCoroutineContext().ensureActive()
        val request = Request.Builder()
            .url(url)
            .get()
            .header("Referer", WtLiveClient.FEED_SOUNDS_URL)
            .build()
        val call = WtLiveClient.imageHttpClient().newCall(request)
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) runCatching { call.cancel() }
        }
        val bytes = try {
            call.execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body ?: return null
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                body.byteStream().use { input ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_DOWNLOAD_BYTES) return null
                        out.write(buf, 0, n)
                    }
                }
                out.toByteArray()
            }
        } finally {
            cancelHandle?.dispose()
        }
        writeToDisk(url, bytes)
        currentCoroutineContext().ensureActive()
        return decodeBitmap(bytes)
    }

    private fun decodeBitmap(bytes: ByteArray): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (maxDim / sampleSize > TARGET_MAX_WIDTH * 2) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
        return bmp.asImageBitmap()
    }
}
