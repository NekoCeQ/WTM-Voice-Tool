package com.wtmt.voicechanger.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import kotlinx.coroutines.delay

@Composable
fun WelcomeOnboardingScreen(
    isReplayMode: Boolean = false,
    onEnterWithSpotlightGuide: () -> Unit,
    onSkipGuideAndEnter: () -> Unit,
    onDeclineExit: () -> Unit,
    onCloseReplay: () -> Unit = onSkipGuideAndEnter
) {
    var step by remember { mutableIntStateOf(0) }
    var agreed by remember(isReplayMode) { mutableStateOf(isReplayMode) }

    BackHandler {
        when {
            step > 0 -> step -= 1
            isReplayMode -> onCloseReplay()
            else -> Unit
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WtmColors.BgDark)
    ) {
        ObsidianAmbientBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 12.dp)
        ) {
            // Minimal top navigation bar: Back button / 3-step indicator / Replay close button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                if (step > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(WtmColors.SurfaceElevated)
                            .border(0.75.dp, WtmColors.BorderSubtle, CircleShape)
                            .clickable { step -= 1 },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowBack,
                            contentDescription = "返回上一屏",
                            tint = WtmColors.TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(3) { idx ->
                        val active = idx == step
                        Box(
                            modifier = Modifier
                                .height(5.dp)
                                .width(if (active) 20.dp else 6.dp)
                                .clip(ObsidianShapes.Pill)
                                .background(
                                    if (active) WtmColors.TechYellow else WtmColors.TextMuted.copy(alpha = 0.32f)
                                )
                        )
                    }
                }

                if (isReplayMode) {
                    CircularCloseButton(
                        onClick = onCloseReplay,
                        contentDescription = "关闭预览",
                        modifier = Modifier.align(Alignment.CenterEnd)
                    )
                }
            }

            AnimatedContent(
                targetState = step,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally(tween(260)) { if (forward) it / 4 else -it / 4 } + fadeIn(tween(260))) togetherWith
                        (slideOutHorizontally(tween(260)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(180)))
                },
                label = "welcome_step_transition"
            ) { currentStep ->
                when (currentStep) {
                    0 -> WelcomeGreetingStep(
                        onNext = { step = 1 }
                    )

                    1 -> WelcomeTermsStep(
                        agreed = agreed,
                        isReplayMode = isReplayMode,
                        onToggleAgreed = { agreed = it },
                        onContinue = { step = 2 },
                        onDeclineExit = onDeclineExit,
                        onCloseReplay = onCloseReplay
                    )

                    else -> WelcomeReadyStep(
                        onStartSpotlightGuide = onEnterWithSpotlightGuide,
                        onSkipGuide = onSkipGuideAndEnter
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomeGreetingStep(
    onNext: () -> Unit
) {
    val greetings = remember {
        listOf("你好", "Hello", "こんにちは", "Hallo", "Привет", "Bonjour")
    }
    var greetingIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(2300L)
            greetingIndex = (greetingIndex + 1) % greetings.size
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1.1f),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = greetings[greetingIndex],
                transitionSpec = {
                    (slideInVertically(tween(420)) { it / 3 } + fadeIn(tween(420))) togetherWith
                        (slideOutVertically(tween(280)) { -it / 3 } + fadeOut(tween(260)))
                },
                label = "welcome_hello_word"
            ) { word ->
                Text(
                    text = word,
                    fontSize = 40.sp,
                    lineHeight = 48.sp,
                    fontWeight = FontWeight.Light,
                    color = WtmColors.TextPrimary,
                    textAlign = TextAlign.Center
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            WtmAppLauncherIcon(
                size = 84.dp,
                cornerRadius = 24.dp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "WTMVoiceTool",
                fontSize = 24.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.SemiBold,
                color = WtmColors.TextPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = "War Thunder Mobile 语音包与音效包本地热替换工具",
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                color = WtmColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        ObsidianGradientButton(
            text = "开始使用",
            onClick = onNext,
            height = 50.dp,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun WelcomeTermsStep(
    agreed: Boolean,
    isReplayMode: Boolean,
    onToggleAgreed: (Boolean) -> Unit,
    onContinue: () -> Unit,
    onDeclineExit: () -> Unit,
    onCloseReplay: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(WtmColors.TechYellow.copy(alpha = 0.14f))
                    .border(0.75.dp, WtmColors.TechYellow.copy(alpha = 0.36f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = WtmColors.TechYellow,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = "使用条款与免责声明",
                fontSize = 21.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.SemiBold,
                color = WtmColors.TextPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = "开源免费本地工具，请仔细阅读以下说明",
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = WtmColors.TextSecondary,
                textAlign = TextAlign.Center
            )
        }

        GlassCard(
            containerColor = WtmColors.SurfaceElevated,
            borderColor = WtmColors.BorderGlass,
            shape = ObsidianShapes.CardLarge,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                WtmDisclaimerClauses.forEachIndexed { idx, clause ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = clause.title,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WtmColors.TextPrimary
                        )
                        Text(
                            text = clause.body,
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp,
                            color = WtmColors.TextSecondary
                        )
                    }
                    if (idx < WtmDisclaimerClauses.lastIndex) {
                        HorizontalDivider(thickness = 0.5.dp, color = WtmColors.BorderSubtle)
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(ObsidianShapes.ButtonCompact)
                .background(sheetInnerCardColor())
                .border(
                    width = 0.75.dp,
                    color = if (agreed) WtmColors.TechYellow.copy(alpha = 0.55f) else WtmColors.BorderGlass,
                    shape = ObsidianShapes.ButtonCompact
                )
                .clickable { onToggleAgreed(!agreed) }
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = agreed,
                onCheckedChange = onToggleAgreed,
                colors = CheckboxDefaults.colors(
                    checkedColor = WtmColors.TechYellow,
                    checkmarkColor = WtmColors.OnAccent,
                    uncheckedColor = WtmColors.TextSecondary
                )
            )
            Text(
                text = "我已阅读并同意上述条款，自愿承担使用风险",
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                color = if (agreed) WtmColors.TextPrimary else WtmColors.TextSecondary,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            ObsidianGradientButton(
                text = "同意并继续",
                enabled = agreed,
                onClick = onContinue,
                height = 50.dp,
                modifier = Modifier.fillMaxWidth()
            )
            TextButton(
                onClick = if (isReplayMode) onCloseReplay else onDeclineExit,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isReplayMode) "关闭预览" else "不同意并退出",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = WtmColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun WelcomeReadyStep(
    onStartSpotlightGuide: () -> Unit,
    onSkipGuide: () -> Unit
) {
    val overviewItems = remember {
        listOf(
            "1. 权限配置入口（优先推荐 Shizuku）",
            "2. 主控台安全启动与大厅防校验热替换",
            "3. 导入语音包与双槽叠加玩法",
            "4. 工坊 PC 端游适配与自制工坊"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.weight(0.45f))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(WtmColors.TechYellow.copy(alpha = 0.14f))
                    .border(0.75.dp, WtmColors.TechYellow.copy(alpha = 0.36f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = WtmColors.TechYellow,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = "准备就绪",
                fontSize = 24.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.SemiBold,
                color = WtmColors.TextPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = "是否立即进入首次使用引导？我们将用页面高亮框带你 1 分钟熟悉核心流程",
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                color = WtmColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        GlassCard(
            containerColor = WtmColors.SurfaceElevated,
            borderColor = WtmColors.BorderGlass,
            shape = ObsidianShapes.CardLarge,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                overviewItems.forEachIndexed { idx, line ->
                    Text(
                        text = line,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = WtmColors.TextPrimary
                    )
                    if (idx < overviewItems.lastIndex) {
                        HorizontalDivider(thickness = 0.5.dp, color = WtmColors.BorderSubtle)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ObsidianGradientButton(
                text = "开始首次使用引导",
                onClick = onStartSpotlightGuide,
                height = 50.dp,
                modifier = Modifier.fillMaxWidth()
            )
            TextButton(
                onClick = onSkipGuide,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "暂不需要，直接进入应用",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = WtmColors.TextSecondary
                )
            }
        }
    }
}
