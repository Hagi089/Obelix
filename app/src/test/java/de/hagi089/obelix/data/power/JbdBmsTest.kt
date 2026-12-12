package de.hagi089.obelix.data.power

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JbdBmsTest {

    private fun basicFrame(soc: Int, centiAmps: Int) = jbdFrame(
        3,
        u16(1328) + u16(centiAmps and 0xFFFF) + u16(soc * 200) + u16(20000) + u16(23) +
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, soc, 3, 4, 1) + u16(2731 + 145),
    )

    private fun basic(soc: Int, centiAmps: Int) =
        JbdBms.decodeBasic(JbdBms.Assembler().push(basicFrame(soc, centiAmps))[0].data)!!

    private val cells = listOf(3.318, 3.324, 3.321, 3.320)

    private fun view(soc: Int, centiAmps: Int, cellValues: List<Double> = cells) =
        JbdBms.view(basic(soc, centiAmps), cellValues, CellGuard(), 0)

    @Test
    fun assemblesTwoFramesFromOneStream() {
        val data = u16(3318) + u16(3324) + u16(3321) + u16(3320)
        val frames = JbdBms.Assembler().push(basicFrame(78, 185) + jbdFrame(4, data))
        assertEquals(2, frames.size)
        assertEquals(cells, JbdBms.decodeCells(frames[1].data))
    }

    @Test
    fun skipsBrokenFrame() {
        val broken = basicFrame(78, 0).also { it[it.size - 2] = (it[it.size - 2] + 1).toByte() }
        val assembler = JbdBms.Assembler()
        val frames = assembler.push(broken + basicFrame(30, 0))
        assertEquals(1, frames.size)
        assertEquals(30, JbdBms.decodeBasic(frames[0].data)!!.soc)
        assertTrue(assembler.badCount > 0)
    }

    @Test
    fun lithiumValues() {
        val r = view(78, 185)
        assertEquals(Metric("Ladezustand", "78", "%"), r.metric("Ladezustand"))
        assertEquals("6 mV", r.text("Zell-Delta"))
        assertEquals("23 Ladezyklen", r.info)
    }

    @Test
    fun lithiumColours() {
        assertEquals(Level.WARN, view(30, 0).metric("Ladezustand")?.level)
        assertEquals(Level.BAD, view(15, 0).metric("Ladezustand")?.level)
    }

    @Test
    fun cellGuardUnderLoad() {
        val load = basic(50, -1000)
        assertTrue(CellGuard().check(load, listOf(2.99, 3.1, 3.1, 3.1), 0).low)
        assertFalse(CellGuard().check(load, listOf(3.05, 3.1, 3.1, 3.1), 0).low)
    }

    @Test
    fun cellGuardAtRestWithHysteresis() {
        val rest = basic(50, 0)
        val guard = CellGuard()
        val weak = listOf(3.15, 3.3, 3.3, 3.3)
        guard.check(rest, weak, 0)
        assertFalse(guard.check(rest, weak, 60_000).low)
        listOf(120_000L, 180_000L, 240_000L).forEach { guard.check(rest, weak, it) }
        assertTrue(guard.check(rest, weak, 300_000).low)
        assertTrue(guard.check(rest, listOf(3.22, 3.3, 3.3, 3.3), 301_000).low)
        assertFalse(guard.check(rest, listOf(3.26, 3.3, 3.3, 3.3), 302_000).low)
    }

    @Test
    fun readErrorZeroVoltRaisesNoAlarm() {
        assertFalse(CellGuard().check(basic(50, -1000), listOf(0.0, 3.3, 3.3, 3.3), 0).low)
    }

    @Test
    fun cellAlarmTurnsEverythingRed() {
        val r = view(78, 185, listOf(2.95, 3.3, 3.3, 3.3))
        assertTrue(r.metrics.all { it.level == Level.BAD })
        assertTrue(r.alarm.startsWith("Zellspannung zu niedrig: 2,950 V"))
    }

    @Test
    fun onlyTheTwoReadRequestsAreAllowed() {
        assertArrayEquals(bytes(0xDD, 0xA5, 0x03, 0x00, 0xFF, 0xFD, 0x77), JbdBms.basicRequest())
        assertTrue(JbdBms.isAllowedRequest(JbdBms.basicRequest()))
        assertTrue(JbdBms.isAllowedRequest(JbdBms.cellsRequest()))
        assertFalse(JbdBms.isAllowedRequest(bytes(0xDD, 0x5A, 0xE1, 0x02, 0x00, 0x02, 0xFF, 0x1B, 0x77)))
        assertFalse(JbdBms.isAllowedRequest(JbdBms.basicRequest() + bytes(0)))
    }
}
