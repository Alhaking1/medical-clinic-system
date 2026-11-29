package com.medical.clinic.aura.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.util.Calendar

/**
 * 👑 THE HEALING CANVAS THEME
 * Bespoke light medical design system.
 * Warm Silk White background, Serene Emerald accents, Rich Charcoal text.
 */
@Composable
fun AuraTheme(
    /** null = automatic hour-based choice via paletteForHour(hour). */
    darkTheme: Boolean? = null,
    content: @Composable () -> Unit
) {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val palette = when (darkTheme) {
        null -> paletteForHour(hour)
        true -> NightCanvasPalette
        false -> HealingCanvasPalette
    }

    val scheme = if (palette.isNight) darkColorScheme(
        primary = palette.teal,
        onPrimary = MidnightCanvas,
        primaryContainer = palette.tealDeep,
        onPrimaryContainer = NightTextPrimary,
        secondary = palette.teal,
        onSecondary = MidnightCanvas,
        secondaryContainer = MidnightSurface,
        onSecondaryContainer = NightTextPrimary,
        tertiary = Color(0xFF38BDF8),
        onTertiary = MidnightCanvas,
        background = palette.canvasBackground,
        onBackground = palette.textPrimary,
        surface = palette.cardBackground,
        onSurface = palette.textPrimary,
        surfaceVariant = MidnightSurface,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.canvasBorder,
        error = palette.danger,
        onError = Color.White
    ) else lightColorScheme(
        primary = SereneEmerald,
        onPrimary = Color.White,
        primaryContainer = SereneEmeraldLight,
        onPrimaryContainer = SereneEmeraldDark,
        secondary = SereneEmerald,
        onSecondary = Color.White,
        secondaryContainer = SoftApricot,
        onSecondaryContainer = RichCharcoal,
        tertiary = Color(0xFF0284C7),
        onTertiary = Color.White,
        background = SilkWhite,
        onBackground = RichCharcoal,
        surface = CardWhite,
        onSurface = RichCharcoal,
        surfaceVariant = SilkWhite,
        onSurfaceVariant = MutedCharcoal,
        outline = CanvasBorder,
        error = Color(0xFFEF4444), // matches @color/brand_danger
        onError = Color.White
    )

    val shapes = Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(32.dp)
    )

    CompositionLocalProvider(LocalAuraPalette provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AuraTypography,
            shapes = shapes,
            content = content
        )
    }
}
