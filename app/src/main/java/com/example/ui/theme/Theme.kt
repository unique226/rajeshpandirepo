package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val JarvisDarkColorScheme = darkColorScheme(
    primary = JarvisCyan,
    onPrimary = JarvisObsidian,
    primaryContainer = JarvisCobaltDeep,
    onPrimaryContainer = JarvisIceBlue,
    secondary = JarvisCobalt,
    onSecondary = JarvisTextPrimary,
    secondaryContainer = JarvisSurfaceVariant,
    onSecondaryContainer = JarvisIceBlue,
    tertiary = JarvisIceBlue,
    onTertiary = JarvisObsidian,
    background = JarvisObsidian,
    onBackground = JarvisTextPrimary,
    surface = JarvisSurface,
    onSurface = JarvisTextPrimary,
    surfaceVariant = JarvisSurfaceVariant,
    onSurfaceVariant = JarvisTextSecondary,
    surfaceContainerLow = JarvisDeepNavy,
    surfaceContainer = JarvisSurface,
    surfaceContainerHigh = JarvisSurfaceVariant,
    surfaceContainerHighest = JarvisSurfaceBright,
    outline = JarvisOutline,
    outlineVariant = JarvisOutlineGlow,
    error = JarvisError,
    onError = JarvisObsidian
)

val JarvisShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun JarvisTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = JarvisDarkColorScheme,
        typography = JarvisTypography,
        shapes = JarvisShapes,
        content = content
    )
}
