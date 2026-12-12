package de.hagi089.obelix.data.power

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Sem6000Test {

    /** Neuere Hardware: Längenbyte um 2 zu klein. */
    private val measureBody = intArrayOf(0x04, 0x00, 1, 0x06, 0x49, 0x60, 231, 0x07, 0x44, 50, 0, 0, 0x96, 0xD1)

    private fun measure(): Sem6000.Measure {
        val frame = Sem6000.Assembler().push(semRaw(measureBody, short = true)).single()
        assertTrue(frame.newHardware)
        return Sem6000.decodeMeasure(frame.data, frame.newHardware)!!
    }

    @Test
    fun loginFrame() {
        assertArrayEquals(
            bytes(15, 12, 23, 0, 0, 1, 2, 3, 4, 0, 0, 0, 0, 34, 255, 255),
            Sem6000.loginRequest("1234"),
        )
        assertNull(Sem6000.loginRequest("12a4"))
        assertNull(Sem6000.loginRequest(null))
    }

    @Test
    fun measurement() {
        val m = measure()
        assertTrue(m.on)
        assertEquals(412.0, m.watt, 0.0)
        assertEquals(231, m.volt)
        assertEquals(1.86, m.ampere, 0.0)
        assertEquals(50, m.hertz)
        assertEquals(38609L, m.totalWh)
    }

    @Test
    fun todayIsTheLastHourPlusOneValues() {
        val hours = IntArray(48) { if (it % 2 == 1 && it / 2 >= 20) 100 else 0 }
        assertEquals(400, Sem6000.decodeDay(bytes(*hours), 3)!!.todayWh)
    }

    @Test
    fun viewWithoutAndWithYear() {
        val day = Sem6000.Day(emptyList(), 400)
        val without = Sem6000.view(measure(), day, null)
        assertEquals(listOf("412 W", "231 V", "1,86 A", "400 Wh", "– "), without.metrics.map { "${it.value} ${it.unit}" })
        val year = Sem6000.Year(emptyList(), 286.0)
        assertEquals("0,286 kWh", Sem6000.view(measure(), Sem6000.Day(emptyList(), 281), year).text("Gesamt"))
        assertEquals("0,400 kWh", Sem6000.view(measure(), day, year).text("Gesamt"))
    }

    @Test
    fun yearValues() {
        // Echte Antwort vom Gerät (11.12.2026): nur der aktuelle Monat belegt, 00 02 92 00 = 658 Wh.
        assertEquals(658.0, Sem6000.decodeYear(ByteArray(44) + bytes(0x00, 0x02, 0x92, 0x00))!!.totalWh, 0.0)
        assertEquals(573.5, Sem6000.decodeYear(ByteArray(44) + bytes(0x00, 0x02, 0x3D, 0x80))!!.totalWh, 0.0)
        val values = IntArray(48)
        values[46] = 0x19
        values[45] = 0x01
        values[42] = 5
        val year = Sem6000.decodeYear(bytes(*values))!!
        assertEquals(281.0, year.monthsWh[11], 0.0)
        assertEquals(5.0, year.monthsWh[10], 0.0)
        assertEquals(286.0, year.totalWh, 0.0)
        assertEquals(16.0, Sem6000.decodeYear(ByteArray(35) + bytes(0x10))!!.totalWh, 0.0)
        assertNull(Sem6000.decodeYear(bytes(1, 2, 3)))
    }

    @Test
    fun yearInChunksWithCorrectAndShortLength() {
        val body = intArrayOf(0x0C, 0x00) + IntArray(40) + intArrayOf(0x00, 0x11, 0x2B, 0x00, 0x00, 0x12, 0x5D, 0x80)
        listOf(false, true).forEach { short ->
            val assembler = Sem6000.Assembler()
            val frames = semRaw(body, short).toList().chunked(20).flatMap { assembler.push(it.toByteArray()) }
            assertEquals(0x112B + 0x125D + 0.5, Sem6000.decodeYear(frames.single().data)!!.totalWh, 0.0)
        }
    }

    @Test
    fun realYearFrameWithWrongChecksumIsAccepted() {
        val raw = bytes(0x0F, 0x33, 0x0C, 0x00, *IntArray(45), 0x13, 0x1E, 0x00, 0x6F, 0xFF, 0xFF)
        val assembler = Sem6000.Assembler()
        val frames = raw.toList().chunked(20).flatMap { assembler.push(it.toByteArray()) }
        assertTrue(frames.single().loose)
        assertEquals(4894.0, Sem6000.decodeYear(frames.single().data)!!.totalWh, 0.0)
    }

    @Test
    fun realDayFrame() {
        val raw = bytes(
            0x0F, 0x33, 0x0A, 0x00, *IntArray(25), 0x01, 0x04, 0x5E, 0x04, 0x2C, 0x03, 0x6C, 0x00, 0xAF, 0x00,
            0xCC, 0x00, 0xB2, 0x00, 0xC1, 0x00, 0xCC, 0x00, 0x9F, 0x00, 0xCD, 0x02, 0x01, 0x36, 0xFF, 0xFF,
        )
        val frame = Sem6000.Assembler().push(raw).single()
        assertEquals(4894, Sem6000.decodeDay(frame.data, 23)!!.hoursWh.sum())
    }

    private fun pushInChunks(raw: ByteArray): List<Sem6000.Frame> {
        val assembler = Sem6000.Assembler()
        return raw.toList().chunked(20).flatMap { assembler.push(it.toByteArray()) }
    }

    /** Echter Tagesrahmen 12.12.2026 19:32: Prüfsumme 7B statt D6 (Ringpuffer), muss trotzdem angenommen werden. */
    private val realDay1932 = bytes(
        0x0F, 0x33, 0x0A, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x01, 0x04, 0x5E, 0x04, 0x2C, 0x03, 0x6C, 0x00, 0xAF,
        0x00, 0xCC, 0x00, 0xB2, 0x00, 0xC1, 0x00, 0xCC, 0x00, 0x9F, 0x00, 0xCD, 0x03, 0x34, 0x01, 0xFF, 0x00, 0xBB,
        0x00, 0x8E, 0x00, 0xBE, 0x00, 0x9B, 0x00, 0xBB, 0x00, 0xB9, 0x00, 0xA1, 0x00, 0xC6, 0x00, 0xEF, 0x7B, 0xFF, 0xFF,
    )

    /** Echter Jahresrahmen 12.12.2026 19:32: Prüfsumme BD statt E5. */
    private val realYear1932 = bytes(0x0F, 0x33, 0x0C, 0x00, *IntArray(45), 0x1C, 0xBC, 0x00, 0xBD, 0xFF, 0xFF)

    @Test
    fun realDayFrameWithWrongChecksumIsAcceptedInChunks() {
        val frame = pushInChunks(realDay1932).single()
        assertEquals(Sem6000.CMD_DAY, frame.cmd)
        assertTrue(frame.loose)
        assertFalse(frame.newHardware)
        assertEquals(6237, Sem6000.decodeDay(frame.data, 19)!!.todayWh)
    }

    @Test
    fun realYearFrame1932WithWrongChecksumIsAcceptedInChunks() {
        val frame = pushInChunks(realYear1932).single()
        assertTrue(frame.loose)
        assertEquals(7356.0, Sem6000.decodeYear(frame.data)!!.totalWh, 0.0)
    }

    @Test
    fun realDayFrameWithCorrectChecksumInChunksIsNotLoose() {
        val raw = bytes(
            0x0F, 0x33, 0x0A, 0x00, *IntArray(25), 0x01, 0x04, 0x5E, 0x04, 0x2C, 0x03, 0x6C, 0x00, 0xAF, 0x00,
            0xCC, 0x00, 0xB2, 0x00, 0xC1, 0x00, 0xCC, 0x00, 0x9F, 0x00, 0xCD, 0x02, 0x01, 0x36, 0xFF, 0xFF,
        )
        val frame = pushInChunks(raw).single()
        assertFalse(frame.loose)
        assertEquals(4894, Sem6000.decodeDay(frame.data, 23)!!.hoursWh.sum())
    }

    @Test
    fun realFramesOfOneMinuteShowTodayAndTotal() {
        val frames = pushInChunks(realDay1932 + realYear1932)
        assertEquals(listOf(Sem6000.CMD_DAY, Sem6000.CMD_YEAR), frames.map { it.cmd })
        val day = Sem6000.decodeDay(frames[0].data, 19)
        val year = Sem6000.decodeYear(frames[1].data)
        val view = Sem6000.view(measure(), day, year)
        assertEquals("6,24 kWh", view.text("Heute"))
        assertEquals("7,356 kWh", view.text("Gesamt"))
    }

    @Test
    fun wrongChecksumIsOnlyToleratedForDayAndYear() {
        // Gleicher Aufbau wie ein Verlauf (Länge 33, FF FF dahinter), aber Befehl 04 bzw. 17: verwerfen.
        listOf(Sem6000.CMD_MEASURE, Sem6000.CMD_LOGIN).forEach { cmd ->
            val raw = bytes(0x0F, 0x33, cmd, 0x00, *IntArray(48), 0x00, 0xFF, 0xFF)
            assertTrue(pushInChunks(raw).isEmpty())
        }
        // Verlauf mit falscher Prüfsumme ohne Endmarke FF FF direkt dahinter: verwerfen.
        val noEnd = bytes(*realDay1932.copyOfRange(0, 53).map { it.toInt() and 0xFF }.toIntArray(), 0x00, 0x00)
        assertTrue(pushInChunks(noEnd).none { it.cmd == Sem6000.CMD_DAY })
    }

    @Test
    fun dayWithImpossibleHourValueIsDiscarded() {
        val values = IntArray(48)
        values[0] = 0x10 // erster Stundenwert 0x1000 = 4096 Wh
        assertNull(Sem6000.decodeDay(bytes(*values), 23))
        values[0] = 0x0F
        values[1] = 0xA0 // 4000 Wh ist gerade noch möglich
        assertEquals(4000, Sem6000.decodeDay(bytes(*values), 23)!!.todayWh)
    }

    @Test
    fun measurementWithWrongChecksumIsDropped() {
        val raw = bytes(0x0F, 0x0F, 0x04, 0x00, 1, 0x10, 0xB0, 0x5B, 0xE5, 0x12, 0xDD, 0x32, 1, 0, 0, 0, 0x11, 0x1D, 0x57, 0xFF, 0xFF)
        assertTrue(Sem6000.Assembler().push(raw).isEmpty())
    }

    @Test
    fun onlyReadRequestsAndOwnLoginAreAllowed() {
        assertTrue(Sem6000.isAllowedRequest(Sem6000.measureRequest(), null))
        assertTrue(Sem6000.isAllowedRequest(Sem6000.dayRequest(), "1234"))
        assertTrue(Sem6000.isAllowedRequest(Sem6000.yearRequest(), "1234"))
        assertTrue(Sem6000.isAllowedRequest(Sem6000.loginRequest("1234")!!, "1234"))
        assertFalse(Sem6000.isAllowedRequest(Sem6000.loginRequest("1234")!!, "0000"))
        assertFalse(Sem6000.isAllowedRequest(Sem6000.loginRequest("1234")!!, null))
        // Schaltbefehl (03 00) muss blockiert sein.
        assertFalse(Sem6000.isAllowedRequest(semRaw(intArrayOf(0x03, 0x00, 0x01, 0x00, 0x00)), "1234"))
    }

    @Test
    fun cleansPin() {
        assertEquals("1234", Sem6000.cleanPin(" 12 34 "))
        assertNull(Sem6000.cleanPin("12345"))
    }
}
