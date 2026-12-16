package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.razor.nav2.settings.MapThemeMode

val LocalNavHudColors = staticCompositionLocalOf { NightHudColors }

@Composable
fun RazorNavTheme(
    mapThemeMode: MapThemeMode = MapThemeMode.NIGHT,
    content: @Composable () -> Unit
) {
    val hudColors = when (mapThemeMode) {
        MapThemeMode.DAY -> DayHudColors
        MapThemeMode.DUSK -> DuskHudColors
        MapThemeMode.NIGHT -> NightHudColors
    }

    val colorScheme = when (mapThemeMode) {
        MapThemeMode.DAY -> lightColorScheme(
            primary = hudColors.primaryAccent,
            onPrimary = hudColors.onPrimaryAccent,
            background = hudColors.hudSurface,
            onBackground = hudColors.hudOnSurface,
            surface = hudColors.hudSurfaceElevated,
            onSurface = hudColors.hudOnSurface,
            surfaceVariant = hudColors.hudSurfaceMuted,
            onSurfaceVariant = hudColors.hudOnSurfaceSecondary,
            outline = hudColors.hudDivider,
            error = hudColors.dangerContainer,
            onError = hudColors.onDangerContainer
        )
        MapThemeMode.DUSK, MapThemeMode.NIGHT -> darkColorScheme(
            primary = hudColors.primaryAccent,
            onPrimary = hudColors.onPrimaryAccent,
            background = hudColors.hudSurface,
            onBackground = hudColors.hudOnSurface,
            surface = hudColors.hudSurfaceElevated,
            onSurface = hudColors.hudOnSurface,
            surfaceVariant = hudColors.hudSurfaceMuted,
            onSurfaceVariant = hudColors.hudOnSurfaceSecondary,
            outline = hudColors.hudDivider,
            error = hudColors.dangerContainer,
            onError = hudColors.onDangerContainer
        )
    }

    CompositionLocalProvider(LocalNavHudColors provides hudColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RazorTypography,
            content = content
        )
    }
}
