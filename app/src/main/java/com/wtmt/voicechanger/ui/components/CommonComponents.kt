package com.wtmt.voicechanger.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wtmt.voicechanger.ui.BusyTask
import com.wtmt.voicechanger.ui.theme.TechShapes
import com.wtmt.voicechanger.ui.theme.WtmColors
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

/**
 * Subtle industrial blueprint grid background with crisp crosshair intersections.
 */
@Composable
fun TechBackgroundGrid(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val spacing = 36.dp.toPx()
        val lineColor = WtmColors.BgGridLine
        val crossColor = WtmColors.BorderSubtle.copy(alpha = 0.55f)
        val crossArm = 2.5.dp.toPx()

        var x = spacing
        while (x < size.width) {
            drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
            x += spacing
        }
        var y = spacing
        while (y < size.height) {
            drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            y += spacing
        }

        // Small '+' registration ticks at every 2nd grid intersection
        var cx = spacing * 2
        while (cx < size.width) {
            var cy = spacing * 2
            while (cy < size.height) {
                drawLine(crossColor, Offset(cx - crossArm, cy), Offset(cx + crossArm, cy), strokeWidth = 1.2f)
                drawLine(crossColor, Offset(cx, cy - crossArm), Offset(cx, cy + crossArm), strokeWidth = 1.2f)
                cy += spacing * 2
            }
            cx += spacing * 2
        }
    }
}

/**
 * Industrial 45-degree repeating caution stripe bar (Arknights / Techwear signature motif).
 */
@Composable
fun HazardStripeBar(
    modifier: Modifier = Modifier,
    stripeColor: Color = WtmColors.TechYellow,
    backgroundColor: Color = WtmColors.BgDark,
    height: Dp = 6.dp
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(backgroundColor)
            .clipToBounds()
    ) {
        val stripeWidth = 8.dp.toPx()
        val gap = 8.dp.toPx()
        val step = stripeWidth + gap
        val h = size.height
        var x = -h
        while (x < size.width + h) {
            val path = Path().apply {
                moveTo(x, h)
                lineTo(x + h, 0f)
                lineTo(x + h + stripeWidth, 0f)
                lineTo(x + stripeWidth, h)
                close()
            }
            drawPath(path, color = stripeColor)
            x += step
        }
    }
}

/**
 * Animated vertical equalizer bars indicating active voice pack or playing audio track.
 */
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

    val heights = if (isActive) listOf(bar1, bar2, bar3, bar4) else listOf(0.28f, 0.45f, 0.32f, 0.22f)

    Row(
        modifier = modifier.height(14.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        heights.forEach { frac ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .fillMaxHeight(frac)
                    .background(color)
            )
        }
    }
}

/**
 * Breathing telemetry status indicator dot.
 */
@Composable
fun PulsingStatusDot(
    color: Color,
    isPulsing: Boolean = true,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "pulse_dot")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "dot_alpha"
    )
    Box(
        modifier = modifier
            .size(8.dp)
            .background(color.copy(alpha = if (isPulsing) alpha else 1f))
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
            .clip(TechShapes.TagChamfer)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 7.dp, vertical = 2.5.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/**
 * Arknights-inspired chamfered industrial card with optional left accent stripe and oversized ghost watermark.
 */
@Composable
fun TacticalCard(
    modifier: Modifier = Modifier,
    borderColor: Color = WtmColors.BorderSubtle,
    containerColor: Color = WtmColors.SurfaceDark,
    accentStripeColor: Color? = null,
    watermarkText: String? = null,
    shape: Shape = TechShapes.CardChamfer,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Giant translucent industrial serial watermark in bottom-right corner
            if (!watermarkText.isNullOrBlank()) {
                Text(
                    text = watermarkText,
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = (-2).sp,
                    color = WtmColors.TextPrimary.copy(alpha = 0.045f),
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 10.dp, bottom = 0.dp)
                )
            }

            // Left vertical accent stripe
            if (accentStripeColor != null) {
                Box(modifier = Modifier.matchParentSize()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .width(3.dp)
                            .fillMaxHeight()
                            .background(accentStripeColor)
                    )
                }
            }

            // Top-left crisp micro corner marker
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(width = 12.dp, height = 2.dp)
                    .background(accentStripeColor ?: borderColor)
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = if (accentStripeColor != null) 3.dp else 0.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    codeTag: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(28.dp)
                    .background(WtmColors.TechYellow)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!codeTag.isNullOrBlank()) {
                        Text(
                            text = "$codeTag //",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black,
                            color = WtmColors.TechYellow
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = WtmColors.TextPrimary
                    )
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = WtmColors.TextSecondary
                    )
                }
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun BusyOverlayDialog(task: BusyTask) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        TacticalCard(
            borderColor = WtmColors.TechYellow,
            containerColor = WtmColors.SurfaceElevated,
            watermarkText = "BUSY"
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HazardStripeBar(stripeColor = WtmColors.TechYellow, height = 5.dp)
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = WtmColors.TechYellow
                        )
                        if (task.progress in 0f..1f) {
                            Text(
                                text = "${(task.progress * 100).toInt()}%",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = WtmColors.ElectricCyan
                            )
                        }
                    }
                    if (task.progress in 0f..1f) {
                        LinearProgressIndicator(
                            progress = { task.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp),
                            color = WtmColors.TechYellow,
                            trackColor = WtmColors.BgDark
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp),
                            color = WtmColors.TechYellow,
                            trackColor = WtmColors.BgDark
                        )
                    }
                    Text(
                        text = task.message,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = WtmColors.TextSecondary
                    )
                }
            }
        }
    }
}
