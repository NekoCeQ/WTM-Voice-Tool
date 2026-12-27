package com.wtmt.voicechanger.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.wtmt.voicechanger.ui.AppTab
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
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

val WtmSpotlightSteps: List<SpotlightStepSpec> = listOf(
    SpotlightStepSpec(
        target = SpotlightTarget.TOP_PERMISSION_STATUS,
        tab = AppTab.HOME,
        title = "第一步：查看与配置权限",
        body = "点击右上角权限胶囊可直达「设置 → 权限引擎」。免 Root 优先推荐「Shizuku」，也可选「内置无线 ADB」；已 Root 直接选「Root」。配置就绪后胶囊会变为绿色。",
        cornerRadiusDp = 999f
    ),
    SpotlightStepSpec(
        target = SpotlightTarget.HOME_HERO_CONSOLE,
        tab = AppTab.HOME,
        title = "核心控制区：安全启动与大厅热替换",
        body = "选好包后点「安全启动」，工具会先用原版语音通过游戏开屏校验。务必等进入游戏车库主大厅后，再轻点屏幕边缘悬浮窗「替换语音」，变绿即生效。",
        cornerRadiusDp = 22f
    ),
    SpotlightStepSpec(
        target = SpotlightTarget.HOME_IMPORT_BUTTON,
        tab = AppTab.HOME,
        title = "导入语音包与双槽叠加",
        body = "点「+ 导入」可选择 ZIP、文件夹或 .bank 文件。首页支持同时选中 1 个车组语音包 + 1 个音效包叠加生效；端游 ZIP 导入后会自动提示进入 PC 适配。",
        cornerRadiusDp = 999f
    ),
    SpotlightStepSpec(
        target = SpotlightTarget.WORKSHOP_SEGMENT_BAR,
        tab = AppTab.WORKSHOP,
        title = "工坊：PC 端游适配与自制工坊",
        body = "点击上方分段栏或左右滑动即可切换：「PC 适配」可将端游语言包/音效包无损移植到手游；「自制工坊」可试听并替换单条音轨、调节音量。",
        cornerRadiusDp = 999f
    ),
    SpotlightStepSpec(
        target = SpotlightTarget.SETTINGS_SHIZUKU_CARD,
        tab = AppTab.SETTINGS,
        title = "免 Root 优先推荐 Shizuku",
        body = "先在 Shizuku App 内启动服务，再点此卡片完成授权即可读写游戏目录。不想装 Shizuku 可选下方「内置无线 ADB」；已 Root 机型直接选「Root」。下方还可开启悬浮窗权限。",
        cornerRadiusDp = 20f
    ),
    SpotlightStepSpec(
        target = SpotlightTarget.TOP_HELP_BUTTON,
        tab = AppTab.HOME,
        title = "随时查阅教程与重播引导",
        body = "遇到替换无声、成员组国籍设置或端游适配疑问，随时点击右上角「?」打开新手完整指引与常见问题，也可以在里面随时重新播放本次聚焦引导。",
        cornerRadiusDp = 999f
    )
)

@Composable
fun SpotlightGuideOverlay(
    stepIndex: Int,
    registry: SpotlightRegistry,
    isStorageReady: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onFinish: () -> Unit,
    onFinishAndOpenSettings: () -> Unit
) {
    val step = WtmSpotlightSteps.getOrNull(stepIndex) ?: return
    val totalSteps = WtmSpotlightSteps.size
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

    val fallbackCenterRect = if (overlaySize.width > 0 && overlaySize.height > 0) {
        val cx = overlaySize.width / 2f
        val cy = overlaySize.height / 2f
        Rect(cx, cy, cx, cy)
    } else {
        Rect.Zero
    }

    val animatedHoleRect by animateRectAsState(
        targetValue = clampedTargetRect ?: fallbackCenterRect,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "spotlight_hole_rect"
    )

    val maskColor = if (WtmColors.IsLight) {
        Color(0xFF141310).copy(alpha = 0.62f)
    } else {
        Color.Black.copy(alpha = 0.72f)
    }
    val highlightColor = WtmColors.TechYellow
    val cornerRadiusPx = with(density) { step.cornerRadiusDp.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    overlayOrigin = coords.positionInRoot()
                    overlaySize = coords.size
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { /* consume touches to prevent accidental pass-through */ }
            }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        ) {
            drawRect(color = maskColor)

            if (clampedTargetRect != null && animatedHoleRect.width > 2f && animatedHoleRect.height > 2f) {
                val topLeft = Offset(animatedHoleRect.left, animatedHoleRect.top)
                val holeSize = Size(animatedHoleRect.width, animatedHoleRect.height)
                val maxCorner = minOf(holeSize.width, holeSize.height) / 2f
                val safeCorner = minOf(cornerRadiusPx, maxCorner).coerceAtLeast(0f)
                val radius = CornerRadius(safeCorner, safeCorner)

                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = topLeft,
                    size = holeSize,
                    cornerRadius = radius,
                    blendMode = BlendMode.Clear
                )
                drawRoundRect(
                    color = highlightColor.copy(alpha = 0.22f),
                    topLeft = topLeft,
                    size = holeSize,
                    cornerRadius = radius,
                    style = Stroke(width = outerStrokePx)
                )
                drawRoundRect(
                    color = highlightColor,
                    topLeft = topLeft,
                    size = holeSize,
                    cornerRadius = radius,
                    style = Stroke(width = innerStrokePx)
                )
            }
        }

        val minBubbleY = statusTopPx + edgeMarginPx
        val maxBubbleBottom = (overlaySize.height - navBottomPx - edgeMarginPx).coerceAtLeast(minBubbleY + 1f)
        val bubbleY = if (clampedTargetRect != null && overlaySize.height > 0 && bubbleHeightPx > 0) {
            val spaceAbove = (clampedTargetRect.top - minBubbleY).coerceAtLeast(0f)
            val spaceBelow = (maxBubbleBottom - clampedTargetRect.bottom).coerceAtLeast(0f)
            val preferredY = if (spaceBelow >= spaceAbove) {
                clampedTargetRect.bottom + gapPx
            } else {
                clampedTargetRect.top - gapPx - bubbleHeightPx
            }
            val maxValidY = (maxBubbleBottom - bubbleHeightPx).coerceAtLeast(minBubbleY)
            preferredY.coerceIn(minBubbleY, maxValidY)
        } else {
            val centered = (minBubbleY + maxBubbleBottom - bubbleHeightPx) / 2f
            val maxValidY = (maxBubbleBottom - bubbleHeightPx).coerceAtLeast(minBubbleY)
            centered.coerceIn(minBubbleY, maxValidY)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(0, bubbleY.roundToInt()) }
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
                                        text = "留在首页",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = WtmColors.TextSecondary,
                                        maxLines = 1
                                    )
                                }
                                ObsidianGradientButton(
                                    text = "去配置权限",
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
