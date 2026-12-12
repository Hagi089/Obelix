package de.hagi089.obelix.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Farbschema nach dem Mockup des Benutzers (Version 33, „CamperHub“-Entwurf, Werte aus dessen `:root`):
 * Dunkelblau #09243b / #123d61, Blau #1766ad, Hellblau #eaf4fb, Text #142638, Linien #d7e4ee, Grün #21864a,
 * Gelb #ffd54b (aktiver Eintrag der Leiste, Profilrand).
 *
 * Abweichungen vom Mockup (Barrierefreiheit, Kontrast mindestens 4,5 : 1):
 * - Gedämpfter Text #56697d statt #607487: #607487 erreicht auf dem hellblauen Grund nur rund 4,3 : 1.
 * - Der Dunkelmodus ist im Mockup nicht gezeigt; Vorschlag des Entwicklers, vom Benutzer freigegeben:
 *   Grund #071d30, Karten #123d61, Akzent #7cc0f5 (das Mockup-Blau #2b86d1 hätte auf #123d61 nur rund 2,9 : 1).
 *
 * Bis Version 32 galt Design A (Victron-Monitor, Grund #eef0f4, Akzent #1d4ed8). Karten (`Card`) nutzen
 * `surfaceContainerHighest`, die Technik-Kacheln `surfaceContainerLowest` – beide sind die Kartenfarbe.
 */
internal val ObelixLightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF1766AD),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE4F1FC),
    onPrimaryContainer = Color(0xFF1766AD),
    inversePrimary = Color(0xFF7CC0F5),
    secondary = Color(0xFF123D61),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE2EEF8),
    onSecondaryContainer = Color(0xFF1766AD),
    tertiary = Color(0xFF21864A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE5F3E9),
    onTertiaryContainer = Color(0xFF237845),
    background = Color(0xFFEAF4FB),
    onBackground = Color(0xFF142638),
    surface = Color(0xFFEAF4FB),
    onSurface = Color(0xFF142638),
    surfaceVariant = Color(0xFFF2F7FB),
    onSurfaceVariant = Color(0xFF56697D),
    surfaceTint = Color(0xFF1766AD),
    inverseSurface = Color(0xFF142638),
    inverseOnSurface = Color(0xFFEAF4FB),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    outline = Color(0xFF8DA3B6),
    outlineVariant = Color(0xFFD7E4EE),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFDCEAF5),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F7FB),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFFFFFFF),
)

internal val ObelixDarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFF7CC0F5),
    onPrimary = Color(0xFF071D30),
    primaryContainer = Color(0xFF1B4C78),
    onPrimaryContainer = Color(0xFFCFE6FA),
    inversePrimary = Color(0xFF1766AD),
    secondary = Color(0xFFA9BCCD),
    onSecondary = Color(0xFF071D30),
    secondaryContainer = Color(0xFF1B4C78),
    onSecondaryContainer = Color(0xFFCFE6FA),
    tertiary = Color(0xFF6EE7A0),
    onTertiary = Color(0xFF071D30),
    tertiaryContainer = Color(0xFF14422A),
    onTertiaryContainer = Color(0xFFA7F3C5),
    background = Color(0xFF071D30),
    onBackground = Color(0xFFEEF4FA),
    surface = Color(0xFF071D30),
    onSurface = Color(0xFFEEF4FA),
    surfaceVariant = Color(0xFF0E2A44),
    onSurfaceVariant = Color(0xFFA9BCCD),
    surfaceTint = Color(0xFF7CC0F5),
    inverseSurface = Color(0xFFEEF4FA),
    inverseOnSurface = Color(0xFF123D61),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF071D30),
    errorContainer = Color(0xFF4A1D1D),
    onErrorContainer = Color(0xFFFECACA),
    outline = Color(0xFF6F8AA3),
    outlineVariant = Color(0xFF1E4A70),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF1B4C78),
    surfaceDim = Color(0xFF071D30),
    surfaceContainerLowest = Color(0xFF123D61),
    surfaceContainerLow = Color(0xFF0E2A44),
    surfaceContainer = Color(0xFF123D61),
    surfaceContainerHigh = Color(0xFF16466F),
    surfaceContainerHighest = Color(0xFF123D61),
)

