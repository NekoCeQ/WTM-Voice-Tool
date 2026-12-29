package com.wtmt.voicechanger.studio

import android.content.Context
import com.wtmt.voicechanger.fmod.DecodedAudio
import com.wtmt.voicechanger.fmod.Fsb5Mode
import com.wtmt.voicechanger.fmod.FsbAudioCodec
import com.wtmt.voicechanger.fmod.VolumeBoostPreset
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Lightweight studio slot replacement record backed by an on-disk WAV file
 * so editing large banks never keeps decoded PCM16 arrays resident in heap memory.
 */
data class ReplacedSlotAudio(
    val sourceFileName: String,
    val draftWavFile: File,
    val sampleRate: Int,
    val channels: Int,
    val durationSec: Double
)

data class StudioDraftSummary(
    val draftId: String,
    val sourceFileName: String,
    val targetBankRelativePath: String,
    val replacedCount: Int,
    val blockCountWithChanges: Int,
    val updatedAt: Long,
    val volumeBoost: VolumeBoostPreset,
    val outputMode: Fsb5Mode
)

data class LoadedStudioDraft(
    val draftId: String,
    val sourceFile: File,
    val sourceFileName: String,
    val targetBankRelativePath: String,
    val selectedBlockIndex: Int,
    val outputMode: Fsb5Mode,
    val volumeBoost: VolumeBoostPreset,
    val replacementsByBlock: Map<Int, Map<Int, ReplacedSlotAudio>>,
    val updatedAt: Long
)

/**
 * Single-draft persistent store under `filesDir/studio_drafts/current/` so work-in-progress
 * voice studio replacements survive background kills, process restarts, and FSB block switches.
 */
class StudioDraftStore(context: Context) {

    private val draftsRoot = File(context.filesDir, "studio_drafts")
    private val currentDir = File(draftsRoot, "current")
    private val slotsDir = File(currentDir, "slots")
    private val manifestFile = File(currentDir, "draft.json")
    private val sourceBankCopy = File(currentDir, "source.bank")

    private val lock = Any()

    fun loadSummary(): StudioDraftSummary? = synchronized(lock) {
        val obj = readManifestJson() ?: return null
        if (!sourceBankCopy.exists() || sourceBankCopy.length() <= 0L) return null
        val blocksObj = obj.optJSONObject("blocks")
        var totalSlots = 0
        var activeBlocks = 0
        if (blocksObj != null) {
            val blockKeys = blocksObj.keys()
            while (blockKeys.hasNext()) {
                val bKey = blockKeys.next()
                val slotMapObj = blocksObj.optJSONObject(bKey) ?: continue
                var blockValidCount = 0
                val slotKeys = slotMapObj.keys()
                while (slotKeys.hasNext()) {
                    val sKey = slotKeys.next()
                    val entry = slotMapObj.optJSONObject(sKey) ?: continue
                    val wavName = entry.optString("wavFileName")
                    if (wavName.isNotBlank() && File(slotsDir, wavName).exists()) {
                        blockValidCount++
                    }
                }
                if (blockValidCount > 0) {
                    activeBlocks++
                    totalSlots += blockValidCount
                }
            }
        }
        val mode = parseOutputMode(obj.optString("outputMode"))
        val boost = parseVolumeBoost(obj.optString("volumeBoost"))
        if (totalSlots == 0 && !boost.isActive) return null
        return StudioDraftSummary(
            draftId = obj.optString("draftId"),
            sourceFileName = obj.optString("sourceFileName").ifBlank { "未命名 Bank" },
            targetBankRelativePath = obj.optString("targetBankRelativePath"),
            replacedCount = totalSlots,
            blockCountWithChanges = activeBlocks,
            updatedAt = obj.optLong("updatedAt", manifestFile.lastModified()),
            volumeBoost = boost,
            outputMode = mode
        )
    }

