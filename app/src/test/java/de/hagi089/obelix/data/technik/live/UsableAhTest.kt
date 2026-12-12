package de.hagi089.obelix.data.technik.live

import de.hagi089.obelix.data.power.DeviceReadout
import de.hagi089.obelix.data.power.Level
import de.hagi089.obelix.data.power.Metric
import de.hagi089.obelix.data.power.VictronDecoder
import de.hagi089.obelix.data.power.metric
import de.hagi089.obelix.data.power.setBits
import de.hagi089.obelix.data.power.text
import de.hagi089.obelix.data.power.twos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** A-82: „Rest nutzbar“ beim AGM-Akku in Ah = „Rest von 200 Ah“ × 0,5 (Version 40). */
class UsableAhTest {

    private fun shunt(soc: Double, amps: Double): ByteArray {
        val x = ByteArray(15)
        setBits(x, 16, 16, 1271)
        setBits(x, 48, 16, 0xFFFF)
        setBits(x, 64, 2, 3)
        setBits(x, 66, 22, twos(Math.round(amps * 1000), 22))
        setBits(x, 88, 20, Math.round((100 - soc) * 20))
        setBits(x, 108, 10, Math.round(soc * 10))
        return x
    }

    private fun agm(soc: Double) = UsableAh.apply(VictronDecoder.battery(shunt(soc, -3.42), null, 0))

    @Test
    fun hälfteVonRestVon200Ah() {
        val r = agm(86.4)
        assertEquals("172,8 Ah", r.text("Rest von 200 Ah"))
        assertEquals("86,4 Ah", r.text(UsableAh.LABEL))
        // Reihenfolge und übrige Werte unverändert, Restlaufzeit wie bisher (Monitor).
        val raw = VictronDecoder.battery(shunt(86.4, -3.42), null, 0)
        assertEquals(raw.metrics.map { it.label }, r.metrics.map { it.label })
        assertEquals(raw.text("Restlaufzeit"), r.text("Restlaufzeit"))
        assertEquals(raw.metric("Ladezustand"), r.metric("Ladezustand"))
    }

    @Test
    fun farbstufeBleibtWieImDecoder() {
        assertEquals(Level.WARN, agm(75.0).metric(UsableAh.LABEL)?.level)
        assertEquals(Level.BAD, agm(62.0).metric(UsableAh.LABEL)?.level)
        assertEquals(Level.NONE, agm(95.0).metric(UsableAh.LABEL)?.level)
    }

    @Test
    fun ohneRestVonStrich() {
        val r = DeviceReadout("Ruhe", Level.NONE, "", listOf(Metric("Ladezustand", "80,0", "%"), Metric(UsableAh.LABEL, "30,0", "%", Level.WARN)))
        assertEquals(Metric(UsableAh.LABEL, "–", "", Level.WARN), UsableAh.apply(r).metric(UsableAh.LABEL))
    }

    @Test
    fun andereGeräteUnverändert() {
        val solar = DeviceReadout("Laden", Level.OK, "", listOf(Metric("PV-Leistung", "38", "W")))
        assertSame(solar, UsableAh.apply(solar))
    }

    @Test
    fun deutscheZahlLesen() {
        assertEquals(172.8, UsableAh.parseGerman("172,8")!!, 1e-9)
        assertEquals(1234.5, UsableAh.parseGerman("1.234,5")!!, 1e-9)
        assertEquals(null, UsableAh.parseGerman("–"))
    }

    @Test
    fun kachelZeigtAh() {
        assertEquals("Rest nutzbar 86,4 Ah", TileSummaries.of(agm(86.4), big = true).detail)
    }
}
