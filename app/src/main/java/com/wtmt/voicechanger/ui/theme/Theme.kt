package com.wtmt.voicechanger.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object WtmColors {
    val BgDark = Color(0xFF0D1117)
    val SurfaceDark = Color(0xFF151C25)
    val SurfaceElevated = Color(0xFF1D2733)
    val SurfaceHighlight = Color(0xFF253242)
    val BorderSubtle = Color(0xFF2B3A4C)

    val AmberGold = Color(0xFFF59E0B)
    val AmberDark = Color(0xFF78350F)
    val RadarGreen = Color(0xFF10B981)
    val AlertRed = Color(0xFFEF4444)
    val InfoBlue = Color(0xFF38BDF8)
    val PurpleTag = Color(0xFFA78BFA)

    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

private val WtmDarkColorScheme = darkColorScheme(
    primary = WtmColors.AmberGold,
    onPrimary = Color(0xFF111827),
    primaryContainer = Color(0xFF452806),
    onPrimaryContainer = Color(0xFFFDE68A),
    secondary = WtmColors.RadarGreen,
    onSecondary = Color(0xFF052E16),
    secondaryContainer = Color(0xFF064E3B),
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = WtmColors.InfoBlue,
    onTertiary = Color(0xFF082F49),
    error = WtmColors.AlertRed,
    onError = Color.White,
    errorContainer = Color(0xFF450A0A),
    onErrorContainer = Color(0xFFFECACA),
    background = WtmColors.BgDark,
    onBackground = WtmColors.TextPrimary,
    surface = WtmColors.SurfaceDark,
    onSurface = WtmColors.TextPrimary,
    surfaceVariant = WtmColors.SurfaceElevated,
    onSurfaceVariant = WtmColors.TextSecondary,
    outline = WtmColors.BorderSubtle
)

@Composable
fun WtmTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WtmDarkColorScheme,
        content = content
    )
}
