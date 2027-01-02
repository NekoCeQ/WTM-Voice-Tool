package com.wtmt.voicechanger.ui.components

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtmt.voicechanger.storage.AccessMode
import com.wtmt.voicechanger.storage.ProviderState
import com.wtmt.voicechanger.storage.StorageOverview
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class OnboardingPackIntent(val label: String, val tip: String) {
    MOBILE_PACK("已有手游语音包 / 音效包", "进入后在首页点「+ 导入」即可直接选中启动"),
    PC_PACK("只有 PC 端游语音包 / 音效包", "进入后去「工坊 → PC 适配」一键转为手游包"),
    STUDIO_OR_EXPLORE("去 WT Live 找包 / 自制语音", "可在「工坊 → 资源浏览」在线找社区资源，或用自制工坊编辑音轨")
}

data class OnboardingQuizResult(
    val accessMode: AccessMode = AccessMode.SHIZUKU,
    val enableFloatingOverlay: Boolean = true,
    val autoRestoreBeforeLaunch: Boolean = true,
    val autoRestoreOnGameExit: Boolean = true,
    val autoBackupBeforeApply: Boolean = true,
    val packIntent: OnboardingPackIntent = OnboardingPackIntent.MOBILE_PACK
)

private data class QuizOptionItem(
    val title: String,
    val subtitle: String,
    val recommended: Boolean = false,
    val selected: Boolean = false,
    val onClick: () -> Unit
)

