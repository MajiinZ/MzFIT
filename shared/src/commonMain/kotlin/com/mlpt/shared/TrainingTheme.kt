package com.mlpt.shared

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Shared tokens keep every training surface part of the same visual language.
val Ink = Color(0xFF182B25)
val BrandNavy = Color(0xFF102E26)
val BrandLime = Color(0xFFD5F586)
val PerformanceBlue = Color(0xFF23664D)
val AppBackground = Color(0xFFF5F6F2)
val CardSurface = Color(0xFFFFFFFF)
val SoftBlue = Color(0xFFEAF1E9)
val SecondaryText = Color(0xFF59685F)
val Divider = Color(0xFFDAE2D9)
val HeroAccent = Color(0xFF24523D)

private fun type(size: Int, height: Int, weight: FontWeight = FontWeight.Normal, spacing: Float = 0f) =
    TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = weight, fontSize = size.sp, lineHeight = height.sp, letterSpacing = spacing.sp)

@Composable
fun TrainingTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = PerformanceBlue, onPrimary = CardSurface, primaryContainer = SoftBlue,
            onPrimaryContainer = Ink, secondary = PerformanceBlue, onSecondary = CardSurface,
            secondaryContainer = SoftBlue, onSecondaryContainer = Ink,
            tertiary = Ink, onTertiary = CardSurface,
            background = AppBackground, onBackground = Ink,
            surface = CardSurface, onSurface = Ink,
            surfaceVariant = SoftBlue, onSurfaceVariant = SecondaryText,
            outline = SecondaryText, outlineVariant = Divider, surfaceTint = PerformanceBlue,
        ),
        shapes = Shapes(extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(32.dp)),
        typography = Typography(
            displayLarge = type(52, 58, FontWeight.Bold, -1.5f),
            displayMedium = type(44, 50, FontWeight.Bold, -1.2f),
            displaySmall = type(36, 42, FontWeight.Bold, -1f),
            headlineLarge = type(30, 37, FontWeight.Bold, -.8f),
            headlineMedium = type(25, 32, FontWeight.SemiBold, -.5f),
            headlineSmall = type(22, 29, FontWeight.SemiBold, -.3f),
            titleLarge = type(20, 27, FontWeight.SemiBold, -.3f),
            titleMedium = type(16, 23, FontWeight.SemiBold),
            titleSmall = type(14, 21, FontWeight.SemiBold),
            bodyLarge = type(16, 25), bodyMedium = type(14, 22), bodySmall = type(12, 19),
            labelLarge = type(14, 20, FontWeight.SemiBold, .2f),
            labelMedium = type(12, 17, FontWeight.SemiBold, .3f),
            labelSmall = type(11, 16, FontWeight.Medium, .5f),
        ), content = content,
    )
}
