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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtmt.voicechanger.adapter.BankMappingItem
import com.wtmt.voicechanger.adapter.LanguageTarget
import com.wtmt.voicechanger.adapter.MatchConfidence
import com.wtmt.voicechanger.adapter.PcAdaptSession
import com.wtmt.voicechanger.ui.components.SectionHeader
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.TacticalCard
import com.wtmt.voicechanger.ui.components.formatFileSize
import com.wtmt.voicechanger.ui.theme.WtmColors

@Composable
fun PcAdapterScreen(
    session: PcAdaptSession?,
    onPickPcZip: () -> Unit,
    onPickPcFolder: () -> Unit,
    onChangeLanguageTarget: (LanguageTarget) -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit,
    onUpdateTargetPath: (String, String) -> Unit,
    onClearSession: () -> Unit,
    onBuildPack: (String, String) -> Unit
) {
    var editingMappingItem by remember { mutableStateOf<BankMappingItem?>(null) }
    var showBuildDialog by remember { mutableStateOf(false) }

    if (session == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionHeader(
                title = "PC 端游语音包适配转换",
                subtitle = "自动剥离端游结构并对齐你手机上的 /files/sound/ 文件名"
            )

            TacticalCard(containerColor = WtmColors.SurfaceElevated) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Rounded.AutoFixHigh,
                        contentDescription = null,
                        tint = WtmColors.PurpleTag,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "端游语音包一键转手游",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = WtmColors.TextPrimary
                    )
                    Text(
                        text = "• 自动剔除 config.blk、readme 等端游非音频文件，展开 sound/mod/ 嵌套目录\n" +
                            "• 自动扫描你手机上真实的 files/sound/ 目录，智能规范化前导下划线与国家后缀（如 _en_us → _en、_ur → _ru）\n" +
                            "• 支持强制语言槽位重映射（例如把德系/日系端游包映射到手游中文 _zh 槽位）\n" +
                            "• 解析 FMOD Bank 头部并自动避开不兼容的端游 masterbank",
                        style = MaterialTheme.typography.bodySmall,
                        color = WtmColors.TextSecondary,
                        lineHeight = 20.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onPickPcZip,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("选 PC 语音包 ZIP")
                        }
                        OutlinedButton(
                            onClick = onPickPcFolder,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("选文件夹")
                        }
                    }
                }
            }
        }
        return
    }

    val enabledCount = session.items.count { it.enabled }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                TacticalCard(containerColor = WtmColors.SurfaceElevated) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "来源：${session.sourceName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = WtmColors.TextPrimary
                                )
                                Text(
                                    text = "识别 ${session.items.size} 个 Bank · 已勾选 $enabledCount 个 · 游戏目录参考 ${session.detectedGameBanks.size} 个",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WtmColors.TextSecondary
                                )
                            }
                            IconButton(onClick = onClearSession) {
                                Icon(Icons.Rounded.Close, contentDescription = "关闭会话", tint = WtmColors.TextSecondary)
                            }
                        }

                        Text(
                            text = "语言槽位映射策略",
                            fontSize = 11.sp,
                            color = WtmColors.TextMuted
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LanguageTarget.entries.forEach { target ->
                                FilterChip(
                                    selected = session.languageTarget == target,
                                    onClick = { onChangeLanguageTarget(target) },
                                    label = { Text(target.label, fontSize = 12.sp) }
                                )
                            }
                        }
                    }
                }
            }

            items(session.items, key = { it.id }) { item ->
                BankMappingCard(
                    item = item,
                    onToggle = { onToggleEnabled(item.id, it) },
                    onEditTarget = { editingMappingItem = item }
                )
            }
        }

        // Bottom CTA
        HorizontalDivider(color = WtmColors.BorderSubtle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "已勾选 $enabledCount / ${session.items.size} 个 Bank",
                style = MaterialTheme.typography.bodyMedium,
                color = WtmColors.TextSecondary
            )
            Button(
                onClick = { showBuildDialog = true },
                enabled = enabledCount > 0,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("生成手游语音包", fontWeight = FontWeight.Bold)
            }
        }
    }

    editingMappingItem?.let { item ->
        EditMappingTargetDialog(
            item = item,
            gameBanks = session.detectedGameBanks,
            onDismiss = { editingMappingItem = null },
            onConfirm = { newTarget ->
                editingMappingItem = null
                onUpdateTargetPath(item.id, newTarget)
            }
        )
    }

    if (showBuildDialog) {
        var packName by remember(session.sourceName) { mutableStateOf("${session.sourceName} (手游适配)") }
        var author by remember { mutableStateOf("PC 端游转换") }
        AlertDialog(
            onDismissRequest = { showBuildDialog = false },
            title = { Text("保存为手游语音包") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = packName,
                        onValueChange = { packName = it },
                        label = { Text("语音包名称") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = author,
                        onValueChange = { author = it },
                        label = { Text("作者 / 来源备注") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    showBuildDialog = false
                    onBuildPack(packName, author)
                }) {
                    Text("开始生成")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBuildDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun BankMappingCard(
    item: BankMappingItem,
    onToggle: (Boolean) -> Unit,
    onEditTarget: () -> Unit
) {
    val confColor = when (item.confidence) {
        MatchConfidence.EXACT -> WtmColors.RadarGreen
        MatchConfidence.NORMALIZED -> WtmColors.InfoBlue
        MatchConfidence.LANGUAGE_REMAPPED -> WtmColors.PurpleTag
        MatchConfidence.UNMATCHED -> WtmColors.AmberGold
    }

    TacticalCard(
        borderColor = if (item.enabled) WtmColors.BorderSubtle else WtmColors.BgDark
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Checkbox(
                checked = item.enabled,
                onCheckedChange = onToggle
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.sourceRelativePath,
                    style = MaterialTheme.typography.bodySmall,
                    color = WtmColors.TextSecondary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.clickable(onClick = onEditTarget)
                ) {
                    Icon(
                        Icons.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = WtmColors.AmberGold,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = item.targetRelativePath,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = WtmColors.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = "修改目标名",
                        tint = WtmColors.InfoBlue,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(text = item.confidence.label, color = confColor)
                    StatusPill(
                        text = "${formatFileSize(item.sourceFile.length())} · ${item.bankInfo?.summaryLine() ?: "未知"}",
                        color = WtmColors.TextSecondary
                    )
                }

                if (item.note.isNotBlank()) {
                    Text(
                        text = item.note,
                        fontSize = 11.sp,
                        color = WtmColors.AmberGold
                    )
                }
            }
        }
    }
}

@Composable
private fun EditMappingTargetDialog(
    item: BankMappingItem,
    gameBanks: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var targetText by remember { mutableStateOf(item.targetRelativePath) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("指定目标手游文件名") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "端游源文件：${item.sourceFile.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = WtmColors.TextSecondary
                )
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it },
                    label = { Text("目标相对路径 (位于 files/sound/ 下)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (gameBanks.isNotEmpty()) {
                    Text(
                        text = "或点击下方选择你手机里实际存在的 Bank：",
                        fontSize = 12.sp,
                        color = WtmColors.TextMuted
                    )
                    LazyColumn(
                        modifier = Modifier.height(200.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(gameBanks) { gb ->
                            TacticalCard(
                                containerColor = if (gb == targetText) WtmColors.SurfaceHighlight else WtmColors.SurfaceElevated,
                                modifier = Modifier.clickable { targetText = gb }
                            ) {
                                Text(
                                    text = gb,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WtmColors.TextPrimary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(targetText) }) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
