package com.wtmt.voicechanger.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtmt.voicechanger.BuildConfig
import com.wtmt.voicechanger.ui.UpdateUiState
import com.wtmt.voicechanger.ui.components.GlassCard
import com.wtmt.voicechanger.ui.components.ObsidianAmbientBackground
import com.wtmt.voicechanger.ui.components.ObsidianGradientButton
import com.wtmt.voicechanger.ui.components.SectionHeader
import com.wtmt.voicechanger.ui.components.StatusPill
import com.wtmt.voicechanger.ui.components.WtmAppLauncherIcon
import com.wtmt.voicechanger.ui.components.sheetInnerCardColor
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import com.wtmt.voicechanger.update.UpdateChecker
import com.wtmt.voicechanger.util.AppIntegrityReport
import com.wtmt.voicechanger.util.IntegrityStatus
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay

private data class OpenSourceCredit(
    val name: String,
    val purpose: String,
    val license: String
)

private val OPEN_SOURCE_CREDITS = listOf(
    OpenSourceCredit("Jetpack Compose & Material 3", "声明式 UI 框架与动效组件", "Apache-2.0"),
    OpenSourceCredit("Haze", "Android 实时毛玻璃模糊渲染", "Apache-2.0"),
    OpenSourceCredit("libsu", "Root 权限与挂载命名空间访问", "Apache-2.0"),
    OpenSourceCredit("Shizuku API", "免 Root Binder / UserService 权限通道", "Apache-2.0"),
    OpenSourceCredit("libadb-android", "内置无线 ADB TLS 配对与调试协议", "GPL-3.0"),
    OpenSourceCredit("vgmstream / python-fsb5", "FMOD FSB5 Vorbis 码本与容器结构参考", "MIT / ISC"),
    OpenSourceCredit("stb_vorbis", "原生 C 高速 Ogg Vorbis 音频解码引擎", "Public Domain / MIT"),
    OpenSourceCredit("BouncyCastle & Conscrypt", "TLS 证书生成与安全传输", "MIT / Apache-2.0"),
    OpenSourceCredit("unrar5j", "纯 Java RAR4 / RAR5 压缩包解压支持（基于 libarchive 移植）", "Apache-2.0 / BSD-2-Clause")
)

