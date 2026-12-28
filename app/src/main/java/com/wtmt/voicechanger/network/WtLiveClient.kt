package com.wtmt.voicechanger.network

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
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
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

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
    val categories: Set<WtLiveCategory>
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
    private const val PROGRESS_TIME_INTERVAL_MS = 100L
    private const val MOBILE_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val htmlTagRegex = Regex("<[^>]+>")
    private val whitespaceRegex = Regex("\\s+")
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
        val decoded = raw
            .replace(Regex("(?i)<br\\s*/?>"), " ")
            .replace(Regex("(?i)</p>"), " ")
            .replace(htmlTagRegex, " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace(whitespaceRegex, " ")
            .trim()
        if (decoded.length <= maxLength) return decoded
        return decoded.take(maxLength).trimEnd() + "..."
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
            val createdEpochSec = obj["created"].asLongOrNull() ?: 0L
            val rawDesc = obj["description"].asStringOrNull().orEmpty()
            val summary = cleanHtmlSummary(rawDesc)
            val thumbnailUrl = extractThumbnailUrl(obj["images"])
            val categories = detectCategories(fileName, summary)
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
                    categories = categories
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
        runCatching {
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
            try {
                conn.outputStream.use { it.write(bodyBytes) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    error("请求 WT Live 失败 (HTTP $code)")
                }
                parseFeedResponse(text, page)
            } finally {
                conn.disconnect()
            }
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
            var currentUrl = url
            var conn: HttpURLConnection? = null
            var redirects = 0
            while (true) {
                if (!currentCoroutineContext().isActive) {
                    throw CancellationException("已取消下载")
                }
                val c = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", MOBILE_USER_AGENT)
                    setRequestProperty("Referer", FEED_SOUNDS_URL)
                    setRequestProperty("Accept", "*/*")
                }
                val code = c.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val location = c.getHeaderField("Location")
                    c.disconnect()
                    if (location.isNullOrBlank()) {
                        error("下载重定向缺少目标地址 (HTTP $code)")
                    }
                    if (++redirects > MAX_REDIRECTS) {
                        error("下载重定向次数过多")
                    }
                    currentUrl = URL(URL(currentUrl), location).toString()
                    continue
                }
                conn = c
                break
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
                                onProgress(downloaded, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }
                if (downloaded <= 0L || partFile.length() <= 0L) {
                    error("下载到的文件为空")
                }
                onProgress(downloaded, totalBytes.takeIf { it > 0L } ?: downloaded)
                if (destFile.exists()) destFile.delete()
                val renamed = partFile.renameTo(destFile)
                if (!renamed) {
                    partFile.copyTo(destFile, overwrite = true)
                    partFile.delete()
                }
                Result.success(destFile)
            } finally {
                conn.disconnect()
            }
        } catch (ce: CancellationException) {
            runCatching { if (partFile.exists()) partFile.delete() }
            throw ce
        } catch (t: Throwable) {
            runCatching { if (partFile.exists()) partFile.delete() }
            Result.failure(t)
        }
    }

    private fun extractThumbnailUrl(imagesEl: JsonElement?): String? {
        val arr = imagesEl as? JsonArray ?: return null
        val first = arr.firstOrNull() as? JsonObject ?: return null
        val candidate = first["thumbnail"].asStringOrNull()
            ?: first["preview"].asStringOrNull()
            ?: first["src"].asStringOrNull()
            ?: return null
        val trimmed = candidate.trim()
        return trimmed.takeIf { it.startsWith("https://", ignoreCase = true) }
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

    private val cache = object : LruCache<String, ImageBitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return (value.width.toLong() * value.height.toLong() * 4L)
                .coerceIn(1L, Int.MAX_VALUE.toLong())
                .toInt()
        }
    }

    fun getCached(url: String): ImageBitmap? = cache.get(url)

    suspend fun load(url: String): ImageBitmap? = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://", ignoreCase = true)) return@withContext null
        cache.get(url)?.let { return@withContext it }
        runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Referer", WtLiveClient.FEED_SOUNDS_URL)
            }
            val bytes = try {
                if (conn.responseCode !in 200..299) return@withContext null
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                conn.inputStream.use { input ->
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_DOWNLOAD_BYTES) return@withContext null
                        out.write(buf, 0, n)
                    }
                }
                out.toByteArray()
            } finally {
                conn.disconnect()
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > TARGET_MAX_WIDTH * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                ?: return@withContext null
            val imageBitmap = bmp.asImageBitmap()
            cache.put(url, imageBitmap)
            imageBitmap
        }.getOrNull()
    }
}
