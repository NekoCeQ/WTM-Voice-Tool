package com.wtmt.voicechanger.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wtmt.voicechanger.adapter.PcVoicePackAdapter
import com.wtmt.voicechanger.data.AppConfig
import com.wtmt.voicechanger.data.BackupManifest
import com.wtmt.voicechanger.data.PackContentDetector
import com.wtmt.voicechanger.data.PackSourceType
import com.wtmt.voicechanger.data.VoicePack
import com.wtmt.voicechanger.data.VoicePackFile
import com.wtmt.voicechanger.fmod.NativeAudioBridge
import com.wtmt.voicechanger.fmod.VolumeBoostPreset
import com.wtmt.voicechanger.service.HotSwapStage
import com.wtmt.voicechanger.service.HotSwapStatus
import com.wtmt.voicechanger.storage.GameFileEntry
import com.wtmt.voicechanger.storage.StorageOverview
import com.wtmt.voicechanger.ui.SmartZipPrompt
import com.wtmt.voicechanger.ui.components.EmptyStateCard
import com.wtmt.voicechanger.ui.components.LocalSpotlightRegistry
import com.wtmt.voicechanger.ui.components.NonDraggableBottomSheetDialog
import com.wtmt.voicechanger.ui.components.GlassCard
import com.wtmt.voicechanger.ui.components.ObsidianGradientButton
import com.wtmt.voicechanger.ui.components.PackCategoryIndicatorRow
import com.wtmt.voicechanger.ui.components.PulsingStatusDot
import com.wtmt.voicechanger.ui.components.SectionHeader
import com.wtmt.voicechanger.ui.components.SheetActionRow
import com.wtmt.voicechanger.ui.components.SheetHeader
import com.wtmt.voicechanger.ui.components.SpotlightTarget
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.consumeHorizontalOverscroll
import com.wtmt.voicechanger.ui.components.formatFileSize
import com.wtmt.voicechanger.ui.components.sheetInnerCardColor
import com.wtmt.voicechanger.ui.components.spotlightTarget
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import com.wtmt.voicechanger.ui.components.wtmFilterChipBorder
import com.wtmt.voicechanger.ui.components.wtmFilterChipColors
import com.wtmt.voicechanger.ui.components.wtmOutlinedTextFieldColors
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import com.wtmt.voicechanger.ui.theme.WtmTextStyles
import com.wtmt.voicechanger.util.AppIntegrityReport

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VolumeBoostBottomSheet(
    pack: VoicePack,
    installedSoundPaths: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (preset: VolumeBoostPreset, overwriteExisting: Boolean, newPackName: String?, selectedFiles: Set<String>, suppressNoise: Boolean) -> Unit
) {
    val presets = remember {
        listOf(
            VolumeBoostPreset.AUTO_BALANCE,
            VolumeBoostPreset.BOOST_3DB,
            VolumeBoostPreset.BOOST_6DB,
            VolumeBoostPreset.BOOST_9DB,
            VolumeBoostPreset.BOOST_12DB,
            VolumeBoostPreset.BOOST_15DB,
            VolumeBoostPreset.BOOST_18DB,
            VolumeBoostPreset.BOOST_21DB
        )
    }
    fun isFileInSoundDir(pf: VoicePackFile): Boolean {
        if (installedSoundPaths.isEmpty()) return false
        val rel = pf.relativePath.replace('\\', '/').trimStart('/').lowercase()
        val fileName = rel.substringAfterLast('/')
        return rel in installedSoundPaths || fileName in installedSoundPaths
    }

    val sortedFiles = remember(pack.id, pack.files, installedSoundPaths) {
        pack.files.sortedWith(
            compareByDescending<VoicePackFile> { isFileInSoundDir(it) }
                .thenByDescending { it.size }
                .thenBy { it.relativePath.lowercase() }
        )
    }
    val inSoundFiles = remember(sortedFiles, installedSoundPaths) {
        sortedFiles.filter { isFileInSoundDir(it) }.map { it.relativePath }.toSet()
    }
    val zhFiles = remember(sortedFiles) {
        sortedFiles.filter {
            val low = it.relativePath.lowercase()
            low.contains("_zh.") || low.contains("_zh_") || low.contains("_cn.")
        }.map { it.relativePath }.toSet()
    }

    var selectedPreset by remember { mutableStateOf(VolumeBoostPreset.AUTO_BALANCE) }
    var suppressNoise by remember { mutableStateOf(true) }
    var overwriteExisting by remember { mutableStateOf(false) }
    var selectedRelPaths by remember(pack.id, installedSoundPaths) {
        mutableStateOf(
            if (inSoundFiles.isNotEmpty()) inSoundFiles
            else sortedFiles.map { it.relativePath }.toSet()
        )
    }
    var isNameEditedManually by remember(pack.id) { mutableStateOf(false) }
    var customNewName by remember(pack.id) {
        mutableStateOf("${pack.name} (${VolumeBoostPreset.AUTO_BALANCE.shortLabel})")
    }

    val selectedBytes = remember(sortedFiles, selectedRelPaths) {
        sortedFiles.filter { it.relativePath in selectedRelPaths }.sumOf { it.size }
    }
    val nativeReady = remember { NativeAudioBridge.isAvailable }
    val selectedVorbisBytes = remember(sortedFiles, selectedRelPaths) {
        sortedFiles
            .filter { it.relativePath in selectedRelPaths && it.fmodSummary.contains("Vorbis", ignoreCase = true) }
            .sumOf { it.size }
    }
    val selectedNonVorbisBytes = (selectedBytes - selectedVorbisBytes).coerceAtLeast(0L)
    val unselectedBytes = (pack.totalSize - selectedBytes).coerceAtLeast(0L)
    val estimatedOutBytes = unselectedBytes + selectedNonVorbisBytes + selectedVorbisBytes * 3L

    NonDraggableBottomSheetDialog(
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SheetHeader(
                title = "语音包音量增强",
                subtitle = pack.name,
                icon = Icons.Rounded.VolumeUp,
                iconTint = WtmColors.TextSecondary,
                trailing = if (nativeReady) {
                    { StatusPill(text = "原生加速", color = WtmColors.SignalGreen) }
                } else null,
                onClose = onDismiss
            )

            HorizontalDivider(color = WtmColors.BorderSubtle)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "preset_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "选择增强档位",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WtmColors.TextPrimary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .consumeHorizontalOverscroll()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            presets.forEach { preset ->
                                FilterChip(
                                    selected = selectedPreset == preset,
                                    onClick = {
                                        selectedPreset = preset
                                        if (!isNameEditedManually) {
                                            customNewName = "${pack.name} (${preset.shortLabel})"
                                        }
                                    },
                                    shape = ObsidianShapes.Pill,
                                    colors = wtmFilterChipColors(inSheetOrCard = true),
                                    border = wtmFilterChipBorder(selected = selectedPreset == preset),
                                    label = {
                                        Text(
                                            text = if (preset == VolumeBoostPreset.AUTO_BALANCE) "智能均衡 (推荐)" else preset.shortLabel,
                                            fontSize = 12.sp
                                        )
                                    }
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ObsidianShapes.ButtonCompact)
                                .background(sheetInnerCardColor())
                                .border(0.75.dp, WtmColors.BorderSubtle, ObsidianShapes.ButtonCompact)
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = selectedPreset.description,
                                fontSize = 11.5.sp,
                                lineHeight = 16.5.sp,
                                color = WtmColors.TextSecondary
                            )
                        }
                    }
                }

                item(key = "suppress_noise_toggle") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ObsidianShapes.ButtonCompact)
                            .background(sheetInnerCardColor())
                            .border(0.75.dp, WtmColors.BorderSubtle, ObsidianShapes.ButtonCompact)
                            .clickable { suppressNoise = !suppressNoise }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "抑制底噪（推荐）",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.TextPrimary
                            )
                            Text(
                                text = "增强音量时自动压低说话间隙的电流声与白噪，不影响正常人声",
                                fontSize = 11.sp,
                                lineHeight = 15.5.sp,
                                color = WtmColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = suppressNoise,
                            onCheckedChange = { suppressNoise = it },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = WtmColors.TechYellow
                            )
                        )
                    }
                }

                item(key = "file_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "选择增强文件 (${selectedRelPaths.size}/${sortedFiles.size} · ${formatFileSize(selectedBytes)})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 6.dp)
                            )
                            if (installedSoundPaths.isNotEmpty() && inSoundFiles.isNotEmpty()) {
                                StatusPill(
                                    text = "sound 已有 ${inSoundFiles.size} 个",
                                    color = WtmColors.SignalGreen
                                )
                            }
                        }

                        if (sortedFiles.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .consumeHorizontalOverscroll()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (inSoundFiles.isNotEmpty() && inSoundFiles.size < sortedFiles.size) {
                                    FilterChip(
                                        selected = selectedRelPaths == inSoundFiles,
                                        onClick = { selectedRelPaths = inSoundFiles },
                                        shape = ObsidianShapes.Pill,
                                        colors = wtmFilterChipColors(inSheetOrCard = true),
                                        border = wtmFilterChipBorder(selected = selectedRelPaths == inSoundFiles),
                                        label = { Text("仅选 sound 已有 (${inSoundFiles.size})", fontSize = 11.5.sp) }
                                    )
                                }
                                if (zhFiles.isNotEmpty() && zhFiles.size < sortedFiles.size) {
                                    FilterChip(
                                        selected = selectedRelPaths == zhFiles,
                                        onClick = { selectedRelPaths = zhFiles },
                                        shape = ObsidianShapes.Pill,
                                        colors = wtmFilterChipColors(inSheetOrCard = true),
                                        border = wtmFilterChipBorder(selected = selectedRelPaths == zhFiles),
                                        label = { Text("仅选中文 (_zh)", fontSize = 11.5.sp) }
                                    )
                                }
                                val allSet = sortedFiles.map { it.relativePath }.toSet()
                                FilterChip(
                                    selected = selectedRelPaths.size == sortedFiles.size,
                                    onClick = {
                                        selectedRelPaths = if (selectedRelPaths.size == sortedFiles.size) emptySet() else allSet
                                    },
                                    shape = ObsidianShapes.Pill,
                                    colors = wtmFilterChipColors(inSheetOrCard = true),
                                    border = wtmFilterChipBorder(selected = selectedRelPaths.size == sortedFiles.size),
                                    label = {
                                        Text(
                                            text = if (selectedRelPaths.size == sortedFiles.size) "取消全选" else "全选 (${sortedFiles.size})",
                                            fontSize = 11.5.sp
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                itemsIndexed(sortedFiles, key = { _, pf -> pf.relativePath }) { _, pf ->
                    val checked = pf.relativePath in selectedRelPaths
                    val existsInSound = isFileInSoundDir(pf)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ObsidianShapes.ButtonCompact)
                            .background(WtmColors.BgDark)
                            .border(
                                width = 0.75.dp,
                                color = if (checked) WtmColors.TechYellow.copy(alpha = 0.42f) else WtmColors.BorderSubtle,
                                shape = ObsidianShapes.ButtonCompact
                            )
                            .clickable {
                                selectedRelPaths = if (checked) {
                                    selectedRelPaths - pf.relativePath
                                } else {
                                    selectedRelPaths + pf.relativePath
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (checked) WtmColors.TechYellow else WtmColors.TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = pf.relativePath.substringAfterLast('/'),
                                fontSize = 12.sp,
                                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (checked) WtmColors.TextPrimary else WtmColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatFileSize(pf.size),
                                fontSize = 10.5.sp,
                                color = WtmColors.TextMuted
                            )
                        }
                        when {
                            existsInSound -> StatusPill(text = "已在 sound 目录", color = WtmColors.SignalGreen)
                            installedSoundPaths.isNotEmpty() -> StatusPill(text = "sound 无此文件", color = WtmColors.TextMuted)
                            else -> StatusPill(text = "未扫描目录", color = WtmColors.TextMuted)
                        }
                    }
                }

                item(key = "file_hint") {
                    Text(
                        text = when {
                            installedSoundPaths.isEmpty() ->
                                "提示：尚未读取游戏 sound 目录；授权权限后将自动标注 sound 文件夹已有的 .bank 文件。未勾选文件将原样保留。"
                            inSoundFiles.isNotEmpty() ->
                                "提示：绿色标注为手机游戏 sound 文件夹已有文件（已优先默认勾选），只处理需要的文件可大幅缩短耗时；未勾选文件将原样保留。"
                            else ->
                                "提示：当前游戏 sound 文件夹未发现同名文件，请手动勾选需要增强的 .bank 文件；未勾选文件将原样保留。"
                        },
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                        color = WtmColors.TextMuted
                    )
                }

                item(key = "save_mode") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "保存方式",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WtmColors.TextPrimary
                        )
                        SaveModeOptionRow(
                            selected = !overwriteExisting,
                            title = "另存为新语音包（推荐）",
                            subtitle = "保留原始语音包，生成一份增强后的新包方便对比试听",
                            onClick = { overwriteExisting = false }
                        )
                        SaveModeOptionRow(
                            selected = overwriteExisting,
                            title = "直接覆盖当前语音包",
                            subtitle = "原地替换当前语音包内的音频文件，节省存储空间",
                            onClick = { overwriteExisting = true }
                        )
                    }
                }

                if (!overwriteExisting) {
                    item(key = "new_name_input") {
                        OutlinedTextField(
                            value = customNewName,
                            onValueChange = {
                                isNameEditedManually = true
                                customNewName = it
                            },
                            label = { Text("新语音包名称") },
                            singleLine = true,
                            shape = ObsidianShapes.InputField,
                            colors = wtmOutlinedTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (selectedVorbisBytes > 0L) {
                    item(key = "vorbis_size_hint") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ObsidianShapes.ButtonCompact)
                                .background(WtmColors.BgDark)
                                .border(0.75.dp, WtmColors.BorderSubtle, ObsidianShapes.ButtonCompact)
                                .padding(horizontal = 11.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "体积提示：勾选文件含 Vorbis 高压缩音频，增强后转为 FADPCM 编码体积约增至 3 倍（预计总包约 ${formatFileSize(estimatedOutBytes)}），建议仅勾选手游 sound 目录已有文件。",
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = WtmColors.TextSecondary
                            )
                        }
                    }
                }

                item(key = "engine_note") {
                    Text(
                        text = if (nativeReady) {
                            "引擎：原生 C/C++ 多核音频加速已启用，重编码为手游原生 FADPCM 并自带软限幅防破音。"
                        } else {
                            "说明：将使用多核并行解码并重编码为手游原生 FADPCM 格式，内建软限幅器防止爆音。"
                        },
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = WtmColors.TextMuted
                    )
                }
            }

            HorizontalDivider(color = WtmColors.BorderSubtle)

            ObsidianGradientButton(
                text = when {
                    selectedRelPaths.isEmpty() -> "请至少勾选 1 个文件"
                    overwriteExisting -> "增强 ${selectedRelPaths.size} 个文件并覆盖原包"
                    else -> "增强 ${selectedRelPaths.size} 个文件并另存为新包"
                },
                icon = Icons.Rounded.VolumeUp,
                enabled = selectedRelPaths.isNotEmpty(),
                onClick = {
                    onConfirm(
                        selectedPreset,
                        overwriteExisting,
                        if (overwriteExisting) null else customNewName.trim(),
                        selectedRelPaths,
                        suppressNoise
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
internal fun SaveModeOptionRow(
    selected: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ObsidianShapes.ButtonCompact)
            .background(if (selected) WtmColors.TechYellow.copy(alpha = 0.12f) else WtmColors.BgDark)
            .border(
                width = if (selected) 1.dp else 0.75.dp,
                color = if (selected) WtmColors.TechYellow.copy(alpha = 0.55f) else WtmColors.BorderSubtle,
                shape = ObsidianShapes.ButtonCompact
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) WtmColors.TechYellow else WtmColors.TextMuted,
            modifier = Modifier.size(19.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = WtmColors.TextPrimary
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                lineHeight = 15.5.sp,
                color = WtmColors.TextSecondary
            )
        }
    }
}

