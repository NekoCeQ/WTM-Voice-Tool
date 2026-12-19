package com.wtmt.voicechanger.studio.ai

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

data class AiSlotPromptItem(
    val index: Int,
    val name: String,
    val durationSec: Double,
    val triggerHint: String = ""
)

data class AiGeneratedLine(
    val index: Int,
    val trigger: String,
    val text: String
)

/**
 * Pure JDK HttpURLConnection + kotlinx.serialization client for OpenAI-compatible
 * LLM script generation and ASR slot transcription (zero third-party HTTP dependencies).
 */
object AiVoiceClient {

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 60_000
    const val DEFAULT_BATCH_SIZE = 35

    private val SFX_EXACT_NAMES = setOf(
        "mobile_base.assets.bank",
        "mobile_tanks.assets.bank",
        "mobile.assets.bank"
    )

    private val SFX_TOKENS = listOf(
        "cannon",
        "explosion",
        "aircraft_guns",
        "weapons",
        "sfx"
    )

    private val VARIANT_SUFFIX_REGEX = Regex(
        pattern = "(?:[_\\-](?:v\\d+|var\\d+|alt\\d+|\\d{1,3}))+$",
        option = RegexOption.IGNORE_CASE
    )

    private val CODE_FENCE_REGEX = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
    private val BEARER_REGEX = Regex("Bearer\\s+[A-Za-z0-9\\-._~+/]+=*", RegexOption.IGNORE_CASE)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Serializable
    private data class ChatMessage(
        val role: String,
        val content: String
    )

    @Serializable
    private data class ChatCompletionRequest(
        val model: String,
        val messages: List<ChatMessage>,
        val temperature: Double = 0.7
    )

    @Serializable
    private data class PromptSlotPayload(
        val index: Int,
        val slotName: String,
        val durationSec: Double,
        @SerialName("maxChars")
        val maxChars: Int,
        val triggerHint: String = ""
    )

    /**
     * Returns true when the bank is known to be a sound-effect / preloaded bank
     * where AI crew voice script cloning should be blocked.
     */
    fun isSfxBankName(fileNameOrRelPath: String): Boolean {
        val base = fileNameOrRelPath.replace('\\', '/').substringAfterLast('/').lowercase()
        if (base in SFX_EXACT_NAMES) return true
        if (base.contains("crew_dialogs") || base.contains("crew_") || base.contains("voice")) {
            return false
        }
        return SFX_TOKENS.any { base.contains(it) }
    }

    fun maxSuggestedChars(durationSec: Double): Int {
        if (!durationSec.isFinite() || durationSec <= 0.0) return 8
        return maxOf(2, (durationSec * 4.5).toInt())
    }

    /**
     * Groups variant slots sharing the same event prefix (e.g. `_v1/_v2/_01`), then packs
     * groups into batches up to [maxBatchSize] items so the LLM writes non-repetitive variants together.
     */
    fun groupSlotsByPrefix(
        slots: List<AiSlotPromptItem>,
        maxBatchSize: Int = DEFAULT_BATCH_SIZE
    ): List<List<AiSlotPromptItem>> {
        if (slots.isEmpty()) return emptyList()
        val limit = maxBatchSize.coerceAtLeast(1)
        val grouped = linkedMapOf<String, MutableList<AiSlotPromptItem>>()
        for (slot in slots) {
            val baseKey = slot.name
                .trim()
                .lowercase()
                .replace(VARIANT_SUFFIX_REGEX, "")
                .ifBlank { slot.name.lowercase() }
            grouped.getOrPut(baseKey) { mutableListOf() }.add(slot)
        }

        val batches = mutableListOf<List<AiSlotPromptItem>>()
        var current = mutableListOf<AiSlotPromptItem>()
        for (group in grouped.values) {
            if (group.size > limit) {
                if (current.isNotEmpty()) {
                    batches.add(current)
                    current = mutableListOf()
                }
                group.chunked(limit).forEach { chunk ->
                    batches.add(chunk)
                }
            } else {
                if (current.isNotEmpty() && current.size + group.size > limit) {
                    batches.add(current)
                    current = mutableListOf()
                }
                current.addAll(group)
            }
        }
        if (current.isNotEmpty()) {
            batches.add(current)
        }
        return batches
    }

