package com.wtmt.voicechanger.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtmt.voicechanger.data.AppConfig
import com.wtmt.voicechanger.data.BackupManifest
import com.wtmt.voicechanger.data.GameFileStatus
import com.wtmt.voicechanger.data.GameSoundItem
import com.wtmt.voicechanger.storage.AccessMode
import com.wtmt.voicechanger.storage.GameFileEntry
import com.wtmt.voicechanger.storage.ProviderState
import com.wtmt.voicechanger.storage.ProviderStatus
import com.wtmt.voicechanger.storage.StorageOverview
import com.wtmt.voicechanger.ui.components.SectionHeader
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.TacticalCard
import com.wtmt.voicechanger.ui.components.formatFileSize
import com.wtmt.voicechanger.ui.theme.WtmColors

@Composable
fun SettingsAndFilesScreen(
    config: AppConfig,
    storageOverview: StorageOverview,
    backupManifest: BackupManifest,
    hasOverlayPermission: Boolean,
    gameFiles: List<GameSoundItem>,
    isScanning: Boolean,
    onRefreshAll: () -> Unit,
    onSelectAccessMode: (AccessMode) -> Unit,
    onRequestRoot: () -> Unit,
    onRequestShizuku: () -> Unit,
    onRequestSaf: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onToggleFloatingOverlay: (Boolean) -> Unit,
    onToggleAutoRestoreBeforeLaunch: (Boolean) -> Unit,
    onToggleAutoRestoreOnExit: (Boolean) -> Unit,
    onSaveGamePath: (String, String, String) -> Unit,
    onResetGamePath: () -> Unit,
    onToggleAutoBackup: (Boolean) -> Unit,
    onClearBackupVault: () -> Unit,
    onOpenGameFileInStudio: (GameFileEntry) -> Unit,
    onExportGameFile: (GameFileEntry) -> Unit
) {
    var pkgText by remember(config.packageName) { mutableStateOf(config.packageName) }
    var subPathText by remember(config.soundSubPath) { mutableStateOf(config.soundSubPath) }
    var customOverrideText by remember(config.customSoundRootOverride) {
        mutableStateOf(config.customSoundRootOverride.orEmpty())
    }
    var fileSearch by remember { mutableStateOf("") }
    var confirmClearBackup by remember { mutableStateOf(false) }

    val filteredGameFiles = remember(gameFiles, fileSearch) {
        val q = fileSearch.trim().lowercase()
        if (q.isEmpty()) gameFiles
        else gameFiles.filter { it.entry.relativePath.lowercase().contains(q) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Permission Engine Section
        item {
            SectionHeader(
                title = "权限引擎设置",
                subtitle = "同时支持 Root、Shizuku 免 Root 与 SAF 目录授权",
                trailing = {
                    IconButton(onClick = onRefreshAll) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "重新检测", tint = WtmColors.AmberGold)
                    }
                }
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AccessMode.entries.forEach { mode ->
                    FilterChip(
                        selected = config.preferredAccessMode == mode,
                        onClick = { onSelectAccessMode(mode) },
                        label = { Text(mode.shortLabel, fontSize = 12.sp) }
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ProviderStatusCard(
                    title = "Root 权限 (libsu · 推荐已 Root 设备)",
                    status = storageOverview.statuses[AccessMode.ROOT],
                    isActive = storageOverview.activeProviderMode == AccessMode.ROOT,
                    actionLabel = "申请 / 检测 Root",
                    onAction = onRequestRoot
                )
                ProviderStatusCard(
                    title = "Shizuku 免 Root (Android 11–15+ 推荐)",
                    status = storageOverview.statuses[AccessMode.SHIZUKU],
                    isActive = storageOverview.activeProviderMode == AccessMode.SHIZUKU,
                    actionLabel = "申请 Shizuku 授权",
                    onAction = onRequestShizuku
                )
                ProviderStatusCard(
                    title = "SAF 系统目录授权 (兜底方案)",
                    status = storageOverview.statuses[AccessMode.SAF],
                    isActive = storageOverview.activeProviderMode == AccessMode.SAF,
                    actionLabel = "选择 sound 目录",
                    onAction = onRequestSaf
                )
            }
        }

        // 1.5 Anti-Integrity & Lobby Hot-Swap Config
        item {
            Spacer(Modifier.size(4.dp))
            SectionHeader(
                title = "防校验与大厅热注入设置",
                subtitle = "解决开屏校验覆盖自定义语音包的问题"
            )
        }

        item {
            TacticalCard(containerColor = WtmColors.SurfaceElevated) {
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
                                text = "悬浮窗权限",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.TextPrimary
                            )
                            Text(
                                text = if (hasOverlayPermission) "已授予（游戏内显示迷你悬浮球）" else "未授予（仅使用通知栏快捷按钮）",
                                fontSize = 11.sp,
                                color = if (hasOverlayPermission) WtmColors.RadarGreen else WtmColors.AmberGold
                            )
                        }
                        OutlinedButton(
                            onClick = onRequestOverlayPermission,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(if (hasOverlayPermission) "去管理" else "去开启", fontSize = 12.sp)
                        }
                    }

                    HorizontalDivider(color = WtmColors.BorderSubtle)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "启用游戏内悬浮热注入球",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.TextPrimary
                            )
                            Text(
                                text = "进入游戏主界面后无需切出应用，直接点悬浮球注入",
                                fontSize = 11.sp,
                                color = WtmColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = config.enableFloatingOverlay,
                            onCheckedChange = onToggleFloatingOverlay
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "启动游戏前自动确保原版语音",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.TextPrimary
                            )
                            Text(
                                text = "若目录里是改包状态，拉起游戏前自动先还原原版过校验",
                                fontSize = 11.sp,
                                color = WtmColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = config.autoRestoreBeforeLaunch,
                            onCheckedChange = onToggleAutoRestoreBeforeLaunch
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "退出游戏后自动还原原版语音",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.TextPrimary
                            )
                            Text(
                                text = "Root / Shizuku 监测到游戏关闭后自动还原，下次开游免重下",
                                fontSize = 11.sp,
                                color = WtmColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = config.autoRestoreOnGameExit,
                            onCheckedChange = onToggleAutoRestoreOnExit
                        )
                    }
                }
            }
        }

        // 2. Game Path & Backup Config
        item {
            Spacer(Modifier.size(4.dp))
            SectionHeader(
                title = "游戏路径与安全备份",
                subtitle = "默认指向国际服 /storage/emulated/0/Android/data/com.gaijingames.wtm/files/sound"
            )
        }

        item {
            TacticalCard(containerColor = WtmColors.SurfaceElevated) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = pkgText,
                        onValueChange = { pkgText = it },
                        label = { Text("游戏包名") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = subPathText,
                        onValueChange = { subPathText = it },
                        label = { Text("音频相对路径") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = customOverrideText,
                        onValueChange = { customOverrideText = it },
                        label = { Text("自定义完整路径覆盖（留空则按上方拼接）") },
                        placeholder = { Text(AppConfig.DEFAULT_SOUND_DIR) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "当前生效路径：${config.resolvedSoundDir}",
                        fontSize = 11.sp,
                        color = WtmColors.InfoBlue
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSaveGamePath(pkgText, subPathText, customOverrideText) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("保存路径")
                        }
                        OutlinedButton(
                            onClick = onResetGamePath,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("默认")
                        }
                    }

                    HorizontalDivider(color = WtmColors.BorderSubtle)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "替换前自动备份原版文件",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.TextPrimary
                            )
                            Text(
                                text = "已备份 ${backupManifest.entries.size} 个文件 (${formatFileSize(backupManifest.totalBackupSize)})",
                                fontSize = 11.sp,
                                color = WtmColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = config.autoBackupBeforeApply,
                            onCheckedChange = onToggleAutoBackup
                        )
                    }

                    if (backupManifest.entries.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { confirmClearBackup = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = WtmColors.AlertRed),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("清空原版备份库", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // 3. Game Directory Browser
        item {
            Spacer(Modifier.size(4.dp))
            SectionHeader(
                title = "游戏音频目录浏览器 (${gameFiles.size})",
                subtitle = if (isScanning) "正在扫描目录..." else "点击任意 .bank 可直接送入自制工坊或导出备份",
                trailing = {
                    OutlinedButton(
                        onClick = onRefreshAll,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("扫描", fontSize = 12.sp)
                    }
                }
            )
        }

        if (gameFiles.isNotEmpty()) {
            item {
                OutlinedTextField(
                    value = fileSearch,
                    onValueChange = { fileSearch = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("过滤目录内文件名...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            }

            items(filteredGameFiles, key = { it.entry.relativePath }) { item ->
                GameFileItemRow(
                    item = item,
                    onOpenInStudio = { onOpenGameFileInStudio(item.entry) },
                    onExport = { onExportGameFile(item.entry) }
                )
            }
        } else {
            item {
                TacticalCard {
                    Text(
                        text = if (storageOverview.isReady) {
                            "未在 ${config.resolvedSoundDir} 下发现文件，请确认已安装战争雷霆手游并进入过游戏下载资源。"
                        } else {
                            "请先在上方授予 Root、Shizuku 或 SAF 权限后再扫描游戏目录。"
                        },
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = WtmColors.TextSecondary
                    )
                }
            }
        }
    }

    if (confirmClearBackup) {
        AlertDialog(
            onDismissRequest = { confirmClearBackup = false },
            title = { Text("确认清空原版备份库？") },
            text = { Text("清空后将无法使用「一键还原原版」恢复之前的游戏语音文件，请确保当前游戏为原版或已自行备份。") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClearBackup = false
                        onClearBackupVault()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WtmColors.AlertRed)
                ) { Text("确认清空") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearBackup = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun ProviderStatusCard(
    title: String,
    status: ProviderStatus?,
    isActive: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    val stateColor = when (status?.state) {
        ProviderState.READY -> WtmColors.RadarGreen
        ProviderState.PERMISSION_REQUIRED, ProviderState.NOT_RUNNING -> WtmColors.AmberGold
        else -> WtmColors.TextMuted
    }

    TacticalCard(
        borderColor = if (isActive) WtmColors.RadarGreen else WtmColors.BorderSubtle
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (status?.isReady == true) Icons.Rounded.Security else Icons.Rounded.AdminPanelSettings,
                        contentDescription = null,
                        tint = stateColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = WtmColors.TextPrimary
                    )
                }
                if (isActive) {
                    StatusPill(text = "使用中", color = WtmColors.RadarGreen)
                }
            }

            Text(
                text = status?.message ?: "等待检测...",
                fontSize = 12.sp,
                color = WtmColors.TextSecondary
            )

            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onAction,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(actionLabel, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun GameFileItemRow(
    item: GameSoundItem,
    onOpenInStudio: () -> Unit,
    onExport: () -> Unit
) {
    val statusColor = when (item.status) {
        GameFileStatus.MODDED -> WtmColors.AmberGold
        GameFileStatus.ADDED -> WtmColors.PurpleTag
        GameFileStatus.ORIGINAL -> WtmColors.RadarGreen
        GameFileStatus.GAME_UPDATED -> WtmColors.AlertRed
        GameFileStatus.UNKNOWN -> WtmColors.TextMuted
    }
    val isBank = item.entry.name.lowercase().endsWith(".bank")

    TacticalCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.entry.relativePath,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = WtmColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(text = item.status.label, color = statusColor)
                    StatusPill(text = formatFileSize(item.entry.size), color = WtmColors.TextSecondary)
                    if (item.hasBackup) {
                        StatusPill(text = "已备份", color = WtmColors.InfoBlue)
                    }
                }
            }

            Row {
                if (isBank) {
                    IconButton(onClick = onOpenInStudio, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Rounded.GraphicEq,
                            contentDescription = "在自制工坊打开",
                            tint = WtmColors.AmberGold,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(onClick = onExport, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.Share,
                        contentDescription = "导出提取",
                        tint = WtmColors.InfoBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
