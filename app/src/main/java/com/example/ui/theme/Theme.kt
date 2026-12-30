package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val PRSocialColorScheme = darkColorScheme(
    primary = PrOrangePrimary,
    onPrimary = ObsidianBg,
    secondary = PrOrangeAccent,
    onSecondary = TextPrimary,
    error = BlockedRose,
    onError = TextPrimary,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = TextMuted,
    outline = ObsidianBorder
)

@Composable
fun PRWorkTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PRSocialColorScheme,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(10.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(22.dp),
            extraLarge = RoundedCornerShape(28.dp)
        ),
        typography = PRWorkTypography,
        content = content
    )
}
