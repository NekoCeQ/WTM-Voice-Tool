package com.wtmt.voicechanger.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.wtmt.voicechanger.ui.components.EmptyStateCard
import com.wtmt.voicechanger.ui.components.LocalSpotlightRegistry
import com.wtmt.voicechanger.ui.components.NonDraggableBottomSheetDialog
import com.wtmt.voicechanger.ui.components.GlassCard
import com.wtmt.voicechanger.ui.components.ObsidianGradientButton
import com.wtmt.voicechanger.ui.components.PackCategoryIndicatorRow
import com.wtmt.voicechanger.ui.components.PulsingStatusDot
import com.wtmt.voicechanger.ui.components.SectionHeader
import com.wtmt.voicechanger.ui.components.SheetActionRow
import com.wtmt.voicechanger.ui.components.SheetHeader
import com.wtmt.voicechanger.ui.components.SpotlightTarget
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.consumeHorizontalOverscroll
import com.wtmt.voicechanger.ui.components.formatFileSize
import com.wtmt.voicechanger.ui.components.sheetInnerCardColor
import com.wtmt.voicechanger.ui.components.spotlightTarget
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import com.wtmt.voicechanger.ui.components.wtmFilterChipBorder
import com.wtmt.voicechanger.ui.components.wtmFilterChipColors
import com.wtmt.voicechanger.ui.components.wtmOutlinedTextFieldColors
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import com.wtmt.voicechanger.ui.theme.WtmTextStyles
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
    onBoostPackVolume: (String, VolumeBoostPreset, Boolean, String?, Set<String>?, Boolean) -> Unit,
    onOpenPackFileInStudio: (String, String) -> Unit,
    onOpenPcAdapter: () -> Unit,
    onExpandTopBar: () -> Unit = {},
    scrollToTopTick: Int = 0,
    topBarCollapsePx: Float = 0f,
    onTopScrollOffsetChanged: (Float) -> Unit = {},
    spotlightTarget: SpotlightTarget? = null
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
    var packCategoryFilter by remember { mutableStateOf(0) } // 0=全部 1=车组语音 2=音效包
    var integrityBannerDismissedSession by remember { mutableStateOf(false) }

    val filteredPacks = remember(packs, packCategoryFilter) {
        if (packs.size < 4) {
            packs
        } else {
            packs.filter { pack ->
                val isCannonOnly = PackContentDetector.isCannonOnlyPack(pack)
                when (packCategoryFilter) {
                    1 -> !isCannonOnly
                    2 -> isCannonOnly
                    else -> true
                }
            }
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

    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTopTick) {
        if (scrollToTopTick > 0) {
            listState.scrollToItem(0, 0)
            onExpandTopBar()
        }
    }
    LaunchedEffect(listState, topBarCollapsePx) {
        if (topBarCollapsePx <= 0f) return@LaunchedEffect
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
    val showUnofficialBanner = integrityReport.isUnofficialRelease &&
        !config.integrityBannerDismissed &&
        !integrityBannerDismissedSession
    val allSetupDone = storageOverview.isReady &&
        (!config.enableFloatingOverlay || hasOverlayPermission) &&
        packs.isNotEmpty()
    val showQuickStart = !config.onboardingDismissed && !allSetupDone
    val cannonOnlyCount = remember(packs) {
        packs.count { PackContentDetector.isCannonOnlyPack(it) }
    }

    val spotlightRegistry = LocalSpotlightRegistry.current
    LaunchedEffect(spotlightTarget, showUnofficialBanner, showQuickStart, hotSwapStatus.isRunning) {
        when (spotlightTarget) {
            SpotlightTarget.TOP_PERMISSION_STATUS,
            SpotlightTarget.TOP_HELP_BUTTON -> {
                if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
                    listState.scrollToItem(0, 0)
                }
                onExpandTopBar()
                withFrameNanos {}
                withFrameNanos {}
                if (spotlightRegistry?.isPositioning == true) {
                    spotlightRegistry.setPositioning(false)
                }
                return@LaunchedEffect
            }
            SpotlightTarget.HOME_HERO_CONSOLE,
            SpotlightTarget.HOME_IMPORT_BUTTON -> Unit
            else -> return@LaunchedEffect
        }
        val (targetIdx, scrollOffset) = when (spotlightTarget) {
            SpotlightTarget.HOME_HERO_CONSOLE -> 0 to 0
            SpotlightTarget.HOME_IMPORT_BUTTON -> {
                val importHeaderIndex = (if (showUnofficialBanner) 1 else 0) +
                    1 +
                    (if (showQuickStart) 1 else 0) +
                    (if (hotSwapStatus.isRunning) 1 else 0)
                importHeaderIndex to -24
            }
            else -> return@LaunchedEffect
        }
        onExpandTopBar()
        withFrameNanos {}
        val layoutInfo = listState.layoutInfo
        val visible = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIdx }
        val fullyInSafeViewport = visible != null &&
            visible.offset > layoutInfo.viewportStartOffset + 24 &&
            (visible.offset + visible.size) < layoutInfo.viewportEndOffset - 24
        if (!fullyInSafeViewport) {
            if (spotlightRegistry?.isPositioning != true) {
                spotlightRegistry?.setPositioning(true)
            }
            delay(190L)
            listState.scrollToItem(index = targetIdx, scrollOffset = scrollOffset)
            withFrameNanos {}
            withFrameNanos {}
            spotlightRegistry?.setPositioning(false)
        } else {
            if (spotlightRegistry?.isPositioning == true) {
                withFrameNanos {}
                spotlightRegistry.setPositioning(false)
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 0. Dismissible Unofficial / Repackaged Build Provenance Notice (only shown for unofficial Release builds)
        if (showUnofficialBanner) {
            item(contentType = "unofficial_banner") {
                UnofficialBuildNoticeCard(
                    report = integrityReport,
                    onOpenOfficialRepo = onOpenOfficialRepo,
                    onDismissSession = { integrityBannerDismissedSession = true },
                    onDismissForever = onDismissIntegrityBannerPermanently
                )
            }
        }

        // 1. Hero Launcher Console
        item(contentType = "hero") {
            LauncherHeroCard(
                modifier = Modifier.spotlightTarget(SpotlightTarget.HOME_HERO_CONSOLE),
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
        if (showQuickStart) {
            item(contentType = "quick_start") {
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
            item(contentType = "hotswap_live") {
                GlassCard(
                    borderColor = WtmColors.TechYellow.copy(alpha = 0.45f),
                    containerColor = WtmColors.SurfaceElevated,
                    shape = ObsidianShapes.CardMedium
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PulsingStatusDot(
                                    color = when (hotSwapStatus.stage) {
                                        HotSwapStage.REPLACED -> WtmColors.SignalGreen
                                        HotSwapStage.ERROR -> WtmColors.AlertCrimson
                                        else -> WtmColors.TechYellow
                                    },
                                    isPulsing = hotSwapStatus.stage != HotSwapStage.ERROR
                                )
                                Column {
                                    Text(
                                        text = "后台守护中 · ${hotSwapStatus.packName}",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = WtmColors.TechYellow,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = hotSwapStatus.detail.ifBlank { hotSwapStatus.stage.label },
                                        fontSize = 11.5.sp,
                                        color = WtmColors.TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(onClick = onStopHotSwap) {
                                Icon(Icons.Rounded.Close, contentDescription = "关闭守护", tint = WtmColors.TextSecondary)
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
                                    OutlinedButton(
                                        onClick = onTriggerHotSwapRestore,
                                        modifier = Modifier.weight(1f).height(36.dp),
                                        shape = ObsidianShapes.ButtonCompact,
                                        contentPadding = PaddingValues(horizontal = 10.dp)
                                    ) {
                                        Text("立即还原原版", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = onTriggerHotSwapReplace,
                                        modifier = Modifier.weight(1f).height(36.dp),
                                        shape = ObsidianShapes.ButtonCompact,
                                        contentPadding = PaddingValues(horizontal = 10.dp)
                                    ) {
                                        Text(
                                            if (hotSwapStatus.stage == HotSwapStage.ERROR) "重试替换语音" else "已进大厅 · 立即替换",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = WtmColors.TechYellow
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Voice Packs Section Header
        item(contentType = "section_header") {
            SectionHeader(
                title = if (packs.size >= 4 && packCategoryFilter != 0) {
                    "我的语音包 (${filteredPacks.size}/${packs.size})"
                } else {
                    "我的语音包 (${packs.size})"
                },
                subtitle = "轻点选中启动，音效包可与普通语音包同时叠加",
                trailing = {
                    Row(
                        modifier = Modifier
                            .spotlightTarget(SpotlightTarget.HOME_IMPORT_BUTTON)
                            .clip(ObsidianShapes.Pill)
                            .background(WtmColors.TechYellow.copy(alpha = 0.14f))
                            .border(1.dp, WtmColors.TechYellow.copy(alpha = 0.35f), ObsidianShapes.Pill)
                            .clickable { showImportSheet = true }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = null,
                            tint = WtmColors.TechYellow,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "导入",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WtmColors.TechYellow
                        )
                    }
                }
            )
        }

        if (packs.isEmpty()) {
            item(contentType = "empty_state") {
                EmptyLibraryCard(onOpenImport = { showImportSheet = true })
            }
        } else {
            if (packs.size >= 4) {
                item(contentType = "filter_chips") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .consumeHorizontalOverscroll()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = packCategoryFilter == 0,
                            onClick = { packCategoryFilter = 0; onExpandTopBar() },
                            shape = ObsidianShapes.Pill,
                            colors = wtmFilterChipColors(inSheetOrCard = false),
                            border = wtmFilterChipBorder(selected = packCategoryFilter == 0),
                            label = { Text("全部 (${packs.size})", fontSize = 11.5.sp) }
                        )
                        FilterChip(
                            selected = packCategoryFilter == 1,
                            onClick = { packCategoryFilter = 1; onExpandTopBar() },
                            shape = ObsidianShapes.Pill,
                            colors = wtmFilterChipColors(inSheetOrCard = false),
                            border = wtmFilterChipBorder(selected = packCategoryFilter == 1),
                            label = { Text("车组语音 (${packs.size - cannonOnlyCount})", fontSize = 11.5.sp) }
                        )
                        FilterChip(
                            selected = packCategoryFilter == 2,
                            onClick = { packCategoryFilter = 2; onExpandTopBar() },
                            shape = ObsidianShapes.Pill,
                            colors = wtmFilterChipColors(inSheetOrCard = false),
                            border = wtmFilterChipBorder(selected = packCategoryFilter == 2),
                            label = { Text("音效包 ($cannonOnlyCount)", fontSize = 11.5.sp) }
                        )
                    }
                }
            }

            if (filteredPacks.isEmpty()) {
                item(contentType = "empty_state") {
                    GlassCard {
                        Text(
                            text = "当前分类下暂无语音包，可切换「全部」查看。",
                            modifier = Modifier.padding(18.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = WtmColors.TextSecondary
                        )
                    }
                }
            } else {
                items(filteredPacks, key = { it.id }, contentType = { "pack_row" }) { pack ->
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
                        onMoreClick = { menuPack = pack },
                        modifier = Modifier.animateItem()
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
                    fontWeight = FontWeight.SemiBold,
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
                    tint = WtmColors.TextSecondary,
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
                        fontWeight = FontWeight.SemiBold,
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
                    fontWeight = FontWeight.SemiBold,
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
        NonDraggableBottomSheetDialog(
            onDismissRequest = { firstLaunchGuidePack = null },
            heightFraction = 0.82f
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SheetHeader(
                    title = "首次启动必看：大厅替换步骤",
                    subtitle = "本次提示仅展示一次，以后点击启动将直接执行",
                    icon = Icons.Rounded.RocketLaunch,
                    iconTint = WtmColors.TextSecondary,
                    onClose = { firstLaunchGuidePack = null }
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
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
                        containerColor = sheetInnerCardColor(),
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
                }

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
        val amberColor = WtmColors.WarningAmber

        NonDraggableBottomSheetDialog(
            onDismissRequest = { menuPack = null },
            heightFraction = 0.82f
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 16.dp)
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)) {
                    SheetHeader(
                        title = pack.name,
                        subtitle = buildString {
                            append("${pack.files.size} 个文件 · ${formatFileSize(pack.totalSize)} · ${pack.sourceType.label}")
                            if (menuLangBadge != null) append(" · 覆盖 $menuLangBadge")
                        },
                        onClose = { menuPack = null }
                    )
                    Spacer(Modifier.height(6.dp))
                    PackCategoryIndicatorRow(categories = menuCategories)
                }
                HorizontalDivider(color = WtmColors.BorderSubtle, modifier = Modifier.padding(vertical = 6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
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
                                    fontWeight = FontWeight.SemiBold,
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
                        tint = WtmColors.TextSecondary,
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
                SheetHeader(
                    title = "${pack.name} · 文件清单 (${pack.files.size})",
                    onClose = { inspectingPack = null }
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(pack.files, key = { it.relativePath }) { pf ->
                        GlassCard(
                            containerColor = sheetInnerCardColor(),
                            shape = ObsidianShapes.CardMedium,
                            modifier = Modifier.animateItem()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = pf.relativePath,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WtmColors.TextPrimary
                                )
                                Text(
                                    text = "${formatFileSize(pf.size)} · ${pf.fmodSummary}",
                                    style = MaterialTheme.typography.bodySmall,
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
            title = { Text("立即写入「${pack.name}」？", fontWeight = FontWeight.SemiBold) },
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
                    Text("确认写入", fontWeight = FontWeight.SemiBold)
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
            title = { Text("永久关闭主卡片提示？", fontWeight = FontWeight.SemiBold) },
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
                    Text("永久关闭", fontWeight = FontWeight.SemiBold)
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
            title = { Text("一键还原原版语音？", fontWeight = FontWeight.SemiBold) },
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
                    Text("立即还原", fontWeight = FontWeight.SemiBold)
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
            onConfirm = { preset, overwrite, newName, selectedFiles, suppressNoise ->
                boostingPack = null
                onBoostPackVolume(pack.id, preset, overwrite, newName, selectedFiles, suppressNoise)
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
            title = { Text("删除「${pack.name}」？", fontWeight = FontWeight.SemiBold) },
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
                    Text("删除", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingPack = null }) { Text("取消") }
            }
        )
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
    onRequestRestore: () -> Unit,
    modifier: Modifier = Modifier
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
    val amberColor = WtmColors.WarningAmber

    GlassCard(
        modifier = modifier,
        borderColor = when {
            !storageOverview.isReady -> WtmColors.AlertCrimson.copy(alpha = 0.45f)
            isActiveNow -> WtmColors.SignalGreen.copy(alpha = if (WtmColors.IsLight) 0.55f else 0.72f)
            WtmColors.IsLight -> WtmColors.BorderGlass
            else -> WtmColors.BorderGlass
        },
        containerColor = WtmColors.SurfaceDark
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isActiveNow) {
                        Modifier.background(
                            Brush.verticalGradient(
                                listOf(
                                    WtmColors.SignalGreen.copy(alpha = if (WtmColors.IsLight) 0.06f else 0.10f),
                                    Color.Transparent
                                )
                            )
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Top telemetry strip (permission status already shown in top-right app bar)
                val showTopPills = isActiveNow ||
                    storageOverview.isReady ||
                    backupManifest.entries.isNotEmpty() ||
                    selectedNeedsReAdapt
                if (showTopPills) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .consumeHorizontalOverscroll()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isActiveNow) {
                            StatusPill(
                                text = "已替换生效",
                                color = WtmColors.SignalGreen
                            )
                        } else if (storageOverview.isReady) {
                            StatusPill(
                                text = "当前为原版语音",
                                color = WtmColors.TextMuted
                            )
                        }
                        if (backupManifest.entries.isNotEmpty()) {
                            StatusPill(
                                text = "已备份 ${backupManifest.entries.size} 原版",
                                color = WtmColors.ElectricCyan
                            )
                        }
                        if (selectedNeedsReAdapt) {
                            Box(
                                modifier = Modifier
                                    .clip(ObsidianShapes.Pill)
                                    .clickable(onClick = onOpenSelectedPackMenu)
                            ) {
                                StatusPill(
                                    text = "建议重新适配",
                                    color = amberColor
                                )
                            }
                        }
                    }
                }

                // Prominent Active Replaced Status Banner (borderless soft fill)
                if (activePacks.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ObsidianShapes.CardMedium)
                            .background(WtmColors.SignalGreen.copy(alpha = if (WtmColors.IsLight) 0.11f else 0.15f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = WtmColors.SignalGreen,
                            modifier = Modifier.size(18.dp)
                        )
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
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.SignalGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isSelectedActive) {
                                    "已写入 $activeTotalFiles 个音频文件，随时可点下方「还原原版」"
                                } else {
                                    "已改选「$selectedCombinedName」，下次启动并在大厅替换即可切换"
                                },
                                fontSize = 11.sp,
                                lineHeight = 15.5.sp,
                                color = WtmColors.TextSecondary
                            )
                        }
                    }
                }

                // Selected Pack Display (single pack OR stacked Voice + Cannon dual-slot)
                if (isDualSelected) {
                    val voicePack = selectedVoicePack!!
                    val cannonPack = selectedCannonPack!!
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "已选启动组合（语音 + 音效同时生效）",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = WtmColors.TextSecondary
                        )
                        HeroStackedSlotRow(
                            slotLabel = "语音",
                            slotColor = WtmColors.TechYellow,
                            packName = voicePack.name,
                            metaText = buildString {
                                append("${voicePack.files.size} 文件 · ${formatFileSize(voicePack.totalSize)}")
                                if (selectedLangBadge != null) append(" · 覆盖 $selectedLangBadge")
                            },
                            onRemove = onClearSelectedVoiceSlot
                        )
                        HeroStackedSlotRow(
                            slotLabel = "音效",
                            slotColor = amberColor,
                            packName = cannonPack.name,
                            metaText = "${cannonPack.files.size} 文件 · ${formatFileSize(cannonPack.totalSize)}",
                            onRemove = onClearSelectedCannonSlot
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = when {
                                primaryPack == null -> "等待导入语音包"
                                selectedCannonPack != null && selectedVoicePack == null -> "已选启动音效包（可再点一个语音包叠加）"
                                else -> "已选启动语音包"
                            },
                            fontSize = 12.sp,
                            color = WtmColors.TextSecondary
                        )
                        Text(
                            text = primaryPack?.name ?: "尚未导入任何语音包",
                            fontSize = 26.sp,
                            lineHeight = 32.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WtmColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                primaryPack == null -> "导入 ZIP 或 .bank 语音包后，即可一键安全启动并在大厅热替换"
                                selectedLangBadge != null -> "${primaryPack.files.size} 个文件 · ${formatFileSize(primaryPack.totalSize)} · 覆盖 $selectedLangBadge"
                                else -> "${primaryPack.files.size} 个文件 · ${formatFileSize(primaryPack.totalSize)}"
                            },
                            fontSize = 12.sp,
                            color = WtmColors.TextSecondary
                        )
                    }
                }

                // Compact 3-Step Visual Flow Strip (clean divider, no nested border box)
                AnimatedVisibility(
                    visible = showFlowTip && storageOverview.isReady && selectedPacks.isNotEmpty(),
                    enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(200)),
                    exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(160))
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        HorizontalDivider(thickness = 0.5.dp, color = WtmColors.BorderSubtle)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(ObsidianShapes.ButtonCompact)
                                    .clickable(onClick = onOpenGuide)
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "1.安全启动  →  2.进游戏主大厅  →  3.点悬浮窗替换",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = WtmColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.HelpOutline,
                                    contentDescription = "查看指引",
                                    tint = WtmColors.TextSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onRequestDismissFlowTip),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "永久关闭提示",
                                    tint = WtmColors.TextMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }

                // Primary 1-Tap Action
                when {
                    !storageOverview.isReady -> {
                        val reason = storageOverview.selectedStatus?.message
                            ?: "当前所选权限「${storageOverview.selectedMode.shortLabel}」不可用，请前往设置处理或切换其他权限"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ObsidianShapes.ButtonCompact)
                                .background(WtmColors.AlertCrimson.copy(alpha = 0.12f))
                                .border(0.75.dp, WtmColors.AlertCrimson.copy(alpha = 0.38f), ObsidianShapes.ButtonCompact)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = WtmColors.AlertCrimson,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "当前权限不可用：$reason",
                                fontSize = 11.5.sp,
                                lineHeight = 17.sp,
                                color = WtmColors.AlertCrimson
                            )
                        }
                        ObsidianGradientButton(
                            text = "去设置处理 ${storageOverview.selectedMode.shortLabel} 权限",
                            icon = Icons.Rounded.Security,
                            onClick = onOpenSettings,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    selectedPacks.isEmpty() -> {
                        ObsidianGradientButton(
                            text = "导入第一个语音包",
                            icon = Icons.Rounded.Add,
                            onClick = onOpenImport,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (backupManifest.hasBackupOrChanges) {
                            OutlinedButton(
                                onClick = onRequestRestore,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(40.dp),
                                shape = ObsidianShapes.ButtonCompact,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = WtmColors.AlertCrimson)
                            ) {
                                Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("还原原版语音", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                    else -> {
                        ObsidianGradientButton(
                            text = "安全启动 War Thunder Mobile",
                            icon = Icons.Rounded.RocketLaunch,
                            onClick = { onSafeLaunch(selectedPacks) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onOverlayOnly(selectedPacks) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp),
                                shape = ObsidianShapes.ButtonCompact,
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "游戏已开？仅挂悬浮按钮",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (backupManifest.hasBackupOrChanges) {
                                OutlinedButton(
                                    onClick = onRequestRestore,
                                    modifier = Modifier.height(40.dp),
                                    shape = ObsidianShapes.ButtonCompact,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = WtmColors.AlertCrimson),
                                    contentPadding = PaddingValues(horizontal = 12.dp)
                                ) {
                                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("还原原版", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                                }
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
    slotColor: Color,
    packName: String,
    metaText: String,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ObsidianShapes.CardMedium)
            .background(if (WtmColors.IsLight) WtmColors.BgDark else WtmColors.SurfaceHighlight)
            .border(
                width = 0.75.dp,
                color = if (WtmColors.IsLight) WtmColors.BorderSubtle else WtmColors.BorderGlass,
                shape = ObsidianShapes.CardMedium
            )
            .padding(start = 10.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StatusPill(text = slotLabel, color = slotColor)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = packName,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = WtmColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = metaText,
                fontSize = 11.sp,
                color = WtmColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "取消选择",
                tint = WtmColors.TextMuted,
                modifier = Modifier.size(15.dp)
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
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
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
    val amberColor = WtmColors.WarningAmber
    val selectedAccent = if (isCannonOnly) amberColor else WtmColors.TechYellow
    val metaLine = remember(pack.id, pack.sourceType, languageBadge, pack.files.size, pack.totalSize, pack.description) {
        buildList {
            add(pack.sourceType.label)
            if (languageBadge != null) add(languageBadge)
            add("${pack.files.size} 文件")
            add(formatFileSize(pack.totalSize))
            if (pack.description.isNotBlank()) add(pack.description)
        }.joinToString(" · ")
    }

    val rowInteraction = remember { MutableInteractionSource() }
    val isRowPressed by rowInteraction.collectIsPressedAsState()
    val rowScaleState = animateFloatAsState(
        targetValue = if (isRowPressed) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "pack_row_press_scale"
    )
    val animatedBorderColor by animateColorAsState(
        targetValue = when {
            isSelected -> selectedAccent.copy(alpha = if (WtmColors.IsLight) 0.90f else 0.95f)
            isActiveOnDisk -> WtmColors.SignalGreen.copy(alpha = 0.45f)
            else -> WtmColors.BorderSubtle
        },
        animationSpec = tween(durationMillis = 200),
        label = "pack_row_border"
    )

    GlassCard(
        borderColor = animatedBorderColor,
        borderWidth = if (isSelected) 2.5.dp else 1.dp,
        containerColor = if (isSelected) WtmColors.SurfaceElevated else WtmColors.SurfaceDark,
        shape = ObsidianShapes.CardMedium,
        modifier = modifier
            .graphicsLayer {
                val s = rowScaleState.value
                scaleX = s
                scaleY = s
            }
            .clip(ObsidianShapes.CardMedium)
            .clickable(
                interactionSource = rowInteraction,
                indication = null,
                onClick = onSelect
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (isSelected) selectedAccent else WtmColors.TextMuted,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = pack.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = WtmColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isActiveOnDisk) {
                        StatusPill(text = "当前已加载", color = WtmColors.SignalGreen)
                    } else if (isSelected && isDualSlotActive) {
                        StatusPill(
                            text = if (isCannonOnly) "已选 · 音效" else "已选 · 语音",
                            color = selectedAccent
                        )
                    } else if (needsReAdapt) {
                        StatusPill(text = "建议重新适配", color = amberColor)
                    }
                }
                if (needsReAdapt && (isActiveOnDisk || (isSelected && isDualSlotActive))) {
                    StatusPill(text = "建议重新适配", color = amberColor)
                }
                PackCategoryIndicatorRow(categories = packCategories)
                Text(
                    text = metaLine,
                    style = WtmTextStyles.TabularMeta,
                    color = WtmColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onMoreClick) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = "更多操作",
                    tint = WtmColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(onOpenImport: () -> Unit) {
    EmptyStateCard(
        icon = Icons.Rounded.GraphicEq,
        title = "语音包库为空",
        subtitle = "支持导入手游包、自动识别 PC 端游语音包，或前往「工坊」自制专属语音。",
        actionLabel = "选择本地文件导入",
        actionIcon = Icons.Rounded.Add,
        primaryAction = true,
        onActionClick = onOpenImport
    )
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
        title = { Text("编辑语音包信息", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true, shape = ObsidianShapes.InputField, colors = wtmOutlinedTextFieldColors())
                OutlinedTextField(value = author, onValueChange = { author = it }, label = { Text("作者") }, singleLine = true, shape = ObsidianShapes.InputField, colors = wtmOutlinedTextFieldColors())
                OutlinedTextField(value = version, onValueChange = { version = it }, label = { Text("版本") }, singleLine = true, shape = ObsidianShapes.InputField, colors = wtmOutlinedTextFieldColors())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("简介") }, maxLines = 3, shape = ObsidianShapes.InputField, colors = wtmOutlinedTextFieldColors())
            }
        },
        confirmButton = {
            Button(shape = ObsidianShapes.ButtonCompact, onClick = { onSave(name, author, version, desc) }) {
                Text("保存", fontWeight = FontWeight.SemiBold)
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
    onConfirm: (preset: VolumeBoostPreset, overwriteExisting: Boolean, newPackName: String?, selectedFiles: Set<String>, suppressNoise: Boolean) -> Unit
) {
    val presets = remember {
        listOf(
            VolumeBoostPreset.AUTO_BALANCE,
            VolumeBoostPreset.BOOST_3DB,
            VolumeBoostPreset.BOOST_6DB,
            VolumeBoostPreset.BOOST_9DB,
            VolumeBoostPreset.BOOST_12DB,
            VolumeBoostPreset.BOOST_15DB,
            VolumeBoostPreset.BOOST_18DB,
            VolumeBoostPreset.BOOST_21DB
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
    var suppressNoise by remember { mutableStateOf(true) }
    var overwriteExisting by remember { mutableStateOf(false) }
    var selectedRelPaths by remember(pack.id, installedSoundPaths) {
        mutableStateOf(
            if (inSoundFiles.isNotEmpty()) inSoundFiles
            else sortedFiles.map { it.relativePath }.toSet()
        )
    }
    var isNameEditedManually by remember(pack.id) { mutableStateOf(false) }
    var customNewName by remember(pack.id) {
        mutableStateOf("${pack.name} (${VolumeBoostPreset.AUTO_BALANCE.shortLabel})")
    }

    val selectedBytes = remember(sortedFiles, selectedRelPaths) {
        sortedFiles.filter { it.relativePath in selectedRelPaths }.sumOf { it.size }
    }
    val nativeReady = remember { NativeAudioBridge.isAvailable }
    val selectedVorbisBytes = remember(sortedFiles, selectedRelPaths) {
        sortedFiles
            .filter { it.relativePath in selectedRelPaths && it.fmodSummary.contains("Vorbis", ignoreCase = true) }
            .sumOf { it.size }
    }
    val selectedNonVorbisBytes = (selectedBytes - selectedVorbisBytes).coerceAtLeast(0L)
    val unselectedBytes = (pack.totalSize - selectedBytes).coerceAtLeast(0L)
    val estimatedOutBytes = unselectedBytes + selectedNonVorbisBytes + selectedVorbisBytes * 3L

    NonDraggableBottomSheetDialog(
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SheetHeader(
                title = "语音包音量增强",
                subtitle = pack.name,
                icon = Icons.Rounded.VolumeUp,
                iconTint = WtmColors.TextSecondary,
                trailing = if (nativeReady) {
                    { StatusPill(text = "原生加速", color = WtmColors.SignalGreen) }
                } else null,
                onClose = onDismiss
            )

            HorizontalDivider(color = WtmColors.BorderSubtle)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "preset_section") {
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
                                .consumeHorizontalOverscroll()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            presets.forEach { preset ->
                                FilterChip(
                                    selected = selectedPreset == preset,
                                    onClick = {
                                        selectedPreset = preset
                                        if (!isNameEditedManually) {
                                            customNewName = "${pack.name} (${preset.shortLabel})"
                                        }
                                    },
                                    shape = ObsidianShapes.Pill,
                                    colors = wtmFilterChipColors(inSheetOrCard = true),
                                    border = wtmFilterChipBorder(selected = selectedPreset == preset),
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
                                .background(sheetInnerCardColor())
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
                }

                item(key = "suppress_noise_toggle") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ObsidianShapes.ButtonCompact)
                            .background(sheetInnerCardColor())
                            .border(0.75.dp, WtmColors.BorderSubtle, ObsidianShapes.ButtonCompact)
                            .clickable { suppressNoise = !suppressNoise }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "抑制底噪（推荐）",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.TextPrimary
                            )
                            Text(
                                text = "增强音量时自动压低说话间隙的电流声与白噪，不影响正常人声",
                                fontSize = 11.sp,
                                lineHeight = 15.5.sp,
                                color = WtmColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = suppressNoise,
                            onCheckedChange = { suppressNoise = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = WtmColors.BgDark,
                                checkedTrackColor = WtmColors.TechYellow
                            )
                        )
                    }
                }

                item(key = "file_header") {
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
                                color = WtmColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 6.dp)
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
                                    .consumeHorizontalOverscroll()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (inSoundFiles.isNotEmpty() && inSoundFiles.size < sortedFiles.size) {
                                    FilterChip(
                                        selected = selectedRelPaths == inSoundFiles,
                                        onClick = { selectedRelPaths = inSoundFiles },
                                        shape = ObsidianShapes.Pill,
                                        colors = wtmFilterChipColors(inSheetOrCard = true),
                                        border = wtmFilterChipBorder(selected = selectedRelPaths == inSoundFiles),
                                        label = { Text("仅选 sound 已有 (${inSoundFiles.size})", fontSize = 11.5.sp) }
                                    )
                                }
                                if (zhFiles.isNotEmpty() && zhFiles.size < sortedFiles.size) {
                                    FilterChip(
                                        selected = selectedRelPaths == zhFiles,
                                        onClick = { selectedRelPaths = zhFiles },
                                        shape = ObsidianShapes.Pill,
                                        colors = wtmFilterChipColors(inSheetOrCard = true),
                                        border = wtmFilterChipBorder(selected = selectedRelPaths == zhFiles),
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
                                    colors = wtmFilterChipColors(inSheetOrCard = true),
                                    border = wtmFilterChipBorder(selected = selectedRelPaths.size == sortedFiles.size),
                                    label = {
                                        Text(
                                            text = if (selectedRelPaths.size == sortedFiles.size) "取消全选" else "全选 (${sortedFiles.size})",
                                            fontSize = 11.5.sp
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                itemsIndexed(sortedFiles, key = { _, pf -> pf.relativePath }) { _, pf ->
                    val checked = pf.relativePath in selectedRelPaths
                    val existsInSound = isFileInSoundDir(pf)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ObsidianShapes.ButtonCompact)
                            .background(WtmColors.BgDark)
                            .border(
                                width = 0.75.dp,
                                color = if (checked) WtmColors.TechYellow.copy(alpha = 0.42f) else WtmColors.BorderSubtle,
                                shape = ObsidianShapes.ButtonCompact
                            )
                            .clickable {
                                selectedRelPaths = if (checked) {
                                    selectedRelPaths - pf.relativePath
                                } else {
                                    selectedRelPaths + pf.relativePath
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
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
                }

                item(key = "file_hint") {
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

                item(key = "save_mode") {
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
                }

                if (!overwriteExisting) {
                    item(key = "new_name_input") {
                        OutlinedTextField(
                            value = customNewName,
                            onValueChange = {
                                isNameEditedManually = true
                                customNewName = it
                            },
                            label = { Text("新语音包名称") },
                            singleLine = true,
                            shape = ObsidianShapes.InputField,
                            colors = wtmOutlinedTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (selectedVorbisBytes > 0L) {
                    item(key = "vorbis_size_hint") {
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
                }

                item(key = "engine_note") {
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
                        selectedRelPaths,
                        suppressNoise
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
    GlassCard(
        borderColor = WtmColors.AlertCrimson.copy(alpha = 0.50f),
        containerColor = WtmColors.SurfaceElevated,
        shape = ObsidianShapes.CardMedium
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = WtmColors.AlertCrimson,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "非官方签名构建提醒",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WtmColors.AlertCrimson,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(text = "可关闭", color = WtmColors.TextMuted)
            }
            Text(
                text = "当前安装包未匹配官方发布签名（${report.reasons.joinToString("；")}）。如为自行编译请忽略；若从第三方渠道获取，请警惕改名搬运或付费倒卖，原开源项目为 WTMVoiceTool（作者 NekoCeQ，GNU GPL-3.0 免费开源）。",
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
                color = WtmColors.TextSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpenOfficialRepo,
                    shape = ObsidianShapes.Pill,
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("官方 GitHub", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = onDismissSession,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("本次关闭", fontSize = 11.5.sp, color = WtmColors.TextSecondary)
                }
                TextButton(
                    onClick = onDismissForever,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("永久关闭", fontSize = 11.5.sp, color = WtmColors.TextMuted)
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

    GlassCard(
        borderColor = WtmColors.BorderSubtle,
        containerColor = WtmColors.SurfaceElevated,
        shape = ObsidianShapes.CardMedium
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact header bar (tap to expand details)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ObsidianShapes.ButtonCompact)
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
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WtmColors.TextPrimary
                    )
                    StatusPill(text = "$doneCount / 3", color = WtmColors.TextSecondary)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (expanded) "收起" else "详情",
                        fontSize = 11.5.sp,
                        color = WtmColors.TextSecondary
                    )
                    val checklistArrowRotation by animateFloatAsState(
                        targetValue = if (expanded) 180f else 0f,
                        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                        label = "checklist_arrow_rot"
                    )
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = WtmColors.TextSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { rotationZ = checklistArrowRotation }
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
                    HorizontalDivider(color = WtmColors.BorderSubtle)
                    ChecklistStepRow(
                        title = "1. 授予目录读写权限",
                        subtitle = if (storageReady) "${storageLabel ?: "权限"} 已就绪" else "去设置开启 Shizuku、内置无线 ADB 或 Root",
                        done = storageReady,
                        actionText = "去授权",
                        onClick = onOpenSettings
                    )
                    HorizontalDivider(color = WtmColors.BorderSubtle)
                    ChecklistStepRow(
                        title = "2. 开启悬浮窗权限",
                        subtitle = if (overlayReady) "已就绪，进入游戏主大厅后一键替换" else "用于游戏大厅内显示边缘「替换语音」按钮",
                        done = overlayReady,
                        actionText = "去开启",
                        onClick = onRequestOverlay
                    )
                    HorizontalDivider(color = WtmColors.BorderSubtle)
                    ChecklistStepRow(
                        title = "3. 导入或转换语音包",
                        subtitle = if (hasPacks) "语音包已就绪，点击上方安全启动即可使用" else "支持手游包导入与 PC 端游语音包无损移植",
                        done = hasPacks,
                        actionText = "去导入",
                        onClick = onOpenImport
                    )
                    HorizontalDivider(color = WtmColors.BorderSubtle)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ObsidianShapes.ButtonCompact)
                            .background(WtmColors.SignalGreen.copy(alpha = 0.08f))
                            .border(0.75.dp, WtmColors.SignalGreen.copy(alpha = 0.28f), ObsidianShapes.ButtonCompact)
                            .clickable(onClick = onOpenGuide)
                            .padding(horizontal = 11.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "开始使用：进大厅再点悬浮窗替换",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.SignalGreen
                            )
                            Text(
                                text = "配完上面 3 项后点「安全启动」→ 等进入车库主大厅 → 点边缘「替换语音」变绿即生效",
                                fontSize = 11.sp,
                                lineHeight = 15.5.sp,
                                color = WtmColors.TextSecondary
                            )
                        }
                        Text(
                            text = "看指引",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WtmColors.SignalGreen
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onOpenGuide,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Icon(
                                Icons.Rounded.HelpOutline,
                                contentDescription = null,
                                tint = WtmColors.TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("完整指南", fontSize = 11.5.sp, color = WtmColors.TextSecondary)
                        }
                        TextButton(
                            onClick = onDismiss,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("不再显示", fontSize = 11.5.sp, color = WtmColors.TextMuted)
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
    val accent = if (done) WtmColors.SignalGreen else WtmColors.TechYellow
    Row(
        modifier = modifier
            .clip(ObsidianShapes.Pill)
            .background(accent.copy(alpha = if (done) 0.12f else 0.14f))
            .border(0.75.dp, accent.copy(alpha = if (done) 0.32f else 0.42f), ObsidianShapes.Pill)
            .clickable(enabled = !done, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(13.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (done) WtmColors.SignalGreen else WtmColors.TextPrimary,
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ObsidianShapes.ButtonCompact)
            .clickable(enabled = !done, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (done) WtmColors.SignalGreen else WtmColors.TechYellow,
            modifier = Modifier.size(19.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (done) WtmColors.TextSecondary else WtmColors.TextPrimary
            )
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                color = if (done) WtmColors.SignalGreen else WtmColors.TextSecondary
            )
        }
        if (!done) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = actionText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WtmColors.TechYellow
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = WtmColors.TechYellow,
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
                .background(WtmColors.SurfaceHighlight),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = step,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = WtmColors.TextSecondary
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
                    fontWeight = FontWeight.SemiBold,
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
