package com.wtmt.voicechanger.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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

/**
 * Directional Liquid Glass specular rim brush (bright top-left specular edge -> soft middle -> refracted bottom-right).
 */
fun liquidGlassRimBrush(accent: Color? = null): Brush {
    val isLight = WtmColors.IsLight
    return if (accent != null) {
        if (isLight) {
            Brush.linearGradient(
                colors = listOf(
                    accent.copy(alpha = 0.48f),
                    accent.copy(alpha = 0.26f),
                    accent.copy(alpha = 0.20f),
                    accent.copy(alpha = 0.36f)
                )
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.45f),
                    accent.copy(alpha = 0.55f),
                    accent.copy(alpha = 0.16f),
                    Color.White.copy(alpha = 0.25f)
                )
            )
        }
    } else {
        if (isLight) {
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFF0F172A).copy(alpha = 0.11f),
                    Color(0xFF0F172A).copy(alpha = 0.06f),
                    Color(0xFF0F172A).copy(alpha = 0.08f),
                    Color(0xFF0F172A).copy(alpha = 0.13f)
                )
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.34f),
                    Color.White.copy(alpha = 0.08f),
                    Color.White.copy(alpha = 0.05f),
                    Color.White.copy(alpha = 0.20f)
                )
            )
        }
    }
}

fun liquidGlassSheenBrush(): Brush = if (WtmColors.IsLight) {
    Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.22f),
            Color.Transparent,
            Color.White.copy(alpha = 0.06f)
        )
    )
} else {
    Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.07f),
            Color.Transparent,
            Color.White.copy(alpha = 0.02f)
        )
    )
}

val LocalLiquidGlassEnabled = compositionLocalOf { true }

/**
 * Living Liquid Glass ambient canvas with gently drifting luminous orbs behind the frosted surfaces.
 * Falls back to a static low-power obsidian glow when Liquid Glass is turned off in Settings.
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

    val transition = rememberInfiniteTransition(label = "horizon_glow_ambient")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "horizon_phase"
    )
    val glowColor = WtmColors.TechYellow.copy(alpha = if (isLight) 0.16f else 0.22f)

    // Clean neutral canvas with a wide, gently breathing top horizon glow (no dots)
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(WtmColors.BgDark)
    ) {
        val center = Offset(
            x = size.width * (0.50f + 0.16f * cos(phase)),
            y = size.height * (-0.04f + 0.02f * sin(phase))
        )
        val radius = size.width * (0.95f + 0.08f * sin(phase))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(glowColor, Color.Transparent),
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )
    }
}

/**
 * Subtle top-lit rim brush for frosted glass: crisp whisper of light on the top edge that fades down the sides.
 */
fun frostedTopRimBrush(accent: Color? = null): Brush {
    val isLight = WtmColors.IsLight
    return if (accent != null) {
        Brush.verticalGradient(
            colors = listOf(
                accent.copy(alpha = if (isLight) 0.45f else 0.52f),
                accent.copy(alpha = if (isLight) 0.18f else 0.22f),
                accent.copy(alpha = if (isLight) 0.12f else 0.14f)
            )
        )
    } else if (isLight) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.92f),
                Color(0x12000000),
                Color(0x1C000000)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.07f),
                Color.White.copy(alpha = 0.03f)
            )
        )
    }
}

