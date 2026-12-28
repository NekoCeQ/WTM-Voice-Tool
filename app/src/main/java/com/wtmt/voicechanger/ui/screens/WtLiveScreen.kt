package com.wtmt.voicechanger.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.wtmt.voicechanger.network.WtLiveCategory
import com.wtmt.voicechanger.network.WtLiveImageLoader
import com.wtmt.voicechanger.network.WtLiveSoundItem
import com.wtmt.voicechanger.network.WtLiveSort
import com.wtmt.voicechanger.ui.WtLiveUiState
import com.wtmt.voicechanger.ui.components.EmptyStateCard
import com.wtmt.voicechanger.ui.components.GlassCard
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.consumeHorizontalOverscroll
import com.wtmt.voicechanger.ui.components.formatFileSize
import com.wtmt.voicechanger.ui.components.wtmFilterChipBorder
import com.wtmt.voicechanger.ui.components.wtmFilterChipColors
import com.wtmt.voicechanger.ui.components.wtmOutlinedTextFieldColors
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.Locale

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
    onCancelDownload: () -> Unit,
    onOpenPost: (String) -> Unit,
    topContentPadding: Dp = 0.dp,
    isPageActive: Boolean = true,
    topBarCollapsePx: Float = 0f,
    onTopScrollOffsetChanged: (Float) -> Unit = {}
) {
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    var searchInput by remember(state.query) { mutableStateOf(state.query) }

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
                            text = "1. 部分网络环境访问 WT Live 可能较慢或需要代理。\n2. 仅支持直接解压适配 ZIP 包；如遇 RAR/7z 请点「查看原帖」用浏览器下载后解压再导入。\n3. 适配生成的语音包仅供个人本地学习与测试。",
                            style = MaterialTheme.typography.bodySmall,
                            color = WtmColors.TextSecondary
                        )
                    }
                }
            }
        }
        return
    }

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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchInput,
                        onValueChange = { searchInput = it },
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
                                        searchInput = ""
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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .consumeHorizontalOverscroll()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QUICK_TAGS.forEach { tag ->
                        FilterChip(
                            selected = state.query.trim().equals(tag, ignoreCase = true),
                            onClick = {
                                focusManager.clearFocus()
                                searchInput = tag
                                onSubmitQuery(tag)
                            },
                            label = { Text(tag) },
                            colors = wtmFilterChipColors(),
                            border = wtmFilterChipBorder(state.query.trim().equals(tag, ignoreCase = true))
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
                        label = { Text("全部") },
                        colors = wtmFilterChipColors(),
                        border = wtmFilterChipBorder(state.selectedCategory == null)
                    )
                    WtLiveCategory.entries.forEach { category ->
                        val selected = state.selectedCategory == category
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectCategory(if (selected) null else category) },
                            label = { Text(category.label) },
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

        if (state.isLoading && state.items.isEmpty()) {
            item(key = "wtlive_loading") {
                GlassCard(shape = ObsidianShapes.CardMedium) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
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
                            text = "正在加载 WT Live 音效列表...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = WtmColors.TextSecondary
                        )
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
            item(key = "wtlive_empty") {
                EmptyStateCard(
                    icon = Icons.Rounded.Search,
                    title = if (state.selectedCategory != null && state.items.isNotEmpty()) {
                        "当前分类暂无已加载条目"
                    } else {
                        "未找到匹配的音效资源"
                    },
                    subtitle = if (state.selectedCategory != null && state.items.isNotEmpty()) {
                        "可以切换回「全部」查看全部结果，或点击下方加载更多。"
                    } else {
                        "请尝试更换英文标签关键词，或清空搜索查看全部。"
                    },
                    actionLabel = if (state.selectedCategory != null && state.hasMore) "加载更多" else "重置筛选",
                    primaryAction = false,
                    onActionClick = {
                        if (state.selectedCategory != null && state.hasMore) {
                            onLoadMore()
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
                    isDownloading = state.downloadingItemId == item.id,
                    anyDownloading = state.downloadingItemId != null,
                    downloadProgress = state.downloadProgress,
                    downloadStatusText = state.downloadStatusText,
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

@Composable
private fun WtLiveSoundCard(
    item: WtLiveSoundItem,
    isDownloading: Boolean,
    anyDownloading: Boolean,
    downloadProgress: Float,
    downloadStatusText: String,
    onDownloadAndAdapt: () -> Unit,
    onCancelDownload: () -> Unit,
    onCopyLink: () -> Unit,
    onOpenPost: () -> Unit
) {
    val thumbnailUrl = item.thumbnailUrl
    val bitmap by produceState<ImageBitmap?>(
        initialValue = thumbnailUrl?.let { WtLiveImageLoader.getCached(it) },
        key1 = thumbnailUrl
    ) {
        if (thumbnailUrl != null && value == null) {
            value = WtLiveImageLoader.load(thumbnailUrl)
        }
    }

    GlassCard(shape = ObsidianShapes.CardMedium) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!,
                    contentDescription = item.fileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(ObsidianShapes.ButtonCompact)
                        .background(WtmColors.SurfaceHighlight)
                )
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

private val QUICK_TAGS = listOf("#tank", "#aircraft", "#rwr", "#naval", "#crew", "#chinese", "#anime")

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
