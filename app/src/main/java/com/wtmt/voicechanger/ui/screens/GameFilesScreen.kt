package com.wtmt.voicechanger.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtmt.voicechanger.data.AppConfig
import com.wtmt.voicechanger.data.GameFileStatus
import com.wtmt.voicechanger.data.GameSoundItem
import com.wtmt.voicechanger.storage.GameFileEntry
import com.wtmt.voicechanger.storage.StorageOverview
import com.wtmt.voicechanger.ui.components.EmptyStateCard
import com.wtmt.voicechanger.ui.components.GlassCard
import com.wtmt.voicechanger.ui.components.SectionHeader
import com.wtmt.voicechanger.ui.components.SheetActionRow
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.consumeHorizontalOverscroll
import com.wtmt.voicechanger.ui.components.formatFileSize
import com.wtmt.voicechanger.ui.components.wtmFilterChipBorder
import com.wtmt.voicechanger.ui.components.wtmFilterChipColors
import com.wtmt.voicechanger.ui.components.wtmOutlinedTextFieldColors
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import com.wtmt.voicechanger.ui.theme.WtmTextStyles
import kotlinx.coroutines.flow.distinctUntilChanged

private enum class FileFilter(val label: String) {
    ALL("全部"),
    BANK("仅 .bank"),
    MODDED("已替换"),
    ORIGINAL("原版")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameFilesScreen(
    config: AppConfig,
    storageOverview: StorageOverview,
    gameFiles: List<GameSoundItem>,
    isScanning: Boolean,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenInStudio: (GameFileEntry) -> Unit,
    onExportFile: (GameFileEntry) -> Unit,
    onExpandTopBar: () -> Unit = {},
    topBarCollapsePx: Float = 0f,
    onTopScrollOffsetChanged: (Float) -> Unit = {}
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(FileFilter.ALL) }
    var selectedItem by remember { mutableStateOf<GameSoundItem?>(null) }

    val filtered = remember(gameFiles, query, filter) {
        val q = query.trim().lowercase()
        gameFiles.filter { item ->
            val matchFilter = when (filter) {
                FileFilter.ALL -> true
                FileFilter.BANK -> item.entry.name.lowercase().endsWith(".bank")
                FileFilter.MODDED -> item.status == GameFileStatus.MODDED || item.status == GameFileStatus.ADDED
                FileFilter.ORIGINAL -> item.status == GameFileStatus.ORIGINAL
            }
            val matchQuery = q.isEmpty() || item.entry.relativePath.lowercase().contains(q)
            matchFilter && matchQuery
        }
    }

