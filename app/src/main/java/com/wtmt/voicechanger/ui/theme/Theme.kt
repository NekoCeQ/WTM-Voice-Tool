package com.wtmt.voicechanger.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
                accent = Color(0xFFE59424),
                gradientStart = Color(0xFFE59424),
                gradientEnd = Color(0xFFF3B04B),
                ambientGlow = Color(0x18F3B04B),
                containerColor = Color(0xFFFEF3C7),
                onContainerColor = Color(0xFF78350F),
                onAccent = Color.White
            )
            ThemeAccent.ELECTRIC_CYAN -> ThemeAccentPalette(
                accent = Color(0xFF3898EC),
                gradientStart = Color(0xFF3898EC),
                gradientEnd = Color(0xFF60B2F5),
                ambientGlow = Color(0x1860B2F5),
                containerColor = Color(0xFFE0F2FE),
                onContainerColor = Color(0xFF0C4A6E),
                onAccent = Color.White
            )
            ThemeAccent.EMERALD_SIGNAL -> ThemeAccentPalette(
                accent = Color(0xFF24A97B),
                gradientStart = Color(0xFF24A97B),
                gradientEnd = Color(0xFF45C496),
                ambientGlow = Color(0x1845C496),
                containerColor = Color(0xFFD1FAE5),
                onContainerColor = Color(0xFF064E3B),
                onAccent = Color.White
            )
            ThemeAccent.NEBULA_VIOLET -> ThemeAccentPalette(
                accent = Color(0xFF9368F0),
                gradientStart = Color(0xFF9368F0),
                gradientEnd = Color(0xFFAB87F5),
                ambientGlow = Color(0x18AB87F5),
                containerColor = Color(0xFFEDE9FE),
                onContainerColor = Color(0xFF4C1D95),
                onAccent = Color.White
            )
            ThemeAccent.CRIMSON_FLARE -> ThemeAccentPalette(
                accent = Color(0xFFEC5C75),
                gradientStart = Color(0xFFEC5C75),
                gradientEnd = Color(0xFFF47B90),
                ambientGlow = Color(0x18F47B90),
                containerColor = Color(0xFFFFE4E6),
                onContainerColor = Color(0xFF881337),
                onAccent = Color.White
            )
            ThemeAccent.SILVER_FROST -> ThemeAccentPalette(
                accent = Color(0xFF262420),
                gradientStart = Color(0xFF262420),
                gradientEnd = Color(0xFF36332D),
                ambientGlow = Color(0x123D3529),
                containerColor = Color(0xFFE6E0D2),
                onContainerColor = Color(0xFF1F1E1B),
                onAccent = Color(0xFFFCFBF7)
            )
        }
    }

    return when (themeAccent) {
        ThemeAccent.AMBER_GOLD -> ThemeAccentPalette(
            accent = Color(0xFFFDE08D),
            gradientStart = Color(0xFFFCD34D),
            gradientEnd = Color(0xFFFEF08A),
            ambientGlow = Color(0x28FDE08D),
            containerColor = Color(0xFF332908),
            onContainerColor = Color(0xFFFEF08A),
            onAccent = Color(0xFF0A0A0C)
        )
        ThemeAccent.ELECTRIC_CYAN -> ThemeAccentPalette(
            accent = Color(0xFF7DD3FC),
            gradientStart = Color(0xFF7DD3FC),
            gradientEnd = Color(0xFFBAE6FD),
            ambientGlow = Color(0x287DD3FC),
            containerColor = Color(0xFF0B293D),
            onContainerColor = Color(0xFFBAE6FD),
            onAccent = Color(0xFF0A0A0C)
        )
        ThemeAccent.EMERALD_SIGNAL -> ThemeAccentPalette(
            accent = Color(0xFF6EE7B7),
            gradientStart = Color(0xFF6EE7B7),
            gradientEnd = Color(0xFFA7F3D0),
            ambientGlow = Color(0x286EE7B7),
            containerColor = Color(0xFF0A2E22),
            onContainerColor = Color(0xFFA7F3D0),
            onAccent = Color(0xFF0A0A0C)
        )
        ThemeAccent.NEBULA_VIOLET -> ThemeAccentPalette(
            accent = Color(0xFFD8B4FE),
            gradientStart = Color(0xFFD8B4FE),
            gradientEnd = Color(0xFFE9D5FF),
            ambientGlow = Color(0x28D8B4FE),
            containerColor = Color(0xFF28163D),
            onContainerColor = Color(0xFFE9D5FF),
            onAccent = Color(0xFF0A0A0C)
        )
        ThemeAccent.CRIMSON_FLARE -> ThemeAccentPalette(
            accent = Color(0xFFFDA4AF),
            gradientStart = Color(0xFFFDA4AF),
            gradientEnd = Color(0xFFFECDD3),
            ambientGlow = Color(0x28FDA4AF),
            containerColor = Color(0xFF3B111C),
            onContainerColor = Color(0xFFFECDD3),
            onAccent = Color(0xFF0A0A0C)
        )
        ThemeAccent.SILVER_FROST -> ThemeAccentPalette(
            accent = Color(0xFFF4F4F5),
            gradientStart = Color(0xFFE4E4E7),
            gradientEnd = Color(0xFFFAFAFA),
            ambientGlow = Color(0x24F4F4F5),
            containerColor = Color(0xFF27272A),
            onContainerColor = Color(0xFFF4F4F5),
            onAccent = Color(0xFF0A0A0C)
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
    var SurfaceGlass by mutableStateOf(Color(0xF0141418))
        private set
    var SurfaceGlassElevated by mutableStateOf(Color(0xF21B1B20))
        private set
    var SurfaceHighlight by mutableStateOf(Color(0xFF23293D))
        private set

    var BorderSubtle by mutableStateOf(Color(0x1FFFFFFF))
        private set
    var BorderGlass by mutableStateOf(Color(0x29FFFFFF))
        private set
    var BorderBright by mutableStateOf(Color(0x40FFFFFF))
        private set

    // Adaptive glass chrome tokens (TopBar / Floating Dock / Specular Highlights)
    var TopBarHazeTint by mutableStateOf(Color(0x470C101B))
        private set
    var TopBarOverlayTint by mutableStateOf(Color(0x6B0B0E17))
        private set
    var BottomBarHazeTint by mutableStateOf(Color(0x66141418))
        private set
    var DockedBarHazeTint by mutableStateOf(Color(0x88141418))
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
    var WarningAmber by mutableStateOf(Color(0xFFF59E0B))
        private set
    var PurpleTag by mutableStateOf(Color(0xFFC084FC))
        private set

    var TextPrimary by mutableStateOf(Color(0xFFF8FAFC))
        private set
    var TextSecondary by mutableStateOf(Color(0xFFA1A1AA))
        private set
    var TextMuted by mutableStateOf(Color(0xFF76767F))
        private set

    internal fun applyAnimated(
        isLight: Boolean,
        bgDark: Color,
        ambientIndigo: Color,
        ambientViolet: Color,
        surfaceDark: Color,
        surfaceElevated: Color,
        surfaceGlass: Color,
        surfaceGlassElevated: Color,
        surfaceHighlight: Color,
        borderSubtle: Color,
        borderGlass: Color,
        borderBright: Color,
        topBarHazeTint: Color,
        topBarOverlayTint: Color,
        bottomBarHazeTint: Color,
        dockedBarHazeTint: Color,
        glassHighlightStrong: Color,
        glassHighlightSoft: Color,
        electricCyan: Color,
        signalGreen: Color,
        alertCrimson: Color,
        warningAmber: Color,
        purpleTag: Color,
        textPrimary: Color,
        textSecondary: Color,
        textMuted: Color,
        accent: Color,
        goldStart: Color,
        goldEnd: Color,
        ambientGold: Color,
        onAccent: Color
    ) {
        if (IsLight != isLight) IsLight = isLight
        if (BgDark != bgDark) BgDark = bgDark
        if (AmbientIndigo != ambientIndigo) AmbientIndigo = ambientIndigo
        if (AmbientViolet != ambientViolet) AmbientViolet = ambientViolet
        if (SurfaceDark != surfaceDark) SurfaceDark = surfaceDark
        if (SurfaceElevated != surfaceElevated) SurfaceElevated = surfaceElevated
        if (SurfaceGlass != surfaceGlass) SurfaceGlass = surfaceGlass
        if (SurfaceGlassElevated != surfaceGlassElevated) SurfaceGlassElevated = surfaceGlassElevated
        if (SurfaceHighlight != surfaceHighlight) SurfaceHighlight = surfaceHighlight
        if (BorderSubtle != borderSubtle) BorderSubtle = borderSubtle
        if (BorderGlass != borderGlass) BorderGlass = borderGlass
        if (BorderBright != borderBright) BorderBright = borderBright
        if (TopBarHazeTint != topBarHazeTint) TopBarHazeTint = topBarHazeTint
        if (TopBarOverlayTint != topBarOverlayTint) TopBarOverlayTint = topBarOverlayTint
        if (BottomBarHazeTint != bottomBarHazeTint) BottomBarHazeTint = bottomBarHazeTint
        if (DockedBarHazeTint != dockedBarHazeTint) DockedBarHazeTint = dockedBarHazeTint
        if (GlassHighlightStrong != glassHighlightStrong) GlassHighlightStrong = glassHighlightStrong
        if (GlassHighlightSoft != glassHighlightSoft) GlassHighlightSoft = glassHighlightSoft
        if (ElectricCyan != electricCyan) ElectricCyan = electricCyan
        if (SignalGreen != signalGreen) SignalGreen = signalGreen
        if (AlertCrimson != alertCrimson) AlertCrimson = alertCrimson
        if (WarningAmber != warningAmber) WarningAmber = warningAmber
        if (PurpleTag != purpleTag) PurpleTag = purpleTag
        if (TextPrimary != textPrimary) TextPrimary = textPrimary
        if (TextSecondary != textSecondary) TextSecondary = textSecondary
        if (TextMuted != textMuted) TextMuted = textMuted
        if (TechYellow != accent) TechYellow = accent
        if (GoldStart != goldStart) GoldStart = goldStart
        if (GoldEnd != goldEnd) GoldEnd = goldEnd
        if (AmbientGold != ambientGold) AmbientGold = ambientGold
        if (OnAccent != onAccent) OnAccent = onAccent
    }
}

object ObsidianShapes {
    val CardLarge = RoundedCornerShape(20.dp)
    val CardMedium = RoundedCornerShape(16.dp)
    val ButtonPrimary = RoundedCornerShape(14.dp)
    val ButtonCompact = RoundedCornerShape(12.dp)
    val InputField = RoundedCornerShape(14.dp)
    val Pill = RoundedCornerShape(999.dp)
    val SheetTop = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
}

/**
 * 4dp-stepped spacing rhythm shared across cards, sections and sheets.
 */
object WtmSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
}

