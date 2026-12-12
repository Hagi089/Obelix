package de.hagi089.obelix.data.power

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Vergleich mit dem Original: `power/golden.json` enthält Zufallseingaben samt den Ergebnissen des PURE-Blocks
 * aus `app.js` des Victron-Monitors (erzeugt mit `tools/power-golden.js`). Der Kotlin-Port muss dasselbe liefern.
 */
class PowerParityTest {

    private val golden: JsonObject by lazy {
        val text = javaClass.getResource("/power/golden.json")!!.readText()
        Json.parseToJsonElement(text).jsonObject
    }

    private fun JsonObject.str(key: String) = getValue(key).jsonPrimitive.content
    private fun JsonObject.num(key: String) = getValue(key).jsonPrimitive.int
    private fun JsonObject.time(key: String) = getValue(key).jsonPrimitive.long
    private fun JsonObject.list(key: String) = getValue(key).jsonArray.map { it.jsonObject }
    private fun JsonObject.chunks() = getValue("chunks").jsonArray.map { hexBytes(it.jsonPrimitive.content) }
    private fun cases(key: String) = golden.getValue(key).jsonArray
    private fun level(text: String) = if (text.isEmpty()) Level.NONE else Level.valueOf(text.uppercase())

    private fun expected(element: JsonElement): DeviceReadout? {
        if (element is JsonNull) return null
        val o = element.jsonObject
        return DeviceReadout(
            stateText = o.str("stateText"),
            stateLevel = level(o.str("stateLevel")),
            alarm = o.str("alarm"),
            metrics = o.getValue("metrics").jsonArray.map { m ->
                val f = m.jsonArray.map { it.jsonPrimitive.content }
                Metric(f[0], f[1], f[2], level(f[3]))
            },
            info = o.str("info"),
            plausible = o.getValue("plausible").jsonPrimitive.boolean,
            check = o.str("check"),
        )
    }

    @Test
    fun victronDatensaetze() {
        cases("victron").map { it.jsonObject }.forEach { case ->
            val actual = VictronDecoder.decode(case.num("type"), hexBytes(case.str("data")), null, 0)
            assertEquals("Typ ${case.num("type")} ${case.str("data")}", expected(case.getValue("expected")), actual)
        }
    }

    @Test
    fun restlaufzeitMitGlaettung() {
        cases("smoothing").forEach { sequence ->
            val smoothing = CurrentSmoothing()
            sequence.jsonArray.map { it.jsonObject }.forEach { step ->
                val actual = VictronDecoder.battery(hexBytes(step.str("data")), smoothing, step.time("now"))
                assertEquals(step.str("data"), expected(step.getValue("expected")), actual)
            }
        }
    }

    @Test
    fun lithiumBms() {
        cases("jbd").forEach { sequence ->
            val assembler = JbdBms.Assembler()
            val guard = CellGuard()
            sequence.jsonArray.map { it.jsonObject }.forEach { step ->
                val frames = step.chunks().flatMap { assembler.push(it) }
                assertEquals(
                    step.list("frames").map { it.num("cmd") to it.str("data") },
                    frames.map { it.cmd to it.data.toHex() },
                )
                val basic = frames.firstOrNull { it.cmd == JbdBms.CMD_BASIC }
                val cells = frames.firstOrNull { it.cmd == JbdBms.CMD_CELLS }
                val actual = if (basic == null || cells == null) {
                    null
                } else {
                    JbdBms.view(JbdBms.decodeBasic(basic.data)!!, JbdBms.decodeCells(cells.data), guard, step.time("now"))
                }
                assertEquals(expected(step.getValue("expected")), actual)
            }
        }
    }

    @Test
    fun zwischenstecker() {
        cases("sem").map { it.jsonObject }.forEach { case ->
            val assembler = Sem6000.Assembler()
            val frames = case.chunks().flatMap { assembler.push(it) }
            assertEquals(
                case.list("frames").map {
                    listOf(it.str("cmd"), it.str("data"), it.str("newHardware"), it.str("loose"))
                },
                frames.map { listOf(it.cmd.toString(), it.data.toHex(), it.newHardware.toString(), it.loose.toString()) },
            )
            val measure = frames.firstOrNull { it.cmd == Sem6000.CMD_MEASURE }
                ?.let { Sem6000.decodeMeasure(it.data, it.newHardware) }
            val day = frames.firstOrNull { it.cmd == Sem6000.CMD_DAY }
                ?.let { Sem6000.decodeDay(it.data, case.num("hour")) }
            val year = frames.firstOrNull { it.cmd == Sem6000.CMD_YEAR }?.let { Sem6000.decodeYear(it.data) }
            val total = case.getValue("totalWh")
            if (total is JsonNull) assertNull(measure?.totalWh) else assertEquals(total.jsonPrimitive.long, measure?.totalWh)
            assertEquals(expected(case.getValue("expected")), measure?.let { Sem6000.view(it, day, year) })
        }
    }

    @Test
    fun entschluesselung() {
        cases("crypto").map { it.jsonObject }.forEach { case ->
            val actual = VictronInstantReadout.decrypt(case.str("key"), case.num("iv"), hexBytes(case.str("input")))
            assertEquals(case.str("output"), actual.toHex())
        }
    }
}
