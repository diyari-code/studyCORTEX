package com.studycortex.pro.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val MonoFontFamily: FontFamily = FontFamily.Monospace

private val StudyCortexDarkScheme = darkColorScheme(
    primary = CortexColors.Primary,
    onPrimary = CortexColors.OnPrimary,
    primaryContainer = CortexColors.PrimaryLight,
    onPrimaryContainer = CortexColors.PrimaryText,
    secondary = CortexColors.School,
    onSecondary = CortexColors.Bg,
    background = CortexColors.Bg,
    onBackground = CortexColors.Text,
    surface = CortexColors.CardBg,
    onSurface = CortexColors.Text,
    surfaceVariant = CortexColors.Surface2,
    onSurfaceVariant = CortexColors.TextSecondary,
    outline = CortexColors.BorderStrong,
    outlineVariant = CortexColors.Border,
    error = CortexColors.Danger,
    onError = CortexColors.OnPrimary,
    errorContainer = CortexColors.DangerBg,
    onErrorContainer = CortexColors.DangerText
)

private val StudyCortexTypography = Typography(
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.Text, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = CortexColors.Text),
    titleSmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextSecondary),
    bodyMedium = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Normal, color = CortexColors.Text),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = CortexColors.TextMuted),
    labelMedium = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp, color = CortexColors.TextSecondary),
    labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, color = CortexColors.TextMuted)
)

@Composable
fun StudyCortexTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudyCortexDarkScheme,
        typography = StudyCortexTypography,
        content = content
    )
}
