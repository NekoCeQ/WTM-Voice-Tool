package com.wtmt.voicechanger.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtmt.voicechanger.storage.AccessMode
import com.wtmt.voicechanger.ui.AppTab
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

enum class SpotlightTarget {
    TOP_PERMISSION_STATUS,
    HOME_HERO_CONSOLE,
    HOME_IMPORT_BUTTON,
    WORKSHOP_SEGMENT_BAR,
    SETTINGS_SHIZUKU_CARD,
    TOP_HELP_BUTTON
}

class SpotlightRegistry {
    private val latestBounds = HashMap<SpotlightTarget, Rect>()
    val bounds = mutableStateMapOf<SpotlightTarget, Rect>()

    @Volatile
    private var overlayActive = false

    private var _isPositioning by mutableStateOf(false)
    val isPositioning: Boolean
        get() = _isPositioning

    fun setPositioning(positioning: Boolean) {
        if (_isPositioning != positioning) {
            _isPositioning = positioning
        }
    }

    fun update(target: SpotlightTarget, rect: Rect) {
        if (rect.width <= 1f || rect.height <= 1f) return
        val prev = latestBounds[target]
        if (prev != null &&
            abs(prev.left - rect.left) < 0.5f &&
            abs(prev.top - rect.top) < 0.5f &&
            abs(prev.right - rect.right) < 0.5f &&
            abs(prev.bottom - rect.bottom) < 0.5f
        ) {
            return
        }
        latestBounds[target] = rect
        if (overlayActive) {
            bounds[target] = rect
        }
    }

    fun clear(target: SpotlightTarget) {
        latestBounds.remove(target)
        if (overlayActive) {
            bounds.remove(target)
        }
    }

    fun setOverlayActive(active: Boolean) {
        if (overlayActive == active) return
        overlayActive = active
        if (active) {
            bounds.clear()
            bounds.putAll(latestBounds)
        } else {
            _isPositioning = false
            bounds.clear()
        }
    }

    fun peek(target: SpotlightTarget): Rect? = latestBounds[target]
}

val LocalSpotlightRegistry = compositionLocalOf<SpotlightRegistry?> { null }

@Composable
fun Modifier.spotlightTarget(target: SpotlightTarget): Modifier {
    val registry = LocalSpotlightRegistry.current ?: return this
    DisposableEffect(registry, target) {
        onDispose { registry.clear(target) }
    }
    return this.onGloballyPositioned { coords ->
        if (coords.isAttached) {
            registry.update(target, coords.boundsInRoot())
        }
    }
}

data class SpotlightStepSpec(
    val target: SpotlightTarget,
    val tab: AppTab,
    val title: String,
    val body: String,
    val cornerRadiusDp: Float = 18f,
    val paddingDp: Float = 6f
)

