package com.wtmt.voicechanger.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import android.widget.Toast
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wtmt.voicechanger.network.WtLiveCategory
import com.wtmt.voicechanger.network.WtLiveImageLoader
import com.wtmt.voicechanger.network.WtLiveSoundItem
import com.wtmt.voicechanger.network.WtLiveSort
import com.wtmt.voicechanger.ui.WtLiveUiState
import com.wtmt.voicechanger.ui.components.EmptyStateCard
import com.wtmt.voicechanger.ui.components.GlassCard
import com.wtmt.voicechanger.ui.components.NonDraggableBottomSheetDialog
import com.wtmt.voicechanger.ui.components.SheetHeader
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.consumeHorizontalOverscroll
import com.wtmt.voicechanger.ui.components.formatFileSize
import com.wtmt.voicechanger.ui.components.wtmFilterChipBorder
import com.wtmt.voicechanger.ui.components.wtmFilterChipColors
import com.wtmt.voicechanger.ui.components.wtmOutlinedTextFieldColors
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WtLiveScreen(
    state: WtLiveUiState,
    disclaimerAccepted: Boolean,
    onAcceptDisclaimer: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onSelectSort: (WtLiveSort) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onSelectCategory: (WtLiveCategory?) -> Unit,
    onDownloadAndAdapt: (WtLiveSoundItem) -> Unit,
    onSaveToDownloads: (WtLiveSoundItem) -> Unit,
    onCancelDownload: () -> Unit,
    onOpenPost: (String) -> Unit,
    searchHistory: List<String> = emptyList(),
    alsoSaveToDownloads: Boolean = false,
    noImageMode: Boolean = false,
    customProxy: String = "",
    onToggleAlsoSaveToDownloads: (Boolean) -> Unit = {},
    onToggleNoImageMode: (Boolean) -> Unit = {},
    onSaveCustomProxy: (String) -> Unit = {},
    onRemoveSearchHistory: (String) -> Unit = {},
    onClearSearchHistory: () -> Unit = {},
    topContentPadding: Dp = 0.dp,
    isPageActive: Boolean = true,
    topBarCollapsePx: Float = 0f,
    onTopScrollOffsetChanged: (Float) -> Unit = {}
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    var searchInput by remember(state.query) { mutableStateOf(state.query) }
    var detailItem by remember { mutableStateOf<WtLiveSoundItem?>(null) }
    var showProxyDialog by remember { mutableStateOf(false) }
    var proxyInput by remember(customProxy) { mutableStateOf(customProxy) }
    var showSlowLoadingHint by remember { mutableStateOf(false) }

    LaunchedEffect(state.isLoading, state.items.isEmpty()) {
        if (state.isLoading && state.items.isEmpty()) {
            showSlowLoadingHint = false
            delay(5000L)
            showSlowLoadingHint = true
        } else {
            showSlowLoadingHint = false
        }
    }

    LaunchedEffect(isPageActive, disclaimerAccepted, state.hasLoadedOnce) {
        if (isPageActive && disclaimerAccepted && !state.hasLoadedOnce && !state.isLoading) {
            onRefresh()
        }
    }

    LaunchedEffect(listState, isPageActive, topBarCollapsePx) {
        if (!isPageActive) return@LaunchedEffect
        snapshotFlow {
            if (listState.firstVisibleItemIndex > 0) topBarCollapsePx
            else listState.firstVisibleItemScrollOffset.toFloat().coerceIn(0f, topBarCollapsePx)
        }
            .distinctUntilChanged()
            .collect { onTopScrollOffsetChanged(it) }
    }

    val filteredItems = remember(state.items, state.selectedCategory) {
        val cat = state.selectedCategory
        if (cat == null) state.items else state.items.filter { cat in it.categories }
    }

    val categoryCounts = remember(state.items) {
        WtLiveCategory.entries.associateWith { category ->
            state.items.count { category in it.categories }
        }
    }

    val visiblePostIds by remember(listState) {
        derivedStateOf {
            listState.layoutInfo.visibleItemsInfo
                .mapNotNull { it.key as? Long }
                .toSet()
        }
    }

    val showBackToTop by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex >= 4 }
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 4
        }
    }

    LaunchedEffect(shouldLoadMore, state.hasMore, state.isLoading, state.isLoadingMore, isPageActive) {
        if (isPageActive && disclaimerAccepted && shouldLoadMore && state.hasMore && !state.isLoading && !state.isLoadingMore) {
            onLoadMore()
        }
    }

    if (!disclaimerAccepted) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = topContentPadding + 16.dp,
                bottom = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "wtlive_disclaimer") {
                EmptyStateCard(
                    icon = Icons.Rounded.Public,
                    title = "浏览 WT Live 社区音效资源",
                    subtitle = "资源来自第三方公开社区 live.warthunder.com，版权归原作者所有。本应用仅提供列表浏览与本地下载，下载后自动进入「PC 适配」并保留原作者署名。",
                    iconTint = WtmColors.TechYellow,
                    actionLabel = "了解并进入浏览",
                    actionIcon = Icons.Rounded.Public,
                    primaryAction = true,
                    onActionClick = onAcceptDisclaimer
                )
            }
            item(key = "wtlive_disclaimer_note") {
                GlassCard(shape = ObsidianShapes.CardMedium) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "使用说明",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = WtmColors.TextPrimary
                        )
                        Text(
                            text = "1. 部分网络环境访问 WT Live 可能较慢或需要代理。\n2. 仅支持直接解压适配 ZIP 包；如遇 RAR/7z 可在帖子详情页点「保存到下载目录」下载至 Download/WTMVoiceTool/ 后解压再导入。\n3. 适配生成的语音包仅供个人本地学习与测试。",
                            style = MaterialTheme.typography.bodySmall,
                            color = WtmColors.TextSecondary
                        )
                    }
                }
            }
        }
        return
    }

    val pullToRefreshState = rememberPullToRefreshState()
    Box(modifier = Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = state.isLoading,
            onRefresh = onRefresh,
            state = pullToRefreshState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullToRefreshState,
                    isRefreshing = state.isLoading,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = topContentPadding)
                )
            },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = topContentPadding + 8.dp,
                    bottom = 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "wtlive_controls") {
                    WtLiveFilterControls(
                        state = state,
                        searchInput = searchInput,
                        searchHistory = searchHistory,
                        categoryCounts = categoryCounts,
                        noImageMode = noImageMode,
                        hasCustomProxy = customProxy.isNotBlank(),
                        onSearchInputChange = { searchInput = it },
                        onRefresh = onRefresh,
                        onSubmitQuery = onSubmitQuery,
                        onSelectSort = onSelectSort,
                        onSelectCategory = onSelectCategory,
                        onToggleNoImageMode = onToggleNoImageMode,
                        onOpenProxyDialog = {
                            proxyInput = customProxy
                            showProxyDialog = true
                        },
                        onRemoveSearchHistory = onRemoveSearchHistory,
                        onClearSearchHistory = onClearSearchHistory
                    )
                }

                if (state.isShowingCachedData && state.isLoading && state.items.isNotEmpty()) {
                    item(key = "wtlive_updating_cache") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 1.8.dp,
                                color = WtmColors.TechYellow
                            )
                            Text(
                                text = "正在后台更新最新列表…",
                                style = MaterialTheme.typography.bodySmall,
                                color = WtmColors.TextSecondary
                            )
                        }
                    }
                }

                if (state.error != null && state.items.isNotEmpty() && !state.isLoading) {
                    item(key = "wtlive_refresh_error") {
                        GlassCard(shape = ObsidianShapes.CardMedium) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = WtmColors.WarningAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "列表刷新失败，当前显示上次内容：${state.error}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WtmColors.TextSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onRefresh) {
                                    Text("重试", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                if (state.isLoading && state.items.isEmpty()) {
                    item(key = "wtlive_loading") {
                        GlassCard(shape = ObsidianShapes.CardMedium) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = WtmColors.TechYellow
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = if (showSlowLoadingHint) {
                                            "海外节点响应较慢，正在自动重试…"
                                        } else {
                                            "正在加载 WT Live 音效列表..."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = WtmColors.TextSecondary
                                    )
                                }
                                if (showSlowLoadingHint) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = onRefresh,
                                            shape = ObsidianShapes.ButtonPrimary
                                        ) {
                                            Text("立即重试", maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                proxyInput = customProxy
                                                showProxyDialog = true
                                            },
                                            shape = ObsidianShapes.ButtonPrimary
                                        ) {
                                            Text("配置代理", maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (state.error != null && state.items.isEmpty()) {
                    item(key = "wtlive_error") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            EmptyStateCard(
                                icon = Icons.Rounded.Warning,
                                title = "加载社区列表失败",
                                subtitle = state.error,
                                iconTint = WtmColors.WarningAmber,
                                actionLabel = "重试加载",
                                actionIcon = Icons.Rounded.Refresh,
                                primaryAction = true,
                                onActionClick = onRefresh
                            )
                            OutlinedButton(
                                onClick = { onOpenPost("https://live.warthunder.com/feed/sounds/") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = ObsidianShapes.ButtonPrimary
                            ) {
                                Icon(
                                    Icons.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("浏览器打开 WT Live", maxLines = 1)
                            }
                        }
                    }
                } else if (filteredItems.isEmpty() && state.hasLoadedOnce && !state.isLoading) {
                    val selectedCategory = state.selectedCategory
                    val canContinueInCategory = selectedCategory != null && state.hasMore
                    item(key = "wtlive_empty") {
                        EmptyStateCard(
                            icon = Icons.Rounded.Search,
                            title = if (selectedCategory != null) {
                                "当前已加载 ${state.items.size} 条中暂无「${selectedCategory.label}」"
                            } else {
                                "未找到匹配的音效资源"
                            },
                            subtitle = when {
                                canContinueInCategory -> "可继续加载下一页，或切换回「全部」查看已加载结果。"
                                selectedCategory != null -> "可以切换回「全部」查看已加载结果，或更换关键词重新搜索。"
                                else -> "请尝试更换英文标签关键词，或清空搜索查看全部。"
                            },
                            actionLabel = when {
                                canContinueInCategory -> "继续加载下一页"
                                selectedCategory != null -> "切换回全部"
                                else -> "重置筛选"
                            },
                            primaryAction = canContinueInCategory,
                            onActionClick = {
                                if (canContinueInCategory) {
                                    onLoadMore()
                                } else if (selectedCategory != null) {
                                    onSelectCategory(null)
                                } else {
                                    searchInput = ""
                                    onSelectCategory(null)
                                    onSubmitQuery("")
                                }
                            }
                        )
                    }
                } else {
                    items(
                        items = filteredItems,
                        key = { it.id },
                        contentType = { "wtlive_sound_card" }
                    ) { item ->
                        WtLiveSoundCard(
                            item = item,
                            noImageMode = noImageMode,
                            isDownloading = state.downloadingItemId == item.id,
                            anyDownloading = state.downloadingItemId != null,
                            downloadProgress = state.downloadProgress,
                            downloadStatusText = state.downloadStatusText,
                            onOpenDetail = { detailItem = item },
                            onDownloadAndAdapt = { onDownloadAndAdapt(item) },
                            onCancelDownload = onCancelDownload,
                            onCopyLink = {
                                clipboardManager.setText(AnnotatedString(item.downloadUrl))
                                Toast.makeText(context, "已复制官方下载直链", Toast.LENGTH_SHORT).show()
                            },
                            onOpenPost = { onOpenPost(item.postUrl) }
                        )
                    }

                    if (state.isLoadingMore) {
                        item(key = "wtlive_loading_more") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = WtmColors.TechYellow
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "正在加载更多...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WtmColors.TextSecondary
                                )
                            }
                        }
                    } else if (state.hasMore) {
                        item(key = "wtlive_load_more_btn") {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                TextButton(onClick = onLoadMore) {
                                    Text("加载更多")
                                }
                            }
                        }
                    }
                }
            }
        }

        val downloadingId = state.downloadingItemId
        val showFloatingDownload = downloadingId != null && downloadingId !in visiblePostIds
        if (showFloatingDownload) {
            WtLiveFloatingDownloadBar(
                progress = state.downloadProgress,
                statusText = state.downloadStatusText,
                speedBytesPerSec = state.downloadSpeedBytesPerSec,
                onCancel = onCancelDownload,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
            )
        }

        AnimatedVisibility(
            visible = showBackToTop,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = if (showFloatingDownload) 96.dp else 16.dp)
        ) {
            FilledTonalButton(
                onClick = {
                    coroutineScope.launch { listState.animateScrollToItem(0) }
                },
                modifier = Modifier.height(34.dp),
                shape = ObsidianShapes.ButtonPrimary,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "回到顶部",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1
                )
            }
        }
    }

    val activeDetail = detailItem
    if (activeDetail != null) {
        WtLivePostDetailSheet(
            item = activeDetail,
            isDownloading = state.downloadingItemId == activeDetail.id,
            anyDownloading = state.downloadingItemId != null,
            downloadProgress = state.downloadProgress,
            downloadStatusText = state.downloadStatusText,
            alsoSaveToDownloads = alsoSaveToDownloads,
            onToggleAlsoSaveToDownloads = onToggleAlsoSaveToDownloads,
            onDismiss = { detailItem = null },
            onDownloadAndAdapt = { onDownloadAndAdapt(activeDetail) },
            onSaveToDownloads = { onSaveToDownloads(activeDetail) },
            onCancelDownload = onCancelDownload,
            onCopyLink = {
                clipboardManager.setText(AnnotatedString(activeDetail.downloadUrl))
                Toast.makeText(context, "已复制官方下载直链", Toast.LENGTH_SHORT).show()
            },
            onOpenPost = { onOpenPost(activeDetail.postUrl) },
            onSelectTag = { tag ->
                detailItem = null
                focusManager.clearFocus()
                searchInput = tag
                onSubmitQuery(tag)
            }
        )
    }

    if (showProxyDialog) {
        AlertDialog(
            onDismissRequest = { showProxyDialog = false },
            title = { Text("自定义代理") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "仅用于 WT Live 列表、封面与下载请求。支持 HTTP 或 SOCKS5 代理，留空表示直连。",
                        style = MaterialTheme.typography.bodySmall,
                        color = WtmColors.TextSecondary
                    )
                    OutlinedTextField(
                        value = proxyInput,
                        onValueChange = { proxyInput = it },
                        placeholder = { Text("如 127.0.0.1:7890 或 socks5://127.0.0.1:7891") },
                        singleLine = true,
                        shape = ObsidianShapes.InputField,
                        colors = wtmOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveCustomProxy(proxyInput.trim())
                        showProxyDialog = false
                    },
                    shape = ObsidianShapes.ButtonPrimary
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (customProxy.isNotBlank() || proxyInput.isNotBlank()) {
                        TextButton(
                            onClick = {
                                proxyInput = ""
                                onSaveCustomProxy("")
                                showProxyDialog = false
                            }
                        ) {
                            Text("清空直连")
                        }
                    }
                    TextButton(onClick = { showProxyDialog = false }) {
                        Text("取消")
                    }
                }
            }
        )
    }
}

