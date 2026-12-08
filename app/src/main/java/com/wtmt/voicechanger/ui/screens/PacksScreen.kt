package com.wtmt.voicechanger.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.wtmt.voicechanger.data.PackSourceType
import com.wtmt.voicechanger.data.VoicePack
import com.wtmt.voicechanger.service.HotSwapStatus
import com.wtmt.voicechanger.storage.StorageOverview
import com.wtmt.voicechanger.ui.components.SectionHeader
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.TacticalCard
import com.wtmt.voicechanger.ui.components.formatFileSize
import com.wtmt.voicechanger.ui.theme.WtmColors

@Composable
fun PacksScreen(
    config: AppConfig,
    storageOverview: StorageOverview,
    packs: List<VoicePack>,
    backupManifest: BackupManifest,
    hotSwapStatus: HotSwapStatus,
    hasOverlayPermission: Boolean,
    gameFileCount: Int,
    onRefreshStatus: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onImportZip: () -> Unit,
    onImportBanks: () -> Unit,
    onImportFolder: () -> Unit,
    onApplyPack: (String) -> Unit,
    onStartHotSwap: (String, Boolean) -> Unit,
    onStopHotSwap: () -> Unit,
    onRestoreOriginal: () -> Unit,
    onUpdatePackMeta: (String, String, String, String, String) -> Unit,
    onDeletePack: (String) -> Unit,
    onExportPack: (String) -> Unit,
    onOpenPackFileInStudio: (String, String) -> Unit
) {
    var showImportMenu by remember { mutableStateOf(false) }
    var inspectingPack by remember { mutableStateOf<VoicePack?>(null) }
    var editingPack by remember { mutableStateOf<VoicePack?>(null) }
    var deletingPack by remember { mutableStateOf<VoicePack?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }
    var confirmApplyPack by remember { mutableStateOf<VoicePack?>(null) }
    var pendingHotSwapPack by remember { mutableStateOf<VoicePack?>(null) }

    val activePack = remember(packs, config.activePackId) {
        packs.firstOrNull { it.id == config.activePackId }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Tactical Dashboard Card
            item {
                TacticalStatusDashboard(
                    storageOverview = storageOverview,
                    activePack = activePack,
                    backupManifest = backupManifest,
                    gameFileCount = gameFileCount,
                    onRefresh = onRefreshStatus,
                    onOpenSettings = onOpenSettings,
                    onRequestRestore = { confirmRestore = true }
                )
            }

            // 1.5 Active Hot-Swap Banner or Anti-Integrity Tip
            if (hotSwapStatus.isRunning) {
                item {
                    TacticalCard(
                        borderColor = WtmColors.AmberGold,
                        containerColor = WtmColors.SurfaceElevated
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "热注入助手运行中 · ${hotSwapStatus.packName}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = WtmColors.AmberGold
                                )
                                Text(
                                    text = hotSwapStatus.detail.ifBlank { hotSwapStatus.stage.label },
                                    fontSize = 11.sp,
                                    color = WtmColors.TextSecondary
                                )
                            }
                            IconButton(onClick = onStopHotSwap) {
                                Icon(Icons.Rounded.Close, contentDescription = "停止热注入助手", tint = WtmColors.AlertRed)
                            }
                        }
                    }
                }
            } else {
                item {
                    TacticalCard(
                        borderColor = WtmColors.InfoBlue.copy(alpha = 0.35f),
                        containerColor = WtmColors.SurfaceDark
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = WtmColors.AmberGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "防校验机制：战雷手游启动时会校验文件完整性。推荐点击语音包上的「启动并热注入」：先确保原版通过开屏校验 → 进入游戏主界面后点悬浮球/通知栏一键注入 → 退出游戏自动还原原版！",
                                fontSize = 11.sp,
                                color = WtmColors.TextSecondary,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }

            // 2. Pack List Header
            item {
                SectionHeader(
                    title = "语音包库 (${packs.size})",
                    subtitle = "支持进大厅悬浮热注入、自动备份原版与一键还原"
                )
            }

            if (packs.isEmpty()) {
                item {
                    EmptyPacksPlaceholder(
                        onImportZip = onImportZip,
                        onImportBanks = onImportBanks,
                        onImportFolder = onImportFolder
                    )
                }
            } else {
                items(packs, key = { it.id }) { pack ->
                    val isActive = pack.id == config.activePackId
                    VoicePackCard(
                        pack = pack,
                        isActive = isActive,
                        canApply = storageOverview.isReady,
                        onSafeLaunchHotSwap = { pendingHotSwapPack = pack },
                        onDirectApply = { confirmApplyPack = pack },
                        onInspect = { inspectingPack = pack },
                        onEdit = { editingPack = pack },
                        onExport = { onExportPack(pack.id) },
                        onDelete = { deletingPack = pack }
                    )
                }
            }
        }

        // Import FAB with Menu
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            FloatingActionButton(
                onClick = { showImportMenu = true },
                containerColor = WtmColors.AmberGold,
                contentColor = WtmColors.BgDark,
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "导入语音包")
            }

            DropdownMenu(
                expanded = showImportMenu,
                onDismissRequest = { showImportMenu = false }
            ) {
                DropdownMenuItem(
                    text = { Text("导入 ZIP 压缩包") },
                    leadingIcon = { Icon(Icons.Rounded.UploadFile, contentDescription = null) },
                    onClick = {
                        showImportMenu = false
                        onImportZip()
                    }
                )
                DropdownMenuItem(
                    text = { Text("导入单个或多个 .bank 文件") },
                    leadingIcon = { Icon(Icons.Rounded.AudioFile, contentDescription = null) },
                    onClick = {
                        showImportMenu = false
                        onImportBanks()
                    }
                )
                DropdownMenuItem(
                    text = { Text("导入语音包文件夹") },
                    leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                    onClick = {
                        showImportMenu = false
                        onImportFolder()
                    }
                )
            }
        }
    }

    // Safe Launch & Hot-Swap dialog
    pendingHotSwapPack?.let { pack ->
        AlertDialog(
            onDismissRequest = { pendingHotSwapPack = null },
            title = { Text("安全启动并热注入「${pack.name}」") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = buildString {
                            append("标准防校验流程：\n")
                            append("1. 启动前自动还原/保持原版语音，跳过游戏开屏完整性校验\n")
                            append("2. 自动打开战争雷霆手游并显示悬浮注入球与通知栏快捷按钮\n")
                            append("3. 等你进入「游戏主界面」后，点击悬浮球「⚡ 注入语音」即刻生效\n")
                            if (config.autoRestoreOnGameExit) {
                                append("4. 退出游戏后后台自动还原原版，下次启动免重新下载！")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        lineHeight = 18.sp
                    )
                    if (config.enableFloatingOverlay && !hasOverlayPermission) {
                        TacticalCard(
                            borderColor = WtmColors.AmberGold.copy(alpha = 0.6f),
                            containerColor = WtmColors.BgDark
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "当前尚未授予「悬浮窗权限」：未授权时仍可下拉通知栏点击注入；授权后可在游戏内直接点迷你悬浮球。",
                                    fontSize = 11.sp,
                                    color = WtmColors.AmberGold
                                )
                                TextButton(
                                    onClick = { onRequestOverlayPermission() },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text("去开启悬浮窗权限 →", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingHotSwapPack = null
                        onStartHotSwap(pack.id, true)
                    }
                ) {
                    Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("启动游戏并挂悬浮球")
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            pendingHotSwapPack = null
                            onStartHotSwap(pack.id, false)
                        }
                    ) {
                        Text("仅开悬浮球")
                    }
                    TextButton(onClick = { pendingHotSwapPack = null }) { Text("取消") }
                }
            }
        )
    }

    // Direct apply confirmation dialog
    confirmApplyPack?.let { pack ->
        AlertDialog(
            onDismissRequest = { confirmApplyPack = null },
            title = { Text("立即写入「${pack.name}」？") },
            text = {
                Text(
                    buildString {
                        append("⚠️ 注意：仅建议在你「已经进入游戏主界面」后手动直接替换！如果在启动游戏前直接替换，开屏校验会重新下载原版语音。\n\n")
                        append("将写入 ${pack.files.size} 个文件（${formatFileSize(pack.totalSize)}）到：\n")
                        append(storageOverview.targetDir)
                        append("\n\n")
                        if (config.autoBackupBeforeApply) {
                            append("已开启自动备份：首次覆盖前会自动保存游戏原版文件，随时可一键还原。")
                        } else {
                            append("注意：当前未开启自动备份，原版文件将被直接覆盖。")
                        }
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmApplyPack = null
                        onApplyPack(pack.id)
                    }
                ) {
                    Text("我已在主界面，立即写入")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmApplyPack = null }) { Text("取消") }
            }
        )
    }

    // Restore original dialog
    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("一键还原原版语音？") },
            text = {
                Text(
                    "将从本地备份库恢复 ${backupManifest.entries.size} 个原版文件，" +
                        "并清理 ${backupManifest.addedFiles.size} 个语音包新增文件。"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmRestore = false
                        onRestoreOriginal()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WtmColors.AlertRed)
                ) {
                    Text("立即还原")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestore = false }) { Text("取消") }
            }
        )
    }

    // Inspect pack files dialog
    inspectingPack?.let { pack ->
        PackFilesDetailDialog(
            pack = pack,
            onDismiss = { inspectingPack = null },
            onOpenInStudio = { relPath ->
                inspectingPack = null
                onOpenPackFileInStudio(pack.id, relPath)
            }
        )
    }

    // Edit metadata dialog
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

    // Delete confirm dialog
    deletingPack?.let { pack ->
        AlertDialog(
            onDismissRequest = { deletingPack = null },
            title = { Text("删除语音包？") },
            text = { Text("将从本地语音包库删除「${pack.name}」，不会影响本地原版备份库。") },
            confirmButton = {
                Button(
                    onClick = {
                        deletingPack = null
                        onDeletePack(pack.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WtmColors.AlertRed)
                ) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingPack = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun TacticalStatusDashboard(
    storageOverview: StorageOverview,
    activePack: VoicePack?,
    backupManifest: BackupManifest,
    gameFileCount: Int,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestRestore: () -> Unit
) {
    val isReady = storageOverview.isReady
    val borderColor = if (isReady) WtmColors.RadarGreen.copy(alpha = 0.45f) else WtmColors.AlertRed.copy(alpha = 0.55f)

    TacticalCard(
        borderColor = borderColor,
        containerColor = WtmColors.SurfaceElevated
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isReady) Icons.Rounded.Security else Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = if (isReady) WtmColors.RadarGreen else WtmColors.AlertRed,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (isReady) {
                            "存储引擎就绪 · ${storageOverview.activeProviderMode?.shortLabel}"
                        } else {
                            "未获取目录访问权限"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = WtmColors.TextPrimary
                    )
                }
                IconButton(onClick = onRefresh, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = "刷新状态",
                        tint = WtmColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = storageOverview.targetDir,
                style = MaterialTheme.typography.bodySmall,
                color = WtmColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    text = if (storageOverview.targetDirExists) "游戏目录正常 ($gameFileCount 文件)" else "目录未检测到",
                    color = if (storageOverview.targetDirExists) WtmColors.InfoBlue else WtmColors.AmberGold
                )
                StatusPill(
                    text = "原版备份: ${backupManifest.entries.size} 文件 (${formatFileSize(backupManifest.totalBackupSize)})",
                    color = WtmColors.TextSecondary
                )
            }

            HorizontalDivider(color = WtmColors.BorderSubtle)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "当前生效语音",
                        fontSize = 11.sp,
                        color = WtmColors.TextMuted
                    )
                    Text(
                        text = activePack?.name ?: "游戏原版语音",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (activePack != null) WtmColors.AmberGold else WtmColors.RadarGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!isReady) {
                    Button(
                        onClick = onOpenSettings,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("去授权 Root / Shizuku", fontSize = 12.sp)
                    }
                } else if (backupManifest.hasBackupOrChanges) {
                    OutlinedButton(
                        onClick = onRequestRestore,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = WtmColors.AlertRed)
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("还原原版", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun VoicePackCard(
    pack: VoicePack,
    isActive: Boolean,
    canApply: Boolean,
    onSafeLaunchHotSwap: () -> Unit,
    onDirectApply: () -> Unit,
    onInspect: () -> Unit,
    onEdit: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    val sourceColor = when (pack.sourceType) {
        PackSourceType.MOBILE_IMPORT -> WtmColors.InfoBlue
        PackSourceType.PC_ADAPTED -> WtmColors.PurpleTag
        PackSourceType.CUSTOM_STUDIO -> WtmColors.AmberGold
    }

    TacticalCard(
        borderColor = if (isActive) WtmColors.AmberGold else WtmColors.BorderSubtle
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
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isActive) Icons.Rounded.CheckCircle else Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = if (isActive) WtmColors.RadarGreen else WtmColors.AmberGold,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = pack.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = WtmColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isActive) {
                    StatusPill(text = "生效中", color = WtmColors.RadarGreen)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusPill(text = pack.sourceType.label, color = sourceColor)
                StatusPill(text = "${pack.files.size} 个文件 · ${formatFileSize(pack.totalSize)}", color = WtmColors.TextSecondary)
                StatusPill(text = "v${pack.version}", color = WtmColors.TextMuted)
            }

            if (pack.description.isNotBlank()) {
                Text(
                    text = pack.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = WtmColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onSafeLaunchHotSwap,
                    enabled = canApply,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("启动并热注入", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    onClick = onDirectApply,
                    enabled = canApply,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("直接替换", fontSize = 12.sp)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onInspect) {
                    Icon(Icons.Rounded.Tune, contentDescription = "查看文件", tint = WtmColors.InfoBlue)
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = "编辑信息", tint = WtmColors.TextSecondary)
                }
                IconButton(onClick = onExport) {
                    Icon(Icons.Rounded.Share, contentDescription = "导出分享", tint = WtmColors.TextSecondary)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "删除", tint = WtmColors.AlertRed)
                }
            }
        }
    }
}

