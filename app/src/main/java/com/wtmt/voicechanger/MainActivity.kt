package com.wtmt.voicechanger

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wtmt.voicechanger.data.AppConfig
import com.wtmt.voicechanger.storage.ShizukuStorageProvider
import com.wtmt.voicechanger.storage.StorageOverview
import com.wtmt.voicechanger.ui.AppTab
import com.wtmt.voicechanger.ui.MainViewModel
import com.wtmt.voicechanger.ui.WorkshopSubTab
import com.wtmt.voicechanger.ui.components.BusyOverlayDialog
import com.wtmt.voicechanger.ui.components.GlassCard
import com.wtmt.voicechanger.ui.components.LeveledSnackbarVisuals
import com.wtmt.voicechanger.ui.components.LocalLiquidGlassEnabled
import com.wtmt.voicechanger.ui.components.UpdateAvailableBottomSheet
import com.wtmt.voicechanger.ui.components.SharedScrollAwayTopBar
import com.wtmt.voicechanger.ui.components.LiquidBottomNavigation
import com.wtmt.voicechanger.ui.components.LocalSpotlightRegistry
import com.wtmt.voicechanger.ui.components.NonDraggableBottomSheetDialog
import com.wtmt.voicechanger.ui.components.ObsidianAmbientBackground
import com.wtmt.voicechanger.ui.components.ObsidianGradientButton
import com.wtmt.voicechanger.ui.components.ObsidianSegmentedBar
import com.wtmt.voicechanger.ui.components.ObsidianSnackbar
import com.wtmt.voicechanger.ui.components.OnboardingPackIntent
import com.wtmt.voicechanger.ui.components.OnboardingQuizResult
import com.wtmt.voicechanger.ui.components.QuickGuideBottomSheet
import com.wtmt.voicechanger.ui.components.SheetHeader
import com.wtmt.voicechanger.ui.components.SpotlightGuideOverlay
import com.wtmt.voicechanger.ui.components.SpotlightRegistry
import com.wtmt.voicechanger.util.ARCHIVE_PICKER_MIME_TYPES
import com.wtmt.voicechanger.util.ExternalImportHelper
import com.wtmt.voicechanger.util.OpenDocumentInDownloads
import com.wtmt.voicechanger.util.OpenDocumentTreeInDownloads
import com.wtmt.voicechanger.util.OpenMultipleDocumentsInDownloads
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
import com.wtmt.voicechanger.util.AppIntegrityReport
import com.wtmt.voicechanger.util.AppIntegrityVerifier
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku
import java.io.File

class MainActivity : ComponentActivity() {

    private companion object {
        const val KEY_PENDING_STUDIO_SLOT = "pendingStudioSlotIndex"
    }

    private val viewModel: MainViewModel by viewModels()

