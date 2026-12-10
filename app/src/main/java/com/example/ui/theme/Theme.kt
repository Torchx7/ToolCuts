package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemePreference(val label: String) {
    DARK_CRIMSON("Black & Red"),
    LIGHT_CRIMSON("Light Mode"),
    SYSTEM("System")
}

private val ToolCutsDarkColorScheme = darkColorScheme(
    primary = CrimsonPrimary,
    onPrimary = Color.White,
    primaryContainer = CrimsonContainerDark,
    onPrimaryContainer = CrimsonOnContainerDark,
    secondary = CrimsonBright,
    onSecondary = Color.White,
    secondaryContainer = CarbonElevated,
    onSecondaryContainer = IceSilver,
    tertiary = EmberOrange,
    onTertiary = Color.White,
    background = ObsidianBlack,
    onBackground = IceSilver,
    surface = CharcoalSurface,
    onSurface = IceSilver,
    surfaceVariant = GraphiteCard,
    onSurfaceVariant = AshGray,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = GraphiteCard,
    surfaceContainerHigh = CarbonElevated,
    outline = SteelBorder,
    outlineVariant = Color(0xFF26262F),
    error = Color(0xFFFF5370),
    onError = Color.Black
)

private val ToolCutsLightColorScheme = lightColorScheme(
    primary = CrimsonPrimary,
    onPrimary = Color.White,
    primaryContainer = CrimsonContainerLight,
    onPrimaryContainer = CrimsonOnContainerLight,
    secondary = CrimsonDeep,
    onSecondary = Color.White,
    secondaryContainer = MistCard,
    onSecondaryContainer = InkBlack,
    tertiary = EmberOrange,
    onTertiary = Color.White,
    background = AlabasterBg,
    onBackground = InkBlack,
    surface = CrispWhiteSurface,
    onSurface = InkBlack,
    surfaceVariant = MistCard,
    onSurfaceVariant = SlateMuted,
    surfaceContainerLowest = CrispWhiteSurface,
    surfaceContainerLow = AlabasterBg,
    surfaceContainer = MistCard,
    surfaceContainerHigh = Color(0xFFE7E7EE),
    outline = LightBorder,
    outlineVariant = Color(0xFFD4D4DE),
    error = Color(0xFFDC2626),
    onError = Color.White
)

val ToolCutsShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ToolCutsTheme(
    themePreference: ThemePreference = ThemePreference.DARK_CRIMSON,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themePreference) {
        ThemePreference.DARK_CRIMSON -> true
        ThemePreference.LIGHT_CRIMSON -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (useDarkTheme) ToolCutsDarkColorScheme else ToolCutsLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !useDarkTheme
                isAppearanceLightNavigationBars = !useDarkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = ToolCutsShapes,
        content = content
    )
}
