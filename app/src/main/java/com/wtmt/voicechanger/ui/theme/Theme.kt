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
                gradientEnd = Color(0xFFD97706),
                ambientGlow = Color.Transparent,
                containerColor = Color(0xFFFEF3C7),
                onContainerColor = Color(0xFF78350F),
                onAccent = Color.White
            )
            ThemeAccent.ELECTRIC_CYAN -> ThemeAccentPalette(
                accent = Color(0xFF0284C7),
                gradientStart = Color(0xFF0284C7),
                gradientEnd = Color(0xFF0284C7),
                ambientGlow = Color.Transparent,
                containerColor = Color(0xFFE0F2FE),
                onContainerColor = Color(0xFF0C4A6E),
                onAccent = Color.White
            )
            ThemeAccent.EMERALD_SIGNAL -> ThemeAccentPalette(
                accent = Color(0xFF059669),
                gradientStart = Color(0xFF059669),
                gradientEnd = Color(0xFF059669),
                ambientGlow = Color.Transparent,
                containerColor = Color(0xFFD1FAE5),
                onContainerColor = Color(0xFF064E3B),
                onAccent = Color.White
            )
            ThemeAccent.NEBULA_VIOLET -> ThemeAccentPalette(
                accent = Color(0xFF7C3AED),
                gradientStart = Color(0xFF7C3AED),
                gradientEnd = Color(0xFF7C3AED),
                ambientGlow = Color.Transparent,
                containerColor = Color(0xFFEDE9FE),
                onContainerColor = Color(0xFF4C1D95),
                onAccent = Color.White
            )
            ThemeAccent.CRIMSON_FLARE -> ThemeAccentPalette(
                accent = Color(0xFFE11D48),
                gradientStart = Color(0xFFE11D48),
                gradientEnd = Color(0xFFE11D48),
                ambientGlow = Color.Transparent,
                containerColor = Color(0xFFFFE4E6),
                onContainerColor = Color(0xFF881337),
                onAccent = Color.White
            )
            ThemeAccent.SILVER_FROST -> ThemeAccentPalette(
                accent = Color(0xFF0E3B2E),
                gradientStart = Color(0xFF0E3B2E),
                gradientEnd = Color(0xFF0E3B2E),
                ambientGlow = Color.Transparent,
                containerColor = Color(0xFFE4F5BE),
                onContainerColor = Color(0xFF34500A),
                onAccent = Color(0xFFC6F26A)
            )
        }
    }

    return when (themeAccent) {
        ThemeAccent.AMBER_GOLD -> ThemeAccentPalette(
            accent = Color(0xFFFDE047),
            gradientStart = Color(0xFFFDE047),
            gradientEnd = Color(0xFFFDE047),
            ambientGlow = Color.Transparent,
            containerColor = Color(0xFF3D2E0B),
            onContainerColor = Color(0xFFFEF08A),
            onAccent = Color(0xFF3B270B)
        )
        ThemeAccent.ELECTRIC_CYAN -> ThemeAccentPalette(
            accent = Color(0xFF7DD3FC),
            gradientStart = Color(0xFF7DD3FC),
            gradientEnd = Color(0xFF7DD3FC),
            ambientGlow = Color.Transparent,
            containerColor = Color(0xFF0E2F47),
            onContainerColor = Color(0xFFBAE6FD),
            onAccent = Color(0xFF0D324D)
        )
        ThemeAccent.EMERALD_SIGNAL -> ThemeAccentPalette(
            accent = Color(0xFF6EE7B7),
            gradientStart = Color(0xFF6EE7B7),
            gradientEnd = Color(0xFF6EE7B7),
            ambientGlow = Color.Transparent,
            containerColor = Color(0xFF0B3326),
            onContainerColor = Color(0xFFA7F3D0),
            onAccent = Color(0xFF0B3D2E)
        )
        ThemeAccent.NEBULA_VIOLET -> ThemeAccentPalette(
            accent = Color(0xFFD8B4FE),
            gradientStart = Color(0xFFD8B4FE),
            gradientEnd = Color(0xFFD8B4FE),
            ambientGlow = Color.Transparent,
            containerColor = Color(0xFF2A1747),
            onContainerColor = Color(0xFFE9D5FF),
            onAccent = Color(0xFF2E1A4D)
        )
        ThemeAccent.CRIMSON_FLARE -> ThemeAccentPalette(
            accent = Color(0xFFFDA4AF),
            gradientStart = Color(0xFFFDA4AF),
            gradientEnd = Color(0xFFFDA4AF),
            ambientGlow = Color.Transparent,
            containerColor = Color(0xFF3D121F),
            onContainerColor = Color(0xFFFECDD3),
            onAccent = Color(0xFF4A1424)
        )
        ThemeAccent.SILVER_FROST -> ThemeAccentPalette(
            accent = Color(0xFFC6F26A),
            gradientStart = Color(0xFFC6F26A),
            gradientEnd = Color(0xFFC6F26A),
            ambientGlow = Color.Transparent,
            containerColor = Color(0xFF17503F),
            onContainerColor = Color(0xFFC6F26A),
            onAccent = Color(0xFF0E3B2E)
        )
    }
}

