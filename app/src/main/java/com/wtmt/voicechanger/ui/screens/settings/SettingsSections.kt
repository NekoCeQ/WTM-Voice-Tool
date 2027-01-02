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
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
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
import com.wtmt.voicechanger.adb.AdbErrorCategory
import com.wtmt.voicechanger.adb.AdbMappedError
import com.wtmt.voicechanger.adb.AdbPairingUiState
import com.wtmt.voicechanger.adb.AdbRecoveryAction
import com.wtmt.voicechanger.ui.ManualAdbSheetUiState
import com.wtmt.voicechanger.storage.ShizukuSnapshot
import com.wtmt.voicechanger.data.AppConfig
import com.wtmt.voicechanger.data.BackupManifest
import com.wtmt.voicechanger.data.ThemeAccent
import com.wtmt.voicechanger.data.ThemeMode
import com.wtmt.voicechanger.storage.AccessMode
import com.wtmt.voicechanger.storage.ProviderState
import com.wtmt.voicechanger.storage.ProviderStatus
import com.wtmt.voicechanger.storage.StorageOverview
import com.wtmt.voicechanger.ui.UpdateUiState
import com.wtmt.voicechanger.util.OemPermissionChecklist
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

@Composable
internal fun DiagnosticLogPreviewSheet(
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
                    .background(sheetInnerCardColor())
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
internal fun WirelessAdbProviderCard(
    status: ProviderStatus?,
    isSelected: Boolean,
    isPairedOnce: Boolean,
    pairingState: AdbPairingUiState,
    lastError: AdbMappedError? = null,
    isSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
    onHandleRecoveryAction: (AdbRecoveryAction) -> Unit = {},
    onSelect: () -> Unit,
    onStartNotificationPairing: () -> Unit,
    onStopNotificationPairing: () -> Unit,
    onActivateAuto: () -> Unit,
    onOpenManualSheet: () -> Unit,
    onStopDaemon: () -> Unit,
    onOpenDeveloperOptions: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isSupported) {
        GlassCard(
            containerColor = WtmColors.SurfaceElevated,
            borderColor = WtmColors.BorderGlass,
            shape = ObsidianShapes.CardMedium,
            modifier = modifier.alpha(0.68f)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = WtmColors.TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "内置无线 ADB（离线保活）",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = WtmColors.TextMuted
                        )
                    }
                    StatusPill(text = "仅 Android 11+", color = WtmColors.TextMuted)
                }
                Text(
                    text = "需要 Android 11 及以上，请改用 Shizuku 或 Root",
                    style = MaterialTheme.typography.bodySmall,
                    color = WtmColors.TextMuted
                )
            }
        }
        return
    }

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

            if (!isReady && lastError != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ObsidianShapes.ButtonCompact)
                        .background(WtmColors.AlertCrimson.copy(alpha = if (WtmColors.IsLight) 0.08f else 0.14f))
                        .border(0.75.dp, WtmColors.AlertCrimson.copy(alpha = 0.45f), ObsidianShapes.ButtonCompact)
                        .padding(horizontal = WtmSpacing.md, vertical = WtmSpacing.sm)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = lastError.userMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = WtmColors.AlertCrimson
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onHandleRecoveryAction(lastError.primaryAction) },
                                modifier = Modifier.height(32.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = ObsidianShapes.Pill
                            ) {
                                Text(lastError.primaryAction.label, style = WtmTextStyles.CompactLabel)
                            }
                            lastError.secondaryAction?.let { secondary ->
                                TextButton(
                                    onClick = { onHandleRecoveryAction(secondary) },
                                    modifier = Modifier.height(32.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text(secondary.label, style = WtmTextStyles.CompactLabel, color = WtmColors.TextSecondary)
                                }
                            }
                        }
                    }
                }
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
                            height = 40.dp,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = onStartNotificationPairing,
                            modifier = Modifier.height(40.dp),
                            contentPadding = PaddingValues(horizontal = WtmSpacing.sm, vertical = WtmSpacing.xs),
                            shape = ObsidianShapes.Pill
                        ) {
                            Text("重配对", style = WtmTextStyles.CompactLabel)
                        }
                        OutlinedButton(
                            onClick = onOpenManualSheet,
                            modifier = Modifier.height(40.dp),
                            contentPadding = PaddingValues(horizontal = WtmSpacing.sm, vertical = WtmSpacing.xs),
                            shape = ObsidianShapes.Pill
                        ) {
                            Text("手动", style = WtmTextStyles.CompactLabel)
                        }
                    }

                    else -> {
                        val needsRePair = lastError?.category == AdbErrorCategory.PAIRING_REQUIRED
                        ObsidianGradientButton(
                            text = if (needsRePair) "重新配对" else "通知栏配对",
                            onClick = onStartNotificationPairing,
                            height = 40.dp,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = onOpenManualSheet,
                            modifier = Modifier.height(40.dp),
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
internal fun ManualWirelessAdbSheet(
    sheetState: ManualAdbSheetUiState,
    onSelectMode: (Int) -> Unit,
    onDismiss: () -> Unit,
    onOpenDeveloperOptions: () -> Unit,
    onPairManual: (String, Int, String) -> Unit,
    onActivateManual: (String?, Int?) -> Unit
) {
    val modeIndex = sheetState.modeIndex
    var hostText by remember { mutableStateOf("127.0.0.1") }
    var pairingPortText by remember { mutableStateOf("") }
    var pairingCodeText by remember { mutableStateOf("") }
    var connectPortText by remember { mutableStateOf("") }
    val pairingPortFocusRequester = remember { FocusRequester() }
    val connectPortFocusRequester = remember { FocusRequester() }
    var focusPortTick by remember { mutableStateOf(0) }

    LaunchedEffect(modeIndex, focusPortTick) {
        if (focusPortTick > 0) {
            runCatching {
                if (modeIndex == 0) {
                    pairingPortFocusRequester.requestFocus()
                } else {
                    connectPortFocusRequester.requestFocus()
                }
            }
        }
    }

    val handleRecoveryAction: (AdbRecoveryAction) -> Unit = { action ->
        when (action) {
            AdbRecoveryAction.OPEN_WIRELESS_DEBUG -> onOpenDeveloperOptions()
            AdbRecoveryAction.RE_PAIR -> {
                if (modeIndex != 0) onSelectMode(0)
                focusPortTick++
            }
            AdbRecoveryAction.ENTER_PORT -> {
                val targetTab = if (sheetState.errorCategory == AdbErrorCategory.PAIRING_CODE_INVALID) 0 else 1
                if (modeIndex != targetTab) onSelectMode(targetTab)
                focusPortTick++
            }
        }
    }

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
                        Text("打开无线调试", style = MaterialTheme.typography.labelMedium, color = WtmColors.TechYellow)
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
                if (sheetState.errorMessage != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ObsidianShapes.ButtonCompact)
                            .background(WtmColors.AlertCrimson.copy(alpha = if (WtmColors.IsLight) 0.08f else 0.14f))
                            .border(0.75.dp, WtmColors.AlertCrimson.copy(alpha = 0.50f), ObsidianShapes.ButtonCompact)
                            .padding(horizontal = WtmSpacing.md, vertical = WtmSpacing.sm)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = sheetState.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = WtmColors.AlertCrimson
                            )
                            if (sheetState.primaryAction != null || sheetState.secondaryAction != null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    sheetState.primaryAction?.let { primary ->
                                        OutlinedButton(
                                            onClick = { handleRecoveryAction(primary) },
                                            shape = ObsidianShapes.ButtonCompact,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            modifier = Modifier.height(30.dp)
                                        ) {
                                            Text(primary.label, style = WtmTextStyles.CompactLabel, color = WtmColors.TechYellow)
                                        }
                                    }
                                    sheetState.secondaryAction?.let { secondary ->
                                        TextButton(
                                            onClick = { handleRecoveryAction(secondary) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            modifier = Modifier.height(30.dp)
                                        ) {
                                            Text(secondary.label, style = WtmTextStyles.CompactLabel, color = WtmColors.TextSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .consumeHorizontalOverscroll()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(WtmSpacing.sm)
                ) {
                    FilterChip(
                        selected = modeIndex == 0,
                        onClick = { onSelectMode(0) },
                        shape = ObsidianShapes.Pill,
                        colors = wtmFilterChipColors(inSheetOrCard = true),
                        border = wtmFilterChipBorder(selected = modeIndex == 0),
                        label = { Text("手动配对（首次）", style = MaterialTheme.typography.labelMedium) }
                    )
                    FilterChip(
                        selected = modeIndex == 1,
                        onClick = { onSelectMode(1) },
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
                        label = { Text("配对端口号") },
                        placeholder = { Text("IP 冒号后的 5 位数字") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = ObsidianShapes.InputField,
                        colors = wtmOutlinedTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(pairingPortFocusRequester)
                    )
                    OutlinedTextField(
                        value = pairingCodeText,
                        onValueChange = { pairingCodeText = it.filter { ch -> ch.isDigit() }.take(6) },
                        label = { Text("6 位配对码") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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
                        label = { Text("主机地址") },
                        placeholder = { Text("本机默认 127.0.0.1") },
                        singleLine = true,
                        shape = ObsidianShapes.InputField,
                        colors = wtmOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = connectPortText,
                        onValueChange = { connectPortText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("连接端口") },
                        placeholder = { Text("留空自动发现") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = ObsidianShapes.InputField,
                        colors = wtmOutlinedTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(connectPortFocusRequester)
                    )
                }
            }

            if (modeIndex == 0) {
                val portInt = pairingPortText.toIntOrNull()
                ObsidianGradientButton(
                    text = if (sheetState.isSubmitting) "正在配对并激活..." else "立即配对并激活保活",
                    enabled = !sheetState.isSubmitting && portInt != null && portInt in 1..65535 && pairingCodeText.length == 6,
                    onClick = {
                        if (portInt != null) {
                            onPairManual(hostText, portInt, pairingCodeText)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                val connectPortInt = connectPortText.toIntOrNull()
                val portValid = connectPortText.isBlank() || (connectPortInt != null && connectPortInt in 1..65535)
                ObsidianGradientButton(
                    text = if (sheetState.isSubmitting) "正在激活守护进程..." else "激活离线保活守护进程",
                    enabled = !sheetState.isSubmitting && portValid,
                    onClick = {
                        if (portValid) {
                            onActivateManual(hostText.ifBlank { null }, connectPortInt)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
internal fun SettingsSwitchRow(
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
internal fun ShizukuStatusCard(
    snapshot: ShizukuSnapshot,
    status: ProviderStatus?,
    isSelected: Boolean,
    permissionDenied: Boolean,
    onSelect: () -> Unit,
    onInstallShizuku: () -> Unit,
    onLaunchShizuku: () -> Unit,
    onRequestShizuku: () -> Unit,
    onRefreshAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val actionLabel: String
    val actionHandler: () -> Unit
    val hintText: String?

    when {
        !snapshot.isInstalled && !snapshot.isBinderAlive -> {
            actionLabel = "安装 Shizuku"
            actionHandler = onInstallShizuku
            hintText = "Shizuku 是开源系统权限助手，用于免 Root 安全访问游戏语音目录。"
        }
        snapshot.isInstalled && !snapshot.isBinderAlive -> {
            actionLabel = "打开 Shizuku 启动服务"
            actionHandler = onLaunchShizuku
            hintText = "在 Shizuku 里通过无线调试启动，启动后返回本应用会自动刷新。"
        }
        snapshot.isBinderAlive && snapshot.isPreV11 -> {
            actionLabel = "更新 Shizuku"
            actionHandler = onInstallShizuku
            hintText = "当前 Shizuku 版本过低，请更新至最新版。"
        }
        snapshot.isBinderAlive && !snapshot.isPermissionGranted -> {
            actionLabel = "授权"
            actionHandler = onRequestShizuku
            hintText = if (permissionDenied) {
                "上次授权已被拒绝，请点击下方「授权」再次申请并在弹窗中允许。"
            } else {
                "Shizuku 服务已运行，点击下方按钮完成授权。"
            }
        }
        status?.isReady == true -> {
            actionLabel = "重新检测"
            actionHandler = onRefreshAll
            hintText = null
        }
        else -> {
            actionLabel = "重新连接"
            actionHandler = if (isSelected) onRefreshAll else onSelect
            hintText = "已获得授权但服务未连接，点击重试连接。"
        }
    }

    ProviderStatusCard(
        modifier = modifier,
        title = "Shizuku（推荐）",
        status = status,
        isSelected = isSelected,
        hint = hintText,
        onSelect = onSelect,
        actionLabel = actionLabel,
        onAction = actionHandler
    )
}

@Composable
internal fun ProviderStatusCard(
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
internal fun UnavailableReasonBanner(reason: String) {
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

@Composable
internal fun OemPermissionChecklistCard(
    checklist: OemPermissionChecklist,
    defaultExpanded: Boolean,
    modifier: Modifier = Modifier
) {
    var expanded by remember(checklist.family) { mutableStateOf(defaultExpanded) }
    LaunchedEffect(defaultExpanded) {
        if (!defaultExpanded) {
            expanded = false
        }
    }
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "oemChecklistArrowRotation"
    )
    GlassCard(
        modifier = modifier,
        containerColor = WtmColors.SurfaceDark,
        shape = ObsidianShapes.CardMedium
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ObsidianShapes.CardMedium)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = checklist.checklistTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = WtmColors.TextPrimary
                    )
                    Text(
                        text = "共 ${checklist.items.size} 条",
                        style = MaterialTheme.typography.bodySmall,
                        color = WtmColors.TextSecondary
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = WtmColors.TextSecondary,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = arrowRotation }
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    checklist.items.forEachIndexed { index, item ->
                        Text(
                            text = "${index + 1}. $item",
                            style = MaterialTheme.typography.bodySmall,
                            color = WtmColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
}
