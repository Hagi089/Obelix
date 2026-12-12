package de.hagi089.obelix.data.technik

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Format wie `exportConfig` im Victron-Monitor (obelix-config.json), nur Testschlüssel. */
class MonitorImportTest {

    private val monitorFile = """
        {
          "keys": {
            "SmartShunt HQ1": "$TEST_KEY",
            "SmartSolar HQ2": "${TEST_KEY_2.uppercase()}"
          },
          "names": {
            "SmartShunt HQ1": "Obelix AGM 200ah",
            "SmartSolar HQ2": "Obelix Solar 100/20",
            "DP04S007L4S100A": "Obelix Lithium 200ah",
            "Voltcraft": "Obelix 230 Volt (außen)"
          }
        }
    """.trimIndent()

    private fun ok(result: MonitorImport.Result) = result as MonitorImport.Result.Ok

    @Test
    fun freshImport_createsAllDevicesWithKindsAndLabels() {
        val r = ok(MonitorImport.merge(monitorFile, emptyList(), idSequence()))
        assertEquals(4, r.added)
        assertEquals(0, r.updated)
        val byName = r.devices.associateBy { it.bleName }
        assertEquals(DeviceKind.VICTRON, byName.getValue("SmartShunt HQ1").kind)
        assertEquals(TEST_KEY, byName.getValue("SmartShunt HQ1").key)
        assertEquals("Obelix AGM 200ah", byName.getValue("SmartShunt HQ1").label)
        assertEquals(TEST_KEY_2, byName.getValue("SmartSolar HQ2").key) // gesäubert wie cleanKey: klein
        assertEquals(DeviceKind.BMS, byName.getValue("DP04S007L4S100A").kind)
        assertEquals(DeviceKind.SEM, byName.getValue("Voltcraft").kind)
        assertEquals(null, byName.getValue("Voltcraft").pin) // PIN steht nicht in der Monitor-Datei
        assertTrue(TechnikValidator.isValid(r.devices))
    }

    @Test
    fun existingDevices_areUpdated_keepIdPinAndAddress() {
        val existing = listOf(
            victron(id = "keep", name = "SmartShunt HQ1", label = "Alt", key = TEST_KEY_2).copy(address = "AA:BB:CC:DD:EE:01"),
            sem(id = "plug", pin = "0815", label = "Alt"),
        )
        val r = ok(MonitorImport.merge(monitorFile, existing, idSequence()))
        val shunt = r.devices.first { it.bleName == "SmartShunt HQ1" }
        assertEquals("keep", shunt.id)
        assertEquals(TEST_KEY, shunt.key)
        assertEquals("Obelix AGM 200ah", shunt.label)
        assertEquals("AA:BB:CC:DD:EE:01", shunt.address)
        val plug = r.devices.first { it.bleName == "Voltcraft" }
        assertEquals("plug", plug.id)
        assertEquals("0815", plug.pin)
        assertEquals("Obelix 230 Volt (außen)", plug.label)
        assertEquals(2, r.added)
        assertEquals(2, r.updated)
        assertEquals(4, r.devices.size) // nichts doppelt, nichts gelöscht
    }

    @Test
    fun invalidKeysAndUnknownNames_areReported_notImported() {
        val text = """{"keys":{"A":"zu kurz","B":"$TEST_KEY","":"$TEST_KEY","__proto__":"$TEST_KEY"},"names":{"Unbekannt":"Etwas","B":"Bee"}}"""
        val r = ok(MonitorImport.merge(text, emptyList(), idSequence()))
        assertEquals(listOf("A"), r.invalidKeys)
        assertEquals(listOf("Unbekannt"), r.skipped)
        assertEquals(listOf("B"), r.devices.map { it.bleName })
        assertEquals("Bee", r.devices.single().label)
    }

    @Test
    fun labelsAreShortened_namesWithoutLabelUseTheBleName() {
        val long = "x".repeat(50)
        val r = ok(MonitorImport.merge("""{"keys":{"SmartSolar":"$TEST_KEY"},"names":{"SmartSolar":"$long"}}""", emptyList(), idSequence()))
        assertEquals(TechnikLimits.MAX_LABEL, r.devices.single().label.length)
        val r2 = ok(MonitorImport.merge("""{"keys":{"SmartSolar":"$TEST_KEY"}}""", emptyList(), idSequence()))
        assertEquals("SmartSolar", r2.devices.single().label)
    }

    @Test
    fun brokenFiles() {
        assertEquals(MonitorImport.Result.NotJson, MonitorImport.merge("{kaputt", emptyList()))
        assertEquals(MonitorImport.Result.UnknownFormat, MonitorImport.merge("[1,2]", emptyList()))
        assertEquals(MonitorImport.Result.UnknownFormat, MonitorImport.merge("{}", emptyList()))
        assertEquals(MonitorImport.Result.UnknownFormat, MonitorImport.merge("""{"keys":[]}""", emptyList()))
    }

    @Test
    fun moreThanTwelveDevices_isRejectedAsAWhole() {
        val existing = (1..11).map { victron(id = "d$it", name = "Gerät $it") }
        assertEquals(MonitorImport.Result.TooManyDevices, MonitorImport.merge(monitorFile, existing, idSequence()))
    }
}
