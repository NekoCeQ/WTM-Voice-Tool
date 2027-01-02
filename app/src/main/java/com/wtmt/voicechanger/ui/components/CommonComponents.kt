package com.wtmt.voicechanger.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtmt.voicechanger.R
import com.wtmt.voicechanger.data.PackContentCategory
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.wtmt.voicechanger.ui.BusyTask
import com.wtmt.voicechanger.ui.ToastLevel
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
import com.wtmt.voicechanger.ui.theme.WtmSpacing
import java.util.Locale

fun formatFileSize(bytes: Long): String {
    if (bytes < 0) return "0 B"
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }
}

fun formatDuration(seconds: Double): String {
    if (seconds <= 0.0) return "0.0s"
    val totalMs = (seconds * 1000).toLong()
    val mins = totalMs / 60_000
    val secs = (totalMs % 60_000) / 1000.0
    return if (mins > 0) {
        String.format(Locale.US, "%d:%04.1f", mins, secs)
    } else {
        String.format(Locale.US, "%.1fs", secs)
    }
}

val LocalLiquidGlassEnabled = compositionLocalOf { true }

/**
 * Ambient obsidian canvas with a subtle static top glow when Liquid Glass is enabled.
 */
@Composable
fun ObsidianAmbientBackground(modifier: Modifier = Modifier) {
    val liquidEnabled = LocalLiquidGlassEnabled.current
    val isLight = WtmColors.IsLight
    if (!liquidEnabled) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(WtmColors.BgDark)
        )
        return
    }

    val glowColor = WtmColors.TechYellow.copy(alpha = if (isLight) 0.06f else 0.08f)

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .background(WtmColors.BgDark)
            .drawWithCache {
                val center = Offset(
                    x = size.width * 0.5f,
                    y = -size.width * 0.15f
                )
                val radius = size.width * 1.1f
                val brush = Brush.radialGradient(
                    colors = listOf(glowColor, Color.Transparent),
                    center = center,
                    radius = radius
                )
                onDrawBehind {
                    drawCircle(
                        brush = brush,
                        radius = radius,
                        center = center
                    )
                }
            }
    )
}

/**
 * Refined card surface:
 * - Liquid Glass ON: high-opacity frosted graphite/white fill with uniform 0.75dp border.
 * - Liquid Glass OFF: solid matte surface with uniform 0.75dp border.
 * Supports thicker solid accent borders (borderWidth > 1.dp) for selected state.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color = WtmColors.BorderGlass,
    borderWidth: Dp = 1.dp,
    containerColor: Color = WtmColors.SurfaceGlass,
    shape: Shape = ObsidianShapes.CardLarge,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val liquidEnabled = LocalLiquidGlassEnabled.current
    val isAccentBorder = borderColor != WtmColors.BorderGlass &&
        borderColor != WtmColors.BorderSubtle &&
        borderColor != WtmColors.BorderBright

    val resolvedFill = if (liquidEnabled) {
        when (containerColor) {
            WtmColors.SurfaceGlass -> WtmColors.SurfaceGlass
            WtmColors.SurfaceGlassElevated -> WtmColors.SurfaceGlassElevated
            else -> containerColor
        }
    } else {
        when (containerColor) {
            WtmColors.SurfaceGlass -> WtmColors.SurfaceDark
            WtmColors.SurfaceGlassElevated -> WtmColors.SurfaceElevated
            else -> if (containerColor.alpha < 1f) {
                containerColor.compositeOver(WtmColors.SurfaceDark)
            } else {
                containerColor
            }
        }
    }

    val resolvedBorder = when {
        borderWidth > 1.dp -> BorderStroke(1.5.dp, borderColor)
        isAccentBorder -> BorderStroke(1.dp, borderColor.copy(alpha = 0.5f))
        else -> BorderStroke(0.75.dp, WtmColors.BorderSubtle)
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = resolvedFill,
            border = resolvedBorder,
            shadowElevation = 0.dp
        ) {
            content()
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = resolvedFill,
            border = resolvedBorder,
            shadowElevation = 0.dp
        ) {
            content()
        }
    }
}

/**
 * Clean solid-accent primary CTA button with native ripple and zero gradient/shadow.
 */
