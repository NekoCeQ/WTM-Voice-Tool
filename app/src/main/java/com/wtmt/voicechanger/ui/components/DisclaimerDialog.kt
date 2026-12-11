package com.wtmt.voicechanger.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors

private data class DisclaimerClause(
    val title: String,
    val body: String
)

@Composable
fun FirstLaunchDisclaimerDialog(
    onAccept: () -> Unit,
    onDeclineExit: () -> Unit
) {
    var agreed by remember { mutableStateOf(false) }

    val clauses = remember {
        listOf(
            DisclaimerClause(
                title = "1. 非官方本地工具",
                body = "WTMVoiceTool 是一款开源、免费的第三方本地音频文件管理工具，与 Gaijin Entertainment 或 War Thunder Mobile 官方无任何隶属或合作关系。"
            ),
            DisclaimerClause(
                title = "2. 账号与合规风险自担",
                body = "本工具仅对本地 .bank 音频资源进行备份、适配与替换，不读取也不修改游戏可执行程序、配置文件或运行内存。但需注意：War Thunder Mobile 目前尚未开放官方 Mod 接口，替换客户端本地文件可能触及 Gaijin 最终用户许可协议（EULA，https://legal.gaijin.net/eula）第 3.2.2 / 3.2.3 条关于禁止未经授权修改游戏文件、使用未授权第三方修改或绕过技术保护的规定，且官方可能随时调整校验与风控策略。在意账号安全的用户请勿使用；使用前请自行查阅官方条款并审慎评估风险，由此产生的一切后果（包括但不限于客户端异常、文件覆盖或账号限制/永久封禁）均由使用者自行承担。"
            ),
            DisclaimerClause(
                title = "3. 第三方语音包版权与跨端兼容说明",
                body = "本工具不内置、不提供任何游戏音频或第三方语音包资源，所有音频及角色语音素材的版权均归各自原版权方及语音包制作者所有。转换或使用他人制作的 PC 端游或手游语音包仅限个人本地自用；如需二次分享或公开发布，请先获得相关授权并保留署名，严禁用于任何商业倒卖行为，相关版权责任由使用者自行承担。此外，PC 端游语音包适配属于本工具提供的跨端移植功能，与端游原作者无关；不保证每一个端游语音包都能成功导入并正常使用，可能会出现部分语音缺失、不生效或游戏更新导致失效等问题，请统一在本工具仓库反馈，切勿因此打扰端游语音包原作者。"
            ),
            DisclaimerClause(
                title = "4. 高权限操作与数据安全",
                body = "Root、Shizuku、内置无线 ADB 与 SAF 权限仅用于读写您指定的游戏音频目录。请勿将自定义目标路径指向系统目录或个人重要文件夹，避免误覆盖或误清理造成数据损失。"
            ),
            DisclaimerClause(
                title = "5. 开源协议与无担保声明",
                body = "本软件基于 GNU GPL-3.0 协议完全免费开源，按「现状」提供，不附带任何明示或默示的适用性担保；请勿轻信任何付费倒卖渠道，请前往官方 GitHub 仓库免费获取。"
            )
        )
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = ObsidianShapes.CardLarge,
            color = WtmColors.SurfaceElevated,
            border = BorderStroke(1.dp, WtmColors.TechYellow.copy(alpha = 0.55f)),
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(WtmColors.TechYellow.copy(alpha = 0.14f))
                            .border(1.dp, WtmColors.TechYellow.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = WtmColors.TechYellow,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "使用前免责声明",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = WtmColors.TextPrimary
                        )
                        Text(
                            text = "首次启动请仔细阅读并确认后进入应用",
                            fontSize = 12.sp,
                            color = WtmColors.TextSecondary
                        )
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ObsidianShapes.CardMedium,
                    color = WtmColors.BgDark,
                    border = BorderStroke(1.dp, WtmColors.BorderSubtle)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        clauses.forEachIndexed { idx, clause ->
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = clause.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WtmColors.TextPrimary
                                )
                                Text(
                                    text = clause.body,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    color = WtmColors.TextSecondary
                                )
                            }
                            if (idx < clauses.lastIndex) {
                                HorizontalDivider(color = WtmColors.BorderSubtle)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ObsidianShapes.ButtonCompact)
                        .background(WtmColors.SurfaceDark)
                        .border(
                            width = 1.dp,
                            color = if (agreed) WtmColors.TechYellow.copy(alpha = 0.55f) else WtmColors.BorderSubtle,
                            shape = ObsidianShapes.ButtonCompact
                        )
                        .clickable { agreed = !agreed }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = agreed,
                        onCheckedChange = { agreed = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = WtmColors.TechYellow,
                            checkmarkColor = WtmColors.OnAccent,
                            uncheckedColor = WtmColors.TextSecondary
                        )
                    )
                    Text(
                        text = "我已阅读并同意上述免责声明，自愿承担使用风险",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 18.sp,
                        color = if (agreed) WtmColors.TextPrimary else WtmColors.TextSecondary,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDeclineExit,
                        modifier = Modifier
                            .weight(0.9f)
                            .height(46.dp),
                        shape = ObsidianShapes.ButtonPrimary
                    ) {
                        Text(
                            text = "不同意并退出",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WtmColors.TextSecondary
                        )
                    }
                    ObsidianGradientButton(
                        text = "同意并进入",
                        onClick = onAccept,
                        enabled = agreed,
                        height = 46.dp,
                        modifier = Modifier.weight(1.1f)
                    )
                }
            }
        }
    }
}
