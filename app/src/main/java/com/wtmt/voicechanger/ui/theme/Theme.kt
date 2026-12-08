package com.wtmt.voicechanger.ui.theme

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object WtmColors {
    // Deep matte carbon / industrial obsidian surfaces
    val BgDark = Color(0xFF0A0C0F)
    val BgGridLine = Color(0xFF161C24)
    val SurfaceDark = Color(0xFF11151C)
    val SurfaceElevated = Color(0xFF181E27)
    val SurfaceHighlight = Color(0xFF222A37)
    val BorderSubtle = Color(0xFF283141)
    val BorderBright = Color(0xFF475569)

    // Arknights / Techwear high-contrast tactical accents
    val TechYellow = Color(0xFFFACC15)
    val AmberGold = TechYellow // alias
    val AmberDark = Color(0xFF523C05)
    val ElectricCyan = Color(0xFF22D3EE)
    val InfoBlue = ElectricCyan // alias
    val SignalGreen = Color(0xFF34D399)
    val RadarGreen = SignalGreen // alias
    val AlertCrimson = Color(0xFFFF3B5C)
    val AlertRed = AlertCrimson // alias
    val PurpleTag = Color(0xFFC084FC)

    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF5B677B)
}

object TechShapes {
    val CardChamfer = CutCornerShape(topStart = 0.dp, topEnd = 14.dp, bottomEnd = 0.dp, bottomStart = 14.dp)
    val CardSmall = CutCornerShape(topStart = 0.dp, topEnd = 8.dp, bottomEnd = 0.dp, bottomStart = 8.dp)
    val ButtonChamfer = CutCornerShape(topStart = 0.dp, topEnd = 10.dp, bottomEnd = 0.dp, bottomStart = 10.dp)
    val TagChamfer = CutCornerShape(topStart = 0.dp, topEnd = 5.dp, bottomEnd = 0.dp, bottomStart = 5.dp)
}

private val WtmTechShapes = Shapes(
    extraSmall = TechShapes.TagChamfer,
    small = TechShapes.CardSmall,
    medium = TechShapes.CardChamfer,
    large = TechShapes.CardChamfer
)

private val WtmDarkColorScheme = darkColorScheme(
    primary = WtmColors.TechYellow,
    onPrimary = Color(0xFF0A0C0F),
    primaryContainer = Color(0xFF3D3107),
    onPrimaryContainer = Color(0xFFFEF08A),
    secondary = WtmColors.ElectricCyan,
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = Color(0xFF0E3A46),
    onSecondaryContainer = Color(0xFFA5F3FC),
    tertiary = WtmColors.SignalGreen,
    onTertiary = Color(0xFF052E16),
    error = WtmColors.AlertCrimson,
    onError = Color.White,
    errorContainer = Color(0xFF4C0D1A),
    onErrorContainer = Color(0xFFFECDD3),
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
        shapes = WtmTechShapes,
        content = content
    )
}