@Composable
fun WelcomeOnboardingScreen(
    isReplayMode: Boolean = false,
    startAtQuizOnly: Boolean = false,
    storageOverview: StorageOverview? = null,
    initialResult: OnboardingQuizResult = OnboardingQuizResult(),
    onApplyAndStartSpotlightGuide: (OnboardingQuizResult) -> Unit,
    onApplyAndEnter: (OnboardingQuizResult) -> Unit,
    onDeclineExit: () -> Unit,
    onCloseReplay: () -> Unit = { onApplyAndEnter(initialResult) }
) {
    val startStep = if (startAtQuizOnly) 2 else 0
    val totalIndicatorSteps = if (startAtQuizOnly) 2 else 4
    var step by remember(startAtQuizOnly) { mutableIntStateOf(startStep) }
    var agreed by remember(isReplayMode) { mutableStateOf(isReplayMode) }
    var quizResult by remember(initialResult) { mutableStateOf(initialResult) }
    val quizPagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    val scope = rememberCoroutineScope()

    BackHandler {
        when {
            step == 2 && quizPagerState.currentPage > 0 -> {
                scope.launch {
                    quizPagerState.animateScrollToPage((quizPagerState.currentPage - 1).coerceAtLeast(0))
                }
            }
            step > startStep -> step -= 1
            isReplayMode || startAtQuizOnly -> onCloseReplay()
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
            // Minimal top navigation bar: Back button / step indicator / Skip or Close button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                val canGoBack = (step == 2 && quizPagerState.currentPage > 0) || step > startStep
                androidx.compose.animation.AnimatedVisibility(
                    visible = canGoBack,
                    enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.85f),
                    exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.85f),
                    modifier = Modifier.align(Alignment.CenterStart)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(WtmColors.SurfaceElevated)
                            .border(0.75.dp, WtmColors.BorderSubtle, CircleShape)
                            .clickable {
                                if (step == 2 && quizPagerState.currentPage > 0) {
                                    scope.launch {
                                        quizPagerState.animateScrollToPage((quizPagerState.currentPage - 1).coerceAtLeast(0))
                                    }
                                } else {
                                    step -= 1
                                }
                            },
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
                    val activeIndicator = (step - startStep).coerceIn(0, totalIndicatorSteps - 1)
                    repeat(totalIndicatorSteps) { idx ->
                        val active = idx == activeIndicator
                        val dotWidth by animateDpAsState(
                            targetValue = if (active) 20.dp else 6.dp,
                            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                            label = "welcome_indicator_w_$idx"
                        )
                        val dotColor by animateColorAsState(
                            targetValue = if (active) WtmColors.TechYellow else WtmColors.TextMuted.copy(alpha = 0.32f),
                            animationSpec = tween(durationMillis = 220),
                            label = "welcome_indicator_c_$idx"
                        )
                        Box(
                            modifier = Modifier
                                .height(5.dp)
                                .width(dotWidth)
                                .clip(ObsidianShapes.Pill)
                                .background(dotColor)
                        )
                    }
                }

                when {
                    isReplayMode || startAtQuizOnly -> {
                        CircularCloseButton(
                            onClick = onCloseReplay,
                            contentDescription = if (startAtQuizOnly) "关闭向导" else "关闭预览",
                            modifier = Modifier.align(Alignment.CenterEnd)
                        )
                    }

                    step == 2 -> {
                        val recommended = when {
                            storageOverview?.statuses?.get(AccessMode.ROOT)?.isReady == true -> AccessMode.ROOT
                            storageOverview?.statuses?.get(AccessMode.WIRELESS_ADB)?.isReady == true -> AccessMode.WIRELESS_ADB
                            else -> AccessMode.SHIZUKU
                        }
                        TextButton(
                            onClick = {
                                quizResult = quizResult.copy(accessMode = recommended)
                                step = 3
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .height(32.dp)
                        ) {
                            Text(
                                text = "使用推荐",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = WtmColors.TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = step,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally(tween(200)) { if (forward) it / 4 else -it / 4 } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(140)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(140)))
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
                        onContinue = {
                            scope.launch { quizPagerState.scrollToPage(0) }
                            step = 2
                        },
                        onDeclineExit = onDeclineExit,
                        onCloseReplay = onCloseReplay
                    )

                    2 -> WelcomeQuizStep(
                        pagerState = quizPagerState,
                        result = quizResult,
                        storageOverview = storageOverview,
                        onSelectSubStep = { target ->
                            scope.launch { quizPagerState.animateScrollToPage(target.coerceIn(0, 2)) }
                        },
                        onUpdateResult = { quizResult = it },
                        onFinishQuiz = { step = 3 }
                    )

                    else -> WelcomeReadyStep(
                        result = quizResult,
                        isReplayMode = isReplayMode,
                        startAtQuizOnly = startAtQuizOnly,
                        onStartSpotlightGuide = { onApplyAndStartSpotlightGuide(quizResult) },
                        onSkipGuide = { onApplyAndEnter(quizResult) },
                        onCancelQuizOnly = onCloseReplay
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
    val density = LocalDensity.current
    val helloProgress = remember { Animatable(0f) }
    val brandProgress = remember { Animatable(0f) }
    val buttonProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch {
            helloProgress.animateTo(1f, tween(durationMillis = 550, easing = FastOutSlowInEasing))
        }
        launch {
            delay(220L)
            brandProgress.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
        }
        launch {
            delay(420L)
            buttonProgress.animateTo(1f, tween(durationMillis = 420, easing = FastOutSlowInEasing))
        }
    }

    val helloOffsetPx = with(density) { 28.dp.toPx() }
    val brandOffsetPx = with(density) { 20.dp.toPx() }
    val buttonOffsetPx = with(density) { 16.dp.toPx() }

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
            val p = helloProgress.value
            Text(
                text = "你好",
                fontSize = 44.sp,
                lineHeight = 52.sp,
                letterSpacing = (6f - 5f * p).sp,
                fontWeight = FontWeight.Light,
                color = WtmColors.TextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    alpha = p
                    translationY = helloOffsetPx * (1f - p)
                }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .graphicsLayer {
                    val p = brandProgress.value
                    alpha = p
                    translationY = brandOffsetPx * (1f - p)
                },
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
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val p = buttonProgress.value
                    alpha = p
                    translationY = buttonOffsetPx * (1f - p)
                }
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
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(WtmDisclaimerClauses, key = { idx, _ -> idx }) { idx, clause ->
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
                        Spacer(modifier = Modifier.height(12.dp))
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
private fun WelcomeQuizStep(
    pagerState: PagerState,
    result: OnboardingQuizResult,
    storageOverview: StorageOverview?,
    onSelectSubStep: (Int) -> Unit,
    onUpdateResult: (OnboardingQuizResult) -> Unit,
    onFinishQuiz: () -> Unit
) {
    val currentSubStep = pagerState.currentPage
    val rootReady = storageOverview?.statuses?.get(AccessMode.ROOT)?.isReady == true
    val wirelessAdbReady = storageOverview?.statuses?.get(AccessMode.WIRELESS_ADB)?.isReady == true
    val shizukuStatus = storageOverview?.statuses?.get(AccessMode.SHIZUKU)
    val shizukuDetected = shizukuStatus != null &&
        shizukuStatus.state != ProviderState.NOT_INSTALLED &&
        shizukuStatus.state != ProviderState.UNAVAILABLE
    val recommendedMode = when {
        rootReady -> AccessMode.ROOT
        wirelessAdbReady -> AccessMode.WIRELESS_ADB
        shizukuDetected -> AccessMode.SHIZUKU
        else -> AccessMode.SHIZUKU
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusPill(
                text = "快速配置 ${currentSubStep + 1} / 3",
                color = WtmColors.TechYellow
            )
            Text(
                text = "3 步完成自动配置",
                fontSize = 21.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.SemiBold,
                color = WtmColors.TextPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = "点选自动进入下一题，也可左右滑动自由切换修改",
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = WtmColors.TextSecondary,
                textAlign = TextAlign.Center
            )
        }

        // 3-step slim progress bar synced with HorizontalPager
        val continuousProgress = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 2f)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(3) { idx ->
                val segmentFill = when (idx) {
                    0 -> 1f
                    else -> (continuousProgress - (idx - 1)).coerceIn(0f, 1f)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(ObsidianShapes.Pill)
                        .background(WtmColors.TextMuted.copy(alpha = 0.24f))
                        .clickable { onSelectSubStep(idx) }
                ) {
                    if (segmentFill > 0.001f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(segmentFill)
                                .fillMaxHeight()
                                .clip(ObsidianShapes.Pill)
                                .background(WtmColors.TechYellow)
                        )
                    }
                }
            }
        }

        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) { q ->
            val (questionTitle, options) = when (q) {
                0 -> {
                    val items = buildList {
                        add(
                            QuizOptionItem(
                                title = "Shizuku",
                                subtitle = "稳定省心，适合大多数设备",
                                recommended = recommendedMode == AccessMode.SHIZUKU,
                                selected = result.accessMode == AccessMode.SHIZUKU,
                                onClick = {
                                    onUpdateResult(result.copy(accessMode = AccessMode.SHIZUKU))
                                    onSelectSubStep(1)
                                }
                            )
                        )
                        add(
                            QuizOptionItem(
                                title = "已 Root（Magisk / KernelSU / APatch）",
                                subtitle = "直接底层读写，免配调试",
                                recommended = recommendedMode == AccessMode.ROOT,
                                selected = result.accessMode == AccessMode.ROOT,
                                onClick = {
                                    onUpdateResult(result.copy(accessMode = AccessMode.ROOT))
                                    onSelectSubStep(1)
                                }
                            )
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            add(
                                QuizOptionItem(
                                    title = "内置无线 ADB",
                                    subtitle = "不装第三方工具，配对无线调试即可",
                                    selected = result.accessMode == AccessMode.WIRELESS_ADB,
                                    onClick = {
                                        onUpdateResult(result.copy(accessMode = AccessMode.WIRELESS_ADB))
                                        onSelectSubStep(1)
                                    }
                                )
                            )
                        }
                        add(
                            QuizOptionItem(
                                title = "不太懂这些，帮我选最稳的",
                                subtitle = "自动选用 Shizuku，后续按引导两步完成",
                                onClick = {
                                    onUpdateResult(result.copy(accessMode = AccessMode.SHIZUKU))
                                    onSelectSubStep(1)
                                }
                            )
                        )
                    }
                    "1. 你的手机当前是什么权限环境？" to items
                }

                1 -> {
                    val items = listOf(
                        QuizOptionItem(
                            title = "悬浮窗自动防校验（推荐）",
                            subtitle = "进大厅点悬浮按钮热替换，退出游戏自动还原原版",
                            recommended = true,
                            selected = result.enableFloatingOverlay,
                            onClick = {
                                onUpdateResult(
                                    result.copy(
                                        enableFloatingOverlay = true,
                                        autoRestoreBeforeLaunch = true,
                                        autoRestoreOnGameExit = true,
                                        autoBackupBeforeApply = true
                                    )
                                )
                                onSelectSubStep(2)
                            }
                        ),
                        QuizOptionItem(
                            title = "仅手动替换与还原",
                            subtitle = "不开启悬浮窗，自行切回应用操作",
                            selected = !result.enableFloatingOverlay,
                            onClick = {
                                onUpdateResult(
                                    result.copy(
                                        enableFloatingOverlay = false,
                                        autoRestoreBeforeLaunch = true,
                                        autoRestoreOnGameExit = false,
                                        autoBackupBeforeApply = true
                                    )
                                )
                                onSelectSubStep(2)
                            }
                        )
                    )
                    "2. 希望采用哪种热替换方式？" to items
                }

                else -> {
                    val items = listOf(
                        QuizOptionItem(
                            title = "已有手游专用包（ZIP / .bank）",
                            subtitle = "直接从首页导入即可选中启动",
                            recommended = true,
                            selected = result.packIntent == OnboardingPackIntent.MOBILE_PACK,
                            onClick = {
                                onUpdateResult(result.copy(packIntent = OnboardingPackIntent.MOBILE_PACK))
                                onFinishQuiz()
                            }
                        ),
                        QuizOptionItem(
                            title = "只有 PC 端游包",
                            subtitle = "通过「工坊 → PC 适配」一键转为手游包",
                            selected = result.packIntent == OnboardingPackIntent.PC_PACK,
                            onClick = {
                                onUpdateResult(result.copy(packIntent = OnboardingPackIntent.PC_PACK))
                                onFinishQuiz()
                            }
                        ),
                        QuizOptionItem(
                            title = "去 WT Live 找包 / 自制语音",
                            subtitle = "可在「工坊 → 资源浏览」在线找社区资源，或用自制工坊编辑音轨",
                            selected = result.packIntent == OnboardingPackIntent.STUDIO_OR_EXPLORE,
                            onClick = {
                                onUpdateResult(result.copy(packIntent = OnboardingPackIntent.STUDIO_OR_EXPLORE))
                                onFinishQuiz()
                            }
                        )
                    )
                    "3. 你现在主要想装哪类语音 / 音效包？" to items
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = questionTitle,
                    fontSize = 15.5.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WtmColors.TextPrimary,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                )

                options.forEach { option ->
                    QuizOptionCard(option = option)
                }
            }
        }
    }
}

