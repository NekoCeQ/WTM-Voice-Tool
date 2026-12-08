package com.wtmt.voicechanger.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.font.FontFamily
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
import com.wtmt.voicechanger.ui.theme.TechShapes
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
        // 01. Permission Engine Section
        item {
            SectionHeader(
                codeTag = "01",
                title = "权限引擎控制中心",
                subtitle = "ACCESS ENGINE · 支持 Root / Shizuku / SAF",
                trailing = {
                    IconButton(onClick = onRefreshAll) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "重新检测", tint = WtmColors.TechYellow)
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
                        shape = TechShapes.TagChamfer,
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

        // 02. Anti-Integrity & Lobby Hot-Swap Config
        item {
            Spacer(Modifier.size(4.dp))
            SectionHeader(
                codeTag = "02",
                title = "防校验与大厅热注入",
                subtitle = "LOBBY HOT-SWAP · 绕开开屏完整性校验"
            )
        }

        item {
            TacticalCard(
                containerColor = WtmColors.SurfaceElevated,
                accentStripeColor = WtmColors.TechYellow,
                watermarkText = "SWAP"
            ) {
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
                                fontWeight = FontWeight.Bold,
                                color = WtmColors.TextPrimary
                            )
                            Text(
                                text = if (hasOverlayPermission) "OVERLAY // 已授予（游戏内显示机能悬浮球）" else "OVERLAY // 未授予（仅使用通知栏快捷按钮）",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.5.sp,
                                color = if (hasOverlayPermission) WtmColors.SignalGreen else WtmColors.TechYellow
                            )
                        }
                        OutlinedButton(
                            onClick = onRequestOverlayPermission,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            shape = TechShapes.ButtonChamfer
                        ) {
                            Text(if (hasOverlayPermission) "去管理" else "去开启", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                                text = "拉起游戏前自动还原原版，防止开屏校验触发重新下载",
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
                                text = "Root / Shizuku 监测到游戏关闭后自动还原，下次免重下",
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

        // 03. Game Path & Backup Config
        item {
            Spacer(Modifier.size(4.dp))
            SectionHeader(
                codeTag = "03",
                title = "游戏路径与安全备份",
                subtitle = "TARGET PATH & VAULT"
            )
        }

        item {
            TacticalCard(
                containerColor = WtmColors.SurfaceElevated,
                accentStripeColor = WtmColors.ElectricCyan,
                watermarkText = "PATH"
            ) {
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

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(WtmColors.BgDark)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "ACTIVE // ${config.resolvedSoundDir}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            color = WtmColors.ElectricCyan
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSaveGamePath(pkgText, subPathText, customOverrideText) },
                            modifier = Modifier.weight(1f),
                            shape = TechShapes.ButtonChamfer
                        ) {
                            Text("保存路径", fontWeight = FontWeight.Black)
                        }
                        OutlinedButton(
                            onClick = onResetGamePath,
                            shape = TechShapes.ButtonChamfer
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
                                text = "VAULT // ${backupManifest.entries.size} FILES (${formatFileSize(backupManifest.totalBackupSize)})",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.5.sp,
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
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = WtmColors.AlertCrimson),
                            shape = TechShapes.ButtonChamfer
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("清空原版备份库", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 04. Game Directory Browser
        item {
            Spacer(Modifier.size(4.dp))
            SectionHeader(
                codeTag = "04",
                title = "游戏音频目录 (${gameFiles.size})",
                subtitle = if (isScanning) "SCANNING..." else "点击 .bank 可直接送入自制工坊或导出",
                trailing = {
                    OutlinedButton(
                        onClick = onRefreshAll,
                        shape = TechShapes.ButtonChamfer,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("扫描", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                    shape = TechShapes.CardSmall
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
            shape = TechShapes.CardChamfer,
            title = { Text("确认清空原版备份库？", fontWeight = FontWeight.ExtraBold) },
            text = { Text("清空后将无法使用「一键还原原版」恢复之前的游戏语音文件，请确保当前游戏为原版或已自行备份。") },
            confirmButton = {
                Button(
                    shape = TechShapes.ButtonChamfer,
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
        ProviderState.READY -> WtmColors.SignalGreen
        ProviderState.PERMISSION_REQUIRED, ProviderState.NOT_RUNNING -> WtmColors.TechYellow
        else -> WtmColors.TextMuted
    }

    TacticalCard(
        borderColor = if (isActive) WtmColors.SignalGreen else WtmColors.BorderSubtle,
        accentStripeColor = stateColor,
        shape = TechShapes.CardSmall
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
                    StatusPill(text = "ACTIVE", color = WtmColors.SignalGreen)
                }
            }

            Text(
                text = status?.message ?: "等待检测...",
                fontSize = 11.5.sp,
                color = WtmColors.TextSecondary
            )

            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onAction,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    shape = TechShapes.ButtonChamfer
                ) {
                    Text(actionLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
        GameFileStatus.MODDED -> WtmColors.TechYellow
        GameFileStatus.ADDED -> WtmColors.PurpleTag
        GameFileStatus.ORIGINAL -> WtmColors.SignalGreen
        GameFileStatus.GAME_UPDATED -> WtmColors.AlertCrimson
        GameFileStatus.UNKNOWN -> WtmColors.TextMuted
    }
    val isBank = item.entry.name.lowercase().endsWith(".bank")

    TacticalCard(
        accentStripeColor = statusColor,
        shape = TechShapes.CardSmall
    ) {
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
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = WtmColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(text = item.status.label, color = statusColor)
                    StatusPill(text = formatFileSize(item.entry.size), color = WtmColors.TextSecondary)
                    if (item.hasBackup) {
                        StatusPill(text = "BACKUP", color = WtmColors.ElectricCyan)
                    }
                }
            }

            Row {
                if (isBank) {
                    IconButton(onClick = onOpenInStudio, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Rounded.GraphicEq,
                            contentDescription = "在自制工坊打开",
                            tint = WtmColors.TechYellow,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(onClick = onExport, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.Share,
                        contentDescription = "导出提取",
                        tint = WtmColors.ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