    val totalSize = remember(gameFiles) { gameFiles.sumOf { it.entry.size } }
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

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(contentType = "files_overview") {
            GlassCard(containerColor = WtmColors.SurfaceElevated) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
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
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = WtmColors.TextSecondary)
                            Text(
                                text = "游戏音频目录",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.TextPrimary
                            )
                        }
                        IconButton(
                            onClick = onRefresh,
                            enabled = !isScanning,
                            modifier = Modifier.size(34.dp)
                        ) {
                            if (isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = WtmColors.TechYellow
                                )
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = "刷新", tint = WtmColors.TextSecondary)
                            }
                        }
                    }

                    Text(
                        text = config.resolvedSoundDir,
                        style = WtmTextStyles.PathMono,
                        color = WtmColors.TextSecondary
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(
                            text = if (isScanning) "正在扫描..." else "共 ${gameFiles.size} 个文件",
                            color = WtmColors.TextSecondary
                        )
                        StatusPill(
                            text = formatFileSize(totalSize),
                            color = WtmColors.TextSecondary
                        )
                    }
                }
            }
        }

        if (!storageOverview.isReady) {
            item(contentType = "files_empty") {
                EmptyStateCard(
                    icon = Icons.Rounded.Lock,
                    iconTint = WtmColors.AlertCrimson,
                    title = "当前权限「${storageOverview.selectedMode.shortLabel}」不可用",
                    subtitle = storageOverview.selectedStatus?.message
                        ?: "请前往「设置」处理当前权限或选择其他可用权限后再浏览游戏音频目录。",
                    actionLabel = "前往设置授权",
                    onActionClick = onOpenSettings
                )
            }
        } else {
            item(contentType = "files_search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it; onExpandTopBar() },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("搜索目录内文件名...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = ""; onExpandTopBar() }) {
                                Icon(Icons.Rounded.Close, contentDescription = "清空搜索")
                            }
                        }
                    },
                    singleLine = true,
                    shape = ObsidianShapes.InputField,
                    colors = wtmOutlinedTextFieldColors(WtmColors.SurfaceDark)
                )
            }

            item(contentType = "files_filter") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .consumeHorizontalOverscroll()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FileFilter.entries.forEach { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f; onExpandTopBar() },
                            shape = ObsidianShapes.Pill,
                            colors = wtmFilterChipColors(inSheetOrCard = false),
                            border = wtmFilterChipBorder(selected = filter == f),
                            label = { Text(f.label, fontSize = 12.sp) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(contentType = "files_empty") {
                    EmptyStateCard(
                        icon = Icons.Rounded.FolderOpen,
                        iconTint = WtmColors.TextSecondary,
                        title = when {
                            gameFiles.isEmpty() && !storageOverview.targetDirExists -> "未检测到游戏音频目录"
                            gameFiles.isEmpty() -> "目录内暂无音频文件"
                            else -> "没有匹配的文件"
                        },
                        subtitle = when {
                            gameFiles.isEmpty() && !storageOverview.targetDirExists -> "请确认已进入过游戏并下载语音资源、路径与安装位置（非分身）一致；部分机型系统会限制 Shizuku 或无线 ADB 访问 Android/data。"
                            gameFiles.isEmpty() -> "请确认已进入过游戏并下载语音资源。"
                            else -> "尝试清空关键词或切换其他筛选条件。"
                        },
                        actionLabel = if (gameFiles.isEmpty()) "重新扫描" else if (query.isNotBlank() || filter != FileFilter.ALL) "重置筛选" else null,
                        onActionClick = {
                            if (gameFiles.isEmpty()) {
                                onRefresh()
                            } else {
                                query = ""
                                filter = FileFilter.ALL
                                onExpandTopBar()
                            }
                        }
                    )
                }
            } else {
                item(contentType = "files_header") {
                    SectionHeader(
                        title = "文件列表 (${filtered.size})",
                        subtitle = "轻点任意文件可提取导出或送入自制工坊"
                    )
                }
                items(filtered, key = { it.entry.relativePath }, contentType = { "game_file_row" }) { item ->
                    val statusColor = when (item.status) {
                        GameFileStatus.MODDED -> WtmColors.TechYellow
                        GameFileStatus.ADDED -> WtmColors.PurpleTag
                        GameFileStatus.ORIGINAL -> WtmColors.SignalGreen
                        GameFileStatus.GAME_UPDATED -> WtmColors.AlertCrimson
                        GameFileStatus.UNKNOWN -> WtmColors.TextMuted
                    }
                    GlassCard(
                        shape = ObsidianShapes.CardMedium,
                        modifier = Modifier.animateItem(),
                        onClick = { selectedItem = item }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = item.entry.relativePath,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WtmColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StatusPill(text = item.status.label, color = statusColor)
                                    StatusPill(text = formatFileSize(item.entry.size), color = WtmColors.TextSecondary)
                                    if (item.hasBackup) {
                                        StatusPill(text = "已备份", color = WtmColors.ElectricCyan)
                                    }
                                }
                            }
                            if (item.entry.name.lowercase().endsWith(".bank")) {
                                Icon(
                                    Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = WtmColors.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedItem?.let { item ->
        val isBank = item.entry.name.lowercase().endsWith(".bank")
        ModalBottomSheet(
            onDismissRequest = { selectedItem = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = WtmColors.SurfaceElevated,
            shape = ObsidianShapes.SheetTop
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    Text(
                        text = item.entry.name,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WtmColors.TextPrimary
                    )
                    Text(
                        text = "${formatFileSize(item.entry.size)} · ${item.status.label}",
                        fontSize = 12.sp,
                        color = WtmColors.TextSecondary
                    )
                }
                HorizontalDivider(color = WtmColors.BorderSubtle, modifier = Modifier.padding(vertical = 4.dp))
                if (isBank) {
                    SheetActionRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = "送入自制工坊解析与编辑",
                        subtitle = "查看所有语音槽位、试听或替换为自定义音频",
                        tint = WtmColors.TextSecondary,
                        onClick = {
                            selectedItem = null
                            onOpenInStudio(item.entry)
                        }
                    )
                }
                SheetActionRow(
                    icon = Icons.Rounded.Share,
                    title = "提取并分享此文件",
                    subtitle = "导出到手机或分享给其他设备",
                    tint = WtmColors.TextSecondary,
                    onClick = {
                        selectedItem = null
                        onExportFile(item.entry)
                    }
                )
            }
        }
    }
}
