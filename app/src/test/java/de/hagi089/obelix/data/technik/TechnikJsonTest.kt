package de.hagi089.obelix.data.technik

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class TechnikJsonTest {

    private val config = TechnikConfig(listOf(victron().copy(address = "AA:BB:CC:DD:EE:01"), bms(), sem()), updatedAtMillis = 1_765_000_000_000)

    @Test
    fun roundTrip_keepsEveryField() {
        assertEquals(config, TechnikJson.decode(TechnikJson.encode(config)))
        assertEquals(TechnikConfig(), TechnikJson.decode(TechnikJson.encode(TechnikConfig())))
    }

    @Test
    fun optionalFieldsAreOmitted_notWrittenAsNull() {
        val text = TechnikJson.encode(TechnikConfig(listOf(bms())))
        assertFalse(text.contains("\"key\""))
        assertFalse(text.contains("\"pin\""))
        assertFalse(text.contains("\"address\""))
    }

    @Test
    fun rejectsForeignOrBrokenContent() {
        assertNull(TechnikJson.decode("kein json"))
        assertNull(TechnikJson.decode("[]"))
        assertNull(TechnikJson.decode("""{"keys":{"SmartSolar":"$TEST_KEY"}}""")) // Monitor-Format ist kein Inhalt
        assertNull(TechnikJson.decode(TechnikJson.encode(config).replace("\"v\":1", "\"v\":2")))
        assertNull(TechnikJson.decode(TechnikJson.encode(config).replace("\"BMS\"", "\"SWITCH\"")))
    }

    @Test
    fun oneInvalidDeviceRejectsTheWholeConfig() {
        val text = TechnikJson.encode(config).replace(TEST_KEY, "falsch")
        assertNull(TechnikJson.decode(text))
        val duplicate = TechnikJson.encode(TechnikConfig(listOf(victron(id = "a"), bms(id = "b")))).replace("\"b\"", "\"a\"")
        assertNull(TechnikJson.decode(duplicate))
    }
}
