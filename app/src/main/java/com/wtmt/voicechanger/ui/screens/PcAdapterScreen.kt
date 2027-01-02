package com.wtmt.voicechanger.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtmt.voicechanger.adapter.BankMappingItem
import com.wtmt.voicechanger.adapter.LanguageTarget
import com.wtmt.voicechanger.adapter.MatchConfidence
import com.wtmt.voicechanger.adapter.PcAdaptSession
import com.wtmt.voicechanger.adapter.PcVoicePackAdapter
import com.wtmt.voicechanger.data.PackContentDetector
import com.wtmt.voicechanger.fmod.VolumeBoostPreset
import com.wtmt.voicechanger.ui.components.CircularCloseButton
import com.wtmt.voicechanger.ui.components.GlassCard
import com.wtmt.voicechanger.ui.components.NonDraggableBottomSheetDialog
import com.wtmt.voicechanger.ui.components.ObsidianGradientButton
import com.wtmt.voicechanger.ui.components.PackCategoryIndicatorRow
import com.wtmt.voicechanger.ui.components.SheetHeader
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.consumeHorizontalOverscroll
import com.wtmt.voicechanger.ui.components.formatFileSize
import com.wtmt.voicechanger.ui.components.sheetInnerCardColor
import com.wtmt.voicechanger.ui.components.wtmFilterChipBorder
import com.wtmt.voicechanger.ui.components.wtmFilterChipColors
import com.wtmt.voicechanger.ui.components.wtmOutlinedTextFieldColors
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PcAdapterScreen(
    session: PcAdaptSession?,
    isStorageReady: Boolean,
    onOpenSettings: () -> Unit,
    onPickPcZip: () -> Unit,
    onPickPcFolder: () -> Unit,
    onChangeLanguageTarget: (LanguageTarget) -> Unit,
    onChangeVolumeBoost: (VolumeBoostPreset) -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit,
    onUpdateTargetPath: (String, String) -> Boolean,
    onClearSession: () -> Unit,
    onDirectImportAsMobile: () -> Unit,
    onBuildPack: (String, String) -> Unit,
    suggestedAuthor: String? = null,
    topContentPadding: Dp = 0.dp,
    bottomContentPadding: Dp = 0.dp,
    isPageActive: Boolean = true,
    topBarCollapsePx: Float = 0f,
    onTopScrollOffsetChanged: (Float) -> Unit = {}
) {
    var editingMappingItem by remember { mutableStateOf<BankMappingItem?>(null) }
    var showBuildSheet by remember { mutableStateOf(false) }
    var showHowItWorks by remember { mutableStateOf(false) }
    var dismissedMobileHintSessionKey by rememberSaveable { mutableStateOf<String?>(null) }
    var mappingFilter by remember(session?.stagingDir?.absolutePath) { mutableStateOf(0) } // 0=全部 1=已启用 2=未匹配

    if (session == null) {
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
                            Icons.Rounded.AutoFixHigh,
                            contentDescription = null,
                            tint = WtmColors.TextSecondary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = "PC 端游语音包一键转手游",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.TextPrimary
                            )
                            Text(
                                text = "自动对齐手机真实目录与语言槽位",
                                fontSize = 12.sp,
                                color = WtmColors.TextSecondary
                            )
                        }
                    }

                    Text(
                        text = "读取手机原版音频模板，免转码无损移植匹配音轨，并支持将外语端游包重映射至中文槽位。",
                        style = MaterialTheme.typography.bodySmall,
                        color = WtmColors.TextSecondary,
                        lineHeight = 19.sp
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HorizontalDivider(thickness = 0.5.dp, color = WtmColors.BorderSubtle)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ObsidianShapes.ButtonCompact)
                                .clickable { showHowItWorks = !showHowItWorks }
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "工作原理与步骤说明",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = WtmColors.TextPrimary
                            )
                            val howItWorksArrowRotation by animateFloatAsState(
                                targetValue = if (showHowItWorks) 180f else 0f,
                                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                label = "pc_how_it_works_arrow_rot"
                            )
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = WtmColors.TextSecondary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .graphicsLayer { rotationZ = howItWorksArrowRotation }
                            )
                        }
                        AnimatedVisibility(visible = showHowItWorks) {
                            Text(
                                text = "1. 先在「设置」授予目录权限，工具会自动读取手机原版音频作为模板\n" +
                                    "2. 选择 PC 端游语音包 ZIP 或文件夹，自动匹配手游音频并跳过纯索引文件\n" +
                                    "3. 按音轨名称免转码无损移植全部匹配语音，并保留原版缺失槽位不静音\n" +
                                    "4. 支持强制语言重映射（如把外语端游包一键映射到手游中文 _zh 槽位）",
                                style = MaterialTheme.typography.bodySmall,
                                color = WtmColors.TextSecondary,
                                lineHeight = 20.sp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ObsidianShapes.ButtonCompact)
                            .background(WtmColors.SurfaceHighlight.copy(alpha = if (WtmColors.IsLight) 0.55f else 0.45f))
                            .border(0.5.dp, WtmColors.BorderSubtle, ObsidianShapes.ButtonCompact)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = WtmColors.TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "跨端移植不保证所有端游语音包都完全兼容；如遇缺失或不生效，请在本工具 GitHub Issues 或交流群内反馈，切勿打扰端游语言包原作者。",
                            fontSize = 11.5.sp,
                            lineHeight = 16.5.sp,
                            color = WtmColors.TextSecondary
                        )
                    }

                    if (!isStorageReady) {
                        GlassCard(
                            borderColor = WtmColors.AlertCrimson.copy(alpha = 0.5f),
                            containerColor = WtmColors.BgDark,
                            shape = ObsidianShapes.CardMedium
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = WtmColors.AlertCrimson,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "尚未授权目录权限，无法读取手机原版模板进行无损移植。",
                                    fontSize = 11.5.sp,
                                    color = WtmColors.TextSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = onOpenSettings,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    shape = ObsidianShapes.Pill
                                ) {
                                    Text("去授权", fontSize = 11.5.sp, color = WtmColors.TechYellow)
                                }
                            }
                        }
                    }

                    ObsidianGradientButton(
                        text = "选择 PC 语音包 ZIP",
                        icon = Icons.Rounded.UploadFile,
                        onClick = onPickPcZip,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedButton(
                        onClick = onPickPcFolder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        shape = ObsidianShapes.ButtonPrimary
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("选择 PC 语音包文件夹", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        return
    }

    val enabledCount = remember(session.items) { session.items.count { it.enabled } }
    val unmatchedCount = remember(session.items) { session.items.count { it.confidence == MatchConfidence.UNMATCHED } }
    val displayedItems = remember(session.items, mappingFilter) {
        if (session.items.size < 8) session.items
        else when (mappingFilter) {
            1 -> session.items.filter { it.enabled }
            2 -> session.items.filter { it.confidence == MatchConfidence.UNMATCHED }
            else -> session.items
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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topContentPadding + 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(contentType = "session_summary") {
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
                                    text = session.sourceName,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WtmColors.TextPrimary
                                )
                                Text(
                                    text = "识别 ${session.items.size} 个 Bank · 已勾选 $enabledCount 个 · 目录参考 ${session.detectedGameBanks.size} 个",
                                    fontSize = 12.sp,
                                    color = WtmColors.TextSecondary
                                )
                                if (session.detectedGameBanks.isEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "未读取到手机游戏目录，需先授权权限以启用原版模板无损移植",
                                            fontSize = 11.5.sp,
                                            color = WtmColors.AlertCrimson,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedButton(
                                            onClick = onOpenSettings,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            shape = ObsidianShapes.Pill
                                        ) {
                                            Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(13.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("去授权", fontSize = 11.5.sp)
                                        }
                                    }
                                }
                            }
                            CircularCloseButton(
                                onClick = onClearSession,
                                contentDescription = "关闭"
                            )
                        }

                        val coveredSummary = remember(session.items) {
                            PcVoicePackAdapter.summarizeCoveredLanguages(session.items)
                        }
                        val detectedCategories = remember(session.items) {
                            val activePaths = session.items
                                .filter { it.enabled && (it.bankInfo == null || it.bankInfo.totalSubsounds > 0) }
                                .flatMap { item ->
                                    val targets = if (item.confidence == MatchConfidence.POOLED_SFX) {
                                        item.targetRelativePath.split(" / ").map { it.trim() }
                                    } else {
                                        listOf(item.targetRelativePath)
                                    }
                                    targets + item.sourceRelativePath
                                }
                                .filter { it.isNotBlank() }
                            PackContentDetector.detectFromPaths(activePaths)
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "识别到语音/音效模块",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WtmColors.TextPrimary
                                )
                                Text(
                                    text = PackContentDetector.formatSummary(detectedCategories) ?: "未命中",
                                    fontSize = 11.sp,
                                    color = WtmColors.TextSecondary
                                )
                            }
                            PackCategoryIndicatorRow(categories = detectedCategories)
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "当前将覆盖语言 (${coveredSummary.languages.size} 种)",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WtmColors.TextPrimary
                                )
                                if (coveredSummary.nonLanguageFileCount > 0) {
                                    Text(
                                        text = "另含 ${coveredSummary.nonLanguageFileCount} 个通用/音效文件",
                                        fontSize = 11.sp,
                                        color = WtmColors.TextSecondary
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .consumeHorizontalOverscroll()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (coveredSummary.languages.isEmpty() && coveredSummary.nonLanguageFileCount == 0) {
                                    StatusPill(text = "尚未勾选任何有效文件", color = WtmColors.TextMuted)
                                } else {
                                    coveredSummary.languages.forEach { lang ->
                                        val pillColor = when {
                                            !lang.supportedByMobile -> WtmColors.AlertCrimson
                                            lang.canonicalCode == "zh" -> WtmColors.SignalGreen
                                            else -> WtmColors.ElectricCyan
                                        }
                                        StatusPill(
                                            text = lang.chipLabel,
                                            color = pillColor
                                        )
                                    }
                                    if (coveredSummary.nonLanguageFileCount > 0 && coveredSummary.languages.isEmpty()) {
                                        StatusPill(
                                            text = "仅通用/非语种文件 (${coveredSummary.nonLanguageFileCount})",
                                            color = WtmColors.WarningAmber
                                        )
                                    }
                                }
                            }
                            if (coveredSummary.languages.isNotEmpty()) {
                                Text(
                                    text = "游戏内设置提示：覆盖哪个语言就在游戏里改对应成员组国籍（如德语改德语成员组），声音选「默认男声 1」。",
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    color = WtmColors.TextSecondary
                                )
                            }
                            if (coveredSummary.unsupportedMobileLanguages.isNotEmpty()) {
                                Text(
                                    text = "注意：手游成员组当前仅支持中/英/俄/德/日/法 6 种语言，标红语种在游戏中可能无法触发。",
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    color = WtmColors.AlertCrimson
                                )
                            } else if (session.languageTarget == LanguageTarget.AUTO_MATCH &&
                                coveredSummary.languages.isNotEmpty() &&
                                !coveredSummary.coversChinese
                            ) {
                                Text(
                                    text = "提示：当前勾选结果未覆盖中文 (_zh)；如手游车组语音设为中文，请点击下方「强制映射中文 (_zh)」。",
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    color = WtmColors.WarningAmber
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "目标手游成员组语言（手游当前支持中/英/俄/德/日/法 6 种语言）",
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
                                LanguageTarget.entries.forEach { target ->
                                    FilterChip(
                                        selected = session.languageTarget == target,
                                        onClick = { onChangeLanguageTarget(target) },
                                        shape = ObsidianShapes.Pill,
                                        colors = wtmFilterChipColors(inSheetOrCard = true),
                                        border = wtmFilterChipBorder(selected = session.languageTarget == target),
                                        label = { Text(target.label, fontSize = 11.5.sp) }
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "音量增益（原音量秒级无损移植；选增强档位则重编码为 FADPCM 并防破音）",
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
                                        selected = session.volumeBoost == preset,
                                        onClick = { onChangeVolumeBoost(preset) },
                                        shape = ObsidianShapes.Pill,
                                        colors = wtmFilterChipColors(inSheetOrCard = true),
                                        border = wtmFilterChipBorder(selected = session.volumeBoost == preset),
                                        label = {
                                            Text(
                                                text = if (preset == VolumeBoostPreset.ORIGINAL) "原音量 (最快)" else preset.shortLabel,
                                                fontSize = 11.5.sp
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        session.customEventNotice?.let { notice ->
                            val isResolved = session.eventOverrides != null
                            val tint = if (isResolved) WtmColors.SignalGreen else WtmColors.WarningAmber
                            Surface(
                                shape = ObsidianShapes.ButtonCompact,
                                color = tint.copy(alpha = 0.11f),
                                border = BorderStroke(0.75.dp, tint.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isResolved) Icons.Rounded.AutoFixHigh else Icons.Rounded.Warning,
                                        contentDescription = null,
                                        tint = tint,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = notice,
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.5.sp,
                                        color = WtmColors.TextPrimary
                                    )
                                }
                            }
                        }

                        session.strippedNameTableNotice?.let { notice ->
                            val tint = WtmColors.AlertCrimson
                            Surface(
                                shape = ObsidianShapes.ButtonCompact,
                                color = tint.copy(alpha = 0.11f),
                                border = BorderStroke(0.75.dp, tint.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Warning,
                                        contentDescription = null,
                                        tint = tint,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = notice,
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.5.sp,
                                        color = WtmColors.TextPrimary
                                    )
                                }
                            }
                        }

                        session.pooledSfxNotice?.let { notice ->
                            val tint = WtmColors.TextSecondary
                            Surface(
                                shape = ObsidianShapes.ButtonCompact,
                                color = tint.copy(alpha = 0.11f),
                                border = BorderStroke(0.75.dp, tint.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoFixHigh,
                                        contentDescription = null,
                                        tint = tint,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = notice,
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.5.sp,
                                        color = WtmColors.TextPrimary
                                    )
                                }
                            }
                        }

                        Text(
                            text = "提醒：不保证每一个端游语音包都能成功导入并正常使用，可能出现语音缺失或不生效；跨端移植兼容问题与端游语言包原作者无关，请在本工具 GitHub 仓库或交流群内反馈，切勿打扰端游语言包原作者。",
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = WtmColors.TextMuted
                        )
                    }
                }
            }

            if (session.items.size >= 8) {
                item(contentType = "mapping_filter") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .consumeHorizontalOverscroll()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = mappingFilter == 0,
                            onClick = { mappingFilter = 0 },
                            shape = ObsidianShapes.Pill,
                            colors = wtmFilterChipColors(inSheetOrCard = false),
                            border = wtmFilterChipBorder(selected = mappingFilter == 0),
                            label = { Text("全部 (${session.items.size})", fontSize = 11.5.sp) }
                        )
                        FilterChip(
                            selected = mappingFilter == 1,
                            onClick = { mappingFilter = 1 },
                            shape = ObsidianShapes.Pill,
                            colors = wtmFilterChipColors(inSheetOrCard = false),
                            border = wtmFilterChipBorder(selected = mappingFilter == 1),
                            label = { Text("已启用 ($enabledCount)", fontSize = 11.5.sp) }
                        )
                        FilterChip(
                            selected = mappingFilter == 2,
                            onClick = { mappingFilter = 2 },
                            shape = ObsidianShapes.Pill,
                            colors = wtmFilterChipColors(inSheetOrCard = false),
                            border = wtmFilterChipBorder(selected = mappingFilter == 2),
                            label = { Text("未匹配 ($unmatchedCount)", fontSize = 11.5.sp) }
                        )
                    }
                }
            }

            items(displayedItems, key = { it.id }, contentType = { "mapping_card" }) { item ->
                BankMappingCard(
                    item = item,
                    onToggle = { onToggleEnabled(item.id, it) },
                    onEditTarget = { editingMappingItem = item },
                    modifier = Modifier.animateItem()
                )
            }
        }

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
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "已勾选 $enabledCount / ${session.items.size} 个 Bank",
                    modifier = Modifier.weight(1f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = WtmColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                ObsidianGradientButton(
                    text = "生成手游语音包",
                    onClick = { showBuildSheet = true },
                    enabled = enabledCount > 0,
                    height = 40.dp
                )
            }
        }
    }

    val mobileHint = session.likelyHealthyMobilePackNotice
    val sessionKey = session.stagingDir.absolutePath
    if (!mobileHint.isNullOrBlank() && dismissedMobileHintSessionKey != sessionKey) {
        ModalBottomSheet(
            onDismissRequest = { dismissedMobileHintSessionKey = sessionKey },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = WtmColors.SurfaceElevated,
            shape = ObsidianShapes.SheetTop
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = WtmColors.TextSecondary
                    )
                    Text(
                        text = "检测到已是完好的手游已适配语音包",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = WtmColors.TextPrimary
                    )
                }
                Text(
                    text = mobileHint,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = WtmColors.TextSecondary
                )
                ObsidianGradientButton(
                    text = "直接作为手游包导入（推荐 · 更快）",
                    onClick = {
                        dismissedMobileHintSessionKey = sessionKey
                        onDirectImportAsMobile()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    height = 46.dp
                )
                OutlinedButton(
                    onClick = { dismissedMobileHintSessionKey = sessionKey },
                    modifier = Modifier.fillMaxWidth(),
                    shape = ObsidianShapes.ButtonPrimary
                ) {
                    Text("仍留在 PC 适配继续转换")
                }
            }
        }
    }

    editingMappingItem?.let { item ->
        var targetText by remember(item.id) {
            mutableStateOf(
                if (item.confidence == MatchConfidence.POOLED_SFX) "" else item.targetRelativePath
            )
        }
        NonDraggableBottomSheetDialog(
            onDismissRequest = { editingMappingItem = null },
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
                    title = "指定目标手游文件名",
                    subtitle = "源文件：${item.sourceFile.name}",
                    onClose = { editingMappingItem = null }
                )
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it },
                    label = { Text("目标相对路径 (位于 files/sound/)") },
                    singleLine = true,
                    shape = ObsidianShapes.InputField,
                    colors = wtmOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (session.detectedGameBanks.isNotEmpty()) {
                    val q = targetText.trim().lowercase()
                    val sortedGameBanks = remember(session.detectedGameBanks, q) {
                        if (q.isEmpty()) session.detectedGameBanks
                        else session.detectedGameBanks.sortedByDescending { it.lowercase().contains(q) }
                    }
                    val matchCount = remember(sortedGameBanks, q) {
                        if (q.isEmpty()) 0 else sortedGameBanks.count { it.lowercase().contains(q) }
                    }
                    Text(
                        text = if (q.isNotEmpty() && matchCount > 0) {
                            "或直接点选手机目录中的真实 Bank（已将 $matchCount 个匹配项置顶）："
                        } else {
                            "或直接点选手机目录中的真实 Bank："
                        },
                        fontSize = 12.sp,
                        color = WtmColors.TextSecondary
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(sortedGameBanks, key = { it }, contentType = { "game_bank_option" }) { gb ->
                            val isExact = gb == targetText
                            val isSubMatch = q.isNotEmpty() && gb.lowercase().contains(q)
                            GlassCard(
                                containerColor = when {
                                    isExact -> WtmColors.SurfaceHighlight
                                    isSubMatch -> WtmColors.ElectricCyan.copy(alpha = 0.08f)
                                    else -> sheetInnerCardColor()
                                },
                                borderColor = when {
                                    isExact -> WtmColors.TechYellow.copy(alpha = 0.6f)
                                    isSubMatch -> WtmColors.ElectricCyan.copy(alpha = 0.4f)
                                    else -> WtmColors.BorderSubtle
                                },
                                shape = ObsidianShapes.ButtonCompact,
                                onClick = { targetText = gb }
                            ) {
                                Text(
                                    text = gb,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    color = if (isExact || isSubMatch) WtmColors.TextPrimary else WtmColors.TextSecondary
                                )
                            }
                        }
                    }
                }
                ObsidianGradientButton(
                    text = "确认修改",
                    onClick = {
                        if (onUpdateTargetPath(item.id, targetText)) {
                            editingMappingItem = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showBuildSheet) {
        var packName by remember(session.sourceName) { mutableStateOf("${session.sourceName} (手游适配)") }
        var author by remember(session.sourceName, suggestedAuthor) {
            mutableStateOf(suggestedAuthor?.takeIf { it.isNotBlank() } ?: "PC 端游转换")
        }
        NonDraggableBottomSheetDialog(
            onDismissRequest = { showBuildSheet = false },
            heightFraction = 0.78f
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SheetHeader(
                    title = "保存为手游语音包",
                    onClose = { showBuildSheet = false }
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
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
                        value = author,
                        onValueChange = { author = it },
                        label = { Text("作者 / 来源备注") },
                        singleLine = true,
                        shape = ObsidianShapes.InputField,
                        colors = wtmOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                ObsidianGradientButton(
                    text = "开始生成并加入首页",
                    onClick = {
                        showBuildSheet = false
                        onBuildPack(packName, author)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun BankMappingCard(
    item: BankMappingItem,
    onToggle: (Boolean) -> Unit,
    onEditTarget: () -> Unit,
    modifier: Modifier = Modifier
) {
    val confColor = when (item.confidence) {
        MatchConfidence.EXACT -> WtmColors.SignalGreen
        MatchConfidence.NORMALIZED -> WtmColors.ElectricCyan
        MatchConfidence.LANGUAGE_REMAPPED -> WtmColors.PurpleTag
        MatchConfidence.POOLED_SFX -> WtmColors.ElectricCyan
        MatchConfidence.UNMATCHED -> WtmColors.WarningAmber
    }

    GlassCard(
        borderColor = if (item.enabled) WtmColors.BorderGlass else WtmColors.BorderSubtle,
        shape = ObsidianShapes.CardMedium,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Checkbox(checked = item.enabled, onCheckedChange = onToggle)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = item.sourceRelativePath,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = WtmColors.TextSecondary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(ObsidianShapes.ButtonCompact)
                        .clickable(onClick = onEditTarget)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = WtmColors.TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = item.targetRelativePath,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WtmColors.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = "修改目标名",
                        tint = WtmColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                val targetLang = remember(item.targetRelativePath) {
                    PcVoicePackAdapter.detectLanguageFromFilename(item.targetRelativePath)
                }
                Row(
                    modifier = Modifier
                        .consumeHorizontalOverscroll()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusPill(text = item.confidence.label, color = confColor)
                    if (targetLang != null) {
                        StatusPill(
                            text = targetLang.displayName,
                            color = when {
                                !targetLang.supportedByMobile -> WtmColors.AlertCrimson
                                targetLang.canonicalCode == "zh" -> WtmColors.SignalGreen
                                else -> WtmColors.ElectricCyan
                            }
                        )
                    }
                    StatusPill(
                        text = "${formatFileSize(item.sourceFileSizeBytes)} · ${item.bankInfo?.summaryLine() ?: "未知"}",
                        color = WtmColors.TextSecondary
                    )
                }

                if (item.note.isNotBlank()) {
                    Text(text = item.note, fontSize = 11.sp, color = WtmColors.TextSecondary)
                }
            }
        }
    }
}
