package com.wtmt.voicechanger

import com.wtmt.voicechanger.studio.ai.AiSlotPromptItem
import com.wtmt.voicechanger.studio.ai.AiVoiceClient
import com.wtmt.voicechanger.studio.ai.ScriptSlotEntry
import com.wtmt.voicechanger.studio.ai.StudioScriptData
import com.wtmt.voicechanger.studio.ai.StudioScriptStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AiVoiceStage1Test {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `isSfxBankName blocks SFX banks and allows crew voice banks`() {
        assertTrue(AiVoiceClient.isSfxBankName("mobile_base.assets.bank"))
        assertTrue(AiVoiceClient.isSfxBankName("sound/mobile_tanks.assets.bank"))
        assertTrue(AiVoiceClient.isSfxBankName("mobile.assets.bank"))
        assertTrue(AiVoiceClient.isSfxBankName("tanks_cannons.assets.bank"))
        assertTrue(AiVoiceClient.isSfxBankName("aircraft_guns.bank"))

        assertFalse(AiVoiceClient.isSfxBankName("_crew_dialogs_ground_new_zh.assets.bank"))
        assertFalse(AiVoiceClient.isSfxBankName("_crew_dialogs_common_zh.assets.bank"))
        assertFalse(AiVoiceClient.isSfxBankName("crew_dialogs_ground.bank"))
    }

    @Test
    fun `groupSlotsByPrefix keeps variant groups together within batch limit`() {
        val slots = listOf(
            AiSlotPromptItem(0, "artillery_open_fire_v1", 2.0),
            AiSlotPromptItem(1, "artillery_open_fire_v2", 2.1),
            AiSlotPromptItem(2, "target_destroyed_01", 1.8),
            AiSlotPromptItem(3, "target_destroyed_02", 1.9),
            AiSlotPromptItem(4, "reload_ready_1", 1.5),
            AiSlotPromptItem(5, "reload_ready_2", 1.6)
        )
        val batches = AiVoiceClient.groupSlotsByPrefix(slots, maxBatchSize = 4)
        assertEquals(2, batches.size)
        assertEquals(listOf(0, 1, 2, 3), batches[0].map { it.index })
        assertEquals(listOf(4, 5), batches[1].map { it.index })
    }

    @Test
    fun `parseLlmLinesJson strips markdown code fences and prose`() {
        val raw = """
            好的，以下是编写好的剧本：
            ```json
            [
              {"index": 0, "trigger": "炮击开火", "text": "炮击就位，开火！"},
              {"index": "3", "triggerHint": "装填完成", "lineText": "装好了，准备射击。"}
            ]
            ```
            希望你满意。
        """.trimIndent()
        val parsed = AiVoiceClient.parseLlmLinesJson(raw).getOrThrow()
        assertEquals(2, parsed.size)
        assertEquals(0, parsed[0].index)
        assertEquals("炮击开火", parsed[0].trigger)
        assertEquals("炮击就位，开火！", parsed[0].text)
        assertEquals(3, parsed[1].index)
        assertEquals("装填完成", parsed[1].trigger)
        assertEquals("装好了，准备射击。", parsed[1].text)
    }

    @Test
    fun `parseLlmLinesJson fails with readable message on invalid output`() {
        val res = AiVoiceClient.parseLlmLinesJson("抱歉，我无法处理这个请求。")
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull()?.message?.contains("JSON") == true)
    }

    @Test
    fun `redactSecrets masks api keys and bearer headers`() {
        val raw = "HTTP 401 Authorization: Bearer sk-1234567890abcdef failed"
        val redacted = AiVoiceClient.redactSecrets(raw, listOf("sk-1234567890abcdef"))
        assertFalse(redacted.contains("sk-1234567890abcdef"))
        assertTrue(redacted.contains("Bearer ***"))
    }

    @Test
    fun `StudioScriptStore persists and exports portable JSON without api keys`() {
        val scriptFile = tempFolder.newFile("script.json")
        val store = StudioScriptStore(scriptFile)
        val initial = StudioScriptData(
            personaPrompt = "沉稳老兵车长",
            blocks = mapOf(
                0 to mapOf(
                    2 to ScriptSlotEntry(
                        slotIndex = 2,
                        slotName = "voice_target_destroyed_v1",
                        triggerHint = "击毁敌方坦克",
                        lineText = "目标击毁，干得漂亮。",
                        synthesizedText = "旧台词",
                        lastError = "上次超时"
                    )
                )
            )
        )
        store.save(initial)
        val loaded = store.load()
        assertEquals("沉稳老兵车长", loaded.personaPrompt)
        assertEquals(1, loaded.totalLineCount())
        assertEquals("目标击毁，干得漂亮。", loaded.blockEntries(0)[2]?.lineText)

        val exported = store.exportJson(loaded, "_crew_dialogs_ground_new_zh.assets.bank")
        assertFalse(exported.contains("apiKey"))
        assertFalse(exported.contains("ttsApiKey"))
        assertFalse(exported.contains("上次超时"))

        val merged = store.importJson(exported, StudioScriptData()).getOrThrow()
        assertEquals("沉稳老兵车长", merged.personaPrompt)
        assertEquals("目标击毁，干得漂亮。", merged.blockEntries(0)[2]?.lineText)
        assertEquals("击毁敌方坦克", merged.blockEntries(0)[2]?.triggerHint)
    }
}
