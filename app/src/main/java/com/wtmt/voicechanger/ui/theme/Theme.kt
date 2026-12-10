package com.wtmt.voicechanger.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.wtmt.voicechanger.data.ThemeAccent
import com.wtmt.voicechanger.data.ThemeMode

data class ThemeAccentPalette(
    val accent: Color,
    val gradientStart: Color,
    val gradientEnd: Color,
    val ambientGlow: Color,
    val containerColor: Color,
    val onContainerColor: Color,
    val onAccent: Color
)

fun paletteForAccent(themeAccent: ThemeAccent, isLight: Boolean = false): ThemeAccentPalette {
    if (isLight) {
        return when (themeAccent) {
            ThemeAccent.AMBER_GOLD -> ThemeAccentPalette(
                accent = Color(0xFFD97706),
                gradientStart = Color(0xFFD97706),
                gradientEnd = Color(0xFFF59E0B),
                ambientGlow = Color(0x1AF59E0B),
                containerColor = Color(0xFFFEF3C7),
                onContainerColor = Color(0xFF78350F),
                onAccent = Color.White
            )
            ThemeAccent.ELECTRIC_CYAN -> ThemeAccentPalette(
                accent = Color(0xFF0284C7),
                gradientStart = Color(0xFF0284C7),
                gradientEnd = Color(0xFF0EA5E9),
                ambientGlow = Color(0x180EA5E9),
                containerColor = Color(0xFFE0F2FE),
                onContainerColor = Color(0xFF0C4A6E),
                onAccent = Color.White
            )
            ThemeAccent.EMERALD_SIGNAL -> ThemeAccentPalette(
                accent = Color(0xFF059669),
                gradientStart = Color(0xFF059669),
                gradientEnd = Color(0xFF10B981),
                ambientGlow = Color(0x1810B981),
                containerColor = Color(0xFFD1FAE5),
                onContainerColor = Color(0xFF064E3B),
                onAccent = Color.White
            )
            ThemeAccent.NEBULA_VIOLET -> ThemeAccentPalette(
                accent = Color(0xFF7C3AED),
                gradientStart = Color(0xFF7C3AED),
                gradientEnd = Color(0xFF9333EA),
                ambientGlow = Color(0x188B5CF6),
                containerColor = Color(0xFFEDE9FE),
                onContainerColor = Color(0xFF4C1D95),
                onAccent = Color.White
            )
            ThemeAccent.CRIMSON_FLARE -> ThemeAccentPalette(
                accent = Color(0xFFE11D48),
                gradientStart = Color(0xFFE11D48),
                gradientEnd = Color(0xFFF43F5E),
                ambientGlow = Color(0x18F43F5E),
                containerColor = Color(0xFFFFE4E6),
                onContainerColor = Color(0xFF881337),
                onAccent = Color.White
            )
            ThemeAccent.SILVER_FROST -> ThemeAccentPalette(
                accent = Color(0xFF1E293B),
                gradientStart = Color(0xFF0F172A),
                gradientEnd = Color(0xFF334155),
                ambientGlow = Color(0x1464748B),
                containerColor = Color(0xFFE2E8F0),
                onContainerColor = Color(0xFF0F172A),
                onAccent = Color.White
            )
        }
    }

    return when (themeAccent) {
        ThemeAccent.AMBER_GOLD -> ThemeAccentPalette(
            accent = Color(0xFFFACC15),
            gradientStart = Color(0xFFF59E0B),
            gradientEnd = Color(0xFFFDE047),
            ambientGlow = Color(0x33FACC15),
            containerColor = Color(0xFF332908),
            onContainerColor = Color(0xFFFEF08A),
            onAccent = Color(0xFF090A0E)
        )
        ThemeAccent.ELECTRIC_CYAN -> ThemeAccentPalette(
            accent = Color(0xFF38BDF8),
            gradientStart = Color(0xFF0EA5E9),
            gradientEnd = Color(0xFF7DD3FC),
            ambientGlow = Color(0x3338BDF8),
            containerColor = Color(0xFF0B293D),
            onContainerColor = Color(0xFFBAE6FD),
            onAccent = Color(0xFF090A0E)
        )
        ThemeAccent.EMERALD_SIGNAL -> ThemeAccentPalette(
            accent = Color(0xFF34D399),
            gradientStart = Color(0xFF10B981),
            gradientEnd = Color(0xFF6EE7B7),
            ambientGlow = Color(0x3034D399),
            containerColor = Color(0xFF0A2E22),
            onContainerColor = Color(0xFFA7F3D0),
            onAccent = Color(0xFF090A0E)
        )
        ThemeAccent.NEBULA_VIOLET -> ThemeAccentPalette(
            accent = Color(0xFFC084FC),
            gradientStart = Color(0xFFA855F7),
            gradientEnd = Color(0xFFD8B4FE),
            ambientGlow = Color(0x33A855F7),
            containerColor = Color(0xFF28163D),
            onContainerColor = Color(0xFFE9D5FF),
            onAccent = Color(0xFF090A0E)
        )
        ThemeAccent.CRIMSON_FLARE -> ThemeAccentPalette(
            accent = Color(0xFFFB7185),
            gradientStart = Color(0xFFF43F5E),
            gradientEnd = Color(0xFFFDA4AF),
            ambientGlow = Color(0x30F43F5E),
            containerColor = Color(0xFF3B111C),
            onContainerColor = Color(0xFFFECDD3),
            onAccent = Color(0xFF090A0E)
        )
        ThemeAccent.SILVER_FROST -> ThemeAccentPalette(
            accent = Color(0xFFE2E8F0),
            gradientStart = Color(0xFFCBD5E1),
            gradientEnd = Color(0xFFF8FAFC),
            ambientGlow = Color(0x28E2E8F0),
            containerColor = Color(0xFF232938),
            onContainerColor = Color(0xFFF1F5F9),
            onAccent = Color(0xFF090A0E)
        )
    }
}