    private var pendingStudioSlotIndex: Int = -1
    private var hasOverlayPermission by mutableStateOf(false)
    private var pendingAdbNotificationPairingAfterPermission = false

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (pendingAdbNotificationPairingAfterPermission) {
                pendingAdbNotificationPairingAfterPermission = false
                if (granted) {
                    launchWirelessAdbNotificationPairingFlow()
                } else {
                    viewModel.onNotificationPermissionDeniedForPairing()
                }
            }
        }

    private val shizukuPermissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == ShizukuStorageProvider.SHIZUKU_PERMISSION_REQUEST_CODE) {
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                viewModel.onShizukuPermissionGranted()
            } else {
                viewModel.onShizukuPermissionDenied()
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
    private val importZipLauncher = registerForActivityResult(OpenDocumentInDownloads()) { uri ->
        uri?.let { viewModel.smartImportZip(it) }
    }

    private val importBanksLauncher = registerForActivityResult(OpenMultipleDocumentsInDownloads()) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importBankFiles(uris, "导入 Bank 语音包")
        }
    }

    private val importFolderLauncher = registerForActivityResult(OpenDocumentTreeInDownloads()) { uri ->
        uri?.let { viewModel.importFolderPack(it) }
    }

    private val pcZipLauncher = registerForActivityResult(OpenDocumentInDownloads()) { uri ->
        uri?.let { viewModel.inspectPcZip(it) }
    }

    private val pcFolderLauncher = registerForActivityResult(OpenDocumentTreeInDownloads()) { uri ->
        uri?.let { viewModel.inspectPcFolder(it) }
    }

    private val studioLocalBankLauncher = registerForActivityResult(OpenDocumentInDownloads()) { uri ->
        uri?.let { viewModel.openLocalBankUriInStudio(it) }
    }

    private val studioSlotAudioLauncher = registerForActivityResult(OpenDocumentInDownloads()) { uri ->
        val slot = pendingStudioSlotIndex
        pendingStudioSlotIndex = -1
        if (uri != null && slot >= 0) {
            viewModel.replaceStudioSlot(slot, uri)
        }
    }

    private val studioBatchFolderLauncher = registerForActivityResult(OpenDocumentTreeInDownloads()) { uri ->
        uri?.let { viewModel.batchReplaceStudioFromFolder(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingStudioSlotIndex = savedInstanceState?.getInt(KEY_PENDING_STUDIO_SLOT, -1) ?: -1
        handleExternalIntent(intent)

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
                var spotlightStepIndex by rememberSaveable { mutableStateOf<Int?>(null) }
                var pendingStartSpotlight by rememberSaveable { mutableStateOf(false) }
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
                                    val hasPendingImport = viewModel.hasPendingExternalImport()
                                    viewModel.applyOnboardingQuizResult(quizResult, markDisclaimerAccepted = true)
                                    if (!hasPendingImport && coldStartStorageOverview.isReady) {
                                        when (quizResult.packIntent) {
                                            OnboardingPackIntent.PC_PACK -> {
                                                viewModel.selectWorkshopSubTab(WorkshopSubTab.PC_ADAPTER)
                                                viewModel.selectTab(AppTab.WORKSHOP)
                                            }
                                            OnboardingPackIntent.STUDIO_OR_EXPLORE -> {
                                                viewModel.selectWorkshopSubTab(WorkshopSubTab.WT_LIVE)
                                                viewModel.selectTab(AppTab.WORKSHOP)
                                            }
                                            else -> Unit
                                        }
                                    }
                                },
                                onDeclineExit = { finish() },
                                onCloseReplay = {}
                            )
                        }
                    } else {

                val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()

                LaunchedEffect(selectedTab) {
                    if (selectedTab == AppTab.SETTINGS) {
                        viewModel.refreshLogStats()
                    }
                }

                val snackbarHostState = remember { SnackbarHostState() }
                val snackbarScope = rememberCoroutineScope()
                val hazeState = remember { HazeState() }
                val haptic = LocalHapticFeedback.current
                var showGuideSheet by rememberSaveable { mutableStateOf(false) }
                var showAboutScreen by rememberSaveable { mutableStateOf(false) }

                BackHandler(enabled = !showAboutScreen && selectedTab != AppTab.HOME) {
                    viewModel.selectTab(AppTab.HOME)
                }

                LaunchedEffect(Unit) {
                    viewModel.snackbarEvents.collectLatest { event ->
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

                var showReplayWelcome by rememberSaveable { mutableStateOf(false) }
                var showConfigWizard by rememberSaveable { mutableStateOf(false) }
                var homeScrollToTopTick by rememberSaveable { mutableIntStateOf(0) }
                val spotlightSteps = remember(config.preferredAccessMode, config.enableFloatingOverlay) {
                    buildSpotlightSteps(config.preferredAccessMode, config.enableFloatingOverlay)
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
                        if (spotlightRegistry.peek(step.target) == null) {
                            spotlightRegistry.setPositioning(true)
                        }
                    }
                }

                LaunchedEffect(selectedTab) {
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
                                    AppTab.HOME -> HomeTabHost(
                                        viewModel = viewModel,
                                        config = config,
                                        hasOverlayPermission = hasOverlayPermission,
                                        integrityReport = integrityReport,
                                        contentPadding = screenInsets,
                                        spotlightTarget = activeSpotlightStep?.target,
                                        scrollToTopTick = homeScrollToTopTick,
                                        topBarCollapsePx = topBarHeightPx,
                                        onExpandTopBar = expandTopBar,
                                        onTopScrollOffsetChanged = reportTopScrollOffset,
                                        onOpenGuide = { showGuideSheet = true },
                                        onRequestOverlayPermission = { openOverlayPermissionSettings() },
                                        onOpenOfficialRepo = { openExternalUrl(UpdateChecker.REPO_URL) },
                                        onImportZip = { importZipLauncher.launch(ARCHIVE_PICKER_MIME_TYPES) },
                                        onImportBanks = { importBanksLauncher.launch(arrayOf("*/*")) },
                                        onImportFolder = { importFolderLauncher.launch(null) },
                                        onStartHotSwap = { packIds, launchGame ->
                                            ensureNotificationPermission()
                                            viewModel.startSafeLaunchHotSwap(packIds, launchGame)
                                        }
                                    )

                                    AppTab.WORKSHOP -> WorkshopTabHost(
                                        viewModel = viewModel,
                                        config = config,
                                        topContentInset = topContentInset,
                                        bottomContentInset = bottomContentInset,
                                        statusBarTop = statusBarTop,
                                        topBarHeightPx = topBarHeightPx,
                                        topBarOffsetProvider = { topBarOffsetPxState.floatValue },
                                        onExpandTopBar = expandTopBar,
                                        onTopScrollOffsetChanged = reportTopScrollOffset,
                                        onPickPcZip = { pcZipLauncher.launch(ARCHIVE_PICKER_MIME_TYPES) },
                                        onPickPcFolder = { pcFolderLauncher.launch(null) },
                                        onPickLocalBank = { studioLocalBankLauncher.launch(arrayOf("*/*")) },
                                        onPickStudioSlotAudio = { slotIdx ->
                                            pendingStudioSlotIndex = slotIdx
                                            studioSlotAudioLauncher.launch(arrayOf("audio/*", "*/*"))
                                        },
                                        onPickBatchFolder = { studioBatchFolderLauncher.launch(null) },
                                        onOpenPost = { openExternalUrl(it) },
                                        onShowMessage = { msg ->
                                            snackbarScope.launch {
                                                snackbarHostState.showSnackbar(msg)
                                            }
                                        }
                                    )

                                    AppTab.FILES -> FilesTabHost(
                                        viewModel = viewModel,
                                        config = config,
                                        contentPadding = screenInsets,
                                        topBarCollapsePx = topBarHeightPx,
                                        onExpandTopBar = expandTopBar,
                                        onTopScrollOffsetChanged = reportTopScrollOffset
                                    )

                                    AppTab.SETTINGS -> SettingsTabHost(
                                        viewModel = viewModel,
                                        config = config,
                                        hasOverlayPermission = hasOverlayPermission,
                                        contentPadding = screenInsets,
                                        topBarCollapsePx = topBarHeightPx,
                                        onExpandTopBar = expandTopBar,
                                        onTopScrollOffsetChanged = reportTopScrollOffset,
                                        spotlightTarget = activeSpotlightStep?.target,
                                        onOpenAbout = { showAboutScreen = true },
                                        onOpenConfigWizard = { showConfigWizard = true },
                                        onOpenDeveloperOptions = { openDeveloperOptionsSettings() },
                                        onRequestOverlayPermission = { openOverlayPermissionSettings() },
                                        onStartAdbNotificationPairing = {
                                            startAdbNotificationPairingWithPermissionGate()
                                        },
                                        onInstallShizuku = { openShizukuDownloadPage() },
                                        onLaunchShizuku = { launchShizukuApp() }
                                    )
                                }
                                }
                            }
                        }

                        // Layer 2: Solid status-bar backing + short vertical fade so scrolled cards never bleed behind system icons
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val safeHeight = topBarHeightPx.coerceAtLeast(1f)
                                    alpha = (-topBarOffsetPxState.floatValue / safeHeight).coerceIn(0f, 1f)
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(statusBarTop)
                                    .background(WtmColors.BgDark)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                WtmColors.BgDark,
                                                WtmColors.BgDark.copy(alpha = 0.45f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )
                        }

                        // Layer 2.5: Single shared scroll-away TopBar (clipped cleanly beneath system status bar)
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .fillMaxWidth()
                                .height(topBarHeightDp)
                                .clipToBounds()
                        ) {
                            SharedScrollAwayTopBarHost(
                                viewModel = viewModel,
                                selectedTab = selectedTab,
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
                        AboutOverlayHost(
                            viewModel = viewModel,
                            config = config,
                            integrityReport = integrityReport,
                            visible = showAboutScreen,
                            modifier = Modifier.fillMaxSize(),
                            onBack = { showAboutScreen = false },
                            onOpenGuide = { showGuideSheet = true },
                            onOpenUrl = { openExternalUrl(it) },
                            onReplayWelcome = {
                                showAboutScreen = false
                                showReplayWelcome = true
                            }
                        )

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

                BusyOverlayHost(viewModel = viewModel)

                if (showGuideSheet) {
                    QuickGuideBottomSheet(
                        onDismiss = { showGuideSheet = false },
                        onOpenSettings = {
                            showAboutScreen = false
                            viewModel.selectTab(AppTab.SETTINGS)
                        },
                        onStartSpotlightGuide = {
                            showGuideSheet = false
                            startSpotlightTour()
                        }
                    )
                }

                var cachedSpotlightStepIdx by rememberSaveable { mutableIntStateOf(0) }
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
                    val spotlightStorageOverview by viewModel.storageOverview.collectAsStateWithLifecycle()
                    CompositionLocalProvider(LocalLiquidGlassEnabled provides config.enableLiquidGlass) {
                        SpotlightGuideOverlay(
                            stepIndex = renderIdx,
                            steps = spotlightSteps,
                            registry = spotlightRegistry,
                            isStorageReady = spotlightStorageOverview.isReady,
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
                                    viewModel.selectTab(AppTab.HOME)
                                    expandTopBar()
                                    homeScrollToTopTick++
                                }
                            },
                            onSkip = {
                                if (spotlightStepIndex == null) return@SpotlightGuideOverlay
                                spotlightStepIndex = null
                                viewModel.selectTab(AppTab.HOME)
                                expandTopBar()
                                homeScrollToTopTick++
                            },
                            onFinish = {
                                if (spotlightStepIndex == null) return@SpotlightGuideOverlay
                                spotlightStepIndex = null
                                viewModel.selectTab(AppTab.HOME)
                                expandTopBar()
                                homeScrollToTopTick++
                            },
                            onFinishAndOpenSettings = {
                                if (spotlightStepIndex == null) return@SpotlightGuideOverlay
                                spotlightStepIndex = null
                                viewModel.selectTab(AppTab.SETTINGS)
                                expandTopBar()
                            }
                        )
                    }
                }

                UpdateSheetHost(
                    viewModel = viewModel,
                    enabled = config.disclaimerAccepted && !showReplayWelcome && !showConfigWizard && activeStepIdx == null,
                    onOpenUrl = { openExternalUrl(it) }
                )

                val pendingExternalPrompt by viewModel.pendingExternalImportPrompt.collectAsStateWithLifecycle()
                if (config.disclaimerAccepted && !showReplayWelcome && !showConfigWizard && activeStepIdx == null) {
                    pendingExternalPrompt?.let { prompt ->
                        AlertDialog(
                            onDismissRequest = { viewModel.dismissPendingExternalImport() },
                            title = { Text("确认导入外部文件") },
                            text = {
                                val sizeLine = prompt.fileSizeBytes?.takeIf { it > 0L }?.let { bytes ->
                                    "\n文件大小：${android.text.format.Formatter.formatFileSize(this@MainActivity, bytes)}"
                                }.orEmpty()
                                Text(
                                    "文件名：${prompt.displayName}$sizeLine\n\n确认后将校验文件格式并导入至语音包仓库；如来源不明请点取消。"
                                )
                            },
                            confirmButton = {
                                TextButton(onClick = { viewModel.confirmPendingExternalImport() }) {
                                    Text("确认导入")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { viewModel.dismissPendingExternalImport() }) {
                                    Text("取消")
                                }
                            }
                        )
                    }
                }

                val showWizardOverlay = showReplayWelcome || showConfigWizard
                var pendingReplaySpotlight by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(pendingReplaySpotlight) {
                    if (pendingReplaySpotlight) {
                        kotlinx.coroutines.delay(240L)
                        startSpotlightTour()
                        pendingReplaySpotlight = false
                    }
                }
                var cachedReplayMode by rememberSaveable { mutableStateOf(false) }
                var cachedQuizOnly by rememberSaveable { mutableStateOf(false) }
                if (showReplayWelcome || showConfigWizard) {
                    cachedReplayMode = showReplayWelcome
                    cachedQuizOnly = showConfigWizard && !showReplayWelcome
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
                    val wizardStorageOverview by viewModel.storageOverview.collectAsStateWithLifecycle()
                    CompositionLocalProvider(LocalLiquidGlassEnabled provides config.enableLiquidGlass) {
                        WelcomeOnboardingScreen(
                            isReplayMode = cachedReplayMode,
                            startAtQuizOnly = cachedQuizOnly,
                            storageOverview = wizardStorageOverview,
                            initialResult = currentQuiz,
                            onApplyAndStartSpotlightGuide = { quizResult ->
                                if (!cachedReplayMode) {
                                    viewModel.applyOnboardingQuizResult(quizResult)
                                }
                                showReplayWelcome = false
                                showConfigWizard = false
                                pendingReplaySpotlight = true
                            },
                            onApplyAndEnter = { quizResult ->
                                if (!cachedReplayMode) {
                                    viewModel.applyOnboardingQuizResult(quizResult)
                                }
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
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleExternalIntent(intent)
    }

    private fun handleExternalIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(com.wtmt.voicechanger.adb.AdbPairingService.EXTRA_OPEN_MANUAL_ADB_SHEET, false) == true) {
            intent.removeExtra(com.wtmt.voicechanger.adb.AdbPairingService.EXTRA_OPEN_MANUAL_ADB_SHEET)
            val tabIndex = intent.getIntExtra(com.wtmt.voicechanger.adb.AdbPairingService.EXTRA_MANUAL_ADB_TAB, 0)
            viewModel.selectTab(AppTab.SETTINGS)
            viewModel.openManualAdbSheet(modeIndex = tabIndex)
        }
        ExternalImportHelper.extractImportUriFromIntent(intent)?.let { importUri ->
            ExternalImportHelper.consumeImportIntentExtras(intent)
            viewModel.handleExternalImportUri(importUri)
        }
    }

    private fun openShizukuDownloadPage() {
        val marketOpened = runCatching {
            val marketIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://details?id=moe.shizuku.privileged.api")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(marketIntent)
        }.isSuccess
        if (!marketOpened) {
            openExternalUrl("https://github.com/RikkaApps/Shizuku/releases")
        }
    }

    private fun launchShizukuApp() {
        val opened = runCatching {
            val launchIntent = packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                ?: return@runCatching false
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launchIntent)
            true
        }.getOrDefault(false)
        if (!opened) {
            viewModel.notifyToast("无法拉起 Shizuku，请手动打开 Shizuku 并通过无线调试启动服务")
        }
    }

    private fun launchWirelessAdbNotificationPairingFlow() {
        if (viewModel.startWirelessAdbNotificationPairing()) {
            openDeveloperOptionsSettings()
        }
    }

    private fun startAdbNotificationPairingWithPermissionGate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingAdbNotificationPairingAfterPermission = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        launchWirelessAdbNotificationPairingFlow()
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

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (pendingStudioSlotIndex >= 0) {
            outState.putInt(KEY_PENDING_STUDIO_SLOT, pendingStudioSlotIndex)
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
private fun HomeTabHost(
    viewModel: MainViewModel,
    config: AppConfig,
    hasOverlayPermission: Boolean,
    integrityReport: AppIntegrityReport,
    contentPadding: PaddingValues,
    spotlightTarget: SpotlightTarget?,
    scrollToTopTick: Int,
    topBarCollapsePx: Float,
    onExpandTopBar: () -> Unit,
    onTopScrollOffsetChanged: (Float) -> Unit,
    onOpenGuide: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onOpenOfficialRepo: () -> Unit,
    onImportZip: () -> Unit,
    onImportBanks: () -> Unit,
    onImportFolder: () -> Unit,
    onStartHotSwap: (List<String>, Boolean) -> Unit
) {
    val storageOverview by viewModel.storageOverview.collectAsStateWithLifecycle()
    val packs by viewModel.packs.collectAsStateWithLifecycle()
    val backupManifest by viewModel.backupManifest.collectAsStateWithLifecycle()
    val hotSwapStatus by viewModel.hotSwapStatus.collectAsStateWithLifecycle()
    val pendingSmartZip by viewModel.pendingSmartZip.collectAsStateWithLifecycle()
    val corruptedImportPack by viewModel.corruptedImportPack.collectAsStateWithLifecycle()
    val gameFiles by viewModel.gameFiles.collectAsStateWithLifecycle()
    val gameFileEntries = remember(gameFiles) { gameFiles.map { it.entry } }

    LaunchedEffect(packs.size) {
        onExpandTopBar()
    }

    PacksScreen(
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
        contentPadding = contentPadding,
        onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
        onOpenGuide = onOpenGuide,
        onDismissOnboarding = { viewModel.setOnboardingDismissed(true) },
        onMarkLaunchGuideShown = { viewModel.markLaunchGuideShown() },
        onDismissHeroFlowTipPermanently = { viewModel.dismissHeroFlowTipPermanently() },
        onDismissIntegrityBannerPermanently = { viewModel.dismissIntegrityBannerPermanently() },
        onOpenOfficialRepo = onOpenOfficialRepo,
        onRequestOverlayPermission = onRequestOverlayPermission,
        onSelectPack = { viewModel.selectVoicePack(it) },
        onClearSelectedVoiceSlot = { viewModel.clearSelectedVoiceSlot() },
        onClearSelectedCannonSlot = { viewModel.clearSelectedCannonSlot() },
        onImportZip = onImportZip,
        onImportBanks = onImportBanks,
        onImportFolder = onImportFolder,
        onAcceptSmartZipAsPc = { viewModel.acceptSmartZipAsPcAdapter() },
        onAcceptSmartZipAsMobile = { viewModel.acceptSmartZipAsMobilePack() },
        onDismissSmartZip = { viewModel.dismissSmartZipPrompt() },
        onDismissCorruptedImport = { viewModel.dismissCorruptedImportPrompt() },
        onApplyPack = { viewModel.applyVoicePack(it) },
        onStartHotSwap = onStartHotSwap,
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
        onExpandTopBar = onExpandTopBar,
        scrollToTopTick = scrollToTopTick,
        topBarCollapsePx = topBarCollapsePx,
        onTopScrollOffsetChanged = onTopScrollOffsetChanged,
        spotlightTarget = spotlightTarget
    )
}

@Composable
private fun WorkshopTabHost(
    viewModel: MainViewModel,
    config: AppConfig,
    topContentInset: Dp,
    bottomContentInset: Dp,
    statusBarTop: Dp,
    topBarHeightPx: Float,
    topBarOffsetProvider: () -> Float,
    onExpandTopBar: () -> Unit,
    onTopScrollOffsetChanged: (Float) -> Unit,
    onPickPcZip: () -> Unit,
    onPickPcFolder: () -> Unit,
    onPickLocalBank: () -> Unit,
    onPickStudioSlotAudio: (Int) -> Unit,
    onPickBatchFolder: () -> Unit,
    onOpenPost: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val workshopSubTab by viewModel.workshopSubTab.collectAsStateWithLifecycle()
    val pcSession by viewModel.pcSession.collectAsStateWithLifecycle()
    val pcSuggestedAuthor by viewModel.pcSuggestedAuthor.collectAsStateWithLifecycle()
    val wtLiveState by viewModel.wtLiveState.collectAsStateWithLifecycle()
    val studioState by viewModel.studioState.collectAsStateWithLifecycle()
    val gameFiles by viewModel.gameFiles.collectAsStateWithLifecycle()
    val storageOverview by viewModel.storageOverview.collectAsStateWithLifecycle()

    LaunchedEffect(
        workshopSubTab,
        pcSession?.stagingDir?.absolutePath,
        studioState.sourceFile?.absolutePath,
        studioState.searchQuery
    ) {
        onExpandTopBar()
    }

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
    val workshopInnerTopPadding = topContentInset + 56.dp
    Box(
        modifier = Modifier.fillMaxSize()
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
                    onPickPcZip = onPickPcZip,
                    onPickPcFolder = onPickPcFolder,
                    onChangeLanguageTarget = { viewModel.changePcLanguageTarget(it) },
                    onChangeVolumeBoost = { viewModel.setPcVolumeBoost(it) },
                    onToggleEnabled = { id, en -> viewModel.togglePcMappingEnabled(id, en) },
                    onUpdateTargetPath = { id, path -> viewModel.updatePcMappingTarget(id, path) },
                    onClearSession = { viewModel.clearPcSession() },
                    onDirectImportAsMobile = { viewModel.importPcSessionDirectlyAsMobilePack() },
                    onBuildPack = { name, author -> viewModel.buildAdaptedMobilePack(name, author) },
                    suggestedAuthor = pcSuggestedAuthor,
                    topContentPadding = workshopInnerTopPadding,
                    bottomContentPadding = bottomContentInset,
                    isPageActive = pagerState.currentPage == 0,
                    topBarCollapsePx = topBarHeightPx,
                    onTopScrollOffsetChanged = onTopScrollOffsetChanged
                )

                WorkshopSubTab.STUDIO -> VoiceStudioScreen(
                    studioState = studioState,
                    gameFiles = gameFiles,
                    onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                    onPickLocalBank = onPickLocalBank,
                    onOpenGameBank = { viewModel.openGameFileInStudio(it) },
                    onSelectBlock = { viewModel.selectStudioBlock(it) },
                    onSetOutputMode = { viewModel.setStudioOutputMode(it) },
                    onSetVolumeBoost = { viewModel.setStudioVolumeBoost(it) },
                    onSearchChange = { viewModel.setStudioSearchQuery(it) },
                    onPlayOrStopSlot = { viewModel.togglePlayStudioSlot(it) },
                    onReplaceSlotRequest = { slotIdx -> onPickStudioSlotAudio(slotIdx) },
                    onRemoveSlotReplacement = { viewModel.removeStudioSlotReplacement(it) },
                    onExportSlotWav = { viewModel.exportStudioSlotWav(it) },
                    onBatchReplaceFolder = onPickBatchFolder,
                    onClearReplacements = { viewModel.clearStudioReplacements() },
                    onCloseBank = { viewModel.closeStudioBank() },
                    onResumeDraft = { viewModel.resumeStudioDraft() },
                    onDiscardDraft = { viewModel.discardStudioDraft() },
                    onRepackAndSave = { name, target -> viewModel.repackStudioAndSaveToPacks(name, target) },
                    topContentPadding = workshopInnerTopPadding,
                    bottomContentPadding = bottomContentInset,
                    isPageActive = pagerState.currentPage == 1,
                    topBarCollapsePx = topBarHeightPx,
                    onTopScrollOffsetChanged = onTopScrollOffsetChanged
                )

                WorkshopSubTab.WT_LIVE -> WtLiveScreen(
                    state = wtLiveState,
                    disclaimerAccepted = config.wtLiveDisclaimerAccepted,
                    searchHistory = config.wtLiveSearchHistory,
                    alsoSaveToDownloads = config.wtLiveAlsoSaveToDownloads,
                    noImageMode = config.wtLiveNoImageMode,
                    onToggleAlsoSaveToDownloads = { viewModel.setWtLiveAlsoSaveToDownloads(it) },
                    onToggleNoImageMode = { viewModel.setWtLiveNoImageMode(it) },
                    onRemoveSearchHistory = { viewModel.removeWtLiveSearchHistory(it) },
                    onClearSearchHistory = { viewModel.clearWtLiveSearchHistory() },
                    onAcceptDisclaimer = { viewModel.acceptWtLiveDisclaimer() },
                    onRefresh = { viewModel.refreshWtLiveFeed() },
                    onLoadMore = { viewModel.loadMoreWtLiveFeed() },
                    onSelectSort = { viewModel.setWtLiveSort(it) },
                    onSubmitQuery = { viewModel.setWtLiveQuery(it) },
                    onSelectCategory = { viewModel.setWtLiveCategory(it) },
                    onDownloadAndAdapt = { viewModel.downloadAndAdaptWtLiveItem(it) },
                    onSaveToDownloads = { viewModel.downloadWtLiveItemToDownloads(it) },
                    onCancelDownload = { viewModel.cancelWtLiveDownload() },
                    onOpenPost = onOpenPost,
                    onShowMessage = onShowMessage,
                    topContentPadding = workshopInnerTopPadding,
                    bottomContentPadding = bottomContentInset,
                    isPageActive = pagerState.currentPage == 2,
                    topBarCollapsePx = topBarHeightPx,
                    onTopScrollOffsetChanged = onTopScrollOffsetChanged
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = statusBarTop + 6.dp)
                .graphicsLayer {
                    translationY = (topBarHeightPx + topBarOffsetProvider())
                        .coerceIn(0f, topBarHeightPx)
                }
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
                    .padding(horizontal = 16.dp)
                    .spotlightTarget(SpotlightTarget.WORKSHOP_SEGMENT_BAR),
                pageFractionProvider = {
                    (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                        .coerceIn(0f, (WorkshopSubTab.entries.size - 1).toFloat())
                }
            )
        }
    }
}

