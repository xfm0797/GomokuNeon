package com.neon.gomoku.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// ---------- 霓虹科技风调色板 ----------
val NeonCyan = Color(0xFF00E5FF)
val NeonPurple = Color(0xFF9C7BFF)
val NeonPink = Color(0xFFFF4D9E)
val NeonGold = Color(0xFFFFD54F)
val TextPrimary = Color(0xFFDDE7FF)
val TextDim = Color(0xFF8FA3D8)
val PanelDark = Color(0xFF0C1024)
val PanelBorder = Color(0xFF1C2547)

private val DarkColors = darkColorScheme(
    primary = NeonCyan,
    onPrimary = Color(0xFF04121A),
    secondary = NeonPurple,
    onSecondary = Color(0xFF0B0618),
    tertiary = NeonPink,
    background = Color(0xFF05060F),
    onBackground = TextPrimary,
    surface = PanelDark,
    onSurface = TextPrimary,
    surfaceVariant = Color(0xFF131A38),
    onSurfaceVariant = TextDim,
    error = Color(0xFFFF5370),
)

@Composable
fun GomokuNeonTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        typography = MaterialTheme.typography,
        content = content,
    )
}
