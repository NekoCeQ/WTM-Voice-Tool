package com.wtmt.voicechanger.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wtmt.voicechanger.adapter.PcVoicePackAdapter
import com.wtmt.voicechanger.data.AppConfig
import com.wtmt.voicechanger.data.BackupManifest
import com.wtmt.voicechanger.data.PackContentDetector
import com.wtmt.voicechanger.data.PackSourceType
import com.wtmt.voicechanger.data.VoicePack
import com.wtmt.voicechanger.data.VoicePackFile
import com.wtmt.voicechanger.fmod.NativeAudioBridge
import com.wtmt.voicechanger.fmod.VolumeBoostPreset
import com.wtmt.voicechanger.service.HotSwapStage
import com.wtmt.voicechanger.service.HotSwapStatus
import com.wtmt.voicechanger.storage.GameFileEntry
import com.wtmt.voicechanger.storage.StorageOverview
import com.wtmt.voicechanger.ui.SmartZipPrompt
import com.wtmt.voicechanger.ui.components.AnimatedAudioWave
import com.wtmt.voicechanger.ui.components.GlassCard
import com.wtmt.voicechanger.ui.components.ObsidianGradientButton
import com.wtmt.voicechanger.ui.components.PackCategoryIndicatorRow
import com.wtmt.voicechanger.ui.components.PulsingStatusDot
import com.wtmt.voicechanger.ui.components.SectionHeader
import com.wtmt.voicechanger.ui.components.SheetActionRow
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.formatFileSize
import com.wtmt.voicechanger.ui.theme.LimeRunwayColors
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import com.wtmt.voicechanger.util.AppIntegrityReport

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PacksScreen(
    config: AppConfig,
    storageOverview: StorageOverview,
    packs: List<VoicePack>,
    gameFiles: List<GameFileEntry>,
    backupManifest: BackupManifest,
    hotSwapStatus: HotSwapStatus,
    hasOverlayPermission: Boolean,
    pendingSmartZip: SmartZipPrompt?,
    corruptedImportPack: com.wtmt.voicechanger.data.VoicePack?,
    integrityReport: AppIntegrityReport,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onOpenSettings: () -> Unit,
    onOpenGuide: () -> Unit,
    onDismissOnboarding: () -> Unit,
    onMarkLaunchGuideShown: () -> Unit,
    onDismissHeroFlowTipPermanently: () -> Unit,
    onDismissIntegrityBannerPermanently: () -> Unit,
    onOpenOfficialRepo: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onSelectPack: (String) -> Unit,
    onClearSelectedVoiceSlot: () -> Unit,
    onClearSelectedCannonSlot: () -> Unit,
    onImportZip: () -> Unit,
    onImportBanks: () -> Unit,
    onImportFolder: () -> Unit,
    onAcceptSmartZipAsPc: () -> Unit,
    onAcceptSmartZipAsMobile: () -> Unit,
    onDismissSmartZip: () -> Unit,
    onDismissCorruptedImport: () -> Unit,
    onApplyPack: (String) -> Unit,
    onStartHotSwap: (List<String>, Boolean) -> Unit,
    onTriggerHotSwapReplace: () -> Unit,
    onTriggerHotSwapRestore: () -> Unit,
    onStopHotSwap: () -> Unit,
    onRestoreOriginal: () -> Unit,
    onUpdatePackMeta: (String, String, String, String, String) -> Unit,
    onDismissPackReAdapt: (String) -> Unit,
    onDeletePack: (String) -> Unit,
    onExportPack: (String) -> Unit,
    onBoostPackVolume: (String, VolumeBoostPreset, Boolean, String?, Set<String>?) -> Unit,
    onOpenPackFileInStudio: (String, String) -> Unit,
    onOpenPcAdapter: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var showImportSheet by remember { mutableStateOf(false) }
    var menuPack by remember { mutableStateOf<VoicePack?>(null) }
    var inspectingPack by remember { mutableStateOf<VoicePack?>(null) }
    var editingPack by remember { mutableStateOf<VoicePack?>(null) }
    var boostingPack by remember { mutableStateOf<VoicePack?>(null) }
    var deletingPack by remember { mutableStateOf<VoicePack?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }
    var confirmDirectApplyPack by remember { mutableStateOf<VoicePack?>(null) }
    var overlayGuidePack by remember { mutableStateOf<Pair<List<VoicePack>, Boolean>?>(null) }
    var firstLaunchGuidePack by remember { mutableStateOf<Pair<List<VoicePack>, Boolean>?>(null) }
    var corruptedLaunchGuardPack by remember { mutableStateOf<Pair<List<VoicePack>, Boolean>?>(null) }
    var confirmDismissHeroFlowTip by remember { mutableStateOf(false) }
    var packSearchQuery by remember { mutableStateOf("") }
    var integrityBannerDismissedSession by remember { mutableStateOf(false) }

    val filteredPacks = remember(packs, packSearchQuery) {
        val q = packSearchQuery.trim().lowercase()
        if (q.isEmpty() || packs.size < 5) packs
        else packs.filter {
            it.name.lowercase().contains(q) ||
                it.author.lowercase().contains(q) ||
                it.description.lowercase().contains(q)
        }
    }

    val activeVoicePack = remember(packs, config.activePackId) {
        packs.firstOrNull { it.id == config.activePackId }
    }
    val activeCannonPack = remember(packs, config.activeCannonPackId) {
        packs.firstOrNull { it.id == config.activeCannonPackId }
    }
    val activePacks = remember(activeVoicePack, activeCannonPack) {
        listOfNotNull(activeVoicePack, activeCannonPack).distinctBy { it.id }
    }

    val rawSelectedVoice = remember(packs, config.selectedPackId) {
        packs.firstOrNull { it.id == config.selectedPackId }
    }
    val rawSelectedCannon = remember(packs, config.selectedCannonPackId) {
        packs.firstOrNull { it.id == config.selectedCannonPackId }
    }
    val fallbackPack = remember(packs, rawSelectedVoice, rawSelectedCannon, activeVoicePack, activeCannonPack) {
        if (rawSelectedVoice != null || rawSelectedCannon != null) {
            null
        } else {
            activeVoicePack ?: activeCannonPack ?: packs.firstOrNull()
        }
    }
    val selectedVoicePack = remember(rawSelectedVoice, fallbackPack) {
        rawSelectedVoice ?: fallbackPack?.takeUnless { PackContentDetector.isCannonOnlyPack(it) }
    }
    val selectedCannonPack = remember(rawSelectedCannon, fallbackPack) {
        rawSelectedCannon ?: fallbackPack?.takeIf { PackContentDetector.isCannonOnlyPack(it) }
    }
    val selectedPacks = remember(selectedVoicePack, selectedCannonPack) {
        listOfNotNull(selectedVoicePack, selectedCannonPack).distinctBy { it.id }
    }
    val selectedPackIds = remember(selectedPacks) { selectedPacks.map { it.id }.toSet() }
    val activePackIds = remember(activePacks) { activePacks.map { it.id }.toSet() }

    fun proceedLaunchAfterCorruptionCheck(targetPacks: List<VoicePack>, launchGame: Boolean) {
        if (config.enableFloatingOverlay && !hasOverlayPermission) {
            overlayGuidePack = targetPacks to launchGame
        } else if (!config.launchGuideShown) {
            firstLaunchGuidePack = targetPacks to launchGame
        } else {
            onStartHotSwap(targetPacks.map { it.id }, launchGame)
        }
    }

    val referencePreloadedSizes = remember(
        backupManifest,
        gameFiles,
        config.activePackId,
        config.activeCannonPackId
    ) {
        com.wtmt.voicechanger.data.PreloadedBankGuard.buildReferenceSizes(
            backupManifest = backupManifest,
            gameFiles = gameFiles,
            hasActivePack = config.activePackId != null || config.activeCannonPackId != null
        )
    }

    fun handleLaunchRequest(targetPacks: List<VoicePack>, launchGame: Boolean) {
        if (targetPacks.isEmpty()) return
        if (targetPacks.any {
                it.hasCorruptedFiles ||
                    com.wtmt.voicechanger.data.PreloadedBankGuard.findOffsetMismatchFiles(
                        it,
                        referencePreloadedSizes
                    ).isNotEmpty()
            }
        ) {
            corruptedLaunchGuardPack = targetPacks to launchGame
            return
        }
        proceedLaunchAfterCorruptionCheck(targetPacks, launchGame)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = contentPadding.calculateTopPadding() + 14.dp,
            bottom = contentPadding.calculateBottomPadding() + 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0. Dismissible Unofficial / Repackaged Build Provenance Notice (only shown for unofficial Release builds)
        if (integrityReport.isUnofficialRelease &&
            !config.integrityBannerDismissed &&
            !integrityBannerDismissedSession
        ) {
            item {
                UnofficialBuildNoticeCard(
                    report = integrityReport,
                    onOpenOfficialRepo = onOpenOfficialRepo,
                    onDismissSession = { integrityBannerDismissedSession = true },
                    onDismissForever = onDismissIntegrityBannerPermanently
                )
            }
        }

        // 1. Hero Launcher Console
        item {
            LauncherHeroCard(
                storageOverview = storageOverview,
                selectedVoicePack = selectedVoicePack,
                selectedCannonPack = selectedCannonPack,
                activePacks = activePacks,
                backupManifest = backupManifest,
                showFlowTip = !config.heroFlowTipDismissed,
                onSafeLaunch = { targetPacks -> handleLaunchRequest(targetPacks, true) },
                onOverlayOnly = { targetPacks -> handleLaunchRequest(targetPacks, false) },
                onClearSelectedVoiceSlot = onClearSelectedVoiceSlot,
                onClearSelectedCannonSlot = onClearSelectedCannonSlot,
                onOpenSettings = onOpenSettings,
                onOpenImport = { showImportSheet = true },
                onOpenGuide = onOpenGuide,
                onOpenSelectedPackMenu = { (selectedVoicePack ?: selectedCannonPack)?.let { menuPack = it } },
                onRequestDismissFlowTip = { confirmDismissHeroFlowTip = true },
                onRequestRestore = { confirmRestore = true }
            )
        }

        // 2. Quick-Start Onboarding Checklist (auto-hides once all 3 steps are ready)
        val allSetupDone = storageOverview.isReady &&
            (!config.enableFloatingOverlay || hasOverlayPermission) &&
            packs.isNotEmpty()
        if (!config.onboardingDismissed && !allSetupDone) {
            item {
                QuickStartChecklistCard(
                    storageReady = storageOverview.isReady,
                    storageLabel = storageOverview.selectedMode.shortLabel,
                    overlayReady = !config.enableFloatingOverlay || hasOverlayPermission,
                    hasPacks = packs.isNotEmpty(),
                    onOpenSettings = onOpenSettings,
                    onRequestOverlay = onRequestOverlayPermission,
                    onOpenImport = { showImportSheet = true },
                    onOpenGuide = onOpenGuide,
                    onDismiss = onDismissOnboarding
                )
            }
        }

        // 3. Active Hot-Swap Live Pill (only shown when service is active)
        if (hotSwapStatus.isRunning) {
            item {
                RunwayCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 15.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                PulsingStatusDot(
                                    color = when (hotSwapStatus.stage) {
                                        HotSwapStage.REPLACED -> LimeRunwayColors.LimeInk
                                        HotSwapStage.ERROR -> LimeRunwayColors.Peach
                                        else -> LimeRunwayColors.Pine
                                    }
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "后台守护中 · ${hotSwapStatus.packName}",
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = LimeRunwayColors.Ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = hotSwapStatus.detail.ifBlank { hotSwapStatus.stage.label },
                                        fontSize = 12.sp,
                                        color = LimeRunwayColors.Secondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(onClick = onStopHotSwap) {
                                Icon(Icons.Rounded.Close, contentDescription = "关闭守护", tint = LimeRunwayColors.Secondary)
                            }
                        }

                        if (hotSwapStatus.stage == HotSwapStage.WAITING_FOR_LOBBY ||
                            hotSwapStatus.stage == HotSwapStage.ERROR ||
                            hotSwapStatus.stage == HotSwapStage.REPLACED
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (hotSwapStatus.stage == HotSwapStage.REPLACED) {
                                    RunwayCapsuleButton(
                                        text = "立即还原原版",
                                        containerColor = LimeRunwayColors.PeachSoft,
                                        contentColor = LimeRunwayColors.PeachInk,
                                        height = 40.dp,
                                        onClick = onTriggerHotSwapRestore,
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    RunwayCapsuleButton(
                                        text = if (hotSwapStatus.stage == HotSwapStage.ERROR) "重试替换语音" else "已进大厅 · 立即替换",
                                        containerColor = LimeRunwayColors.Pine,
                                        contentColor = LimeRunwayColors.Lime,
                                        height = 40.dp,
                                        onClick = onTriggerHotSwapReplace,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Voice Packs Section Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "我的语音包 (${packs.size})",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.3).sp,
                        color = LimeRunwayColors.Ink
                    )
                    Text(
                        text = "轻点选中启动，音效包可与普通语音包同时叠加",
                        fontSize = 12.5.sp,
                        color = LimeRunwayColors.Secondary
                    )
                }
                Spacer(Modifier.width(10.dp))
                Row(
                    modifier = Modifier
                        .clip(ObsidianShapes.Pill)
                        .background(LimeRunwayColors.Pine)
                        .clickable { showImportSheet = true }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = null,
                        tint = LimeRunwayColors.Lime,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "导入",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = LimeRunwayColors.Lime
                    )
                }
            }
        }

        if (packs.isEmpty()) {
            item {
                EmptyLibraryCard(onOpenImport = { showImportSheet = true })
            }
        } else {
            if (packs.size >= 5) {
                item {
                    OutlinedTextField(
                        value = packSearchQuery,
                        onValueChange = { packSearchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(
                                "筛选语音包名称或备注...",
                                color = LimeRunwayColors.Tertiary,
                                fontSize = 14.sp
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = null,
                                tint = LimeRunwayColors.Secondary
                            )
                        },
                        trailingIcon = {
                            if (packSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { packSearchQuery = "" }) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "清空",
                                        tint = LimeRunwayColors.Secondary
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = ObsidianShapes.Pill,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = LimeRunwayColors.Surface,
                            unfocusedContainerColor = LimeRunwayColors.Surface,
                            focusedBorderColor = LimeRunwayColors.Pine,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = LimeRunwayColors.Ink,
                            unfocusedTextColor = LimeRunwayColors.Ink
                        )
                    )
                }
            }

            if (filteredPacks.isEmpty()) {
                item {
                    RunwayCard {
                        Text(
                            text = "未找到匹配「$packSearchQuery」的语音包。",
                            modifier = Modifier.padding(20.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = LimeRunwayColors.Secondary
                        )
                    }
                }
            } else {
                items(filteredPacks, key = { it.id }) { pack ->
                    val isSelected = pack.id in selectedPackIds
                    val isActiveOnDisk = pack.id in activePackIds
                    val isDualSlotActive = selectedVoicePack != null && selectedCannonPack != null
                    SelectableVoicePackRow(
                        pack = pack,
                        isSelected = isSelected,
                        isActiveOnDisk = isActiveOnDisk,
                        isDualSlotActive = isDualSlotActive,
                        onSelect = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectPack(pack.id)
                        },
                        onMoreClick = { menuPack = pack }
                    )
                }
            }
        }
    }

    // ==================== Bottom Sheets ====================

    // 1. Import Method BottomSheet
    if (showImportSheet) {
        ModalBottomSheet(
            onDismissRequest = { showImportSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = WtmColors.SurfaceElevated,
            shape = ObsidianShapes.SheetTop
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "导入语音包",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = WtmColors.TextPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
                SheetActionRow(
                    icon = Icons.Rounded.UploadFile,
                    title = "导入 ZIP 压缩包",
                    subtitle = "自动识别手游语音包与 PC 端游语音包结构",
                    tint = WtmColors.TechYellow,
                    onClick = {
                        showImportSheet = false
                        onImportZip()
                    }
                )
                SheetActionRow(
                    icon = Icons.Rounded.AudioFile,
                    title = "导入单个或多个 .bank 文件",
                    subtitle = "直接组合为一套本地语音包",
                    tint = WtmColors.ElectricCyan,
                    onClick = {
                        showImportSheet = false
                        onImportBanks()
                    }
                )
                SheetActionRow(
                    icon = Icons.Rounded.FolderOpen,
                    title = "导入本地文件夹",
                    subtitle = "自动筛选目录内的 .bank 音频资源",
                    tint = WtmColors.SignalGreen,
                    onClick = {
                        showImportSheet = false
                        onImportFolder()
                    }
                )
            }
        }
    }

    // 2. Smart PC Pack Detection BottomSheet
    pendingSmartZip?.let { prompt ->
        ModalBottomSheet(
            onDismissRequest = onDismissSmartZip,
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
                        imageVector = if (prompt.hint.hasCorruptedBank) Icons.Rounded.Warning else Icons.Rounded.AutoFixHigh,
                        contentDescription = null,
                        tint = if (prompt.hint.hasCorruptedBank) WtmColors.AlertCrimson else WtmColors.ElectricCyan
                    )
                    Text(
                        text = if (prompt.hint.hasCorruptedBank) {
                            "检测到旧版或偏移损坏的 Bank"
                        } else {
                            "检测到 PC 端游语音包特征"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (prompt.hint.hasCorruptedBank) WtmColors.AlertCrimson else WtmColors.TextPrimary
                    )
                }
                Text(
                    text = if (prompt.hint.hasCorruptedBank) {
                        "「${prompt.hint.displayName}」共包含 ${prompt.hint.bankCount} 个 Bank，${prompt.hint.reason}。强烈建议进入「PC 适配」以你手机当前最新版原版音频为模板自动重铸音轨并修复偏移表，防止进游戏出现爆音杂音或闪退。"
                    } else {
                        "「${prompt.hint.displayName}」共包含 ${prompt.hint.bankCount} 个 Bank，且${prompt.hint.reason}。建议进入「PC 适配」自动读取手机原版模板进行无损音轨移植，确保游戏内正常发声。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = WtmColors.TextSecondary,
                    lineHeight = 19.sp
                )
                ObsidianGradientButton(
                    text = if (prompt.hint.hasCorruptedBank) "进入适配重铸修复（强烈推荐）" else "进入 PC 无损适配（推荐）",
                    icon = Icons.Rounded.AutoFixHigh,
                    onClick = onAcceptSmartZipAsPc,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = onAcceptSmartZipAsMobile,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = ObsidianShapes.ButtonPrimary
                ) {
                    Text(
                        if (prompt.hint.hasCorruptedBank) "忽略警告，按普通包直接导入" else "按普通手游包直接导入",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    // 3. Overlay Permission One-Tap Guide BottomSheet
    overlayGuidePack?.let { (targetPacks, launchGame) ->
        ModalBottomSheet(
            onDismissRequest = { overlayGuidePack = null },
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
                Text(
                    text = "建议开启悬浮窗权限",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = WtmColors.TextPrimary
                )
                Text(
                    text = "开启后进入 War Thunder Mobile 主大厅时，屏幕边缘会出现一颗单按钮「替换语音」，轻点完成替换并在 2 秒后自动隐藏。暂不开启也可以在进入大厅后下拉通知栏点「立即替换语音」。",
                    style = MaterialTheme.typography.bodySmall,
                    color = WtmColors.TextSecondary,
                    lineHeight = 19.sp
                )
                ObsidianGradientButton(
                    text = "去开启悬浮窗权限",
                    icon = Icons.Rounded.Layers,
                    onClick = {
                        overlayGuidePack = null
                        onRequestOverlayPermission()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        overlayGuidePack = null
                        if (!config.launchGuideShown) {
                            firstLaunchGuidePack = targetPacks to launchGame
                        } else {
                            onStartHotSwap(targetPacks.map { it.id }, launchGame)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = ObsidianShapes.ButtonPrimary
                ) {
                    Text("暂不开悬浮窗，直接启动", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    // 3.5 First-Time Safe Launch In-Lobby Replace Guide Sheet (shown once)
    firstLaunchGuidePack?.let { (targetPacks, launchGame) ->
        val combinedTargetName = targetPacks.joinToString(" + ") { it.name }
        ModalBottomSheet(
            onDismissRequest = { firstLaunchGuidePack = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = WtmColors.SurfaceElevated,
            shape = ObsidianShapes.SheetTop
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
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
                        imageVector = Icons.Rounded.RocketLaunch,
                        contentDescription = null,
                        tint = WtmColors.TechYellow,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "首次启动必看：大厅替换步骤",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = WtmColors.TextPrimary
                        )
                        Text(
                            text = "本次提示仅展示一次，以后点击启动将直接执行",
                            fontSize = 11.5.sp,
                            color = WtmColors.TextSecondary
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ObsidianShapes.CardMedium)
                        .background(WtmColors.AlertCrimson.copy(alpha = 0.11f))
                        .border(0.75.dp, WtmColors.AlertCrimson.copy(alpha = 0.38f), ObsidianShapes.CardMedium)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "重要：点击启动后游戏会以「原版语音」进入，以通过开屏文件校验。加载界面时请不要点悬浮窗，务必等进入主大厅（看到车库界面）后再点！",
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = WtmColors.AlertCrimson
                    )
                }

                GlassCard(
                    containerColor = WtmColors.SurfaceDark,
                    shape = ObsidianShapes.CardMedium
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FirstLaunchStepLine(
                            step = "1",
                            title = if (launchGame) "等待进入游戏主大厅" else "切回已打开的游戏主大厅",
                            detail = "游戏启动过完加载条、看到车库 / 战斗按钮界面后，再进行下一步。"
                        )
                        HorizontalDivider(color = WtmColors.BorderSubtle)
                        FirstLaunchStepLine(
                            step = "2",
                            title = "轻点边缘悬浮窗「替换语音」",
                            detail = "悬浮按钮贴在屏幕左/右边缘（可自由拖动）；若未开悬浮窗，可下拉通知栏点击「立即替换语音」。"
                        )
                        HorizontalDivider(color = WtmColors.BorderSubtle)
                        FirstLaunchStepLine(
                            step = "3",
                            title = "看到变绿「替换成功」即可开玩",
                            detail = "按钮变绿并在 2 秒后自动隐藏，直接进局即可听到「$combinedTargetName」；退出游戏后会自动还原原版。"
                        )
                    }
                }

                Text(
                    text = "游戏内设置提示：语音包覆盖了哪个语言，就在游戏设置中把成员组国籍改为对应语言（如德语 _de 选德语成员组），声音选「默认男声 1」。",
                    fontSize = 11.5.sp,
                    lineHeight = 16.5.sp,
                    color = WtmColors.TextSecondary
                )

                ObsidianGradientButton(
                    text = if (launchGame) "我明白了，立即启动游戏" else "我明白了，挂起悬浮按钮",
                    icon = Icons.Rounded.RocketLaunch,
                    onClick = {
                        firstLaunchGuidePack = null
                        onMarkLaunchGuideShown()
                        onStartHotSwap(targetPacks.map { it.id }, launchGame)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    // 4. Pack Overflow Actions BottomSheet
    menuPack?.let { pack ->
        val menuLangBadge = remember(pack.id, pack.files) {
            PcVoicePackAdapter.formatPackLanguagesBadge(pack.files.map { it.relativePath })
        }
        val menuCategories = remember(pack.id, pack.files) {
            PackContentDetector.detectFromPackFiles(pack.files)
        }
        val menuNeedsReAdapt = pack.needsReAdaptPrompt(PcVoicePackAdapter.CURRENT_ADAPTER_ENGINE_VERSION)
        val amberColor = if (WtmColors.IsLight) Color(0xFFD97706) else Color(0xFFF59E0B)

        ModalBottomSheet(
            onDismissRequest = { menuPack = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = WtmColors.SurfaceElevated,
            shape = ObsidianShapes.SheetTop
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    Text(
                        text = pack.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = WtmColors.TextPrimary
                    )
                    Text(
                        text = buildString {
                            append("${pack.files.size} 个文件 · ${formatFileSize(pack.totalSize)} · ${pack.sourceType.label}")
                            if (menuLangBadge != null) append(" · 覆盖 $menuLangBadge")
                        },
                        fontSize = 12.sp,
                        color = WtmColors.TextSecondary
                    )
                    Spacer(Modifier.height(6.dp))
                    PackCategoryIndicatorRow(categories = menuCategories)
                }
                if (menuNeedsReAdapt) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .clip(ObsidianShapes.CardMedium)
                            .background(amberColor.copy(alpha = 0.12f))
                            .border(0.75.dp, amberColor.copy(alpha = 0.45f), ObsidianShapes.CardMedium)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = amberColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "由旧版适配引擎生成 · 建议重新适配",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = amberColor
                            )
                        }
                        Text(
                            text = "新版已修复部分端游语音包无声与事件映射兼容性问题" +
                                (if (pack.builtByAppVersion.isNotBlank()) "（此包生成于 v${pack.builtByAppVersion}）" else "") +
                                "。若游戏内出现无声或异常，建议用端游原包重新适配一次；若正常使用可忽略。",
                            fontSize = 11.5.sp,
                            lineHeight = 16.5.sp,
                            color = WtmColors.TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = {
                                    menuPack = null
                                    onDismissPackReAdapt(pack.id)
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "此包正常，忽略提醒",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = amberColor
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = WtmColors.BorderSubtle, modifier = Modifier.padding(vertical = 6.dp))
                SheetActionRow(
                    icon = Icons.Rounded.Layers,
                    title = "仅开启边缘悬浮按钮",
                    subtitle = "游戏已打开时，直接挂起替换按钮",
                    tint = WtmColors.TechYellow,
                    onClick = {
                        menuPack = null
                        handleLaunchRequest(listOf(pack), false)
                    }
                )
                SheetActionRow(
                    icon = Icons.Rounded.PlayArrow,
                    title = "立即直接写入目录",
                    subtitle = "仅限已进入游戏主界面后手动替换使用",
                    tint = WtmColors.SignalGreen,
                    onClick = {
                        menuPack = null
                        confirmDirectApplyPack = pack
                    }
                )
                SheetActionRow(
                    icon = Icons.Rounded.VolumeUp,
                    title = "音量增强 / 智能响度均衡",
                    subtitle = "放大偏小人声并防破音，可选另存为新包或覆盖当前包",
                    tint = WtmColors.TechYellow,
                    onClick = {
                        menuPack = null
                        boostingPack = pack
                    }
                )
                SheetActionRow(
                    icon = Icons.Rounded.Tune,
                    title = "查看包含文件 / 送入自制工坊",
                    subtitle = "预览 Bank 信息或二次编辑语音槽位",
                    tint = WtmColors.ElectricCyan,
                    onClick = {
                        menuPack = null
                        inspectingPack = pack
                    }
                )
                SheetActionRow(
                    icon = Icons.Rounded.Edit,
                    title = "编辑名称与备注",
                    tint = WtmColors.TextSecondary,
                    onClick = {
                        menuPack = null
                        editingPack = pack
                    }
                )
                SheetActionRow(
                    icon = Icons.Rounded.Share,
                    title = "导出分享 ZIP",
                    tint = WtmColors.TextSecondary,
                    onClick = {
                        menuPack = null
                        onExportPack(pack.id)
                    }
                )
                SheetActionRow(
                    icon = Icons.Rounded.Delete,
                    title = "删除语音包",
                    tint = WtmColors.AlertCrimson,
                    onClick = {
                        menuPack = null
                        deletingPack = pack
                    }
                )
            }
        }
    }

    // 5. Inspect Pack Files BottomSheet (non-draggable bottom dialog so LazyColumn scrolls freely without sheet swipe conflicts)
    inspectingPack?.let { pack ->
        NonDraggableBottomSheetDialog(
            onDismissRequest = { inspectingPack = null }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp)
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${pack.name} · 文件清单 (${pack.files.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = WtmColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    IconButton(
                        onClick = { inspectingPack = null },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭",
                            tint = WtmColors.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 480.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(pack.files) { pf ->
                        GlassCard(
                            containerColor = WtmColors.SurfaceDark,
                            shape = ObsidianShapes.CardMedium
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = pf.relativePath,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WtmColors.TextPrimary
                                )
                                Text(
                                    text = "${formatFileSize(pf.size)} · ${pf.fmodSummary}",
                                    fontSize = 11.5.sp,
                                    color = if (pf.fmodSummary.contains("损坏")) WtmColors.AlertCrimson else WtmColors.TextSecondary
                                )
                                if (pf.isFmodValid) {
                                    TextButton(
                                        onClick = {
                                            inspectingPack = null
                                            onOpenPackFileInStudio(pack.id, pf.relativePath)
                                        },
                                        contentPadding = PaddingValues(0.dp)
                                    ) {
                                        Text("在自制工坊中打开编辑", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Direct apply confirmation
    confirmDirectApplyPack?.let { pack ->
        AlertDialog(
            onDismissRequest = { confirmDirectApplyPack = null },
            shape = ObsidianShapes.CardLarge,
            containerColor = WtmColors.SurfaceElevated,
            title = { Text("立即写入「${pack.name}」？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "注意：仅建议在你已经进入游戏主界面后直接写入；若在开游戏前替换，开屏完整性检测会重新下载原版。\n\n将写入 ${pack.files.size} 个文件 (${formatFileSize(pack.totalSize)})。",
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    shape = ObsidianShapes.ButtonCompact,
                    onClick = {
                        confirmDirectApplyPack = null
                        onApplyPack(pack.id)
                    }
                ) {
                    Text("确认写入", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDirectApplyPack = null }) { Text("取消") }
            }
        )
    }

    if (confirmDismissHeroFlowTip) {
        AlertDialog(
            onDismissRequest = { confirmDismissHeroFlowTip = false },
            shape = ObsidianShapes.CardLarge,
            containerColor = WtmColors.SurfaceElevated,
            title = { Text("永久关闭主卡片提示？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "关闭后首页主卡片不再显示该步骤条。\n\n你随时可以点击顶部右上角「?」帮助按钮，或在「设置 → 关于与更新 → 使用指引与常见问题」中重新查看完整操作步骤与排障说明。",
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    shape = ObsidianShapes.ButtonCompact,
                    onClick = {
                        confirmDismissHeroFlowTip = false
                        onDismissHeroFlowTipPermanently()
                    }
                ) {
                    Text("永久关闭", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDismissHeroFlowTip = false }) { Text("取消") }
            }
        )
    }

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            shape = ObsidianShapes.CardLarge,
            containerColor = WtmColors.SurfaceElevated,
            title = { Text("一键还原原版语音？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "将从本地备份库恢复 ${backupManifest.entries.size} 个原版文件，并清理 ${backupManifest.addedFiles.size} 个新增文件。",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    shape = ObsidianShapes.ButtonCompact,
                    onClick = {
                        confirmRestore = false
                        onRestoreOriginal()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WtmColors.AlertCrimson)
                ) {
                    Text("立即还原", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestore = false }) { Text("取消") }
            }
        )
    }

    editingPack?.let { pack ->
        EditPackDialog(
            pack = pack,
            onDismiss = { editingPack = null },
            onSave = { name, author, ver, desc ->
                editingPack = null
                onUpdatePackMeta(pack.id, name, author, ver, desc)
            }
        )
    }

    boostingPack?.let { pack ->
        val installedSoundPaths = remember(gameFiles) {
            gameFiles.filter { !it.isDirectory }
                .flatMap {
                    listOf(
                        it.relativePath.replace('\\', '/').trimStart('/').lowercase(),
                        it.name.lowercase()
                    )
                }
                .toSet()
        }
        VolumeBoostBottomSheet(
            pack = pack,
            installedSoundPaths = installedSoundPaths,
            onDismiss = { boostingPack = null },
            onConfirm = { preset, overwrite, newName, selectedFiles ->
                boostingPack = null
                onBoostPackVolume(pack.id, preset, overwrite, newName, selectedFiles)
            }
        )
    }

    corruptedLaunchGuardPack?.let { (targetPacks, launchGame) ->
        val hasStructuralCorruption = targetPacks.any { it.hasCorruptedFiles }
        val badNames = targetPacks
            .flatMap { pack ->
                pack.corruptedFiles + com.wtmt.voicechanger.data.PreloadedBankGuard.findOffsetMismatchFiles(
                    pack,
                    referencePreloadedSizes
                )
            }
            .map { it.relativePath.substringAfterLast('/') }
            .distinct()
            .take(4)
            .joinToString("、")
        CorruptedBankBottomSheet(
            title = if (hasStructuralCorruption) "检测到损坏音频文件，已拦截" else "检测到旧版非原位适配文件，已拦截",
            description = if (hasStructuralCorruption) {
                "选中的语音包包含结构损坏的 .bank 文件（$badNames），直接替换进游戏极易导致爆音杂音、大厅音效异常或闪退。"
            } else {
                "选中的语音包中 $badNames 未与当前手机原版保持固定偏移（旧版适配或跨版本包），直接替换极易导致大厅或空战爆音。"
            },
            advice = "正确修复方法：请前往底部「工坊 -> PC 适配」，重新选择该包的原始压缩包或文件夹，利用手机原版模板重铸生成后再替换。",
            primaryButtonText = "前往 PC 适配修复",
            secondaryButtonText = "仍要继续",
            onDismiss = { corruptedLaunchGuardPack = null },
            onPrimaryClick = {
                corruptedLaunchGuardPack = null
                onOpenPcAdapter()
            },
            onSecondaryClick = {
                corruptedLaunchGuardPack = null
                proceedLaunchAfterCorruptionCheck(targetPacks, launchGame)
            }
        )
    }

    corruptedImportPack?.let { pack ->
        val hasStructuralCorruption = pack.hasCorruptedFiles
        val badNames = (pack.corruptedFiles + com.wtmt.voicechanger.data.PreloadedBankGuard.findOffsetMismatchFiles(
            pack,
            referencePreloadedSizes
        ))
            .map { it.relativePath.substringAfterLast('/') }
            .distinct()
            .take(4)
            .joinToString("、")
        CorruptedBankBottomSheet(
            title = if (hasStructuralCorruption) "检测到损坏音频文件" else "检测到旧版非原位适配文件",
            description = if (hasStructuralCorruption) {
                "已导入「${pack.name}」，但检测到结构损坏的 .bank 文件（$badNames），直接替换进游戏极易导致爆音杂音、大厅音效异常或闪退。"
            } else {
                "已导入「${pack.name}」，但检测到 $badNames 未与当前手机原版保持固定偏移（旧版适配或跨版本包），直接替换极易导致大厅或空战爆音。"
            },
            advice = "建议前往底部「工坊 -> PC 适配」，重新选择该包的原始压缩包或文件夹，利用手机原版模板重铸后再使用。",
            primaryButtonText = "前往 PC 适配修复",
            secondaryButtonText = null,
            onDismiss = onDismissCorruptedImport,
            onPrimaryClick = {
                onDismissCorruptedImport()
                onOpenPcAdapter()
            },
            onSecondaryClick = null
        )
    }

    deletingPack?.let { pack ->
        AlertDialog(
            onDismissRequest = { deletingPack = null },
            shape = ObsidianShapes.CardLarge,
            containerColor = WtmColors.SurfaceElevated,
            title = { Text("删除「${pack.name}」？", fontWeight = FontWeight.Bold) },
            text = { Text("仅删除本地语音包库中的文件，不会影响原版备份库。", style = MaterialTheme.typography.bodySmall) },
            confirmButton = {
                Button(
                    shape = ObsidianShapes.ButtonCompact,
                    onClick = {
                        deletingPack = null
                        onDeletePack(pack.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WtmColors.AlertCrimson)
                ) {
                    Text("删除", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingPack = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun RunwayCard(
    modifier: Modifier = Modifier,
    containerColor: Color = LimeRunwayColors.Surface,
    shape: Shape = ObsidianShapes.RunwayCard,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = containerColor,
        shadowElevation = 0.dp
    ) {
        content()
    }
}

@Composable
private fun RunwayPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    leadingDotColor: Color? = null
) {
    Row(
        modifier = modifier
            .clip(ObsidianShapes.Pill)
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (leadingDotColor != null) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(leadingDotColor)
            )
        }
        Text(
            text = text,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RunwayCapsuleButton(
    text: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    height: Dp = 54.dp,
    border: BorderStroke? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "capsule_press_scale"
    )
    val animatedContainer by animateColorAsState(
        targetValue = containerColor,
        animationSpec = tween(durationMillis = 280),
        label = "capsule_bg"
    )
    val animatedContent by animateColorAsState(
        targetValue = contentColor,
        animationSpec = tween(durationMillis = 280),
        label = "capsule_fg"
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .height(height)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = ObsidianShapes.Pill,
        color = animatedContainer,
        contentColor = animatedContent,
        border = border,
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = animatedContent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text = text,
                fontSize = if (height >= 50.dp) 15.5.sp else 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = animatedContent,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HeroGeometricAcousticArcs(
    accentColor: Color,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "hero_arcs")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isActive) 2600 else 5200,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hero_arc_pulse"
    )

    Canvas(modifier = modifier) {
        val center = Offset(x = size.width * 0.94f, y = size.height * 0.14f)
        val baseRadius = size.minDimension * 0.34f
        val strokePx = 1.25.dp.toPx()

        for (i in 0 until 3) {
            val expand = (i * 0.28f + pulse * 0.09f)
            val radius = baseRadius * (1f + expand)
            val alpha = ((if (isActive) 0.11f else 0.065f) - i * 0.018f).coerceAtLeast(0.02f)
            drawCircle(
                color = accentColor.copy(alpha = alpha),
                radius = radius,
                center = center,
                style = Stroke(width = strokePx)
            )
        }
    }
}

@Composable
private fun LauncherHeroCard(
    storageOverview: StorageOverview,
    selectedVoicePack: VoicePack?,
    selectedCannonPack: VoicePack?,
    activePacks: List<VoicePack>,
    backupManifest: BackupManifest,
    showFlowTip: Boolean,
    onSafeLaunch: (List<VoicePack>) -> Unit,
    onOverlayOnly: (List<VoicePack>) -> Unit,
    onClearSelectedVoiceSlot: () -> Unit,
    onClearSelectedCannonSlot: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenSelectedPackMenu: () -> Unit,
    onRequestDismissFlowTip: () -> Unit,
    onRequestRestore: () -> Unit
) {
    val selectedPacks = remember(selectedVoicePack, selectedCannonPack) {
        listOfNotNull(selectedVoicePack, selectedCannonPack).distinctBy { it.id }
    }
    val primaryPack = selectedVoicePack ?: selectedCannonPack
    val isDualSelected = selectedVoicePack != null && selectedCannonPack != null
    val isActiveNow = activePacks.isNotEmpty()
    val activeIds = remember(activePacks) { activePacks.map { it.id }.toSet() }
    val selectedIds = remember(selectedPacks) { selectedPacks.map { it.id }.toSet() }
    val isSelectedActive = isActiveNow && activeIds == selectedIds
    val activeCombinedName = remember(activePacks) { activePacks.joinToString(" + ") { it.name } }
    val activeTotalFiles = remember(activePacks) { activePacks.sumOf { it.files.size } }
    val selectedCombinedName = remember(selectedPacks) { selectedPacks.joinToString(" + ") { it.name } }

    val selectedLangBadge = remember(selectedVoicePack?.id, selectedVoicePack?.files) {
        selectedVoicePack?.let { PcVoicePackAdapter.formatPackLanguagesBadge(it.files.map { f -> f.relativePath }) }
    }
    val selectedNeedsReAdapt = selectedPacks.any {
        it.needsReAdaptPrompt(PcVoicePackAdapter.CURRENT_ADAPTER_ENGINE_VERSION)
    }

    val animatedHeroBg by animateColorAsState(
        targetValue = LimeRunwayColors.Pine,
        animationSpec = tween(durationMillis = 320),
        label = "hero_bg_color"
    )
    val animatedArcColor by animateColorAsState(
        targetValue = LimeRunwayColors.Lime,
        animationSpec = tween(durationMillis = 320),
        label = "hero_arc_color"
    )

    // Lime Runway signature: one deep hero card per screen (34dp radius, 22dp padding, no border/shadow)
    RunwayCard(
        containerColor = animatedHeroBg,
        shape = ObsidianShapes.HeroCard
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            HeroGeometricAcousticArcs(
                accentColor = animatedArcColor,
                isActive = isActiveNow,
                modifier = Modifier.matchParentSize()
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(15.dp)
            ) {
            // Top status pills (translucent white 12% fill inside pine)
            val showTopPills = isActiveNow ||
                storageOverview.isReady ||
                backupManifest.entries.isNotEmpty() ||
                selectedNeedsReAdapt
            if (showTopPills) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isActiveNow) {
                        RunwayPill(
                            text = "已替换生效",
                            containerColor = Color.White.copy(alpha = 0.12f),
                            contentColor = LimeRunwayColors.Lime,
                            leadingDotColor = LimeRunwayColors.Lime
                        )
                    } else if (storageOverview.isReady) {
                        RunwayPill(
                            text = "当前为原版语音",
                            containerColor = Color.White.copy(alpha = 0.10f),
                            contentColor = LimeRunwayColors.OnPineSecondary,
                            leadingDotColor = LimeRunwayColors.OnPineSecondary
                        )
                    }
                    if (backupManifest.entries.isNotEmpty()) {
                        RunwayPill(
                            text = "已备份 ${backupManifest.entries.size} 原版",
                            containerColor = Color.White.copy(alpha = 0.10f),
                            contentColor = LimeRunwayColors.OnPine
                        )
                    }
                    if (selectedNeedsReAdapt) {
                        Box(modifier = Modifier.clickable(onClick = onOpenSelectedPackMenu)) {
                            RunwayPill(
                                text = "建议重新适配",
                                containerColor = LimeRunwayColors.Peach.copy(alpha = 0.22f),
                                contentColor = LimeRunwayColors.Peach,
                                leadingDotColor = LimeRunwayColors.Peach
                            )
                        }
                    }
                }
            }

            // Prominent Active Replaced Status Banner inside pine
            if (activePacks.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(LimeRunwayColors.PineSoft)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AnimatedAudioWave(color = LimeRunwayColors.Lime, isActive = true)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (isSelectedActive) {
                                "游戏内已替换生效 · $activeCombinedName"
                            } else {
                                "当前游戏目录已替换：「$activeCombinedName」"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = LimeRunwayColors.Lime,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isSelectedActive) {
                                "已写入 $activeTotalFiles 个音频文件，随时可点下方「还原原版」"
                            } else {
                                "已改选「$selectedCombinedName」，下次启动并在大厅替换即可切换"
                            },
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = LimeRunwayColors.OnPineSecondary
                        )
                    }
                }
            }

            // Selected Pack Display (single pack OR stacked Voice + Cannon dual-slot)
            if (isDualSelected) {
                val voicePack = selectedVoicePack!!
                val cannonPack = selectedCannonPack!!
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "已选启动组合（语音 + 音效同时生效）",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = LimeRunwayColors.OnPineSecondary
                    )
                    HeroStackedSlotRow(
                        slotLabel = "语音",
                        slotContainerColor = LimeRunwayColors.Lime,
                        slotTextColor = LimeRunwayColors.OnLime,
                        packName = voicePack.name,
                        metaText = buildString {
                            append("${voicePack.files.size} 文件 · ${formatFileSize(voicePack.totalSize)}")
                            if (selectedLangBadge != null) append(" · 覆盖 $selectedLangBadge")
                        },
                        onRemove = onClearSelectedVoiceSlot
                    )
                    HeroStackedSlotRow(
                        slotLabel = "音效",
                        slotContainerColor = LimeRunwayColors.Peach,
                        slotTextColor = LimeRunwayColors.OnLime,
                        packName = cannonPack.name,
                        metaText = "${cannonPack.files.size} 文件 · ${formatFileSize(cannonPack.totalSize)}",
                        onRemove = onClearSelectedCannonSlot
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = when {
                            primaryPack == null -> "等待导入语音包"
                            selectedCannonPack != null && selectedVoicePack == null -> "已选启动音效包（可再点一个语音包叠加）"
                            else -> "已选启动语音包"
                        },
                        fontSize = 12.5.sp,
                        color = LimeRunwayColors.OnPineSecondary
                    )
                    AnimatedContent(
                        targetState = primaryPack?.name ?: "尚未导入任何语音包",
                        transitionSpec = {
                            (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 4 }) togetherWith
                                (fadeOut(tween(150)) + slideOutVertically(tween(150)) { -it / 4 })
                        },
                        label = "hero_pack_title"
                    ) { packTitle ->
                        Text(
                            text = packTitle,
                            fontSize = 24.sp,
                            lineHeight = 30.sp,
                            letterSpacing = (-0.4).sp,
                            fontWeight = FontWeight.SemiBold,
                            color = LimeRunwayColors.OnPine,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = when {
                            primaryPack == null -> "导入 ZIP 或 .bank 语音包后，即可一键安全启动并在大厅热替换"
                            selectedLangBadge != null -> "${primaryPack.files.size} 个文件 · ${formatFileSize(primaryPack.totalSize)} · 覆盖 $selectedLangBadge"
                            else -> "${primaryPack.files.size} 个文件 · ${formatFileSize(primaryPack.totalSize)}"
                        },
                        fontSize = 12.5.sp,
                        color = LimeRunwayColors.OnPineSecondary
                    )
                }
            }

            // Compact 3-Step Visual Flow Strip separated by 0.5dp white-12% rule
            if (showFlowTip && storageOverview.isReady && selectedPacks.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = Color.White.copy(alpha = 0.14f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clickable(onClick = onOpenGuide)
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "1.安全启动  →  2.进游戏主大厅  →  3.点悬浮窗替换",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = LimeRunwayColors.OnPineSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Rounded.HelpOutline,
                                contentDescription = "查看指引",
                                tint = LimeRunwayColors.Lime,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onRequestDismissFlowTip),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "永久关闭提示",
                                tint = LimeRunwayColors.OnPineSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // Primary 1-Tap Action (54dp Lime capsule button inside pine)
            when {
                !storageOverview.isReady -> {
                    val reason = storageOverview.selectedStatus?.message
                        ?: "当前所选权限「${storageOverview.selectedMode.shortLabel}」不可用，请前往设置处理或切换其他权限"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(LimeRunwayColors.Peach.copy(alpha = 0.16f))
                            .padding(horizontal = 13.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = LimeRunwayColors.Peach,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "当前权限不可用：$reason",
                            fontSize = 12.sp,
                            lineHeight = 17.5.sp,
                            color = LimeRunwayColors.Peach
                        )
                    }
                    RunwayCapsuleButton(
                        text = "去设置处理 ${storageOverview.selectedMode.shortLabel} 权限",
                        icon = Icons.Rounded.Security,
                        containerColor = LimeRunwayColors.Lime,
                        contentColor = LimeRunwayColors.OnLime,
                        onClick = onOpenSettings,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                selectedPacks.isEmpty() -> {
                    RunwayCapsuleButton(
                        text = "导入第一个语音包",
                        icon = Icons.Rounded.Add,
                        containerColor = LimeRunwayColors.Lime,
                        contentColor = LimeRunwayColors.OnLime,
                        onClick = onOpenImport,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (backupManifest.hasBackupOrChanges) {
                        RunwayCapsuleButton(
                            text = "还原原版语音",
                            icon = Icons.Rounded.Restore,
                            containerColor = Color.White.copy(alpha = 0.12f),
                            contentColor = LimeRunwayColors.Peach,
                            height = 42.dp,
                            onClick = onRequestRestore,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                else -> {
                    RunwayCapsuleButton(
                        text = "安全启动 War Thunder Mobile",
                        icon = Icons.Rounded.RocketLaunch,
                        containerColor = LimeRunwayColors.Lime,
                        contentColor = LimeRunwayColors.OnLime,
                        onClick = { onSafeLaunch(selectedPacks) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RunwayCapsuleButton(
                            text = "游戏已开？仅挂悬浮按钮",
                            icon = Icons.Rounded.Layers,
                            containerColor = Color.White.copy(alpha = 0.12f),
                            contentColor = LimeRunwayColors.OnPine,
                            height = 42.dp,
                            onClick = { onOverlayOnly(selectedPacks) },
                            modifier = Modifier.weight(1f)
                        )
                        if (backupManifest.hasBackupOrChanges) {
                            RunwayCapsuleButton(
                                text = "还原原版",
                                icon = Icons.Rounded.Restore,
                                containerColor = LimeRunwayColors.Peach.copy(alpha = 0.18f),
                                contentColor = LimeRunwayColors.Peach,
                                height = 42.dp,
                                onClick = onRequestRestore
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
private fun HeroStackedSlotRow(
    slotLabel: String,
    slotContainerColor: Color,
    slotTextColor: Color,
    packName: String,
    metaText: String,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(LimeRunwayColors.PineSoft)
            .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        RunwayPill(
            text = slotLabel,
            containerColor = slotContainerColor,
            contentColor = slotTextColor
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = packName,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = LimeRunwayColors.OnPine,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = metaText,
                fontSize = 11.5.sp,
                color = LimeRunwayColors.OnPineSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "取消选择",
                tint = LimeRunwayColors.OnPineSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun SelectableVoicePackRow(
    pack: VoicePack,
    isSelected: Boolean,
    isActiveOnDisk: Boolean,
    isDualSlotActive: Boolean,
    onSelect: () -> Unit,
    onMoreClick: () -> Unit
) {
    val sourcePillColors = when (pack.sourceType) {
        PackSourceType.MOBILE_IMPORT -> LimeRunwayColors.Mist to LimeRunwayColors.MistInk
        PackSourceType.PC_ADAPTED -> LimeRunwayColors.Sand to LimeRunwayColors.SandInk
        PackSourceType.CUSTOM_STUDIO -> LimeRunwayColors.LimeSoft to LimeRunwayColors.LimeInk
    }
    val coveredSummary = remember(pack.id, pack.files) {
        PcVoicePackAdapter.summarizePackCoveredLanguages(pack.files.map { it.relativePath })
    }
    val languageBadge = remember(pack.id, pack.files) {
        PcVoicePackAdapter.formatPackLanguagesBadge(pack.files.map { it.relativePath })
    }
    val packCategories = remember(pack.id, pack.files) {
        PackContentDetector.detectFromPackFiles(pack.files)
    }
    val isCannonOnly = remember(pack.id, pack.files) {
        PackContentDetector.isCannonOnlyPack(pack)
    }
    val needsReAdapt = pack.needsReAdaptPrompt(PcVoicePackAdapter.CURRENT_ADAPTER_ENGINE_VERSION)

    val rowInteraction = remember { MutableInteractionSource() }
    val isRowPressed by rowInteraction.collectIsPressedAsState()
    val rowScale by animateFloatAsState(
        targetValue = if (isRowPressed) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "pack_row_scale"
    )

    // Borderless white/dark surface card separated by canvas gutter
    RunwayCard(
        modifier = Modifier
            .graphicsLayer {
                scaleX = rowScale
                scaleY = rowScale
            }
            .clickable(
                interactionSource = rowInteraction,
                indication = null,
                onClick = onSelect
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 15.dp, bottom = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 42dp tinted glyph tile (14dp continuous radius)
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(ObsidianShapes.GlyphTile)
                    .background(
                        when {
                            isSelected && isCannonOnly -> LimeRunwayColors.Sand
                            isSelected -> LimeRunwayColors.Pine
                            else -> LimeRunwayColors.Well
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = when {
                        isSelected && isCannonOnly -> LimeRunwayColors.SandInk
                        isSelected -> LimeRunwayColors.Lime
                        else -> LimeRunwayColors.Secondary
                    },
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(13.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = pack.name,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = LimeRunwayColors.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isActiveOnDisk) {
                        RunwayPill(
                            text = "当前已加载",
                            containerColor = LimeRunwayColors.LimeSoft,
                            contentColor = LimeRunwayColors.LimeInk,
                            leadingDotColor = LimeRunwayColors.LimeInk
                        )
                    } else if (isSelected && isDualSlotActive) {
                        RunwayPill(
                            text = if (isCannonOnly) "已选 · 音效" else "已选 · 语音",
                            containerColor = if (isCannonOnly) LimeRunwayColors.Sand else LimeRunwayColors.LimeSoft,
                            contentColor = if (isCannonOnly) LimeRunwayColors.SandInk else LimeRunwayColors.LimeInk
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RunwayPill(
                        text = pack.sourceType.label,
                        containerColor = sourcePillColors.first,
                        contentColor = sourcePillColors.second
                    )
                    if (languageBadge != null) {
                        RunwayPill(
                            text = languageBadge,
                            containerColor = if (coveredSummary.coversChinese) LimeRunwayColors.LimeSoft else LimeRunwayColors.Mist,
                            contentColor = if (coveredSummary.coversChinese) LimeRunwayColors.LimeInk else LimeRunwayColors.MistInk
                        )
                    }
                    if (needsReAdapt) {
                        RunwayPill(
                            text = "建议重新适配",
                            containerColor = LimeRunwayColors.PeachSoft,
                            contentColor = LimeRunwayColors.PeachInk
                        )
                    }
                }
                PackCategoryIndicatorRow(categories = packCategories)
                Text(
                    text = "${pack.files.size} 文件 · ${formatFileSize(pack.totalSize)}" +
                        if (pack.description.isNotBlank()) " · ${pack.description}" else "",
                    fontSize = 12.sp,
                    color = LimeRunwayColors.Secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onMoreClick) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = "更多操作",
                    tint = LimeRunwayColors.Secondary
                )
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(onOpenImport: () -> Unit) {
    RunwayCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(ObsidianShapes.GlyphTile)
                    .background(LimeRunwayColors.Well),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = if (WtmColors.IsLight) LimeRunwayColors.Pine else LimeRunwayColors.Lime,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = "语音包库为空",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = LimeRunwayColors.Ink
            )
            Text(
                text = "支持导入手游包、自动识别 PC 端游语音包，或前往「工坊」自制专属语音。",
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = LimeRunwayColors.Secondary
            )
            Spacer(Modifier.height(2.dp))
            RunwayCapsuleButton(
                text = "选择本地文件导入",
                icon = Icons.Rounded.Add,
                containerColor = LimeRunwayColors.Pine,
                contentColor = LimeRunwayColors.Lime,
                height = 46.dp,
                onClick = onOpenImport
            )
        }
    }
}

@Composable
private fun EditPackDialog(
    pack: VoicePack,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf(pack.name) }
    var author by remember { mutableStateOf(pack.author) }
    var version by remember { mutableStateOf(pack.version) }
    var desc by remember { mutableStateOf(pack.description) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ObsidianShapes.CardLarge,
        containerColor = WtmColors.SurfaceElevated,
        title = { Text("编辑语音包信息", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true, shape = ObsidianShapes.InputField)
                OutlinedTextField(value = author, onValueChange = { author = it }, label = { Text("作者") }, singleLine = true, shape = ObsidianShapes.InputField)
                OutlinedTextField(value = version, onValueChange = { version = it }, label = { Text("版本") }, singleLine = true, shape = ObsidianShapes.InputField)
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("简介") }, maxLines = 3, shape = ObsidianShapes.InputField)
            }
        },
        confirmButton = {
            Button(shape = ObsidianShapes.ButtonCompact, onClick = { onSave(name, author, version, desc) }) {
                Text("保存", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VolumeBoostBottomSheet(
    pack: VoicePack,
    installedSoundPaths: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (preset: VolumeBoostPreset, overwriteExisting: Boolean, newPackName: String?, selectedFiles: Set<String>) -> Unit
) {
    val presets = remember {
        listOf(
            VolumeBoostPreset.AUTO_BALANCE,
            VolumeBoostPreset.BOOST_3DB,
            VolumeBoostPreset.BOOST_6DB,
            VolumeBoostPreset.BOOST_9DB,
            VolumeBoostPreset.BOOST_12DB
        )
    }
    fun isFileInSoundDir(pf: VoicePackFile): Boolean {
        if (installedSoundPaths.isEmpty()) return false
        val rel = pf.relativePath.replace('\\', '/').trimStart('/').lowercase()
        val fileName = rel.substringAfterLast('/')
        return rel in installedSoundPaths || fileName in installedSoundPaths
    }

    val sortedFiles = remember(pack.id, pack.files, installedSoundPaths) {
        pack.files.sortedWith(
            compareByDescending<VoicePackFile> { isFileInSoundDir(it) }
                .thenByDescending { it.size }
                .thenBy { it.relativePath.lowercase() }
        )
    }
    val inSoundFiles = remember(sortedFiles, installedSoundPaths) {
        sortedFiles.filter { isFileInSoundDir(it) }.map { it.relativePath }.toSet()
    }
    val zhFiles = remember(sortedFiles) {
        sortedFiles.filter {
            val low = it.relativePath.lowercase()
            low.contains("_zh.") || low.contains("_zh_") || low.contains("_cn.")
        }.map { it.relativePath }.toSet()
    }

    var selectedPreset by remember { mutableStateOf(VolumeBoostPreset.AUTO_BALANCE) }
    var overwriteExisting by remember { mutableStateOf(false) }
    var selectedRelPaths by remember(pack.id, installedSoundPaths) {
        mutableStateOf(
            if (inSoundFiles.isNotEmpty()) inSoundFiles
            else sortedFiles.map { it.relativePath }.toSet()
        )
    }
    var customNewName by remember(pack.id, selectedPreset) {
        mutableStateOf("${pack.name} (${selectedPreset.shortLabel})")
    }

    val selectedBytes = remember(sortedFiles, selectedRelPaths) {
        sortedFiles.filter { it.relativePath in selectedRelPaths }.sumOf { it.size }
    }
    val nativeReady = remember { NativeAudioBridge.isAvailable }

    NonDraggableBottomSheetDialog(
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = WtmColors.TechYellow,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "语音包音量增强",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = WtmColors.TextPrimary
                    )
                    Text(
                        text = pack.name,
                        fontSize = 12.sp,
                        color = WtmColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (nativeReady) {
                    StatusPill(text = "原生加速", color = WtmColors.SignalGreen)
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = WtmColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            HorizontalDivider(color = WtmColors.BorderSubtle)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "选择增强档位",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WtmColors.TextPrimary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = selectedPreset == preset,
                            onClick = { selectedPreset = preset },
                            shape = ObsidianShapes.Pill,
                            label = {
                                Text(
                                    text = if (preset == VolumeBoostPreset.AUTO_BALANCE) "智能均衡 (推荐)" else preset.shortLabel,
                                    fontSize = 12.sp
                                )
                            }
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ObsidianShapes.ButtonCompact)
                        .background(WtmColors.BgDark)
                        .border(0.75.dp, WtmColors.BorderSubtle, ObsidianShapes.ButtonCompact)
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = selectedPreset.description,
                        fontSize = 11.5.sp,
                        lineHeight = 16.5.sp,
                        color = WtmColors.TextSecondary
                    )
                }
            }

            // Per-file selector with game sound/ folder existence badges
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "选择增强文件 (${selectedRelPaths.size}/${sortedFiles.size} · ${formatFileSize(selectedBytes)})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WtmColors.TextPrimary
                    )
                    if (installedSoundPaths.isNotEmpty() && inSoundFiles.isNotEmpty()) {
                        StatusPill(
                            text = "sound 已有 ${inSoundFiles.size} 个",
                            color = WtmColors.SignalGreen
                        )
                    }
                }

                if (sortedFiles.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (inSoundFiles.isNotEmpty() && inSoundFiles.size < sortedFiles.size) {
                            FilterChip(
                                selected = selectedRelPaths == inSoundFiles,
                                onClick = { selectedRelPaths = inSoundFiles },
                                shape = ObsidianShapes.Pill,
                                label = { Text("仅选 sound 已有 (${inSoundFiles.size})", fontSize = 11.5.sp) }
                            )
                        }
                        if (zhFiles.isNotEmpty() && zhFiles.size < sortedFiles.size) {
                            FilterChip(
                                selected = selectedRelPaths == zhFiles,
                                onClick = { selectedRelPaths = zhFiles },
                                shape = ObsidianShapes.Pill,
                                label = { Text("仅选中文 (_zh)", fontSize = 11.5.sp) }
                            )
                        }
                        val allSet = sortedFiles.map { it.relativePath }.toSet()
                        FilterChip(
                            selected = selectedRelPaths.size == sortedFiles.size,
                            onClick = {
                                selectedRelPaths = if (selectedRelPaths.size == sortedFiles.size) emptySet() else allSet
                            },
                            shape = ObsidianShapes.Pill,
                            label = {
                                Text(
                                    text = if (selectedRelPaths.size == sortedFiles.size) "取消全选" else "全选 (${sortedFiles.size})",
                                    fontSize = 11.5.sp
                                )
                            }
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 188.dp)
                        .clip(ObsidianShapes.ButtonCompact)
                        .background(WtmColors.BgDark)
                        .border(0.75.dp, WtmColors.BorderSubtle, ObsidianShapes.ButtonCompact)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp)
                ) {
                    sortedFiles.forEachIndexed { idx, pf ->
                        val checked = pf.relativePath in selectedRelPaths
                        val existsInSound = isFileInSoundDir(pf)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedRelPaths = if (checked) {
                                        selectedRelPaths - pf.relativePath
                                    } else {
                                        selectedRelPaths + pf.relativePath
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (checked) WtmColors.TechYellow else WtmColors.TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = pf.relativePath.substringAfterLast('/'),
                                    fontSize = 12.sp,
                                    fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (checked) WtmColors.TextPrimary else WtmColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatFileSize(pf.size),
                                    fontSize = 10.5.sp,
                                    color = WtmColors.TextMuted
                                )
                            }
                            when {
                                existsInSound -> StatusPill(text = "已在 sound 目录", color = WtmColors.SignalGreen)
                                installedSoundPaths.isNotEmpty() -> StatusPill(text = "sound 无此文件", color = WtmColors.TextMuted)
                                else -> StatusPill(text = "未扫描目录", color = WtmColors.TextMuted)
                            }
                        }
                        if (idx < sortedFiles.lastIndex) {
                            HorizontalDivider(
                                color = WtmColors.BorderSubtle,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            )
                        }
                    }
                }

                Text(
                    text = when {
                        installedSoundPaths.isEmpty() ->
                            "提示：尚未读取游戏 sound 目录；授权权限后将自动标注 sound 文件夹已有的 .bank 文件。未勾选文件将原样保留。"
                        inSoundFiles.isNotEmpty() ->
                            "提示：绿色标注为手机游戏 sound 文件夹已有文件（已优先默认勾选），只处理需要的文件可大幅缩短耗时；未勾选文件将原样保留。"
                        else ->
                            "提示：当前游戏 sound 文件夹未发现同名文件，请手动勾选需要增强的 .bank 文件；未勾选文件将原样保留。"
                    },
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                    color = WtmColors.TextMuted
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "保存方式",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WtmColors.TextPrimary
                )
                SaveModeOptionRow(
                    selected = !overwriteExisting,
                    title = "另存为新语音包（推荐）",
                    subtitle = "保留原始语音包，生成一份增强后的新包方便对比试听",
                    onClick = { overwriteExisting = false }
                )
                SaveModeOptionRow(
                    selected = overwriteExisting,
                    title = "直接覆盖当前语音包",
                    subtitle = "原地替换当前语音包内的音频文件，节省存储空间",
                    onClick = { overwriteExisting = true }
                )
            }

            AnimatedVisibility(visible = !overwriteExisting) {
                OutlinedTextField(
                    value = customNewName,
                    onValueChange = { customNewName = it },
                    label = { Text("新语音包名称") },
                    singleLine = true,
                    shape = ObsidianShapes.InputField,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            val selectedVorbisBytes = remember(sortedFiles, selectedRelPaths) {
                sortedFiles
                    .filter { it.relativePath in selectedRelPaths && it.fmodSummary.contains("Vorbis", ignoreCase = true) }
                    .sumOf { it.size }
            }
            val selectedNonVorbisBytes = (selectedBytes - selectedVorbisBytes).coerceAtLeast(0L)
            val unselectedBytes = (pack.totalSize - selectedBytes).coerceAtLeast(0L)
            val estimatedOutBytes = unselectedBytes + selectedNonVorbisBytes + selectedVorbisBytes * 3L

            if (selectedVorbisBytes > 0L) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ObsidianShapes.ButtonCompact)
                        .background(WtmColors.BgDark)
                        .border(0.75.dp, WtmColors.BorderSubtle, ObsidianShapes.ButtonCompact)
                        .padding(horizontal = 11.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "体积提示：勾选文件含 Vorbis 高压缩音频，增强后转为 FADPCM 编码体积约增至 3 倍（预计总包约 ${formatFileSize(estimatedOutBytes)}），建议仅勾选手游 sound 目录已有文件。",
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = WtmColors.TextSecondary
                    )
                }
            }

                Text(
                    text = if (nativeReady) {
                        "引擎：原生 C/C++ 多核音频加速已启用，重编码为手游原生 FADPCM 并自带软限幅防破音。"
                    } else {
                        "说明：将使用多核并行解码并重编码为手游原生 FADPCM 格式，内建软限幅器防止爆音。"
                    },
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = WtmColors.TextMuted
                )
            }

            HorizontalDivider(color = WtmColors.BorderSubtle)

            ObsidianGradientButton(
                text = when {
                    selectedRelPaths.isEmpty() -> "请至少勾选 1 个文件"
                    overwriteExisting -> "增强 ${selectedRelPaths.size} 个文件并覆盖原包"
                    else -> "增强 ${selectedRelPaths.size} 个文件并另存为新包"
                },
                icon = Icons.Rounded.VolumeUp,
                enabled = selectedRelPaths.isNotEmpty(),
                onClick = {
                    onConfirm(
                        selectedPreset,
                        overwriteExisting,
                        if (overwriteExisting) null else customNewName.trim(),
                        selectedRelPaths
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SaveModeOptionRow(
    selected: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ObsidianShapes.ButtonCompact)
            .background(if (selected) WtmColors.TechYellow.copy(alpha = 0.12f) else WtmColors.BgDark)
            .border(
                width = if (selected) 1.dp else 0.75.dp,
                color = if (selected) WtmColors.TechYellow.copy(alpha = 0.55f) else WtmColors.BorderSubtle,
                shape = ObsidianShapes.ButtonCompact
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) WtmColors.TechYellow else WtmColors.TextMuted,
            modifier = Modifier.size(19.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = WtmColors.TextPrimary
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                lineHeight = 15.5.sp,
                color = WtmColors.TextSecondary
            )
        }
    }
}

@Composable
private fun UnofficialBuildNoticeCard(
    report: AppIntegrityReport,
    onOpenOfficialRepo: () -> Unit,
    onDismissSession: () -> Unit,
    onDismissForever: () -> Unit
) {
    RunwayCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = LimeRunwayColors.PeachInk,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "非官方签名构建提醒",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LimeRunwayColors.PeachInk,
                    modifier = Modifier.weight(1f)
                )
                RunwayPill(
                    text = "可关闭",
                    containerColor = LimeRunwayColors.Well,
                    contentColor = LimeRunwayColors.Secondary
                )
            }
            Text(
                text = "当前安装包未匹配官方发布签名（${report.reasons.joinToString("；")}）。如为自行编译请忽略；若从第三方渠道获取，请警惕改名搬运或付费倒卖，原开源项目为 WTMVoiceTool（作者 NekoCeQ，GNU GPL-3.0 免费开源）。",
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = LimeRunwayColors.Secondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RunwayCapsuleButton(
                    text = "官方 GitHub",
                    icon = Icons.Rounded.OpenInNew,
                    containerColor = LimeRunwayColors.Surface,
                    contentColor = LimeRunwayColors.Ink,
                    height = 36.dp,
                    border = BorderStroke(1.dp, LimeRunwayColors.Hairline),
                    onClick = onOpenOfficialRepo
                )
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = onDismissSession,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("本次关闭", fontSize = 12.sp, color = LimeRunwayColors.Secondary)
                }
                TextButton(
                    onClick = onDismissForever,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("永久关闭", fontSize = 12.sp, color = LimeRunwayColors.Tertiary)
                }
            }
        }
    }
}

@Composable
private fun QuickStartChecklistCard(
    storageReady: Boolean,
    storageLabel: String?,
    overlayReady: Boolean,
    hasPacks: Boolean,
    onOpenSettings: () -> Unit,
    onRequestOverlay: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenGuide: () -> Unit,
    onDismiss: () -> Unit
) {
    val doneCount = listOf(storageReady, overlayReady, hasPacks).count { it }
    var expanded by remember { mutableStateOf(doneCount < 3) }
    val filledBandColor = if (WtmColors.IsLight) LimeRunwayColors.Pine else LimeRunwayColors.Lime

    RunwayCard {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Compact header bar (tap to expand details)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "快速配置",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = LimeRunwayColors.Ink
                    )
                    RunwayPill(
                        text = "$doneCount / 3",
                        containerColor = if (doneCount == 3) LimeRunwayColors.LimeSoft else LimeRunwayColors.Well,
                        contentColor = if (doneCount == 3) LimeRunwayColors.LimeInk else LimeRunwayColors.Secondary
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (expanded) "收起" else "详情",
                        fontSize = 12.sp,
                        color = LimeRunwayColors.Secondary
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = LimeRunwayColors.Secondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Countable 3-segment runway progress band (Lime Runway motif)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                listOf(storageReady, overlayReady, hasPacks).forEach { ready ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(8.dp)
                            .clip(ObsidianShapes.Pill)
                            .background(if (ready) filledBandColor else LimeRunwayColors.Well)
                    )
                }
            }

            // Compact 1-row status chips (tap any unfinished chip to jump straight there)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickStatusChip(
                    label = if (storageReady) (storageLabel ?: "权限") else "权限不可用",
                    done = storageReady,
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f)
                )
                QuickStatusChip(
                    label = "悬浮窗",
                    done = overlayReady,
                    onClick = onRequestOverlay,
                    modifier = Modifier.weight(1f)
                )
                QuickStatusChip(
                    label = "语音包",
                    done = hasPacks,
                    onClick = onOpenImport,
                    modifier = Modifier.weight(1f)
                )
            }

            // Expandable 3-step detail checklist
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(thickness = 0.5.dp, color = LimeRunwayColors.Hairline)
                    ChecklistStepRow(
                        title = "1. 授予目录读写权限",
                        subtitle = if (storageReady) "${storageLabel ?: "权限"} 已就绪" else "去设置开启 Root、Shizuku 或内置无线 ADB",
                        done = storageReady,
                        actionText = "去授权",
                        onClick = onOpenSettings
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = LimeRunwayColors.Hairline)
                    ChecklistStepRow(
                        title = "2. 开启悬浮窗权限",
                        subtitle = if (overlayReady) "已就绪，进入游戏主大厅后一键替换" else "用于游戏大厅内显示边缘「替换语音」按钮",
                        done = overlayReady,
                        actionText = "去开启",
                        onClick = onRequestOverlay
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = LimeRunwayColors.Hairline)
                    ChecklistStepRow(
                        title = "3. 导入或转换语音包",
                        subtitle = if (hasPacks) "语音包已就绪，点击上方安全启动即可使用" else "支持手游包导入与 PC 端游语音包无损移植",
                        done = hasPacks,
                        actionText = "去导入",
                        onClick = onOpenImport
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = LimeRunwayColors.Hairline)
                    ChecklistStepRow(
                        title = "4. 启动进入游戏主大厅再点悬浮窗替换",
                        subtitle = "配完前三步后点上方「安全启动」→ 等进入车库主大厅 → 点边缘「替换语音」变绿即生效",
                        done = false,
                        actionText = "看指引",
                        onClick = onOpenGuide
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val actionTint = if (WtmColors.IsLight) LimeRunwayColors.Pine else LimeRunwayColors.Lime
                        TextButton(
                            onClick = onOpenGuide,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Icon(
                                Icons.Rounded.HelpOutline,
                                contentDescription = null,
                                tint = actionTint,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("完整指南", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = actionTint)
                        }
                        TextButton(
                            onClick = onDismiss,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("不再显示", fontSize = 12.sp, color = LimeRunwayColors.Tertiary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickStatusChip(
    label: String,
    done: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (done) LimeRunwayColors.LimeSoft else LimeRunwayColors.PeachSoft
    val fgColor = if (done) LimeRunwayColors.LimeInk else LimeRunwayColors.PeachInk
    Row(
        modifier = modifier
            .clip(ObsidianShapes.Pill)
            .background(bgColor)
            .clickable(enabled = !done, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = fgColor,
            modifier = Modifier.size(13.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ChecklistStepRow(
    title: String,
    subtitle: String,
    done: Boolean,
    actionText: String,
    onClick: () -> Unit
) {
    val actionTint = if (WtmColors.IsLight) LimeRunwayColors.Pine else LimeRunwayColors.Lime
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = !done, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (done) LimeRunwayColors.LimeInk else LimeRunwayColors.PeachInk,
            modifier = Modifier.size(19.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (done) LimeRunwayColors.Secondary else LimeRunwayColors.Ink
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = if (done) LimeRunwayColors.LimeInk else LimeRunwayColors.Secondary
            )
        }
        if (!done) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = actionText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = actionTint
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = actionTint,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun FirstLaunchStepLine(
    step: String,
    title: String,
    detail: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(WtmColors.TechYellow.copy(alpha = 0.16f))
                .border(1.dp, WtmColors.TechYellow.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = step,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = WtmColors.TechYellow
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = WtmColors.TextPrimary
            )
            Text(
                text = detail,
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
                color = WtmColors.TextSecondary
            )
        }
    }
}

@Composable
private fun NonDraggableBottomSheetDialog(
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit
) {
    // Capture the host Activity's true navigation bar height before entering the separate Dialog window.
    val hostNavBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val maxSheetHeight = (LocalConfiguration.current.screenHeightDp * 0.82f).dp
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let { w ->
                w.setGravity(android.view.Gravity.BOTTOM)
                w.setLayout(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                )
                w.setBackgroundDrawableResource(android.R.color.transparent)
                w.setDimAmount(0.56f)
            }
        }
        val dialogNavBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val effectiveBottomInset = if (hostNavBarBottom >= dialogNavBarBottom) {
            hostNavBarBottom
        } else {
            dialogNavBarBottom
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .heightIn(max = maxSheetHeight),
            color = WtmColors.SurfaceElevated,
            shape = ObsidianShapes.SheetTop,
            tonalElevation = 6.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = effectiveBottomInset)
            ) {
                content()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CorruptedBankBottomSheet(
    title: String,
    description: String,
    advice: String,
    primaryButtonText: String,
    secondaryButtonText: String?,
    onDismiss: () -> Unit,
    onPrimaryClick: () -> Unit,
    onSecondaryClick: (() -> Unit)?
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = WtmColors.AlertCrimson
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = WtmColors.AlertCrimson
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = WtmColors.TextPrimary,
                lineHeight = 19.sp
            )
            Text(
                text = advice,
                style = MaterialTheme.typography.bodySmall,
                color = WtmColors.TextSecondary,
                lineHeight = 19.sp
            )
            ObsidianGradientButton(
                text = primaryButtonText,
                icon = Icons.Rounded.AutoFixHigh,
                onClick = onPrimaryClick,
                modifier = Modifier.fillMaxWidth()
            )
            if (secondaryButtonText != null && onSecondaryClick != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onSecondaryClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = ObsidianShapes.ButtonPrimary
                    ) {
                        Text(secondaryButtonText, color = WtmColors.AlertCrimson, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = ObsidianShapes.ButtonPrimary
                    ) {
                        Text("取消", fontWeight = FontWeight.SemiBold)
                    }
                }
            } else {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = ObsidianShapes.ButtonPrimary
                ) {
                    Text("暂不处理", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
