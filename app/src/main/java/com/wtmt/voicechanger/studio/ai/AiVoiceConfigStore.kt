package com.wtmt.voicechanger.studio.ai

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class AiVoiceConfig(
    val baseUrl: String = DEFAULT_BASE_URL,
    val apiKey: String = "",
    val llmModel: String = DEFAULT_LLM_MODEL,
    val ttsBaseUrl: String = "",
    val ttsApiKey: String = "",
    val ttsModel: String = DEFAULT_TTS_MODEL,
    val asrModel: String = DEFAULT_ASR_MODEL,
    val voiceUri: String = "",
    val voiceCustomName: String = "",
    val speed: Float = 1.0f,
    val complianceAccepted: Boolean = false
) {
    val effectiveBaseUrl: String
        get() = baseUrl.trim().ifBlank { DEFAULT_BASE_URL }.trimEnd('/')

    val effectiveLlmModel: String
        get() = llmModel.trim().ifBlank { DEFAULT_LLM_MODEL }

    val effectiveAsrModel: String
        get() = asrModel.trim().ifBlank { DEFAULT_ASR_MODEL }

    val effectiveTtsBaseUrl: String
        get() = ttsBaseUrl.trim().ifBlank { effectiveBaseUrl }.trimEnd('/')

    val effectiveTtsApiKey: String
        get() = ttsApiKey.trim().ifBlank { apiKey.trim() }

    val effectiveTtsModel: String
        get() = ttsModel.trim().ifBlank { DEFAULT_TTS_MODEL }

    val hasLlmKey: Boolean
        get() = apiKey.trim().isNotEmpty()

    val hasTtsKey: Boolean
        get() = effectiveTtsApiKey.isNotEmpty()

    companion object {
        const val DEFAULT_BASE_URL = "https://api.siliconflow.cn/v1"
        const val DEFAULT_LLM_MODEL = "deepseek-ai/DeepSeek-V3"
        const val DEFAULT_TTS_MODEL = "FunAudioLLM/CosyVoice2-0.5B"
        const val DEFAULT_ASR_MODEL = "FunAudioLLM/SenseVoiceSmall"

        val LLM_MODEL_PRESETS = listOf(
            "deepseek-ai/DeepSeek-V3",
            "Qwen/Qwen2.5-72B-Instruct",
            "Qwen/Qwen3-32B"
        )
    }
}

/**
 * Private persistent configuration store for user-supplied AI API credentials.
 * Stored under `filesDir/ai_voice_config.json`; never logged or included in exports.
 */
class AiVoiceConfigStore(private val configFile: File) {

    constructor(context: Context) : this(File(context.filesDir, "ai_voice_config.json"))

    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun load(): AiVoiceConfig = synchronized(lock) {
        if (!configFile.exists()) return AiVoiceConfig()
        return runCatching {
            json.decodeFromString(AiVoiceConfig.serializer(), configFile.readText(Charsets.UTF_8))
        }.getOrDefault(AiVoiceConfig())
    }

    fun save(config: AiVoiceConfig): AiVoiceConfig = synchronized(lock) {
        val normalized = config.copy(
            baseUrl = config.baseUrl.trim().ifBlank { AiVoiceConfig.DEFAULT_BASE_URL }.trimEnd('/'),
            apiKey = config.apiKey.trim(),
            llmModel = config.llmModel.trim().ifBlank { AiVoiceConfig.DEFAULT_LLM_MODEL },
            ttsBaseUrl = config.ttsBaseUrl.trim().trimEnd('/'),
            ttsApiKey = config.ttsApiKey.trim(),
            ttsModel = config.ttsModel.trim().ifBlank { AiVoiceConfig.DEFAULT_TTS_MODEL },
            asrModel = config.asrModel.trim().ifBlank { AiVoiceConfig.DEFAULT_ASR_MODEL },
            voiceUri = config.voiceUri.trim(),
            voiceCustomName = config.voiceCustomName.trim(),
            speed = config.speed.coerceIn(0.7f, 1.3f)
        )
        configFile.parentFile?.mkdirs()
        configFile.writeText(
            json.encodeToString(AiVoiceConfig.serializer(), normalized),
            Charsets.UTF_8
        )
        return normalized
    }

    fun update(transform: (AiVoiceConfig) -> AiVoiceConfig): AiVoiceConfig = synchronized(lock) {
        save(transform(load()))
    }
}
