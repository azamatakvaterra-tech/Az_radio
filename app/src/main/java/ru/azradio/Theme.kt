package ru.azradio

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF0E7C86),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBFEFF3),
    onPrimaryContainer = Color(0xFF00363B),
    secondary = Color(0xFF4A6366),
    secondaryContainer = Color(0xFFCDE7EA),
    onSecondaryContainer = Color(0xFF051F22),
    background = Color(0xFFF7FAFB),
    onBackground = Color(0xFF171D1E),
    surface = Color(0xFFF7FAFB),
    onSurface = Color(0xFF171D1E),
    surfaceVariant = Color(0xFFDBE4E6),
    onSurfaceVariant = Color(0xFF3F4849),
    surfaceTint = Color(0xFF0E7C86),
    surfaceContainer = Color(0xFFEAF1F2),
    surfaceContainerHigh = Color(0xFFE4ECED),
    outline = Color(0xFF6F797A),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF58D3DD),
    onPrimary = Color(0xFF00363B),
    primaryContainer = Color(0xFF004F55),
    onPrimaryContainer = Color(0xFF9BF0F9),
    secondary = Color(0xFFB1CBCF),
    secondaryContainer = Color(0xFF334B4E),
    onSecondaryContainer = Color(0xFFCDE7EA),
    background = Color(0xFF0E1415),
    onBackground = Color(0xFFDDE3E4),
    surface = Color(0xFF0E1415),
    onSurface = Color(0xFFDDE3E4),
    surfaceVariant = Color(0xFF3F4849),
    onSurfaceVariant = Color(0xFFBFC8CA),
    surfaceTint = Color(0xFF58D3DD),
    surfaceContainer = Color(0xFF1A2123),
    surfaceContainerHigh = Color(0xFF242B2D),
    outline = Color(0xFF899294),
)

@Composable
fun AzRadioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        content = content
    )
}