@Composable
private fun FilesTabHost(
    viewModel: MainViewModel,
    config: AppConfig,
    contentPadding: PaddingValues,
    topBarCollapsePx: Float,
    onExpandTopBar: () -> Unit,
    onTopScrollOffsetChanged: (Float) -> Unit
) {
    val storageOverview by viewModel.storageOverview.collectAsStateWithLifecycle()
    val gameFiles by viewModel.gameFiles.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanningGameDir.collectAsStateWithLifecycle()

    GameFilesScreen(
        config = config,
        storageOverview = storageOverview,
        gameFiles = gameFiles,
        isScanning = isScanning,
        contentPadding = contentPadding,
        onRefresh = { viewModel.refreshStorageAndGameDir() },
        onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
        onOpenInStudio = { viewModel.openGameFileInStudio(it) },
        onExportFile = { viewModel.exportGameFile(it) },
        onExpandTopBar = onExpandTopBar,
        topBarCollapsePx = topBarCollapsePx,
        onTopScrollOffsetChanged = onTopScrollOffsetChanged
    )
}

@Composable
private fun SettingsTabHost(
    viewModel: MainViewModel,
    config: AppConfig,
    hasOverlayPermission: Boolean,
    contentPadding: PaddingValues,
    topBarCollapsePx: Float,
    onExpandTopBar: () -> Unit,
    onTopScrollOffsetChanged: (Float) -> Unit,
    spotlightTarget: SpotlightTarget?,
    onOpenAbout: () -> Unit,
    onOpenConfigWizard: () -> Unit,
    onOpenDeveloperOptions: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onStartAdbNotificationPairing: () -> Unit,
    onInstallShizuku: () -> Unit,
    onLaunchShizuku: () -> Unit
) {
    val storageOverview by viewModel.storageOverview.collectAsStateWithLifecycle()
    val shizukuSnapshot by viewModel.shizukuSnapshot.collectAsStateWithLifecycle()
    val shizukuPermissionDenied by viewModel.shizukuPermissionDenied.collectAsStateWithLifecycle()
    val backupManifest by viewModel.backupManifest.collectAsStateWithLifecycle()
    val adbPairingState by viewModel.adbPairingState.collectAsStateWithLifecycle()
    val adbLastError by viewModel.adbLastError.collectAsStateWithLifecycle()
    val manualAdbSheetState by viewModel.manualAdbSheetState.collectAsStateWithLifecycle()
    val permissionFailureState by viewModel.permissionFailureState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val logStats by viewModel.logStats.collectAsStateWithLifecycle()
    val logPreviewText by viewModel.logPreviewText.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current

    SettingsScreen(
        config = config,
        storageOverview = storageOverview,
        shizukuSnapshot = shizukuSnapshot,
        shizukuPermissionDenied = shizukuPermissionDenied,
        backupManifest = backupManifest,
        hasOverlayPermission = hasOverlayPermission,
        adbPairingState = adbPairingState,
        adbLastError = adbLastError,
        manualAdbSheetState = manualAdbSheetState,
        permissionFailureState = permissionFailureState,
        updateState = updateState,
        logStats = logStats,
        logPreviewText = logPreviewText,
        contentPadding = contentPadding,
        onRefreshAll = { viewModel.refreshStorageAndGameDir() },
        onSelectAccessMode = { viewModel.setPreferredAccessMode(it) },
        onRequestRoot = { viewModel.requestRootAccess() },
        onRequestShizuku = { viewModel.requestShizukuPermission() },
        onInstallShizuku = onInstallShizuku,
        onLaunchShizuku = onLaunchShizuku,
        onStartAdbNotificationPairing = onStartAdbNotificationPairing,
        onStopAdbNotificationPairing = { viewModel.stopWirelessAdbNotificationPairing() },
        onOpenManualAdbSheet = { modeIndex -> viewModel.openManualAdbSheet(modeIndex) },
        onSelectManualAdbMode = { viewModel.setManualAdbSheetMode(it) },
        onDismissManualAdbSheet = { viewModel.dismissManualAdbSheet() },
        onPairAdbManual = { host, port, code ->
            viewModel.pairAndActivateWirelessAdbManual(host, port, code)
        },
        onActivateAdbDaemon = { host, port ->
            viewModel.activateWirelessAdbDaemon(host, port)
        },
        onStopAdbDaemon = { viewModel.stopWirelessAdbDaemon() },
        onOpenDeveloperOptions = onOpenDeveloperOptions,
        onCopyPermissionDiagnostics = {
            val text = viewModel.buildPermissionDiagnosticsText()
            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            cm?.setPrimaryClip(android.content.ClipData.newPlainText("WTMVoiceTool 权限诊断信息", text))
            viewModel.notifyToast("已复制权限诊断信息（不含敏感令牌）")
        },
        onRequestOverlayPermission = onRequestOverlayPermission,
        onToggleFloatingOverlay = { viewModel.setEnableFloatingOverlay(it) },
        onToggleAutoRestoreBeforeLaunch = { viewModel.setAutoRestoreBeforeLaunch(it) },
        onToggleAutoRestoreOnExit = { viewModel.setAutoRestoreOnGameExit(it) },
        onToggleLiquidGlass = { viewModel.setEnableLiquidGlass(it) },
        onToggleFloatingBottomBar = { viewModel.setEnableFloatingBottomBar(it) },
        onSelectThemeMode = { viewModel.setThemeMode(it) },
        onSelectThemeAccent = { viewModel.setThemeAccent(it) },
        onOpenAbout = onOpenAbout,
        onSaveGamePath = { pkg, sub, ov -> viewModel.updateGamePathConfig(pkg, sub, ov) },
        onResetGamePath = { viewModel.resetGamePathToDefault() },
        onToggleAutoBackup = { viewModel.setAutoBackup(it) },
        onClearBackupVault = { viewModel.clearBackupVault() },
        onToggleDiagnosticLogging = { viewModel.setDiagnosticLoggingEnabled(it) },
        onOpenLogPreview = { viewModel.openLogPreview() },
        onDismissLogPreview = { viewModel.dismissLogPreview() },
        onExportDiagnosticLogs = { viewModel.exportDiagnosticLogs() },
        onClearDiagnosticLogs = { viewModel.clearDiagnosticLogs() },
        onOpenConfigWizard = onOpenConfigWizard,
        topBarCollapsePx = topBarCollapsePx,
        onExpandTopBar = onExpandTopBar,
        onTopScrollOffsetChanged = onTopScrollOffsetChanged,
        spotlightTarget = spotlightTarget
    )
}

