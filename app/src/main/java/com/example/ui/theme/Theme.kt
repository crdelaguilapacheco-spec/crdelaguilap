package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = TealSpark,
    onPrimary = Color(0xFF032322),
    primaryContainer = TealSparkContainer,
    onPrimaryContainer = OnTealSparkContainer,
    secondary = StudioAmber,
    onSecondary = Color(0xFF231302),
    secondaryContainer = StudioAmberContainer,
    onSecondaryContainer = OnStudioAmberContainer,
    tertiary = ElectricBlue,
    onTertiary = Color(0xFF07192E),
    tertiaryContainer = ElectricBlueContainer,
    onTertiaryContainer = Color(0xFFE0F2FE),
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = Color(0xFF232E44),
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF1B2436),
    error = ErrorCoral,
    onError = Color(0xFF450A0A),
    errorContainer = ErrorCoralContainer,
    onErrorContainer = Color(0xFFFECACA),
)

private val LightColorScheme = lightColorScheme(
    primary = TealDeep,
    onPrimary = Color.White,
    primaryContainer = TealLightContainer,
    onPrimaryContainer = Color(0xFF042F2E),
    secondary = AmberDeep,
    onSecondary = Color.White,
    secondaryContainer = AmberLightContainer,
    onSecondaryContainer = Color(0xFF451A03),
    tertiary = Color(0xFF0284C7),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE0F2FE),
    onTertiaryContainer = Color(0xFF0C4A6E),
    background = CloudBg,
    onBackground = TextPrimaryLight,
    surface = CloudSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = CloudSurfaceVariant,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = CloudSurface,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = CloudSurfaceVariant,
    surfaceContainerHigh = CloudSurfaceHigh,
    surfaceContainerHighest = Color(0xFFD6E0EC),
    outline = CloudOutline,
    outlineVariant = CloudOutlineVariant,
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

val SkillForgeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SkillForgeTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = SkillForgeTypography,
        shapes = SkillForgeShapes,
        content = content
    )
}