@Composable
internal fun UnofficialBuildNoticeCard(
    report: AppIntegrityReport,
    onOpenOfficialRepo: () -> Unit,
    onDismissSession: () -> Unit,
    onDismissForever: () -> Unit
) {
    GlassCard(
        borderColor = WtmColors.AlertCrimson.copy(alpha = 0.50f),
        containerColor = WtmColors.SurfaceElevated,
        shape = ObsidianShapes.CardMedium
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = WtmColors.AlertCrimson,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "非官方签名构建提醒",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WtmColors.AlertCrimson,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(text = "可关闭", color = WtmColors.TextMuted)
            }
            Text(
                text = "当前安装包未匹配官方发布签名（${report.reasons.joinToString("；")}）。如为自行编译请忽略；若从第三方渠道获取，请警惕改名搬运或付费倒卖，原开源项目为 WTMVoiceTool（作者 NekoCeQ，GNU GPL-3.0 免费开源）。",
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
                color = WtmColors.TextSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpenOfficialRepo,
                    shape = ObsidianShapes.Pill,
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("官方 GitHub", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = onDismissSession,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("本次关闭", fontSize = 11.5.sp, color = WtmColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TextButton(
                    onClick = onDismissForever,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("永久关闭", fontSize = 11.5.sp, color = WtmColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
internal fun QuickStartChecklistCard(
    storageReady: Boolean,
    storageLabel: String?,
    overlayReady: Boolean,
    hasPacks: Boolean,
    onOpenSettings: () -> Unit,
    onRequestOverlay: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenGuide: () -> Unit,
    onDismiss: () -> Unit
) {
    val doneCount = listOf(storageReady, overlayReady, hasPacks).count { it }
    var expanded by remember { mutableStateOf(doneCount < 3) }

    GlassCard(
        borderColor = WtmColors.BorderSubtle,
        containerColor = WtmColors.SurfaceElevated,
        shape = ObsidianShapes.CardMedium
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact header bar (tap to expand details)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ObsidianShapes.ButtonCompact)
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "快速配置",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WtmColors.TextPrimary
                    )
                    StatusPill(text = "$doneCount / 3", color = WtmColors.TextSecondary)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (expanded) "收起" else "详情",
                        fontSize = 11.5.sp,
                        color = WtmColors.TextSecondary
                    )
                    val checklistArrowRotation by animateFloatAsState(
                        targetValue = if (expanded) 180f else 0f,
                        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                        label = "checklist_arrow_rot"
                    )
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = WtmColors.TextSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { rotationZ = checklistArrowRotation }
                    )
                }
            }

            // Compact 1-row status chips (tap any unfinished chip to jump straight there)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickStatusChip(
                    label = if (storageReady) (storageLabel ?: "权限") else "权限不可用",
                    done = storageReady,
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f)
                )
                QuickStatusChip(
                    label = "悬浮窗",
                    done = overlayReady,
                    onClick = onRequestOverlay,
                    modifier = Modifier.weight(1f)
                )
                QuickStatusChip(
                    label = "语音包",
                    done = hasPacks,
                    onClick = onOpenImport,
                    modifier = Modifier.weight(1f)
                )
            }

            // Expandable 3-step detail checklist
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = WtmColors.BorderSubtle)
                    ChecklistStepRow(
                        title = "1. 授予目录读写权限",
                        subtitle = if (storageReady) "${storageLabel ?: "权限"} 已就绪" else "去设置开启 Shizuku、内置无线 ADB 或 Root",
                        done = storageReady,
                        actionText = "去授权",
                        onClick = onOpenSettings
                    )
                    HorizontalDivider(color = WtmColors.BorderSubtle)
                    ChecklistStepRow(
                        title = "2. 开启悬浮窗权限",
                        subtitle = if (overlayReady) "已就绪，进入游戏主大厅后一键替换" else "用于游戏大厅内显示边缘「替换语音」按钮",
                        done = overlayReady,
                        actionText = "去开启",
                        onClick = onRequestOverlay
                    )
                    HorizontalDivider(color = WtmColors.BorderSubtle)
                    ChecklistStepRow(
                        title = "3. 导入或转换语音包",
                        subtitle = if (hasPacks) "语音包已就绪，点击上方安全启动即可使用" else "支持手游包导入与 PC 端游语音包无损移植",
                        done = hasPacks,
                        actionText = "去导入",
                        onClick = onOpenImport
                    )
                    HorizontalDivider(color = WtmColors.BorderSubtle)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ObsidianShapes.ButtonCompact)
                            .background(WtmColors.SignalGreen.copy(alpha = 0.08f))
                            .border(0.75.dp, WtmColors.SignalGreen.copy(alpha = 0.28f), ObsidianShapes.ButtonCompact)
                            .clickable(onClick = onOpenGuide)
                            .padding(horizontal = 11.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "开始使用：进大厅再点悬浮窗替换",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.SignalGreen
                            )
                            Text(
                                text = "配完上面 3 项后点「安全启动」→ 等进入车库主大厅 → 点边缘「替换语音」变绿即生效",
                                fontSize = 11.sp,
                                lineHeight = 15.5.sp,
                                color = WtmColors.TextSecondary
                            )
                        }
                        Text(
                            text = "看指引",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WtmColors.SignalGreen
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onOpenGuide,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Icon(
                                Icons.Rounded.HelpOutline,
                                contentDescription = null,
                                tint = WtmColors.TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("完整指南", fontSize = 11.5.sp, color = WtmColors.TextSecondary)
                        }
                        TextButton(
                            onClick = onDismiss,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("不再显示", fontSize = 11.5.sp, color = WtmColors.TextMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun QuickStatusChip(
    label: String,
    done: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (done) WtmColors.SignalGreen else WtmColors.TechYellow
    Row(
        modifier = modifier
            .clip(ObsidianShapes.Pill)
            .background(accent.copy(alpha = if (done) 0.12f else 0.14f))
            .border(0.75.dp, accent.copy(alpha = if (done) 0.32f else 0.42f), ObsidianShapes.Pill)
            .clickable(enabled = !done, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(13.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (done) WtmColors.SignalGreen else WtmColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun ChecklistStepRow(
    title: String,
    subtitle: String,
    done: Boolean,
    actionText: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ObsidianShapes.ButtonCompact)
            .clickable(enabled = !done, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (done) WtmColors.SignalGreen else WtmColors.TechYellow,
            modifier = Modifier.size(19.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (done) WtmColors.TextSecondary else WtmColors.TextPrimary
            )
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                color = if (done) WtmColors.SignalGreen else WtmColors.TextSecondary
            )
        }
        if (!done) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = actionText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WtmColors.TechYellow
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = WtmColors.TechYellow,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
internal fun FirstLaunchStepLine(
    step: String,
    title: String,
    detail: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(WtmColors.SurfaceHighlight),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = step,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = WtmColors.TextSecondary
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = WtmColors.TextPrimary
            )
            Text(
                text = detail,
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
                color = WtmColors.TextSecondary
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CorruptedBankBottomSheet(
    title: String,
    description: String,
    advice: String,
    primaryButtonText: String,
    secondaryButtonText: String?,
    onDismiss: () -> Unit,
    onPrimaryClick: () -> Unit,
    onSecondaryClick: (() -> Unit)?
) {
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = WtmColors.AlertCrimson
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = WtmColors.AlertCrimson
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = WtmColors.TextPrimary,
                lineHeight = 19.sp
            )
            Text(
                text = advice,
                style = MaterialTheme.typography.bodySmall,
                color = WtmColors.TextSecondary,
                lineHeight = 19.sp
            )
            ObsidianGradientButton(
                text = primaryButtonText,
                icon = Icons.Rounded.AutoFixHigh,
                onClick = onPrimaryClick,
                modifier = Modifier.fillMaxWidth()
            )
            if (secondaryButtonText != null && onSecondaryClick != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onSecondaryClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = ObsidianShapes.ButtonPrimary
                    ) {
                        Text(secondaryButtonText, color = WtmColors.AlertCrimson, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = ObsidianShapes.ButtonPrimary
                    ) {
                        Text("取消", fontWeight = FontWeight.SemiBold)
                    }
                }
            } else {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = ObsidianShapes.ButtonPrimary
                ) {
                    Text("暂不处理", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
