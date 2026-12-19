package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.PetCatalog

val BooknestShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

internal fun bookstyColorScheme(palette: String, dark: Boolean): ColorScheme {
    val tones = PaletteTones(PetCatalog.speciesFor(palette).color, dark)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = Color(tones.primary), onPrimary = Color(tones.onPrimary),
        primaryContainer = Color(tones.primaryContainer), onPrimaryContainer = Color(tones.onPrimaryContainer),
        secondary = Color(tones.secondary), onSecondary = Color(tones.onPrimary),
        secondaryContainer = Color(tones.secondaryContainer), onSecondaryContainer = Color(tones.onSecondaryContainer),
        tertiary = Color(tones.tertiary), onTertiary = Color(tones.onPrimary),
        tertiaryContainer = Color(tones.tertiaryContainer), onTertiaryContainer = Color(tones.onSecondaryContainer),
        background = Color(tones.background), onBackground = Color(tones.onSurface),
        surface = Color(tones.surface), onSurface = Color(tones.onSurface),
        surfaceVariant = Color(tones.surfaceVariant), onSurfaceVariant = Color(tones.onSurfaceVariant),
        surfaceTint = Color(tones.primary), outline = Color(tones.outline), outlineVariant = Color(tones.outlineVariant),
        surfaceDim = Color(tones.surfaceDim), surfaceBright = Color(tones.surfaceBright),
        surfaceContainerLowest = Color(tones.surfaceContainerLowest), surfaceContainerLow = Color(tones.surfaceContainerLow),
        surfaceContainer = Color(tones.surfaceContainer), surfaceContainerHigh = Color(tones.surfaceContainerHigh),
        surfaceContainerHighest = Color(tones.surfaceContainerHighest),
        inverseSurface = Color(tones.inverseSurface), inverseOnSurface = Color(tones.inverseOnSurface),
        inversePrimary = Color(tones.inversePrimary)
    )
}

@Composable
fun BooknestTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    palette: String = "lavender",
    content: @Composable () -> Unit
) {
    val colorScheme = remember(palette, darkTheme) { bookstyColorScheme(palette, darkTheme) }
    MaterialTheme(colorScheme = colorScheme, typography = BooknestTypography, shapes = BooknestShapes, content = content)
}