@Composable
fun ObsidianGradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 50.dp
) {
    val container = if (enabled) WtmColors.TechYellow else WtmColors.SurfaceHighlight
    val contentColor = if (enabled) WtmColors.OnAccent else WtmColors.TextMuted

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(height),
        shape = ObsidianShapes.ButtonPrimary,
        color = container,
        contentColor = contentColor,
        shadowElevation = 0.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = text,
                    color = contentColor,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Clean matte pill segmented switcher with optional live pager fraction sync.
 */
@Composable
fun <T> ObsidianSegmentedBar(
    items: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    pageFractionProvider: (() -> Float)? = null
) {
    val selectedIndex = items.indexOf(selected).coerceAtLeast(0)
    val isLight = WtmColors.IsLight
    val trackBg = animateColorAsState(
        targetValue = if (isLight) WtmColors.SurfaceHighlight else Color(0xFF0E0E12),
        animationSpec = tween(260),
        label = "seg_track_bg"
    ).value
    val thumbBg = animateColorAsState(
        targetValue = if (isLight) WtmColors.SurfaceElevated else Color(0xFF2B2B34),
        animationSpec = tween(260),
        label = "seg_thumb_bg"
    ).value

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(ObsidianShapes.Pill)
            .background(trackBg)
            .border(0.75.dp, WtmColors.BorderGlass, ObsidianShapes.Pill)
            .padding(4.dp)
    ) {
        val segmentWidth = maxWidth / items.size.coerceAtLeast(1)
        val animatedIndexState = animateFloatAsState(
            targetValue = selectedIndex.toFloat(),
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "seg_index"
        )

        Box(
            modifier = Modifier
                .graphicsLayer {
                    val maxIdx = (items.size - 1).coerceAtLeast(0).toFloat()
                    val frac = (pageFractionProvider?.invoke() ?: animatedIndexState.value).coerceIn(0f, maxIdx)
                    translationX = frac * size.width
                }
                .width(segmentWidth)
                .fillMaxHeight()
                .then(
                    if (isLight) {
                        Modifier.shadow(
                            elevation = 1.5.dp,
                            shape = ObsidianShapes.Pill,
                            ambientColor = Color(0x183D3529),
                            spotColor = Color(0x203D3529)
                        )
                    } else {
                        Modifier
                    }
                )
                .clip(ObsidianShapes.Pill)
                .background(thumbBg)
                .border(
                    width = if (isLight) 0.5.dp else 0.75.dp,
                    color = if (isLight) WtmColors.BorderSubtle else WtmColors.BorderGlass,
                    shape = ObsidianShapes.Pill
                )
        )

        Row(modifier = Modifier.fillMaxSize()) {
            items.forEach { item ->
                val isSelected = item == selected
                val interactionSource = remember(item) { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(ObsidianShapes.Pill)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null
                        ) { onSelect(item) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labelOf(item),
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) WtmColors.TextPrimary else WtmColors.TextSecondary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun AnimatedAudioWave(
    color: Color = WtmColors.SignalGreen,
    isActive: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (!isActive) {
        val staticFracs = remember { floatArrayOf(0.30f, 0.50f, 0.35f, 0.25f) }
        Canvas(modifier = modifier.size(width = 18.dp, height = 14.dp)) {
            val barWidth = 2.5.dp.toPx()
            val gap = 2.5.dp.toPx()
            val corner = CornerRadius(barWidth / 2f, barWidth / 2f)
            for (i in staticFracs.indices) {
                val h = size.height * staticFracs[i]
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x = i * (barWidth + gap), y = size.height - h),
                    size = Size(width = barWidth, height = h),
                    cornerRadius = corner
                )
            }
        }
        return
    }

    val transition = rememberInfiniteTransition(label = "audio_wave")
    val bar1State = transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b1"
    )
    val bar2State = transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(340, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b2"
    )
    val bar3State = transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(510, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b3"
    )
    val bar4State = transition.animateFloat(
        initialValue = 0.75f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(380, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b4"
    )

    Canvas(modifier = modifier.size(width = 18.dp, height = 14.dp)) {
        val barWidth = 2.5.dp.toPx()
        val gap = 2.5.dp.toPx()
        val corner = CornerRadius(barWidth / 2f, barWidth / 2f)
        val fracs = floatArrayOf(bar1State.value, bar2State.value, bar3State.value, bar4State.value)
        for (i in fracs.indices) {
            val h = size.height * fracs[i]
            drawRoundRect(
                color = color,
                topLeft = Offset(x = i * (barWidth + gap), y = size.height - h),
                size = Size(width = barWidth, height = h),
                cornerRadius = corner
            )
        }
    }
}

@Composable
fun PulsingStatusDot(
    color: Color,
    isPulsing: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (!isPulsing) {
        Box(
            modifier = modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        return
    }
    val transition = rememberInfiniteTransition(label = "pulse_dot")
    val alpha by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "dot_alpha"
    )
    Box(
        modifier = modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = alpha))
    )
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(ObsidianShapes.Pill)
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = WtmColors.TextPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = WtmColors.TextSecondary
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun SheetActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    tint: Color = WtmColors.TextPrimary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ObsidianShapes.ButtonPrimary)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.14f))
                .border(0.75.dp, tint.copy(alpha = 0.25f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (tint == WtmColors.AlertCrimson) WtmColors.AlertCrimson else WtmColors.TextPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = WtmColors.TextSecondary
                )
            }
        }
    }
}

