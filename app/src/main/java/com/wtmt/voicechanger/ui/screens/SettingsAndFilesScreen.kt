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
import com.wtmt.voicechanger.adb.AdbPairingUiState
import com.wtmt.voicechanger.data.AppConfig
import com.wtmt.voicechanger.data.BackupManifest
import com.wtmt.voicechanger.data.ThemeAccent
import com.wtmt.voicechanger.data.ThemeMode
import com.wtmt.voicechanger.storage.AccessMode
import com.wtmt.voicechanger.storage.ProviderState
import com.wtmt.voicechanger.storage.ProviderStatus
import com.wtmt.voicechanger.storage.SafStorageProvider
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
    backupManifest: BackupManifest,
    hasOverlayPermission: Boolean,
    adbPairingState: AdbPairingUiState,
    updateState: UpdateUiState,
    logStats: DiagnosticLogStats,
    logPreviewText: String?,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onRefreshAll: () -> Unit,
    onSelectAccessMode: (AccessMode) -> Unit,
    onRequestRoot: () -> Unit,
    onRequestShizuku: () -> Unit,
    onStartAdbNotificationPairing: () -> Unit,
    onStopAdbNotificationPairing: () -> Unit,
    onPairAdbManual: (String, Int, String) -> Unit,
    onActivateAdbDaemon: (String?, Int?) -> Unit,
    onStopAdbDaemon: () -> Unit,
    onOpenDeveloperOptions: () -> Unit,
    onRequestSaf: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onToggleFloatingOverlay: (Boolean) -> Unit,
    onToggleAutoRestoreBeforeLaunch: (Boolean) -> Unit,
    onToggleAutoRestoreOnExit: (Boolean) -> Unit,
    onToggleLiquidGlass: (Boolean) -> Unit,
    onToggleFloatingBottomBar: (Boolean) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectThemeAccent: (ThemeAccent) -> Unit,
    onOpenAbout: () -> Unit,
    onSaveGamePath: (String, String, String) -> Unit,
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
    onTopScrollOffsetChanged: (Float) -> Unit = {},
    spotlightTarget: SpotlightTarget? = null
) {
    var pkgText by remember(config.packageName) { mutableStateOf(config.packageName) }
    var subPathText by remember(config.soundSubPath) { mutableStateOf(config.soundSubPath) }
    var customOverrideText by remember(config.customSoundRootOverride) {
        mutableStateOf(config.customSoundRootOverride.orEmpty())
    }
    var showPathEditor by remember { mutableStateOf(false) }
    var showManualAdbSheet by remember { mutableStateOf(false) }
    var confirmClearBackup by remember { mutableStateOf(false) }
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
        if (spotlightTarget == SpotlightTarget.SETTINGS_SHIZUKU_CARD) {
            withFrameNanos {}
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo.firstOrNull { it.index == 1 }
            val fullyInSafeViewport = visible != null &&
                visible.offset > layoutInfo.viewportStartOffset + 24 &&
                (visible.offset + visible.size) < layoutInfo.viewportEndOffset - 24
            if (!fullyInSafeViewport) {
                spotlightRegistry?.setPositioning(true)
                delay(110L)
                listState.animateScrollToItem(0)
                withFrameNanos {}
                spotlightRegistry?.setPositioning(false)
            } else {
                spotlightRegistry?.setPositioning(false)
            }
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

        item {
            val selectedMode = storageOverview.selectedMode
            val shizukuStatus = storageOverview.statuses[AccessMode.SHIZUKU]
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ProviderStatusCard(
                    modifier = if (selectedMode == AccessMode.SHIZUKU) {
                        Modifier.spotlightTarget(SpotlightTarget.SETTINGS_SHIZUKU_CARD)
                    } else {
                        Modifier
                    },
                    title = "Shizuku（推荐）",
                    status = shizukuStatus,
                    isSelected = selectedMode == AccessMode.SHIZUKU,
                    hint = if (selectedMode == AccessMode.SHIZUKU && shizukuStatus?.isReady != true) {
                        "请先在 Shizuku 内启动服务；若授权列表未刷新，点下方申请按钮后重启 Shizuku 重试。"
                    } else null,
                    onSelect = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectAccessMode(AccessMode.SHIZUKU)
                    },
                    actionLabel = "申请 Shizuku 授权",
                    onAction = onRequestShizuku
                )
                WirelessAdbProviderCard(
                    modifier = if (selectedMode == AccessMode.WIRELESS_ADB) {
                        Modifier.spotlightTarget(SpotlightTarget.SETTINGS_SHIZUKU_CARD)
                    } else {
                        Modifier
                    },
                    status = storageOverview.statuses[AccessMode.WIRELESS_ADB],
                    isSelected = selectedMode == AccessMode.WIRELESS_ADB,
                    isPairedOnce = config.adbPairedOnce,
                    pairingState = adbPairingState,
                    onSelect = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectAccessMode(AccessMode.WIRELESS_ADB)
                    },
                    onStartNotificationPairing = onStartAdbNotificationPairing,
                    onStopNotificationPairing = onStopAdbNotificationPairing,
                    onActivateAuto = { onActivateAdbDaemon(null, null) },
                    onOpenManualSheet = { showManualAdbSheet = true },
                    onStopDaemon = onStopAdbDaemon,
                    onOpenDeveloperOptions = onOpenDeveloperOptions
                )
                ProviderStatusCard(
                    modifier = if (selectedMode == AccessMode.ROOT) {
                        Modifier.spotlightTarget(SpotlightTarget.SETTINGS_SHIZUKU_CARD)
                    } else {
                        Modifier
                    },
                    title = "Root 权限 (libsu)",
                    status = storageOverview.statuses[AccessMode.ROOT],
                    isSelected = selectedMode == AccessMode.ROOT,
                    onSelect = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectAccessMode(AccessMode.ROOT)
                    },
                    actionLabel = "申请 / 检测 Root",
                    onAction = onRequestRoot
                )
                val safLocked = remember { SafStorageProvider.isRestrictedByOs() }
                ProviderStatusCard(
                    modifier = if (selectedMode == AccessMode.SAF) {
                        Modifier.spotlightTarget(SpotlightTarget.SETTINGS_SHIZUKU_CARD)
                    } else {
                        Modifier
                    },
                    title = "SAF 系统目录授权",
                    status = storageOverview.statuses[AccessMode.SAF],
                    isSelected = selectedMode == AccessMode.SAF,
                    locked = safLocked,
                    lockedBadge = "Android 13+ 已锁定",
                    lockedMessage = "当前为 Android ${Build.VERSION.RELEASE}（13+），系统已禁止 SAF 访问 Android/data 目录，请改用上方「Shizuku」「内置无线 ADB」或「Root」",
                    onSelect = {
                        if (!safLocked) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectAccessMode(AccessMode.SAF)
                        }
                    },
                    actionLabel = "选择 sound 目录",
                    onAction = onRequestSaf
                )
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
                    SettingsSwitchRow(
                        title = "启动游戏前自动保持原版语音",
                        subtitle = "防止开屏完整性检测触发重新下载原版资源",
                        checked = config.autoRestoreBeforeLaunch,
                        onCheckedChange = onToggleAutoRestoreBeforeLaunch
                    )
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
            GlassCard(containerColor = WtmColors.SurfaceGlassElevated) {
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
                                        onSaveGamePath(pkgText, subPathText, customOverrideText)
                                        showPathEditor = false
                                    },
                                    height = 44.dp,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = {
                                        onResetGamePath()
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
                        subtitle = "当前备份库：${backupManifest.entries.size} 个文件 (${formatFileSize(backupManifest.totalBackupSize)})",
                        checked = config.autoBackupBeforeApply,
                        onCheckedChange = onToggleAutoBackup
                    )

                    if (backupManifest.entries.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { confirmClearBackup = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = WtmColors.AlertCrimson),
                            shape = ObsidianShapes.ButtonCompact
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(WtmSpacing.sm))
                            Text("清空原版备份库", style = MaterialTheme.typography.labelMedium)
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

    if (showManualAdbSheet) {
        ManualWirelessAdbSheet(
            isPairedOnce = config.adbPairedOnce,
            onDismiss = { showManualAdbSheet = false },
            onOpenDeveloperOptions = onOpenDeveloperOptions,
            onPairManual = { host, port, code ->
                showManualAdbSheet = false
                onPairAdbManual(host, port, code)
            },
            onActivateManual = { host, port ->
                showManualAdbSheet = false
                onActivateAdbDaemon(host, port)
            }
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

@Composable
private fun DiagnosticLogPreviewSheet(
    logText: String,
    logStats: DiagnosticLogStats,
    onDismiss: () -> Unit,
    onExport: () -> Unit,
    onClear: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var copiedHint by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    NonDraggableBottomSheetDialog(
        onDismissRequest = onDismiss,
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
                title = "诊断日志预览",
                subtitle = if (logStats.hasAnyLogs) {
                    "当前大小 ${formatFileSize(logStats.totalBytes)} · 导出可查看完整记录"
                } else {
                    "暂无日志文件"
                },
                icon = Icons.Rounded.BugReport,
                iconTint = WtmColors.TextSecondary,
                trailing = if (logStats.hasCrashLog) {
                    { StatusPill(text = "含闪退记录", color = WtmColors.AlertCrimson) }
                } else null,
                onClose = onDismiss
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(min = 160.dp)
                    .clip(ObsidianShapes.CardMedium)
                    .background(WtmColors.BgDark)
                    .border(0.75.dp, WtmColors.BorderSubtle, ObsidianShapes.CardMedium)
                    .verticalScroll(rememberScrollState())
                    .padding(WtmSpacing.md)
            ) {
                Text(
                    text = logText,
                    style = WtmTextStyles.PathMono,
                    color = WtmColors.TextSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(WtmSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ObsidianGradientButton(
                    text = "导出 .txt 分享",
                    icon = Icons.Rounded.Share,
                    onClick = onExport,
                    height = 44.dp,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(logText))
                        copiedHint = true
                    },
                    shape = ObsidianShapes.ButtonCompact
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(WtmSpacing.xs))
                    Text(if (copiedHint) "已复制" else "复制", style = MaterialTheme.typography.labelMedium)
                }
                if (logStats.hasAnyLogs) {
                    TextButton(
                        onClick = {
                            if (confirmClear) {
                                confirmClear = false
                                onClear()
                            } else {
                                confirmClear = true
                            }
                        }
                    ) {
                        Text(
                            text = if (confirmClear) "确认清空" else "清空",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (confirmClear) FontWeight.SemiBold else FontWeight.Medium,
                            color = WtmColors.AlertCrimson
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WirelessAdbProviderCard(
    status: ProviderStatus?,
    isSelected: Boolean,
    isPairedOnce: Boolean,
    pairingState: AdbPairingUiState,
    onSelect: () -> Unit,
    onStartNotificationPairing: () -> Unit,
    onStopNotificationPairing: () -> Unit,
    onActivateAuto: () -> Unit,
    onOpenManualSheet: () -> Unit,
    onStopDaemon: () -> Unit,
    onOpenDeveloperOptions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isReady = status?.isReady == true
    val isSelectedUnavailable = isSelected && !isReady

    GlassCard(
        containerColor = WtmColors.SurfaceElevated,
        borderColor = when {
            isSelected && isReady -> WtmColors.SignalGreen.copy(alpha = 0.65f)
            isSelectedUnavailable -> WtmColors.AlertCrimson.copy(alpha = 0.65f)
            pairingState.isSearching -> WtmColors.ElectricCyan.copy(alpha = 0.6f)
            else -> WtmColors.BorderGlass
        },
        shape = ObsidianShapes.CardMedium,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ObsidianShapes.ButtonCompact)
                    .clickable(onClick = onSelect),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = when {
                            isSelected && isReady -> WtmColors.SignalGreen
                            isSelected -> WtmColors.AlertCrimson
                            else -> WtmColors.TextMuted
                        },
                        modifier = Modifier.size(19.dp)
                    )
                    Icon(
                        imageVector = Icons.Rounded.WifiTethering,
                        contentDescription = null,
                        tint = if (isReady) WtmColors.SignalGreen else WtmColors.TextSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "内置无线 ADB（离线保活）",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = WtmColors.TextPrimary
                    )
                }
                if (isSelected) {
                    StatusPill(
                        text = if (isReady) "当前使用" else "已选 · 不可用",
                        color = if (isReady) WtmColors.SignalGreen else WtmColors.AlertCrimson
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .clip(ObsidianShapes.Pill)
                            .background(WtmColors.TechYellow.copy(alpha = 0.14f))
                            .border(0.75.dp, WtmColors.TechYellow.copy(alpha = 0.35f), ObsidianShapes.Pill)
                            .clickable(onClick = onSelect)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "使用此权限",
                            style = WtmTextStyles.CompactLabel,
                            fontWeight = FontWeight.SemiBold,
                            color = WtmColors.TechYellow
                        )
                    }
                }
            }

            if (isSelectedUnavailable) {
                UnavailableReasonBanner(
                    reason = status?.message ?: "内置无线 ADB 尚未激活，请先配对或一键激活保活"
                )
            } else {
                Text(
                    text = status?.message ?: "免装 Shizuku：配对激活一次后断 Wi-Fi 切流量也可用（部分机型请保持无线调试开关开启，避免被系统连带停掉）",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isReady) WtmColors.SignalGreen else WtmColors.TextSecondary
                )
            }

            if (pairingState.isSearching) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ObsidianShapes.ButtonCompact)
                        .background(sheetInnerCardColor())
                        .border(0.75.dp, WtmColors.BorderSubtle, ObsidianShapes.ButtonCompact)
                        .padding(horizontal = WtmSpacing.md, vertical = WtmSpacing.sm)
                ) {
                    Text(
                        text = pairingState.statusMessage.ifBlank { "正在监听无线调试配对服务..." },
                        style = MaterialTheme.typography.bodySmall,
                        color = WtmColors.ElectricCyan
                    )
                }
            } else if (!isReady) {
                Text(
                    text = "激活后将在后台运行独立守护进程，断 Wi-Fi 切流量通常不受影响（部分机型请保持无线调试开关开启）；仅手机重启后需再点一次「一键激活」。",
                    style = MaterialTheme.typography.bodySmall,
                    color = WtmColors.TextMuted
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(WtmSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when {
                    isReady -> {
                        OutlinedButton(
                            onClick = onStopDaemon,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = WtmColors.AlertCrimson),
                            contentPadding = PaddingValues(horizontal = WtmSpacing.md, vertical = WtmSpacing.xs),
                            shape = ObsidianShapes.Pill
                        ) {
                            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(WtmSpacing.xs))
                            Text("停止守护", style = MaterialTheme.typography.labelMedium)
                        }
                        Spacer(Modifier.weight(1f))
                        OutlinedButton(
                            onClick = onOpenManualSheet,
                            contentPadding = PaddingValues(horizontal = WtmSpacing.md, vertical = WtmSpacing.xs),
                            shape = ObsidianShapes.Pill
                        ) {
                            Text("重新配对", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    pairingState.isSearching -> {
                        OutlinedButton(
                            onClick = onOpenDeveloperOptions,
                            contentPadding = PaddingValues(horizontal = WtmSpacing.md, vertical = WtmSpacing.xs),
                            shape = ObsidianShapes.Pill,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.DeveloperMode, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(WtmSpacing.xs))
                            Text("打开开发者选项", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = onStopNotificationPairing,
                            contentPadding = PaddingValues(horizontal = WtmSpacing.md, vertical = WtmSpacing.xs),
                            shape = ObsidianShapes.Pill
                        ) {
                            Text("停止监听", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    isPairedOnce -> {
                        ObsidianGradientButton(
                            text = "一键激活保活",
                            onClick = onActivateAuto,
                            height = 36.dp,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = onStartNotificationPairing,
                            contentPadding = PaddingValues(horizontal = WtmSpacing.sm, vertical = WtmSpacing.xs),
                            shape = ObsidianShapes.Pill
                        ) {
                            Text("重配对", style = WtmTextStyles.CompactLabel)
                        }
                        OutlinedButton(
                            onClick = onOpenManualSheet,
                            contentPadding = PaddingValues(horizontal = WtmSpacing.sm, vertical = WtmSpacing.xs),
                            shape = ObsidianShapes.Pill
                        ) {
                            Text("手动", style = WtmTextStyles.CompactLabel)
                        }
                    }

                    else -> {
                        ObsidianGradientButton(
                            text = "通知栏配对",
                            onClick = onStartNotificationPairing,
                            height = 36.dp,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = onOpenManualSheet,
                            contentPadding = PaddingValues(horizontal = WtmSpacing.md, vertical = WtmSpacing.xs),
                            shape = ObsidianShapes.Pill
                        ) {
                            Text("手动配对/激活", style = WtmTextStyles.CompactLabel)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualWirelessAdbSheet(
    isPairedOnce: Boolean,
    onDismiss: () -> Unit,
    onOpenDeveloperOptions: () -> Unit,
    onPairManual: (String, Int, String) -> Unit,
    onActivateManual: (String?, Int?) -> Unit
) {
    var modeIndex by remember { mutableStateOf(if (isPairedOnce) 1 else 0) }
    var hostText by remember { mutableStateOf("127.0.0.1") }
    var pairingPortText by remember { mutableStateOf("") }
    var pairingCodeText by remember { mutableStateOf("") }
    var connectPortText by remember { mutableStateOf("") }

    NonDraggableBottomSheetDialog(
        onDismissRequest = onDismiss,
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
                title = "手动无线 ADB 配对 / 激活",
                trailing = {
                    TextButton(
                        onClick = onOpenDeveloperOptions,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text("开发者选项", style = MaterialTheme.typography.labelMedium, color = WtmColors.TechYellow)
                    }
                },
                onClose = onDismiss
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .consumeHorizontalOverscroll()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(WtmSpacing.sm)
                ) {
                    FilterChip(
                        selected = modeIndex == 0,
                        onClick = { modeIndex = 0 },
                        shape = ObsidianShapes.Pill,
                        colors = wtmFilterChipColors(inSheetOrCard = true),
                        border = wtmFilterChipBorder(selected = modeIndex == 0),
                        label = { Text("手动配对（首次）", style = MaterialTheme.typography.labelMedium) }
                    )
                    FilterChip(
                        selected = modeIndex == 1,
                        onClick = { modeIndex = 1 },
                        shape = ObsidianShapes.Pill,
                        colors = wtmFilterChipColors(inSheetOrCard = true),
                        border = wtmFilterChipBorder(selected = modeIndex == 1),
                        label = { Text("指定端口激活", style = MaterialTheme.typography.labelMedium) }
                    )
                }

                if (modeIndex == 0) {
                    Text(
                        text = "适合分屏场景：在系统「无线调试 -> 使用配对码配对设备」查看端口号与 6 位配对码填入下方，配对成功后将自动激活离线保活。",
                        style = MaterialTheme.typography.bodySmall,
                        color = WtmColors.TextSecondary
                    )
                    OutlinedTextField(
                        value = pairingPortText,
                        onValueChange = { pairingPortText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("配对端口号（IP 冒号后面的 5 位数字）") },
                        singleLine = true,
                        shape = ObsidianShapes.InputField,
                        colors = wtmOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pairingCodeText,
                        onValueChange = { pairingCodeText = it.filter { ch -> ch.isDigit() }.take(6) },
                        label = { Text("6 位配对码") },
                        singleLine = true,
                        shape = ObsidianShapes.InputField,
                        colors = wtmOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        text = "若手机自动发现端口失败，可填写系统「无线调试」主界面显示的「IP 地址和端口」冒号后面的端口号（留空则自动搜索）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = WtmColors.TextSecondary
                    )
                    OutlinedTextField(
                        value = hostText,
                        onValueChange = { hostText = it },
                        label = { Text("主机地址（本机默认 127.0.0.1）") },
                        singleLine = true,
                        shape = ObsidianShapes.InputField,
                        colors = wtmOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = connectPortText,
                        onValueChange = { connectPortText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("无线调试连接端口（留空自动发现）") },
                        singleLine = true,
                        shape = ObsidianShapes.InputField,
                        colors = wtmOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (modeIndex == 0) {
                val portInt = pairingPortText.toIntOrNull()
                ObsidianGradientButton(
                    text = "立即配对并激活保活",
                    enabled = portInt != null && portInt in 1..65535 && pairingCodeText.length == 6,
                    onClick = {
                        if (portInt != null) {
                            onPairManual(hostText, portInt, pairingCodeText)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                ObsidianGradientButton(
                    text = "激活离线保活守护进程",
                    onClick = {
                        val p = connectPortText.toIntOrNull()
                        onActivateManual(hostText.ifBlank { null }, p)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ObsidianShapes.ButtonCompact)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = WtmColors.TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = WtmColors.TextSecondary
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ProviderStatusCard(
    title: String,
    status: ProviderStatus?,
    isSelected: Boolean,
    hint: String? = null,
    locked: Boolean = false,
    lockedBadge: String? = null,
    lockedMessage: String? = null,
    onSelect: () -> Unit,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isReady = !locked && status?.isReady == true
    val isSelectedUnavailable = !locked && isSelected && !isReady
    val stateColor = when {
        locked -> WtmColors.TextMuted
        status?.state == ProviderState.READY -> WtmColors.SignalGreen
        status?.state == ProviderState.PERMISSION_REQUIRED || status?.state == ProviderState.NOT_RUNNING -> WtmColors.WarningAmber
        else -> WtmColors.TextMuted
    }

    GlassCard(
        containerColor = WtmColors.SurfaceElevated,
        borderColor = when {
            locked -> WtmColors.BorderSubtle
            isSelected && isReady -> WtmColors.SignalGreen.copy(alpha = 0.65f)
            isSelectedUnavailable -> WtmColors.AlertCrimson.copy(alpha = 0.65f)
            else -> WtmColors.BorderGlass
        },
        shape = ObsidianShapes.CardMedium,
        modifier = if (locked) modifier.alpha(0.68f) else modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ObsidianShapes.ButtonCompact)
                    .clickable(enabled = !locked, onClick = onSelect),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = when {
                            locked -> Icons.Rounded.Lock
                            isSelected -> Icons.Rounded.CheckCircle
                            else -> Icons.Rounded.RadioButtonUnchecked
                        },
                        contentDescription = null,
                        tint = when {
                            locked -> WtmColors.TextMuted
                            isSelected && isReady -> WtmColors.SignalGreen
                            isSelected -> WtmColors.AlertCrimson
                            else -> WtmColors.TextMuted
                        },
                        modifier = Modifier.size(19.dp)
                    )
                    if (!locked) {
                        Icon(
                            imageVector = if (isReady) Icons.Rounded.Security else Icons.Rounded.AdminPanelSettings,
                            contentDescription = null,
                            tint = stateColor,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (locked) WtmColors.TextSecondary else WtmColors.TextPrimary
                    )
                }
                when {
                    locked -> {
                        StatusPill(
                            text = lockedBadge ?: "系统已锁定",
                            color = WtmColors.TextMuted
                        )
                    }
                    isSelected -> {
                        StatusPill(
                            text = if (isReady) "当前使用" else "已选 · 不可用",
                            color = if (isReady) WtmColors.SignalGreen else WtmColors.AlertCrimson
                        )
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .clip(ObsidianShapes.Pill)
                                .background(WtmColors.TechYellow.copy(alpha = 0.14f))
                                .border(0.75.dp, WtmColors.TechYellow.copy(alpha = 0.35f), ObsidianShapes.Pill)
                                .clickable(onClick = onSelect)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "使用此权限",
                                style = WtmTextStyles.CompactLabel,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.TechYellow
                            )
                        }
                    }
                }
            }

            if (locked) {
                Text(
                    text = lockedMessage ?: status?.message ?: "当前系统版本不支持此权限引擎",
                    style = MaterialTheme.typography.bodySmall,
                    color = WtmColors.TextSecondary
                )
            } else if (isSelectedUnavailable) {
                UnavailableReasonBanner(
                    reason = status?.message ?: "当前所选权限不可用，请先完成授权或启动服务"
                )
            } else {
                Text(
                    text = status?.message ?: "等待检测...",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isReady) WtmColors.SignalGreen else WtmColors.TextSecondary
                )
            }

            if (!locked && !hint.isNullOrBlank()) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = WtmColors.TechYellow
                )
            }

            if (!locked) {
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onAction,
                        contentPadding = PaddingValues(horizontal = WtmSpacing.md, vertical = WtmSpacing.xs),
                        shape = ObsidianShapes.Pill
                    ) {
                        Text(actionLabel, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun UnavailableReasonBanner(reason: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ObsidianShapes.ButtonCompact)
            .background(WtmColors.AlertCrimson.copy(alpha = 0.12f))
            .border(0.75.dp, WtmColors.AlertCrimson.copy(alpha = 0.38f), ObsidianShapes.ButtonCompact)
            .padding(horizontal = WtmSpacing.md, vertical = WtmSpacing.sm),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(WtmSpacing.sm)
    ) {
        Icon(
            imageVector = Icons.Rounded.Warning,
            contentDescription = null,
            tint = WtmColors.AlertCrimson,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = "权限不可用：$reason",
            style = MaterialTheme.typography.bodySmall,
            color = WtmColors.AlertCrimson
        )
    }
}
