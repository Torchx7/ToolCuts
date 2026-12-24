package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemePreference(
    val label: String,
    val description: String,
    val swatchPrimary: Color,
    val swatchSecondary: Color
) {
    DARK_CRIMSON(
        label = "Black & Red",
        description = "Obsidian Black & Crimson Red",
        swatchPrimary = CrimsonPrimary,
        swatchSecondary = ObsidianBlack
    ),
    FIRE_TORCH(
        label = "Fire",
        description = "Supernova flame & molten ember palette",
        swatchPrimary = TorchPrimary,
        swatchSecondary = TorchSecondary
    ),
    ICE_CRYO(
        label = "Ice",
        description = "Sub-zero glacier & frost crystal palette",
        swatchPrimary = CryoPrimary,
        swatchSecondary = CryoSecondary
    ),
    LIGHT_CRIMSON(
        label = "Light Mode",
        description = "Clean alabaster & crimson accents",
        swatchPrimary = CrimsonPrimary,
        swatchSecondary = AlabasterBg
    ),
    SYSTEM(
        label = "System",
        description = "Follows your device dark or light setting",
        swatchPrimary = CrimsonBright,
        swatchSecondary = SlateMuted
    )
}

val LocalToolCutsThemePreference = staticCompositionLocalOf { ThemePreference.DARK_CRIMSON }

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

private val ToolCutsFireColorScheme = darkColorScheme(
    primary = TorchPrimary,
    onPrimary = Color.White,
    primaryContainer = TorchContainer,
    onPrimaryContainer = TorchOnContainer,
    secondary = TorchSecondary,
    onSecondary = Color(0xFF1F0A00),
    secondaryContainer = TorchElevated,
    onSecondaryContainer = TorchText,
    tertiary = TorchTertiary,
    onTertiary = Color(0xFF241400),
    background = TorchBg,
    onBackground = TorchText,
    surface = TorchSurface,
    onSurface = TorchText,
    surfaceVariant = TorchCard,
    onSurfaceVariant = TorchTextMuted,
    surfaceContainerLowest = TorchBg,
    surfaceContainerLow = TorchSurface,
    surfaceContainer = TorchCard,
    surfaceContainerHigh = TorchElevated,
    outline = TorchBorder,
    outlineVariant = TorchBorderSubtle,
    error = Color(0xFFFF4D6D),
    onError = Color.Black
)

private val ToolCutsIceColorScheme = darkColorScheme(
    primary = CryoPrimary,
    onPrimary = Color(0xFF001C26),
    primaryContainer = CryoContainer,
    onPrimaryContainer = CryoOnContainer,
    secondary = CryoSecondary,
    onSecondary = Color(0xFF021C26),
    secondaryContainer = CryoElevated,
    onSecondaryContainer = CryoText,
    tertiary = CryoTertiary,
    onTertiary = Color(0xFF04202C),
    background = CryoBg,
    onBackground = CryoText,
    surface = CryoSurface,
    onSurface = CryoText,
    surfaceVariant = CryoCard,
    onSurfaceVariant = CryoTextMuted,
    surfaceContainerLowest = CryoBg,
    surfaceContainerLow = CryoSurface,
    surfaceContainer = CryoCard,
    surfaceContainerHigh = CryoElevated,
    outline = CryoBorder,
    outlineVariant = CryoBorderSubtle,
    error = Color(0xFFFF6B81),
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
        ThemePreference.DARK_CRIMSON,
        ThemePreference.FIRE_TORCH,
        ThemePreference.ICE_CRYO -> true
        ThemePreference.LIGHT_CRIMSON -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = when (themePreference) {
        ThemePreference.DARK_CRIMSON -> ToolCutsDarkColorScheme
        ThemePreference.FIRE_TORCH -> ToolCutsFireColorScheme
        ThemePreference.ICE_CRYO -> ToolCutsIceColorScheme
        ThemePreference.LIGHT_CRIMSON -> ToolCutsLightColorScheme
        ThemePreference.SYSTEM -> if (useDarkTheme) ToolCutsDarkColorScheme else ToolCutsLightColorScheme
    }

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

    CompositionLocalProvider(LocalToolCutsThemePreference provides themePreference) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = ToolCutsShapes,
            content = content
        )
    }
}