fun buildSpotlightSteps(
    selectedMode: AccessMode,
    enableFloatingOverlay: Boolean = true
): List<SpotlightStepSpec> {
    val heroBody = if (enableFloatingOverlay) {
        "选好包后点「安全启动」，先原版通过开屏校验；务必等进入车库主大厅后再点边缘悬浮窗「替换语音」。若权限未就绪，稍后会引导你前往设置完成配置。"
    } else {
        "当前为仅手动模式：选好包后先原版进游戏过校验，等进入车库主大厅后再切回本工具手动执行替换与还原。若权限未就绪，稍后会引导你前往设置完成配置。"
    }
    val overlaySuffix = if (enableFloatingOverlay) "本页下方也可开启悬浮窗权限。" else ""
    val (modeTitle, modeBody) = when (selectedMode) {
        AccessMode.ROOT ->
            "配置权限引擎（Root）" to "点卡片内「申请 / 检测 Root」即可直接读写游戏目录；如需改用其他引擎可展开下方「切换其他权限引擎」。$overlaySuffix"
        AccessMode.WIRELESS_ADB ->
            "配置权限引擎（内置无线 ADB）" to "按卡片内步骤配对系统无线调试并激活离线守护（断 Wi-Fi 切流量请保持系统无线调试开关开启）；如需改用其他引擎可展开下方「切换其他权限引擎」。$overlaySuffix"
        else ->
            "配置权限引擎（Shizuku）" to "先在 Shizuku App 内启动服务，再点卡片内「申请 Shizuku 授权」；若想改用内置无线 ADB 或 Root，可展开下方「切换其他权限引擎」。$overlaySuffix"
    }

    return listOf(
        SpotlightStepSpec(
            target = SpotlightTarget.HOME_HERO_CONSOLE,
            tab = AppTab.HOME,
            title = "第一步：核心控制区与安全启动",
            body = heroBody,
            cornerRadiusDp = 22f
        ),
        SpotlightStepSpec(
            target = SpotlightTarget.HOME_IMPORT_BUTTON,
            tab = AppTab.HOME,
            title = "导入语音包与双槽叠加",
            body = "点「+ 导入」选择 ZIP、文件夹或 .bank 文件。首页支持同时选中 1 个车组语音包 + 1 个音效包双槽叠加，端游 ZIP 导入后会自动提示进入 PC 适配。",
            cornerRadiusDp = 999f
        ),
        SpotlightStepSpec(
            target = SpotlightTarget.WORKSHOP_SEGMENT_BAR,
            tab = AppTab.WORKSHOP,
            title = "工坊：PC 适配、自制与资源浏览",
            body = "点击上方分段栏切换：「PC 适配」无损移植端游包、「自制工坊」试听并替换单条音轨与调音量、「资源浏览」直连 WT Live 社区在线找资源。",
            cornerRadiusDp = 999f
        ),
        SpotlightStepSpec(
            target = SpotlightTarget.SETTINGS_SHIZUKU_CARD,
            tab = AppTab.SETTINGS,
            title = modeTitle,
            body = modeBody,
            cornerRadiusDp = 20f
        ),
        SpotlightStepSpec(
            target = SpotlightTarget.TOP_HELP_BUTTON,
            tab = AppTab.SETTINGS,
            title = "随时查阅教程与重播引导",
            body = "随时点击右上角「?」打开完整指引与常见问题，也可以在里面随时重播本次聚焦引导。",
            cornerRadiusDp = 999f
        )
    )
}

