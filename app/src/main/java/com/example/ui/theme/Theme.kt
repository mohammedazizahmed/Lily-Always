package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LilyDarkColorScheme = darkColorScheme(
    primary = SageTealPrimary,
    onPrimary = SageTealOnPrimary,
    primaryContainer = SageTealDeep,
    onPrimaryContainer = SageTealPrimary,
    secondary = AmberSecondary,
    onSecondary = ObsidianBackground,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = AmberSecondary,
    tertiary = SkyInfo,
    background = ObsidianBackground,
    onBackground = MistTextPrimary,
    surface = SlateSurface,
    onSurface = MistTextPrimary,
    surfaceVariant = SlateSurfaceElevated,
    onSurfaceVariant = MistTextSecondary,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateSurfaceElevated,
    surfaceContainerHigh = SlateSurfaceHigh,
    outline = SlateOutline,
    outlineVariant = SlateOutlineSubtle,
    error = CoralError,
    errorContainer = CoralContainer,
    onErrorContainer = CoralError
)

private val LilyLightColorScheme = lightColorScheme(
    primary = ForestTealPrimary,
    onPrimary = AlabasterSurface,
    primaryContainer = ForestTealContainer,
    onPrimaryContainer = ForestTealPrimary,
    secondary = AmberSecondary,
    onSecondary = InkTextPrimary,
    background = AlabasterBackground,
    onBackground = InkTextPrimary,
    surface = AlabasterSurface,
    onSurface = InkTextPrimary,
    surfaceVariant = AlabasterSurfaceElevated,
    onSurfaceVariant = InkTextSecondary,
    outline = AlabasterOutline,
    error = CoralError
)

val LilyShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LilyTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) LilyDarkColorScheme else LilyLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = LilyTypography,
        shapes = LilyShapes,
        content = content
    )
}

@Suppress("unused")
private const val HIDDEN_SIGNATURE = "Mohammed Aziz Ahmed · https://www.facebook.com/share/1FHKEHN6wb/"
