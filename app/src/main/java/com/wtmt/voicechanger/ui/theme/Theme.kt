package com.wtmt.voicechanger.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object WtmColors {
    // Liquid Glass Obsidian Pro palette
    val BgDark = Color(0xFF07080D)
    val AmbientGold = Color(0x33FACC15)
    val AmbientIndigo = Color(0x2838BDF8)
    val AmbientViolet = Color(0x22818CF8)

    val SurfaceDark = Color(0xFF10131D)
    val SurfaceElevated = Color(0xFF161A28)
    val SurfaceGlass = Color(0x99141825)
    val SurfaceGlassElevated = Color(0xB81A2030)
    val SurfaceHighlight = Color(0xFF23293D)

    val BorderSubtle = Color(0x18FFFFFF)
    val BorderGlass = Color(0x2EFFFFFF)
    val BorderBright = Color(0x4DFFFFFF)

    // Refined Pro Audio accents
    val TechYellow = Color(0xFFFACC15)
    val GoldStart = Color(0xFFF59E0B)
    val GoldEnd = Color(0xFFFDE047)
    val AmberGold = TechYellow
    val ElectricCyan = Color(0xFF38BDF8)
    val InfoBlue = ElectricCyan
    val SignalGreen = Color(0xFF34D399)
    val RadarGreen = SignalGreen
    val AlertCrimson = Color(0xFFFF4D6A)
    val AlertRed = AlertCrimson
    val PurpleTag = Color(0xFFC084FC)

    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF9CA3AF)
    val TextMuted = Color(0xFF64748B)
}

object ObsidianShapes {
    val CardLarge = RoundedCornerShape(20.dp)
    val CardMedium = RoundedCornerShape(16.dp)
    val ButtonPrimary = RoundedCornerShape(14.dp)
    val ButtonCompact = RoundedCornerShape(11.dp)
    val InputField = RoundedCornerShape(14.dp)
    val Pill = RoundedCornerShape(999.dp)
    val SheetTop = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
}

private val WtmObsidianShapes = Shapes(
    extraSmall = ObsidianShapes.Pill,
    small = ObsidianShapes.ButtonCompact,
    medium = ObsidianShapes.CardMedium,
    large = ObsidianShapes.CardLarge
)

private val WtmDarkColorScheme = darkColorScheme(
    primary = WtmColors.TechYellow,
    onPrimary = Color(0xFF090A0E),
    primaryContainer = Color(0xFF332908),
    onPrimaryContainer = Color(0xFFFEF08A),
    secondary = WtmColors.ElectricCyan,
    onSecondary = Color(0xFF082F49),
    secondaryContainer = Color(0xFF102A3D),
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = WtmColors.SignalGreen,
    onTertiary = Color(0xFF052E16),
    error = WtmColors.AlertCrimson,
    onError = Color.White,
    errorContainer = Color(0xFF3B0D18),
    onErrorContainer = Color(0xFFFECDD3),
    background = WtmColors.BgDark,
    onBackground = WtmColors.TextPrimary,
    surface = WtmColors.SurfaceDark,
    onSurface = WtmColors.TextPrimary,
    surfaceVariant = WtmColors.SurfaceElevated,
    onSurfaceVariant = WtmColors.TextSecondary,
    outline = WtmColors.BorderGlass
)

@Composable
fun WtmTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WtmDarkColorScheme,
        shapes = WtmObsidianShapes,
        content = content
    )
}
