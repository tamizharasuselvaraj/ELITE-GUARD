package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = MetallicGold,
    onPrimary = ObsidianBlack,
    primaryContainer = MetallicGoldSoft,
    onPrimaryContainer = MetallicGoldBright,
    secondary = ChampagneGold,
    onSecondary = ObsidianBlack,
    secondaryContainer = ObsidianElevated,
    onSecondaryContainer = WarmIvoryText,
    tertiary = MutedGreen,
    onTertiary = ObsidianBlack,
    tertiaryContainer = MutedGreenDarkSoft,
    onTertiaryContainer = WarmIvoryText,
    error = MutedRed,
    onError = ObsidianBlack,
    errorContainer = MutedRedDarkSoft,
    onErrorContainer = WarmIvoryText,
    background = ObsidianBlack,
    onBackground = WarmIvoryText,
    surface = ObsidianSurface,
    onSurface = WarmIvoryText,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = WarmIvoryMuted,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianElevated,
    surfaceContainerHighest = ObsidianBorder,
    outline = MetallicGoldBorder,
    outlineVariant = ObsidianDivider
)

private val LightColorScheme = lightColorScheme(
    primary = ChampagneGoldDeep,
    onPrimary = WarmWhiteCard,
    primaryContainer = ChampagneGoldSoft,
    onPrimaryContainer = DeepCharcoal,
    secondary = WarmTaupe,
    onSecondary = WarmWhiteCard,
    secondaryContainer = SoftSand,
    onSecondaryContainer = DeepCharcoal,
    tertiary = MutedGreen,
    onTertiary = WarmWhiteCard,
    tertiaryContainer = MutedGreenSoft,
    onTertiaryContainer = DeepCharcoal,
    error = MutedRed,
    onError = WarmWhiteCard,
    errorContainer = MutedRedSoft,
    onErrorContainer = DeepCharcoal,
    background = CreamBg,
    onBackground = DeepCharcoal,
    surface = IvorySurface,
    onSurface = DeepCharcoal,
    surfaceVariant = SoftSand,
    onSurfaceVariant = WarmGrey,
    surfaceContainerLowest = WarmWhiteCard,
    surfaceContainerLow = IvorySurface,
    surfaceContainer = CreamBg,
    surfaceContainerHigh = SoftSand,
    surfaceContainerHighest = SoftBeigeBorder,
    outline = SoftBeigeBorder,
    outlineVariant = WarmDivider
)

val PaperGuardShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PaperGuardTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = PaperGuardShapes,
        content = content
    )
}
