package com.wtmt.voicechanger

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wtmt.voicechanger.storage.ShizukuStorageProvider
import com.wtmt.voicechanger.storage.StorageOverview
import com.wtmt.voicechanger.ui.AppTab
import com.wtmt.voicechanger.ui.MainViewModel
import com.wtmt.voicechanger.ui.WorkshopSubTab
import com.wtmt.voicechanger.ui.components.BusyOverlayDialog
import com.wtmt.voicechanger.ui.components.GlassCard
import com.wtmt.voicechanger.ui.components.LeveledSnackbarVisuals
import com.wtmt.voicechanger.ui.components.LocalLiquidGlassEnabled
import com.wtmt.voicechanger.ui.components.LocalSpotlightRegistry
import com.wtmt.voicechanger.ui.components.NonDraggableBottomSheetDialog
import com.wtmt.voicechanger.ui.components.ObsidianAmbientBackground
import com.wtmt.voicechanger.ui.components.ObsidianGradientButton
import com.wtmt.voicechanger.ui.components.ObsidianSegmentedBar
import com.wtmt.voicechanger.ui.components.ObsidianSnackbar
import com.wtmt.voicechanger.ui.components.OnboardingQuizResult
import com.wtmt.voicechanger.ui.components.QuickGuideBottomSheet
import com.wtmt.voicechanger.ui.components.SheetHeader
import com.wtmt.voicechanger.ui.components.SpotlightGuideOverlay
import com.wtmt.voicechanger.ui.components.SpotlightRegistry
import com.wtmt.voicechanger.ui.components.SpotlightTarget
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.WelcomeOnboardingScreen
import com.wtmt.voicechanger.ui.components.buildSpotlightSteps
import com.wtmt.voicechanger.ui.components.formatFileSize
import com.wtmt.voicechanger.ui.components.sheetInnerCardColor
import com.wtmt.voicechanger.ui.components.spotlightTarget
import com.wtmt.voicechanger.ui.screens.AboutSubScreen
import com.wtmt.voicechanger.ui.screens.GameFilesScreen
import com.wtmt.voicechanger.ui.screens.PacksScreen
import com.wtmt.voicechanger.ui.screens.PcAdapterScreen
import com.wtmt.voicechanger.ui.screens.SettingsScreen
import com.wtmt.voicechanger.ui.screens.VoiceStudioScreen
import com.wtmt.voicechanger.ui.screens.WtLiveScreen
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import com.wtmt.voicechanger.ui.theme.WtmTheme
import com.wtmt.voicechanger.ui.theme.resolveIsLightTheme
import com.wtmt.voicechanger.update.AppReleaseInfo
import com.wtmt.voicechanger.update.UpdateChecker
import com.wtmt.voicechanger.util.AppIntegrityVerifier
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import rikka.shizuku.Shizuku
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private var pendingStudioSlotIndex: Int = -1
    private var hasOverlayPermission by mutableStateOf(false)

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    private val shizukuPermissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == ShizukuStorageProvider.SHIZUKU_PERMISSION_REQUEST_CODE) {
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                viewModel.refreshStorageAndGameDir()
            }
        }
    }

    private val shizukuBinderReceivedListener = Shizuku.OnBinderReceivedListener {
        viewModel.refreshStorageAndGameDir()
    }

    private val shizukuBinderDeadListener = Shizuku.OnBinderDeadListener {
        viewModel.onShizukuBinderDead()
    }

    // File pickers
    private val importZipLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.smartImportZip(it) }
    }

    private val importBanksLauncher = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importBankFiles(uris, "导入 Bank 语音包")
        }
    }

    private val importFolderLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { viewModel.importFolderPack(it) }
    }

    private val pcZipLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.inspectPcZip(it) }
    }

    private val pcFolderLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { viewModel.inspectPcFolder(it) }
    }

    private val studioLocalBankLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.openLocalBankUriInStudio(it) }
    }

    private val studioSlotAudioLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val slot = pendingStudioSlotIndex
        pendingStudioSlotIndex = -1
        if (uri != null && slot >= 0) {
            viewModel.replaceStudioSlot(slot, uri)
        }
    }

    private val studioBatchFolderLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { viewModel.batchReplaceStudioFromFolder(it) }
    }

    private val safTreeLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        res.data?.data?.let { treeUri ->
            viewModel.onSafTreeGranted(treeUri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
        Shizuku.addBinderReceivedListenerSticky(shizukuBinderReceivedListener)
        Shizuku.addBinderDeadListener(shizukuBinderDeadListener)
        hasOverlayPermission = Settings.canDrawOverlays(this)

        setContent {
            val config by viewModel.config.collectAsStateWithLifecycle()
            val isLightTheme = resolveIsLightTheme(config.themeMode)

            LaunchedEffect(isLightTheme) {
                val barStyle = if (isLightTheme) {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                } else {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            WtmTheme(accent = config.themeAccent, themeMode = config.themeMode) {
                val integrityReport = remember { AppIntegrityVerifier.verify(this@MainActivity) }
                var spotlightStepIndex by remember { mutableStateOf<Int?>(null) }
                var pendingStartSpotlight by remember { mutableStateOf(false) }
                val spotlightRegistry = remember { SpotlightRegistry() }

                LaunchedEffect(config.disclaimerAccepted, pendingStartSpotlight) {
                    if (config.disclaimerAccepted && pendingStartSpotlight) {
                        kotlinx.coroutines.delay(460L)
                        spotlightRegistry.setOverlayActive(true)
                        spotlightStepIndex = 0
                        pendingStartSpotlight = false
                    }
                }

                AnimatedContent(
                    targetState = config.disclaimerAccepted,
                    transitionSpec = {
                        if (targetState) {
                            (fadeIn(tween(360, delayMillis = 60, easing = FastOutSlowInEasing)) +
                                scaleIn(tween(360, delayMillis = 60, easing = FastOutSlowInEasing), initialScale = 0.96f)) togetherWith
                                (slideOutVertically(tween(260, easing = FastOutSlowInEasing)) { it / 12 } +
                                    fadeOut(tween(240)))
                        } else {
                            fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                        }
                    },
                    label = "onboarding_to_main_transition"
                ) { accepted ->
                    if (!accepted) {
                        val coldStartStorageOverview by viewModel.storageOverview.collectAsStateWithLifecycle()
                        val initialQuiz = remember(config.preferredAccessMode, config.enableFloatingOverlay) {
                            OnboardingQuizResult(
                                accessMode = config.preferredAccessMode,
                                enableFloatingOverlay = config.enableFloatingOverlay,
                                autoRestoreBeforeLaunch = config.autoRestoreBeforeLaunch,
                                autoRestoreOnGameExit = config.autoRestoreOnGameExit,
                                autoBackupBeforeApply = config.autoBackupBeforeApply
                            )
                        }
                        CompositionLocalProvider(LocalLiquidGlassEnabled provides config.enableLiquidGlass) {
                            WelcomeOnboardingScreen(
                                isReplayMode = false,
                                startAtQuizOnly = false,
                                storageOverview = coldStartStorageOverview,
                                initialResult = initialQuiz,
                                onApplyAndStartSpotlightGuide = { quizResult ->
                                    viewModel.selectTab(AppTab.HOME)
                                    pendingStartSpotlight = true
                                    viewModel.applyOnboardingQuizResult(quizResult, markDisclaimerAccepted = true)
                                },
                                onApplyAndEnter = { quizResult ->
                                    viewModel.applyOnboardingQuizResult(quizResult, markDisclaimerAccepted = true)
                                },
                                onDeclineExit = { finish() },
                                onCloseReplay = {}
                            )
                        }
                    } else {

                val storageOverview by viewModel.storageOverview.collectAsStateWithLifecycle()
                val packs by viewModel.packs.collectAsStateWithLifecycle()
                val backupManifest by viewModel.backupManifest.collectAsStateWithLifecycle()
                val hotSwapStatus by viewModel.hotSwapStatus.collectAsStateWithLifecycle()
                val adbPairingState by viewModel.adbPairingState.collectAsStateWithLifecycle()
                val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
                val workshopSubTab by viewModel.workshopSubTab.collectAsStateWithLifecycle()
                val pendingSmartZip by viewModel.pendingSmartZip.collectAsStateWithLifecycle()
                val corruptedImportPack by viewModel.corruptedImportPack.collectAsStateWithLifecycle()
                val gameFiles by viewModel.gameFiles.collectAsStateWithLifecycle()
                val isScanning by viewModel.isScanningGameDir.collectAsStateWithLifecycle()
                val pcSession by viewModel.pcSession.collectAsStateWithLifecycle()
                val pcSuggestedAuthor by viewModel.pcSuggestedAuthor.collectAsStateWithLifecycle()
                val wtLiveState by viewModel.wtLiveState.collectAsStateWithLifecycle()
                val studioState by viewModel.studioState.collectAsStateWithLifecycle()
                val busyTask by viewModel.busyTask.collectAsStateWithLifecycle()
                val updateState by viewModel.updateState.collectAsStateWithLifecycle()
                val logStats by viewModel.logStats.collectAsStateWithLifecycle()
                val logPreviewText by viewModel.logPreviewText.collectAsStateWithLifecycle()

                LaunchedEffect(selectedTab) {
                    if (selectedTab == AppTab.SETTINGS) {
                        viewModel.refreshLogStats()
                    }
                }

                val snackbarHostState = remember { SnackbarHostState() }
                val hazeState = remember { HazeState() }
                val haptic = LocalHapticFeedback.current
                var showGuideSheet by remember { mutableStateOf(false) }
                var showAboutScreen by remember { mutableStateOf(false) }

                BackHandler(enabled = !showAboutScreen && selectedTab != AppTab.HOME) {
                    viewModel.selectTab(AppTab.HOME)
                }

                LaunchedEffect(Unit) {
                    viewModel.snackbarEvents.collect { event ->
                        snackbarHostState.showSnackbar(
                            LeveledSnackbarVisuals(
                                message = event.message,
                                level = event.level
                            )
                        )
                    }
                }

                LaunchedEffect(Unit) {
                    viewModel.shareFileEvent.collect { (file, mime) ->
                        shareLocalFile(file, mime)
                    }
                }

                val density = LocalDensity.current
                val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                val topBarHeightDp = 58.dp
                val topBarHeightPx = with(density) { topBarHeightDp.toPx() }
                val topBarOffsetPxState = remember { mutableFloatStateOf(0f) }

                val expandTopBar: () -> Unit = {
                    topBarOffsetPxState.floatValue = 0f
                }

                var showReplayWelcome by remember { mutableStateOf(false) }
                var showConfigWizard by remember { mutableStateOf(false) }
                var homeScrollToTopTick by remember { mutableIntStateOf(0) }
                val spotlightSteps = remember(config.preferredAccessMode) {
                    buildSpotlightSteps(config.preferredAccessMode)
                }
                val activeSpotlightStep = spotlightStepIndex?.let { spotlightSteps.getOrNull(it) }
                val isSpotlightVisible = spotlightStepIndex != null && config.disclaimerAccepted && !showReplayWelcome && !showConfigWizard && !showAboutScreen
                val isSpotlightVisibleState = rememberUpdatedState(isSpotlightVisible)

                LaunchedEffect(isSpotlightVisible) {
                    spotlightRegistry.setOverlayActive(isSpotlightVisible)
                }

                val startSpotlightTour: () -> Unit = {
                    showAboutScreen = false
                    showGuideSheet = false
                    showConfigWizard = false
                    viewModel.selectTab(AppTab.HOME)
                    expandTopBar()
                    spotlightRegistry.setPositioning(false)
                    spotlightRegistry.setOverlayActive(true)
                    spotlightStepIndex = 0
                }

                LaunchedEffect(spotlightStepIndex, spotlightSteps) {
                    val idx = spotlightStepIndex ?: return@LaunchedEffect
                    val step = spotlightSteps.getOrNull(idx) ?: return@LaunchedEffect
                    val previousTab = selectedTab
                    if (step.tab != previousTab) {
                        spotlightRegistry.setPositioning(true)
                        showAboutScreen = false
                        viewModel.selectTab(step.tab)
                        expandTopBar()
                        delay(190L)
                        if (step.tab != AppTab.HOME && step.tab != AppTab.SETTINGS) {
                            withFrameNanos {}
                            spotlightRegistry.setPositioning(false)
                        }
                    } else {
                        showAboutScreen = false
                        expandTopBar()
                    }
                }

                LaunchedEffect(
                    selectedTab,
                    workshopSubTab,
                    packs.size,
                    pcSession?.stagingDir?.absolutePath,
                    studioState.sourceFile?.absolutePath,
                    studioState.searchQuery
                ) {
                    expandTopBar()
                }

                val reportTopScrollOffset: (Float) -> Unit = { scrollOffsetPx ->
                    topBarOffsetPxState.floatValue = if (isSpotlightVisibleState.value) {
                        0f
                    } else {
                        (-scrollOffsetPx).coerceIn(-topBarHeightPx, 0f)
                    }
                }

                val topContentInset = statusBarTop + topBarHeightDp + 4.dp
                val bottomContentInset = navBarBottom + if (config.enableFloatingBottomBar) 96.dp else 72.dp
                val screenInsets = PaddingValues(top = topContentInset, bottom = bottomContentInset)
                val gameFileEntries = remember(gameFiles) { gameFiles.map { it.entry } }
                val tabStateHolder = rememberSaveableStateHolder()

                CompositionLocalProvider(
                    LocalLiquidGlassEnabled provides config.enableLiquidGlass,
                    LocalSpotlightRegistry provides spotlightRegistry
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Layer 1 (hazeSource): Living background + Edge-to-edge scrolling screens
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .hazeSource(state = hazeState)
                        ) {
                            ObsidianAmbientBackground()

                            Crossfade(
                                targetState = selectedTab,
                                animationSpec = tween(durationMillis = 120),
                                label = "main_tab_crossfade"
                            ) { currentTab ->
                                tabStateHolder.SaveableStateProvider(currentTab) {
                                when (currentTab) {
                                    AppTab.HOME -> PacksScreen(
                                        config = config,
                                        storageOverview = storageOverview,
                                        packs = packs,
                                        gameFiles = gameFileEntries,
                                        backupManifest = backupManifest,
                                        hotSwapStatus = hotSwapStatus,
                                        hasOverlayPermission = hasOverlayPermission,
                                        pendingSmartZip = pendingSmartZip,
                                        corruptedImportPack = corruptedImportPack,
                                        integrityReport = integrityReport,
                                        contentPadding = screenInsets,
                                        onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                        onOpenGuide = { showGuideSheet = true },
                                        onDismissOnboarding = { viewModel.setOnboardingDismissed(true) },
                                        onMarkLaunchGuideShown = { viewModel.markLaunchGuideShown() },
                                        onDismissHeroFlowTipPermanently = { viewModel.dismissHeroFlowTipPermanently() },
                                        onDismissIntegrityBannerPermanently = { viewModel.dismissIntegrityBannerPermanently() },
                                        onOpenOfficialRepo = { openExternalUrl(UpdateChecker.REPO_URL) },
                                        onRequestOverlayPermission = { openOverlayPermissionSettings() },
                                        onSelectPack = { viewModel.selectVoicePack(it) },
                                        onClearSelectedVoiceSlot = { viewModel.clearSelectedVoiceSlot() },
                                        onClearSelectedCannonSlot = { viewModel.clearSelectedCannonSlot() },
                                        onImportZip = { importZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
                                        onImportBanks = { importBanksLauncher.launch(arrayOf("*/*")) },
                                        onImportFolder = { importFolderLauncher.launch(null) },
                                        onAcceptSmartZipAsPc = { viewModel.acceptSmartZipAsPcAdapter() },
                                        onAcceptSmartZipAsMobile = { viewModel.acceptSmartZipAsMobilePack() },
                                        onDismissSmartZip = { viewModel.dismissSmartZipPrompt() },
                                        onDismissCorruptedImport = { viewModel.dismissCorruptedImportPrompt() },
                                        onApplyPack = { viewModel.applyVoicePack(it) },
                                        onStartHotSwap = { packIds, launchGame ->
                                            ensureNotificationPermission()
                                            viewModel.startSafeLaunchHotSwap(packIds, launchGame)
                                        },
                                        onTriggerHotSwapReplace = { viewModel.triggerHotSwapReplaceNow() },
                                        onTriggerHotSwapRestore = { viewModel.triggerHotSwapRestoreNow() },
                                        onStopHotSwap = { viewModel.stopHotSwapSession() },
                                        onRestoreOriginal = { viewModel.restoreOriginalVoice() },
                                        onUpdatePackMeta = { id, n, a, v, d -> viewModel.updatePackMeta(id, n, a, v, d) },
                                        onDismissPackReAdapt = { viewModel.dismissPackReAdaptNotice(it) },
                                        onDeletePack = { viewModel.deletePack(it) },
                                        onExportPack = { viewModel.exportPackZip(it) },
                                        onBoostPackVolume = { id, preset, overwrite, newName, selectedFiles, suppressNoise ->
                                            viewModel.boostVoicePackVolume(id, preset, overwrite, newName, selectedFiles, suppressNoise)
                                        },
                                        onOpenPackFileInStudio = { id, rel -> viewModel.openPackFileInStudio(id, rel) },
                                        onOpenPcAdapter = {
                                            viewModel.selectTab(AppTab.WORKSHOP)
                                            viewModel.selectWorkshopSubTab(WorkshopSubTab.PC_ADAPTER)
                                        },
                                        onExpandTopBar = expandTopBar,
                                        scrollToTopTick = homeScrollToTopTick,
                                        topBarCollapsePx = topBarHeightPx,
                                        onTopScrollOffsetChanged = reportTopScrollOffset,
                                        spotlightTarget = activeSpotlightStep?.target
                                    )

                                    AppTab.WORKSHOP -> {
                                        val pagerState = rememberPagerState(
                                            initialPage = workshopSubTab.ordinal,
                                            pageCount = { WorkshopSubTab.entries.size }
                                        )
                                        var pendingTargetPage by remember { mutableStateOf<Int?>(null) }
                                        var workshopTabTapTick by remember { mutableIntStateOf(0) }
                                        val latestWorkshopSubTab by rememberUpdatedState(workshopSubTab)

                                        LaunchedEffect(workshopSubTab, workshopTabTapTick) {
                                            val target = workshopSubTab.ordinal
                                            pendingTargetPage = target
                                            try {
                                                if (pagerState.currentPage != target || pagerState.currentPageOffsetFraction != 0f) {
                                                    pagerState.animateScrollToPage(
                                                        page = target,
                                                        animationSpec = spring(
                                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                                            stiffness = Spring.StiffnessMedium
                                                        )
                                                    )
                                                }
                                            } finally {
                                                if (pendingTargetPage == target) {
                                                    pendingTargetPage = null
                                                }
                                            }
                                        }

                                        LaunchedEffect(pagerState) {
                                            snapshotFlow { pagerState.settledPage to pagerState.isScrollInProgress }
                                                .collect { (settled, scrolling) ->
                                                    if (!scrolling && pendingTargetPage == null) {
                                                        val settledTab = WorkshopSubTab.entries[settled]
                                                        if (settledTab != latestWorkshopSubTab) {
                                                            viewModel.selectWorkshopSubTab(settledTab)
                                                        }
                                                    }
                                                }
                                        }
                                        val workshopBarBackdrop = remember(WtmColors.BgDark) {
                                            Brush.verticalGradient(
                                                colorStops = arrayOf(
                                                    0.0f to WtmColors.BgDark.copy(alpha = 0.96f),
                                                    0.80f to WtmColors.BgDark.copy(alpha = 0.90f),
                                                    1.0f to Color.Transparent
                                                )
                                            )
                                        }
                                        val workshopInnerTopPadding = topContentInset + 64.dp
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(bottom = bottomContentInset)
                                        ) {
                                            HorizontalPager(
                                                state = pagerState,
                                                beyondViewportPageCount = 1,
                                                modifier = Modifier.fillMaxSize()
                                            ) { page ->
                                                when (WorkshopSubTab.entries[page]) {
                                                    WorkshopSubTab.PC_ADAPTER -> PcAdapterScreen(
                                                        session = pcSession,
                                                        isStorageReady = storageOverview.isReady,
                                                        onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                                        onPickPcZip = { pcZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
                                                        onPickPcFolder = { pcFolderLauncher.launch(null) },
                                                        onChangeLanguageTarget = { viewModel.changePcLanguageTarget(it) },
                                                        onChangeVolumeBoost = { viewModel.setPcVolumeBoost(it) },
                                                        onToggleEnabled = { id, en -> viewModel.togglePcMappingEnabled(id, en) },
                                                        onUpdateTargetPath = { id, path -> viewModel.updatePcMappingTarget(id, path) },
                                                        onClearSession = { viewModel.clearPcSession() },
                                                        onDirectImportAsMobile = { viewModel.importPcSessionDirectlyAsMobilePack() },
                                                        onBuildPack = { name, author -> viewModel.buildAdaptedMobilePack(name, author) },
                                                        suggestedAuthor = pcSuggestedAuthor,
                                                        topContentPadding = workshopInnerTopPadding,
                                                        isPageActive = pagerState.currentPage == 0,
                                                        topBarCollapsePx = topBarHeightPx,
                                                        onTopScrollOffsetChanged = reportTopScrollOffset
                                                    )

                                                    WorkshopSubTab.STUDIO -> VoiceStudioScreen(
                                                        studioState = studioState,
                                                        gameFiles = gameFiles,
                                                        onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                                        onPickLocalBank = { studioLocalBankLauncher.launch(arrayOf("*/*")) },
                                                        onOpenGameBank = { viewModel.openGameFileInStudio(it) },
                                                        onSelectBlock = { viewModel.selectStudioBlock(it) },
                                                        onSetOutputMode = { viewModel.setStudioOutputMode(it) },
                                                        onSetVolumeBoost = { viewModel.setStudioVolumeBoost(it) },
                                                        onSearchChange = { viewModel.setStudioSearchQuery(it) },
                                                        onPlayOrStopSlot = { viewModel.togglePlayStudioSlot(it) },
                                                        onReplaceSlotRequest = { slotIdx ->
                                                            pendingStudioSlotIndex = slotIdx
                                                            studioSlotAudioLauncher.launch(arrayOf("audio/*", "*/*"))
                                                        },
                                                        onRemoveSlotReplacement = { viewModel.removeStudioSlotReplacement(it) },
                                                        onExportSlotWav = { viewModel.exportStudioSlotWav(it) },
                                                        onBatchReplaceFolder = { studioBatchFolderLauncher.launch(null) },
                                                        onClearReplacements = { viewModel.clearStudioReplacements() },
                                                        onCloseBank = { viewModel.closeStudioBank() },
                                                        onResumeDraft = { viewModel.resumeStudioDraft() },
                                                        onDiscardDraft = { viewModel.discardStudioDraft() },
                                                        onRepackAndSave = { name, target -> viewModel.repackStudioAndSaveToPacks(name, target) },
                                                        topContentPadding = workshopInnerTopPadding,
                                                        isPageActive = pagerState.currentPage == 1,
                                                        topBarCollapsePx = topBarHeightPx,
                                                        onTopScrollOffsetChanged = reportTopScrollOffset
                                                    )

                                                    WorkshopSubTab.WT_LIVE -> WtLiveScreen(
                                                        state = wtLiveState,
                                                        disclaimerAccepted = config.wtLiveDisclaimerAccepted,
                                                        onAcceptDisclaimer = { viewModel.acceptWtLiveDisclaimer() },
                                                        onRefresh = { viewModel.refreshWtLiveFeed() },
                                                        onLoadMore = { viewModel.loadMoreWtLiveFeed() },
                                                        onSelectSort = { viewModel.setWtLiveSort(it) },
                                                        onSubmitQuery = { viewModel.setWtLiveQuery(it) },
                                                        onSelectCategory = { viewModel.setWtLiveCategory(it) },
                                                        onDownloadAndAdapt = { viewModel.downloadAndAdaptWtLiveItem(it) },
                                                        onSaveToDownloads = { viewModel.downloadWtLiveItemToDownloads(it) },
                                                        onCancelDownload = { viewModel.cancelWtLiveDownload() },
                                                        onOpenPost = { openExternalUrl(it) },
                                                        topContentPadding = workshopInnerTopPadding,
                                                        isPageActive = pagerState.currentPage == 2,
                                                        topBarCollapsePx = topBarHeightPx,
                                                        onTopScrollOffsetChanged = reportTopScrollOffset
                                                    )
                                                }
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopCenter)
                                                    .fillMaxWidth()
                                                    .padding(top = statusBarTop + 4.dp)
                                                    .graphicsLayer {
                                                        translationY = (topBarHeightPx + topBarOffsetPxState.floatValue)
                                                            .coerceIn(0f, topBarHeightPx)
                                                    }
                                                    .background(workshopBarBackdrop)
                                            ) {
                                                ObsidianSegmentedBar(
                                                    items = WorkshopSubTab.entries,
                                                    selected = workshopSubTab,
                                                    labelOf = { it.label },
                                                    onSelect = {
                                                        viewModel.selectWorkshopSubTab(it)
                                                        workshopTabTapTick++
                                                    },
                                                    modifier = Modifier
                                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                                        .spotlightTarget(SpotlightTarget.WORKSHOP_SEGMENT_BAR),
                                                    pageFractionProvider = {
                                                        (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                                                            .coerceIn(0f, (WorkshopSubTab.entries.size - 1).toFloat())
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    AppTab.FILES -> GameFilesScreen(
                                        config = config,
                                        storageOverview = storageOverview,
                                        gameFiles = gameFiles,
                                        isScanning = isScanning,
                                        contentPadding = screenInsets,
                                        onRefresh = { viewModel.refreshStorageAndGameDir() },
                                        onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                        onOpenInStudio = { viewModel.openGameFileInStudio(it) },
                                        onExportFile = { viewModel.exportGameFile(it) },
                                        onExpandTopBar = expandTopBar,
                                        topBarCollapsePx = topBarHeightPx,
                                        onTopScrollOffsetChanged = reportTopScrollOffset
                                    )

                                    AppTab.SETTINGS -> SettingsScreen(
                                        config = config,
                                        storageOverview = storageOverview,
                                        backupManifest = backupManifest,
                                        hasOverlayPermission = hasOverlayPermission,
                                        adbPairingState = adbPairingState,
                                        updateState = updateState,
                                        logStats = logStats,
                                        logPreviewText = logPreviewText,
                                        contentPadding = screenInsets,
                                        onRefreshAll = { viewModel.refreshStorageAndGameDir() },
                                        onSelectAccessMode = { viewModel.setPreferredAccessMode(it) },
                                        onRequestRoot = { viewModel.requestRootAccess() },
                                        onRequestShizuku = { viewModel.requestShizukuPermission() },
                                        onStartAdbNotificationPairing = {
                                            ensureNotificationPermission()
                                            viewModel.startWirelessAdbNotificationPairing()
                                            openDeveloperOptionsSettings()
                                        },
                                        onStopAdbNotificationPairing = { viewModel.stopWirelessAdbNotificationPairing() },
                                        onPairAdbManual = { host, port, code ->
                                            viewModel.pairAndActivateWirelessAdbManual(host, port, code)
                                        },
                                        onActivateAdbDaemon = { host, port ->
                                            viewModel.activateWirelessAdbDaemon(host, port)
                                        },
                                        onStopAdbDaemon = { viewModel.stopWirelessAdbDaemon() },
                                        onOpenDeveloperOptions = { openDeveloperOptionsSettings() },
                                        onRequestSaf = { launchSafSoundDirPicker(config.packageName, config.soundSubPath) },
                                        onRequestOverlayPermission = { openOverlayPermissionSettings() },
                                        onToggleFloatingOverlay = { viewModel.setEnableFloatingOverlay(it) },
                                        onToggleAutoRestoreBeforeLaunch = { viewModel.setAutoRestoreBeforeLaunch(it) },
                                        onToggleAutoRestoreOnExit = { viewModel.setAutoRestoreOnGameExit(it) },
                                        onToggleLiquidGlass = { viewModel.setEnableLiquidGlass(it) },
                                        onToggleFloatingBottomBar = { viewModel.setEnableFloatingBottomBar(it) },
                                        onSelectThemeMode = { viewModel.setThemeMode(it) },
                                        onSelectThemeAccent = { viewModel.setThemeAccent(it) },
                                        onOpenAbout = { showAboutScreen = true },
                                        onSaveGamePath = { pkg, sub, ov -> viewModel.updateGamePathConfig(pkg, sub, ov) },
                                        onResetGamePath = { viewModel.resetGamePathToDefault() },
                                        onToggleAutoBackup = { viewModel.setAutoBackup(it) },
                                        onClearBackupVault = { viewModel.clearBackupVault() },
                                        onToggleDiagnosticLogging = { viewModel.setDiagnosticLoggingEnabled(it) },
                                        onOpenLogPreview = { viewModel.openLogPreview() },
                                        onDismissLogPreview = { viewModel.dismissLogPreview() },
                                        onExportDiagnosticLogs = { viewModel.exportDiagnosticLogs() },
                                        onClearDiagnosticLogs = { viewModel.clearDiagnosticLogs() },
                                        onOpenConfigWizard = { showConfigWizard = true },
                                        topBarCollapsePx = topBarHeightPx,
                                        onTopScrollOffsetChanged = reportTopScrollOffset,
                                        spotlightTarget = activeSpotlightStep?.target
                                    )
                                }
                                }
                            }
                        }

                        // Layer 2: Subtle status-bar-only top fade so scrolled cards dissolve cleanly below system icons
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(statusBarTop + 14.dp)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            WtmColors.BgDark.copy(alpha = 0.90f),
                                            WtmColors.BgDark.copy(alpha = 0.55f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )

                        // Layer 2.5: Single shared scroll-away TopBar (clipped cleanly beneath system status bar)
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .fillMaxWidth()
                                .height(topBarHeightDp)
                                .clipToBounds()
                        ) {
                            SharedScrollAwayTopBar(
                                selectedTab = selectedTab,
                                storageOverview = storageOverview,
                                onHelpClick = { showGuideSheet = true },
                                onStatusClick = { viewModel.selectTab(AppTab.SETTINGS) },
                                modifier = Modifier.graphicsLayer {
                                    val offset = topBarOffsetPxState.floatValue
                                    translationY = offset
                                    alpha = (1f + offset / topBarHeightPx).coerceIn(0f, 1f)
                                }
                            )
                        }

                        // Layer 3: Floating Liquid Glass Bottom Dock (or Classic Docked Bar)
                        LiquidBottomNavigation(
                            hazeState = hazeState,
                            liquidEnabled = config.enableLiquidGlass,
                            floatingEnabled = config.enableFloatingBottomBar,
                            selectedTab = selectedTab,
                            onSelectTab = { tab ->
                                if (tab != selectedTab) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.selectTab(tab)
                                }
                            },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )

                        // Layer 3.5: Full-screen About & Updates secondary screen (hides main top/bottom bars)
                        AnimatedVisibility(
                            visible = showAboutScreen,
                            enter = slideInHorizontally(
                                animationSpec = tween(durationMillis = 220),
                                initialOffsetX = { it / 3 }
                            ) + fadeIn(animationSpec = tween(durationMillis = 180)),
                            exit = slideOutHorizontally(
                                animationSpec = tween(durationMillis = 190),
                                targetOffsetX = { it / 3 }
                            ) + fadeOut(animationSpec = tween(durationMillis = 160)),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            AboutSubScreen(
                                autoCheckUpdates = config.autoCheckUpdates,
                                liquidGlassEnabled = config.enableLiquidGlass,
                                updateState = updateState,
                                integrityReport = integrityReport,
                                onBack = { showAboutScreen = false },
                                onToggleAutoCheckUpdates = { viewModel.setAutoCheckUpdates(it) },
                                onCheckUpdates = { viewModel.checkForUpdates(manual = true) },
                                onOpenUpdateSheet = { viewModel.reopenUpdateSheet() },
                                onOpenGuide = { showGuideSheet = true },
                                onOpenUrl = { openExternalUrl(it) },
                                onReplayWelcome = {
                                    showAboutScreen = false
                                    showReplayWelcome = true
                                }
                            )
                        }

                        // Layer 4: Custom Obsidian Snackbar safely hovering above bottom bar
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .imePadding()
                                .padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    bottom = when {
                                        showAboutScreen -> 16.dp
                                        config.enableFloatingBottomBar -> 94.dp
                                        else -> 74.dp
                                    }
                                )
                        ) { data ->
                            ObsidianSnackbar(snackbarData = data)
                        }
                    }
                }

                busyTask?.let { task ->
                    BusyOverlayDialog(
                        task = task,
                        onCancel = if (task.cancellable) {
                            { viewModel.cancelCurrentTask() }
                        } else null
                    )
                }

                if (showGuideSheet) {
                    QuickGuideBottomSheet(
                        onDismiss = { showGuideSheet = false },
                        onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                        onStartSpotlightGuide = {
                            showGuideSheet = false
                            startSpotlightTour()
                        }
                    )
                }

                var cachedSpotlightStepIdx by remember { mutableIntStateOf(0) }
                val activeStepIdx = spotlightStepIndex
                if (activeStepIdx != null) {
                    cachedSpotlightStepIdx = activeStepIdx
                }
                AnimatedVisibility(
                    visible = isSpotlightVisible,
                    enter = fadeIn(animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)),
                    exit = fadeOut(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    val renderIdx = (spotlightStepIndex ?: cachedSpotlightStepIdx)
                        .coerceIn(0, spotlightSteps.lastIndex.coerceAtLeast(0))
                    CompositionLocalProvider(LocalLiquidGlassEnabled provides config.enableLiquidGlass) {
                        SpotlightGuideOverlay(
                            stepIndex = renderIdx,
                            steps = spotlightSteps,
                            registry = spotlightRegistry,
                            isStorageReady = storageOverview.isReady,
                            onPrev = {
                                val cur = spotlightStepIndex ?: return@SpotlightGuideOverlay
                                spotlightStepIndex = (cur - 1).coerceAtLeast(0)
                            },
                            onNext = {
                                val cur = spotlightStepIndex ?: return@SpotlightGuideOverlay
                                if (cur < spotlightSteps.lastIndex) {
                                    spotlightStepIndex = cur + 1
                                } else {
                                    spotlightStepIndex = null
                                    expandTopBar()
                                    homeScrollToTopTick++
                                }
                            },
                            onSkip = {
                                if (spotlightStepIndex == null) return@SpotlightGuideOverlay
                                spotlightStepIndex = null
                                expandTopBar()
                                homeScrollToTopTick++
                            },
                            onFinish = {
                                if (spotlightStepIndex == null) return@SpotlightGuideOverlay
                                spotlightStepIndex = null
                                expandTopBar()
                                homeScrollToTopTick++
                            },
                            onFinishAndOpenSettings = {
                                if (spotlightStepIndex == null) return@SpotlightGuideOverlay
                                spotlightStepIndex = null
                                expandTopBar()
                                viewModel.selectTab(AppTab.SETTINGS)
                            }
                        )
                    }
                }

                val availableRelease = updateState.availableRelease
                if (config.disclaimerAccepted && !showReplayWelcome && !showConfigWizard && activeStepIdx == null && updateState.showReleaseSheet && availableRelease != null) {
                    UpdateAvailableBottomSheet(
                        release = availableRelease,
                        onDismiss = { viewModel.dismissUpdateSheet() },
                        onDownloadApk = { url ->
                            viewModel.dismissUpdateSheet()
                            openExternalUrl(url)
                        },
                        onOpenReleasePage = { url ->
                            viewModel.dismissUpdateSheet()
                            openExternalUrl(url)
                        }
                    )
                }

                val showWizardOverlay = showReplayWelcome || showConfigWizard
                var pendingReplaySpotlight by remember { mutableStateOf(false) }
                LaunchedEffect(pendingReplaySpotlight) {
                    if (pendingReplaySpotlight) {
                        kotlinx.coroutines.delay(240L)
                        startSpotlightTour()
                        pendingReplaySpotlight = false
                    }
                }
                var cachedReplayMode by remember { mutableStateOf(false) }
                var cachedQuizOnly by remember { mutableStateOf(false) }
                LaunchedEffect(showReplayWelcome, showConfigWizard) {
                    if (showReplayWelcome || showConfigWizard) {
                        cachedReplayMode = showReplayWelcome
                        cachedQuizOnly = showConfigWizard && !showReplayWelcome
                    }
                }
                AnimatedVisibility(
                    visible = showWizardOverlay,
                    enter = slideInVertically(
                        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                        initialOffsetY = { it / 12 }
                    ) + fadeIn(animationSpec = tween(durationMillis = 220)),
                    exit = slideOutVertically(
                        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                        targetOffsetY = { it / 12 }
                    ) + fadeOut(animationSpec = tween(durationMillis = 180)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    val currentQuiz = remember(config.preferredAccessMode, config.enableFloatingOverlay, config.autoRestoreBeforeLaunch, config.autoRestoreOnGameExit, config.autoBackupBeforeApply) {
                        OnboardingQuizResult(
                            accessMode = config.preferredAccessMode,
                            enableFloatingOverlay = config.enableFloatingOverlay,
                            autoRestoreBeforeLaunch = config.autoRestoreBeforeLaunch,
                            autoRestoreOnGameExit = config.autoRestoreOnGameExit,
                            autoBackupBeforeApply = config.autoBackupBeforeApply
                        )
                    }
                    CompositionLocalProvider(LocalLiquidGlassEnabled provides config.enableLiquidGlass) {
                        WelcomeOnboardingScreen(
                            isReplayMode = cachedReplayMode,
                            startAtQuizOnly = cachedQuizOnly,
                            storageOverview = storageOverview,
                            initialResult = currentQuiz,
                            onApplyAndStartSpotlightGuide = { quizResult ->
                                viewModel.applyOnboardingQuizResult(quizResult)
                                showReplayWelcome = false
                                showConfigWizard = false
                                pendingReplaySpotlight = true
                            },
                            onApplyAndEnter = { quizResult ->
                                viewModel.applyOnboardingQuizResult(quizResult)
                                showReplayWelcome = false
                                showConfigWizard = false
                            },
                            onDeclineExit = { finish() },
                            onCloseReplay = {
                                showReplayWelcome = false
                                showConfigWizard = false
                            }
                        )
                    }
                }
                }
                }
            }
        }
    }

    private fun launchSafSoundDirPicker(packageName: String, soundSubPath: String) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
            )
            val cleanSub = soundSubPath.trim('/')
            val docId = "primary:Android/data/$packageName/$cleanSub"
            val initialUri = Uri.parse(
                "content://com.android.externalstorage.documents/document/${Uri.encode(docId)}"
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri)
            }
        }
        safTreeLauncher.launch(intent)
    }

    private fun shareLocalFile(file: File, mimeType: String) {
        runCatching {
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "分享 / 保存 ${file.name}"))
        }
    }

    override fun onResume() {
        super.onResume()
        hasOverlayPermission = Settings.canDrawOverlays(this)
        viewModel.verifyStorageOnResume()
    }

    private fun openOverlayPermissionSettings() {
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }
    }

    private fun openDeveloperOptionsSettings() {
        val devIntent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching { startActivity(devIntent) }.isSuccess
        if (!opened) {
            runCatching {
                startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    private fun openExternalUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        }
    }

    private fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
        Shizuku.removeBinderReceivedListener(shizukuBinderReceivedListener)
        Shizuku.removeBinderDeadListener(shizukuBinderDeadListener)
    }
}

