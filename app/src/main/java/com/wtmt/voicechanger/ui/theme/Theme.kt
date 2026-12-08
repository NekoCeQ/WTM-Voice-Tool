package com.wtmt.voicechanger.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.wtmt.voicechanger.data.ThemeAccent

data class ThemeAccentPalette(
    val accent: Color,
    val gradientStart: Color,
    val gradientEnd: Color,
    val ambientGlow: Color,
    val containerDark: Color,
    val onContainerLight: Color
)

fun paletteForAccent(themeAccent: ThemeAccent): ThemeAccentPalette = when (themeAccent) {
    ThemeAccent.AMBER_GOLD -> ThemeAccentPalette(
        accent = Color(0xFFFACC15),
        gradientStart = Color(0xFFF59E0B),
        gradientEnd = Color(0xFFFDE047),
        ambientGlow = Color(0x33FACC15),
        containerDark = Color(0xFF332908),
        onContainerLight = Color(0xFFFEF08A)
    )
    ThemeAccent.ELECTRIC_CYAN -> ThemeAccentPalette(
        accent = Color(0xFF38BDF8),
        gradientStart = Color(0xFF0EA5E9),
        gradientEnd = Color(0xFF7DD3FC),
        ambientGlow = Color(0x3338BDF8),
        containerDark = Color(0xFF0B293D),
        onContainerLight = Color(0xFFBAE6FD)
    )
    ThemeAccent.EMERALD_SIGNAL -> ThemeAccentPalette(
        accent = Color(0xFF34D399),
        gradientStart = Color(0xFF10B981),
        gradientEnd = Color(0xFF6EE7B7),
        ambientGlow = Color(0x3034D399),
        containerDark = Color(0xFF0A2E22),
        onContainerLight = Color(0xFFA7F3D0)
    )
    ThemeAccent.NEBULA_VIOLET -> ThemeAccentPalette(
        accent = Color(0xFFC084FC),
        gradientStart = Color(0xFFA855F7),
        gradientEnd = Color(0xFFD8B4FE),
        ambientGlow = Color(0x33A855F7),
        containerDark = Color(0xFF28163D),
        onContainerLight = Color(0xFFE9D5FF)
    )
    ThemeAccent.CRIMSON_FLARE -> ThemeAccentPalette(
        accent = Color(0xFFFB7185),
        gradientStart = Color(0xFFF43F5E),
        gradientEnd = Color(0xFFFDA4AF),
        ambientGlow = Color(0x30F43F5E),
        containerDark = Color(0xFF3B111C),
        onContainerLight = Color(0xFFFECDD3)
    )
    ThemeAccent.SILVER_FROST -> ThemeAccentPalette(
        accent = Color(0xFFE2E8F0),
        gradientStart = Color(0xFFCBD5E1),
        gradientEnd = Color(0xFFF8FAFC),
        ambientGlow = Color(0x28E2E8F0),
        containerDark = Color(0xFF232938),
        onContainerLight = Color(0xFFF1F5F9)
    )
}

object WtmColors {
    // Liquid Glass Obsidian Pro base palette
    val BgDark = Color(0xFF07080D)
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

    // Reactive primary accent tokens (automatically recompose across all screens)
    var TechYellow by mutableStateOf(Color(0xFFFACC15))
        private set
    var GoldStart by mutableStateOf(Color(0xFFF59E0B))
        private set
    var GoldEnd by mutableStateOf(Color(0xFFFDE047))
        private set
    var AmbientGold by mutableStateOf(Color(0x33FACC15))
        private set
    val AmberGold: Color
        get() = TechYellow

    // Semantic status accents (kept stable for clarity)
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

    internal fun applyAccent(palette: ThemeAccentPalette) {
        if (TechYellow != palette.accent) TechYellow = palette.accent
        if (GoldStart != palette.gradientStart) GoldStart = palette.gradientStart
        if (GoldEnd != palette.gradientEnd) GoldEnd = palette.gradientEnd
        if (AmbientGold != palette.ambientGlow) AmbientGold = palette.ambientGlow
    }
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

@Composable
fun WtmTheme(
    accent: ThemeAccent = ThemeAccent.AMBER_GOLD,
    content: @Composable () -> Unit
) {
    val palette = paletteForAccent(accent)
    WtmColors.applyAccent(palette)

    val colorScheme = darkColorScheme(
        primary = palette.accent,
        onPrimary = Color(0xFF090A0E),
        primaryContainer = palette.containerDark,
        onPrimaryContainer = palette.onContainerLight,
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

    MaterialTheme(
        colorScheme = colorScheme,
        shapes = WtmObsidianShapes,
        content = content
    )
}
