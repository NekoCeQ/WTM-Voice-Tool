package com.wtmt.voicechanger.studio.ai

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class ScriptSlotEntry(
    val slotIndex: Int,
    val slotName: String,
    val triggerHint: String = "",
    val lineText: String = "",
    val synthesizedText: String = "",
    val lastError: String = ""
) {
    val needsResynthesis: Boolean
        get() = lineText.isNotBlank() && lineText != synthesizedText
}

@Serializable
data class StudioScriptData(
    val personaPrompt: String = "",
    val blocks: Map<Int, Map<Int, ScriptSlotEntry>> = emptyMap(),
    val updatedAt: Long = 0L
) {
    fun blockEntries(blockIndex: Int): Map<Int, ScriptSlotEntry> = blocks[blockIndex].orEmpty()

    fun totalLineCount(): Int = blocks.values.sumOf { map ->
        map.values.count { it.lineText.isNotBlank() }
    }
}

/**
 * Portable script JSON payload for import/export. Contains only slot text metadata, never API keys.
 */
@Serializable
data class ExportedScriptPayload(
    val version: Int = 1,
    val sourceFileName: String = "",
    val personaPrompt: String = "",
    val blocks: Map<Int, List<ScriptSlotEntry>> = emptyMap()
)

/**
 * Stores AI voice script data alongside the active studio draft under
 * `filesDir/studio_drafts/current/script.json`, so `StudioDraftStore.deleteDraft()` cleans it up automatically.
 */
class StudioScriptStore(private val scriptFile: File) {

    constructor(context: Context) : this(
        File(File(context.filesDir, "studio_drafts/current"), "script.json")
    )

    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun load(): StudioScriptData = synchronized(lock) {
        if (!scriptFile.exists()) return StudioScriptData()
        return runCatching {
            json.decodeFromString(StudioScriptData.serializer(), scriptFile.readText(Charsets.UTF_8))
        }.getOrDefault(StudioScriptData())
    }

    fun save(data: StudioScriptData): StudioScriptData = synchronized(lock) {
        val updated = data.copy(updatedAt = System.currentTimeMillis())
        scriptFile.parentFile?.mkdirs()
        scriptFile.writeText(
            json.encodeToString(StudioScriptData.serializer(), updated),
            Charsets.UTF_8
        )
        return updated
    }

    fun clear() = synchronized(lock) {
        if (scriptFile.exists()) {
            scriptFile.delete()
        }
    }

    fun exportJson(data: StudioScriptData, sourceFileName: String): String {
        val payload = ExportedScriptPayload(
            version = 1,
            sourceFileName = sourceFileName,
            personaPrompt = data.personaPrompt,
            blocks = data.blocks.toSortedMap().mapValues { (_, slotMap) ->
                slotMap.values
                    .filter {
                        it.triggerHint.isNotBlank() ||
                            it.lineText.isNotBlank() ||
                            it.synthesizedText.isNotBlank()
                    }
                    .sortedBy { it.slotIndex }
                    .map { it.copy(lastError = "") }
            }.filterValues { it.isNotEmpty() }
        )
        return json.encodeToString(ExportedScriptPayload.serializer(), payload)
    }

    fun importJson(rawJson: String, existing: StudioScriptData): Result<StudioScriptData> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "剧本文件内容为空" }
        val payload = json.decodeFromString(ExportedScriptPayload.serializer(), trimmed)
        val mergedBlocks = existing.blocks.mapValues { it.value.toMutableMap() }.toMutableMap()
        payload.blocks.forEach { (blockIdx, entries) ->
            val targetMap = mergedBlocks.getOrPut(blockIdx) { linkedMapOf() }
            entries.forEach { entry ->
                val prev = targetMap[entry.slotIndex]
                targetMap[entry.slotIndex] = ScriptSlotEntry(
                    slotIndex = entry.slotIndex,
                    slotName = entry.slotName.ifBlank { prev?.slotName.orEmpty() },
                    triggerHint = entry.triggerHint.ifBlank { prev?.triggerHint.orEmpty() },
                    lineText = entry.lineText,
                    synthesizedText = prev?.synthesizedText.orEmpty(),
                    lastError = ""
                )
            }
        }
        StudioScriptData(
            personaPrompt = payload.personaPrompt.ifBlank { existing.personaPrompt },
            blocks = mergedBlocks.mapValues { it.value.toMap() },
            updatedAt = System.currentTimeMillis()
        )
    }
}
