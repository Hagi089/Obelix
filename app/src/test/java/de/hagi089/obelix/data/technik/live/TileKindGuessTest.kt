package de.hagi089.obelix.data.technik.live

import de.hagi089.obelix.data.technik.victron
import org.junit.Assert.assertEquals
import org.junit.Test

/** A-78 (Version 34): Symbol eines Victron-Geräts ohne Messdaten aus dem Namen; echte Daten haben Vorrang. */
class TileKindGuessTest {

    @Test
    fun artAusKachelnameOderBluetoothName() {
        assertEquals(TileKind.SOLAR, TileKindGuess.fromNames("Obelix Solar 100/20", "HQ2211ABCDE"))
        assertEquals(TileKind.SOLAR, TileKindGuess.fromNames("Dach", "SmartSolar HQ1"))
        assertEquals(TileKind.BATTERY, TileKindGuess.fromNames("Obelix AGM 200ah", "HQ2233"))
        assertEquals(TileKind.BATTERY, TileKindGuess.fromNames("Bordbatterie", "SmartShunt HQ9"))
        assertEquals(TileKind.CHARGER, TileKindGuess.fromNames("Batterieladegerät", "HQ1"))
        assertEquals(TileKind.CHARGER, TileKindGuess.fromNames("Landstrom", "IP22 Charger"))
        assertEquals(TileKind.DEVICE, TileKindGuess.fromNames("Unbekannt", "HQ1234"))
    }

    @Test
    fun engineNutztSchaetzungNurOhneDaten() {
        val engine = TechnikEngine(FakePort()) { 12 }
        engine.setDevices(listOf(victron(name = "HQ0000", label = "Obelix AGM 200ah")))
        engine.setActive(true, 0)
        // Noch keine Meldung: Symbol aus dem Namen (Akku), nicht das allgemeine Geräte-Symbol.
        assertEquals(TileKind.BATTERY, engine.snapshot(30_000).single().tileKind)
    }
}