object WtmColors {
    var IsLight by mutableStateOf(false)
        private set

    // Adaptive canvas & surface tokens
    var BgDark by mutableStateOf(Color(0xFF07080D))
        private set
    var AmbientIndigo by mutableStateOf(Color(0x2838BDF8))
        private set
    var AmbientViolet by mutableStateOf(Color(0x22818CF8))
        private set

    var SurfaceDark by mutableStateOf(Color(0xFF10131D))
        private set
    var SurfaceElevated by mutableStateOf(Color(0xFF161A28))
        private set
    var SurfaceGlass by mutableStateOf(Color(0x99141825))
        private set
    var SurfaceGlassElevated by mutableStateOf(Color(0xB81A2030))
        private set
    var SurfaceHighlight by mutableStateOf(Color(0xFF23293D))
        private set

    var BorderSubtle by mutableStateOf(Color(0x18FFFFFF))
        private set
    var BorderGlass by mutableStateOf(Color(0x2EFFFFFF))
        private set
    var BorderBright by mutableStateOf(Color(0x4DFFFFFF))
        private set

    // Adaptive glass chrome tokens (TopBar / Floating Dock / Specular Highlights)
    var TopBarHazeTint by mutableStateOf(Color(0x470C101B))
        private set
    var TopBarOverlayTint by mutableStateOf(Color(0x6B0B0E17))
        private set
    var BottomBarHazeTint by mutableStateOf(Color(0x70131724))
        private set
    var DockedBarHazeTint by mutableStateOf(Color(0x9E0E111B))
        private set
    var GlassHighlightStrong by mutableStateOf(Color(0x38FFFFFF))
        private set
    var GlassHighlightSoft by mutableStateOf(Color(0x14FFFFFF))
        private set

    // Reactive primary accent tokens (default: Silver Frost on Dark)
    var TechYellow by mutableStateOf(Color(0xFFE2E8F0))
        private set
    var GoldStart by mutableStateOf(Color(0xFFCBD5E1))
        private set
    var GoldEnd by mutableStateOf(Color(0xFFF8FAFC))
        private set
    var AmbientGold by mutableStateOf(Color(0x28E2E8F0))
        private set
    var OnAccent by mutableStateOf(Color(0xFF090A0E))
        private set
    val AmberGold: Color
        get() = TechYellow

    // Adaptive semantic status accents
    var ElectricCyan by mutableStateOf(Color(0xFF38BDF8))
        private set
    val InfoBlue: Color
        get() = ElectricCyan
    var SignalGreen by mutableStateOf(Color(0xFF34D399))
        private set
    val RadarGreen: Color
        get() = SignalGreen
    var AlertCrimson by mutableStateOf(Color(0xFFFF4D6A))
        private set
    val AlertRed: Color
        get() = AlertCrimson
    var PurpleTag by mutableStateOf(Color(0xFFC084FC))
        private set

    var TextPrimary by mutableStateOf(Color(0xFFF8FAFC))
        private set
    var TextSecondary by mutableStateOf(Color(0xFF9CA3AF))
        private set
    var TextMuted by mutableStateOf(Color(0xFF64748B))
        private set