@Composable
private fun SharedScrollAwayTopBar(
    selectedTab: AppTab,
    storageOverview: StorageOverview,
    onHelpClick: () -> Unit,
    onStatusClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val barTitle = when (selectedTab) {
        AppTab.HOME -> "WTMVoiceTool"
        AppTab.WORKSHOP -> "工坊"
        AppTab.FILES -> "游戏文件"
        AppTab.SETTINGS -> "设置"
    }
    val statusColor = if (storageOverview.isReady) WtmColors.SignalGreen else WtmColors.AlertCrimson
    val statusText = if (storageOverview.isReady) {
        storageOverview.selectedMode.shortLabel
    } else {
        "${storageOverview.selectedMode.shortLabel} 不可用"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedContent(
            targetState = barTitle,
            transitionSpec = {
                (fadeIn(tween(200)) + slideInVertically(tween(200)) { it / 3 }) togetherWith
                    (fadeOut(tween(140)) + slideOutVertically(tween(140)) { -it / 3 })
            },
            label = "shared_top_bar_title"
        ) { title ->
            Text(
                text = title,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = WtmColors.TextPrimary
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .spotlightTarget(SpotlightTarget.TOP_HELP_BUTTON)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (WtmColors.IsLight) WtmColors.SurfaceElevated else WtmColors.SurfaceElevated.copy(alpha = 0.72f))
                    .border(0.75.dp, WtmColors.BorderGlass, CircleShape)
                    .clickable(onClick = onHelpClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.HelpOutline,
                    contentDescription = "使用指引",
                    tint = WtmColors.TextPrimary.copy(alpha = 0.85f),
                    modifier = Modifier.size(17.dp)
                )
            }

            Row(
                modifier = Modifier
                    .spotlightTarget(SpotlightTarget.TOP_PERMISSION_STATUS)
                    .height(32.dp)
                    .clip(ObsidianShapes.Pill)
                    .background(statusColor.copy(alpha = if (WtmColors.IsLight) 0.12f else 0.16f))
                    .clickable(onClick = onStatusClick)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor
                )
            }
        }
    }
}