    /**
     * Parses an LLM response into slot entries, stripping optional Markdown code fences
     * and surrounding explanatory prose.
     */
    fun parseLlmLinesJson(rawContent: String): Result<List<AiGeneratedLine>> = runCatching {
        val stripped = CODE_FENCE_REGEX.find(rawContent)?.groupValues?.getOrNull(1)?.trim()
            ?: rawContent.trim()
        val arrStart = stripped.indexOf('[')
        val arrEnd = stripped.lastIndexOf(']')
        require(arrStart >= 0 && arrEnd > arrStart) {
            "AI 返回内容未包含合法 JSON 数组，请重试或更换模型"
        }
        val slice = stripped.substring(arrStart, arrEnd + 1)
        val element = json.parseToJsonElement(slice)
        val array = element as? JsonArray ?: error("AI 返回结果不是 JSON 数组")
        val results = mutableListOf<AiGeneratedLine>()
        for (item in array) {
            val obj = item as? JsonObject ?: continue
            val idx = readIntField(obj, "index") ?: continue
            val trigger = (obj["trigger"] ?: obj["triggerHint"])
                ?.let { (it as? JsonPrimitive)?.contentOrNull }
                ?.trim()
                .orEmpty()
            val text = (obj["text"] ?: obj["lineText"])
                ?.let { (it as? JsonPrimitive)?.contentOrNull }
                ?.trim()
                .orEmpty()
            if (trigger.isNotEmpty() || text.isNotEmpty()) {
                results.add(AiGeneratedLine(index = idx, trigger = trigger, text = text))
            }
        }
        require(results.isNotEmpty()) {
            "AI 返回的 JSON 数组为空或缺少 index/text 字段"
        }
        results
    }

    private fun readIntField(obj: JsonObject, key: String): Int? {
        val prim = obj[key] as? JsonPrimitive ?: return null
        return prim.intOrNull ?: prim.contentOrNull?.trim()?.toIntOrNull()
    }

    fun redactSecrets(message: String, secrets: List<String>): String {
        var sanitized = BEARER_REGEX.replace(message, "Bearer ***")
        secrets.forEach { secret ->
            val trimmed = secret.trim()
            if (trimmed.length >= 4) {
                sanitized = sanitized.replace(trimmed, "***")
            }
        }
        return sanitized
    }

