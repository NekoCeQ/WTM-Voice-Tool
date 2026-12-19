package com.wtmt.voicechanger.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wtmt.voicechanger.data.GameSoundItem
import com.wtmt.voicechanger.fmod.Fsb5SampleInfo
import com.wtmt.voicechanger.storage.GameFileEntry
import com.wtmt.voicechanger.studio.ai.AiVoiceClient
import com.wtmt.voicechanger.studio.ai.AiVoiceConfig
import com.wtmt.voicechanger.studio.ai.ScriptSlotEntry
import com.wtmt.voicechanger.ui.AiVoiceUiState
import com.wtmt.voicechanger.ui.StudioState
import com.wtmt.voicechanger.ui.components.EmptyStateCard
import com.wtmt.voicechanger.ui.components.GlassCard
import com.wtmt.voicechanger.ui.components.NonDraggableBottomSheetDialog
import com.wtmt.voicechanger.ui.components.ObsidianGradientButton
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.formatDuration
import com.wtmt.voicechanger.ui.components.formatFileSize
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import com.wtmt.voicechanger.ui.theme.WtmSpacing
import com.wtmt.voicechanger.ui.theme.WtmTextStyles
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AiVoiceScreen(
    studioState: StudioState,
    aiState: AiVoiceUiState,
    gameFiles: List<GameSoundItem>,
    onPickLocalBank: () -> Unit,
    onOpenGameBank: (GameFileEntry) -> Unit,
    onSelectBlock: (Int) -> Unit,
    onResumeDraft: () -> Unit,
    onDiscardDraft: () -> Unit,
    onOpenStudioForRepack: () -> Unit,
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
    var showCrewBankPicker by remember { mutableStateOf(false) }

    val crewGameBanks = remember(gameFiles) {
        gameFiles.filter { item ->
            val name = item.entry.name.lowercase()
            name.endsWith(".bank") && !AiVoiceClient.isSfxBankName(item.entry.relativePath)
        }
    }

    val draftSummary = studioState.draftSummary
    val isCrewDraft = draftSummary != null &&
        !AiVoiceClient.isSfxBankName(draftSummary.targetBankRelativePath.ifBlank { draftSummary.sourceFileName })

    when {
        studioState.sourceFile == null || studioState.bankInfo == null -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = WtmSpacing.lg, vertical = WtmSpacing.md),
                verticalArrangement = Arrangement.spacedBy(WtmSpacing.lg)
            ) {
                if (draftSummary != null && isCrewDraft) {
                    val timeText = remember(draftSummary.updatedAt) {
                        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(draftSummary.updatedAt))
                    }
                    GlassCard(
                        borderColor = WtmColors.TechYellow.copy(alpha = 0.55f),
                        containerColor = WtmColors.SurfaceElevated
                    ) {
                        Column(
                            modifier = Modifier.padding(WtmSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(WtmSpacing.sm)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(WtmSpacing.sm)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Restore,
                                    contentDescription = null,
                                    tint = WtmColors.TechYellow,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "继续上次草稿",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = WtmColors.TextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusPill(text = timeText, color = WtmColors.TextSecondary)
                            }
                            Text(
                                text = draftSummary.sourceFileName,
                                style = WtmTextStyles.PathMono,
                                color = WtmColors.ElectricCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    if (draftSummary.scriptLineCount > 0) {
                                        append("已写 ${draftSummary.scriptLineCount} 条剧本")
                                    } else {
                                        append("暂无剧本台词")
                                    }
                                    if (draftSummary.replacedCount > 0) {
                                        append(" · 已替换 ${draftSummary.replacedCount} 条音轨")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = WtmColors.TextSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(WtmSpacing.sm)
                            ) {
                                ObsidianGradientButton(
                                    text = "继续编辑",
                                    icon = Icons.Rounded.Restore,
                                    onClick = onResumeDraft,
                                    height = 42.dp,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = onDiscardDraft,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = WtmColors.AlertCrimson),
                                    shape = ObsidianShapes.ButtonCompact
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(WtmSpacing.xs))
                                    Text("丢弃草稿", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                GlassCard(containerColor = WtmColors.SurfaceElevated) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(WtmSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(WtmSpacing.md)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(WtmSpacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = WtmColors.TechYellow,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "AI 剧本与声音克隆制作",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = WtmColors.TextPrimary
                            )
                        }
                        Text(
                            text = "使用你自带的云端 API Key（默认支持硅基流动），根据角色人设为 War Thunder Mobile 车组语音 Bank 批量编写剧本、识别原版台词，并可与「自制工坊」共享同一份草稿直接重打包。",
                            style = MaterialTheme.typography.bodySmall,
                            color = WtmColors.TextSecondary
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(WtmSpacing.xs),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            StatusPill(text = "自带 API Key", color = WtmColors.TextSecondary)
                            StatusPill(text = "仅限车组语音", color = WtmColors.TextSecondary)
                            StatusPill(text = "共享工坊草稿", color = WtmColors.TextSecondary)
                        }
                        ObsidianGradientButton(
                            text = if (crewGameBanks.isNotEmpty()) {
                                "选择游戏原版车组 Bank (${crewGameBanks.size})"
                            } else {
                                "选择游戏原版车组 Bank"
                            },
                            icon = Icons.Rounded.FolderOpen,
                            enabled = crewGameBanks.isNotEmpty(),
                            onClick = { showCrewBankPicker = true },
                            height = 46.dp,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = onPickLocalBank,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = ObsidianShapes.ButtonPrimary
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(WtmSpacing.sm))
                            Text("从手机本地选择 .bank 文件", style = MaterialTheme.typography.labelLarge)
                        }
                        if (crewGameBanks.isEmpty()) {
                            Text(
                                text = "提示：未检测到游戏目录中的车组 Bank（请确认已授权读写权限），也可以直接从手机本地选择车组 .bank 文件。",
                                style = MaterialTheme.typography.bodySmall,
                                color = WtmColors.TextMuted
                            )
                        }
                    }
                }
            }
        }

        studioState.isSfxBank -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = WtmSpacing.lg, vertical = WtmSpacing.md),
                verticalArrangement = Arrangement.spacedBy(WtmSpacing.md)
            ) {
                EmptyStateCard(
                    icon = Icons.Rounded.Lock,
                    iconTint = WtmColors.TechYellow,
                    title = "AI 声音克隆仅适用于车组语音包",
                    subtitle = "当前已打开的「${studioState.sourceFileName.ifBlank { studioState.bankInfo.fileName }}」属于音效或预加载 Bank，请切换为车组语音类 Bank（如 _crew_dialogs_*）。",
                    actionLabel = "切换选择车组 Bank",
                    actionIcon = Icons.Rounded.SwapHoriz,
                    primaryAction = true,
                    onActionClick = {
                        if (crewGameBanks.isNotEmpty()) {
                            showCrewBankPicker = true
                        } else {
                            onPickLocalBank()
                        }
                    }
                )
                OutlinedButton(
                    onClick = onPickLocalBank,
                    modifier = Modifier.fillMaxWidth(),
                    shape = ObsidianShapes.ButtonPrimary
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(WtmSpacing.sm))
                    Text("从本地选择车组 .bank 文件", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        !aiState.config.complianceAccepted -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = WtmSpacing.lg, vertical = WtmSpacing.md),
                verticalArrangement = Arrangement.spacedBy(WtmSpacing.lg)
            ) {
                GlassCard(containerColor = WtmColors.SurfaceElevated) {
                    Column(
                        modifier = Modifier.padding(WtmSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(WtmSpacing.md)
                    ) {
                        Text(
                            text = "AI 剧本与声音克隆合规提示",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = WtmColors.TextPrimary
                        )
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
                        ObsidianGradientButton(
                            text = "我已了解并同意",
                            onClick = onAcceptCompliance,
                            height = 46.dp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        else -> {
            val bankInfo = studioState.bankInfo
            val block = studioState.activeBlock
            val samples = block?.samples.orEmpty()
            val blockEntries = aiState.script.blockEntries(studioState.selectedBlockIndex)
            val config = aiState.config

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

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = WtmSpacing.lg, vertical = WtmSpacing.md),
                verticalArrangement = Arrangement.spacedBy(WtmSpacing.md)
            ) {
                // Active crew bank header & quick navigation
                item(key = "ai_bank_header") {
                    GlassCard(containerColor = WtmColors.SurfaceElevated) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(WtmSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(WtmSpacing.sm)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = studioState.sourceFileName.ifBlank { bankInfo.fileName },
                                        style = WtmTextStyles.PathMono,
                                        fontWeight = FontWeight.Bold,
                                        color = WtmColors.TechYellow,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${formatFileSize(bankInfo.fileSize)} · FSB #${studioState.selectedBlockIndex + 1} · ${samples.size} 条槽位",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WtmColors.TextSecondary
                                    )
                                }
                                StatusPill(
                                    text = "已写 $writtenCount/${samples.size}",
                                    color = if (writtenCount > 0) WtmColors.SignalGreen else WtmColors.TextSecondary
                                )
                            }

                            if (bankInfo.fsb5Blocks.size > 1) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(WtmSpacing.xs)
                                ) {
                                    bankInfo.fsb5Blocks.forEachIndexed { idx, b ->
                                        val scriptCnt = aiState.script.blockEntries(idx)
                                            .values.count { it.lineText.isNotBlank() }
                                        val label = if (scriptCnt > 0) {
                                            "FSB #${idx + 1} (${b.samples.size}条 · 已写$scriptCnt)"
                                        } else {
                                            "FSB #${idx + 1} (${b.samples.size}条)"
                                        }
                                        FilterChip(
                                            selected = idx == studioState.selectedBlockIndex,
                                            onClick = { onSelectBlock(idx) },
                                            shape = ObsidianShapes.Pill,
                                            label = { Text(label, style = WtmTextStyles.CompactLabel) }
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(WtmSpacing.sm)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        if (crewGameBanks.isNotEmpty()) showCrewBankPicker = true
                                        else onPickLocalBank()
                                    },
                                    shape = ObsidianShapes.ButtonCompact,
                                    contentPadding = PaddingValues(horizontal = WtmSpacing.sm, vertical = WtmSpacing.xs),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(WtmSpacing.xs))
                                    Text("切换车组 Bank", style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = onOpenStudioForRepack,
                                    shape = ObsidianShapes.ButtonCompact,
                                    contentPadding = PaddingValues(horizontal = WtmSpacing.sm, vertical = WtmSpacing.xs),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("前往自制工坊打包", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                // Collapsible API config card
                item(key = "ai_api_config") {
                    GlassCard(
                        containerColor = WtmColors.SurfaceElevated,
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
                        containerColor = WtmColors.SurfaceElevated,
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

    if (showCrewBankPicker) {
        NonDraggableBottomSheetDialog(onDismissRequest = { showCrewBankPicker = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = WtmSpacing.md)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = WtmSpacing.lg, end = WtmSpacing.sm, bottom = WtmSpacing.xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "选择车组语音 Bank (${crewGameBanks.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = WtmColors.TextPrimary
                    )
                    IconButton(onClick = { showCrewBankPicker = false }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭",
                            tint = WtmColors.TextSecondary
                        )
                    }
                }
                HorizontalDivider(color = WtmColors.BorderSubtle)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    contentPadding = PaddingValues(WtmSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(WtmSpacing.sm)
                ) {
                    items(crewGameBanks, key = { it.entry.relativePath }) { item ->
                        GlassCard(
                            containerColor = WtmColors.SurfaceDark,
                            shape = ObsidianShapes.CardMedium,
                            modifier = Modifier.clickable {
                                showCrewBankPicker = false
                                onOpenGameBank(item.entry)
                            }
                        ) {
                            Column(modifier = Modifier.padding(WtmSpacing.md)) {
                                Text(
                                    text = item.entry.relativePath,
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WtmColors.TextPrimary
                                )
                                Text(
                                    text = "${formatFileSize(item.entry.size)} · ${item.status.label}",
                                    style = WtmTextStyles.CompactLabel,
                                    color = WtmColors.TextSecondary
                                )
                            }
                        }
                    }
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
        containerColor = WtmColors.SurfaceElevated,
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
