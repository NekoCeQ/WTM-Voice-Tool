package com.wtmt.voicechanger.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtmt.voicechanger.BuildConfig
import com.wtmt.voicechanger.util.OemPermissionGuide
import com.wtmt.voicechanger.adb.AdbErrorCategory
import com.wtmt.voicechanger.adb.AdbMappedError
import com.wtmt.voicechanger.adb.AdbPairingUiState
import com.wtmt.voicechanger.adb.AdbRecoveryAction
import com.wtmt.voicechanger.storage.ShizukuSnapshot
import com.wtmt.voicechanger.ui.ManualAdbSheetUiState
import com.wtmt.voicechanger.ui.PermissionFailureTrackerState
import com.wtmt.voicechanger.data.AppConfig
import com.wtmt.voicechanger.data.BackupManifest
import com.wtmt.voicechanger.data.ThemeAccent
import com.wtmt.voicechanger.data.ThemeMode
import com.wtmt.voicechanger.storage.AccessMode
import com.wtmt.voicechanger.storage.ProviderState
import com.wtmt.voicechanger.storage.ProviderStatus
import com.wtmt.voicechanger.storage.StorageOverview
import com.wtmt.voicechanger.ui.UpdateUiState
import com.wtmt.voicechanger.ui.components.GlassCard
import com.wtmt.voicechanger.ui.components.LocalSpotlightRegistry
import com.wtmt.voicechanger.ui.components.NonDraggableBottomSheetDialog
import com.wtmt.voicechanger.ui.components.ObsidianGradientButton
import com.wtmt.voicechanger.ui.components.ObsidianSegmentedBar
import com.wtmt.voicechanger.ui.components.SectionHeader
import com.wtmt.voicechanger.ui.components.SheetHeader
import com.wtmt.voicechanger.ui.components.SpotlightTarget
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.consumeHorizontalOverscroll
import com.wtmt.voicechanger.ui.components.formatFileSize
import com.wtmt.voicechanger.ui.components.sheetInnerCardColor
import com.wtmt.voicechanger.ui.components.spotlightTarget
import com.wtmt.voicechanger.ui.components.wtmFilterChipBorder
import com.wtmt.voicechanger.ui.components.wtmFilterChipColors
import com.wtmt.voicechanger.ui.components.wtmOutlinedTextFieldColors
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import com.wtmt.voicechanger.ui.theme.WtmSpacing
import com.wtmt.voicechanger.ui.theme.WtmTextStyles
import com.wtmt.voicechanger.ui.theme.paletteForAccent
import com.wtmt.voicechanger.util.DiagnosticLogStats
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    config: AppConfig,
    storageOverview: StorageOverview,
    shizukuSnapshot: ShizukuSnapshot,
    shizukuPermissionDenied: Boolean,
    backupManifest: BackupManifest,
    hasOverlayPermission: Boolean,
    adbPairingState: AdbPairingUiState,
    adbLastError: AdbMappedError?,
    manualAdbSheetState: ManualAdbSheetUiState,
    permissionFailureState: PermissionFailureTrackerState = PermissionFailureTrackerState(),
    updateState: UpdateUiState,
    logStats: DiagnosticLogStats,
    logPreviewText: String?,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onRefreshAll: () -> Unit,
    onSelectAccessMode: (AccessMode) -> Unit,
    onRequestRoot: () -> Unit,
    onRequestShizuku: () -> Unit,
    onInstallShizuku: () -> Unit,
    onLaunchShizuku: () -> Unit,
    onStartAdbNotificationPairing: () -> Unit,
    onStopAdbNotificationPairing: () -> Unit,
    onOpenManualAdbSheet: (Int?) -> Unit,
    onSelectManualAdbMode: (Int) -> Unit,
    onDismissManualAdbSheet: () -> Unit,
    onPairAdbManual: (String, Int, String) -> Unit,
    onActivateAdbDaemon: (String?, Int?) -> Unit,
    onStopAdbDaemon: () -> Unit,
    onOpenDeveloperOptions: () -> Unit,
    onCopyPermissionDiagnostics: () -> Unit = {},
    onRequestOverlayPermission: () -> Unit,
    onToggleFloatingOverlay: (Boolean) -> Unit,
    onToggleAutoRestoreBeforeLaunch: (Boolean) -> Unit,
    onToggleAutoRestoreOnExit: (Boolean) -> Unit,
    onToggleLiquidGlass: (Boolean) -> Unit,
    onToggleFloatingBottomBar: (Boolean) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectThemeAccent: (ThemeAccent) -> Unit,
    onOpenAbout: () -> Unit,
    onSaveGamePath: (String, String, String) -> Boolean,
    onResetGamePath: () -> Unit,
    onToggleAutoBackup: (Boolean) -> Unit,
    onClearBackupVault: () -> Unit,
    onToggleDiagnosticLogging: (Boolean) -> Unit,
    onOpenLogPreview: () -> Unit,
    onDismissLogPreview: () -> Unit,
    onExportDiagnosticLogs: () -> Unit,
    onClearDiagnosticLogs: () -> Unit,
    onOpenConfigWizard: () -> Unit = {},
    topBarCollapsePx: Float = 0f,
    onExpandTopBar: () -> Unit = {},
    onTopScrollOffsetChanged: (Float) -> Unit = {},
    spotlightTarget: SpotlightTarget? = null
) {
    var pkgText by remember(config.packageName) { mutableStateOf(config.packageName) }
    var subPathText by remember(config.soundSubPath) { mutableStateOf(config.soundSubPath) }
    var customOverrideText by remember(config.customSoundRootOverride) {
        mutableStateOf(config.customSoundRootOverride.orEmpty())
    }
    LaunchedEffect(config.packageName) { pkgText = config.packageName }
    LaunchedEffect(config.soundSubPath) { subPathText = config.soundSubPath }
    LaunchedEffect(config.customSoundRootOverride) {
        customOverrideText = config.customSoundRootOverride.orEmpty()
    }
    var showPathEditor by remember { mutableStateOf(false) }
    var confirmClearBackup by remember { mutableStateOf(false) }
    val handleAdbRecoveryAction: (AdbRecoveryAction) -> Unit = { action ->
        when (action) {
            AdbRecoveryAction.OPEN_WIRELESS_DEBUG -> onOpenDeveloperOptions()
            AdbRecoveryAction.RE_PAIR -> onStartAdbNotificationPairing()
            AdbRecoveryAction.ENTER_PORT -> {
                val tab = if (adbLastError?.category == AdbErrorCategory.PAIRING_CODE_INVALID) 0 else 1
                onOpenManualAdbSheet(tab)
            }
        }
    }
    var showOtherEngines by remember { mutableStateOf(false) }
    val oemChecklist = remember { OemPermissionGuide.forCurrentDevice() }
    LaunchedEffect(storageOverview.selectedMode, storageOverview.isReady) {
        if (storageOverview.isReady) {
            showOtherEngines = false
        }
    }
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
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

    val spotlightRegistry = LocalSpotlightRegistry.current
    LaunchedEffect(spotlightTarget) {
        when (spotlightTarget) {
            SpotlightTarget.SETTINGS_SHIZUKU_CARD -> {
                showOtherEngines = false
                if (spotlightRegistry?.isPositioning == true) {
                    delay(150L)
                }
                withFrameNanos {}
                val layoutInfo = listState.layoutInfo
                val visible = layoutInfo.visibleItemsInfo.firstOrNull { it.key == "permission_engine" }
                val fullyInSafeViewport = visible != null &&
                    visible.offset > layoutInfo.viewportStartOffset + 24 &&
                    (visible.offset + visible.size) < layoutInfo.viewportEndOffset - 24
                if (!fullyInSafeViewport) {
                    spotlightRegistry?.setPositioning(true)
                    val targetIdx = if (updateState.availableRelease != null) 1 else 0
                    listState.animateScrollToItem(targetIdx)
                    withFrameNanos {}
                    withFrameNanos {}
                    spotlightRegistry?.setPositioning(false)
                } else {
                    spotlightRegistry?.setPositioning(false)
                }
            }
            SpotlightTarget.TOP_HELP_BUTTON -> {
                onExpandTopBar()
                if (spotlightRegistry?.isPositioning == true) {
                    withFrameNanos {}
                    withFrameNanos {}
                    spotlightRegistry.setPositioning(false)
                }
            }
            else -> Unit
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = WtmSpacing.lg,
            end = WtmSpacing.lg,
            top = contentPadding.calculateTopPadding() + WtmSpacing.sm,
            bottom = contentPadding.calculateBottomPadding() + WtmSpacing.xxl
        ),
        verticalArrangement = Arrangement.spacedBy(WtmSpacing.lg)
    ) {
        // 0. Update available light banner
        if (updateState.availableRelease != null) {
            item(key = "settings_update_banner") {
                val rel = updateState.availableRelease
                GlassCard(
                    containerColor = WtmColors.TechYellow.copy(alpha = if (WtmColors.IsLight) 0.12f else 0.14f),
                    borderColor = WtmColors.TechYellow.copy(alpha = 0.50f),
                    shape = ObsidianShapes.CardMedium
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ObsidianShapes.CardMedium)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenAbout()
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = WtmColors.TechYellow,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "发现新版本 v${rel.versionName}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = WtmColors.TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "去更新",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = WtmColors.TechYellow
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "查看更新",
                            tint = WtmColors.TechYellow,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 1. Permission Engine (explicit inline selection on each card, no auto-fallback)
        item {
            SectionHeader(
                title = "权限引擎",
                subtitle = "直接在下方点选要使用的权限；若当前所选权限不可用将在框内提示原因",
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        TextButton(
                            onClick = onOpenConfigWizard,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(
                                text = "配置向导",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = WtmColors.TechYellow,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        IconButton(
                            onClick = onRefreshAll,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "重新检测", tint = WtmColors.TextSecondary)
                        }
                    }
                }
            )
        }

        item(key = "permission_engine") {
            val pinnedMode = when (storageOverview.selectedMode) {
                AccessMode.AUTO -> storageOverview.activeProviderMode ?: AccessMode.SHIZUKU
                else -> storageOverview.selectedMode
            }
            val pinnedSelected = storageOverview.selectedMode == pinnedMode ||
                (storageOverview.selectedMode == AccessMode.AUTO && storageOverview.activeProviderMode == pinnedMode)
            val shizukuStatus = storageOverview.statuses[AccessMode.SHIZUKU]
            val otherEngineSummary = remember(pinnedMode) {
                buildList {
                    if (pinnedMode != AccessMode.SHIZUKU) add("Shizuku")
                    if (pinnedMode != AccessMode.WIRELESS_ADB) add("内置无线 ADB")
                    if (pinnedMode != AccessMode.ROOT) add("Root")
                }.joinToString(" / ")
            }
            val arrowRotation by animateFloatAsState(
                targetValue = if (showOtherEngines) 180f else 0f,
                animationSpec = tween(durationMillis = 180),
                label = "other_engines_arrow"
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Active selected engine card pinned at top
                when (pinnedMode) {
                    AccessMode.AUTO, AccessMode.SHIZUKU -> ShizukuStatusCard(
                        modifier = Modifier.spotlightTarget(SpotlightTarget.SETTINGS_SHIZUKU_CARD),
                        snapshot = shizukuSnapshot,
                        status = shizukuStatus,
                        isSelected = pinnedSelected,
                        permissionDenied = shizukuPermissionDenied,
                        onSelect = {
                            if (!pinnedSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectAccessMode(pinnedMode)
                            }
                        },
                        onInstallShizuku = onInstallShizuku,
                        onLaunchShizuku = onLaunchShizuku,
                        onRequestShizuku = onRequestShizuku,
                        onRefreshAll = onRefreshAll
                    )
                    AccessMode.WIRELESS_ADB -> WirelessAdbProviderCard(
                        modifier = Modifier.spotlightTarget(SpotlightTarget.SETTINGS_SHIZUKU_CARD),
                        status = storageOverview.statuses[AccessMode.WIRELESS_ADB],
                        isSelected = pinnedSelected,
                        isPairedOnce = config.adbPairedOnce,
                        pairingState = adbPairingState,
                        lastError = adbLastError,
                        onHandleRecoveryAction = handleAdbRecoveryAction,
                        onSelect = {
                            if (!pinnedSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectAccessMode(pinnedMode)
                            }
                        },
                        onStartNotificationPairing = onStartAdbNotificationPairing,
                        onStopNotificationPairing = onStopAdbNotificationPairing,
                        onActivateAuto = { onActivateAdbDaemon(null, null) },
                        onOpenManualSheet = { onOpenManualAdbSheet(null) },
                        onStopDaemon = onStopAdbDaemon,
                        onOpenDeveloperOptions = onOpenDeveloperOptions
                    )
                    AccessMode.ROOT -> ProviderStatusCard(
                        modifier = Modifier.spotlightTarget(SpotlightTarget.SETTINGS_SHIZUKU_CARD),
                        title = "Root 权限 (libsu)",
                        status = storageOverview.statuses[AccessMode.ROOT],
                        isSelected = pinnedSelected,
                        onSelect = {
                            if (!pinnedSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectAccessMode(pinnedMode)
                            }
                        },
                        actionLabel = "申请 / 检测 Root",
                        onAction = onRequestRoot
                    )
                }

                if (permissionFailureState.consecutiveFailures >= 2 && !storageOverview.isReady) {
                    GlassCard(
                        containerColor = WtmColors.AlertCrimson.copy(alpha = if (WtmColors.IsLight) 0.06f else 0.12f),
                        borderColor = WtmColors.AlertCrimson.copy(alpha = 0.45f),
                        shape = ObsidianShapes.CardMedium
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = WtmColors.AlertCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "已连续失败 ${permissionFailureState.consecutiveFailures} 次",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WtmColors.AlertCrimson
                                )
                                Text(
                                    text = "可复制不含敏感令牌的诊断信息用于排查",
                                    style = WtmTextStyles.CompactLabel,
                                    color = WtmColors.TextSecondary
                                )
                            }
                            OutlinedButton(
                                onClick = onCopyPermissionDiagnostics,
                                modifier = Modifier.height(34.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = ObsidianShapes.Pill
                            ) {
                                Text("复制诊断信息", style = WtmTextStyles.CompactLabel)
                            }
                        }
                    }
                }

                if (pinnedMode != AccessMode.ROOT) {
                    OemPermissionChecklistCard(
                        checklist = oemChecklist,
                        defaultExpanded = !storageOverview.isReady
                    )
                }

                // Collapsed switcher for other permission engines
                GlassCard(
                    containerColor = WtmColors.SurfaceDark,
                    shape = ObsidianShapes.CardMedium
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ObsidianShapes.CardMedium)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showOtherEngines = !showOtherEngines
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "切换其他权限引擎",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = WtmColors.TextPrimary
                                )
                                if (otherEngineSummary.isNotEmpty()) {
                                    Text(
                                        text = otherEngineSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WtmColors.TextSecondary
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = if (showOtherEngines) "收起" else "展开",
                                tint = WtmColors.TextSecondary,
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer { rotationZ = arrowRotation }
                            )
                        }
                        AnimatedVisibility(visible = showOtherEngines) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (pinnedMode != AccessMode.SHIZUKU) {
                                    ShizukuStatusCard(
                                        snapshot = shizukuSnapshot,
                                        status = shizukuStatus,
                                        isSelected = false,
                                        permissionDenied = shizukuPermissionDenied,
                                        onSelect = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectAccessMode(AccessMode.SHIZUKU)
                                        },
                                        onInstallShizuku = onInstallShizuku,
                                        onLaunchShizuku = onLaunchShizuku,
                                        onRequestShizuku = onRequestShizuku,
                                        onRefreshAll = onRefreshAll
                                    )
                                }
                                if (pinnedMode != AccessMode.WIRELESS_ADB) {
                                    WirelessAdbProviderCard(
                                        status = storageOverview.statuses[AccessMode.WIRELESS_ADB],
                                        isSelected = false,
                                        isPairedOnce = config.adbPairedOnce,
                                        pairingState = adbPairingState,
                                        lastError = adbLastError,
                                        onHandleRecoveryAction = handleAdbRecoveryAction,
                                        onSelect = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectAccessMode(AccessMode.WIRELESS_ADB)
                                        },
                                        onStartNotificationPairing = onStartAdbNotificationPairing,
                                        onStopNotificationPairing = onStopAdbNotificationPairing,
                                        onActivateAuto = { onActivateAdbDaemon(null, null) },
                                        onOpenManualSheet = { onOpenManualAdbSheet(null) },
                                        onStopDaemon = onStopAdbDaemon,
                                        onOpenDeveloperOptions = onOpenDeveloperOptions
                                    )
                                }
                                if (pinnedMode != AccessMode.ROOT) {
                                    ProviderStatusCard(
                                        title = "Root 权限 (libsu)",
                                        status = storageOverview.statuses[AccessMode.ROOT],
                                        isSelected = false,
                                        onSelect = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectAccessMode(AccessMode.ROOT)
                                        },
                                        actionLabel = "申请 / 检测 Root",
                                        onAction = onRequestRoot
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Anti-Integrity & Edge-Snap Pill
        item {
            Spacer(Modifier.size(2.dp))
            SectionHeader(
                title = "防校验与悬浮热替换",
                subtitle = "进入主大厅后单按钮一键替换，成功 2 秒自动隐藏"
            )
        }

        item {
            GlassCard(containerColor = WtmColors.SurfaceElevated) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "悬浮窗权限",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.TextPrimary
                            )
                            Text(
                                text = if (hasOverlayPermission) "已授予，将在屏幕边缘显示悬浮按钮" else "未授予，仅通过通知栏快捷按钮替换",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (hasOverlayPermission) WtmColors.SignalGreen else WtmColors.TechYellow
                            )
                        }
                        OutlinedButton(
                            onClick = onRequestOverlayPermission,
                            contentPadding = PaddingValues(horizontal = WtmSpacing.md, vertical = WtmSpacing.xs),
                            shape = ObsidianShapes.Pill
                        ) {
                            Text(if (hasOverlayPermission) "管理" else "去开启", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    HorizontalDivider(color = WtmColors.BorderSubtle)

                    SettingsSwitchRow(
                        title = "启用边缘单按钮悬浮窗",
                        subtitle = "松手自动吸边，点一下替换，成功 2 秒自动隐藏（长按可手动关闭）",
                        checked = config.enableFloatingOverlay,
                        onCheckedChange = onToggleFloatingOverlay
                    )
                    HorizontalDivider(color = WtmColors.BorderSubtle)
                    SettingsSwitchRow(
                        title = "启动游戏前自动保持原版语音",
                        subtitle = "防止开屏完整性检测触发重新下载原版资源",
                        checked = config.autoRestoreBeforeLaunch,
                        onCheckedChange = onToggleAutoRestoreBeforeLaunch
                    )
                    HorizontalDivider(color = WtmColors.BorderSubtle)
                    SettingsSwitchRow(
                        title = "退出游戏后自动还原原版语音",
                        subtitle = "后台监测游戏关闭后自动还原，下次启动秒过校验",
                        checked = config.autoRestoreOnGameExit,
                        onCheckedChange = onToggleAutoRestoreOnExit
                    )
                }
            }
        }

        // 3. Appearance, Theme Accent & Liquid Glass Switches
        item {
            Spacer(Modifier.size(2.dp))
            SectionHeader(
                title = "外观与显示",
                subtitle = "自定义主题强调色、底栏模糊与悬浮样式，即时生效"
            )
        }

        item {
            GlassCard(containerColor = WtmColors.SurfaceElevated) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "外观模式",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = WtmColors.TextPrimary
                            )
                            StatusPill(
                                text = config.themeMode.label,
                                color = WtmColors.TextSecondary
                            )
                        }
                        ObsidianSegmentedBar(
                            items = ThemeMode.entries,
                            selected = config.themeMode,
                            labelOf = { it.label },
                            onSelect = { mode ->
                                if (mode != config.themeMode) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectThemeMode(mode)
                                }
                            }
                        )
                    }

                    HorizontalDivider(color = WtmColors.BorderSubtle)

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "主题强调色",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = WtmColors.TextPrimary
                            )
                            StatusPill(
                                text = config.themeAccent.label,
                                color = WtmColors.TechYellow
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .consumeHorizontalOverscroll()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ThemeAccent.entries.forEach { preset ->
                                val presetPalette = paletteForAccent(preset, WtmColors.IsLight)
                                val selected = config.themeAccent == preset
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .clip(ObsidianShapes.ButtonCompact)
                                        .clickable {
                                            if (!selected) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectThemeAccent(preset)
                                            }
                                        }
                                        .padding(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(presetPalette.gradientStart, presetPalette.gradientEnd)
                                                )
                                            )
                                            .border(
                                                width = if (selected) 2.dp else 1.dp,
                                                color = if (selected) WtmColors.TextPrimary else WtmColors.BorderGlass,
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = preset.label,
                                                tint = presetPalette.onAccent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = preset.label,
                                        style = WtmTextStyles.CompactLabel,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) WtmColors.TextPrimary else WtmColors.TextSecondary
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = WtmColors.BorderSubtle)

                    SettingsSwitchRow(
                        title = "毛玻璃与背景微光",
                        subtitle = "开启底栏实时背景模糊与顶部氛围微光；关闭切换纯净低功耗纯色",
                        checked = config.enableLiquidGlass,
                        onCheckedChange = onToggleLiquidGlass
                    )
                    HorizontalDivider(color = WtmColors.BorderSubtle)
                    SettingsSwitchRow(
                        title = "悬浮胶囊底栏",
                        subtitle = "底栏悬空浮于内容之上并带滑动胶囊指示器；关闭恢复经典贴底导航栏",
                        checked = config.enableFloatingBottomBar,
                        onCheckedChange = onToggleFloatingBottomBar
                    )
                }
            }
        }

        // 3. Game Path & Backup Vault
        item {
            Spacer(Modifier.size(2.dp))
            SectionHeader(
                title = "游戏路径与备份库",
                subtitle = "默认指向 com.gaijingames.wtm/files/sound"
            )
        }

        item {
            GlassCard(containerColor = WtmColors.SurfaceElevated) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "当前目标音频目录",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = WtmColors.TextPrimary
                            )
                            Text(
                                text = "默认无需修改，仅测试服或特殊包名时自定义",
                                style = MaterialTheme.typography.bodySmall,
                                color = WtmColors.TextSecondary
                            )
                        }
                        TextButton(
                            onClick = { showPathEditor = !showPathEditor },
                            contentPadding = PaddingValues(horizontal = WtmSpacing.sm, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (showPathEditor) "收起" else "修改路径",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.TextSecondary
                            )
                            val pathEditorArrowRotation by animateFloatAsState(
                                targetValue = if (showPathEditor) 180f else 0f,
                                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                label = "path_editor_arrow_rot"
                            )
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = WtmColors.TextSecondary,
                                modifier = Modifier
                                    .size(16.dp)
                                    .graphicsLayer { rotationZ = pathEditorArrowRotation }
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ObsidianShapes.ButtonCompact)
                            .background(sheetInnerCardColor())
                            .border(0.75.dp, WtmColors.BorderSubtle, ObsidianShapes.ButtonCompact)
                            .padding(horizontal = WtmSpacing.md, vertical = WtmSpacing.sm)
                    ) {
                        Text(
                            text = config.resolvedSoundDir,
                            style = WtmTextStyles.PathMono,
                            color = WtmColors.TextSecondary
                        )
                    }

                    AnimatedVisibility(visible = showPathEditor) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = pkgText,
                                onValueChange = { pkgText = it },
                                label = { Text("游戏包名") },
                                singleLine = true,
                                shape = ObsidianShapes.InputField,
                                colors = wtmOutlinedTextFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = subPathText,
                                onValueChange = { subPathText = it },
                                label = { Text("音频相对路径") },
                                singleLine = true,
                                shape = ObsidianShapes.InputField,
                                colors = wtmOutlinedTextFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = customOverrideText,
                                onValueChange = { customOverrideText = it },
                                label = { Text("自定义完整路径覆盖（留空则按上方拼接）") },
                                placeholder = { Text(AppConfig.DEFAULT_SOUND_DIR) },
                                singleLine = true,
                                shape = ObsidianShapes.InputField,
                                colors = wtmOutlinedTextFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                ObsidianGradientButton(
                                    text = "保存路径",
                                    onClick = {
                                        if (onSaveGamePath(pkgText, subPathText, customOverrideText)) {
                                            showPathEditor = false
                                        }
                                    },
                                    height = 44.dp,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = {
                                        onResetGamePath()
                                        pkgText = AppConfig.DEFAULT_PACKAGE_NAME
                                        subPathText = AppConfig.DEFAULT_SOUND_SUB_PATH
                                        customOverrideText = ""
                                        showPathEditor = false
                                    },
                                    shape = ObsidianShapes.ButtonCompact
                                ) {
                                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("默认")
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = WtmColors.BorderSubtle)

                    SettingsSwitchRow(
                        title = "替换前自动备份原版文件",
                        subtitle = if (backupManifest.entries.isEmpty()) {
                            "当前备份库：0 个文件"
                        } else {
                            "替换时自动保留原版副本，随时一键还原"
                        },
                        checked = config.autoBackupBeforeApply,
                        onCheckedChange = onToggleAutoBackup
                    )

                    if (backupManifest.entries.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "已备份 ${backupManifest.entries.size} 个原版文件（${formatFileSize(backupManifest.totalBackupSize)}）",
                                style = MaterialTheme.typography.bodySmall,
                                color = WtmColors.TextSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { confirmClearBackup = true },
                                colors = ButtonDefaults.textButtonColors(contentColor = WtmColors.AlertCrimson),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("清空", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // 4. Diagnostic Logging
        item {
            Spacer(Modifier.size(2.dp))
            SectionHeader(
                title = "诊断日志",
                subtitle = "遇到权限异常、导入失败或闪退时可开启并导出日志以便排查"
            )
        }

        item {
            GlassCard(
                containerColor = WtmColors.SurfaceElevated,
                borderColor = if (logStats.hasCrashLog) {
                    WtmColors.AlertCrimson.copy(alpha = 0.45f)
                } else {
                    WtmColors.BorderGlass
                }
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsSwitchRow(
                        title = "开启诊断日志记录",
                        subtitle = when {
                            logStats.hasCrashLog ->
                                "检测到上次闪退堆栈记录 · 当前占用 ${formatFileSize(logStats.totalBytes)}（自动限容 2 MB，不含隐私）"
                            config.enableDiagnosticLogging ->
                                "正在记录权限、适配、增强与热替换节点 · 已占用 ${formatFileSize(logStats.totalBytes)}（上限 2 MB）"
                            else ->
                                "默认关闭（零后台写入）；若发生意外闪退仍会自动保留崩溃堆栈"
                        },
                        checked = config.enableDiagnosticLogging,
                        onCheckedChange = onToggleDiagnosticLogging
                    )

                    HorizontalDivider(color = WtmColors.BorderSubtle)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onOpenLogPreview,
                            shape = ObsidianShapes.ButtonCompact,
                            contentPadding = PaddingValues(horizontal = WtmSpacing.md, vertical = WtmSpacing.sm),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(WtmSpacing.xs))
                            Text("查看", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = onExportDiagnosticLogs,
                            shape = ObsidianShapes.ButtonCompact,
                            contentPadding = PaddingValues(horizontal = WtmSpacing.md, vertical = WtmSpacing.sm),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(WtmSpacing.xs))
                            Text("导出", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = onClearDiagnosticLogs,
                            enabled = logStats.hasAnyLogs,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = WtmColors.AlertCrimson),
                            shape = ObsidianShapes.ButtonCompact,
                            contentPadding = PaddingValues(horizontal = WtmSpacing.md, vertical = WtmSpacing.sm)
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(WtmSpacing.xs))
                            Text("清空", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // 5. About & Updates Sub-Menu Entry
        item {
            Spacer(Modifier.size(2.dp))
            GlassCard(
                containerColor = WtmColors.SurfaceElevated,
                borderColor = if (updateState.availableRelease != null) {
                    WtmColors.TechYellow.copy(alpha = 0.55f)
                } else {
                    WtmColors.BorderGlass
                },
                shape = ObsidianShapes.CardMedium
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ObsidianShapes.ButtonCompact)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenAbout()
                        }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (updateState.availableRelease != null) WtmColors.TechYellow.copy(alpha = 0.14f) else WtmColors.SurfaceHighlight),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = if (updateState.availableRelease != null) WtmColors.TechYellow else WtmColors.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "关于与更新",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = WtmColors.TextPrimary
                        )
                        Text(
                            text = if (updateState.availableRelease != null) {
                                "发现新版本 v${updateState.availableRelease.versionName} · 点击查看更新与制作人员"
                            } else {
                                "WTMVoiceTool v${BuildConfig.VERSION_NAME} · 更新、GitHub 与制作人员"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (updateState.availableRelease != null) {
                                WtmColors.TechYellow
                            } else {
                                WtmColors.TextSecondary
                            }
                        )
                    }
                    if (updateState.availableRelease != null) {
                        StatusPill(
                            text = "有新版",
                            color = WtmColors.TechYellow
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "进入关于与更新",
                        tint = WtmColors.TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    if (confirmClearBackup) {
        AlertDialog(
            onDismissRequest = { confirmClearBackup = false },
            shape = ObsidianShapes.CardLarge,
            containerColor = WtmColors.SurfaceElevated,
            title = { Text("确认清空原版备份库？", fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "清空后将无法使用「还原原版」恢复之前的游戏语音文件，请确保当前游戏为原版或已自行备份。",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    shape = ObsidianShapes.ButtonCompact,
                    onClick = {
                        confirmClearBackup = false
                        onClearBackupVault()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WtmColors.AlertCrimson)
                ) { Text("确认清空", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearBackup = false }) { Text("取消") }
            }
        )
    }

    if (manualAdbSheetState.visible) {
        ManualWirelessAdbSheet(
            sheetState = manualAdbSheetState,
            onSelectMode = onSelectManualAdbMode,
            onDismiss = onDismissManualAdbSheet,
            onOpenDeveloperOptions = onOpenDeveloperOptions,
            onPairManual = onPairAdbManual,
            onActivateManual = onActivateAdbDaemon
        )
    }

    if (logPreviewText != null) {
        DiagnosticLogPreviewSheet(
            logText = logPreviewText,
            logStats = logStats,
            onDismiss = onDismissLogPreview,
            onExport = {
                onDismissLogPreview()
                onExportDiagnosticLogs()
            },
            onClear = {
                onClearDiagnosticLogs()
            }
        )
    }
}