@Composable
private fun WtLiveFilterControls(
    state: WtLiveUiState,
    searchInput: String,
    searchHistory: List<String>,
    categoryCounts: Map<WtLiveCategory, Int>,
    noImageMode: Boolean,
    hasCustomProxy: Boolean,
    onSearchInputChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onSubmitQuery: (String) -> Unit,
    onSelectSort: (WtLiveSort) -> Unit,
    onSelectCategory: (WtLiveCategory?) -> Unit,
    onToggleNoImageMode: (Boolean) -> Unit,
    onOpenProxyDialog: () -> Unit,
    onRemoveSearchHistory: (String) -> Unit,
    onClearSearchHistory: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchInput,
                onValueChange = onSearchInputChange,
                placeholder = {
                    Text(
                        text = "输入标签关键词，如 anime tank",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (searchInput.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                onSearchInputChange("")
                                focusManager.clearFocus()
                                onSubmitQuery("")
                            }
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "清空搜索")
                        }
                    }
                },
                singleLine = true,
                shape = ObsidianShapes.InputField,
                colors = wtmOutlinedTextFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        focusManager.clearFocus()
                        onSubmitQuery(searchInput)
                    }
                ),
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    focusManager.clearFocus()
                    if (searchInput != state.query) onSubmitQuery(searchInput) else onRefresh()
                },
                enabled = !state.isLoading
            ) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = "刷新列表",
                    tint = WtmColors.TextPrimary
                )
            }
        }

        if (searchHistory.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "最近搜索",
                    style = MaterialTheme.typography.labelSmall,
                    color = WtmColors.TextSecondary
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .consumeHorizontalOverscroll()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    searchHistory.forEach { term ->
                        val selected = state.query.trim().equals(term, ignoreCase = true)
                        FilterChip(
                            selected = selected,
                            onClick = {
                                focusManager.clearFocus()
                                onSearchInputChange(term)
                                onSubmitQuery(term)
                            },
                            label = {
                                Text(
                                    text = term,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "移除 $term",
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { onRemoveSearchHistory(term) }
                                )
                            },
                            colors = wtmFilterChipColors(),
                            border = wtmFilterChipBorder(selected)
                        )
                    }
                }
                TextButton(
                    onClick = onClearSearchHistory,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text("清空", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .consumeHorizontalOverscroll()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QUICK_TAGS.forEach { tag ->
                val selected = state.query.trim().equals(tag, ignoreCase = true)
                FilterChip(
                    selected = selected,
                    onClick = {
                        focusManager.clearFocus()
                        onSearchInputChange(tag)
                        onSubmitQuery(tag)
                    },
                    label = { Text(tag) },
                    colors = wtmFilterChipColors(),
                    border = wtmFilterChipBorder(selected)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .consumeHorizontalOverscroll()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WtLiveSort.entries.forEach { sort ->
                FilterChip(
                    selected = state.sort == sort,
                    onClick = { onSelectSort(sort) },
                    label = { Text(sort.label) },
                    colors = wtmFilterChipColors(),
                    border = wtmFilterChipBorder(state.sort == sort)
                )
            }
            FilterChip(
                selected = noImageMode,
                onClick = { onToggleNoImageMode(!noImageMode) },
                label = { Text("无图模式") },
                colors = wtmFilterChipColors(),
                border = wtmFilterChipBorder(noImageMode)
            )
            FilterChip(
                selected = hasCustomProxy,
                onClick = onOpenProxyDialog,
                label = { Text(if (hasCustomProxy) "已设代理" else "代理") },
                colors = wtmFilterChipColors(),
                border = wtmFilterChipBorder(hasCustomProxy)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .consumeHorizontalOverscroll()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = state.selectedCategory == null,
                onClick = { onSelectCategory(null) },
                label = {
                    val total = state.items.size
                    Text(if (total > 0) "全部 $total" else "全部")
                },
                colors = wtmFilterChipColors(),
                border = wtmFilterChipBorder(state.selectedCategory == null)
            )
            WtLiveCategory.entries.forEach { category ->
                val selected = state.selectedCategory == category
                val count = categoryCounts[category] ?: 0
                FilterChip(
                    selected = selected,
                    onClick = { onSelectCategory(if (selected) null else category) },
                    label = {
                        Text(if (count > 0) "${category.label} $count" else category.label)
                    },
                    colors = wtmFilterChipColors(),
                    border = wtmFilterChipBorder(selected)
                )
            }
        }

        Text(
            text = "分类按文件名与简介自动推断，仅作快速筛选参考；搜索按空格自动补 # 标签。",
            style = MaterialTheme.typography.bodySmall,
            color = WtmColors.TextSecondary
        )
    }
}

@Composable
private fun WtLiveFloatingDownloadBar(
    progress: Float,
    statusText: String,
    speedBytesPerSec: Long,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(
        shape = ObsidianShapes.CardMedium,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val speedText = if (speedBytesPerSec > 0L) {
                    " · ${formatFileSize(speedBytesPerSec)}/s"
                } else {
                    ""
                }
                Text(
                    text = statusText.ifBlank { "正在下载...$speedText" },
                    style = MaterialTheme.typography.bodySmall,
                    color = WtmColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onCancel,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("取消", color = WtmColors.AlertCrimson, style = MaterialTheme.typography.labelSmall)
                }
            }
            if (progress >= 0f) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(ObsidianShapes.Pill),
                    color = WtmColors.TechYellow,
                    trackColor = WtmColors.SurfaceHighlight
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(ObsidianShapes.Pill),
                    color = WtmColors.TechYellow,
                    trackColor = WtmColors.SurfaceHighlight
                )
            }
        }
    }
}

