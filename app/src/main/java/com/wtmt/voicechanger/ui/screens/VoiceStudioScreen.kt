package com.wtmt.voicechanger.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtmt.voicechanger.data.GameSoundItem
import com.wtmt.voicechanger.fmod.Fsb5Mode
import com.wtmt.voicechanger.fmod.Fsb5SampleInfo
import com.wtmt.voicechanger.fmod.VolumeBoostPreset
import com.wtmt.voicechanger.storage.GameFileEntry
import com.wtmt.voicechanger.studio.ReplacedSlotAudio
import com.wtmt.voicechanger.ui.StudioState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.wtmt.voicechanger.ui.components.AnimatedAudioWave
import com.wtmt.voicechanger.ui.components.CircularCloseButton
import com.wtmt.voicechanger.ui.components.GlassCard
import com.wtmt.voicechanger.ui.components.NonDraggableBottomSheetDialog
import com.wtmt.voicechanger.ui.components.ObsidianGradientButton
import com.wtmt.voicechanger.ui.components.SheetHeader
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.consumeHorizontalOverscroll
import com.wtmt.voicechanger.ui.components.formatDuration
import com.wtmt.voicechanger.ui.components.formatFileSize
import com.wtmt.voicechanger.ui.components.sheetInnerCardColor
import com.wtmt.voicechanger.ui.components.wtmFilterChipBorder
import com.wtmt.voicechanger.ui.components.wtmFilterChipColors
import com.wtmt.voicechanger.ui.components.wtmOutlinedTextFieldColors
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun VoiceStudioScreen(
    studioState: StudioState,
    gameFiles: List<GameSoundItem>,
    onOpenSettings: () -> Unit,
    onPickLocalBank: () -> Unit,
    onOpenGameBank: (GameFileEntry) -> Unit,
    onSelectBlock: (Int) -> Unit,
    onSetOutputMode: (Fsb5Mode) -> Unit,
    onSetVolumeBoost: (VolumeBoostPreset) -> Unit,
    onSearchChange: (String) -> Unit,
    onPlayOrStopSlot: (Fsb5SampleInfo) -> Unit,
    onReplaceSlotRequest: (Int) -> Unit,
    onRemoveSlotReplacement: (Int) -> Unit,
    onExportSlotWav: (Fsb5SampleInfo) -> Unit,
    onBatchReplaceFolder: () -> Unit,
    onClearReplacements: () -> Unit,
    onCloseBank: () -> Unit,
    onResumeDraft: () -> Unit,
    onDiscardDraft: () -> Unit,
    onRepackAndSave: (String, String) -> Unit,
    topContentPadding: Dp = 0.dp,
    bottomContentPadding: Dp = 0.dp,
    isPageActive: Boolean = true,
    topBarCollapsePx: Float = 0f,
    onTopScrollOffsetChanged: (Float) -> Unit = {}
) {
    var showGameBankSheet by remember { mutableStateOf(false) }
    var showRepackSheet by remember { mutableStateOf(false) }

    val gameBankItems = remember(gameFiles) {
        gameFiles.filter { it.entry.name.lowercase().endsWith(".bank") }
    }

    if (studioState.sourceFile == null || studioState.bankInfo == null) {
        val scrollState = rememberScrollState()
        LaunchedEffect(scrollState, isPageActive, topBarCollapsePx) {
            if (!isPageActive || topBarCollapsePx <= 0f) return@LaunchedEffect
            snapshotFlow {
                scrollState.value.toFloat().coerceIn(0f, topBarCollapsePx)
            }
                .distinctUntilChanged()
                .collect { onTopScrollOffsetChanged(it) }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(start = 16.dp, end = 16.dp, top = topContentPadding + 10.dp, bottom = bottomContentPadding + 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val draftSummary = studioState.draftSummary
            if (draftSummary != null) {
                val timeText = remember(draftSummary.updatedAt) {
                    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(draftSummary.updatedAt))
                }
                GlassCard(
                    borderColor = WtmColors.BorderGlass,
                    containerColor = WtmColors.SurfaceElevated
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Restore,
                                contentDescription = null,
                                tint = WtmColors.TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "继续上次草稿",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(text = timeText, color = WtmColors.TextSecondary)
                        }
                        Text(
                            text = draftSummary.sourceFileName,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = WtmColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (draftSummary.replacedCount > 0) {
                                "已替换 ${draftSummary.replacedCount} 条音轨（涉及 ${draftSummary.blockCountWithChanges} 个数据块）· 音量：${draftSummary.volumeBoost.shortLabel}"
                            } else {
                                "暂无音轨替换 · 音量：${draftSummary.volumeBoost.shortLabel}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = WtmColors.TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                Spacer(Modifier.width(4.dp))
                                Text("丢弃草稿", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            GlassCard(containerColor = WtmColors.SurfaceElevated) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = WtmColors.TextSecondary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = "FMOD Bank 自制语音工坊",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.TextPrimary
                            )
                            Text(
                                text = "解析槽位 · 在线试听 · 替换音频并重打包",
                                fontSize = 12.sp,
                                color = WtmColors.TextSecondary
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(text = "FADPCM 4:1", color = WtmColors.TextSecondary)
                        StatusPill(text = "PCM16 无损", color = WtmColors.TextSecondary)
                        StatusPill(text = "批量匹配", color = WtmColors.TextSecondary)
                    }

                    Text(
                        text = "• 选择游戏原版或本地 .bank / .assets.bank 作为母版\n" +
                            "• 查看全部槽位名称与时长，支持试听与导出 WAV\n" +
                            "• 用自定义 mp3/wav/ogg/m4a/flac 单条替换或按文件名批量替换文件夹\n" +
                            "• 重打包保留兼容性哈希并直接存入首页语音包库",
                        style = MaterialTheme.typography.bodySmall,
                        color = WtmColors.TextSecondary,
                        lineHeight = 20.sp
                    )

                    ObsidianGradientButton(
                        text = if (gameBankItems.isNotEmpty()) {
                            "从游戏目录选原版 Bank (${gameBankItems.size} 个)"
                        } else {
                            "游戏目录未就绪 · 前往设置授权"
                        },
                        icon = Icons.Rounded.AudioFile,
                        onClick = {
                            if (gameBankItems.isNotEmpty()) {
                                showGameBankSheet = true
                            } else {
                                onOpenSettings()
                            }
                        },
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
                        Spacer(Modifier.width(6.dp))
                        Text("从手机本地选择 .bank / .fsb 文件", fontWeight = FontWeight.SemiBold)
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

        val listState = rememberLazyListState()
        LaunchedEffect(listState, isPageActive, topBarCollapsePx) {
            if (!isPageActive || topBarCollapsePx <= 0f) return@LaunchedEffect
            snapshotFlow {
                if (listState.firstVisibleItemIndex == 0) {
                    listState.firstVisibleItemScrollOffset.toFloat().coerceIn(0f, topBarCollapsePx)
                } else {
                    topBarCollapsePx
                }
            }
                .distinctUntilChanged()
                .collect { onTopScrollOffsetChanged(it) }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = topContentPadding + 10.dp,
                    bottom = if (block != null && block.samples.isNotEmpty()) 10.dp else bottomContentPadding + 12.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(contentType = "studio_controls") {
                    GlassCard(containerColor = WtmColors.SurfaceElevated) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = studioState.sourceFileName.ifBlank { bankInfo.fileName },
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = WtmColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${formatFileSize(bankInfo.fileSize)} · ${bankInfo.summaryLine()}",
                                        fontSize = 12.sp,
                                        color = WtmColors.TextSecondary
                                    )
                                }
                                CircularCloseButton(
                                    onClick = onCloseBank,
                                    contentDescription = "关闭并保留草稿"
                                )
                            }

                            if (bankInfo.fsb5Blocks.size > 1) {
                                Row(
                                    modifier = Modifier
                                        .consumeHorizontalOverscroll()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    bankInfo.fsb5Blocks.forEachIndexed { idx, b ->
                                        val blockModCount = studioState.replacementsByBlock[idx]?.size ?: 0
                                        val chipLabel = if (blockModCount > 0) {
                                            "FSB #${idx + 1} (${b.samples.size}条 · 已改$blockModCount)"
                                        } else {
                                            "FSB #${idx + 1} (${b.samples.size}条)"
                                        }
                                        FilterChip(
                                            selected = idx == studioState.selectedBlockIndex,
                                            onClick = { onSelectBlock(idx) },
                                            shape = ObsidianShapes.Pill,
                                            colors = wtmFilterChipColors(inSheetOrCard = true),
                                            border = wtmFilterChipBorder(selected = idx == studioState.selectedBlockIndex),
                                            label = { Text(chipLabel, fontSize = 11.sp) }
                                        )
                                    }
                                }
                            }

                            if (studioState.isPreloadedBank) {
                                val nonFadpcmMode = block?.takeIf { it.mode != Fsb5Mode.FADPCM }?.mode
                                val accentColor = if (nonFadpcmMode != null) WtmColors.WarningAmber else WtmColors.TextSecondary
                                GlassCard(
                                    borderColor = accentColor.copy(alpha = 0.45f),
                                    containerColor = WtmColors.BgDark,
                                    shape = ObsidianShapes.ButtonCompact
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = if (nonFadpcmMode != null) Icons.Rounded.Warning else Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = if (nonFadpcmMode != null) {
                                                "该文件为游戏预加载音频，当前数据块为 ${nonFadpcmMode.label}；预加载 Bank 仅支持对 FADPCM 数据块原位替换，请切换至 FADPCM 数据块后再打包。"
                                            } else {
                                                "该文件为游戏预加载音频，重打包将自动启用原位等长替换（文件大小与全部偏移保持不变，输出锁定为 FADPCM；单条音频超长将自动裁剪并末尾淡出）。"
                                            },
                                            fontSize = 11.sp,
                                            color = WtmColors.TextSecondary,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }
                            }

                            if (block != null && !block.mode.canDecodeToPcm) {
                                val isVorbis = block.mode.canRebuildToOgg
                                GlassCard(
                                    borderColor = if (isVorbis) {
                                        WtmColors.BorderSubtle
                                    } else {
                                        WtmColors.WarningAmber.copy(alpha = 0.45f)
                                    },
                                    containerColor = WtmColors.BgDark,
                                    shape = ObsidianShapes.ButtonCompact
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = if (isVorbis) Icons.Rounded.GraphicEq else Icons.Rounded.Warning,
                                            contentDescription = null,
                                            tint = if (isVorbis) WtmColors.TextSecondary else WtmColors.WarningAmber,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = if (isVorbis) {
                                                "该 Bank 为 FMOD Vorbis 编码：已内置码本重建引擎，支持全部槽位直接试听与导出 WAV；重打包为 FADPCM/PCM16 时未替换槽位也会自动解码保留原声。"
                                            } else {
                                                "该原版 Bank 为 ${block.mode.label} 编码：可解析槽位名并重打包为 FADPCM/PCM16（未替换槽位将填充静音）。若原版为 FADPCM/PCM/Vorbis，支持保留原声增量替换。"
                                            },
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
                                    shape = ObsidianShapes.ButtonCompact
                                ) {
                                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("文件夹批量匹配", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                if (studioState.replacements.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = onClearReplacements,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        shape = ObsidianShapes.ButtonCompact
                                    ) {
                                        Text("清空(${studioState.replacements.size})", fontSize = 12.sp)
                                    }
                                }
                            }
                            Text(
                                text = "提示：批量匹配按文件名匹配槽位名或三位编号（如 001.wav / track_001.mp3）。",
                                fontSize = 11.sp,
                                color = WtmColors.TextMuted
                            )
                        }
                    }
                }

                if (block != null && block.samples.isNotEmpty()) {
                    item(contentType = "studio_search") {
                        OutlinedTextField(
                            value = studioState.searchQuery,
                            onValueChange = onSearchChange,
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("搜索槽位名称或编号...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (studioState.searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchChange("") }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "清空搜索")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = ObsidianShapes.InputField,
                            colors = wtmOutlinedTextFieldColors(WtmColors.SurfaceDark)
                        )
                    }

                    items(filteredSamples, key = { it.index }, contentType = { "studio_sample" }) { sample ->
                        StudioSampleRow(
                            sample = sample,
                            canDecodeOriginal = block.mode.canPreviewAudio,
                            canExportWav = block.mode.canExportWav,
                            replacement = studioState.replacements[sample.index],
                            isPlaying = studioState.playingSlotIndex == sample.index,
                            isDecoding = studioState.decodingSlotIndex == sample.index,
                            onPlayToggle = { onPlayOrStopSlot(sample) },
                            onReplace = { onReplaceSlotRequest(sample.index) },
                            onUndo = { onRemoveSlotReplacement(sample.index) },
                            onExportWav = { onExportSlotWav(sample) },
                            modifier = Modifier.animateItem()
                        )
                    }
                } else {
                    item(contentType = "studio_empty") {
                        GlassCard {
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
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomContentPadding + 8.dp),
                    shape = ObsidianShapes.CardMedium,
                    color = WtmColors.SurfaceElevated,
                    border = BorderStroke(1.dp, WtmColors.BorderGlass),
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .consumeHorizontalOverscroll()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = studioState.outputMode == Fsb5Mode.FADPCM,
                                onClick = { onSetOutputMode(Fsb5Mode.FADPCM) },
                                shape = ObsidianShapes.Pill,
                                colors = wtmFilterChipColors(inSheetOrCard = true),
                                border = wtmFilterChipBorder(selected = studioState.outputMode == Fsb5Mode.FADPCM),
                                label = { Text("FADPCM", fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
                            )
                            FilterChip(
                                selected = studioState.outputMode == Fsb5Mode.PCM16,
                                enabled = !studioState.isPreloadedBank,
                                onClick = { onSetOutputMode(Fsb5Mode.PCM16) },
                                shape = ObsidianShapes.Pill,
                                colors = wtmFilterChipColors(inSheetOrCard = true),
                                border = wtmFilterChipBorder(
                                    selected = studioState.outputMode == Fsb5Mode.PCM16,
                                    enabled = !studioState.isPreloadedBank
                                ),
                                label = {
                                    Text(
                                        text = if (studioState.isPreloadedBank) "PCM16 (已锁定)" else "PCM16",
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            )
                        }
                        ObsidianGradientButton(
                            text = if (studioState.totalReplacedAcrossBlocks > 0) {
                                "重打包 (${studioState.totalReplacedAcrossBlocks})"
                            } else {
                                "重打包 / 增强"
                            },
                            onClick = { showRepackSheet = true },
                            enabled = block.samples.isNotEmpty() || studioState.totalReplacedAcrossBlocks > 0,
                            height = 40.dp
                        )
                    }
                }
            }
        }
    }

    if (showGameBankSheet) {
        var bankSearchQuery by remember { mutableStateOf("") }
        var bankCategoryFilter by remember { mutableStateOf(0) } // 0=全部 1=车组语音 2=音效与引擎
        val filteredGameBanks = remember(gameBankItems, bankSearchQuery, bankCategoryFilter) {
            val q = bankSearchQuery.trim().lowercase()
            gameBankItems.filter { item ->
                val low = item.entry.relativePath.lowercase()
                val matchCat = when (bankCategoryFilter) {
                    1 -> low.contains("crew") || low.contains("dialog") || low.contains("radio") || low.contains("voice")
                    2 -> low.contains("cannon") || low.contains("weapon") || low.contains("gun") ||
                        low.contains("engine") || low.contains("explosion") || low.contains("sfx") ||
                        low.contains("tank") || low.contains("aircraft") || low.contains("mobile_base")
                    else -> true
                }
                val matchQuery = q.isEmpty() || low.contains(q)
                matchCat && matchQuery
            }
        }
        NonDraggableBottomSheetDialog(
            onDismissRequest = { showGameBankSheet = false },
            heightFraction = 0.80f
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp)
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SheetHeader(
                    title = "选择游戏原版 Bank (${filteredGameBanks.size}/${gameBankItems.size})",
                    onClose = { showGameBankSheet = false }
                )
                OutlinedTextField(
                    value = bankSearchQuery,
                    onValueChange = { bankSearchQuery = it },
                    placeholder = { Text("搜索文件名或路径...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (bankSearchQuery.isNotEmpty()) {
                            IconButton(onClick = { bankSearchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "清空搜索")
                            }
                        }
                    },
                    singleLine = true,
                    shape = ObsidianShapes.InputField,
                    colors = wtmOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .consumeHorizontalOverscroll()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = bankCategoryFilter == 0,
                        onClick = { bankCategoryFilter = 0 },
                        shape = ObsidianShapes.Pill,
                        colors = wtmFilterChipColors(inSheetOrCard = true),
                        border = wtmFilterChipBorder(selected = bankCategoryFilter == 0),
                        label = { Text("全部", fontSize = 11.5.sp) }
                    )
                    FilterChip(
                        selected = bankCategoryFilter == 1,
                        onClick = { bankCategoryFilter = 1 },
                        shape = ObsidianShapes.Pill,
                        colors = wtmFilterChipColors(inSheetOrCard = true),
                        border = wtmFilterChipBorder(selected = bankCategoryFilter == 1),
                        label = { Text("车组语音", fontSize = 11.5.sp) }
                    )
                    FilterChip(
                        selected = bankCategoryFilter == 2,
                        onClick = { bankCategoryFilter = 2 },
                        shape = ObsidianShapes.Pill,
                        colors = wtmFilterChipColors(inSheetOrCard = true),
                        border = wtmFilterChipBorder(selected = bankCategoryFilter == 2),
                        label = { Text("音效与引擎", fontSize = 11.5.sp) }
                    )
                }
                if (filteredGameBanks.isEmpty()) {
                    GlassCard(
                        containerColor = sheetInnerCardColor(),
                        shape = ObsidianShapes.CardMedium
                    ) {
                        Text(
                            text = if (bankSearchQuery.isBlank() && bankCategoryFilter == 0) {
                                "未检测到游戏目录中的 .bank 文件，请先在「设置」完成目录授权。"
                            } else {
                                "未找到匹配的 .bank 文件，请尝试清空关键词或切换筛选。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = WtmColors.TextSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredGameBanks, key = { it.entry.relativePath }, contentType = { "studio_game_bank" }) { item ->
                            GlassCard(
                                containerColor = sheetInnerCardColor(),
                                shape = ObsidianShapes.CardMedium,
                                onClick = {
                                    showGameBankSheet = false
                                    onOpenGameBank(item.entry)
                                }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = item.entry.relativePath,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = WtmColors.TextPrimary
                                    )
                                    Text(
                                        text = "${formatFileSize(item.entry.size)} · ${item.status.label}",
                                        fontSize = 11.5.sp,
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

    if (showRepackSheet && studioState.bankInfo != null) {
        val displayBankName = studioState.sourceFileName.ifBlank { studioState.bankInfo.fileName }
        var packName by remember(displayBankName) {
            mutableStateOf("自制_${displayBankName.substringBeforeLast('.')}")
        }
        var targetRel by remember(studioState.targetBankRelativePath) {
            mutableStateOf(studioState.targetBankRelativePath.ifBlank { displayBankName })
        }
        NonDraggableBottomSheetDialog(
            onDismissRequest = { showRepackSheet = false },
            heightFraction = 0.84f
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SheetHeader(
                    title = "打包自定义语音包",
                    onClose = { showRepackSheet = false }
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val editedBlockCount = studioState.replacementsByBlock.count { it.value.isNotEmpty() }
                    Text(
                        text = buildString {
                            if (editedBlockCount > 1) {
                                append("覆盖 $editedBlockCount 个音频块 · ")
                            } else if (studioState.bankInfo.fsb5Blocks.size > 1 && studioState.volumeBoost.isActive) {
                                append("覆盖全部兼容音频块 · ")
                            }
                            append("输出格式：${studioState.outputMode.label} · 替换 ${studioState.totalReplacedAcrossBlocks} 条语音 · 音量：${studioState.volumeBoost.shortLabel}")
                            if (studioState.isPreloadedBank) append(" · 原位等长")
                        },
                        fontSize = 12.sp,
                        color = WtmColors.TextSecondary
                    )
                    if (studioState.isPreloadedBank) {
                        Text(
                            text = "提示：若开启音量增强，未替换的非大厅 UI 槽位也会原地应用增益并保持偏移不变；关闭音量增强则未替换槽位原样保留。",
                            style = MaterialTheme.typography.bodySmall,
                            color = WtmColors.TextSecondary
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "全局音量增益（可选，自带软限幅防破音）",
                            fontSize = 11.5.sp,
                            color = WtmColors.TextSecondary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .consumeHorizontalOverscroll()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VolumeBoostPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = studioState.volumeBoost == preset,
                                    onClick = { onSetVolumeBoost(preset) },
                                    shape = ObsidianShapes.Pill,
                                    colors = wtmFilterChipColors(inSheetOrCard = true),
                                    border = wtmFilterChipBorder(selected = studioState.volumeBoost == preset),
                                    label = { Text(preset.shortLabel, fontSize = 11.5.sp) }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = packName,
                        onValueChange = { packName = it },
                        label = { Text("语音包名称") },
                        singleLine = true,
                        shape = ObsidianShapes.InputField,
                        colors = wtmOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = targetRel,
                        onValueChange = { targetRel = it },
                        label = { Text("目标 Bank 路径 (位于 files/sound/)") },
                        singleLine = true,
                        shape = ObsidianShapes.InputField,
                        colors = wtmOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                ObsidianGradientButton(
                    text = "开始打包并存入首页",
                    enabled = studioState.totalReplacedAcrossBlocks > 0 || studioState.volumeBoost.isActive,
                    onClick = {
                        showRepackSheet = false
                        onRepackAndSave(packName, targetRel)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun StudioSampleRow(
    sample: Fsb5SampleInfo,
    canDecodeOriginal: Boolean,
    canExportWav: Boolean,
    replacement: ReplacedSlotAudio?,
    isPlaying: Boolean,
    isDecoding: Boolean = false,
    onPlayToggle: () -> Unit,
    onReplace: () -> Unit,
    onUndo: () -> Unit,
    onExportWav: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isReplaced = replacement != null

    GlassCard(
        borderColor = when {
            isPlaying -> WtmColors.TechYellow.copy(alpha = 0.7f)
            isReplaced -> WtmColors.SignalGreen.copy(alpha = 0.6f)
            else -> WtmColors.BorderSubtle
        },
        shape = ObsidianShapes.CardMedium,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPlayToggle,
                enabled = isDecoding || isReplaced || canDecodeOriginal,
                modifier = Modifier.size(36.dp)
            ) {
                if (isDecoding) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = WtmColors.TechYellow
                    )
                } else {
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
                        fontWeight = FontWeight.SemiBold,
                        color = WtmColors.TextSecondary
                    )
                    Text(
                        text = sample.name,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WtmColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isDecoding) {
                        StatusPill(text = "解码中", color = WtmColors.TechYellow)
                    } else if (isPlaying) {
                        AnimatedAudioWave(color = WtmColors.TechYellow, isActive = true)
                    } else if (isReplaced) {
                        StatusPill(text = "已替换", color = WtmColors.SignalGreen)
                    }
                }
                Text(
                    text = if (replacement != null) {
                        "新音频：${replacement.sourceFileName} (${formatDuration(replacement.durationSec)})"
                    } else {
                        "${sample.sampleRate}Hz · ${sample.channels}ch · ${formatDuration(sample.durationSec)}"
                    },
                    fontSize = 11.sp,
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
                        Icon(Icons.Rounded.Download, contentDescription = "导出 WAV", tint = WtmColors.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
                IconButton(onClick = onReplace, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = "替换音频", tint = WtmColors.TechYellow, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}
