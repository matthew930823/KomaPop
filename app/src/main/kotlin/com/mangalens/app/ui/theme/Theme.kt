package com.mangalens.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val MangaLensColorScheme = darkColorScheme(
    primary = MatchaPrimary,
    onPrimary = MatchaOnPrimary,
    primaryContainer = MatchaPrimaryContainer,
    onPrimaryContainer = MatchaOnPrimaryContainer,
    secondary = MatchaSecondary,
    onSecondary = MatchaOnSecondary,
    secondaryContainer = MatchaSecondaryContainer,
    onSecondaryContainer = MatchaOnSecondaryContainer,
    tertiary = CoralTertiary,
    onTertiary = CoralOnTertiary,
    tertiaryContainer = CoralTertiaryContainer,
    onTertiaryContainer = CoralOnTertiaryContainer,
    error = ErrorRose,
    onError = OnErrorRose,
    errorContainer = ErrorContainerRed,
    onErrorContainer = OnErrorContainerRose,
    background = NightInkBg,
    onBackground = InkText,
    surface = NightInkLow,
    onSurface = InkText,
    surfaceVariant = NightInkHigh,
    onSurfaceVariant = InkTextMuted,
    outline = InkOutline,
    outlineVariant = InkOutlineVariant,
    inverseSurface = PaperCream,
    inverseOnSurface = OnPaperCream,
)

@Composable
fun MangaLensTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = MangaLensColorScheme,
        typography = MangaLensTypography,
        content = content,
    )
}
