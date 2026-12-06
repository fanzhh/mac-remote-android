package com.fanzhh.screenport.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Night = Color(0xFF07090E)
val NightElevated = Color(0xFF0C1017)
val Panel = Color(0xFF121722)
val PanelSoft = Color(0xFF171D29)
val PanelBorder = Color(0xFF242C3B)
val Accent = Color(0xFF7C9AFF)
val AccentDeep = Color(0xFF4D6BE8)
val Mint = Color(0xFF5ADBC3)
val Peach = Color(0xFFFFB27A)
val TextPrimary = Color(0xFFF3F6FB)
val TextSecondary = Color(0xFF9BA7BA)
val TextTertiary = Color(0xFF6D7A8F)
val Danger = Color(0xFFFF7A7A)

private val ScreenPortColors = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF081020),
    primaryContainer = Color(0xFF1C2A52),
    onPrimaryContainer = Color(0xFFD9E1FF),
    secondary = Mint,
    onSecondary = Color(0xFF04201B),
    tertiary = Peach,
    onTertiary = Color(0xFF2A1404),
    background = Night,
    onBackground = TextPrimary,
    surface = Panel,
    onSurface = TextPrimary,
    surfaceVariant = PanelSoft,
    onSurfaceVariant = TextSecondary,
    outline = PanelBorder,
    outlineVariant = Color(0xFF1A2130),
    error = Danger,
    onError = Color(0xFF2A0505),
)

private val ScreenPortTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 38.sp,
        letterSpacing = (-1).sp,
        lineHeight = 42.sp,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        letterSpacing = (-0.4).sp,
        lineHeight = 32.sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.3.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 0.5.sp,
    ),
)

@Composable
fun ScreenPortTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ScreenPortColors,
        typography = ScreenPortTypography,
        content = content,
    )
}

@Composable
fun ScreenPortBackground(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0C1019), Night, Color(0xFF06080C)),
                ),
            ),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0x337C9AFF), Color(0x00070A0F)),
                        center = Offset(900f, -200f),
                        radius = 1500f,
                    ),
                ),
        )
        content()
    }
}