    fun loadDraft(): LoadedStudioDraft? = synchronized(lock) {
        val obj = readManifestJson() ?: return null
        if (!sourceBankCopy.exists() || sourceBankCopy.length() <= 0L) return null
        val byBlock = linkedMapOf<Int, Map<Int, ReplacedSlotAudio>>()
        val blocksObj = obj.optJSONObject("blocks")
        if (blocksObj != null) {
            val blockKeys = blocksObj.keys()
            while (blockKeys.hasNext()) {
                val bKey = blockKeys.next()
                val bIdx = bKey.toIntOrNull() ?: continue
                val slotMapObj = blocksObj.optJSONObject(bKey) ?: continue
                val slotMap = linkedMapOf<Int, ReplacedSlotAudio>()
                val slotKeys = slotMapObj.keys()
                while (slotKeys.hasNext()) {
                    val sKey = slotKeys.next()
                    val sIdx = sKey.toIntOrNull() ?: continue
                    val entry = slotMapObj.optJSONObject(sKey) ?: continue
                    val wavName = entry.optString("wavFileName")
                    val wavFile = File(slotsDir, wavName)
                    if (wavName.isBlank() || !wavFile.exists() || wavFile.length() <= 0L) continue
                    slotMap[sIdx] = ReplacedSlotAudio(
                        sourceFileName = entry.optString("sourceFileName").ifBlank { wavName },
                        draftWavFile = wavFile,
                        sampleRate = entry.optInt("sampleRate", 44100),
                        channels = entry.optInt("channels", 1),
                        durationSec = entry.optDouble("durationSec", 0.0)
                    )
                }
                if (slotMap.isNotEmpty()) {
                    byBlock[bIdx] = slotMap
                }
            }
        }
        return LoadedStudioDraft(
            draftId = obj.optString("draftId"),
            sourceFile = sourceBankCopy,
            sourceFileName = obj.optString("sourceFileName").ifBlank { sourceBankCopy.name },
            targetBankRelativePath = obj.optString("targetBankRelativePath"),
            selectedBlockIndex = obj.optInt("selectedBlockIndex", 0).coerceAtLeast(0),
            outputMode = parseOutputMode(obj.optString("outputMode")),
            volumeBoost = parseVolumeBoost(obj.optString("volumeBoost")),
            replacementsByBlock = byBlock,
            updatedAt = obj.optLong("updatedAt", manifestFile.lastModified())
        )
    }

    fun startNewDraft(
        sourceFile: File,
        sourceFileName: String,
        targetBankRelativePath: String,
        selectedBlockIndex: Int,
        outputMode: Fsb5Mode,
        volumeBoost: VolumeBoostPreset
    ): File = synchronized(lock) {
        val parent = currentDir.parentFile ?: currentDir
        parent.mkdirs()
        val stagingDir = File(parent, "current_staging_${System.nanoTime()}")
        val backupDir = File(parent, "current_prev_${System.nanoTime()}")
        try {
            val stagedSlots = File(stagingDir, "slots").apply { mkdirs() }
            val stagedSource = File(stagingDir, "source.bank")
            sourceFile.copyTo(stagedSource, overwrite = true)

            val obj = JSONObject()
                .put("draftId", UUID.randomUUID().toString().take(12))
                .put("sourceFileName", sourceFileName)
                .put("targetBankRelativePath", targetBankRelativePath)
                .put("selectedBlockIndex", selectedBlockIndex.coerceAtLeast(0))
                .put("outputMode", outputMode.name)
                .put("volumeBoost", volumeBoost.name)
                .put("updatedAt", System.currentTimeMillis())
                .put("blocks", JSONObject())
            writeTextAtomically(File(stagingDir, "draft.json"), obj.toString())

            val hadOld = currentDir.exists()
            if (hadOld && !currentDir.renameTo(backupDir)) {
                error("无法备份旧工坊草稿目录")
            }
            if (!stagingDir.renameTo(currentDir)) {
                if (hadOld && backupDir.exists()) {
                    backupDir.renameTo(currentDir)
                }
                error("无法切换到新工坊草稿目录")
            }
            if (backupDir.exists()) {
                runCatching { backupDir.deleteRecursively() }
            }
            slotsDir.mkdirs()
            sourceBankCopy
        } catch (t: Throwable) {
            runCatching { stagingDir.deleteRecursively() }
            throw t
        }
    }