@Composable
fun AboutSubScreen(
    autoCheckUpdates: Boolean,
    liquidGlassEnabled: Boolean,
    updateState: UpdateUiState,
    integrityReport: AppIntegrityReport,
    onBack: () -> Unit,
    onToggleAutoCheckUpdates: (Boolean) -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenUpdateSheet: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onReplayWelcome: () -> Unit = {}
) {
    BackHandler(onBack = onBack)

    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val aboutHazeState = remember { HazeState() }
    var copiedVersionHint by remember { mutableStateOf(false) }
    var copiedSignatureHint by remember { mutableStateOf(false) }
    var copiedQqGroupHint by remember { mutableStateOf(false) }
    var licensesExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(copiedVersionHint) {
        if (copiedVersionHint) {
            delay(2000L)
            copiedVersionHint = false
        }
    }
    LaunchedEffect(copiedSignatureHint) {
        if (copiedSignatureHint) {
            delay(2000L)
            copiedSignatureHint = false
        }
    }
    LaunchedEffect(copiedQqGroupHint) {
        if (copiedQqGroupHint) {
            delay(2000L)
            copiedQqGroupHint = false
        }
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = WtmColors.BgDark
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
        // Layer 1: Full-screen ambient backdrop + scrollable content
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = aboutHazeState)
        ) {
            ObsidianAmbientBackground()

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = statusBarTop + 66.dp,
                    bottom = navBarBottom + 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Hero Brand & Version Card
                item {
                    GlassCard(
                        borderColor = WtmColors.BorderGlass,
                        shape = ObsidianShapes.CardLarge
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            WtmAppLauncherIcon()

                            Text(
                                text = "WTMVoiceTool",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = WtmColors.TextPrimary
                            )

                            Text(
                                text = "War Thunder Mobile 原生语音包管理、PC 适配与 FMOD 自制工坊",
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = WtmColors.TextSecondary,
                                textAlign = TextAlign.Center
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(ObsidianShapes.Pill)
                                        .background(WtmColors.TechYellow.copy(alpha = 0.14f))
                                        .border(0.75.dp, WtmColors.TechYellow.copy(alpha = 0.4f), ObsidianShapes.Pill)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val info = "WTMVoiceTool v${BuildConfig.VERSION_NAME} " +
                                                "(Build ${BuildConfig.VERSION_CODE}) / Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
                                            clipboard.setText(AnnotatedString(info))
                                            copiedVersionHint = true
                                        }
                                        .padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        color = WtmColors.TechYellow
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "复制版本信息",
                                        tint = WtmColors.TechYellow.copy(alpha = 0.85f),
                                        modifier = Modifier.size(12.dp)
                                    )
                                }

                                StatusPill(
                                    text = "GPL-3.0",
                                    color = WtmColors.TextSecondary
                                )
                            }

                            if (copiedVersionHint) {
                                Text(
                                    text = "已复制版本与系统环境信息到剪贴板",
                                    fontSize = 11.sp,
                                    color = WtmColors.SignalGreen
                                )
                            }
                        }
                    }
                }

                // 2. Updates Section
                item { SectionHeader(title = "软件更新") }

                item {
                    GlassCard(
                        borderColor = if (updateState.availableRelease != null) {
                            WtmColors.TechYellow.copy(alpha = 0.55f)
                        } else {
                            WtmColors.BorderSubtle
                        },
                        shape = ObsidianShapes.CardMedium
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = if (updateState.availableRelease != null) {
                                            "发现新版本 v${updateState.availableRelease.versionName}"
                                        } else {
                                            "当前版本 v${BuildConfig.VERSION_NAME}"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = WtmColors.TextPrimary
                                    )
                                    Text(
                                        text = updateState.statusText,
                                        fontSize = 12.sp,
                                        color = when {
                                            updateState.availableRelease != null -> WtmColors.TechYellow
                                            updateState.isError -> WtmColors.AlertCrimson
                                            else -> WtmColors.TextSecondary
                                        }
                                    )
                                }
                                if (updateState.availableRelease != null) {
                                    StatusPill(
                                        text = "可更新",
                                        color = WtmColors.TechYellow
                                    )
                                }
                            }

                            if (updateState.availableRelease != null) {
                                ObsidianGradientButton(
                                    text = "查看新版 v${updateState.availableRelease.versionName}",
                                    icon = Icons.Rounded.SystemUpdate,
                                    onClick = onOpenUpdateSheet,
                                    height = 44.dp,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                Button(
                                    onClick = onCheckUpdates,
                                    enabled = !updateState.isChecking,
                                    shape = ObsidianShapes.ButtonCompact,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                ) {
                                    if (updateState.isChecking) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = WtmColors.OnAccent
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("正在检查更新...", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.SystemUpdate,
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("检查更新", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }

                            HorizontalDivider(color = WtmColors.BorderSubtle)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = "启动时自动检查更新",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = WtmColors.TextPrimary
                                    )
                                    Text(
                                        text = "静默检测 GitHub Releases 正式版，有新版时弹出提示",
                                        fontSize = 11.5.sp,
                                        color = WtmColors.TextSecondary
                                    )
                                }
                                Switch(
                                    checked = autoCheckUpdates,
                                    onCheckedChange = onToggleAutoCheckUpdates
                                )
                            }
                        }
                    }
                }

                // 3. Project & Links Section
                item { SectionHeader(title = "项目与链接") }

                item {
                    GlassCard(shape = ObsidianShapes.CardMedium) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AboutActionRow(
                                icon = Icons.Rounded.Code,
                                iconTint = WtmColors.TextSecondary,
                                title = "GitHub 开源仓库",
                                subtitle = "github.com/${UpdateChecker.REPO_OWNER}/${UpdateChecker.REPO_NAME}",
                                trailingIcon = Icons.Rounded.OpenInNew,
                                onClick = { onOpenUrl(UpdateChecker.REPO_URL) }
                            )
                            HorizontalDivider(
                                color = WtmColors.BorderSubtle,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                            AboutActionRow(
                                icon = Icons.Rounded.History,
                                iconTint = WtmColors.TextSecondary,
                                title = "版本发布与更新日志",
                                subtitle = "前往 GitHub Releases 查看历史版本与安装包",
                                trailingIcon = Icons.Rounded.OpenInNew,
                                onClick = { onOpenUrl(UpdateChecker.RELEASES_PAGE_URL) }
                            )
                            HorizontalDivider(
                                color = WtmColors.BorderSubtle,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                            AboutActionRow(
                                icon = Icons.Rounded.BugReport,
                                iconTint = WtmColors.TextSecondary,
                                title = "问题反馈与建议",
                                subtitle = "提交 Bug 反馈、机型适配或功能需求 (Issues)",
                                trailingIcon = Icons.Rounded.OpenInNew,
                                onClick = { onOpenUrl("${UpdateChecker.REPO_URL}/issues") }
                            )
                            HorizontalDivider(
                                color = WtmColors.BorderSubtle,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                            AboutActionRow(
                                icon = Icons.Rounded.Forum,
                                iconTint = WtmColors.TextSecondary,
                                title = "QQ 交流群：1135548214",
                                subtitle = if (copiedQqGroupHint) {
                                    "已复制群号 1135548214，打开 QQ 搜索加入即可"
                                } else {
                                    "闲聊吹水与使用交流 · 点击一键复制群号"
                                },
                                trailingIcon = Icons.Rounded.ContentCopy,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    clipboard.setText(AnnotatedString("1135548214"))
                                    copiedQqGroupHint = true
                                }
                            )
                            HorizontalDivider(
                                color = WtmColors.BorderSubtle,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                            AboutActionRow(
                                icon = Icons.Rounded.HelpOutline,
                                iconTint = WtmColors.TextSecondary,
                                title = "使用指引与常见问题",
                                subtitle = "查看完整上手步骤与常见问题",
                                trailingIcon = Icons.Rounded.ChevronRight,
                                onClick = onOpenGuide
                            )
                            HorizontalDivider(
                                color = WtmColors.BorderSubtle,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                            AboutActionRow(
                                icon = Icons.Rounded.AutoAwesome,
                                iconTint = WtmColors.TextSecondary,
                                title = "重看开屏欢迎与使用条款",
                                subtitle = "随时重新浏览首次开机欢迎页、免责条款与页面聚焦引导",
                                trailingIcon = Icons.Rounded.ChevronRight,
                                onClick = onReplayWelcome
                            )
                        }
                    }
                }

                // 4. Credits / Contributors Section
                item { SectionHeader(title = "制作人员") }

                item {
                    GlassCard(shape = ObsidianShapes.CardMedium) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AboutActionRow(
                                icon = Icons.Rounded.Person,
                                iconTint = WtmColors.TextSecondary,
                                title = "NekoCeQ",
                                subtitle = "项目作者、需求定义、实机测试与维护",
                                trailingIcon = Icons.Rounded.OpenInNew,
                                onClick = { onOpenUrl("https://github.com/${UpdateChecker.REPO_OWNER}") }
                            )
                            HorizontalDivider(
                                color = WtmColors.BorderSubtle,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                            AboutActionRow(
                                icon = Icons.Rounded.AutoAwesome,
                                iconTint = WtmColors.TextSecondary,
                                title = "Antigravity (Google DeepMind)",
                                subtitle = "AI 协作架构设计、核心功能实现与界面构建",
                                trailingIcon = null,
                                onClick = null
                            )
                        }
                    }
                }

                // 5. Open Source Licenses & Legal Disclaimer
                item { SectionHeader(title = "开源许可与声明") }

                item {
                    GlassCard(shape = ObsidianShapes.CardMedium) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            val (sigBadgeText, sigBadgeColor, sigIcon) = when (integrityReport.status) {
                                IntegrityStatus.OFFICIAL_VERIFIED ->
                                    Triple("官方正版签名 · 已验证", WtmColors.SignalGreen, Icons.Rounded.VerifiedUser)
                                IntegrityStatus.DEBUG_BUILD ->
                                    Triple("开发调试构建 (Debug)", WtmColors.ElectricCyan, Icons.Rounded.VerifiedUser)
                                IntegrityStatus.UNOFFICIAL_REPACKAGED ->
                                    Triple("非官方签名构建", WtmColors.AlertCrimson, Icons.Rounded.Warning)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(ObsidianShapes.ButtonCompact)
                                    .clickable(enabled = integrityReport.formattedSha256.isNotBlank()) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        clipboard.setText(AnnotatedString(integrityReport.formattedSha256))
                                        copiedSignatureHint = true
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(sigBadgeColor.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = sigIcon,
                                        contentDescription = null,
                                        tint = sigBadgeColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "构建签名验真",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = WtmColors.TextPrimary
                                        )
                                        StatusPill(text = sigBadgeText, color = sigBadgeColor)
                                    }
                                    val sigSub = when {
                                        copiedSignatureHint -> "已复制当前安装包签名 SHA-256 指纹"
                                        integrityReport.isUnofficialRelease ->
                                            integrityReport.reasons.joinToString("；") + "（点击复制当前指纹）"
                                        integrityReport.formattedSha256.isNotBlank() ->
                                            "SHA-256: ${integrityReport.formattedSha256.take(23)}...（点击复制完整指纹）"
                                        else -> "无法读取当前安装包签名信息"
                                    }
                                    Text(
                                        text = sigSub,
                                        fontSize = 11.sp,
                                        lineHeight = 15.5.sp,
                                        color = if (copiedSignatureHint) WtmColors.SignalGreen else WtmColors.TextSecondary
                                    )
                                }
                                if (integrityReport.formattedSha256.isNotBlank()) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "复制签名指纹",
                                        tint = WtmColors.TextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            HorizontalDivider(
                                color = WtmColors.BorderSubtle,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )

                            AboutActionRow(
                                icon = Icons.Rounded.Gavel,
                                iconTint = WtmColors.TextSecondary,
                                title = "开源协议 · GNU GPL-3.0",
                                subtitle = "本软件以 GPL-3.0 协议自由开源，点击查看完整许可条款",
                                trailingIcon = Icons.Rounded.OpenInNew,
                                onClick = { onOpenUrl("${UpdateChecker.REPO_URL}/blob/main/LICENSE") }
                            )

                            HorizontalDivider(
                                color = WtmColors.BorderSubtle,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(ObsidianShapes.ButtonCompact)
                                    .clickable { licensesExpanded = !licensesExpanded }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "开源组件与技术致谢",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = WtmColors.TextPrimary
                                    )
                                    Text(
                                        text = "包含 ${OPEN_SOURCE_CREDITS.size} 项核心开源库与音频格式研究",
                                        fontSize = 11.5.sp,
                                        color = WtmColors.TextSecondary
                                    )
                                }
                                val licensesArrowRotation by animateFloatAsState(
                                    targetValue = if (licensesExpanded) 180f else 0f,
                                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                    label = "about_licenses_arrow_rot"
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = WtmColors.TextSecondary,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer { rotationZ = licensesArrowRotation }
                                )
                            }

                            AnimatedVisibility(visible = licensesExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OPEN_SOURCE_CREDITS.forEach { credit ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(ObsidianShapes.ButtonCompact)
                                                .background(sheetInnerCardColor())
                                                .border(0.75.dp, WtmColors.BorderSubtle, ObsidianShapes.ButtonCompact)
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                Text(
                                                    text = credit.name,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = WtmColors.TextPrimary
                                                )
                                                Text(
                                                    text = credit.purpose,
                                                    fontSize = 11.sp,
                                                    color = WtmColors.TextSecondary
                                                )
                                            }
                                            Text(
                                                text = credit.license,
                                                fontSize = 10.5.sp,
                                                fontFamily = FontFamily.Monospace,
                                                color = WtmColors.TextMuted
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(
                                color = WtmColors.BorderSubtle,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )

                            Text(
                                text = "本应用为社区独立开发的非官方开源工具，与 Gaijin Entertainment 或 War Thunder Mobile 官方无任何从属或合作关系；所提及的游戏名称与 FMOD 等商标均归各自权利人所有。软件仅提供本地音频文件管理与格式处理能力，不内置任何第三方语音包；所有音频与角色语音素材的版权均归各自原版权方及语音包制作者所有。",
                                fontSize = 11.sp,
                                lineHeight = 16.5.sp,
                                color = WtmColors.TextMuted,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            }
        }

        // Layer 2: Dedicated full-screen secondary page top bar
        AboutTopBar(
            hazeState = aboutHazeState,
            liquidEnabled = liquidGlassEnabled,
            onBack = onBack,
            modifier = Modifier.align(Alignment.TopCenter)
        )
        }
    }
}

