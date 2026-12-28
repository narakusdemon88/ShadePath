package com.shadepath.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = ShadeTeal,
    onPrimary = Color.White,
    primaryContainer = ShadeTealContainer,
    onPrimaryContainer = OnShadeTealContainer,
    secondary = SunAmber,
    onSecondary = Color(0xFF1F2937),
    secondaryContainer = SunContainer,
    onSecondaryContainer = OnSunContainer,
    tertiary = SunCoral,
    background = SurfaceLight,
    onBackground = NightNavy,
    surface = CardWhite,
    onSurface = NightNavy,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = MutedSlate,
    outline = BorderSlate
)

val ShadePathTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

@Composable
fun ShadePathTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = ShadePathTypography,
        content = content
    )
}
