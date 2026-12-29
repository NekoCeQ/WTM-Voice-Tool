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
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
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
    private const val GET_REGULAR_URL = "https://live.warthunder.com/api/feed/get_regular/"
    private const val DEFAULT_PAGE_SIZE = 25
    private const val MAX_REDIRECTS = 5
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 20_000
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
                ?.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }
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
            val thumbnailUrl = imageUrls.firstOrNull()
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
        rawQuery: String = ""
    ): Result<WtLiveFeedPage> = withContext(Dispatchers.IO) {
        try {
            val bodyBytes = buildFormBody(page, sort, rawQuery).toByteArray(StandardCharsets.UTF_8)
            val conn = (URL(GET_REGULAR_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", MOBILE_USER_AGENT)
                setRequestProperty("Referer", FEED_SOUNDS_URL)
                setRequestProperty("X-Requested-With", "XMLHttpRequest")
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                setRequestProperty("Accept", "application/json, text/javascript, */*; q=0.01")
                setFixedLengthStreamingMode(bodyBytes.size)
            }
            val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                if (cause != null) runCatching { conn.disconnect() }
            }
            try {
                conn.outputStream.use { it.write(bodyBytes) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    error("请求 WT Live 失败 (HTTP $code)")
                }
                Result.success(parseFeedResponse(text, page))
            } finally {
                cancelHandle?.dispose()
                conn.disconnect()
            }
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
            val probe = probeDownloadTarget(url, expectedSize)
            val resolvedUrl = probe.resolvedUrl
            val totalBytes = probe.totalBytes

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
        while (true) {
            if (!currentCoroutineContext().isActive) {
                throw CancellationException("已取消下载")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", MOBILE_USER_AGENT)
                setRequestProperty("Referer", FEED_SOUNDS_URL)
                setRequestProperty("Accept", "*/*")
                setRequestProperty("Range", "bytes=0-0")
            }
            val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                if (cause != null) runCatching { conn.disconnect() }
            }
            try {
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val location = conn.getHeaderField("Location")
                    if (location.isNullOrBlank()) {
                        error("下载重定向缺少目标地址 (HTTP $code)")
                    }
                    if (++redirects > MAX_REDIRECTS) {
                        error("下载重定向次数过多")
                    }
                    currentUrl = URL(URL(currentUrl), location).toString()
                    continue
                }
                val contentRangeTotal = parseContentRangeTotal(conn.getHeaderField("Content-Range"))
                val totalBytes = when {
                    contentRangeTotal != null && contentRangeTotal > 0L -> contentRangeTotal
                    conn.contentLengthLong > 0L -> conn.contentLengthLong
                    expectedSize > 0L -> expectedSize
                    else -> -1L
                }
                return DownloadProbe(
                    resolvedUrl = currentUrl,
                    supportsRange = code == 206 && totalBytes > 0L,
                    totalBytes = totalBytes
                )
            } finally {
                cancelHandle?.dispose()
                conn.disconnect()
            }
        }
    }

    private suspend fun downloadMultiThread(
        resolvedUrl: String,
        partFile: File,
        totalBytes: Long,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ) {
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

        coroutineScope {
            val jobs = ranges.map { range ->
                async(Dispatchers.IO) {
                    var cursor = range.first
                    var retries = 0
                    while (cursor <= range.last) {
                        if (!currentCoroutineContext().isActive) {
                            throw CancellationException("已取消下载")
                        }
                        val conn = (URL(resolvedUrl).openConnection() as HttpURLConnection).apply {
                            requestMethod = "GET"
                            connectTimeout = CONNECT_TIMEOUT_MS
                            readTimeout = READ_TIMEOUT_MS
                            instanceFollowRedirects = false
                            setRequestProperty("User-Agent", MOBILE_USER_AGENT)
                            setRequestProperty("Referer", FEED_SOUNDS_URL)
                            setRequestProperty("Accept", "*/*")
                            setRequestProperty("Range", "bytes=$cursor-${range.last}")
                        }
                        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                            if (cause != null) runCatching { conn.disconnect() }
                        }
                        try {
                            val code = conn.responseCode
                            if (code != 206) {
                                throw RangeUnsupportedException("服务端未返回 206 分片响应 (HTTP $code)")
                            }
                            val buffer = ByteArray(32 * 1024)
                            conn.inputStream.use { input ->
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
                            conn.disconnect()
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
        val conn = (URL(resolvedUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", MOBILE_USER_AGENT)
            setRequestProperty("Referer", FEED_SOUNDS_URL)
            setRequestProperty("Accept", "*/*")
        }
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) runCatching { conn.disconnect() }
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("下载失败 (HTTP $code)")
            }
            val contentLength = conn.contentLengthLong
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
            conn.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    while (true) {
                        if (!currentCoroutineContext().isActive) {
                            throw CancellationException("已取消下载")
                        }
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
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
        } finally {
            cancelHandle?.dispose()
            conn.disconnect()
        }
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

object WtLiveImageLoader {
    private const val MAX_CACHE_BYTES = 10 * 1024 * 1024
    private const val MAX_DOWNLOAD_BYTES = 4 * 1024 * 1024
    private const val TARGET_MAX_WIDTH = 720
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 12_000

    private val loaderScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val concurrencySemaphore = Semaphore(4)
    private val inFlight = java.util.concurrent.ConcurrentHashMap<String, Deferred<ImageBitmap?>>()

    private val cache = object : LruCache<String, ImageBitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return (value.width.toLong() * value.height.toLong() * 4L)
                .coerceIn(1L, Int.MAX_VALUE.toLong())
                .toInt()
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
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Referer", WtLiveClient.FEED_SOUNDS_URL)
        }
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) runCatching { conn.disconnect() }
        }
        val bytes = try {
            if (conn.responseCode !in 200..299) return null
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            conn.inputStream.use { input ->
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
        } finally {
            cancelHandle?.dispose()
            conn.disconnect()
        }
        currentCoroutineContext().ensureActive()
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