/**
 * Lime Runway semantic design tokens (adaptive Light / Dark).
 */
object LimeRunwayColors {
    var Canvas by mutableStateOf(Color(0xFF0B1512))
        private set
    var Surface by mutableStateOf(Color(0xFF14211C))
        private set
    var Well by mutableStateOf(Color(0xFF1D2C26))
        private set
    var Hairline by mutableStateOf(Color(0xFF263730))
        private set

    var Pine by mutableStateOf(Color(0xFF17503F))
        private set
    var PineSoft by mutableStateOf(Color(0xFF226351))
        private set

    var Lime by mutableStateOf(Color(0xFFC6F26A))
        private set
    var LimeSoft by mutableStateOf(Color(0xFF2C3D12))
        private set
    var LimeInk by mutableStateOf(Color(0xFFD6F598))
        private set

    var Peach by mutableStateOf(Color(0xFFFFB38A))
        private set
    var PeachSoft by mutableStateOf(Color(0xFF46281A))
        private set
    var PeachInk by mutableStateOf(Color(0xFFFFCDB0))
        private set

    var Mist by mutableStateOf(Color(0xFF1F2D38))
        private set
    var MistInk by mutableStateOf(Color(0xFFB5CBDD))
        private set
    var Sand by mutableStateOf(Color(0xFF332C1A))
        private set
    var SandInk by mutableStateOf(Color(0xFFE2D2A4))
        private set
    var Sage by mutableStateOf(Color(0xFF7FAE98))
        private set

    var Ink by mutableStateOf(Color(0xFFF1F4EE))
        private set
    var Secondary by mutableStateOf(Color(0xFFA2ADA6))
        private set
    var Tertiary by mutableStateOf(Color(0xFF6B7770))
        private set

    // Reactive high-contrast ink for text placed directly on Lime/accent fills
    var OnLime by mutableStateOf(Color(0xFF0E3B2E))
        private set
    // Fixed crisp white for primary text inside dark Hero cards
    val OnPine: Color = Color(0xFFF7FAF5)
    val OnPineSecondary: Color = Color(0xB8F7FAF5)

