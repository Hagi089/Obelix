package de.hagi089.obelix.data.power

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VictronDecoderTest {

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

    private fun battery(soc: Double, amps: Double) = VictronDecoder.battery(shunt(soc, amps), null, 0)

    @Test
    fun solar() {
        val b = ByteArray(12)
        setBits(b, 0, 8, 3)
        setBits(b, 16, 16, 1329)
        setBits(b, 32, 16, 27)
        setBits(b, 48, 16, 84)
        setBits(b, 64, 16, 38)
        setBits(b, 80, 9, 0x1FF)
        val r = VictronDecoder.solar(b)
        assertEquals("Laden", r.stateText)
        assertEquals("38 W", r.text("PV-Leistung"))
        assertEquals("0,84 kWh", r.text("Ertrag heute"))
        assertNull(r.metric("Lastausgang"))
        assertEquals("PV-Leistung", r.metrics.first().label)
    }

    @Test
    fun germanChargeStates() {
        assertEquals("Konstantspannung", ChargeState.of(4).first)
        assertEquals("Erhaltungsladung", ChargeState.of(5).first)
        assertEquals("Batterieschutz", ChargeState.of(248).first)
        assertEquals("Zustand 99" to Level.WARN, ChargeState.of(99))
    }

    @Test
    fun agmUsableRestAndRemainingTime() {
        val r = battery(86.4, -3.42)
        assertEquals(Metric("Rest nutzbar", "36,4", "%"), r.metric("Rest nutzbar"))
        assertEquals("21:17 h", r.text("Restlaufzeit"))
        assertEquals("Entlädt", r.stateText)
        assertEquals(Level.WARN, r.stateLevel)
    }

    @Test
    fun agmColours() {
        assertEquals(Level.WARN, battery(75.0, -1.0).metric("Rest nutzbar")?.level)
        assertEquals(Level.BAD, battery(62.0, -1.0).metric("Rest nutzbar")?.level)
        assertEquals("0,0 %", battery(40.0, -1.0).text("Rest nutzbar"))
    }

    @Test
    fun charger() {
        val b = ByteArray(13)
        setBits(b, 0, 8, 5)
        setBits(b, 16, 13, 1360)
        setBits(b, 29, 11, 25)
        setBits(b, 40, 13, 0x1FFF)
        setBits(b, 53, 11, 0x7FF)
        setBits(b, 64, 13, 0x1FFF)
        setBits(b, 77, 11, 0x7FF)
        setBits(b, 88, 7, 65)
        setBits(b, 95, 9, 4)
        val r = VictronDecoder.charger(b)
        assertEquals("Erhaltungsladung", r.stateText)
        assertEquals("13,60 V", r.text("Batterie"))
        assertEquals("2,5 A", r.text("Ladestrom"))
        assertEquals("25 °C", r.text("Temperatur"))
        assertNull(r.metric("Batterie 2"))
    }

    @Test
    fun unknownTypeOrShortDataGivesNothing() {
        assertNull(VictronDecoder.decode(0x04, ByteArray(16), null, 0))
        assertNull(VictronDecoder.decode(0x01, ByteArray(11), null, 0))
        assertNull(VictronDecoder.decode(0x02, ByteArray(14), null, 0))
        assertNull(VictronDecoder.decode(0x08, ByteArray(12), null, 0))
    }

    @Test
    fun noNegativeZero() {
        assertEquals("0,0 Ah", battery(100.0, 0.0).text("Verbraucht"))
    }

    @Test
    fun germanNumbers() {
        assertEquals("1.234,50", formatGerman(1234.5, 2))
        assertEquals("-3,4", formatGerman(-3.42, 1))
        assertEquals("0,0", formatGerman(-0.001, 1))
        // wie der Browser: Rundung auf der kürzesten Dezimaldarstellung
        assertEquals("1,01", formatGerman(1.005, 2))
        assertEquals("12,35", formatGerman(12.345, 2))
        assertEquals("-3", formatGerman(-2.5, 0))
    }
}
