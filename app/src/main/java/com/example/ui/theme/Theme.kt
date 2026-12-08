package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val RijalDarkColorScheme = darkColorScheme(
    primary = DarkEmeraldPrimary,
    onPrimary = OnEmeraldContainer,
    primaryContainer = DarkEmeraldContainer,
    onPrimaryContainer = EmeraldContainer,
    secondary = DarkGold,
    onSecondary = CharcoalInk,
    secondaryContainer = GoldDeep,
    onSecondaryContainer = GoldLight,
    tertiary = EmeraldMedium,
    background = DarkSurface,
    onBackground = IvoryWhite,
    surface = DarkSurfaceElevated,
    onSurface = IvoryWhite,
    surfaceVariant = ColorTokens.DarkSurfaceVariant,
    onSurfaceVariant = OutlineGrey,
    outline = SlateGrey,
    error = AbsentRed,
    onError = PureWhite
)

private object ColorTokens {
    val DarkSurfaceVariant = androidx.compose.ui.graphics.Color(0xFF1C2D24)
}

private val RijalLightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = PureWhite,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = DawnGold,
    onSecondary = PureWhite,
    secondaryContainer = GoldLight,
    onSecondaryContainer = GoldDeep,
    tertiary = EmeraldDeep,
    onTertiary = PureWhite,
    background = IvoryWhite,
    onBackground = CharcoalInk,
    surface = PureWhite,
    onSurface = CharcoalInk,
    surfaceVariant = SoftGrey,
    onSurfaceVariant = SlateGrey,
    outline = OutlineGrey,
    error = AbsentRed,
    onError = PureWhite,
    errorContainer = AbsentRedBg,
    onErrorContainer = AbsentRed
)

val RijalShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RijalUlFajarTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) RijalDarkColorScheme else RijalLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = RijalShapes,
        content = content
    )
}