    fun generateLinesBatch(
        config: AiVoiceConfig,
        personaPrompt: String,
        slots: List<AiSlotPromptItem>,
        onConnectionCreated: (HttpURLConnection) -> Unit = {}
    ): Result<List<AiGeneratedLine>> = runCatching {
        val key = config.apiKey.trim()
        require(key.isNotEmpty()) { "请先填写 API Key" }
        require(slots.isNotEmpty()) { "当前批次没有需要生成的槽位" }

        val urlStr = "${config.effectiveBaseUrl}/chat/completions"
        val slotPayload = slots.map {
            PromptSlotPayload(
                index = it.index,
                slotName = it.name,
                durationSec = (it.durationSec * 10.0).toInt() / 10.0,
                maxChars = maxSuggestedChars(it.durationSec),
                triggerHint = it.triggerHint.trim()
            )
        }
        val payloadJson = json.encodeToString(
            kotlinx.serialization.builtins.ListSerializer(PromptSlotPayload.serializer()),
            slotPayload
        )
        val systemPrompt = buildString {
            appendLine("你是 War Thunder Mobile 车组语音包剧本编辑。请根据角色人设与槽位信息，为每一条语音编写中文触发说明与自然、贴合战斗节奏的新台词。")
            appendLine("输出要求：")
            appendLine("1. 严格只输出一个 JSON 数组，不要输出任何解释或 Markdown 标题。")
            appendLine("2. 每项格式为 {\"index\": 槽位数字, \"trigger\": \"简短中文触发时机\", \"text\": \"中文新台词\"}。")
            appendLine("3. 新台词字数尽量不超过每项给出的 maxChars，避免战斗中语音过长叠音。")
            appendLine("4. 同前缀的多个变体（如 _v1/_v2/_01）请写出表达不同、不重复的台词。")
            appendLine("5. 不要使用任何表情符号或特殊控制字符。")
        }
        val userPrompt = buildString {
            val cleanPersona = personaPrompt.trim()
            if (cleanPersona.isNotEmpty()) {
                appendLine("角色人设与风格要求：")
                appendLine(cleanPersona)
                appendLine()
            } else {
                appendLine("角色人设与风格要求：冷静果断、口语自然的坦克车组指挥官。")
                appendLine()
            }
            appendLine("待编写槽位列表：")
            appendLine(payloadJson)
        }

        val reqBody = json.encodeToString(
            ChatCompletionRequest.serializer(),
            ChatCompletionRequest(
                model = config.effectiveLlmModel,
                messages = listOf(
                    ChatMessage("system", systemPrompt),
                    ChatMessage("user", userPrompt)
                ),
                temperature = 0.75
            )
        )

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Authorization", "Bearer $key")
            }
            onConnectionCreated(conn)
            conn.outputStream.use { os ->
                os.write(reqBody.toByteArray(Charsets.UTF_8))
                os.flush()
            }
            val code = conn.responseCode
            val rawResponse = readResponseBody(conn, code)
            if (code !in 200..299) {
                error("LLM 请求失败（HTTP $code）：${extractApiError(rawResponse, listOf(key))}")
            }
            val content = json.parseToJsonElement(rawResponse)
                .jsonObject["choices"]
                ?.jsonArray
                ?.firstOrNull()
                ?.jsonObject?.get("message")
                ?.jsonObject?.get("content")
                ?.jsonPrimitive
                ?.contentOrNull
                ?: error("AI 服务返回缺少 choices[0].message.content")
            parseLlmLinesJson(content).getOrThrow()
        } catch (t: Throwable) {
            val msg = redactSecrets(t.message ?: t.javaClass.simpleName, listOf(key, config.ttsApiKey))
            throw IllegalStateException(msg, t)
        } finally {
            conn?.disconnect()
        }
    }

    fun transcribeAudioFile(
        config: AiVoiceConfig,
        audioFile: File,
        onConnectionCreated: (HttpURLConnection) -> Unit = {}
    ): Result<String> = runCatching {
        val key = config.apiKey.trim()
        require(key.isNotEmpty()) { "请先填写 API Key" }
        require(audioFile.exists() && audioFile.length() > 0L) { "待识别音频文件不存在或为空" }

        val urlStr = "${config.effectiveBaseUrl}/audio/transcriptions"
        val boundary = "----WtmBoundary${UUID.randomUUID().toString().replace("-", "")}"
        val bodyBytes = buildMultipartTranscriptionBody(
            boundary = boundary,
            model = config.effectiveAsrModel,
            audioFile = audioFile
        )

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                setRequestProperty("Authorization", "Bearer $key")
            }
            onConnectionCreated(conn)
            conn.outputStream.use { os ->
                os.write(bodyBytes)
                os.flush()
            }
            val code = conn.responseCode
            val rawResponse = readResponseBody(conn, code)
            if (code !in 200..299) {
                error("语音识别失败（HTTP $code）：${extractApiError(rawResponse, listOf(key))}")
            }
            val text = runCatching {
                json.parseToJsonElement(rawResponse)
                    .jsonObject["text"]
                    ?.jsonPrimitive
                    ?.contentOrNull
            }.getOrNull() ?: rawResponse
            text.trim().ifBlank { error("未识别出有效文字内容") }
        } catch (t: Throwable) {
            val msg = redactSecrets(t.message ?: t.javaClass.simpleName, listOf(key, config.ttsApiKey))
            throw IllegalStateException(msg, t)
        } finally {
            conn?.disconnect()
        }
    }

    private fun buildMultipartTranscriptionBody(
        boundary: String,
        model: String,
        audioFile: File
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        DataOutputStream(baos).use { out ->
            val crlf = "\r\n"
            out.writeBytes("--$boundary$crlf")
            out.writeBytes("Content-Disposition: form-data; name=\"model\"$crlf$crlf")
            out.write(model.toByteArray(Charsets.UTF_8))
            out.writeBytes(crlf)

            val safeFileName = audioFile.name.replace("\"", "_")
            out.writeBytes("--$boundary$crlf")
            out.writeBytes("Content-Disposition: form-data; name=\"file\"; filename=\"$safeFileName\"$crlf")
            out.writeBytes("Content-Type: audio/wav$crlf$crlf")
            out.write(audioFile.readBytes())
            out.writeBytes(crlf)

            out.writeBytes("--$boundary--$crlf")
        }
        return baos.toByteArray()
    }

    private fun readResponseBody(conn: HttpURLConnection, code: Int): String {
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
    }

    private fun extractApiError(rawBody: String, secrets: List<String>): String {
        val parsed = runCatching {
            val obj = json.parseToJsonElement(rawBody).jsonObject
            val errObj = obj["error"]
            when (errObj) {
                is JsonObject -> errObj["message"]?.jsonPrimitive?.contentOrNull
                is JsonPrimitive -> errObj.contentOrNull
                else -> obj["message"]?.jsonPrimitive?.contentOrNull
            }
        }.getOrNull()
        val msg = (parsed ?: rawBody).trim().replace(Regex("\\s+"), " ").take(180)
        return redactSecrets(msg.ifBlank { "服务返回错误" }, secrets)
    }
}
