package com.wtmt.voicechanger.ui.components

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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtmt.voicechanger.data.PackContentCategory
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wtmt.voicechanger.ui.BusyTask
import com.wtmt.voicechanger.ui.theme.ObsidianShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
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
            Color.White.copy(alpha = 0.52f),
            Color.Transparent,
            Color.White.copy(alpha = 0.14f)
        )
    )
} else {
    Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.12f),
            Color.White.copy(alpha = 0.03f),
            Color.White.copy(alpha = 0.06f)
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
    if (!liquidEnabled) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(WtmColors.BgDark)
                .background(
                    Brush.radialGradient(
                        colors = listOf(WtmColors.AmbientGold.copy(alpha = 0.12f), Color.Transparent),
                        center = Offset(540f, 0f),
                        radius = 850f
                    )
                )
        )
        return
    }

    val transition = rememberInfiniteTransition(label = "liquid_ambient")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_phase"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(WtmColors.BgDark)
    ) {
        val w = size.width
        val h = size.height

        // Top warm gold ambient orb
        val goldCenter = Offset(
            x = w * (0.62f + 0.12f * cos(phase)),
            y = h * (0.08f + 0.04f * sin(phase))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(WtmColors.AmbientGold, Color.Transparent),
                center = goldCenter,
                radius = w * 0.85f
            ),
            radius = w * 0.85f,
            center = goldCenter
        )

        // Mid-left electric cyan orb
        val cyanCenter = Offset(
            x = w * (0.14f + 0.10f * sin(phase * 0.8f)),
            y = h * (0.42f + 0.06f * cos(phase * 0.8f))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(WtmColors.AmbientIndigo, Color.Transparent),
                center = cyanCenter,
                radius = w * 0.72f
            ),
            radius = w * 0.72f,
            center = cyanCenter
        )

        // Bottom-right subtle violet/gold orb (gives rich refraction through the floating bottom dock!)
        val bottomCenter = Offset(
            x = w * (0.76f + 0.10f * cos(phase + 1.8f)),
            y = h * (0.90f + 0.04f * sin(phase + 1.8f))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(WtmColors.AmbientViolet, Color.Transparent),
                center = bottomCenter,
                radius = w * 0.78f
            ),
            radius = w * 0.78f,
            center = bottomCenter
        )
    }
}