private data class NavTabSpec(
    val tab: AppTab,
    val icon: ImageVector
)

@Composable
private fun LiquidBottomNavigation(
    hazeState: HazeState,
    liquidEnabled: Boolean,
    floatingEnabled: Boolean,
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = remember {
        listOf(
            NavTabSpec(AppTab.HOME, Icons.Rounded.Headphones),
            NavTabSpec(AppTab.WORKSHOP, Icons.Rounded.AutoFixHigh),
            NavTabSpec(AppTab.FILES, Icons.Rounded.FolderOpen),
            NavTabSpec(AppTab.SETTINGS, Icons.Rounded.Settings)
        )
    }
    val selectedIndex = tabs.indexOfFirst { it.tab == selectedTab }.coerceAtLeast(0)

    if (floatingEnabled) {
        val floatingHazeStyle = remember(WtmColors.BgDark, WtmColors.BottomBarHazeTint) {
            HazeStyle(
                backgroundColor = WtmColors.BgDark,
                tint = HazeTint(WtmColors.BottomBarHazeTint),
                blurRadius = 16.dp,
                noiseFactor = 0f
            )
        }
        val dockBlurMod = if (liquidEnabled) {
            Modifier.hazeEffect(
                state = hazeState,
                style = floatingHazeStyle
            )
        } else {
            Modifier.background(WtmColors.SurfaceElevated.copy(alpha = 0.96f))
        }

        Box(
            modifier = modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 10.dp)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(66.dp)
                    .shadow(
                        elevation = if (WtmColors.IsLight) 10.dp else 18.dp,
                        shape = ObsidianShapes.Pill,
                        ambientColor = (if (WtmColors.IsLight) Color(0xFF3D3529) else Color(0xFF0F172A)).copy(alpha = if (WtmColors.IsLight) 0.14f else 1f),
                        spotColor = (if (WtmColors.IsLight) Color(0xFF3D3529) else Color(0xFF0F172A)).copy(alpha = if (WtmColors.IsLight) 0.18f else 1f)
                    )
                    .clip(ObsidianShapes.Pill)
                    .then(dockBlurMod)
                    .border(
                        width = 0.75.dp,
                        color = WtmColors.BorderGlass,
                        shape = ObsidianShapes.Pill
                    )
                    .padding(5.dp)
            ) {
                val tabWidth = maxWidth / tabs.size
                val indicatorIndexState = animateFloatAsState(
                    targetValue = selectedIndex.toFloat(),
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "floating_dock_indicator"
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(ObsidianShapes.Pill)
                ) {
                    // Sliding clean pill indicator clamped inside outer track
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                translationX = indicatorIndexState.value.coerceIn(0f, (tabs.size - 1).toFloat()) * size.width
                            }
                            .width(tabWidth)
                            .fillMaxHeight()
                            .clip(ObsidianShapes.Pill)
                            .background(
                                if (WtmColors.IsLight) {
                                    WtmColors.TechYellow.copy(alpha = 0.14f)
                                } else {
                                    Color.White.copy(alpha = 0.12f)
                                }
                            )
                            .border(
                                width = 0.5.dp,
                                color = WtmColors.BorderGlass,
                                shape = ObsidianShapes.Pill
                            )
                    )

                    Row(modifier = Modifier.fillMaxSize()) {
                        tabs.forEach { spec ->
                            val isSelected = spec.tab == selectedTab
                            val interaction = remember { MutableInteractionSource() }
                            val iconScaleState = animateFloatAsState(
                                targetValue = if (isSelected) 1.06f else 1.0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "dock_icon_scale"
                            )
                            val iconTint by animateColorAsState(
                                targetValue = if (isSelected) WtmColors.TechYellow else WtmColors.TextSecondary,
                                animationSpec = tween(durationMillis = 180),
                                label = "dock_icon_tint"
                            )
                            val labelColor by animateColorAsState(
                                targetValue = if (isSelected) WtmColors.TechYellow else WtmColors.TextSecondary,
                                animationSpec = tween(durationMillis = 180),
                                label = "dock_label_color"
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = null
                                    ) { onSelectTab(spec.tab) },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
                                ) {
                                    Icon(
                                        imageVector = spec.icon,
                                        contentDescription = spec.tab.label,
                                        tint = iconTint,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .graphicsLayer {
                                                val s = iconScaleState.value
                                                scaleX = s
                                                scaleY = s
                                            }
                                    )
                                    Text(
                                        text = spec.tab.label,
                                        maxLines = 1,
                                        textAlign = TextAlign.Center,
                                        style = TextStyle(
                                            fontSize = 10.5.sp,
                                            lineHeight = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = labelColor,
                                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        // Classic docked full-width bar
        val dockedHazeStyle = remember(WtmColors.BgDark, WtmColors.DockedBarHazeTint) {
            HazeStyle(
                backgroundColor = WtmColors.BgDark,
                tint = HazeTint(WtmColors.DockedBarHazeTint),
                blurRadius = 16.dp,
                noiseFactor = 0f
            )
        }
        val dockedBg = if (liquidEnabled) {
            Modifier.hazeEffect(
                state = hazeState,
                style = dockedHazeStyle
            )
        } else {
            Modifier.background(WtmColors.SurfaceDark)
        }

        Column(
            modifier = modifier
                .fillMaxWidth()
                .then(dockedBg)
                .navigationBarsPadding()
        ) {
            HorizontalDivider(thickness = 0.5.dp, color = WtmColors.BorderSubtle)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { spec ->
                    val isSelected = spec.tab == selectedTab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(ObsidianShapes.Pill)
                            .background(
                                if (isSelected) {
                                    if (WtmColors.IsLight) WtmColors.TechYellow.copy(alpha = 0.14f)
                                    else Color.White.copy(alpha = 0.12f)
                                } else {
                                    Color.Transparent
                                }
                            )
                            .then(
                                if (isSelected) {
                                    Modifier.border(0.5.dp, WtmColors.BorderSubtle, ObsidianShapes.Pill)
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { onSelectTab(spec.tab) },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
                        ) {
                            Icon(
                                imageVector = spec.icon,
                                contentDescription = spec.tab.label,
                                tint = if (isSelected) WtmColors.TechYellow else WtmColors.TextMuted,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = spec.tab.label,
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                                style = TextStyle(
                                    fontSize = 11.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) WtmColors.TechYellow else WtmColors.TextSecondary,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateAvailableBottomSheet(
    release: AppReleaseInfo,
    onDismiss: () -> Unit,
    onDownloadApk: (String) -> Unit,
    onOpenReleasePage: (String) -> Unit
) {
    val downloadUrl = release.apkDownloadUrl ?: release.htmlUrl
    val sizeSuffix = if (release.apkSizeBytes > 0L) " (${formatFileSize(release.apkSizeBytes)})" else ""

    NonDraggableBottomSheetDialog(
        onDismissRequest = onDismiss,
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
                title = "发现新版本",
                subtitle = "v${BuildConfig.VERSION_NAME} -> v${release.versionName}" +
                    if (release.publishedAt.isNotBlank()) " · ${release.publishedAt}" else "",
                trailing = {
                    StatusPill(text = release.tagName, color = WtmColors.TechYellow)
                },
                onClose = onDismiss
            )

            GlassCard(
                containerColor = sheetInnerCardColor(),
                shape = ObsidianShapes.CardMedium,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = release.releaseTitle,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WtmColors.TextPrimary
                    )
                    Text(
                        text = release.releaseNotes,
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp,
                        color = WtmColors.TextSecondary
                    )
                }
            }

            ObsidianGradientButton(
                text = if (release.apkDownloadUrl != null) "下载新版 APK$sizeSuffix" else "前往下载新版本",
                icon = Icons.Rounded.Download,
                onClick = { onDownloadApk(downloadUrl) },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onOpenReleasePage(release.htmlUrl) },
                    modifier = Modifier.weight(1f),
                    shape = ObsidianShapes.ButtonCompact
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("GitHub 发布页", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = onDismiss) {
                    Text("暂不更新", fontSize = 12.5.sp, color = WtmColors.TextSecondary)
                }
            }
        }
    }
}