@Composable
private fun QuizOptionCard(option: QuizOptionItem) {
    val borderColor = when {
        option.selected -> WtmColors.TechYellow.copy(alpha = 0.65f)
        else -> WtmColors.BorderGlass
    }
    GlassCard(
        containerColor = WtmColors.SurfaceElevated,
        borderColor = borderColor,
        shape = ObsidianShapes.CardMedium,
        modifier = Modifier.fillMaxWidth(),
        onClick = option.onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (option.selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (option.selected) WtmColors.TechYellow else WtmColors.TextMuted,
                modifier = Modifier.size(20.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = option.title,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WtmColors.TextPrimary,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (option.recommended) {
                        StatusPill(
                            text = "本机推荐",
                            color = WtmColors.SignalGreen
                        )
                    }
                }
                Text(
                    text = option.subtitle,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = WtmColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun WelcomeReadyStep(
    result: OnboardingQuizResult,
    isReplayMode: Boolean = false,
    startAtQuizOnly: Boolean,
    onStartSpotlightGuide: () -> Unit,
    onSkipGuide: () -> Unit,
    onCancelQuizOnly: () -> Unit
) {
    val (modeLabel, modeHint) = when (result.accessMode) {
        AccessMode.ROOT -> "Root" to "进入设置页授予 Root 权限即可使用"
        AccessMode.WIRELESS_ADB -> "内置无线 ADB" to "按卡片步骤开启无线调试配对并启动守护服务"
        else -> "Shizuku" to "启动 Shizuku 服务后点授权即可使用"
    }
    val swapLabel = if (result.enableFloatingOverlay) {
        "悬浮窗自动防校验（退出游戏自动还原）"
    } else {
        "仅手动替换与还原"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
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
                    text = when {
                        isReplayMode -> "当前为预览模式，不会改动你现有的权限与偏好设置"
                        startAtQuizOnly -> "以下配置将在点击「应用配置」后立即生效"
                        else -> "以下配置将自动生效，也可以立即开始 1 分钟聚焦引导熟悉界面"
                    },
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                    color = WtmColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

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
                    SummaryRow(
                        label = "权限引擎",
                        value = modeLabel,
                        detail = modeHint
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = WtmColors.BorderSubtle)
                    SummaryRow(
                        label = "热替换方式",
                        value = swapLabel,
                        detail = if (result.enableFloatingOverlay) {
                            "启动前自动还原原版过校验，进大厅点悬浮按钮热替换"
                        } else {
                            "不启用悬浮窗，切回工具手动执行替换与还原"
                        }
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = WtmColors.BorderSubtle)
                    SummaryRow(
                        label = "下一步建议",
                        value = result.packIntent.label,
                        detail = result.packIntent.tip
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            when {
                isReplayMode -> {
                    ObsidianGradientButton(
                        text = "重播页面聚焦引导",
                        onClick = onStartSpotlightGuide,
                        height = 50.dp,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(
                        onClick = onCancelQuizOnly,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "关闭预览",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = WtmColors.TextSecondary
                        )
                    }
                }

                startAtQuizOnly -> {
                    ObsidianGradientButton(
                        text = "应用配置",
                        onClick = onSkipGuide,
                        height = 50.dp,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(
                        onClick = onCancelQuizOnly,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "取消",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = WtmColors.TextSecondary
                        )
                    }
                }

                else -> {
                    ObsidianGradientButton(
                        text = "应用配置并开始引导",
                        onClick = onStartSpotlightGuide,
                        height = 50.dp,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(
                        onClick = onSkipGuide,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "直接进入主界面",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = WtmColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(
    label: String,
    value: String,
    detail: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            color = WtmColors.TextMuted
        )
        Text(
            text = value,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = WtmColors.TextPrimary
        )
        Text(
            text = detail,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = WtmColors.TextSecondary
        )
    }
}
