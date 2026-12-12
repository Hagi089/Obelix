package de.hagi089.obelix.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A-75: Geräte- und Navigationssymbole aus Entwurf A (Version 32). Ein Tippfehler im Pfad bräche sonst erst auf dem Handy. */
class ObelixIconsTest {

    /** Nur SVG-Befehle, die `addPathNodes` versteht, Zahlen und Trennzeichen. */
    private val allowed = Regex("^[MmLlHhVvCcSsQqTtAaZz0-9.,\\- ]+$")

    @Test
    fun pfadeSindGueltigesSvg() {
        ObelixIcons.Paths.ALL.forEach { path ->
            assertTrue(path, allowed.matches(path))
            assertTrue("beginnt mit M: $path", path.startsWith("M"))
        }
        assertEquals("keine doppelten Symbole", ObelixIcons.Paths.ALL.size, ObelixIcons.Paths.ALL.toSet().size)
    }

    @Test
    fun pfadeWieImEntwurf() {
        // Wortgleich aus dem Technik-Plan („Wunsch des Benutzers für Thread 4“).
        assertEquals("M3 8h15v8H3zM21 11v2M6 11v2M9 11v2", ObelixIcons.Paths.BATTERY)
        assertEquals("M9 3v5M15 3v5M6 8h12v3a6 6 0 0 1-12 0zM12 17v4", ObelixIcons.Paths.CHARGER)
        assertEquals("M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18M9 12h.01M15 12h.01", ObelixIcons.Paths.SOCKET)
        assertEquals("M13 2L4 14h7l-1 8 9-12h-7z", ObelixIcons.Paths.TECHNIK)
        assertEquals("M7 7l10 10-5 4V3l5 4L7 17", ObelixIcons.Paths.DEVICE)
        assertTrue(ObelixIcons.Paths.SOLAR.startsWith("M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8M12 2v3"))
    }

    @Test
    fun alleSymboleLassenSichBauen() {
        // addPathNodes und ImageVector.Builder sind reines Kotlin; ein ungültiger Pfad würfe hier.
        ObelixIcons.Paths.ALL.forEachIndexed { i, path ->
            val vector = ObelixIcons.stroke("t$i", path)
            assertEquals(24f, vector.viewportWidth)
        }
    }
}
