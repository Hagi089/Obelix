package de.hagi089.obelix.data.technik.live

import de.hagi089.obelix.data.power.DeviceReadout
import de.hagi089.obelix.data.power.Level
import de.hagi089.obelix.data.power.Metric
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A-72: Bluetooth-Bereitschaft, Zuordnung und Kurzfassung der Kacheln (Entscheidung 56). */
class LiveRulesTest {

    @Test
    fun bereitschaftInDerRichtigenReihenfolge() {
        assertEquals(BluetoothAvailability.NO_ADAPTER, bluetoothAvailability(false, false, false, 34, false))
        assertEquals(BluetoothAvailability.NO_PERMISSION, bluetoothAvailability(true, false, true, 34, true))
        assertEquals(BluetoothAvailability.OFF, bluetoothAvailability(true, true, false, 34, true))
        assertEquals("Android 12+: Standort egal", BluetoothAvailability.READY, bluetoothAvailability(true, true, true, 31, false))
        assertEquals("Android 11: Standort nötig", BluetoothAvailability.LOCATION_OFF, bluetoothAvailability(true, true, true, 30, false))
        assertEquals(BluetoothAvailability.READY, bluetoothAvailability(true, true, true, 26, true))
    }

    private data class Item(val address: String?, val name: String)

    @Test
    fun zuordnungErstMacDannGenauerName() {
        val items = listOf(Item(null, "Voltcraft"), Item("AA:BB:CC:DD:EE:FF", "anders"))
        fun match(address: String?, name: String?) = DeviceMatcher.match(items, address, name, { it.address }, { it.name })
        assertEquals("anders", match("aa:bb:cc:dd:ee:ff", "Voltcraft")?.name)
        assertEquals("Voltcraft", match("11:11:11:11:11:11", " Voltcraft ")?.name)
        assertNull("Teilname zählt nicht", match(null, "Volt"))
        assertNull(match(null, ""))
        assertNull(match(null, null))
    }

    private fun readout(vararg metrics: Metric, state: String = "Lädt") = DeviceReadout(state, Level.OK, "", metrics.toList())

    @Test
    fun grosseKachelZeigtZustandMitLeistungUndRest() {
        val lithium = readout(
            Metric("Ladezustand", "78", "%"),
            Metric("Batterie", "13,28", "V"),
            Metric("Leistung", "+25", "W"),
            Metric("Rest von 200 Ah", "156,0", "Ah"),
        )
        val s = TileSummaries.of(lithium, big = true)
        assertEquals("78", s.hero?.value)
        assertEquals("Lädt · +25 W", s.stateLine)
        assertEquals("156,0 Ah von 200 Ah", s.detail)

        val agm = readout(Metric("Ladezustand", "86,0", "%"), Metric("Rest von 200 Ah", "172,0", "Ah"), Metric("Rest nutzbar", "36,0", "%"), state = "Ruhe")
        val a = TileSummaries.of(agm, big = true)
        assertEquals("Ruhe", a.stateLine)
        assertEquals("„Rest nutzbar“ hat Vorrang", "Rest nutzbar 36,0 %", a.detail)
    }

    @Test
    fun zeileZeigtErtragHeuteSonstDenZweitenWert() {
        val solar = readout(Metric("PV-Leistung", "38", "W"), Metric("Batterie", "13,4", "V"), Metric("Ertrag heute", "0,84", "kWh"), state = "Laden")
        assertEquals("Ertrag heute 0,84 kWh", TileSummaries.of(solar, big = false).detail)
        assertEquals("Laden", TileSummaries.of(solar, big = false).stateLine)
        val charger = readout(Metric("Batterie", "12,71", "V"), Metric("Temperatur", "16", "°C"), state = "Aus")
        assertEquals("Temperatur 16 °C", TileSummaries.of(charger, big = false).detail)
        val single = readout(Metric("Leistung", "5", "W"), state = "")
        val s = TileSummaries.of(single, big = true)
        assertEquals("", s.stateLine)
        assertNull("Hauptwert nicht doppelt", s.detail)
    }
}