@Composable
private fun EmptyPacksPlaceholder(
    onImportZip: () -> Unit,
    onImportBanks: () -> Unit,
    onImportFolder: () -> Unit
) {
    TacticalCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = WtmColors.AmberGold,
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = "语音包库为空",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = WtmColors.TextPrimary
            )
            Text(
                text = "导入现有手游 .zip / .bank 语音包，或切换到下方「PC 适配」与「自制工坊」生成专属语音包。",
                style = MaterialTheme.typography.bodySmall,
                color = WtmColors.TextSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onImportZip,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("导入 ZIP")
                }
                OutlinedButton(
                    onClick = onImportBanks,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("选 .bank")
                }
            }
            TextButton(onClick = onImportFolder) {
                Text("或导入整个语音包文件夹")
            }
        }
    }
}

@Composable
private fun PackFilesDetailDialog(
    pack: VoicePack,
    onDismiss: () -> Unit,
    onOpenInStudio: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${pack.name} · 文件列表") },
        text = {
            LazyColumn(
                modifier = Modifier.height(320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(pack.files) { pf ->
                    TacticalCard(containerColor = WtmColors.SurfaceElevated) {
                        Column(
                            modifier = Modifier.padding(10.dp),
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
                                color = WtmColors.TextSecondary
                            )
                            if (pf.isFmodValid) {
                                TextButton(
                                    onClick = { onOpenInStudio(pf.relativePath) },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text("在自制工坊中打开编辑 →", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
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
        title = { Text("编辑语音包信息") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true)
                OutlinedTextField(value = author, onValueChange = { author = it }, label = { Text("作者") }, singleLine = true)
                OutlinedTextField(value = version, onValueChange = { version = it }, label = { Text("版本") }, singleLine = true)
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("简介") }, maxLines = 3)
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name, author, version, desc) }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
