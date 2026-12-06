package com.fanzhh.screenport.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val PageBackground = Color(0xFFF5F8FC)
val Panel = Color.White
val PanelSoft = Color(0xFFEDF2F8)
val PanelBorder = Color(0xFFD5DFEB)
val Accent = Color(0xFF2457CF)
val AccentSoft = Color(0xFFE7EFFF)
val OnAccent = Color.White
val Success = Color(0xFF08714E)
val SuccessSoft = Color(0xFFE5F5ED)
val Warning = Color(0xFF89500A)
val WarningSoft = Color(0xFFFFF2DD)
val TextPrimary = Color(0xFF17243B)
val TextSecondary = Color(0xFF475773)
val TextTertiary = Color(0xFF566783)
val Danger = Color(0xFFAF263A)
val DangerSoft = Color(0xFFFCECEF)

private val ScreenPortColors = lightColorScheme(
    primary = Accent,
    onPrimary = OnAccent,
    primaryContainer = AccentSoft,
    onPrimaryContainer = TextPrimary,
    secondary = Success,
    onSecondary = Color.White,
    secondaryContainer = SuccessSoft,
    onSecondaryContainer = Success,
    tertiary = Warning,
    onTertiary = Color.White,
    tertiaryContainer = WarningSoft,
    onTertiaryContainer = Warning,
    background = PageBackground,
    onBackground = TextPrimary,
    surface = Panel,
    onSurface = TextPrimary,
    surfaceVariant = PanelSoft,
    onSurfaceVariant = TextSecondary,
    surfaceContainer = PanelSoft,
    surfaceContainerHigh = PanelSoft,
    surfaceContainerHighest = PanelSoft,
    outline = TextTertiary,
    outlineVariant = PanelBorder,
    error = Danger,
    onError = Color.White,
    errorContainer = DangerSoft,
    onErrorContainer = Danger,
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
    Box(Modifier.fillMaxSize().background(PageBackground)) {
        content()
    }
}