@Composable
fun SpotlightGuideOverlay(
    stepIndex: Int,
    steps: List<SpotlightStepSpec>,
    registry: SpotlightRegistry,
    isStorageReady: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onFinish: () -> Unit,
    onFinishAndOpenSettings: () -> Unit
) {
    val step = steps.getOrNull(stepIndex) ?: return
    val totalSteps = steps.size
    val isFirst = stepIndex == 0
    val isLast = stepIndex == totalSteps - 1

    BackHandler {
        if (isFirst) onSkip() else onPrev()
    }

    val density = LocalDensity.current
    val statusTopPx = WindowInsets.statusBars.getTop(density).toFloat()
    val navBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val horizontalMarginPx = with(density) { 16.dp.toPx() }
    val gapPx = with(density) { 14.dp.toPx() }
    val edgeMarginPx = with(density) { 12.dp.toPx() }
    val minClampPx = 4f
    val padPx = with(density) { step.paddingDp.dp.toPx() }
    val outerStrokePx = with(density) { 4.dp.toPx() }
    val innerStrokePx = with(density) { 1.75.dp.toPx() }

    var overlayOrigin by remember { mutableStateOf(Offset.Zero) }
    var overlaySize by remember { mutableStateOf(IntSize.Zero) }
    var bubbleHeightPx by remember { mutableIntStateOf(0) }
    var lastValidHoleRect by remember { mutableStateOf<Rect?>(null) }
    var lockedPlaceBelow by remember(stepIndex) { mutableStateOf<Boolean?>(null) }
    var lastTargetBubbleY by remember { mutableStateOf<Float?>(null) }

    val isPositioning = registry.isPositioning
    LaunchedEffect(stepIndex, isPositioning) {
        if (isPositioning) {
            // Hard safeguard so positioning state can never get stuck on rapid taps or cancellations
            delay(900L)
            registry.setPositioning(false)
        }
    }

    val rawRect = registry.bounds[step.target] ?: registry.peek(step.target)
    val clampedTargetRect = if (rawRect != null && overlaySize.width > 0 && overlaySize.height > 0) {
        val localLeft = (rawRect.left - overlayOrigin.x - padPx).coerceIn(minClampPx, overlaySize.width - minClampPx)
        val localTop = (rawRect.top - overlayOrigin.y - padPx).coerceIn(minClampPx, overlaySize.height - minClampPx)
        val localRight = (rawRect.right - overlayOrigin.x + padPx).coerceIn(localLeft + 1f, overlaySize.width - minClampPx)
        val maxHeight = overlaySize.height * 0.56f
        val localBottom = (rawRect.bottom - overlayOrigin.y + padPx)
            .coerceAtMost(localTop + maxHeight)
            .coerceIn(localTop + 1f, overlaySize.height - minClampPx)
        Rect(localLeft, localTop, localRight, localBottom)
    } else {
        null
    }

    if (clampedTargetRect != null) {
        lastValidHoleRect = clampedTargetRect
    }

    val fallbackCenterRect = if (overlaySize.width > 0 && overlaySize.height > 0) {
        val cx = overlaySize.width / 2f
        val cy = overlaySize.height / 2f
        Rect(cx, cy, cx, cy)
    } else {
        Rect.Zero
    }

    // Two-stage choreography:
    // - When switching tabs / scrolling (isPositioning == true): fade out frame & bubble, gently lighten scrim.
    // - Once settled (isPositioning == false): snap to the stationary target rect and converge/fade in cleanly.
    // - When moving between two visible targets on the same page: glide smoothly with animateTo.
    val holeTargetRect = clampedTargetRect ?: lastValidHoleRect ?: fallbackCenterRect
    val targetCornerRadiusPx = with(density) { step.cornerRadiusDp.dp.toPx() }
    val holeRectAnim = remember { Animatable(Rect.Zero, Rect.VectorConverter) }
    val holeCornerAnim = remember { Animatable(0f) }
    var holeInitialized by remember { mutableStateOf(false) }
    var holeWasPositioning by remember { mutableStateOf(false) }
    LaunchedEffect(holeTargetRect, targetCornerRadiusPx, isPositioning, clampedTargetRect) {
        if (isPositioning) {
            holeWasPositioning = true
            return@LaunchedEffect
        }
        val target = clampedTargetRect ?: return@LaunchedEffect
        if (!holeInitialized || holeWasPositioning) {
            holeRectAnim.snapTo(target)
            holeCornerAnim.snapTo(targetCornerRadiusPx)
            holeInitialized = true
            holeWasPositioning = false
        } else {
            coroutineScope {
                launch {
                    holeRectAnim.animateTo(
                        targetValue = target,
                        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
                    )
                }
                launch {
                    holeCornerAnim.animateTo(
                        targetValue = targetCornerRadiusPx,
                        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
                    )
                }
            }
        }
    }

    val maskBaseColor = if (WtmColors.IsLight) Color(0xFF141310) else Color.Black
    val maskAlphaState = animateFloatAsState(
        targetValue = if (isPositioning) {
            if (WtmColors.IsLight) 0.30f else 0.36f
        } else {
            if (WtmColors.IsLight) 0.62f else 0.72f
        },
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "spotlight_mask_alpha"
    )
    val contentAlphaState = animateFloatAsState(
        targetValue = if (isPositioning) 0f else 1f,
        animationSpec = tween(durationMillis = if (isPositioning) 180 else 320, easing = FastOutSlowInEasing),
        label = "spotlight_content_alpha"
    )
    val holeScaleState = animateFloatAsState(
        targetValue = if (isPositioning) 1.04f else 1f,
        animationSpec = tween(durationMillis = if (isPositioning) 180 else 340, easing = FastOutSlowInEasing),
        label = "spotlight_hole_scale"
    )
    val highlightColor = WtmColors.TechYellow

    val minBubbleY = statusTopPx + edgeMarginPx
    val maxBubbleBottom = (overlaySize.height - navBottomPx - edgeMarginPx).coerceAtLeast(minBubbleY + 1f)
    val maxValidY = (maxBubbleBottom - bubbleHeightPx).coerceAtLeast(minBubbleY)

    val targetBubbleY = if (clampedTargetRect != null && overlaySize.height > 0 && bubbleHeightPx > 0) {
        val spaceAbove = (clampedTargetRect.top - minBubbleY).coerceAtLeast(0f)
        val spaceBelow = (maxBubbleBottom - clampedTargetRect.bottom).coerceAtLeast(0f)
        val placeBelow = lockedPlaceBelow ?: (spaceBelow >= spaceAbove).also { lockedPlaceBelow = it }
        val preferredY = if (placeBelow) {
            clampedTargetRect.bottom + gapPx
        } else {
            clampedTargetRect.top - gapPx - bubbleHeightPx
        }
        preferredY.coerceIn(minBubbleY, maxValidY).also { lastTargetBubbleY = it }
    } else {
        lastTargetBubbleY?.coerceIn(minBubbleY, maxValidY) ?: run {
            val centered = (minBubbleY + maxBubbleBottom - bubbleHeightPx) / 2f
            centered.coerceIn(minBubbleY, maxValidY)
        }
    }

    // Hold Animatable<Float> and read .value only inside layout offset lambda to avoid recomposing GlassCard
    val bubbleYAnim = remember { Animatable(0f) }
    var bubbleYInitialized by remember { mutableStateOf(false) }
    var bubbleWasPositioning by remember { mutableStateOf(false) }
    LaunchedEffect(targetBubbleY, isPositioning, clampedTargetRect, bubbleHeightPx) {
        if (isPositioning) {
            bubbleWasPositioning = true
            return@LaunchedEffect
        }
        if (bubbleHeightPx <= 0) return@LaunchedEffect
        if (!bubbleYInitialized || bubbleWasPositioning) {
            bubbleYAnim.snapTo(targetBubbleY)
            bubbleYInitialized = true
            bubbleWasPositioning = false
        } else {
            bubbleYAnim.animateTo(
                targetValue = targetBubbleY,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
            )
        }
    }

    val currentOnNext by rememberUpdatedState(onNext)
    val currentOnFinish by rememberUpdatedState(onFinish)
    val tapSlopPx = with(density) { 8.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    overlayOrigin = coords.positionInRoot()
                    overlaySize = coords.size
                }
            }
            .pointerInput(isLast, isPositioning) {
                detectTapGestures { tapOffset ->
                    if (!isPositioning && holeInitialized && contentAlphaState.value > 0.6f) {
                        val hitRect = holeRectAnim.value.inflate(tapSlopPx)
                        if (hitRect.contains(tapOffset)) {
                            if (isLast) currentOnFinish() else currentOnNext()
                        }
                    }
                }
            }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        ) {
            drawRect(color = maskBaseColor.copy(alpha = maskAlphaState.value))

            val baseHole = holeRectAnim.value
            val contentAlpha = contentAlphaState.value
            if (holeInitialized && contentAlpha > 0.01f && baseHole.width > 2f && baseHole.height > 2f) {
                val scale = holeScaleState.value
                val scaledWidth = baseHole.width * scale
                val scaledHeight = baseHole.height * scale
                val topLeft = Offset(
                    baseHole.center.x - scaledWidth / 2f,
                    baseHole.center.y - scaledHeight / 2f
                )
                val holeSize = Size(scaledWidth, scaledHeight)
                val maxCorner = minOf(holeSize.width, holeSize.height) / 2f
                val safeCorner = minOf(holeCornerAnim.value, maxCorner).coerceAtLeast(0f)
                val radius = CornerRadius(safeCorner, safeCorner)

                drawRoundRect(
                    color = Color.Black.copy(alpha = contentAlpha),
                    topLeft = topLeft,
                    size = holeSize,
                    cornerRadius = radius,
                    blendMode = BlendMode.Clear
                )
                drawRoundRect(
                    color = highlightColor.copy(alpha = 0.22f * contentAlpha),
                    topLeft = topLeft,
                    size = holeSize,
                    cornerRadius = radius,
                    style = Stroke(width = outerStrokePx)
                )
                drawRoundRect(
                    color = highlightColor.copy(alpha = contentAlpha),
                    topLeft = topLeft,
                    size = holeSize,
                    cornerRadius = radius,
                    style = Stroke(width = innerStrokePx)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(0, bubbleYAnim.value.roundToInt()) }
                .graphicsLayer { alpha = contentAlphaState.value }
                .padding(horizontal = with(density) { horizontalMarginPx.toDp() }),
            contentAlignment = Alignment.TopCenter
        ) {
            GlassCard(
                containerColor = WtmColors.SurfaceElevated,
                borderColor = WtmColors.BorderGlass,
                shape = ObsidianShapes.CardLarge,
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .onSizeChanged { bubbleHeightPx = it.height }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = "步骤 ${stepIndex + 1} / $totalSteps",
                            color = WtmColors.TechYellow
                        )
                        TextButton(
                            onClick = onSkip,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text(
                                text = "跳过",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = WtmColors.TextSecondary
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = step.title,
                            fontSize = 16.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WtmColors.TextPrimary
                        )

                        Text(
                            text = step.body,
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp,
                            color = WtmColors.TextSecondary
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when {
                            isLast && !isStorageReady -> {
                                OutlinedButton(
                                    onClick = onFinish,
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .height(42.dp),
                                    shape = ObsidianShapes.ButtonCompact,
                                    contentPadding = PaddingValues(horizontal = 10.dp)
                                ) {
                                    Text(
                                        text = "返回首页",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = WtmColors.TextSecondary,
                                        maxLines = 1
                                    )
                                }
                                ObsidianGradientButton(
                                    text = "开始配置权限",
                                    onClick = onFinishAndOpenSettings,
                                    height = 42.dp,
                                    modifier = Modifier.weight(1.1f)
                                )
                            }

                            isLast -> {
                                OutlinedButton(
                                    onClick = onPrev,
                                    modifier = Modifier
                                        .weight(0.85f)
                                        .height(42.dp),
                                    shape = ObsidianShapes.ButtonCompact,
                                    contentPadding = PaddingValues(horizontal = 10.dp)
                                ) {
                                    Text(
                                        text = "上一步",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = WtmColors.TextSecondary,
                                        maxLines = 1
                                    )
                                }
                                ObsidianGradientButton(
                                    text = "开始使用",
                                    onClick = onFinish,
                                    height = 42.dp,
                                    modifier = Modifier.weight(1.15f)
                                )
                            }

                            else -> {
                                if (!isFirst) {
                                    OutlinedButton(
                                        onClick = onPrev,
                                        modifier = Modifier
                                            .weight(0.85f)
                                            .height(42.dp),
                                        shape = ObsidianShapes.ButtonCompact,
                                        contentPadding = PaddingValues(horizontal = 10.dp)
                                    ) {
                                        Text(
                                            text = "上一步",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = WtmColors.TextSecondary,
                                            maxLines = 1
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(0.85f))
                                }
                                ObsidianGradientButton(
                                    text = "下一步",
                                    onClick = onNext,
                                    height = 42.dp,
                                    modifier = Modifier.weight(1.15f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