/**
 * Farben des Mockups, die es im Material-Farbschema nicht gibt (Kopfbereich, Leiste, Etiketten, Datumskästchen).
 * Kopf und Leiste sind in hell und dunkel gleich dunkelblau, wie im Mockup.
 */
@Immutable
data class ObelixExtraColors(
    val headerStart: Color,
    val headerEnd: Color,
    val navStart: Color,
    val navEnd: Color,
    val navInactive: Color,
    val yellow: Color,
    val heroText: Color,
    val avatarBackground: Color,
    val avatarText: Color,
    val positive: Color,
    val pillBackground: Color,
    val pillText: Color,
    val neutralPillBackground: Color,
    val neutralPillText: Color,
    val pdf: Color,
    val dateBoxBackground: Color,
    val dateBoxBorder: Color,
    val secondaryButtonBorder: Color,
    val tableHeader: Color,
    val line: Color,
    val gradientTop: Color,
)

internal val ObelixLightExtras = ObelixExtraColors(
    headerStart = Color(0xFF09243B),
    headerEnd = Color(0xFF123D61),
    navStart = Color(0xFF071D30),
    navEnd = Color(0xFF123C5D),
    navInactive = Color(0xFFE5EFF8),
    yellow = Color(0xFFFFD54B),
    heroText = Color(0xFFE3EDF6),
    avatarBackground = Color(0xFFC9D9E6),
    avatarText = Color(0xFF15304A),
    positive = Color(0xFF21864A),
    pillBackground = Color(0xFFE5F3E9),
    pillText = Color(0xFF237845),
    neutralPillBackground = Color(0xFFE2EEF8),
    neutralPillText = Color(0xFF1766AD),
    pdf = Color(0xFFDF3828),
    dateBoxBackground = Color(0xFFEDF5FC),
    dateBoxBorder = Color(0xFFD4E4F2),
    secondaryButtonBorder = Color(0xFFC9DDEC),
    tableHeader = Color(0xFFF2F7FB),
    line = Color(0xFFD7E4EE),
    gradientTop = Color(0xFF09243B),
)

internal val ObelixDarkExtras = ObelixLightExtras.copy(
    positive = Color(0xFF6EE7A0),
    pillBackground = Color(0xFF14422A),
    pillText = Color(0xFFA7F3C5),
    neutralPillBackground = Color(0xFF1B4C78),
    neutralPillText = Color(0xFFCFE6FA),
    pdf = Color(0xFFC62F21),
    dateBoxBackground = Color(0xFF0E2A44),
    dateBoxBorder = Color(0xFF1E4A70),
    secondaryButtonBorder = Color(0xFF2B5F8C),
    tableHeader = Color(0xFF0E2A44),
    line = Color(0xFF1E4A70),
    gradientTop = Color(0xFF09243B),
)

val LocalObelixColors = staticCompositionLocalOf { ObelixLightExtras }

/** Zugriff auf die Zusatzfarben: `ObelixTheme.extra.yellow`. */
object ObelixTheme {
    val extra: ObelixExtraColors
        @Composable get() = LocalObelixColors.current
}

/** Ecken aus dem Mockup: Karten 18 dp am Handy (Mockup 18 px bis 850 px Breite, darüber 22 px). */
internal val ObelixShapes = Shapes(
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
)

@Composable
fun ObelixTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalObelixColors provides if (darkTheme) ObelixDarkExtras else ObelixLightExtras) {
        MaterialTheme(
            colorScheme = if (darkTheme) ObelixDarkColors else ObelixLightColors,
            shapes = ObelixShapes,
            content = content,
        )
    }
}
