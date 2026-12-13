package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val RoninDarkColorScheme = darkColorScheme(
    primary = CrimsonLacquer,
    onPrimary = AshParchment,
    secondary = PostureGold,
    onSecondary = AshObsidian,
    tertiary = MistSilver,
    onTertiary = AshObsidian,
    background = AshObsidian,
    onBackground = AshParchment,
    surface = ShrineSlate,
    onSurface = AshParchment,
    surfaceVariant = HudGlass,
    onSurfaceVariant = MistSilver,
    outline = SmokeBorder,
    error = VitalityCrimson
)

@Composable
fun RoninTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = RoninDarkColorScheme,
        typography = RoninTypography,
        content = content
    )
}
