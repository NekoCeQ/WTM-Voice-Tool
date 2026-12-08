package com.wtmt.voicechanger.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtmt.voicechanger.BuildConfig
import com.wtmt.voicechanger.adb.AdbPairingUiState
import com.wtmt.voicechanger.data.AppConfig
import com.wtmt.voicechanger.data.BackupManifest
import com.wtmt.voicechanger.data.ThemeAccent
import com.wtmt.voicechanger.storage.AccessMode
import com.wtmt.voicechanger.storage.ProviderState
import com.wtmt.voicechanger.storage.ProviderStatus
import com.wtmt.voicechanger.storage.StorageOverview
import com.wtmt.voicechanger.ui.UpdateUiState
import com.wtmt.voicechanger.ui.components.GlassCard
import com.wtmt.voicechanger.ui.components.ObsidianGradientButton
import com.wtmt.voicechanger.ui.components.SectionHeader
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.formatFileSize
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import com.wtmt.voicechanger.ui.theme.paletteForAccent
import com.wtmt.voicechanger.update.UpdateChecker

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    config: AppConfig,
    storageOverview: StorageOverview,
    backupManifest: BackupManifest,
    hasOverlayPermission: Boolean,
    adbPairingState: AdbPairingUiState,
    updateState: UpdateUiState,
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
    onSelectThemeAccent: (ThemeAccent) -> Unit,
    onToggleAutoCheckUpdates: (Boolean) -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenUpdateSheet: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onSaveGamePath: (String, String, String) -> Unit,
    onResetGamePath: () -> Unit,
    onToggleAutoBackup: (Boolean) -> Unit,
    onClearBackupVault: () -> Unit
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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Permission Engine (explicit inline selection on each card, no auto-fallback)
        item {
            SectionHeader(
                title = "权限引擎",
                subtitle = "直接在下方点选要使用的权限；若当前所选权限不可用将在框内提示原因",
                trailing = {
                    IconButton(onClick = onRefreshAll) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "重新检测", tint = WtmColors.TechYellow)
                    }
                }
            )
        }

        item {
            val selectedMode = storageOverview.selectedMode
            val shizukuStatus = storageOverview.statuses[AccessMode.SHIZUKU]
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ProviderStatusCard(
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
                ProviderStatusCard(
                    title = "Shizuku 免 Root",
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
                    title = "SAF 系统目录授权",
                    status = storageOverview.statuses[AccessMode.SAF],
                    isSelected = selectedMode == AccessMode.SAF,
                    onSelect = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectAccessMode(AccessMode.SAF)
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
                                fontSize = 11.5.sp,
                                color = if (hasOverlayPermission) WtmColors.SignalGreen else WtmColors.TechYellow
                            )
                        }
                        OutlinedButton(
                            onClick = onRequestOverlayPermission,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            shape = ObsidianShapes.Pill
                        ) {
                            Text(if (hasOverlayPermission) "管理" else "去开启", fontSize = 12.sp)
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
                subtitle = "自定义主题强调色、液态玻璃与悬浮底栏，即时生效"
            )
        }

        item {
            GlassCard(containerColor = WtmColors.SurfaceGlassElevated) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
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
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ThemeAccent.entries.forEach { preset ->
                                val presetPalette = paletteForAccent(preset)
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
                                                color = if (selected) Color.White else Color.White.copy(alpha = 0.2f),
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = preset.label,
                                                tint = Color(0xFF090A0E),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = preset.label,
                                        fontSize = 10.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) WtmColors.TextPrimary else WtmColors.TextSecondary
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = WtmColors.BorderSubtle)

                    SettingsSwitchRow(
                        title = "液态玻璃效果",
                        subtitle = "开启实时背景折射模糊、动态呼吸流光与斜向高光描边；关闭切换纯净低功耗深色",
                        checked = config.enableLiquidGlass,
                        onCheckedChange = onToggleLiquidGlass
                    )
                    HorizontalDivider(color = WtmColors.BorderSubtle)
                    SettingsSwitchRow(
                        title = "悬浮胶囊底栏",
                        subtitle = "底栏悬空浮于内容之上并带弹簧液态滑块；关闭恢复经典贴底导航栏",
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
                                fontSize = 11.5.sp,
                                color = WtmColors.TextSecondary
                            )
                        }
                        TextButton(
                            onClick = { showPathEditor = !showPathEditor },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (showPathEditor) "收起" else "修改路径",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.TechYellow
                            )
                            Icon(
                                imageVector = if (showPathEditor) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = WtmColors.TechYellow,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ObsidianShapes.ButtonCompact)
                            .background(WtmColors.BgDark)
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = config.resolvedSoundDir,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = WtmColors.ElectricCyan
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
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = subPathText,
                                onValueChange = { subPathText = it },
                                label = { Text("音频相对路径") },
                                singleLine = true,
                                shape = ObsidianShapes.InputField,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = customOverrideText,
                                onValueChange = { customOverrideText = it },
                                label = { Text("自定义完整路径覆盖（留空则按上方拼接）") },
                                placeholder = { Text(AppConfig.DEFAULT_SOUND_DIR) },
                                singleLine = true,
                                shape = ObsidianShapes.InputField,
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
                            Spacer(Modifier.width(6.dp))
                            Text("清空原版备份库", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // 4. About & In-App Update Check
        item {
            Spacer(Modifier.size(2.dp))
            SectionHeader(
                title = "关于与更新",
                subtitle = "查询 GitHub Releases 新版本与开源项目主页"
            )
        }

        item {
            GlassCard(
                containerColor = WtmColors.SurfaceElevated,
                borderColor = if (updateState.availableRelease != null) {
                    WtmColors.TechYellow.copy(alpha = 0.5f)
                } else {
                    WtmColors.BorderGlass
                }
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "WTMVoiceTool v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = WtmColors.TextPrimary
                            )
                            Text(
                                text = updateState.statusText,
                                fontSize = 12.sp,
                                color = when {
                                    updateState.availableRelease != null -> WtmColors.TechYellow
                                    updateState.isError -> WtmColors.AlertCrimson
                                    else -> WtmColors.TextSecondary
                                }
                            )
                        }
                        if (updateState.availableRelease != null) {
                            StatusPill(
                                text = "新版 v${updateState.availableRelease.versionName}",
                                color = WtmColors.TechYellow
                            )
                        }
                    }

                    HorizontalDivider(color = WtmColors.BorderSubtle)

                    SettingsSwitchRow(
                        title = "启动时自动检查更新",
                        subtitle = "静默检测 GitHub Releases 正式版，有新版时弹出提示",
                        checked = config.autoCheckUpdates,
                        onCheckedChange = onToggleAutoCheckUpdates
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (updateState.availableRelease != null) {
                            ObsidianGradientButton(
                                text = "查看新版 v${updateState.availableRelease.versionName}",
                                icon = Icons.Rounded.SystemUpdate,
                                onClick = onOpenUpdateSheet,
                                height = 44.dp,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Button(
                                onClick = onCheckUpdates,
                                enabled = !updateState.isChecking,
                                shape = ObsidianShapes.ButtonCompact,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (updateState.isChecking) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = WtmColors.BgDark
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("检查中...", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("检查更新", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onOpenGuide,
                            shape = ObsidianShapes.ButtonCompact,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("指引", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }

                        OutlinedButton(
                            onClick = { onOpenUrl(UpdateChecker.REPO_URL) },
                            shape = ObsidianShapes.ButtonCompact,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("GitHub", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    if (confirmClearBackup) {
        AlertDialog(
            onDismissRequest = { confirmClearBackup = false },
            shape = ObsidianShapes.CardLarge,
            containerColor = WtmColors.SurfaceElevated,
            title = { Text("确认清空原版备份库？", fontWeight = FontWeight.Bold) },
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
                ) { Text("确认清空", fontWeight = FontWeight.Bold) }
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
    onOpenDeveloperOptions: () -> Unit
) {
    val isReady = status?.isReady == true
    val isSelectedUnavailable = isSelected && !isReady

    GlassCard(
        borderColor = when {
            isSelected && isReady -> WtmColors.SignalGreen.copy(alpha = 0.65f)
            isSelectedUnavailable -> WtmColors.AlertCrimson.copy(alpha = 0.65f)
            pairingState.isSearching -> WtmColors.ElectricCyan.copy(alpha = 0.6f)
            else -> WtmColors.BorderSubtle
        },
        shape = ObsidianShapes.CardMedium
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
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
                        tint = if (isReady) WtmColors.SignalGreen else WtmColors.TechYellow,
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
                            fontSize = 11.sp,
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
                    text = status?.message ?: "免装 Shizuku：配对激活一次后，关闭无线调试和 Wi-Fi 也可持续使用",
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = if (isReady) WtmColors.SignalGreen else WtmColors.TextSecondary
                )
            }

            if (pairingState.isSearching) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ObsidianShapes.ButtonCompact)
                        .background(WtmColors.BgDark)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = pairingState.statusMessage.ifBlank { "正在监听无线调试配对服务..." },
                        fontSize = 11.5.sp,
                        color = WtmColors.ElectricCyan,
                        lineHeight = 16.sp
                    )
                }
            } else if (!isReady) {
                Text(
                    text = "激活后将在后台运行独立守护进程，随后可立即关闭「无线调试」与 Wi-Fi；仅手机重启后需再点一次「一键激活」。",
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = WtmColors.TextMuted
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when {
                    isReady -> {
                        OutlinedButton(
                            onClick = onStopDaemon,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = WtmColors.AlertCrimson),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            shape = ObsidianShapes.Pill
                        ) {
                            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("停止守护", fontSize = 12.sp)
                        }
                        Spacer(Modifier.weight(1f))
                        OutlinedButton(
                            onClick = onOpenManualSheet,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            shape = ObsidianShapes.Pill
                        ) {
                            Text("重新配对", fontSize = 12.sp)
                        }
                    }

                    pairingState.isSearching -> {
                        OutlinedButton(
                            onClick = onOpenDeveloperOptions,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            shape = ObsidianShapes.Pill,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.DeveloperMode, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("打开开发者选项", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onStopNotificationPairing,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            shape = ObsidianShapes.Pill
                        ) {
                            Text("停止监听", fontSize = 12.sp)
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
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = ObsidianShapes.Pill
                        ) {
                            Text("重配对", fontSize = 11.5.sp)
                        }
                        OutlinedButton(
                            onClick = onOpenManualSheet,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = ObsidianShapes.Pill
                        ) {
                            Text("手动", fontSize = 11.5.sp)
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
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            shape = ObsidianShapes.Pill
                        ) {
                            Text("手动配对/激活", fontSize = 11.5.sp)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "手动无线 ADB 配对 / 激活",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = WtmColors.TextPrimary
                )
                TextButton(onClick = onOpenDeveloperOptions) {
                    Text("开开发者选项", fontSize = 12.sp, color = WtmColors.TechYellow)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = modeIndex == 0,
                    onClick = { modeIndex = 0 },
                    shape = ObsidianShapes.Pill,
                    label = { Text("手动配对（首次）", fontSize = 12.sp) }
                )
                FilterChip(
                    selected = modeIndex == 1,
                    onClick = { modeIndex = 1 },
                    shape = ObsidianShapes.Pill,
                    label = { Text("指定端口激活", fontSize = 12.sp) }
                )
            }

            if (modeIndex == 0) {
                Text(
                    text = "适合分屏场景：在系统「无线调试 -> 使用配对码配对设备」查看端口号与 6 位配对码填入下方，配对成功后将自动激活离线保活。",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = WtmColors.TextSecondary
                )
                OutlinedTextField(
                    value = pairingPortText,
                    onValueChange = { pairingPortText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("配对端口号（IP 冒号后面的 5 位数字）") },
                    singleLine = true,
                    shape = ObsidianShapes.InputField,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pairingCodeText,
                    onValueChange = { pairingCodeText = it.filter { ch -> ch.isDigit() }.take(6) },
                    label = { Text("6 位配对码") },
                    singleLine = true,
                    shape = ObsidianShapes.InputField,
                    modifier = Modifier.fillMaxWidth()
                )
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
                Text(
                    text = "若手机自动发现端口失败，可填写系统「无线调试」主界面显示的「IP 地址和端口」冒号后面的端口号（留空则自动搜索）。",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = WtmColors.TextSecondary
                )
                OutlinedTextField(
                    value = hostText,
                    onValueChange = { hostText = it },
                    label = { Text("主机地址（本机默认 127.0.0.1）") },
                    singleLine = true,
                    shape = ObsidianShapes.InputField,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = connectPortText,
                    onValueChange = { connectPortText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("无线调试连接端口（留空自动发现）") },
                    singleLine = true,
                    shape = ObsidianShapes.InputField,
                    modifier = Modifier.fillMaxWidth()
                )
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
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = WtmColors.TextPrimary
            )
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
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
    onSelect: () -> Unit,
    actionLabel: String,
    onAction: () -> Unit
) {
    val isReady = status?.isReady == true
    val isSelectedUnavailable = isSelected && !isReady
    val stateColor = when (status?.state) {
        ProviderState.READY -> WtmColors.SignalGreen
        ProviderState.PERMISSION_REQUIRED, ProviderState.NOT_RUNNING -> WtmColors.TechYellow
        else -> WtmColors.TextMuted
    }

    GlassCard(
        borderColor = when {
            isSelected && isReady -> WtmColors.SignalGreen.copy(alpha = 0.65f)
            isSelectedUnavailable -> WtmColors.AlertCrimson.copy(alpha = 0.65f)
            else -> WtmColors.BorderSubtle
        },
        shape = ObsidianShapes.CardMedium
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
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
                        imageVector = if (isReady) Icons.Rounded.Security else Icons.Rounded.AdminPanelSettings,
                        contentDescription = null,
                        tint = stateColor,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = title,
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
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WtmColors.TechYellow
                        )
                    }
                }
            }

            if (isSelectedUnavailable) {
                UnavailableReasonBanner(
                    reason = status?.message ?: "当前所选权限不可用，请先完成授权或启动服务"
                )
            } else {
                Text(
                    text = status?.message ?: "等待检测...",
                    fontSize = 12.sp,
                    color = if (isReady) WtmColors.SignalGreen else WtmColors.TextSecondary
                )
            }

            if (!hint.isNullOrBlank()) {
                Text(
                    text = hint,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = WtmColors.TechYellow
                )
            }

            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onAction,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    shape = ObsidianShapes.Pill
                ) {
                    Text(actionLabel, fontSize = 12.sp, fontWeight = FontWeight.Medium)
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
            .padding(horizontal = 10.dp, vertical = 8.dp),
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
            text = "权限不可用：$reason",
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
            color = WtmColors.AlertCrimson
        )
    }
}
