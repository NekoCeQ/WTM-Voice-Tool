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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtmt.voicechanger.data.GameSoundItem
import com.wtmt.voicechanger.fmod.Fsb5Mode
import com.wtmt.voicechanger.fmod.Fsb5SampleInfo
import com.wtmt.voicechanger.storage.GameFileEntry
import com.wtmt.voicechanger.ui.ReplacedSlotAudio
import com.wtmt.voicechanger.ui.StudioState
import com.wtmt.voicechanger.ui.components.AnimatedAudioWave
import com.wtmt.voicechanger.ui.components.HazardStripeBar
import com.wtmt.voicechanger.ui.components.SectionHeader
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.TacticalCard
import com.wtmt.voicechanger.ui.components.formatDuration
import com.wtmt.voicechanger.ui.components.formatFileSize
import com.wtmt.voicechanger.ui.theme.TechShapes
import com.wtmt.voicechanger.ui.theme.WtmColors

@Composable
fun VoiceStudioScreen(
    studioState: StudioState,
    gameFiles: List<GameSoundItem>,
    onPickLocalBank: () -> Unit,
    onOpenGameBank: (GameFileEntry) -> Unit,
    onSelectBlock: (Int) -> Unit,
    onSetOutputMode: (Fsb5Mode) -> Unit,
    onSearchChange: (String) -> Unit,
    onPlayOrStopSlot: (Fsb5SampleInfo) -> Unit,
    onReplaceSlotRequest: (Int) -> Unit,
    onRemoveSlotReplacement: (Int) -> Unit,
    onExportSlotWav: (Fsb5SampleInfo) -> Unit,
    onBatchReplaceFolder: () -> Unit,
    onClearReplacements: () -> Unit,
    onCloseBank: () -> Unit,
    onRepackAndSave: (String, String) -> Unit
) {
    var showGameBankPicker by remember { mutableStateOf(false) }
    var showRepackDialog by remember { mutableStateOf(false) }

    val gameBankItems = remember(gameFiles) {
        gameFiles.filter { it.entry.name.lowercase().endsWith(".bank") }
    }

    if (studioState.sourceFile == null || studioState.bankInfo == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionHeader(
                codeTag = "03",
                title = "自定义语音制作工坊",
                subtitle = "FMOD FSB5 WORKBENCH · 槽位试听 / 自定义音频替换 / 重打包"
            )

            TacticalCard(
                borderColor = WtmColors.TechYellow.copy(alpha = 0.55f),
                containerColor = WtmColors.SurfaceElevated,
                watermarkText = "FSB5"
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HazardStripeBar(stripeColor = WtmColors.TechYellow, height = 5.dp)
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = WtmColors.TechYellow,
                                modifier = Modifier.size(30.dp)
                            )
                            Column {
                                Text(
                                    text = "BINARY BANK SYNTHESIS LAB",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    color = WtmColors.TechYellow
                                )
                                Text(
                                    text = "选择基础 .bank 母版开始制作",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = WtmColors.TextPrimary
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(text = "FADPCM 4:1", color = WtmColors.TechYellow)
                            StatusPill(text = "PCM16 LOSSLESS", color = WtmColors.ElectricCyan)
                            StatusPill(text = "BATCH MATCH", color = WtmColors.SignalGreen)
                        }

                        Text(
                            text = "01. 从游戏目录 (/files/sound/) 或本地加载原版 .bank / .assets.bank 作为母版\n" +
                                "02. 浏览所有语音槽位名称、采样率与时长，支持直接试听与导出 WAV\n" +
                                "03. 单条替换 mp3/wav/ogg/m4a/flac，或按文件名一键批量匹配整个文件夹\n" +
                                "04. 自动重打包为 FADPCM 或 PCM16，保留原版兼容性哈希并存入语音包库",
                            style = MaterialTheme.typography.bodySmall,
                            color = WtmColors.TextSecondary,
                            lineHeight = 20.sp
                        )

                        Button(
                            onClick = { showGameBankPicker = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = TechShapes.ButtonChamfer,
                            enabled = gameBankItems.isNotEmpty()
                        ) {
                            Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (gameBankItems.isNotEmpty()) {
                                    "从游戏目录选择原版 Bank (${gameBankItems.size} 个)"
                                } else {
                                    "游戏目录未扫描（请先在设置中授权）"
                                },
                                fontWeight = FontWeight.Black
                            )
                        }

                        OutlinedButton(
                            onClick = onPickLocalBank,
                            modifier = Modifier.fillMaxWidth(),
                            shape = TechShapes.ButtonChamfer
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("从手机本地选择 .bank / .fsb 文件", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    } else {
        val bankInfo = studioState.bankInfo
        val block = studioState.activeBlock
        val filteredSamples = remember(block, studioState.searchQuery) {
            val q = studioState.searchQuery.trim().lowercase()
            val all = block?.samples.orEmpty()
            if (q.isEmpty()) all
            else all.filter {
                it.name.lowercase().contains(q) || (it.index + 1).toString().contains(q)
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    TacticalCard(
                        borderColor = WtmColors.TechYellow.copy(alpha = 0.55f),
                        containerColor = WtmColors.SurfaceElevated,
                        watermarkText = "LAB"
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            HazardStripeBar(stripeColor = WtmColors.TechYellow, height = 4.dp)
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = bankInfo.fileName,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Black,
                                            color = WtmColors.TechYellow,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${formatFileSize(bankInfo.fileSize)} · ${bankInfo.summaryLine()}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = WtmColors.TextSecondary
                                        )
                                    }
                                    IconButton(onClick = onCloseBank) {
                                        Icon(Icons.Rounded.Close, contentDescription = "关闭模板", tint = WtmColors.TextSecondary)
                                    }
                                }

                                if (bankInfo.fsb5Blocks.size > 1) {
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        bankInfo.fsb5Blocks.forEachIndexed { idx, b ->
                                            FilterChip(
                                                selected = idx == studioState.selectedBlockIndex,
                                                onClick = { onSelectBlock(idx) },
                                                shape = TechShapes.TagChamfer,
                                                label = { Text("FSB #${idx + 1} (${b.samples.size}条)", fontSize = 11.sp) }
                                            )
                                        }
                                    }
                                }

                                if (block != null && !block.mode.canDecodeToPcm) {
                                    TacticalCard(
                                        borderColor = WtmColors.TechYellow.copy(alpha = 0.5f),
                                        containerColor = WtmColors.BgDark,
                                        accentStripeColor = WtmColors.TechYellow,
                                        shape = TechShapes.CardSmall
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Icon(
                                                Icons.Rounded.Warning,
                                                contentDescription = null,
                                                tint = WtmColors.TechYellow,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "该原版 Bank 为 ${block.mode.label} 编码：可解析全部槽位名并重打包为 FADPCM/PCM16；建议批量替换所需槽位（未替换槽位将填充静音）。若原版为 FADPCM/PCM，则支持单条无损增量替换。",
                                                fontSize = 11.sp,
                                                color = WtmColors.TextSecondary,
                                                lineHeight = 16.sp
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onBatchReplaceFolder,
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        shape = TechShapes.ButtonChamfer
                                    ) {
                                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("文件夹批量匹配", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                    if (studioState.replacements.isNotEmpty()) {
                                        OutlinedButton(
                                            onClick = onClearReplacements,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            shape = TechShapes.ButtonChamfer
                                        ) {
                                            Text("清空(${studioState.replacements.size})", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (block != null && block.samples.isNotEmpty()) {
                    item {
                        OutlinedTextField(
                            value = studioState.searchQuery,
                            onValueChange = onSearchChange,
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("搜索槽位名称或编号...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            shape = TechShapes.CardSmall
                        )
                    }

                    items(filteredSamples, key = { it.index }) { sample ->
                        StudioSampleRow(
                            sample = sample,
                            canDecodeOriginal = block.mode.canDecodeToPcm || block.mode.canDirectPlayRaw,
                            canExportWav = block.mode.canDecodeToPcm,
                            replacement = studioState.replacements[sample.index],
                            isPlaying = studioState.playingSlotIndex == sample.index,
                            onPlayToggle = { onPlayOrStopSlot(sample) },
                            onReplace = { onReplaceSlotRequest(sample.index) },
                            onUndo = { onRemoveSlotReplacement(sample.index) },
                            onExportWav = { onExportSlotWav(sample) }
                        )
                    }
                } else {
                    item {
                        TacticalCard {
                            Text(
                                text = "该 Bank 未包含可编辑的 FSB5 音频槽位（可能是纯事件索引 Bank，请选择对应的 *.assets.bank）。",
                                modifier = Modifier.padding(16.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = WtmColors.TextSecondary
                            )
                        }
                    }
                }
            }

            if (block != null && block.samples.isNotEmpty()) {
                HorizontalDivider(color = WtmColors.BorderSubtle)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = studioState.outputMode == Fsb5Mode.FADPCM,
                            onClick = { onSetOutputMode(Fsb5Mode.FADPCM) },
                            shape = TechShapes.TagChamfer,
                            label = { Text("FADPCM", fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
                        )
                        FilterChip(
                            selected = studioState.outputMode == Fsb5Mode.PCM16,
                            onClick = { onSetOutputMode(Fsb5Mode.PCM16) },
                            shape = TechShapes.TagChamfer,
                            label = { Text("PCM16", fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
                        )
                    }
                    Button(
                        onClick = { showRepackDialog = true },
                        enabled = studioState.replacements.isNotEmpty(),
                        shape = TechShapes.ButtonChamfer,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text("重打包 (${studioState.replacements.size})", fontWeight = FontWeight.Black, fontSize = 13.sp)
                    }
                }
            }
        }
    }

    if (showGameBankPicker) {
        AlertDialog(
            onDismissRequest = { showGameBankPicker = false },
            shape = TechShapes.CardChamfer,
            title = { Text("选择游戏原版 Bank", fontWeight = FontWeight.ExtraBold) },
            text = {
                LazyColumn(
                    modifier = Modifier.height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(gameBankItems, key = { it.entry.relativePath }) { item ->
                        TacticalCard(
                            containerColor = WtmColors.SurfaceElevated,
                            accentStripeColor = WtmColors.TechYellow,
                            shape = TechShapes.CardSmall,
                            modifier = Modifier.clickable {
                                showGameBankPicker = false
                                onOpenGameBank(item.entry)
                            }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = item.entry.relativePath,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = WtmColors.TextPrimary
                                )
                                Text(
                                    text = "${formatFileSize(item.entry.size)} · ${item.status.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WtmColors.TextSecondary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showGameBankPicker = false }) { Text("关闭") }
            }
        )
    }

    if (showRepackDialog && studioState.bankInfo != null) {
        var packName by remember(studioState.bankInfo.fileName) {
            mutableStateOf("自制_${studioState.bankInfo.fileName.substringBeforeLast('.')}")
        }
        var targetRel by remember(studioState.targetBankRelativePath) {
            mutableStateOf(studioState.targetBankRelativePath.ifBlank { studioState.bankInfo.fileName })
        }
        AlertDialog(
            onDismissRequest = { showRepackDialog = false },
            shape = TechShapes.CardChamfer,
            title = { Text("打包自定义语音模块", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "CODEC // ${studioState.outputMode.label} · 替换 ${studioState.replacements.size} 条语音",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = WtmColors.ElectricCyan
                    )
                    OutlinedTextField(
                        value = packName,
                        onValueChange = { packName = it },
                        label = { Text("语音包名称") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = targetRel,
                        onValueChange = { targetRel = it },
                        label = { Text("目标 Bank 路径 (位于 files/sound/)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    shape = TechShapes.ButtonChamfer,
                    onClick = {
                        showRepackDialog = false
                        onRepackAndSave(packName, targetRel)
                    }
                ) {
                    Text("开始打包", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRepackDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun StudioSampleRow(
    sample: Fsb5SampleInfo,
    canDecodeOriginal: Boolean,
    canExportWav: Boolean,
    replacement: ReplacedSlotAudio?,
    isPlaying: Boolean,
    onPlayToggle: () -> Unit,
    onReplace: () -> Unit,
    onUndo: () -> Unit,
    onExportWav: () -> Unit
) {
    val isReplaced = replacement != null

    TacticalCard(
        borderColor = when {
            isPlaying -> WtmColors.TechYellow
            isReplaced -> WtmColors.SignalGreen
            else -> WtmColors.BorderSubtle
        },
        accentStripeColor = when {
            isPlaying -> WtmColors.TechYellow
            isReplaced -> WtmColors.SignalGreen
            else -> WtmColors.BorderBright
        },
        shape = TechShapes.CardSmall
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPlayToggle,
                enabled = isReplaced || canDecodeOriginal,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "停止" else "试听",
                    tint = when {
                        isPlaying -> WtmColors.AlertCrimson
                        isReplaced || canDecodeOriginal -> WtmColors.TechYellow
                        else -> WtmColors.TextMuted
                    }
                )
            }

            Spacer(Modifier.width(4.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "#${"%03d".format(sample.index + 1)}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = WtmColors.ElectricCyan
                    )
                    Text(
                        text = sample.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = WtmColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isPlaying) {
                        AnimatedAudioWave(color = WtmColors.TechYellow, isActive = true)
                    } else if (isReplaced) {
                        StatusPill(text = "MOD", color = WtmColors.SignalGreen)
                    }
                }
                Text(
                    text = if (replacement != null) {
                        "NEW // ${replacement.sourceFileName} (${formatDuration(replacement.audio.durationSec)})"
                    } else {
                        "${sample.sampleRate}Hz · ${sample.channels}ch · ${formatDuration(sample.durationSec)}"
                    },
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp,
                    color = if (isReplaced) WtmColors.SignalGreen else WtmColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isReplaced) {
                    IconButton(onClick = onUndo, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Undo, contentDescription = "撤销替换", tint = WtmColors.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                } else if (canExportWav) {
                    IconButton(onClick = onExportWav, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Download, contentDescription = "导出 WAV", tint = WtmColors.ElectricCyan, modifier = Modifier.size(18.dp))
                    }
                }
                IconButton(onClick = onReplace, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = "替换音频", tint = WtmColors.TechYellow, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}