    internal fun applyTheme(accent: ThemeAccent, isLight: Boolean) {
        if (isLight) {
            Canvas = Color(0xFFEEF0EA)
            Surface = Color(0xFFFFFFFF)
            Well = Color(0xFFE3E7DF)
            Hairline = Color(0xFFDADFD6)
            Peach = Color(0xFFFFB38A)
            PeachSoft = Color(0xFFFFE4D4)
            PeachInk = Color(0xFF8A3A10)
            Mist = Color(0xFFDCE6EE)
            MistInk = Color(0xFF33506B)
            Sand = Color(0xFFF0E8D3)
            SandInk = Color(0xFF6B5320)
            Sage = Color(0xFF6F9A86)
            Ink = Color(0xFF10201A)
            Secondary = Color(0xFF5C6962)
            Tertiary = Color(0xFF97A19B)
        } else {
            Canvas = Color(0xFF0B1512)
            Surface = Color(0xFF14211C)
            Well = Color(0xFF1D2C26)
            Hairline = Color(0xFF263730)
            Peach = Color(0xFFFFB38A)
            PeachSoft = Color(0xFF46281A)
            PeachInk = Color(0xFFFFCDB0)
            Mist = Color(0xFF1F2D38)
            MistInk = Color(0xFFB5CBDD)
            Sand = Color(0xFF332C1A)
            SandInk = Color(0xFFE2D2A4)
            Sage = Color(0xFF7FAE98)
            Ink = Color(0xFFF1F4EE)
            Secondary = Color(0xFFA2ADA6)
            Tertiary = Color(0xFF6B7770)
        }

        when (accent) {
            ThemeAccent.SILVER_FROST -> {
                Pine = if (isLight) Color(0xFF0E3B2E) else Color(0xFF17503F)
                PineSoft = if (isLight) Color(0xFF1C4D3E) else Color(0xFF226351)
                Lime = Color(0xFFC6F26A)
                LimeSoft = if (isLight) Color(0xFFE4F5BE) else Color(0xFF2C3D12)
                LimeInk = if (isLight) Color(0xFF34500A) else Color(0xFFD6F598)
                OnLime = Color(0xFF0E3B2E)
            }
            ThemeAccent.AMBER_GOLD -> {
                Pine = if (isLight) Color(0xFF3B270B) else Color(0xFF4A310E)
                PineSoft = if (isLight) Color(0xFF523712) else Color(0xFF614114)
                Lime = Color(0xFFFDE047)
                LimeSoft = if (isLight) Color(0xFFFEF3C7) else Color(0xFF3D2E0B)
                LimeInk = if (isLight) Color(0xFF78350F) else Color(0xFFFEF08A)
                OnLime = Color(0xFF3B270B)
            }
            ThemeAccent.ELECTRIC_CYAN -> {
                Pine = if (isLight) Color(0xFF0D324D) else Color(0xFF124366)
                PineSoft = if (isLight) Color(0xFF174669) else Color(0xFF1B5782)
                Lime = Color(0xFF7DD3FC)
                LimeSoft = if (isLight) Color(0xFFE0F2FE) else Color(0xFF0E2F47)
                LimeInk = if (isLight) Color(0xFF0C4A6E) else Color(0xFFBAE6FD)
                OnLime = Color(0xFF0D324D)
            }
            ThemeAccent.EMERALD_SIGNAL -> {
                Pine = if (isLight) Color(0xFF0B3D2E) else Color(0xFF10523E)
                PineSoft = if (isLight) Color(0xFF145440) else Color(0xFF186B52)
                Lime = Color(0xFF6EE7B7)
                LimeSoft = if (isLight) Color(0xFFD1FAE5) else Color(0xFF0B3326)
                LimeInk = if (isLight) Color(0xFF065F46) else Color(0xFFA7F3D0)
                OnLime = Color(0xFF0B3D2E)
            }
            ThemeAccent.NEBULA_VIOLET -> {
                Pine = if (isLight) Color(0xFF2E1A4D) else Color(0xFF3C2266)
                PineSoft = if (isLight) Color(0xFF42276B) else Color(0xFF513085)
                Lime = Color(0xFFD8B4FE)
                LimeSoft = if (isLight) Color(0xFFEDE9FE) else Color(0xFF2A1747)
                LimeInk = if (isLight) Color(0xFF4C1D95) else Color(0xFFE9D5FF)
                OnLime = Color(0xFF2E1A4D)
            }
            ThemeAccent.CRIMSON_FLARE -> {
                Pine = if (isLight) Color(0xFF4A1424) else Color(0xFF5E1A2F)
                PineSoft = if (isLight) Color(0xFF631E33) else Color(0xFF7A243F)
                Lime = Color(0xFFFDA4AF)
                LimeSoft = if (isLight) Color(0xFFFFE4E6) else Color(0xFF3D121F)
                LimeInk = if (isLight) Color(0xFF881337) else Color(0xFFFECDD3)
                OnLime = Color(0xFF4A1424)
            }
        }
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

    internal fun applyTheme(palette: ThemeAccentPalette, accent: ThemeAccent, isLight: Boolean) {
        if (IsLight != isLight) IsLight = isLight
        LimeRunwayColors.applyTheme(accent, isLight)

        if (isLight) {
            BgDark = LimeRunwayColors.Canvas
            AmbientIndigo = Color(0x0D6F9A86)
            AmbientViolet = Color(0x0A0E3B2E)

            SurfaceDark = LimeRunwayColors.Surface
            SurfaceElevated = LimeRunwayColors.Surface
            SurfaceGlass = Color(0xF5FFFFFF)
            SurfaceGlassElevated = Color(0xFAFFFFFF)
            SurfaceHighlight = LimeRunwayColors.Well

            BorderSubtle = LimeRunwayColors.Hairline
            BorderGlass = LimeRunwayColors.Hairline
            BorderBright = Color(0xFFC5CEC0)

            TopBarHazeTint = Color(0xCCEEF0EA)
            TopBarOverlayTint = Color(0xE0EEF0EA)
            BottomBarHazeTint = Color(0xEBFFFFFF)
            DockedBarHazeTint = Color(0xF2FFFFFF)
            GlassHighlightStrong = Color(0x1810201A)
            GlassHighlightSoft = Color(0x0A10201A)

            ElectricCyan = LimeRunwayColors.MistInk
            SignalGreen = LimeRunwayColors.LimeInk
            AlertCrimson = LimeRunwayColors.PeachInk
            PurpleTag = LimeRunwayColors.SandInk

            TextPrimary = LimeRunwayColors.Ink
            TextSecondary = LimeRunwayColors.Secondary
            TextMuted = LimeRunwayColors.Tertiary
        } else {
            BgDark = LimeRunwayColors.Canvas
            AmbientIndigo = Color(0x1417503F)
            AmbientViolet = Color(0x10C6F26A)

            SurfaceDark = LimeRunwayColors.Surface
            SurfaceElevated = LimeRunwayColors.Well
            SurfaceGlass = Color(0xD914211C)
            SurfaceGlassElevated = Color(0xE61D2C26)
            SurfaceHighlight = LimeRunwayColors.Hairline

            BorderSubtle = LimeRunwayColors.Hairline
            BorderGlass = Color(0xFF2E433A)
            BorderBright = Color(0xFF3D574C)

            TopBarHazeTint = Color(0x700B1512)
            TopBarOverlayTint = Color(0x8C0B1512)
            BottomBarHazeTint = Color(0xB814211C)
            DockedBarHazeTint = Color(0xCC14211C)
            GlassHighlightStrong = Color(0x24F1F4EE)
            GlassHighlightSoft = Color(0x10F1F4EE)

            ElectricCyan = LimeRunwayColors.MistInk
            SignalGreen = LimeRunwayColors.LimeInk
            AlertCrimson = LimeRunwayColors.Peach
            PurpleTag = LimeRunwayColors.SandInk

            TextPrimary = LimeRunwayColors.Ink
            TextSecondary = LimeRunwayColors.Secondary
            TextMuted = LimeRunwayColors.Tertiary
        }

        if (TechYellow != palette.accent) TechYellow = palette.accent
        if (GoldStart != palette.gradientStart) GoldStart = palette.gradientStart
        if (GoldEnd != palette.gradientEnd) GoldEnd = palette.gradientEnd
        if (AmbientGold != palette.ambientGlow) AmbientGold = palette.ambientGlow
        if (OnAccent != palette.onAccent) OnAccent = palette.onAccent
    }
}

object ObsidianShapes {
    val HeroCard = RoundedCornerShape(34.dp)
    val RunwayCard = RoundedCornerShape(28.dp)
    val GlyphTile = RoundedCornerShape(14.dp)
    val CardLarge = RoundedCornerShape(28.dp)
    val CardMedium = RoundedCornerShape(22.dp)
    val ButtonPrimary = RoundedCornerShape(999.dp)
    val ButtonCompact = RoundedCornerShape(14.dp)
    val InputField = RoundedCornerShape(18.dp)
    val Pill = RoundedCornerShape(999.dp)
    val SheetTop = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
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
    WtmColors.applyTheme(palette, accent, isLight)

