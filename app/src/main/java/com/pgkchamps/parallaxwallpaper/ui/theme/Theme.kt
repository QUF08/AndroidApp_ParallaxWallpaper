package com.pgkchamps.parallaxwallpaper.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Палитра в тон иконке: глубокий графит + приглушённый бирюзовый
private val TealDarkColorScheme = darkColorScheme(
    primary = Color(0xFF2A9D8F),           // Основной бирюзовый с иконки
    onPrimary = Color(0xFF06201D),
    primaryContainer = Color(0xFF1D4D4F),
    onPrimaryContainer = Color(0xFFA8F0E8),
    secondary = Color(0xFF56CFE1),         // Светло-бирюзовый акцент орбит
    onSecondary = Color(0xFF00363D),
    background = Color(0xFF11181C),        // Фон иконки (#11181C)
    onBackground = Color(0xFFE2ECEF),
    surface = Color(0xFF11181C),
    onSurface = Color(0xFFE2ECEF),
    surfaceVariant = Color(0xFF1A252B),    // Карточки чуть светлее фона
    onSurfaceVariant = Color(0xFF9FB3BA),
    outline = Color(0xFF385058)
)

private val TealLightColorScheme = lightColorScheme(
    primary = Color(0xFF1F7A6F),           // Насыщенный приглушённый бирюзовый для светлого фона
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCBECE8),
    onPrimaryContainer = Color(0xFF06201D),
    secondary = Color(0xFF2A9D8F),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF2F7F8),        // Светлый холодный графит
    onBackground = Color(0xFF11181C),
    surface = Color(0xFFF2F7F8),
    onSurface = Color(0xFF11181C),
    surfaceVariant = Color(0xFFE2ECEE),    // Карточки в светлой теме
    onSurfaceVariant = Color(0xFF435860),
    outline = Color(0xFF8CA3AB)
)

@Composable
fun ParallaxWallpaperTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) TealDarkColorScheme else TealLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
