package app.cupnlog.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import app.cupnlog.data.ThemeMode

// Warm coffee-inspired palette with explicit surfaceContainer ramp.
internal val LightScheme = lightColorScheme(
    primary = Color(0xFF8A4B29),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF4D8C1),
    onPrimaryContainer = Color(0xFF341909),
    secondary = Color(0xFF6B584B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEBE0D5),
    onSecondaryContainer = Color(0xFF281E17),
    tertiary = Color(0xFF486442),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD5E6CE),
    onTertiaryContainer = Color(0xFF142611),
    background = Color(0xFFFAF5EE),
    onBackground = Color(0xFF221712),
    surface = Color(0xFFFAF5EE),
    onSurface = Color(0xFF221712),
    surfaceVariant = Color(0xFFEFE3D4),
    onSurfaceVariant = Color(0xFF655247),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4ECE1),
    surfaceContainer = Color(0xFFEFE3D4),
    surfaceContainerHigh = Color(0xFFE7D6C2),
    surfaceContainerHighest = Color(0xFFDEC7AE),
    outline = Color(0xFF877366),
    outlineVariant = Color(0xFFD5C0AE),
)

internal val DarkScheme = darkColorScheme(
    primary = Color(0xFFE8AE80),
    onPrimary = Color(0xFF3C1E0B),
    primaryContainer = Color(0xFF5E341B),
    onPrimaryContainer = Color(0xFFFFDCC3),
    secondary = Color(0xFFD2C0B1),
    onSecondary = Color(0xFF362B22),
    secondaryContainer = Color(0xFF4D4036),
    onSecondaryContainer = Color(0xFFF2E4D8),
    tertiary = Color(0xFFA8C99F),
    onTertiary = Color(0xFF193314),
    tertiaryContainer = Color(0xFF2B3E27),
    onTertiaryContainer = Color(0xFFD7EBCF),
    background = Color(0xFF140F0C),
    onBackground = Color(0xFFF3E5DA),
    surface = Color(0xFF140F0C),
    onSurface = Color(0xFFF3E5DA),
    surfaceVariant = Color(0xFF3B2D24),
    onSurfaceVariant = Color(0xFFB8A395),
    surfaceContainerLowest = Color(0xFF0F0B09),
    surfaceContainerLow = Color(0xFF1D1612),
    surfaceContainer = Color(0xFF251C17),
    surfaceContainerHigh = Color(0xFF30241D),
    surfaceContainerHighest = Color(0xFF3B2D24),
    outline = Color(0xFF9C887B),
    outlineVariant = Color(0xFF4A392F),
)

/** Platform colour scheme: Android may follow wallpaper dynamics; iOS uses the brand schemes. */
@Composable
expect fun platformColorScheme(darkTheme: Boolean, dynamicColor: Boolean): ColorScheme

/** Resolves [ThemeMode] into a concrete dark-theme flag against the system setting. */
@Composable
fun resolveDarkTheme(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun CupnlogTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Brand colours by default; set true to follow wallpaper-based dynamic colour.
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = platformColorScheme(darkTheme, dynamicColor),
        content = content,
    )
}