    val colorScheme = if (isLight) {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.containerColor,
            onPrimaryContainer = palette.onContainerColor,
            secondary = LimeRunwayColors.MistInk,
            onSecondary = Color.White,
            secondaryContainer = LimeRunwayColors.Mist,
            onSecondaryContainer = LimeRunwayColors.MistInk,
            tertiary = LimeRunwayColors.LimeInk,
            onTertiary = Color.White,
            error = LimeRunwayColors.PeachInk,
            onError = Color.White,
            errorContainer = LimeRunwayColors.PeachSoft,
            onErrorContainer = LimeRunwayColors.PeachInk,
            background = LimeRunwayColors.Canvas,
            onBackground = LimeRunwayColors.Ink,
            surface = LimeRunwayColors.Surface,
            onSurface = LimeRunwayColors.Ink,
            surfaceVariant = LimeRunwayColors.Well,
            onSurfaceVariant = LimeRunwayColors.Secondary,
            outline = Color(0xFF6B7871)
        )
    } else {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.containerColor,
            onPrimaryContainer = palette.onContainerColor,
            secondary = LimeRunwayColors.MistInk,
            onSecondary = LimeRunwayColors.Canvas,
            secondaryContainer = LimeRunwayColors.Mist,
            onSecondaryContainer = LimeRunwayColors.MistInk,
            tertiary = LimeRunwayColors.LimeInk,
            onTertiary = LimeRunwayColors.OnLime,
            error = LimeRunwayColors.Peach,
            onError = LimeRunwayColors.OnLime,
            errorContainer = LimeRunwayColors.PeachSoft,
            onErrorContainer = LimeRunwayColors.PeachInk,
            background = LimeRunwayColors.Canvas,
            onBackground = LimeRunwayColors.Ink,
            surface = LimeRunwayColors.Surface,
            onSurface = LimeRunwayColors.Ink,
            surfaceVariant = LimeRunwayColors.Well,
            onSurfaceVariant = LimeRunwayColors.Secondary,
            outline = Color(0xFF8A9991)
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        shapes = WtmObsidianShapes,
        content = content
    )
}