/**
 * Multi-layer Liquid Glass card with translucent smoked tint, internal vertical glass sheen,
 * and directional diagonal specular rim lighting.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color = WtmColors.BorderGlass,
    containerColor: Color = WtmColors.SurfaceGlass,
    shape: Shape = ObsidianShapes.CardLarge,
    content: @Composable () -> Unit
) {
    val liquidEnabled = LocalLiquidGlassEnabled.current
    val isLight = WtmColors.IsLight
    if (!liquidEnabled) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = if (containerColor == WtmColors.SurfaceGlass) WtmColors.SurfaceDark else containerColor.copy(alpha = 1f),
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = if (isLight) 1.5.dp else 0.dp
        ) {
            content()
        }
        return
    }

    val isCustomAccentBorder = borderColor != WtmColors.BorderGlass && borderColor != WtmColors.BorderSubtle
    val rimBrush = if (isCustomAccentBorder) liquidGlassRimBrush(borderColor) else liquidGlassRimBrush(null)
    val glassFill = when {
        isLight && containerColor.alpha > 0.92f -> containerColor.copy(alpha = 0.94f)
        !isLight && containerColor.alpha > 0.92f -> containerColor.copy(alpha = 0.72f)
        else -> containerColor
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = glassFill,
        border = BorderStroke(1.dp, rimBrush),
        shadowElevation = if (isLight) 2.dp else 0.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(liquidGlassSheenBrush())
        ) {
            content()
        }
    }
}

/**
 * Signature warm-gold liquid gradient CTA button with crisp top specular glint.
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
            elevation = 6.dp,
            shape = ObsidianShapes.ButtonPrimary,
            ambientColor = WtmColors.TechYellow.copy(alpha = 0.22f),
            spotColor = WtmColors.TechYellow.copy(alpha = 0.28f)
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
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (enabled) (if (isLight) 0.28f else 0.55f) else 0.12f),
                        Color.Transparent
                    )
                ),
                shape = ObsidianShapes.ButtonPrimary
            )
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
 * Liquid Glass pill segmented switcher with spring-animated sliding glass indicator.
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
            .height(46.dp)
            .clip(ObsidianShapes.Pill)
            .background(if (isLight) Color(0xFFDCE4EF).copy(alpha = 0.85f) else WtmColors.SurfaceGlass)
            .then(if (isLight) Modifier else Modifier.background(liquidGlassSheenBrush()))
            .border(
                width = 1.dp,
                brush = if (isLight) {
                    Brush.linearGradient(listOf(Color(0x160F172A), Color(0x0D0F172A)))
                } else {
                    liquidGlassRimBrush()
                },
                shape = ObsidianShapes.Pill
            )
            .padding(4.dp)
    ) {
        val segmentWidth = maxWidth / items.size.coerceAtLeast(1)
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "seg_offset"
        )

        // Sliding liquid glass capsule
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .then(
                    if (isLight) {
                        Modifier.shadow(
                            elevation = 3.dp,
                            shape = ObsidianShapes.Pill,
                            ambientColor = Color(0x1A0F172A),
                            spotColor = Color(0x220F172A)
                        )
                    } else {
                        Modifier
                    }
                )
                .clip(ObsidianShapes.Pill)
                .background(
                    if (isLight) {
                        Brush.verticalGradient(
                            listOf(
                                Color.White,
                                Color(0xFFFAFCFF)
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.20f),
                                Color.White.copy(alpha = 0.08f)
                            )
                        )
                    }
                )
                .border(
                    width = if (isLight) 0.75.dp else 1.dp,
                    brush = if (isLight) {
                        Brush.linearGradient(listOf(Color(0x140F172A), Color(0x0A0F172A)))
                    } else {
                        liquidGlassRimBrush(WtmColors.TechYellow)
                    },
                    shape = ObsidianShapes.Pill
                )
        )

        Row(modifier = Modifier.fillMaxSize()) {
            items.forEach { item ->
                val isSelected = item == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(ObsidianShapes.Pill)
                        .clickable { onSelect(item) },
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
            .border(0.75.dp, color.copy(alpha = if (isLight) 0.26f else 0.32f), ObsidianShapes.Pill)
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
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
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.14f))
                .border(0.75.dp, tint.copy(alpha = 0.25f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (tint == WtmColors.AlertCrimson) WtmColors.AlertCrimson else WtmColors.TextPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = WtmColors.TextSecondary
                )
            }
        }
    }
}

@Composable
fun ObsidianSnackbar(
    snackbarData: SnackbarData,
    modifier: Modifier = Modifier
) {
    val msg = snackbarData.visuals.message
    val dotColor = when {
        msg.contains("失败") || msg.contains("错误") || msg.contains("无法") -> WtmColors.AlertCrimson
        msg.contains("成功") || msg.contains("完成") || msg.contains("已导入") ||
            msg.contains("已获取") || msg.contains("已保存") || msg.contains("已生成") ||
            msg.contains("已应用") || msg.contains("已恢复") -> WtmColors.SignalGreen
        else -> WtmColors.TechYellow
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
 * Compact 4-mode indicator strip (陆战 / 空战 / 海战 / 炮声).
 * Matched categories light up in distinct accent colors; unmatched ones remain dim.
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
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        PackContentCategory.entries.forEach { cat ->
            val lit = cat in categories
            val activeColor = when (cat) {
                PackContentCategory.GROUND -> WtmColors.SignalGreen
                PackContentCategory.AIR -> WtmColors.ElectricCyan
                PackContentCategory.NAVAL -> WtmColors.PurpleTag
                PackContentCategory.CANNON -> if (isLight) Color(0xFFD97706) else Color(0xFFF59E0B)
            }
            val bgColor = if (lit) {
                activeColor.copy(alpha = if (isLight) 0.14f else 0.18f)
            } else {
                if (isLight) Color(0x0A0F172A) else Color(0x0DFFFFFF)
            }
            val borderColor = if (lit) {
                activeColor.copy(alpha = if (isLight) 0.48f else 0.58f)
            } else {
                WtmColors.BorderSubtle
            }
            val textColor = if (lit) activeColor else WtmColors.TextMuted.copy(alpha = 0.55f)

            Row(
                modifier = Modifier
                    .clip(ObsidianShapes.Pill)
                    .background(bgColor)
                    .border(0.75.dp, borderColor, ObsidianShapes.Pill)
                    .padding(horizontal = 7.dp, vertical = 2.5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(if (lit) activeColor else WtmColors.TextMuted.copy(alpha = 0.30f))
                )
                Text(
                    text = cat.label,
                    fontSize = 10.sp,
                    fontWeight = if (lit) FontWeight.Bold else FontWeight.Medium,
                    color = textColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