/**
 * Refined card surface:
 * - Liquid Glass ON: translucent frosted graphite/white fill with razor-thin 0.75dp top-lit rim (zero plastic face sheen).
 * - Liquid Glass OFF: pure matte surface with clean 0.75dp hairline border.
 * Supports thicker solid accent borders (borderWidth > 1.dp) for selected state.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color = WtmColors.BorderGlass,
    borderWidth: Dp = 1.dp,
    containerColor: Color = WtmColors.SurfaceGlass,
    shape: Shape = ObsidianShapes.CardLarge,
    content: @Composable () -> Unit
) {
    val liquidEnabled = LocalLiquidGlassEnabled.current
    val isLight = WtmColors.IsLight
    val isCustomAccentBorder = borderColor != WtmColors.BorderGlass && borderColor != WtmColors.BorderSubtle

    val resolvedFill = if (liquidEnabled) {
        when {
            isLight -> containerColor.copy(alpha = 0.82f)
            containerColor == WtmColors.SurfaceGlass -> WtmColors.SurfaceGlass
            containerColor == WtmColors.SurfaceGlassElevated -> WtmColors.SurfaceGlassElevated
            else -> containerColor.copy(alpha = 0.66f)
        }
    } else {
        when (containerColor) {
            WtmColors.SurfaceGlass -> WtmColors.SurfaceDark
            WtmColors.SurfaceGlassElevated -> WtmColors.SurfaceElevated
            else -> containerColor.copy(alpha = 1f)
        }
    }

    val resolvedBorder = when {
        borderWidth > 1.dp -> BorderStroke(borderWidth, borderColor)
        liquidEnabled -> BorderStroke(
            0.75.dp,
            frostedTopRimBrush(if (isCustomAccentBorder) borderColor else null)
        )
        isCustomAccentBorder -> BorderStroke(0.75.dp, borderColor.copy(alpha = if (isLight) 0.36f else 0.45f))
        else -> BorderStroke(0.75.dp, WtmColors.BorderSubtle)
    }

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

/**
 * Clean primary CTA button without fake plastic top-edge glint.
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
    val bgBrush = if (enabled) {
        Brush.horizontalGradient(listOf(WtmColors.GoldStart, WtmColors.GoldEnd))
    } else {
        Brush.horizontalGradient(listOf(WtmColors.SurfaceHighlight, WtmColors.SurfaceHighlight))
    }
    val contentColor = if (enabled) WtmColors.OnAccent else WtmColors.TextMuted

    val isLight = WtmColors.IsLight
    val shadowMod = if (isLight && enabled) {
        Modifier.shadow(
            elevation = 3.dp,
            shape = ObsidianShapes.ButtonPrimary,
            ambientColor = WtmColors.TechYellow.copy(alpha = 0.16f),
            spotColor = WtmColors.TechYellow.copy(alpha = 0.20f)
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .height(height)
            .then(shadowMod)
            .clip(ObsidianShapes.ButtonPrimary)
            .background(bgBrush)
            .alpha(if (enabled) 1f else 0.65f)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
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
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Clean matte pill segmented switcher with spring-animated sliding capsule and no click ripple mask.
 */
@Composable
fun <T> ObsidianSegmentedBar(
    items: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedIndex = items.indexOf(selected).coerceAtLeast(0)
    val isLight = WtmColors.IsLight

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(ObsidianShapes.Pill)
            .background(if (isLight) WtmColors.SurfaceHighlight.copy(alpha = 0.85f) else WtmColors.SurfaceDark)
            .border(0.75.dp, WtmColors.BorderSubtle, ObsidianShapes.Pill)
            .padding(4.dp)
    ) {
        val segmentWidth = maxWidth / items.size.coerceAtLeast(1)
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "seg_offset"
        )

        // Clean matte sliding pill
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .then(
                    if (isLight) {
                        Modifier.shadow(
                            elevation = 1.5.dp,
                            shape = ObsidianShapes.Pill,
                            ambientColor = Color(0x140F172A),
                            spotColor = Color(0x1A0F172A)
                        )
                    } else {
                        Modifier
                    }
                )
                .clip(ObsidianShapes.Pill)
                .background(if (isLight) Color.White else WtmColors.SurfaceHighlight)
                .then(
                    if (isLight) Modifier else Modifier.border(0.75.dp, WtmColors.BorderGlass, ObsidianShapes.Pill)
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
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) WtmColors.TechYellow else WtmColors.TextSecondary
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
    val transition = rememberInfiniteTransition(label = "audio_wave")
    val bar1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(340, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(510, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b3"
    )
    val bar4 by transition.animateFloat(
        initialValue = 0.75f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(380, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b4"
    )

    val heights = if (isActive) listOf(bar1, bar2, bar3, bar4) else listOf(0.3f, 0.5f, 0.35f, 0.25f)

    Row(
        modifier = modifier.height(14.dp),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        heights.forEach { frac ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .fillMaxHeight(frac)
                    .clip(ObsidianShapes.Pill)
                    .background(color)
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
            .background(color.copy(alpha = if (isPulsing) alpha else 1f))
    )
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    val isLight = WtmColors.IsLight
    Box(
        modifier = modifier
            .clip(ObsidianShapes.Pill)
            .background(color.copy(alpha = if (isLight) 0.11f else 0.14f))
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
                fontWeight = FontWeight.Bold,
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
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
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
                        fontWeight = FontWeight.Bold,
                        color = WtmColors.TextPrimary
                    )
                    if (task.progress in 0f..1f) {
                        Text(
                            text = "${(task.progress * 100).toInt()}%",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = WtmColors.TechYellow
                        )
                    }
                }
                if (task.progress in 0f..1f) {
                    LinearProgressIndicator(
                        progress = { task.progress },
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
                    color = WtmColors.TextSecondary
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
        modifier = modifier,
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
                if (isLight) Color(0x0D0F172A) else Color(0x14FFFFFF)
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
    iconTint: Color = WtmColors.TechYellow,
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
                fontWeight = FontWeight.Bold,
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
    val rimBrush = if (isLight) {
        Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = 0.16f), Color.Black.copy(alpha = 0.08f))
        )
    } else {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.10f))
        )
    }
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
                .border(1.dp, rimBrush, CircleShape),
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
    iconTint: Color = WtmColors.TechYellow,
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
                fontWeight = FontWeight.Bold,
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
            tonalElevation = 6.dp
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
