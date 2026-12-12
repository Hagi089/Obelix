package de.hagi089.obelix.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Strichsymbole aus Entwurf A (Version 32, Wunsch des Benutzers): viewBox 24×24, Linienstärke 2, runde Enden und Ecken,
 * keine Füllung. Die Farbe kommt wie bei Material-Symbolen über `tint` von `Icon`.
 *
 * Quellen: `project/A-Technik.dc.html`, `Main.dc.html`, `A-Einstellungen.dc.html` des Entwurfs und `ICONS` in `app.js`
 * des Victron-Monitors (unbekanntes Gerät). [TASKS] und [CAMPSITES] gibt es im Entwurf nicht; sie sind im selben Stil
 * ergänzt (Annahme).
 */
object ObelixIcons {

    /** Pfade (SVG-Syntax). Getrennt von den Vektoren, damit sie ohne Android geprüft werden können. */
    object Paths {
        const val BATTERY = "M3 8h15v8H3zM21 11v2M6 11v2M9 11v2"
        const val SOLAR = "M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8M12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M5 19l2-2M17 7l2-2"
        const val CHARGER = "M9 3v5M15 3v5M6 8h12v3a6 6 0 0 1-12 0zM12 17v4"
        const val SOCKET = "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18M9 12h.01M15 12h.01"
        const val DEVICE = "M7 7l10 10-5 4V3l5 4L7 17"
        const val TECHNIK = "M13 2L4 14h7l-1 8 9-12h-7z"
        const val START = "M3 11l9-8 9 8v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"
        const val CALENDAR = "M4 6h16v15H4zM4 10h16M8 3v5M16 3v5"
        const val FINANCE = "M18 6a7 7 0 1 0 0 12M3 10h10M3 14h10"
        const val MORE = "M5 12h.01M12 12h.01M19 12h.01"
        const val SETTINGS = "M12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6M12 2v3M12 19v3M4 7l3 2M17 15l3 2M4 17l3-2M17 9l3-2"
        const val DOCUMENTS = "M6 3h9l4 4v14H6zM14 3v5h5"
        const val TASKS = "M9 6h11M9 12h11M9 18h11M4 6h.01M4 12h.01M4 18h.01"
        const val CAMPSITES = "M12 21s-7-6.2-7-11a7 7 0 0 1 14 0c0 4.8-7 11-7 11zM12 8a2 2 0 1 0 0 4 2 2 0 0 0 0-4"
        const val CHEVRON = "M9 5l7 7-7 7"

        /**
         * Version 33 (Mockup): Uhr für die Karte „Heute“, Wagen für geplante Ausgaben.
         * Version 34: Markenzeichen im Kopf = Umriss eines Alkoven-Wohnmobils (Wunsch des Benutzers, statt Zelt):
         * Aufbau mit Überhang über dem Fahrerhaus, Frontscheibe schräg, Fenster, Tür, zwei Räder.
         */
        const val CLOCK = "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18M12 7v5l3 2"
        const val MOTORHOME = "M4 17H3a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1h17a1 1 0 0 1 1 1v2a1 1 0 0 1-1 1h-3l3 4h1a1 1 0 0 1 1 1v2a1 1 0 0 1-1 1h-2M8 17h7M6 15a2 2 0 1 0 0 4 2 2 0 0 0 0-4M17 15a2 2 0 1 0 0 4 2 2 0 0 0 0-4M5 8h4v3H5zM12 9v5"
        const val CART = "M3 4h2l2.4 11h10.2L20 8H6.2M9 20h.01M17 20h.01"

        val ALL = listOf(
            BATTERY, SOLAR, CHARGER, SOCKET, DEVICE, TECHNIK, START, CALENDAR, FINANCE, MORE, SETTINGS, DOCUMENTS, TASKS,
            CAMPSITES, CHEVRON, CLOCK, MOTORHOME, CART,
        )
    }

    val Battery: ImageVector by lazy { stroke("Battery", Paths.BATTERY) }
    val Solar: ImageVector by lazy { stroke("Solar", Paths.SOLAR) }
    val Charger: ImageVector by lazy { stroke("Charger", Paths.CHARGER) }
    val Socket: ImageVector by lazy { stroke("Socket", Paths.SOCKET) }
    val Device: ImageVector by lazy { stroke("Device", Paths.DEVICE) }
    val Technik: ImageVector by lazy { stroke("Technik", Paths.TECHNIK) }
    val Start: ImageVector by lazy { stroke("Start", Paths.START) }
    val Calendar: ImageVector by lazy { stroke("Calendar", Paths.CALENDAR) }
    val Finance: ImageVector by lazy { stroke("Finance", Paths.FINANCE) }
    val More: ImageVector by lazy { stroke("More", Paths.MORE) }
    val Settings: ImageVector by lazy { stroke("Settings", Paths.SETTINGS) }
    val Documents: ImageVector by lazy { stroke("Documents", Paths.DOCUMENTS) }
    val Tasks: ImageVector by lazy { stroke("Tasks", Paths.TASKS) }
    val Campsites: ImageVector by lazy { stroke("Campsites", Paths.CAMPSITES) }
    val Chevron: ImageVector by lazy { stroke("Chevron", Paths.CHEVRON, autoMirror = true) }
    val Clock: ImageVector by lazy { stroke("Clock", Paths.CLOCK) }
    val Motorhome: ImageVector by lazy { stroke("Motorhome", Paths.MOTORHOME) }
    val Cart: ImageVector by lazy { stroke("Cart", Paths.CART) }

    /** Baut ein Strichsymbol 24×24 aus einem SVG-Pfad. */
    fun stroke(name: String, pathData: String, autoMirror: Boolean = false): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
            autoMirror = autoMirror,
        ).addPath(
            pathData = addPathNodes(pathData),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
}