    fun saveSlotReplacement(
        blockIndex: Int,
        slotIndex: Int,
        sourceFileName: String,
        audio: DecodedAudio
    ): ReplacedSlotAudio = synchronized(lock) {
        slotsDir.mkdirs()
        val wavName = "b${blockIndex}_s${slotIndex}.wav"
        val wavFile = File(slotsDir, wavName)
        FsbAudioCodec.writeWavFile(audio.pcm, audio.sampleRate, audio.channels, wavFile)

        val record = ReplacedSlotAudio(
            sourceFileName = sourceFileName,
            draftWavFile = wavFile,
            sampleRate = audio.sampleRate,
            channels = audio.channels,
            durationSec = audio.durationSec
        )

        val obj = readManifestJson() ?: return record
        val blocksObj = obj.optJSONObject("blocks") ?: JSONObject().also { obj.put("blocks", it) }
        val bKey = blockIndex.toString()
        val slotMapObj = blocksObj.optJSONObject(bKey) ?: JSONObject().also { blocksObj.put(bKey, it) }
        slotMapObj.put(
            slotIndex.toString(),
            JSONObject()
                .put("sourceFileName", sourceFileName)
                .put("wavFileName", wavName)
                .put("sampleRate", audio.sampleRate)
                .put("channels", audio.channels)
                .put("durationSec", audio.durationSec)
        )
        obj.put("updatedAt", System.currentTimeMillis())
        writeManifestJson(obj)
        return record
    }

    fun removeSlotReplacement(blockIndex: Int, slotIndex: Int) = synchronized(lock) {
        val wavFile = File(slotsDir, "b${blockIndex}_s${slotIndex}.wav")
        if (wavFile.exists()) wavFile.delete()

        val obj = readManifestJson() ?: return
        val blocksObj = obj.optJSONObject("blocks") ?: return
        val bKey = blockIndex.toString()
        val slotMapObj = blocksObj.optJSONObject(bKey) ?: return
        slotMapObj.remove(slotIndex.toString())
        if (slotMapObj.length() == 0) {
            blocksObj.remove(bKey)
        }
        obj.put("updatedAt", System.currentTimeMillis())
        writeManifestJson(obj)
    }

    fun clearBlockReplacements(blockIndex: Int) = synchronized(lock) {
        val prefix = "b${blockIndex}_s"
        slotsDir.listFiles()?.forEach { f ->
            if (f.name.startsWith(prefix) && f.name.endsWith(".wav")) {
                f.delete()
            }
        }
        val obj = readManifestJson() ?: return
        val blocksObj = obj.optJSONObject("blocks") ?: return
        blocksObj.remove(blockIndex.toString())
        obj.put("updatedAt", System.currentTimeMillis())
        writeManifestJson(obj)
    }

    fun updateMeta(
        selectedBlockIndex: Int? = null,
        outputMode: Fsb5Mode? = null,
        volumeBoost: VolumeBoostPreset? = null
    ) = synchronized(lock) {
        val obj = readManifestJson() ?: return
        if (selectedBlockIndex != null) obj.put("selectedBlockIndex", selectedBlockIndex.coerceAtLeast(0))
        if (outputMode != null) obj.put("outputMode", outputMode.name)
        if (volumeBoost != null) obj.put("volumeBoost", volumeBoost.name)
        obj.put("updatedAt", System.currentTimeMillis())
        writeManifestJson(obj)
    }

    fun deleteDraft() = synchronized(lock) {
        if (currentDir.exists()) {
            currentDir.deleteRecursively()
        }
    }

    private fun readManifestJson(): JSONObject? {
        if (!manifestFile.exists()) return null
        return runCatching { JSONObject(manifestFile.readText(Charsets.UTF_8)) }.getOrNull()
    }

    private fun writeManifestJson(obj: JSONObject) {
        currentDir.mkdirs()
        writeTextAtomically(manifestFile, obj.toString())
    }

    private fun writeTextAtomically(targetFile: File, text: String) {
        targetFile.parentFile?.mkdirs()
        val tmp = File(targetFile.parentFile, "${targetFile.name}.tmp_${System.nanoTime()}")
        try {
            java.io.FileOutputStream(tmp).use { fos ->
                fos.write(text.toByteArray(Charsets.UTF_8))
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            if (!tmp.renameTo(targetFile)) {
                tmp.copyTo(targetFile, overwrite = true)
                tmp.delete()
            }
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            throw t
        }
    }

    private fun parseOutputMode(raw: String): Fsb5Mode {
        return runCatching { Fsb5Mode.valueOf(raw) }.getOrDefault(Fsb5Mode.FADPCM)
            .takeIf { it == Fsb5Mode.FADPCM || it == Fsb5Mode.PCM16 }
            ?: Fsb5Mode.FADPCM
    }

    private fun parseVolumeBoost(raw: String): VolumeBoostPreset {
        return runCatching { VolumeBoostPreset.valueOf(raw) }.getOrDefault(VolumeBoostPreset.ORIGINAL)
    }
}