class LeveledSnackbarVisuals(
    override val message: String,
    val level: ToastLevel,
    override val actionLabel: String? = null,
    override val withDismissAction: Boolean = false,
    override val duration: SnackbarDuration = SnackbarDuration.Short
) : SnackbarVisuals

@Composable
fun ObsidianSnackbar(
    snackbarData: SnackbarData,
    modifier: Modifier = Modifier
) {
    val msg = snackbarData.visuals.message
    val level = (snackbarData.visuals as? LeveledSnackbarVisuals)?.level ?: ToastLevel.INFO
    val dotColor = when (level) {
        ToastLevel.ERROR -> WtmColors.AlertCrimson
        ToastLevel.WARNING -> WtmColors.WarningAmber
        ToastLevel.SUCCESS -> WtmColors.SignalGreen
        ToastLevel.INFO -> WtmColors.TechYellow
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = ObsidianShapes.CardMedium,
        color = WtmColors.SurfaceElevated,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.45f)),
        shadowElevation = 12.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = WtmColors.TextPrimary,
                lineHeight = 18.sp,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun BusyOverlayDialog(
    task: BusyTask,
    onCancel: (() -> Unit)? = null
) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 400.dp),
                shape = ObsidianShapes.CardLarge,
                color = WtmColors.SurfaceElevated,
                border = BorderStroke(1.dp, WtmColors.TechYellow.copy(alpha = 0.55f)),
                shadowElevation = 16.dp
            ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = WtmColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (task.progress in 0f..1f) {
                        Text(
                            text = "${(task.progress * 100).toInt()}%",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = WtmColors.TechYellow
                        )
                    }
                }
                if (task.progress in 0f..1f) {
                    val smoothProgress by animateFloatAsState(
                        targetValue = task.progress.coerceIn(0f, 1f),
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                        label = "busy_dialog_progress"
                    )
                    LinearProgressIndicator(
                        progress = { smoothProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(ObsidianShapes.Pill),
                        color = WtmColors.TechYellow,
                        trackColor = WtmColors.BgDark
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(ObsidianShapes.Pill),
                        color = WtmColors.TechYellow,
                        trackColor = WtmColors.BgDark
                    )
                }
                Text(
                    text = task.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = WtmColors.TextSecondary,
                    minLines = 2,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                if (task.cancellable && onCancel != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        OutlinedButton(
                            onClick = onCancel,
                            shape = ObsidianShapes.Pill,
                            border = BorderStroke(1.dp, WtmColors.AlertCrimson.copy(alpha = 0.55f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = WtmColors.AlertCrimson),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "终止任务",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

/**
 * Compact 4-mode indicator strip (陆战 / 空战 / 海战 / 音效).
 * Borderless restrained micro-pills: matched categories show a crisp dot and readable ink; unmatched ones stay quiet.
 */
@Composable
fun PackCategoryIndicatorRow(
    categories: Set<PackContentCategory>,
    modifier: Modifier = Modifier
) {
    val isLight = WtmColors.IsLight
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PackContentCategory.entries.forEach { cat ->
            val lit = cat in categories
            val dotColor = when (cat) {
                PackContentCategory.GROUND -> WtmColors.SignalGreen
                PackContentCategory.AIR -> WtmColors.ElectricCyan
                PackContentCategory.NAVAL -> WtmColors.PurpleTag
                PackContentCategory.CANNON -> WtmColors.WarningAmber
            }
            val bgColor = if (lit) {
                if (isLight) WtmColors.SurfaceHighlight.copy(alpha = 0.75f) else Color(0x14FFFFFF)
            } else {
                Color.Transparent
            }
            val textColor = if (lit) WtmColors.TextPrimary else WtmColors.TextMuted.copy(alpha = 0.45f)

            Row(
                modifier = Modifier
                    .clip(ObsidianShapes.Pill)
                    .background(bgColor)
                    .padding(horizontal = if (lit) 8.dp else 4.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(if (lit) dotColor else WtmColors.TextMuted.copy(alpha = 0.28f))
                )
                Text(
                    text = cat.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (lit) FontWeight.SemiBold else FontWeight.Normal,
                    color = textColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

/**
 * Reusable centered empty/blocked state card with icon, title, description, and optional CTA button.
 */
@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    iconTint: Color = WtmColors.TextSecondary,
    titleColor: Color = WtmColors.TextPrimary,
    actionLabel: String? = null,
    actionIcon: ImageVector? = null,
    primaryAction: Boolean = false,
    onActionClick: (() -> Unit)? = null
) {
    GlassCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(iconTint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = WtmColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 280.dp)
            )
            if (actionLabel != null && onActionClick != null) {
                Spacer(Modifier.height(4.dp))
                if (primaryAction) {
                    ObsidianGradientButton(
                        text = actionLabel,
                        icon = actionIcon,
                        onClick = onActionClick,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedButton(
                        onClick = onActionClick,
                        shape = ObsidianShapes.ButtonPrimary
                    ) {
                        if (actionIcon != null) {
                            Icon(actionIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(actionLabel, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
fun CircularCloseButton(
    onClick: () -> Unit,
    contentDescription: String = "关闭",
    modifier: Modifier = Modifier
) {
    val isLight = WtmColors.IsLight
    val bgColor = if (isLight) Color.Black.copy(alpha = 0.045f) else Color.White.copy(alpha = 0.06f)
    val iconTint = WtmColors.TextPrimary.copy(alpha = if (isLight) 0.78f else 0.80f)
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .size(40.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 20.dp),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(bgColor)
                .border(0.75.dp, WtmColors.BorderSubtle, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun SheetHeader(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = WtmColors.TextSecondary,
    trailing: (@Composable () -> Unit)? = null,
    onClose: () -> Unit,
    closeContentDescription: String = "关闭",
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WtmSpacing.sm)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = WtmColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = WtmColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
        CircularCloseButton(
            onClick = onClose,
            contentDescription = closeContentDescription
        )
    }
}

@Composable
fun NonDraggableBottomSheetDialog(
    onDismissRequest: () -> Unit,
    heightFraction: Float = 0.82f,
    content: @Composable () -> Unit
) {
    // Capture the host Activity's true navigation bar height before entering the separate Dialog window.
    val hostNavBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val maxSheetHeight = (LocalConfiguration.current.screenHeightDp * heightFraction).dp
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let { w ->
                w.setGravity(android.view.Gravity.BOTTOM)
                w.setLayout(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                )
                w.setBackgroundDrawableResource(android.R.color.transparent)
                w.setDimAmount(0.56f)
                w.setWindowAnimations(R.style.WtmBottomSheetWindowAnim)
                @Suppress("DEPRECATION")
                w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            }
        }
        val enterProgress = remember { Animatable(1f) }
        LaunchedEffect(Unit) {
            enterProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
            )
        }
        val dialogNavBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val effectiveBottomInset = if (hostNavBarBottom >= dialogNavBarBottom) {
            hostNavBarBottom
        } else {
            dialogNavBarBottom
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationY = size.height * enterProgress.value
                    alpha = 1f - 0.15f * enterProgress.value
                }
                .imePadding()
                .heightIn(max = maxSheetHeight),
            color = WtmColors.SurfaceElevated,
            shape = ObsidianShapes.SheetTop,
            tonalElevation = 0.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = effectiveBottomInset)
            ) {
                content()
            }
        }
    }
}

/**
 * Distinct inner card / recessed field fill inside elevated sheets, dialogs, and cards.
 */
@Composable
fun sheetInnerCardColor(): Color =
    animateColorAsState(
        targetValue = if (WtmColors.IsLight) Color(0xFFF1ECE0) else WtmColors.SurfaceDark,
        animationSpec = tween(260),
        label = "sheet_inner_card"
    ).value

/**
 * Unified FilterChip colors with solid pill fill so unselected chips never float bare over canvas/sheets.
 */
@Composable
fun wtmFilterChipColors(inSheetOrCard: Boolean = false): SelectableChipColors {
    val unselectedFill = if (inSheetOrCard) sheetInnerCardColor() else WtmColors.SurfaceDark
    return FilterChipDefaults.filterChipColors(
        containerColor = unselectedFill,
        labelColor = WtmColors.TextSecondary,
        iconColor = WtmColors.TextSecondary,
        disabledContainerColor = unselectedFill.copy(alpha = 0.55f),
        disabledLabelColor = WtmColors.TextMuted,
        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
        disabledSelectedContainerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
    )
}

@Composable
fun wtmFilterChipBorder(selected: Boolean, enabled: Boolean = true): BorderStroke = when {
    !enabled -> BorderStroke(0.75.dp, WtmColors.BorderSubtle)
    selected -> BorderStroke(
        0.75.dp,
        WtmColors.TechYellow.copy(alpha = if (WtmColors.IsLight) 0.50f else 0.45f)
    )
    else -> BorderStroke(0.75.dp, WtmColors.BorderGlass)
}

@Composable
fun wtmOutlinedTextFieldColors(containerColor: Color = sheetInnerCardColor()): TextFieldColors =
    OutlinedTextFieldDefaults.colors(
        focusedContainerColor = containerColor,
        unfocusedContainerColor = containerColor,
        disabledContainerColor = containerColor.copy(alpha = 0.6f),
        focusedBorderColor = WtmColors.TechYellow,
        unfocusedBorderColor = WtmColors.BorderGlass
    )

private val HorizontalOverscrollConsumer = object : NestedScrollConnection {
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource
    ): Offset = Offset(x = available.x, y = 0f)

    override suspend fun onPostFling(
        consumed: Velocity,
        available: Velocity
    ): Velocity = Velocity(x = available.x, y = 0f)
}

fun Modifier.consumeHorizontalOverscroll(): Modifier =
    this.nestedScroll(HorizontalOverscrollConsumer)

@Composable
fun WtmAppLauncherIcon(
    modifier: Modifier = Modifier,
    size: Dp = 76.dp,
    cornerRadius: Dp = 22.dp
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .border(1.dp, WtmColors.BorderGlass, shape),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_launcher_background),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .scale(1.36f)
        )
        Image(
            painter = painterResource(id = R.drawable.ic_launcher_foreground),
            contentDescription = "WTMVoiceTool 图标",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .scale(1.36f)
        )
    }
}