/**
 * Unified 6-level type scale. Tabular numerals (`tnum`) are scoped only to compact labels
 * and numeric metadata so Chinese body paragraphs keep natural character spacing.
 */
val WtmTypography = Typography(
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
)

object WtmTextStyles {
    val TabularMeta = TextStyle(
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal,
        fontFeatureSettings = "tnum"
    )
    val CompactLabel = TextStyle(
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum"
    )
    val PathMono = TextStyle(
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
        fontFamily = FontFamily.Monospace
    )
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
private fun animThemeColor(target: Color, label: String): Color {
    val animated by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = label
    )
    return animated
}

@Composable
fun WtmTheme(
    accent: ThemeAccent = ThemeAccent.SILVER_FROST,
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val isLight = resolveIsLightTheme(themeMode)
    val palette = paletteForAccent(accent, isLight)

    val bgDark = animThemeColor(if (isLight) Color(0xFFF5F1E6) else Color(0xFF0A0A0C), "bgDark")
    val ambientIndigo = animThemeColor(if (isLight) Color(0x103D3529) else Color(0x1AFFFFFF), "ambientIndigo")
    val ambientViolet = animThemeColor(if (isLight) Color(0x0A3D3529) else Color(0x12A1A1AA), "ambientViolet")
    val surfaceDark = animThemeColor(if (isLight) Color(0xFFFCFBF7) else Color(0xFF141418), "surfaceDark")
    val surfaceElevated = animThemeColor(if (isLight) Color(0xFFFFFEFA) else Color(0xFF1B1B20), "surfaceElevated")
    val surfaceGlass = animThemeColor(if (isLight) Color(0xF7FCFBF7) else Color(0xF0141418), "surfaceGlass")
    val surfaceGlassElevated = animThemeColor(if (isLight) Color(0xFAFFFEFA) else Color(0xF21B1B20), "surfaceGlassElevated")
    val surfaceHighlight = animThemeColor(if (isLight) Color(0xFFE8E2D4) else Color(0xFF25252C), "surfaceHighlight")
    val borderSubtle = animThemeColor(if (isLight) Color(0x1C3D3529) else Color(0x1FFFFFFF), "borderSubtle")
    val borderGlass = animThemeColor(if (isLight) Color(0x283D3529) else Color(0x29FFFFFF), "borderGlass")
    val borderBright = animThemeColor(if (isLight) Color(0x3D3D3529) else Color(0x40FFFFFF), "borderBright")
    val topBarHazeTint = animThemeColor(if (isLight) Color(0xC4F5F1E6) else Color(0x660A0A0C), "topBarHaze")
    val topBarOverlayTint = animThemeColor(if (isLight) Color(0xDCF5F1E6) else Color(0x880A0A0C), "topBarOverlay")
    val bottomBarHazeTint = animThemeColor(if (isLight) Color(0xC2FCFBF7) else Color(0x66141418), "bottomBarHaze")
    val dockedBarHazeTint = animThemeColor(if (isLight) Color(0xD6FCFBF7) else Color(0x88141418), "dockedBarHaze")
    val glassHighlightStrong = animThemeColor(if (isLight) Color(0x1A3D3529) else Color(0x2EFFFFFF), "glassStrong")
    val glassHighlightSoft = animThemeColor(if (isLight) Color(0x0D3D3529) else Color(0x14FFFFFF), "glassSoft")
    val electricCyan = animThemeColor(if (isLight) Color(0xFF0284C7) else Color(0xFF38BDF8), "cyan")
    val signalGreen = animThemeColor(if (isLight) Color(0xFF059669) else Color(0xFF34D399), "green")
    val alertCrimson = animThemeColor(if (isLight) Color(0xFFDC2626) else Color(0xFFFF4D6A), "crimson")
    val warningAmber = animThemeColor(if (isLight) Color(0xFFD97706) else Color(0xFFF59E0B), "amber")
    val purpleTag = animThemeColor(if (isLight) Color(0xFF7C3AED) else Color(0xFFC084FC), "purple")
    val textPrimary = animThemeColor(if (isLight) Color(0xFF1F1E1B) else Color(0xFFF5F5F7), "textPrimary")
    val textSecondary = animThemeColor(if (isLight) Color(0xFF5C574E) else Color(0xFFA1A1AA), "textSecondary")
    val textMuted = animThemeColor(if (isLight) Color(0xFF878073) else Color(0xFF76767F), "textMuted")
    val animAccent = animThemeColor(palette.accent, "accent")
    val animGoldStart = animThemeColor(palette.gradientStart, "goldStart")
    val animGoldEnd = animThemeColor(palette.gradientEnd, "goldEnd")
    val animAmbientGold = animThemeColor(palette.ambientGlow, "ambientGold")
    val animOnAccent = animThemeColor(palette.onAccent, "onAccent")
    val animPrimaryContainer = animThemeColor(palette.containerColor, "primaryContainer")
    val animOnPrimaryContainer = animThemeColor(palette.onContainerColor, "onPrimaryContainer")

    WtmColors.applyAnimated(
        isLight = isLight,
        bgDark = bgDark,
        ambientIndigo = ambientIndigo,
        ambientViolet = ambientViolet,
        surfaceDark = surfaceDark,
        surfaceElevated = surfaceElevated,
        surfaceGlass = surfaceGlass,
        surfaceGlassElevated = surfaceGlassElevated,
        surfaceHighlight = surfaceHighlight,
        borderSubtle = borderSubtle,
        borderGlass = borderGlass,
        borderBright = borderBright,
        topBarHazeTint = topBarHazeTint,
        topBarOverlayTint = topBarOverlayTint,
        bottomBarHazeTint = bottomBarHazeTint,
        dockedBarHazeTint = dockedBarHazeTint,
        glassHighlightStrong = glassHighlightStrong,
        glassHighlightSoft = glassHighlightSoft,
        electricCyan = electricCyan,
        signalGreen = signalGreen,
        alertCrimson = alertCrimson,
        warningAmber = warningAmber,
        purpleTag = purpleTag,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        textMuted = textMuted,
        accent = animAccent,
        goldStart = animGoldStart,
        goldEnd = animGoldEnd,
        ambientGold = animAmbientGold,
        onAccent = animOnAccent
    )

    val colorScheme = if (isLight) {
        lightColorScheme(
            primary = animAccent,
            onPrimary = animOnAccent,
            primaryContainer = animPrimaryContainer,
            onPrimaryContainer = animOnPrimaryContainer,
            secondary = electricCyan,
            onSecondary = Color.White,
            secondaryContainer = animPrimaryContainer,
            onSecondaryContainer = animOnPrimaryContainer,
            tertiary = signalGreen,
            onTertiary = Color.White,
            error = alertCrimson,
            onError = Color.White,
            errorContainer = Color(0xFFFEE2E2),
            onErrorContainer = Color(0xFF991B1B),
            background = bgDark,
            onBackground = textPrimary,
            surface = surfaceDark,
            onSurface = textPrimary,
            surfaceVariant = surfaceHighlight,
            onSurfaceVariant = textSecondary,
            outline = borderGlass
        )
    } else {
        darkColorScheme(
            primary = animAccent,
            onPrimary = animOnAccent,
            primaryContainer = animPrimaryContainer,
            onPrimaryContainer = animOnPrimaryContainer,
            secondary = electricCyan,
            onSecondary = Color(0xFF082F49),
            secondaryContainer = animPrimaryContainer,
            onSecondaryContainer = animOnPrimaryContainer,
            tertiary = signalGreen,
            onTertiary = Color(0xFF052E16),
            error = alertCrimson,
            onError = Color.White,
            errorContainer = Color(0xFF3B0D18),
            onErrorContainer = Color(0xFFFECDD3),
            background = bgDark,
            onBackground = textPrimary,
            surface = surfaceDark,
            onSurface = textPrimary,
            surfaceVariant = surfaceElevated,
            onSurfaceVariant = textSecondary,
            outline = borderGlass
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = WtmTypography,
        shapes = WtmObsidianShapes,
        content = content
    )
}