@Composable
private fun AboutTopBar(
    hazeState: HazeState,
    liquidEnabled: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val topBarHazeStyle = remember(WtmColors.BgDark, WtmColors.TopBarOverlayTint) {
        HazeStyle(
            backgroundColor = WtmColors.BgDark,
            tint = HazeTint(WtmColors.TopBarOverlayTint),
            blurRadius = 16.dp,
            noiseFactor = 0f
        )
    }
    val bgModifier = if (liquidEnabled) {
        Modifier.hazeEffect(
            state = hazeState,
            style = topBarHazeStyle
        )
    } else {
        Modifier.background(WtmColors.SurfaceDark.copy(alpha = 0.96f))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(bgModifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(56.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = "返回",
                    tint = WtmColors.TextPrimary
                )
            }
            Text(
                text = "关于与更新",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = WtmColors.TextPrimary
            )
        }
        HorizontalDivider(
            thickness = 0.5.dp,
            color = WtmColors.BorderGlass
        )
    }
}

@Composable
private fun AboutActionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    trailingIcon: ImageVector?,
    onClick: (() -> Unit)?
) {
    val rowModifier = if (onClick != null) {
        Modifier
            .fillMaxWidth()
            .clip(ObsidianShapes.ButtonCompact)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp)
    }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconTint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = WtmColors.TextPrimary
            )
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = WtmColors.TextSecondary
            )
        }
        if (trailingIcon != null) {
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = WtmColors.TextMuted,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}
