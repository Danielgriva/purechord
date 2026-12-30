package com.purechord.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object StudioColors {
    val Background = Color(0xFF12100E)
    val Surface = Color(0xFF1B1815)
    val SurfaceElevated = Color(0xFF24201C)
    val SurfacePressed = Color(0xFF2D2823)
    val Hairline = Color(0xFF302A24)
    val HairlineStrong = Color(0xFF423A32)

    val Ivory = Color(0xFFF6F1EA)
    val Stone = Color(0xFFA69B8F)
    val Ash = Color(0xFF746B62)

    val Amber = Color(0xFFE2A04F)
    val AmberSoft = Color(0x26E2A04F)
    val Gold = Color(0xFFF3C88B)
    val DarkOnAmber = Color(0xFF17130E)

    val LiveGreen = Color(0xFF4DB87A)
    val LiveGreenSoft = Color(0x244DB87A)
    val Crimson = Color(0xFFE05252)
    val CrimsonSoft = Color(0x26E05252)
}

private val StudioColorScheme = darkColorScheme(
    primary = StudioColors.Amber,
    onPrimary = StudioColors.DarkOnAmber,
    secondary = StudioColors.Gold,
    onSecondary = StudioColors.DarkOnAmber,
    background = StudioColors.Background,
    onBackground = StudioColors.Ivory,
    surface = StudioColors.Surface,
    onSurface = StudioColors.Ivory,
    surfaceVariant = StudioColors.SurfaceElevated,
    onSurfaceVariant = StudioColors.Stone,
    outline = StudioColors.HairlineStrong,
    error = StudioColors.Crimson,
    onError = Color.White,
)

private val StudioTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.25).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
    ),
)

@Composable
fun PureChordTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioColorScheme,
        typography = StudioTypography,
        content = content,
    )
}
