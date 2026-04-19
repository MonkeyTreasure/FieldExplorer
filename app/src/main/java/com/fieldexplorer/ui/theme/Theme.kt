package com.fieldexplorer.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColors = lightColorScheme(
    primary = FieldBlue,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = FieldBlueContainer,
    onPrimaryContainer = androidx.compose.ui.graphics.Color.White,
    background = FieldBackground,
    onBackground = FieldText,
    surface = FieldSurface,
    onSurface = FieldText,
    surfaceVariant = FieldSurfaceContainer,
    onSurfaceVariant = FieldMuted,
    outline = FieldOutline,
)

private val DarkColors = darkColorScheme(
    primary = FieldBlueContainer,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    background = androidx.compose.ui.graphics.Color(0xFF11131A),
    onBackground = androidx.compose.ui.graphics.Color(0xFFF0F2FA),
    surface = androidx.compose.ui.graphics.Color(0xFF1A1D24),
    onSurface = androidx.compose.ui.graphics.Color(0xFFF0F2FA),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFF272C36),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFFC5CAD8),
    outline = androidx.compose.ui.graphics.Color(0xFF5B6170),
)

@Composable
fun FieldExplorerTheme(
    useDarkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (useDarkTheme) DarkColors else LightColors,
        content = content,
    )
}