@Composable
private fun SharedScrollAwayTopBarHost(
    viewModel: MainViewModel,
    selectedTab: AppTab,
    onHelpClick: () -> Unit,
    onStatusClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val storageOverview by viewModel.storageOverview.collectAsStateWithLifecycle()
    SharedScrollAwayTopBar(
        selectedTab = selectedTab,
        storageOverview = storageOverview,
        onHelpClick = onHelpClick,
        onStatusClick = onStatusClick,
        modifier = modifier
    )
}

@Composable
private fun AboutOverlayHost(
    viewModel: MainViewModel,
    config: AppConfig,
    integrityReport: AppIntegrityReport,
    visible: Boolean,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onReplayWelcome: () -> Unit
) {
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(
            animationSpec = tween(durationMillis = 220),
            initialOffsetX = { it / 3 }
        ) + fadeIn(animationSpec = tween(durationMillis = 180)),
        exit = slideOutHorizontally(
            animationSpec = tween(durationMillis = 190),
            targetOffsetX = { it / 3 }
        ) + fadeOut(animationSpec = tween(durationMillis = 160)),
        modifier = modifier
    ) {
        AboutSubScreen(
            autoCheckUpdates = config.autoCheckUpdates,
            liquidGlassEnabled = config.enableLiquidGlass,
            updateState = updateState,
            integrityReport = integrityReport,
            onBack = onBack,
            onToggleAutoCheckUpdates = { viewModel.setAutoCheckUpdates(it) },
            onCheckUpdates = { viewModel.checkForUpdates(manual = true) },
            onOpenUpdateSheet = { viewModel.reopenUpdateSheet() },
            onOpenGuide = onOpenGuide,
            onOpenUrl = onOpenUrl,
            onReplayWelcome = onReplayWelcome
        )
    }
}

