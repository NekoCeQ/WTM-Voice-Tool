package com.wtmt.voicechanger.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.ui.text.font.FontFamily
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
import com.wtmt.voicechanger.ui.components.AnimatedAudioWave
import com.wtmt.voicechanger.ui.components.HazardStripeBar
import com.wtmt.voicechanger.ui.components.PulsingStatusDot
import com.wtmt.voicechanger.ui.components.SectionHeader
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.TacticalCard
import com.wtmt.voicechanger.ui.components.formatFileSize
import com.wtmt.voicechanger.ui.theme.TechShapes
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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Tactical Briefing Dashboard Card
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

            // 1.5 Active Hot-Swap Banner or Anti-Integrity Briefing
            if (hotSwapStatus.isRunning) {
                item {
                    TacticalCard(
                        borderColor = WtmColors.TechYellow,
                        containerColor = WtmColors.SurfaceElevated,
                        watermarkText = "LIVE"
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            HazardStripeBar(stripeColor = WtmColors.TechYellow, height = 4.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        PulsingStatusDot(color = WtmColors.TechYellow)
                                        Text(
                                            text = "HOTSWAP LIVE // ${hotSwapStatus.packName}",
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Black,
                                            color = WtmColors.TechYellow,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = hotSwapStatus.detail.ifBlank { hotSwapStatus.stage.label },
                                        fontSize = 11.sp,
                                        color = WtmColors.TextSecondary
                                    )
                                }
                                IconButton(onClick = onStopHotSwap) {
                                    Icon(Icons.Rounded.Close, contentDescription = "停止热注入助手", tint = WtmColors.AlertCrimson)
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    TacticalCard(
                        borderColor = WtmColors.ElectricCyan.copy(alpha = 0.4f),
                        containerColor = WtmColors.SurfaceDark,
                        accentStripeColor = WtmColors.ElectricCyan
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = WtmColors.TechYellow,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "防校验机制：战雷手游启动时会检测原版完整性。推荐点击语音包的「启动并热注入」→ 自动保原版过开屏 → 进入主界面点悬浮球/通知栏注入 → 退出自动还原。",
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
                    codeTag = "01",
                    title = "语音包模块库 (${packs.size})",
                    subtitle = "VOICE CARTRIDGE BAY · 支持热注入与防混包切换"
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
                itemsIndexed(packs, key = { _, pack -> pack.id }) { idx, pack ->
                    val isActive = pack.id == config.activePackId
                    VoicePackCard(
                        serialIndex = idx + 1,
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

        // Chamfered Industrial Import FAB
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            ExtendedFloatingActionButton(
                onClick = { showImportMenu = true },
                containerColor = WtmColors.TechYellow,
                contentColor = WtmColors.BgDark,
                shape = TechShapes.ButtonChamfer,
                icon = { Icon(Icons.Rounded.Add, contentDescription = "导入语音包") },
                text = { Text("导入语音包", fontWeight = FontWeight.Black) }
            )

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
            shape = TechShapes.CardChamfer,
            title = { Text("安全启动并热注入 · ${pack.name}", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = buildString {
                            append("标准防校验流程：\n")
                            append("01. 启动前自动保持原版语音，跳过开屏完整性检测\n")
                            append("02. 拉起战争雷霆手游并挂载悬浮注入球与通知栏按钮\n")
                            append("03. 进入「游戏主界面」后点击悬浮球「⚡ 注入语音」\n")
                            if (config.autoRestoreOnGameExit) {
                                append("04. 退出游戏后后台自动还原原版，下次启动免重下")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        lineHeight = 19.sp
                    )
                    if (config.enableFloatingOverlay && !hasOverlayPermission) {
                        TacticalCard(
                            borderColor = WtmColors.TechYellow.copy(alpha = 0.6f),
                            containerColor = WtmColors.BgDark,
                            accentStripeColor = WtmColors.TechYellow
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "尚未授予「悬浮窗权限」：未授权时也可下拉通知栏点击注入；授权后可在游戏内直接点迷你悬浮球。",
                                    fontSize = 11.sp,
                                    color = WtmColors.TechYellow
                                )
                                TextButton(
                                    onClick = { onRequestOverlayPermission() },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text("去开启悬浮窗权限 →", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    shape = TechShapes.ButtonChamfer,
                    onClick = {
                        pendingHotSwapPack = null
                        onStartHotSwap(pack.id, true)
                    }
                ) {
                    Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("启动游戏并挂悬浮球", fontWeight = FontWeight.Bold)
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
            shape = TechShapes.CardChamfer,
            title = { Text("立即写入 · ${pack.name}", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    buildString {
                        append("⚠️ 仅建议在你「已经进入游戏主界面」后使用直接替换；如果在启动游戏前替换，开屏校验会重新下载原版语音。\n\n")
                        append("写入规模：${pack.files.size} 个文件 (${formatFileSize(pack.totalSize)})\n")
                        append("目标目录：${storageOverview.targetDir}\n\n")
                        if (config.autoBackupBeforeApply) {
                            append("自动备份已开启：首次覆盖前自动保存原版文件。")
                        } else {
                            append("警告：当前未开启自动备份，原版文件将被直接覆盖。")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 18.sp
                )
            },
            confirmButton = {
                Button(
                    shape = TechShapes.ButtonChamfer,
                    onClick = {
                        confirmApplyPack = null
                        onApplyPack(pack.id)
                    }
                ) {
                    Text("我已在主界面，立即写入", fontWeight = FontWeight.Bold)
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
            shape = TechShapes.CardChamfer,
            title = { Text("一键还原原版语音？", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    "将从本地备份库恢复 ${backupManifest.entries.size} 个原版文件，" +
                        "并清理 ${backupManifest.addedFiles.size} 个语音包新增文件。"
                )
            },
            confirmButton = {
                Button(
                    shape = TechShapes.ButtonChamfer,
                    onClick = {
                        confirmRestore = false
                        onRestoreOriginal()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WtmColors.AlertCrimson)
                ) {
                    Text("立即还原", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestore = false }) { Text("取消") }
            }
        )
    }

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

    deletingPack?.let { pack ->
        AlertDialog(
            onDismissRequest = { deletingPack = null },
            shape = TechShapes.CardChamfer,
            title = { Text("删除语音包模块？", fontWeight = FontWeight.ExtraBold) },
            text = { Text("将从本地语音包库删除「${pack.name}」，不会影响本地原版备份库。") },
            confirmButton = {
                Button(
                    shape = TechShapes.ButtonChamfer,
                    onClick = {
                        deletingPack = null
                        onDeletePack(pack.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WtmColors.AlertCrimson)
                ) {
                    Text("确认删除")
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
    val accent = if (isReady) WtmColors.SignalGreen else WtmColors.AlertCrimson

    TacticalCard(
        borderColor = accent.copy(alpha = 0.6f),
        containerColor = WtmColors.SurfaceElevated,
        watermarkText = "OPS"
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HazardStripeBar(
                stripeColor = if (isReady) WtmColors.TechYellow else WtmColors.AlertCrimson,
                height = 5.dp
            )
            Column(
                modifier = Modifier.padding(14.dp),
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
                        PulsingStatusDot(color = accent, isPulsing = isReady)
                        Column {
                            Text(
                                text = if (isReady) {
                                    "LINK // ${storageOverview.activeProviderMode?.shortLabel?.uppercase()}"
                                } else {
                                    "LINK // OFFLINE"
                                },
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = accent
                            )
                            Text(
                                text = if (isReady) "存储通道已就绪" else "尚未获取目录访问权限",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = WtmColors.TextPrimary
                            )
                        }
                    }
                    IconButton(onClick = onRefresh, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "刷新状态",
                            tint = WtmColors.TechYellow,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Recessed monospace path box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(WtmColors.BgDark)
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = storageOverview.targetDir,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        color = WtmColors.ElectricCyan,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        text = if (storageOverview.targetDirExists) "DIR OK · $gameFileCount FILES" else "DIR NOT FOUND",
                        color = if (storageOverview.targetDirExists) WtmColors.ElectricCyan else WtmColors.TechYellow
                    )
                    StatusPill(
                        text = "BACKUP: ${backupManifest.entries.size} (${formatFileSize(backupManifest.totalBackupSize)})",
                        color = WtmColors.TextSecondary
                    )
                }

                HorizontalDivider(color = WtmColors.BorderSubtle)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "ACTIVE VOICE MODULE",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = WtmColors.TextMuted
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AnimatedAudioWave(
                                color = if (activePack != null) WtmColors.TechYellow else WtmColors.SignalGreen,
                                isActive = activePack != null
                            )
                            Text(
                                text = activePack?.name ?: "游戏原版语音 (DEFAULT)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (activePack != null) WtmColors.TechYellow else WtmColors.SignalGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (!isReady) {
                        Button(
                            onClick = onOpenSettings,
                            shape = TechShapes.ButtonChamfer,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text("去授权", fontSize = 12.sp, fontWeight = FontWeight.Black)
                        }
                    } else if (backupManifest.hasBackupOrChanges) {
                        OutlinedButton(
                            onClick = onRequestRestore,
                            shape = TechShapes.ButtonChamfer,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = WtmColors.AlertCrimson)
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("还原原版", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoicePackCard(
    serialIndex: Int,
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
        PackSourceType.MOBILE_IMPORT -> WtmColors.ElectricCyan
        PackSourceType.PC_ADAPTED -> WtmColors.PurpleTag
        PackSourceType.CUSTOM_STUDIO -> WtmColors.TechYellow
    }
    val serialTag = "%02d".format(serialIndex)

    TacticalCard(
        borderColor = if (isActive) WtmColors.SignalGreen else WtmColors.BorderSubtle,
        accentStripeColor = if (isActive) WtmColors.SignalGreen else sourceColor,
        watermarkText = serialTag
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
                    Text(
                        text = "CH-$serialTag",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = if (isActive) WtmColors.SignalGreen else WtmColors.TextMuted
                    )
                    Text(
                        text = pack.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = WtmColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isActive) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AnimatedAudioWave(color = WtmColors.SignalGreen, isActive = true)
                        StatusPill(text = "ACTIVE", color = WtmColors.SignalGreen)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusPill(text = pack.sourceType.label, color = sourceColor)
                StatusPill(
                    text = "${pack.files.size} FILES · ${formatFileSize(pack.totalSize)}",
                    color = WtmColors.TextSecondary
                )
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
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                    shape = TechShapes.ButtonChamfer
                ) {
                    Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("启动并热注入", fontSize = 13.sp, fontWeight = FontWeight.Black)
                }

                OutlinedButton(
                    onClick = onDirectApply,
                    enabled = canApply,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                    shape = TechShapes.ButtonChamfer
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("直接替换", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "BY ${pack.author}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = WtmColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row {
                    IconButton(onClick = onInspect, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Tune, contentDescription = "查看文件", tint = WtmColors.ElectricCyan, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = "编辑信息", tint = WtmColors.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onExport, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Share, contentDescription = "导出分享", tint = WtmColors.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Delete, contentDescription = "删除", tint = WtmColors.AlertCrimson, modifier = Modifier.size(18.dp))
                    }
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
    TacticalCard(
        borderColor = WtmColors.BorderBright,
        accentStripeColor = WtmColors.TechYellow,
        watermarkText = "00"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = WtmColors.TechYellow,
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = "NO CARTRIDGE LOADED",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                color = WtmColors.TechYellow
            )
            Text(
                text = "语音包模块库为空",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = WtmColors.TextPrimary
            )
            Text(
                text = "导入现有手游 .zip / .bank 语音包，或切换到下方「PC 适配」与「自制工坊」生成专属模块。",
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
                    shape = TechShapes.ButtonChamfer
                ) {
                    Text("导入 ZIP", fontWeight = FontWeight.Black)
                }
                OutlinedButton(
                    onClick = onImportBanks,
                    modifier = Modifier.weight(1f),
                    shape = TechShapes.ButtonChamfer
                ) {
                    Text("选 .bank", fontWeight = FontWeight.Bold)
                }
            }
            TextButton(onClick = onImportFolder) {
                Text("或导入整个语音包文件夹 →", fontSize = 12.sp)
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
        shape = TechShapes.CardChamfer,
        title = { Text("${pack.name} // 文件清单", fontWeight = FontWeight.ExtraBold) },
        text = {
            LazyColumn(
                modifier = Modifier.height(320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(pack.files) { idx, pf ->
                    TacticalCard(
                        containerColor = WtmColors.SurfaceElevated,
                        accentStripeColor = if (pf.isFmodValid) WtmColors.ElectricCyan else WtmColors.TextMuted,
                        shape = TechShapes.CardSmall
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${"%02d".format(idx + 1)} · ${pf.relativePath}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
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
                                    Text("送入自制工坊编辑 →", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
        shape = TechShapes.CardChamfer,
        title = { Text("编辑模块元数据", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true)
                OutlinedTextField(value = author, onValueChange = { author = it }, label = { Text("作者") }, singleLine = true)
                OutlinedTextField(value = version, onValueChange = { version = it }, label = { Text("版本") }, singleLine = true)
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("简介") }, maxLines = 3)
            }
        },
        confirmButton = {
            Button(shape = TechShapes.ButtonChamfer, onClick = { onSave(name, author, version, desc) }) {
                Text("保存", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
