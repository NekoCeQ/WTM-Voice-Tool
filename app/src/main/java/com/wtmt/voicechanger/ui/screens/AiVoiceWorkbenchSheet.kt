package com.wtmt.voicechanger.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wtmt.voicechanger.fmod.Fsb5SampleInfo
import com.wtmt.voicechanger.studio.ai.AiVoiceClient
import com.wtmt.voicechanger.studio.ai.AiVoiceConfig
import com.wtmt.voicechanger.studio.ai.ScriptSlotEntry
import com.wtmt.voicechanger.ui.AiVoiceUiState
import com.wtmt.voicechanger.ui.StudioState
import com.wtmt.voicechanger.ui.components.GlassCard
import com.wtmt.voicechanger.ui.components.NonDraggableBottomSheetDialog
import com.wtmt.voicechanger.ui.components.ObsidianGradientButton
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.formatDuration
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import com.wtmt.voicechanger.ui.theme.WtmSpacing
import com.wtmt.voicechanger.ui.theme.WtmTextStyles

@Composable
fun AiVoiceWorkbenchSheet(
    studioState: StudioState,
    aiState: AiVoiceUiState,
    onDismiss: () -> Unit,
    onAcceptCompliance: () -> Unit,
    onSaveConfig: (AiVoiceConfig) -> Unit,
    onPersonaChange: (String) -> Unit,
    onUpdateSlotScript: (slotIndex: Int, slotName: String, triggerHint: String, lineText: String) -> Unit,
    onGenerateAll: (onlyEmpty: Boolean) -> Unit,
    onGenerateSingle: (Fsb5SampleInfo) -> Unit,
    onTranscribeSlot: (Fsb5SampleInfo) -> Unit,
    onPlayOrStopSlot: (Fsb5SampleInfo) -> Unit,
    onImportScript: () -> Unit,
    onExportScript: () -> Unit
) {
    val block = studioState.activeBlock
    val samples = block?.samples.orEmpty()
    val blockEntries = aiState.script.blockEntries(studioState.selectedBlockIndex)
    val config = aiState.config

    NonDraggableBottomSheetDialog(
        onDismissRequest = onDismiss,
        heightFraction = 0.90f
    ) {
        if (!config.complianceAccepted) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(WtmSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(WtmSpacing.md)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AI 剧本与声音克隆合规提示",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = WtmColors.TextPrimary
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭",
                            tint = WtmColors.TextSecondary
                        )
                    }
                }
                GlassCard(
                    containerColor = WtmColors.BgDark,
                    shape = ObsidianShapes.CardMedium
                ) {
                    Column(
                        modifier = Modifier.padding(WtmSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(WtmSpacing.sm)
                    ) {
                        Text(
                            text = "请仅使用本人声音或已获明确授权的音频作为参考素材，严禁用于冒充他人或侵权用途。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = WtmColors.TextPrimary
                        )
                        Text(
                            text = "API Key 与参考音频仅保存在本机私有目录，并直连你自行指定的云端服务；本工具不提供中转服务器，也不将密钥写入诊断日志或导出文件。",
                            style = MaterialTheme.typography.bodySmall,
                            color = WtmColors.TextSecondary
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(WtmSpacing.md)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = ObsidianShapes.ButtonPrimary
                    ) {
                        Text("取消", style = MaterialTheme.typography.labelLarge)
                    }
                    ObsidianGradientButton(
                        text = "我已了解并同意",
                        onClick = onAcceptCompliance,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            return@NonDraggableBottomSheetDialog
        }

        var showConfigPanel by remember(config.hasLlmKey) { mutableStateOf(!config.hasLlmKey) }
        var draftBaseUrl by remember(config.baseUrl) { mutableStateOf(config.baseUrl) }
        var draftApiKey by remember(config.apiKey) { mutableStateOf(config.apiKey) }
        var draftLlmModel by remember(config.llmModel) { mutableStateOf(config.llmModel) }
        var draftAsrModel by remember(config.asrModel) { mutableStateOf(config.asrModel) }
        var showApiKey by remember { mutableStateOf(false) }

        var searchText by remember { mutableStateOf("") }
        var onlyEmptyFilter by remember { mutableStateOf(false) }

        val writtenCount = remember(samples, blockEntries) {
            samples.count { blockEntries[it.index]?.lineText?.isNotBlank() == true }
        }
        val filteredSamples = remember(samples, blockEntries, searchText, onlyEmptyFilter) {
            val q = searchText.trim().lowercase()
            samples.filter { s ->
                val entry = blockEntries[s.index]
                val matchesFilter = !onlyEmptyFilter || entry?.lineText.isNullOrBlank()
                val matchesQuery = q.isEmpty() ||
                    s.name.lowercase().contains(q) ||
                    (s.index + 1).toString().contains(q) ||
                    entry?.triggerHint?.lowercase()?.contains(q) == true ||
                    entry?.lineText?.lowercase()?.contains(q) == true
                matchesFilter && matchesQuery
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            // Fixed sheet header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = WtmSpacing.lg, end = WtmSpacing.sm, top = WtmSpacing.md, bottom = WtmSpacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(WtmSpacing.sm)
                    ) {
                        Text(
                            text = "AI 剧本工作台",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = WtmColors.TextPrimary
                        )
                        StatusPill(
                            text = "已写 $writtenCount/${samples.size}",
                            color = if (writtenCount > 0) WtmColors.SignalGreen else WtmColors.TextSecondary
                        )
                    }
                    Text(
                        text = "${studioState.sourceFileName.ifBlank { studioState.bankInfo?.fileName.orEmpty() }} · FSB #${studioState.selectedBlockIndex + 1}",
                        style = WtmTextStyles.PathMono,
                        color = WtmColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = WtmColors.TextSecondary
                    )
                }
            }
            HorizontalDivider(color = WtmColors.BorderSubtle)

            // Main scrollable content (top controls + slot items in one LazyColumn so everything scrolls smoothly)
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = WtmSpacing.lg, vertical = WtmSpacing.md),
                verticalArrangement = Arrangement.spacedBy(WtmSpacing.md)
            ) {
                // Collapsible API config card
                item(key = "ai_api_config") {
                    GlassCard(
                        containerColor = WtmColors.BgDark,
                        shape = ObsidianShapes.CardMedium
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(WtmSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(WtmSpacing.sm)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showConfigPanel = !showConfigPanel },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(WtmSpacing.sm)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Key,
                                        contentDescription = null,
                                        tint = if (config.hasLlmKey) WtmColors.SignalGreen else WtmColors.TechYellow,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (config.hasLlmKey) "API 配置（已填写 Key）" else "API 配置（请先填写 Key）",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = WtmColors.TextPrimary
                                    )
                                }
                                Icon(
                                    imageVector = if (showConfigPanel) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = WtmColors.TextSecondary
                                )
                            }

                            if (showConfigPanel) {
                                OutlinedTextField(
                                    value = draftBaseUrl,
                                    onValueChange = { draftBaseUrl = it },
                                    label = { Text("Base URL（默认硅基流动）") },
                                    singleLine = true,
                                    shape = ObsidianShapes.InputField,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = draftApiKey,
                                    onValueChange = { draftApiKey = it },
                                    label = { Text("API Key") },
                                    singleLine = true,
                                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { showApiKey = !showApiKey }) {
                                            Icon(
                                                imageVector = if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = if (showApiKey) "隐藏 Key" else "显示 Key"
                                            )
                                        }
                                    },
                                    shape = ObsidianShapes.InputField,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = draftLlmModel,
                                    onValueChange = { draftLlmModel = it },
                                    label = { Text("LLM 剧本模型") },
                                    singleLine = true,
                                    shape = ObsidianShapes.InputField,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(WtmSpacing.xs)
                                ) {
                                    AiVoiceConfig.LLM_MODEL_PRESETS.forEach { preset ->
                                        val shortName = preset.substringAfterLast('/')
                                        FilterChip(
                                            selected = draftLlmModel.trim() == preset,
                                            onClick = { draftLlmModel = preset },
                                            shape = ObsidianShapes.Pill,
                                            label = { Text(shortName, style = WtmTextStyles.CompactLabel) }
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = draftAsrModel,
                                    onValueChange = { draftAsrModel = it },
                                    label = { Text("ASR 语音识别模型（听原版台词）") },
                                    singleLine = true,
                                    shape = ObsidianShapes.InputField,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "密钥仅存于本机私有文件，不写入日志或导出剧本。声音克隆注册与批量合成将在下一阶段开放。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WtmColors.TextMuted
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    ObsidianGradientButton(
                                        text = "保存 API 配置",
                                        height = 38.dp,
                                        onClick = {
                                            onSaveConfig(
                                                config.copy(
                                                    baseUrl = draftBaseUrl.trim(),
                                                    apiKey = draftApiKey.trim(),
                                                    llmModel = draftLlmModel.trim(),
                                                    asrModel = draftAsrModel.trim()
                                                )
                                            )
                                            showConfigPanel = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Persona & Batch Actions card
                item(key = "ai_persona_actions") {
                    GlassCard(
                        containerColor = WtmColors.BgDark,
                        shape = ObsidianShapes.CardMedium
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(WtmSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(WtmSpacing.sm)
                        ) {
                            OutlinedTextField(
                                value = aiState.script.personaPrompt,
                                onValueChange = onPersonaChange,
                                label = { Text("角色人设与台词风格") },
                                placeholder = { Text("例如：沉稳冷静的老兵车长，短促有力，偶尔带点冷幽默") },
                                minLines = 2,
                                maxLines = 4,
                                shape = ObsidianShapes.InputField,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(WtmSpacing.sm)
                            ) {
                                ObsidianGradientButton(
                                    text = "仅补全空白槽位",
                                    icon = Icons.Rounded.AutoAwesome,
                                    enabled = config.hasLlmKey && samples.isNotEmpty() && !aiState.isGenerating,
                                    onClick = { onGenerateAll(true) },
                                    height = 40.dp,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = { onGenerateAll(false) },
                                    enabled = config.hasLlmKey && samples.isNotEmpty() && !aiState.isGenerating,
                                    shape = ObsidianShapes.ButtonCompact,
                                    contentPadding = PaddingValues(horizontal = WtmSpacing.md, vertical = WtmSpacing.sm)
                                ) {
                                    Text("重写全部", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(WtmSpacing.sm)
                            ) {
                                OutlinedButton(
                                    onClick = onImportScript,
                                    shape = ObsidianShapes.ButtonCompact,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = WtmSpacing.sm, vertical = WtmSpacing.xs)
                                ) {
                                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(WtmSpacing.xs))
                                    Text("导入剧本 JSON", style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = onExportScript,
                                    shape = ObsidianShapes.ButtonCompact,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = WtmSpacing.sm, vertical = WtmSpacing.xs)
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(WtmSpacing.xs))
                                    Text("导出剧本 JSON", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                // Filter bar
                item(key = "ai_filter_bar") {
                    Column(verticalArrangement = Arrangement.spacedBy(WtmSpacing.sm)) {
                        OutlinedTextField(
                            value = searchText,
                            onValueChange = { searchText = it },
                            placeholder = { Text("搜索槽位名、编号、触发说明或台词...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchText.isNotEmpty()) {
                                    IconButton(onClick = { searchText = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "清空搜索")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = ObsidianShapes.InputField,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(WtmSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = !onlyEmptyFilter,
                                onClick = { onlyEmptyFilter = false },
                                shape = ObsidianShapes.Pill,
                                label = { Text("全部 (${samples.size})", style = WtmTextStyles.CompactLabel) }
                            )
                            FilterChip(
                                selected = onlyEmptyFilter,
                                onClick = { onlyEmptyFilter = true },
                                shape = ObsidianShapes.Pill,
                                label = { Text("未编写 (${samples.size - writtenCount})", style = WtmTextStyles.CompactLabel) }
                            )
                        }
                    }
                }

                // Slot script cards
                val anySlotBusy = aiState.busySlotIndex != null || aiState.isGenerating
                items(filteredSamples, key = { it.index }) { sample ->
                    val entry = blockEntries[sample.index]
                    val isSlotBusy = aiState.busySlotIndex == sample.index
                    AiScriptSlotCard(
                        sample = sample,
                        entry = entry,
                        canPreview = block?.mode?.canPreviewAudio == true || studioState.replacements[sample.index] != null,
                        canTranscribe = config.hasLlmKey && block?.mode?.canExportWav == true && !anySlotBusy,
                        canGenerate = config.hasLlmKey && !anySlotBusy,
                        isPlaying = studioState.playingSlotIndex == sample.index,
                        isBusy = isSlotBusy,
                        onUpdate = { trigger, line ->
                            onUpdateSlotScript(sample.index, sample.name, trigger, line)
                        },
                        onPlayOrStop = { onPlayOrStopSlot(sample) },
                        onTranscribe = { onTranscribeSlot(sample) },
                        onGenerateSingle = { onGenerateSingle(sample) },
                        modifier = Modifier.animateItem()
                    )
                }

                item(key = "ai_bottom_spacer") {
                    Spacer(Modifier.height(WtmSpacing.sm))
                }
            }
        }
    }
}

@Composable
private fun AiScriptSlotCard(
    sample: Fsb5SampleInfo,
    entry: ScriptSlotEntry?,
    canPreview: Boolean,
    canTranscribe: Boolean,
    canGenerate: Boolean,
    isPlaying: Boolean,
    isBusy: Boolean,
    onUpdate: (triggerHint: String, lineText: String) -> Unit,
    onPlayOrStop: () -> Unit,
    onTranscribe: () -> Unit,
    onGenerateSingle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val triggerText = entry?.triggerHint.orEmpty()
    val lineText = entry?.lineText.orEmpty()
    val maxChars = AiVoiceClient.maxSuggestedChars(sample.durationSec)

    GlassCard(
        containerColor = WtmColors.BgDark,
        borderColor = when {
            !entry?.lastError.isNullOrBlank() -> WtmColors.AlertCrimson.copy(alpha = 0.55f)
            lineText.isNotBlank() -> WtmColors.SignalGreen.copy(alpha = 0.4f)
            else -> WtmColors.BorderSubtle
        },
        shape = ObsidianShapes.CardMedium,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(WtmSpacing.md),
            verticalArrangement = Arrangement.spacedBy(WtmSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(WtmSpacing.xs)
                ) {
                    Text(
                        text = "#${"%03d".format(sample.index + 1)}",
                        style = WtmTextStyles.PathMono,
                        fontWeight = FontWeight.Bold,
                        color = WtmColors.ElectricCyan
                    )
                    Text(
                        text = sample.name,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = WtmColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Text(
                    text = "${formatDuration(sample.durationSec)} · 建议≤${maxChars}字",
                    style = WtmTextStyles.CompactLabel,
                    color = WtmColors.TextMuted
                )
            }

            OutlinedTextField(
                value = triggerText,
                onValueChange = { onUpdate(it, lineText) },
                label = { Text("触发说明 / 原版台词") },
                singleLine = true,
                shape = ObsidianShapes.InputField,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = lineText,
                onValueChange = { onUpdate(triggerText, it) },
                label = { Text("待配音新台词") },
                minLines = 1,
                maxLines = 3,
                shape = ObsidianShapes.InputField,
                modifier = Modifier.fillMaxWidth()
            )
            val lastErr = entry?.lastError
            if (!lastErr.isNullOrBlank()) {
                Text(
                    text = lastErr,
                    style = MaterialTheme.typography.bodySmall,
                    color = WtmColors.AlertCrimson
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(WtmSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onPlayOrStop,
                    enabled = canPreview,
                    contentPadding = PaddingValues(horizontal = WtmSpacing.sm, vertical = 0.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(if (isPlaying) "停止" else "试听", style = WtmTextStyles.CompactLabel)
                }
                TextButton(
                    onClick = onTranscribe,
                    enabled = canTranscribe && !isBusy,
                    contentPadding = PaddingValues(horizontal = WtmSpacing.sm, vertical = 0.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(2.dp))
                    Text("识别原词", style = WtmTextStyles.CompactLabel)
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = onGenerateSingle,
                    enabled = canGenerate && !isBusy,
                    contentPadding = PaddingValues(horizontal = WtmSpacing.sm, vertical = 0.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(if (isBusy) "处理中..." else "AI 生成此条", style = WtmTextStyles.CompactLabel)
                }
            }
        }
    }
}
