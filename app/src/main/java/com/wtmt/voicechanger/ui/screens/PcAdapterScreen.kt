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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtmt.voicechanger.adapter.BankMappingItem
import com.wtmt.voicechanger.adapter.LanguageTarget
import com.wtmt.voicechanger.adapter.MatchConfidence
import com.wtmt.voicechanger.adapter.PcAdaptSession
import com.wtmt.voicechanger.ui.components.HazardStripeBar
import com.wtmt.voicechanger.ui.components.SectionHeader
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.TacticalCard
import com.wtmt.voicechanger.ui.components.formatFileSize
import com.wtmt.voicechanger.ui.theme.TechShapes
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
                codeTag = "02",
                title = "PC 端游语音包适配引擎",
                subtitle = "PC -> WTM CONVERTER · 自动对齐手机 /files/sound/ 文件名"
            )

            TacticalCard(
                borderColor = WtmColors.ElectricCyan.copy(alpha = 0.55f),
                containerColor = WtmColors.SurfaceElevated,
                watermarkText = "ADAPT"
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HazardStripeBar(stripeColor = WtmColors.ElectricCyan, height = 5.dp)
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Rounded.AutoFixHigh,
                                contentDescription = null,
                                tint = WtmColors.ElectricCyan,
                                modifier = Modifier.size(30.dp)
                            )
                            Column {
                                Text(
                                    text = "CROSS-PLATFORM BANK ADAPTER",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    color = WtmColors.ElectricCyan
                                )
                                Text(
                                    text = "端游语音包一键转手游",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = WtmColors.TextPrimary
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(text = "01 剥离端游杂质", color = WtmColors.TechYellow)
                            StatusPill(text = "02 智能语言映射", color = WtmColors.ElectricCyan)
                            StatusPill(text = "03 生成手游包", color = WtmColors.SignalGreen)
                        }

                        Text(
                            text = "• 自动剔除 config.blk、readme 等非音频文件，展开 sound/mod/ 嵌套\n" +
                                "• 扫描手机真实的 files/sound/ 目录，规范化前导下划线与国家后缀（_en_us → _en、_ur → _ru）\n" +
                                "• 支持强制语言槽位重映射（如把德/日/英系端游包一键映射到手游中文 _zh 槽位）\n" +
                                "• 校验 FMOD Bank 头部并自动避开不兼容的端游 masterbank",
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
                                shape = TechShapes.ButtonChamfer
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("选 PC 语音 ZIP", fontWeight = FontWeight.Black)
                            }
                            OutlinedButton(
                                onClick = onPickPcFolder,
                                modifier = Modifier.weight(1f),
                                shape = TechShapes.ButtonChamfer
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("选文件夹", fontWeight = FontWeight.Bold)
                            }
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
                TacticalCard(
                    borderColor = WtmColors.ElectricCyan.copy(alpha = 0.55f),
                    containerColor = WtmColors.SurfaceElevated,
                    watermarkText = "MAP"
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HazardStripeBar(stripeColor = WtmColors.ElectricCyan, height = 4.dp)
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
                                        text = "SRC // ${session.sourceName}",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Black,
                                        color = WtmColors.ElectricCyan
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
                                text = "TARGET LANGUAGE STRATEGY",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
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
                                        shape = TechShapes.TagChamfer,
                                        label = { Text(target.label, fontSize = 11.sp) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            itemsIndexed(session.items, key = { _, item -> item.id }) { idx, item ->
                BankMappingCard(
                    index = idx + 1,
                    item = item,
                    onToggle = { onToggleEnabled(item.id, it) },
                    onEditTarget = { editingMappingItem = item }
                )
            }
        }

        HorizontalDivider(color = WtmColors.BorderSubtle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SELECTED // $enabledCount / ${session.items.size}",
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = WtmColors.TextSecondary
            )
            Button(
                onClick = { showBuildDialog = true },
                enabled = enabledCount > 0,
                shape = TechShapes.ButtonChamfer
            ) {
                Text("生成手游语音包", fontWeight = FontWeight.Black)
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
            shape = TechShapes.CardChamfer,
            title = { Text("保存为手游语音包", fontWeight = FontWeight.ExtraBold) },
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
                Button(
                    shape = TechShapes.ButtonChamfer,
                    onClick = {
                        showBuildDialog = false
                        onBuildPack(packName, author)
                    }
                ) {
                    Text("开始生成", fontWeight = FontWeight.Bold)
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
    index: Int,
    item: BankMappingItem,
    onToggle: (Boolean) -> Unit,
    onEditTarget: () -> Unit
) {
    val confColor = when (item.confidence) {
        MatchConfidence.EXACT -> WtmColors.SignalGreen
        MatchConfidence.NORMALIZED -> WtmColors.ElectricCyan
        MatchConfidence.LANGUAGE_REMAPPED -> WtmColors.PurpleTag
        MatchConfidence.UNMATCHED -> WtmColors.TechYellow
    }

    TacticalCard(
        borderColor = if (item.enabled) WtmColors.BorderSubtle else WtmColors.BgDark,
        accentStripeColor = if (item.enabled) confColor else WtmColors.TextMuted,
        watermarkText = "%02d".format(index),
        shape = TechShapes.CardSmall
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
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = WtmColors.TextSecondary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.clickable(onClick = onEditTarget)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = WtmColors.TechYellow,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = item.targetRelativePath,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = WtmColors.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = "修改目标名",
                        tint = WtmColors.ElectricCyan,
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
                        color = WtmColors.TechYellow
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
        shape = TechShapes.CardChamfer,
        title = { Text("指定目标手游文件名", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "SRC // ${item.sourceFile.name}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = WtmColors.ElectricCyan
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
                                accentStripeColor = if (gb == targetText) WtmColors.TechYellow else null,
                                shape = TechShapes.CardSmall,
                                modifier = Modifier.clickable { targetText = gb }
                            ) {
                                Text(
                                    text = gb,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = WtmColors.TextPrimary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(shape = TechShapes.ButtonChamfer, onClick = { onConfirm(targetText) }) {
                Text("确定", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
