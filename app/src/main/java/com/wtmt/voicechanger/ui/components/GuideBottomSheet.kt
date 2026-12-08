package com.wtmt.voicechanger.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors

private data class GuideStepSpec(
    val number: String,
    val title: String,
    val description: String
)

private data class GuideFaqSpec(
    val question: String,
    val answer: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickGuideBottomSheet(
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val steps = remember {
        listOf(
            GuideStepSpec(
                number = "1",
                title = "授予目录与悬浮窗权限",
                description = "前往「设置」启用 Root、Shizuku 或内置无线 ADB（免装 Shizuku，配对激活后可关无线调试离线保活），并开启悬浮窗权限。"
            ),
            GuideStepSpec(
                number = "2",
                title = "导入手游包或转换 PC 端游包",
                description = "首页点「导入」选择 ZIP / .bank；若是 PC 端游语音包，系统会自动识别并引导进入「PC 适配」无损移植到手游。"
            ),
            GuideStepSpec(
                number = "3",
                title = "安全启动 War Thunder Mobile",
                description = "首页选中语音包后点「安全启动」，工具会先确保游戏目录处于原版状态，避免开屏触发完整性校验。"
            ),
            GuideStepSpec(
                number = "4",
                title = "进大厅后轻点边缘「替换语音」",
                description = "等游戏进入主大厅后，轻点屏幕边缘悬浮按钮完成替换（成功 2 秒自动隐藏，退出游戏自动还原原版）。"
            )
        )
    }

    val faqs = remember {
        listOf(
            GuideFaqSpec(
                question = "为什么不能启动游戏前直接替换？",
                answer = "War Thunder Mobile 在启动加载阶段会校验本地音频文件，若提前替换会被客户端自动下载原版覆盖。通过「安全启动」进入主大厅后再点悬浮按钮替换即可稳定生效。"
            ),
            GuideFaqSpec(
                question = "如何把 PC 端游语音包转给手游用？",
                answer = "请先确保「设置」中已授权 Root / Shizuku（用于读取手机原版音频作为模板）。随后直接导入 PC 端游 ZIP，进入「PC 适配」选择目标语言槽位并点击生成，引擎将保留手游 GUID 与索引表，免转码无损移植匹配的音轨。"
            ),
            GuideFaqSpec(
                question = "端游语音包是外语，怎么让手游中文界面播放？",
                answer = "在「PC 适配」页顶部的语言槽位栏中选择「强制中文 (_zh)」，工具会把端游外语包自动移植到手游中文语音槽位，游戏中选择中文语音即可听到。"
            ),
            GuideFaqSpec(
                question = "内置无线 ADB 激活后可以关闭无线调试吗？",
                answer = "可以。点击「通知栏配对」或「一键激活保活」后，应用会拉起独立后台守护进程，随后可立即关闭「无线调试」和 Wi-Fi 离线使用；仅在手机重启后需重新打开一次无线调试点「一键激活」（无需重新配对）。"
            ),
            GuideFaqSpec(
                question = "悬浮按钮怎么移动或隐藏？",
                answer = "按住悬浮按钮即可自由拖动，松手后自动吸附到屏幕左/右边缘；长按按钮约 0.8 秒可手动隐藏；不开启悬浮窗时也可直接下拉通知栏点击「立即替换语音」。"
            )
        )
    }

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
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.HelpOutline,
                    contentDescription = null,
                    tint = WtmColors.TechYellow,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "使用指引与常见问题",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = WtmColors.TextPrimary
                    )
                    Text(
                        text = "4 步完成防校验大厅热替换",
                        fontSize = 12.sp,
                        color = WtmColors.TextSecondary
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassCard(
                    containerColor = WtmColors.SurfaceDark,
                    shape = ObsidianShapes.CardMedium
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        steps.forEachIndexed { idx, step ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(WtmColors.TechYellow.copy(alpha = 0.16f))
                                        .border(1.dp, WtmColors.TechYellow.copy(alpha = 0.45f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = step.number,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = WtmColors.TechYellow
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = step.title,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = WtmColors.TextPrimary
                                    )
                                    Text(
                                        text = step.description,
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp,
                                        color = WtmColors.TextSecondary
                                    )
                                }
                            }
                            if (idx < steps.lastIndex) {
                                HorizontalDivider(color = WtmColors.BorderSubtle)
                            }
                        }
                    }
                }

                Text(
                    text = "常见问题",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = WtmColors.TextPrimary,
                    modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                )

                faqs.forEach { faq ->
                    FaqAccordionItem(faq = faq)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenSettings()
                    },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = ObsidianShapes.ButtonCompact
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("前往权限设置", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                ObsidianGradientButton(
                    text = "知道了",
                    onClick = onDismiss,
                    height = 44.dp,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun FaqAccordionItem(faq: GuideFaqSpec) {
    var expanded by remember { mutableStateOf(false) }

    GlassCard(
        containerColor = WtmColors.SurfaceDark,
        borderColor = if (expanded) WtmColors.TechYellow.copy(alpha = 0.45f) else WtmColors.BorderSubtle,
        shape = ObsidianShapes.CardMedium,
        modifier = Modifier.clickable { expanded = !expanded }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = faq.question,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (expanded) WtmColors.TechYellow else WtmColors.TextPrimary,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = WtmColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            AnimatedVisibility(visible = expanded) {
                Text(
                    text = faq.answer,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = WtmColors.TextSecondary
                )
            }
        }
    }
}
