package de.hagi089.obelix.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Farbschema Design A „Klar“ (Version 32), Werte aus dem Victron-Monitor (`style.css`) bzw. Entwurf A.
 * Hell: Grund #eef0f4, Karten weiß, Akzent #1d4ed8 (Entwurf A, kräftiger als #2563eb im Monitor, besserer Kontrast).
 * Dunkel: Grund #0d0f13, Karten #171a20, Akzent #60a5fa (Monitor).
 *
 * Bis Version 31 kamen die Farben ab Android 12 aus dem System (Dynamic Color); das ist mit Design A entfallen,
 * damit die App auf allen Handys gleich aussieht. Karten (`Card`) nutzen `surfaceContainerHighest`, die Leiste
 * `surfaceContainer`, die Technik-Kacheln `surfaceContainerLowest` – alle drei sind deshalb die Kartenfarbe.
 */
internal val ObelixLightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF1D4ED8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDBE6FD),
    onPrimaryContainer = Color(0xFF1E3A8A),
    inversePrimary = Color(0xFF93C5FD),
    secondary = Color(0xFF475569),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDBE6FD),
    onSecondaryContainer = Color(0xFF1D4ED8),
    tertiary = Color(0xFF0E7490),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE6F6F9),
    onTertiaryContainer = Color(0xFF0E7490),
    background = Color(0xFFEEF0F4),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFEEF0F4),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFF3F4F7),
    onSurfaceVariant = Color(0xFF4B5563),
    surfaceTint = Color(0xFF1D4ED8),
    inverseSurface = Color(0xFF1F2937),
    inverseOnSurface = Color(0xFFF9FAFB),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    outline = Color(0xFF6B7280),
    outlineVariant = Color(0xFFE3E6EC),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE3E6EC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F8FA),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFFFFFFF),
)

internal val ObelixDarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF0B1220),
    primaryContainer = Color(0xFF1E3354),
    onPrimaryContainer = Color(0xFFDBEAFE),
    inversePrimary = Color(0xFF1D4ED8),
    secondary = Color(0xFF8B93A3),
    onSecondary = Color(0xFF0B1220),
    secondaryContainer = Color(0xFF1E3354),
    onSecondaryContainer = Color(0xFF93C5FD),
    tertiary = Color(0xFF22B8D6),
    onTertiary = Color(0xFF0B1220),
    tertiaryContainer = Color(0xFF0F252B),
    onTertiaryContainer = Color(0xFF22B8D6),
    background = Color(0xFF0D0F13),
    onBackground = Color(0xFFEEF1F5),
    surface = Color(0xFF0D0F13),
    onSurface = Color(0xFFEEF1F5),
    surfaceVariant = Color(0xFF1E2129),
    onSurfaceVariant = Color(0xFF8B93A3),
    surfaceTint = Color(0xFF60A5FA),
    inverseSurface = Color(0xFFEEF1F5),
    inverseOnSurface = Color(0xFF171A20),
    error = Color(0xFFF87171),
    onError = Color(0xFF0B1220),
    errorContainer = Color(0xFF3B1717),
    onErrorContainer = Color(0xFFFECACA),
    outline = Color(0xFF6B7280),
    outlineVariant = Color(0xFF262A33),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF1D2028),
    surfaceDim = Color(0xFF0D0F13),
    surfaceContainerLowest = Color(0xFF171A20),
    surfaceContainerLow = Color(0xFF13161B),
    surfaceContainer = Color(0xFF171A20),
    surfaceContainerHigh = Color(0xFF1D2028),
    surfaceContainerHighest = Color(0xFF171A20),
)

@Composable
fun ObelixTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(colorScheme = if (darkTheme) ObelixDarkColors else ObelixLightColors, content = content)
}