@Composable
private fun WtLiveSoundCard(
    item: WtLiveSoundItem,
    noImageMode: Boolean,
    isDownloading: Boolean,
    anyDownloading: Boolean,
    downloadProgress: Float,
    downloadStatusText: String,
    onOpenDetail: () -> Unit,
    onDownloadAndAdapt: () -> Unit,
    onCancelDownload: () -> Unit,
    onCopyLink: () -> Unit,
    onOpenPost: () -> Unit
) {
    val thumbnailUrl = if (noImageMode) null else item.thumbnailUrl
    val bitmap by produceState<ImageBitmap?>(
        initialValue = thumbnailUrl?.let { WtLiveImageLoader.getCached(it) },
        key1 = thumbnailUrl
    ) {
        if (thumbnailUrl != null && value == null) {
            value = WtLiveImageLoader.load(thumbnailUrl)
        }
    }

    GlassCard(
        shape = ObsidianShapes.CardMedium,
        onClick = onOpenDetail
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (thumbnailUrl != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(ObsidianShapes.ButtonCompact)
                        .background(WtmColors.SurfaceHighlight)
                ) {
                    val loadedBitmap = bitmap
                    if (loadedBitmap != null) {
                        Image(
                            bitmap = loadedBitmap,
                            contentDescription = item.fileName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = item.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = WtmColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildMetaLine(item),
                    style = MaterialTheme.typography.bodySmall,
                    color = WtmColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (item.categories.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .consumeHorizontalOverscroll()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item.categories.forEach { cat ->
                        StatusPill(
                            text = cat.label,
                            color = WtmColors.ElectricCyan
                        )
                    }
                }
            }

            if (item.summary.isNotBlank()) {
                Text(
                    text = item.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = WtmColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isDownloading) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (downloadProgress >= 0f) {
                        LinearProgressIndicator(
                            progress = { downloadProgress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(ObsidianShapes.Pill),
                            color = WtmColors.TechYellow,
                            trackColor = WtmColors.SurfaceHighlight
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(ObsidianShapes.Pill),
                            color = WtmColors.TechYellow,
                            trackColor = WtmColors.SurfaceHighlight
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = downloadStatusText.ifBlank { "正在下载..." },
                            style = MaterialTheme.typography.bodySmall,
                            color = WtmColors.TextSecondary
                        )
                        TextButton(onClick = onCancelDownload) {
                            Text("取消", color = WtmColors.AlertCrimson)
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onDownloadAndAdapt,
                        enabled = !anyDownloading,
                        modifier = Modifier.weight(1f),
                        shape = ObsidianShapes.ButtonPrimary
                    ) {
                        Icon(
                            Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("下载并适配", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onCopyLink,
                        shape = ObsidianShapes.ButtonPrimary,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = "复制链接",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenPost,
                        shape = ObsidianShapes.ButtonPrimary,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("原帖", maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun WtLivePostDetailSheet(
    item: WtLiveSoundItem,
    isDownloading: Boolean,
    anyDownloading: Boolean,
    downloadProgress: Float,
    downloadStatusText: String,
    alsoSaveToDownloads: Boolean,
    onToggleAlsoSaveToDownloads: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onDownloadAndAdapt: () -> Unit,
    onSaveToDownloads: () -> Unit,
    onCancelDownload: () -> Unit,
    onCopyLink: () -> Unit,
    onOpenPost: () -> Unit,
    onSelectTag: (String) -> Unit
) {
    val imageUrls = remember(item.id, item.imageUrls, item.thumbnailUrl) {
        if (item.imageUrls.isNotEmpty()) item.imageUrls
        else listOfNotNull(item.thumbnailUrl)
    }
    var fullscreenImageIndex by remember { mutableStateOf<Int?>(null) }

    NonDraggableBottomSheetDialog(
        onDismissRequest = onDismiss,
        heightFraction = 0.86f
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SheetHeader(
                title = "帖子详情",
                subtitle = item.authorName,
                onClose = onDismiss,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
            )
            HorizontalDivider(color = WtmColors.BorderGlass, thickness = 0.5.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (imageUrls.size > 1) {
                    val pagerState = rememberPagerState(pageCount = { imageUrls.size })
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(ObsidianShapes.ButtonCompact)
                            .background(WtmColors.SurfaceHighlight)
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize()
                        ) { pageIndex ->
                            WtLiveRemoteImage(
                                url = imageUrls[pageIndex],
                                contentDescription = "${item.fileName} 预览图 ${pageIndex + 1}",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable { fullscreenImageIndex = pageIndex }
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                                .clip(ObsidianShapes.Pill)
                                .background(Color.Black.copy(alpha = 0.62f))
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "${pagerState.currentPage + 1} / ${imageUrls.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                } else if (imageUrls.size == 1) {
                    WtLiveRemoteImage(
                        url = imageUrls.first(),
                        contentDescription = item.fileName,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(ObsidianShapes.ButtonCompact)
                            .background(WtmColors.SurfaceHighlight)
                            .clickable { fullscreenImageIndex = 0 }
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = item.fileName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = WtmColors.TextPrimary
                    )
                    val dateText = formatEpochDate(item.createdEpochSec)
                    Text(
                        text = if (dateText.isNotEmpty()) "${item.authorName} · $dateText" else item.authorName,
                        style = MaterialTheme.typography.bodySmall,
                        color = WtmColors.TextSecondary
                    )
                }

                if (item.categories.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item.categories.forEach { cat ->
                            StatusPill(
                                text = cat.label,
                                color = WtmColors.ElectricCyan
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ObsidianShapes.ButtonCompact)
                        .background(WtmColors.SurfaceHighlight)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    DetailStatCell(
                        label = "大小",
                        value = if (item.fileSizeBytes > 0L) formatFileSize(item.fileSizeBytes) else "未知"
                    )
                    DetailStatCell(label = "浏览", value = formatCompactCount(item.views))
                    DetailStatCell(label = "下载", value = formatCompactCount(item.downloads))
                    DetailStatCell(label = "点赞", value = formatCompactCount(item.likes))
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "简介",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = WtmColors.TextPrimary
                    )
                    val descriptionText = item.fullDescription.ifBlank { item.summary }
                    Text(
                        text = descriptionText.ifBlank { "作者未填写文字简介" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (descriptionText.isBlank()) WtmColors.TextSecondary else WtmColors.TextPrimary
                    )
                }

                if (item.tags.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "原帖标签（点击搜同款）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = WtmColors.TextPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item.tags.forEach { tag ->
                                Box(
                                    modifier = Modifier
                                        .clip(ObsidianShapes.Pill)
                                        .background(WtmColors.SurfaceHighlight)
                                        .clickable { onSelectTag(tag) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = tag,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = WtmColors.ElectricCyan
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = WtmColors.BorderGlass, thickness = 0.5.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isDownloading) {
                    if (downloadProgress >= 0f) {
                        LinearProgressIndicator(
                            progress = { downloadProgress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(ObsidianShapes.Pill),
                            color = WtmColors.TechYellow,
                            trackColor = WtmColors.SurfaceHighlight
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(ObsidianShapes.Pill),
                            color = WtmColors.TechYellow,
                            trackColor = WtmColors.SurfaceHighlight
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = downloadStatusText.ifBlank { "正在下载..." },
                            style = MaterialTheme.typography.bodySmall,
                            color = WtmColors.TextSecondary
                        )
                        TextButton(onClick = onCancelDownload) {
                            Text("取消", color = WtmColors.AlertCrimson)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ObsidianShapes.ButtonCompact)
                            .clickable { onToggleAlsoSaveToDownloads(!alsoSaveToDownloads) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = alsoSaveToDownloads,
                            onCheckedChange = onToggleAlsoSaveToDownloads
                        )
                        Text(
                            text = "下载并导入时同时保存到下载目录",
                            style = MaterialTheme.typography.bodySmall,
                            color = WtmColors.TextSecondary,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                    Button(
                        onClick = onDownloadAndAdapt,
                        enabled = !anyDownloading,
                        modifier = Modifier.fillMaxWidth(),
                        shape = ObsidianShapes.ButtonPrimary
                    ) {
                        Icon(
                            Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("下载并导入", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onSaveToDownloads,
                        enabled = !anyDownloading,
                        modifier = Modifier.fillMaxWidth(),
                        shape = ObsidianShapes.ButtonPrimary
                    ) {
                        Icon(
                            Icons.Rounded.SaveAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("保存到下载目录", maxLines = 1)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCopyLink,
                            modifier = Modifier.weight(1f),
                            shape = ObsidianShapes.ButtonPrimary
                        ) {
                            Icon(
                                Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("复制直链", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onOpenPost,
                            modifier = Modifier.weight(1f),
                            shape = ObsidianShapes.ButtonPrimary
                        ) {
                            Icon(
                                Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("浏览器打开原帖", maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    val previewIdx = fullscreenImageIndex
    if (previewIdx != null && imageUrls.isNotEmpty()) {
        val safeIdx = previewIdx.coerceIn(0, imageUrls.lastIndex)
        Dialog(
            onDismissRequest = { fullscreenImageIndex = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            val pagerState = rememberPagerState(
                initialPage = safeIdx,
                pageCount = { imageUrls.size }
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { pageIndex ->
                    WtLiveRemoteImage(
                        url = imageUrls[pageIndex],
                        contentDescription = "${item.fileName} 预览图 ${pageIndex + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { fullscreenImageIndex = null }
                    )
                }
                IconButton(
                    onClick = { fullscreenImageIndex = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭大图预览",
                        tint = Color.White
                    )
                }
                if (imageUrls.size > 1) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 20.dp)
                            .clip(ObsidianShapes.Pill)
                            .background(Color.Black.copy(alpha = 0.62f))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${imageUrls.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WtLiveRemoteImage(
    url: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val cachedBitmap = remember(url) { WtLiveImageLoader.getCached(url) }
    var imageState by remember(url) {
        mutableStateOf<WtLiveRemoteImageState>(
            if (cachedBitmap != null) {
                WtLiveRemoteImageState.Loaded(cachedBitmap)
            } else {
                WtLiveRemoteImageState.Loading
            }
        )
    }
    LaunchedEffect(url) {
        if (imageState !is WtLiveRemoteImageState.Loaded) {
            val loaded = try {
                WtLiveImageLoader.load(url)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }
            imageState = if (loaded != null) {
                WtLiveRemoteImageState.Loaded(loaded)
            } else {
                WtLiveRemoteImageState.Failed
            }
        }
    }
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        when (val state = imageState) {
            is WtLiveRemoteImageState.Loaded -> Image(
                bitmap = state.bitmap,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize()
            )
            WtLiveRemoteImageState.Failed -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.BrokenImage,
                    contentDescription = "图片加载失败",
                    tint = WtmColors.TextMuted,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = "预览图加载失败",
                    style = MaterialTheme.typography.labelSmall,
                    color = WtmColors.TextSecondary
                )
            }
            WtLiveRemoteImageState.Loading -> CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = WtmColors.TextSecondary
            )
        }
    }
}

private sealed interface WtLiveRemoteImageState {
    data object Loading : WtLiveRemoteImageState
    data class Loaded(val bitmap: ImageBitmap) : WtLiveRemoteImageState
    data object Failed : WtLiveRemoteImageState
}

@Composable
private fun DetailStatCell(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = WtmColors.TextPrimary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = WtmColors.TextSecondary
        )
    }
}

private val QUICK_TAGS = listOf("#tank", "#aircraft", "#rwr", "#naval", "#crew", "#chinese", "#anime")

private val WT_LIVE_DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US).withZone(ZoneId.systemDefault())

private fun formatEpochDate(epochSec: Long): String {
    if (epochSec <= 0L) return ""
    return runCatching {
        WT_LIVE_DATE_FORMATTER.format(Instant.ofEpochSecond(epochSec))
    }.getOrDefault("")
}

private fun buildMetaLine(item: WtLiveSoundItem): String {
    val sizeText = if (item.fileSizeBytes > 0L) formatFileSize(item.fileSizeBytes) else "未知大小"
    val dlText = formatCompactCount(item.downloads)
    val likeText = formatCompactCount(item.likes)
    return "${item.authorName} · $dlText 下载 · $likeText 赞 · $sizeText"
}

private fun formatCompactCount(value: Int): String {
    return if (value >= 1000) {
        String.format(Locale.US, "%.1fk", value / 1000f)
    } else {
        value.toString()
    }
}
