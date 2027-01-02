package com.wtmt.voicechanger.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import com.wtmt.voicechanger.util.OemPermissionGuide

private data class GuideStepSpec(
    val number: String,
    val title: String,
    val description: String,
    val highlight: Boolean = false
)

private data class GuideFaqSpec(
    val question: String,
    val answer: String
)

@Composable
fun QuickGuideBottomSheet(
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartSpotlightGuide: (() -> Unit)? = null
) {
    var selectedSection by remember { mutableIntStateOf(0) }
    val scrollState = rememberScrollState()
    val oemChecklist = remember { OemPermissionGuide.forCurrentDevice() }

    LaunchedEffect(selectedSection) {
        scrollState.scrollTo(0)
    }

    val steps = remember(oemChecklist) {
        listOf(
            GuideStepSpec(
                number = "1",
                title = "配置目录读写权限（选一种即可）",
                description = "前往「设置 → 权限引擎」，按手机情况任选一种：默认推荐「Shizuku」，其次可选「内置无线 ADB（离线保活）」；已 Root 直接选「Root」。配置成功后右上角状态胶囊会变绿。\n当前机型（${oemChecklist.displayName}）注意：${oemChecklist.activationFailureTip}"
            ),
            GuideStepSpec(
                number = "2",
                title = "开启悬浮窗权限",
                description = "用于在游戏中显示边缘悬浮按钮，让你进入主大厅后一键替换语音（若暂不开启，也可以在进大厅后下拉系统通知栏点击「立即替换语音」）。"
            ),
            GuideStepSpec(
                number = "3",
                title = "导入手游语音包、PC 适配或自制工坊",
                description = "在首页点击「导入」选择 ZIP / 文件夹 / .bank 文件；首页支持「1 个车组语音包 + 1 个音效包」双槽叠加生效。PC 端游语音包会自动识别并引导进入「PC 适配」，分拆音效包也会自动聚合移植到手游大 Bank；外语端游包可勾选「强制映射中文 (_zh)」。「自制工坊」还支持试听并替换单条音轨、调节音量。还没有语音包时，也可在「工坊 → 资源浏览」直连 WT Live 社区在线找资源。"
            ),
            GuideStepSpec(
                number = "4",
                title = "点击「安全启动」并等待进入游戏主大厅",
                description = "首页选中语音包后点「安全启动 War Thunder Mobile」。此时工具会以原版语音启动游戏以顺利通过开屏校验——请耐心等加载完成、看到车库与战斗按钮界面后再执行下一步（加载界面不要提前点悬浮窗）。",
                highlight = true
            ),
            GuideStepSpec(
                number = "5",
                title = "在游戏主大厅轻点边缘「替换语音」",
                description = "看到车库/主大厅界面后，轻点屏幕左/右边缘的悬浮胶囊。按钮变绿显示「替换成功」并在 2 秒后自动隐藏，说明语音包已生效。请同时确认游戏设置里的成员组国籍已设为语音包覆盖的对应语言（如德语 _de 改德语成员组、中文 _zh 改中文成员组），声音选「默认男声 1」。",
                highlight = true
            )
        )
    }

    val faqs = remember(oemChecklist) {
        listOf(
            GuideFaqSpec(
                question = "为什么替换成功了，进对局还是原版语音或没声音？",
                answer = "请按以下 3 点依次排查：\n1. 替换时机：是否还没进主大厅、在开屏加载条时就提前点了替换？提前替换会被客户端开屏校验重新下载原版覆盖，请务必看到车库主大厅后再点悬浮窗。\n2. 游戏内成员组语言与声音：语音包覆盖了哪个语言槽位，就在游戏设置里将成员组国籍改为对应语言（例如覆盖德语 _de 改德语成员组、覆盖中文 _zh 改中文成员组），且声音选择「默认男声 1」（男声 1）。\n3. 语音音量偏小：可在首页语音包右侧「...」菜单中使用「音量增强 / 智能响度均衡」提高响度。"
            ),
            GuideFaqSpec(
                question = "为什么不能启动游戏前直接替换？",
                answer = "War Thunder Mobile 在启动加载阶段会校验本地音频文件完整性，提前写入会被游戏自动覆盖回原版。通过「安全启动 → 进主大厅 → 点悬浮窗替换」即可稳定生效。"
            ),
            GuideFaqSpec(
                question = "如果游戏已经打开在主大厅里了，怎么换语音？",
                answer = "不需要重开游戏！切回本工具首页，选中想换的语音包，点击「游戏已开？仅挂悬浮按钮」，再切回游戏大厅轻点边缘悬浮窗即可直接热替换。"
            ),
            GuideFaqSpec(
                question = "如何把 PC 端游语音包转给手游用？",
                answer = "确保「设置」中已就绪任意一种读写权限（用于读取手机原版 .bank 作为结构模板）。首页直接导入 PC 端游 ZIP，按提示进入「PC 适配」，确认顶部覆盖语言（常用「强制映射中文 (_zh)」）后点击生成即可免转码无损移植。"
            ),
            GuideFaqSpec(
                question = "Shizuku / 无线 ADB 显示已连接，但提示无法访问目录或文件列表为空？",
                answer = "请依次检查：是否已进入游戏下载完整音频资源；游戏是否装在分身/多开空间导致路径不一致；以及部分机型系统限制 UID 2000 访问 Android/data（可在「设置 → 游戏目录」核对路径或改用 Root）。"
            ),
            GuideFaqSpec(
                question = "WT Live 资源浏览加载慢，或遇到 RAR / 7z 压缩包怎么办？",
                answer = "可在搜索栏下方开启「无图模式」提速加载；RAR/7z 可在帖子详情页点「保存到下载目录」下载至 Download/WTMVoiceTool/，本地解压后再到首页导入。"
            ),
            GuideFaqSpec(
                question = "内置无线 ADB 激活后可以关闭无线调试和 Wi-Fi 吗？",
                answer = "断 Wi-Fi 切移动流量通常可以继续离线使用；但 Android 14/15/16 及小米 HyperOS、OPPO ColorOS、vivo OriginOS 等系统在手动关闭「无线调试」总开关时会连带杀掉所有 ADB 子进程（与 Shizuku 相同）。因此建议保持「无线调试」开关开启（未连 Wi-Fi 时不会耗电），直接切换移动数据即可。\n\n当前机型（${oemChecklist.displayName}）重点：${oemChecklist.activationFailureTip}"
            ),
            GuideFaqSpec(
                question = "${oemChecklist.displayName} 配置权限有哪些必做项？",
                answer = oemChecklist.items.mapIndexed { idx, item -> "${idx + 1}. $item" }.joinToString("\n")
            ),
            GuideFaqSpec(
                question = "悬浮按钮挡住了按键怎么移动或隐藏？",
                answer = "按住悬浮按钮可拖动到屏幕任意高度，松手自动吸附左/右边缘；长按按钮约 0.8 秒可手动隐藏；不方便用悬浮窗时，也可下拉通知栏点「立即替换语音」。"
            ),
            GuideFaqSpec(
                question = "语音包和音效包可以同时生效吗？",
                answer = "可以！首页采用双槽叠加机制，可同时勾选 1 个车组语音包 + 1 个音效包。点击安全启动并在大厅热替换时，工具会自动合并两份文件写入，互不覆盖。"
            ),
            GuideFaqSpec(
                question = "为什么有的端游语音包（如 RTCM）提示已剥离音轨名表无法适配？",
                answer = "部分深度修改的端游包在打包时剥离了 FSB5 音轨名称表并重构了音频路由，工具无法自动对齐手游槽位。如遇兼容问题，请统一在本工具 GitHub 仓库或交流群内反馈，切勿打扰端游语言包原作者。"
            ),
            GuideFaqSpec(
                question = "为什么 mobile_base 等部分 Bank 在自制工坊不能选 PCM16 或会被等长裁剪？",
                answer = "mobile_base、mobile 等预加载 Bank 在游戏进入大厅前就已经读取并缓存了内部偏移。替换时必须保持原位等长与原编码格式，才能彻底避免大厅点击音效与空战爆音。"
            )
        )
    }

    NonDraggableBottomSheetDialog(
        onDismissRequest = onDismiss,
        heightFraction = 0.84f
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .padding(bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SheetHeader(
                title = "新手完整指引与常见问题",
                subtitle = "5 步掌握防校验大厅热替换流程",
                icon = Icons.Rounded.HelpOutline,
                iconTint = WtmColors.TextSecondary,
                onClose = onDismiss
            )

            ObsidianSegmentedBar(
                items = listOf(0, 1),
                selected = selectedSection,
                labelOf = { if (it == 0) "上手步骤" else "常见问题" },
                onSelect = { selectedSection = it }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedContent(
                    targetState = selectedSection,
                    transitionSpec = {
                        val forward = targetState > initialState
                        (slideInHorizontally(tween(180, easing = FastOutSlowInEasing)) { if (forward) it / 10 else -it / 10 } +
                            fadeIn(tween(180))) togetherWith
                            (slideOutHorizontally(tween(140, easing = FastOutSlowInEasing)) { if (forward) -it / 10 else it / 10 } +
                                fadeOut(tween(140)))
                    },
                    label = "guide_section_transition"
                ) { section ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (section == 0) {
                    // Key Rule Callout Banner
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ObsidianShapes.CardMedium)
                            .background(WtmColors.WarningAmber.copy(alpha = 0.12f))
                            .border(0.75.dp, WtmColors.WarningAmber.copy(alpha = 0.42f), ObsidianShapes.CardMedium)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = WtmColors.WarningAmber,
                            modifier = Modifier.size(17.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "操作步骤：先原版进游戏 → 看到主大厅 → 再点悬浮窗替换",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.TextPrimary
                            )
                            Text(
                                text = "点击「安全启动」并不会立刻替换语音，而是先原版过校验；请务必等进入游戏车库/主大厅后再点击屏幕边缘的「替换语音」按钮。",
                                fontSize = 11.5.sp,
                                lineHeight = 16.5.sp,
                                color = WtmColors.TextSecondary
                            )
                        }
                    }

                    // Compact 3-step visual flow strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("1. 安全启动", "2. 进主大厅", "3. 点悬浮窗替换").forEachIndexed { idx, label ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(ObsidianShapes.Pill)
                                    .background(sheetInnerCardColor())
                                    .border(0.75.dp, WtmColors.BorderSubtle, ObsidianShapes.Pill)
                                    .padding(horizontal = 6.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (idx == 2) WtmColors.SignalGreen else WtmColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                            if (idx < 2) {
                                Text(
                                    text = "→",
                                    fontSize = 12.sp,
                                    color = WtmColors.TextMuted
                                )
                            }
                        }
                    }

                    GlassCard(
                        containerColor = sheetInnerCardColor(),
                        shape = ObsidianShapes.CardMedium
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            steps.forEachIndexed { idx, step ->
                                val badgeBg = if (step.highlight) WtmColors.SignalGreen.copy(alpha = 0.16f) else WtmColors.SurfaceHighlight
                                val badgeTextColor = if (step.highlight) WtmColors.SignalGreen else WtmColors.TextSecondary
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(badgeBg)
                                            .then(
                                                if (step.highlight) {
                                                    Modifier.border(1.dp, WtmColors.SignalGreen.copy(alpha = 0.48f), CircleShape)
                                                } else {
                                                    Modifier
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = step.number,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = badgeTextColor
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = step.title,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (step.highlight) WtmColors.SignalGreen else WtmColors.TextPrimary,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (step.highlight) {
                                                StatusPill(text = "关键步骤", color = WtmColors.SignalGreen)
                                            }
                                        }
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
                        } else {
                            faqs.forEach { faq ->
                                FaqAccordionItem(faq = faq)
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onStartSpotlightGuide != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onStartSpotlightGuide()
                        },
                        modifier = Modifier
                            .weight(1.25f)
                            .height(44.dp),
                        shape = ObsidianShapes.ButtonCompact,
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text(
                            text = "重播聚焦引导",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    ObsidianGradientButton(
                        text = "前往设置",
                        onClick = {
                            onDismiss()
                            onOpenSettings()
                        },
                        height = 44.dp,
                        modifier = Modifier.weight(0.75f)
                    )
                } else {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenSettings()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = ObsidianShapes.ButtonCompact
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("前往权限设置", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    ObsidianGradientButton(
                        text = "我明白了",
                        onClick = onDismiss,
                        height = 44.dp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun FaqAccordionItem(faq: GuideFaqSpec) {
    var expanded by remember { mutableStateOf(false) }

    GlassCard(
        containerColor = sheetInnerCardColor(),
        borderColor = if (expanded) WtmColors.TechYellow.copy(alpha = 0.45f) else WtmColors.BorderSubtle,
        shape = ObsidianShapes.CardMedium
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ObsidianShapes.CardMedium)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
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
                val arrowRotation by animateFloatAsState(
                    targetValue = if (expanded) 180f else 0f,
                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                    label = "faq_arrow_rot"
                )
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = WtmColors.TextSecondary,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = arrowRotation }
                )
            }
            AnimatedVisibility(visible = expanded) {
                Text(
                    text = faq.answer,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = WtmColors.TextSecondary,
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)
                )
            }
        }
    }
}
