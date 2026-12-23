package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = CopperPrimary,
    onPrimary = Color.White,
    primaryContainer = CopperContainer,
    onPrimaryContainer = CopperDark,
    secondary = GraphiteDeep,
    onSecondary = Color.White,
    secondaryContainer = SoftStoneSurface,
    onSecondaryContainer = GraphiteDeep,
    tertiary = EmeraldVerified,
    onTertiary = Color.White,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = EmeraldVerified,
    background = LimestoneBg,
    onBackground = GraphiteDeep,
    surface = PureSurface,
    onSurface = GraphiteDeep,
    surfaceVariant = SoftStoneSurface,
    onSurfaceVariant = GraphiteMuted,
    outline = SubtleOutline,
    outlineVariant = StrongOutline,
    error = AlertCrimson,
    onError = Color.White,
    errorContainer = AlertCrimsonContainer,
    onErrorContainer = AlertCrimson
)

private val DarkColorScheme = darkColorScheme(
    primary = AmberHighlight,
    onPrimary = GraphiteDeep,
    primaryContainer = Color(0xFF4A2A11),
    onPrimaryContainer = CopperContainer,
    secondary = Color(0xFFD5D2CA),
    onSecondary = GraphiteDeep,
    secondaryContainer = DarkSurfaceHigh,
    onSecondaryContainer = DarkOnSurface,
    tertiary = EmeraldBright,
    onTertiary = GraphiteDeep,
    tertiaryContainer = Color(0xFF0B3B2B),
    onTertiaryContainer = EmeraldContainer,
    background = DarkBg,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceHigh,
    onSurfaceVariant = DarkOnSurfaceMuted,
    outline = DarkOutline,
    outlineVariant = Color(0xFF525C6A),
    error = Color(0xFFFF897D),
    onError = Color(0xFF4D0C07),
    errorContainer = Color(0xFF5C1914),
    onErrorContainer = AlertCrimsonContainer
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ConstructionMapTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
