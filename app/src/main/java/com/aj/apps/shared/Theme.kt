package com.aj.apps.shared

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF526747), onPrimary = Color.White,
    primaryContainer = Color(0xFFE8EDDF), onPrimaryContainer = Color(0xFF283329),
    background = Color(0xFFFAF8F3), onBackground = Color(0xFF283329),
    surface = Color(0xFFFFFEF9), onSurface = Color(0xFF283329),
    surfaceVariant = Color(0xFFE8EDDF), onSurfaceVariant = Color(0xFF626B5F),
    surfaceContainerLow = Color(0xFFFFFEF9), surfaceContainer = Color(0xFFE8EDDF), surfaceContainerHigh = Color(0xFFE8EDDF),
    outlineVariant = Color(0xFFD5D9CC), outline = Color(0xFF737D6D), error = Color(0xFFAA302B)
)
private val Dark = darkColorScheme(
    primary = Color(0xFFBBCEA6), onPrimary = Color(0xFF24351E),
    primaryContainer = Color(0xFF364532), onPrimaryContainer = Color(0xFFEEF0E9),
    background = Color(0xFF20241F), onBackground = Color(0xFFEEF0E9),
    surface = Color(0xFF2A3029), onSurface = Color(0xFFEEF0E9),
    surfaceVariant = Color(0xFF364532), onSurfaceVariant = Color(0xFFB4BCAE),
    surfaceContainerLow = Color(0xFF2A3029), surfaceContainer = Color(0xFF30392C), surfaceContainerHigh = Color(0xFF364532),
    outlineVariant = Color(0xFF4D5748), outline = Color(0xFF929D89), error = Color(0xFFFFB4AB)
)
@Immutable
data class StatusColors(val saved: Color, val waiting: Color, val active: Color, val failed: Color, val chart: Color)
val LocalStatusColors = staticCompositionLocalOf { StatusColors(Color.Unspecified, Color.Unspecified, Color.Unspecified, Color.Unspecified, Color.Unspecified) }
@Composable
fun AJTheme(appearance: Appearance = Appearance.System, content: @Composable () -> Unit) {
    val dark = appearance.isDark(isSystemInDarkTheme())
    val status = if (dark) StatusColors(Color(0xFFABD5B1), Color(0xFFE5C38B), Color(0xFFB4CDF5), Color(0xFFFFB4AB), Color(0xFF9FC8D4))
        else StatusColors(Color(0xFF315F3A), Color(0xFF73531A), Color(0xFF305B8A), Color(0xFFAA302B), Color(0xFF386471))
    CompositionLocalProvider(LocalStatusColors provides status) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
    }
}