    internal fun applyTheme(palette: ThemeAccentPalette, isLight: Boolean) {
        if (IsLight != isLight) IsLight = isLight

        if (isLight) {
            BgDark = Color(0xFFEAF0F6)
            AmbientIndigo = Color(0x140EA5E9)
            AmbientViolet = Color(0x12818CF8)

            SurfaceDark = Color(0xFFFFFFFF)
            SurfaceElevated = Color(0xFFFFFFFF)
            SurfaceGlass = Color(0xEDFFFFFF)
            SurfaceGlassElevated = Color(0xF5FFFFFF)
            SurfaceHighlight = Color(0xFFDDE5F0)

            BorderSubtle = Color(0x140F172A)
            BorderGlass = Color(0x1F0F172A)
            BorderBright = Color(0x330F172A)

            TopBarHazeTint = Color(0xBAEEF2F8)
            TopBarOverlayTint = Color(0xCCF0F4F9)
            BottomBarHazeTint = Color(0xE0FFFFFF)
            DockedBarHazeTint = Color(0xEBFFFFFF)
            GlassHighlightStrong = Color(0x1F0F172A)
            GlassHighlightSoft = Color(0x0A0F172A)

            ElectricCyan = Color(0xFF0284C7)
            SignalGreen = Color(0xFF059669)
            AlertCrimson = Color(0xFFDC2626)
            PurpleTag = Color(0xFF7C3AED)

            TextPrimary = Color(0xFF0F172A)
            TextSecondary = Color(0xFF475569)
            TextMuted = Color(0xFF64748B)
        } else {
            BgDark = Color(0xFF07080D)
            AmbientIndigo = Color(0x2838BDF8)
            AmbientViolet = Color(0x22818CF8)

            SurfaceDark = Color(0xFF10131D)
            SurfaceElevated = Color(0xFF161A28)
            SurfaceGlass = Color(0x99141825)
            SurfaceGlassElevated = Color(0xB81A2030)
            SurfaceHighlight = Color(0xFF23293D)

            BorderSubtle = Color(0x18FFFFFF)
            BorderGlass = Color(0x2EFFFFFF)
            BorderBright = Color(0x4DFFFFFF)

            TopBarHazeTint = Color(0x470C101B)
            TopBarOverlayTint = Color(0x6B0B0E17)
            BottomBarHazeTint = Color(0x70131724)
            DockedBarHazeTint = Color(0x9E0E111B)
            GlassHighlightStrong = Color(0x38FFFFFF)
            GlassHighlightSoft = Color(0x14FFFFFF)

            ElectricCyan = Color(0xFF38BDF8)
            SignalGreen = Color(0xFF34D399)
            AlertCrimson = Color(0xFFFF4D6A)
            PurpleTag = Color(0xFFC084FC)

            TextPrimary = Color(0xFFF8FAFC)
            TextSecondary = Color(0xFF9CA3AF)
            TextMuted = Color(0xFF64748B)
        }

        if (TechYellow != palette.accent) TechYellow = palette.accent
        if (GoldStart != palette.gradientStart) GoldStart = palette.gradientStart
        if (GoldEnd != palette.gradientEnd) GoldEnd = palette.gradientEnd
        if (AmbientGold != palette.ambientGlow) AmbientGold = palette.ambientGlow
        if (OnAccent != palette.onAccent) OnAccent = palette.onAccent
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
fun resolveIsLightTheme(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.LIGHT -> true
    ThemeMode.DARK -> false
    ThemeMode.SYSTEM -> !isSystemInDarkTheme()
}

@Composable
fun WtmTheme(
    accent: ThemeAccent = ThemeAccent.SILVER_FROST,
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val isLight = resolveIsLightTheme(themeMode)
    val palette = paletteForAccent(accent, isLight)
    WtmColors.applyTheme(palette, isLight)

    val colorScheme = if (isLight) {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.containerColor,
            onPrimaryContainer = palette.onContainerColor,
            secondary = WtmColors.ElectricCyan,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFE0F2FE),
            onSecondaryContainer = Color(0xFF0C4A6E),
            tertiary = WtmColors.SignalGreen,
            onTertiary = Color.White,
            error = WtmColors.AlertCrimson,
            onError = Color.White,
            errorContainer = Color(0xFFFEE2E2),
            onErrorContainer = Color(0xFF991B1B),
            background = WtmColors.BgDark,
            onBackground = WtmColors.TextPrimary,
            surface = WtmColors.SurfaceDark,
            onSurface = WtmColors.TextPrimary,
            surfaceVariant = WtmColors.SurfaceHighlight,
            onSurfaceVariant = WtmColors.TextSecondary,
            outline = WtmColors.BorderGlass
        )
    } else {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.containerColor,
            onPrimaryContainer = palette.onContainerColor,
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
    }

    MaterialTheme(
        colorScheme = colorScheme,
        shapes = WtmObsidianShapes,
        content = content
    )
}