@Composable
private fun UpdateSheetHost(
    viewModel: MainViewModel,
    enabled: Boolean,
    onOpenUrl: (String) -> Unit
) {
    if (!enabled) return
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val availableRelease = updateState.availableRelease
    if (updateState.showReleaseSheet && availableRelease != null) {
        UpdateAvailableBottomSheet(
            release = availableRelease,
            onDismiss = { viewModel.dismissUpdateSheet() },
            onDownloadApk = { url ->
                viewModel.dismissUpdateSheet()
                val target = url.takeIf { UpdateChecker.isTrustedReleaseUrl(it, requireDownloadPath = true) } ?: UpdateChecker.RELEASES_PAGE_URL
                onOpenUrl(target)
            },
            onOpenReleasePage = { url ->
                viewModel.dismissUpdateSheet()
                val target = url.takeIf { UpdateChecker.isTrustedReleaseUrl(it) } ?: UpdateChecker.RELEASES_PAGE_URL
                onOpenUrl(target)
            }
        )
    }
}

@Composable
private fun BusyOverlayHost(viewModel: MainViewModel) {
    val busyTask by viewModel.busyTask.collectAsStateWithLifecycle()
    busyTask?.let { task ->
        BusyOverlayDialog(
            task = task,
            onCancel = if (task.cancellable) {
                { viewModel.cancelCurrentTask() }
            } else null
        )
    }
}
