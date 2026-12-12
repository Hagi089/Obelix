package de.hagi089.obelix.data.technik

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TechnikValidatorTest {

    @Test
    fun validDevicesOfEveryKind() {
        assertEquals(emptySet<DeviceProblem>(), TechnikValidator.problems(victron()))
        assertEquals(emptySet<DeviceProblem>(), TechnikValidator.problems(bms()))
        assertEquals(emptySet<DeviceProblem>(), TechnikValidator.problems(sem()))
        assertEquals(emptySet<DeviceProblem>(), TechnikValidator.problems(sem(pin = null)))
        assertEquals(emptySet<DeviceProblem>(), TechnikValidator.problems(victron().copy(address = "AA:BB:CC:DD:EE:FF")))
    }

    @Test
    fun keyAndPinMustMatchTheKind() {
        assertEquals(setOf(DeviceProblem.KEY_MISSING), TechnikValidator.problems(victron(key = null)))
        assertEquals(setOf(DeviceProblem.KEY_INVALID), TechnikValidator.problems(victron(key = TEST_KEY.uppercase())))
        assertEquals(setOf(DeviceProblem.KEY_INVALID), TechnikValidator.problems(victron(key = TEST_KEY.dropLast(1))))
        assertEquals(setOf(DeviceProblem.KEY_NOT_ALLOWED), TechnikValidator.problems(bms().copy(key = TEST_KEY)))
        assertEquals(setOf(DeviceProblem.PIN_NOT_ALLOWED), TechnikValidator.problems(victron().copy(pin = "1234")))
        assertEquals(setOf(DeviceProblem.PIN_INVALID), TechnikValidator.problems(sem(pin = "123")))
        assertEquals(setOf(DeviceProblem.PIN_INVALID), TechnikValidator.problems(sem(pin = "12a4")))
    }

    @Test
    fun formatsAndLengths() {
        assertEquals(setOf(DeviceProblem.ID), TechnikValidator.problems(victron(id = "Gross")))
        assertEquals(setOf(DeviceProblem.ID), TechnikValidator.problems(victron(id = "")))
        assertEquals(setOf(DeviceProblem.ID), TechnikValidator.problems(victron(id = "x".repeat(41))))
        assertEquals(setOf(DeviceProblem.BLE_NAME), TechnikValidator.problems(victron(name = " ")))
        assertEquals(setOf(DeviceProblem.BLE_NAME), TechnikValidator.problems(victron(name = "n".repeat(61))))
        assertEquals(setOf(DeviceProblem.LABEL), TechnikValidator.problems(victron(label = "")))
        assertEquals(setOf(DeviceProblem.LABEL), TechnikValidator.problems(victron(label = "l".repeat(41))))
        assertEquals(setOf(DeviceProblem.ADDRESS), TechnikValidator.problems(victron().copy(address = "aa:bb:cc:dd:ee:ff")))
        assertEquals(emptySet<DeviceProblem>(), TechnikValidator.problems(victron(id = "x".repeat(40), name = "n".repeat(60), label = "l".repeat(40))))
    }

    @Test
    fun listProblems_tooMany_duplicateIdOrName() {
        val twelve = (1..12).map { victron(id = "d$it", name = "Gerät $it") }
        assertTrue(TechnikValidator.isValid(twelve))
        assertEquals(setOf(ConfigProblem.TOO_MANY), TechnikValidator.problems(twelve + victron(id = "d13", name = "Gerät 13")))
        assertEquals(setOf(ConfigProblem.DUPLICATE_ID), TechnikValidator.problems(listOf(victron(id = "a", name = "x"), bms(id = "a"))))
        assertEquals(setOf(ConfigProblem.DUPLICATE_NAME), TechnikValidator.problems(listOf(victron(id = "a", name = "x"), victron(id = "b", name = "x"))))
        assertFalse(TechnikValidator.isValid(listOf(victron(key = null))))
        assertTrue(TechnikValidator.isValid(emptyList()))
    }

    @Test
    fun normalize_cleansInputLikeTheMonitor() {
        val input = TechnikDevice("v1", "  SmartSolar ", " Solar ", DeviceKind.VICTRON, key = "01 23 45 67 89 AB CD EF 01 23 45 67 89 ab cd ef", pin = " ", address = "aa:bb:cc:dd:ee:ff ")
        val out = TechnikValidator.normalize(input)
        assertEquals("SmartSolar", out.bleName)
        assertEquals("Solar", out.label)
        assertEquals(TEST_KEY, out.key)
        assertNull(out.pin)
        assertEquals("AA:BB:CC:DD:EE:FF", out.address)
        // ungültig bleibt stehen, damit der Validator es meldet
        assertEquals(setOf(DeviceProblem.KEY_INVALID), TechnikValidator.problems(TechnikValidator.normalize(victron(key = "abc"))))
        assertEquals("1234", TechnikValidator.normalize(sem(pin = " 12 34 ")).pin)
    }

    @Test
    fun deviceNames_likeTheMonitor() {
        assertEquals(DeviceKind.BMS, DeviceNames.kindOf("DP04S007L4S100A"))
        assertEquals(DeviceKind.BMS, DeviceNames.kindOf("jbd-sp04"))
        assertEquals(DeviceKind.BMS, DeviceNames.kindOf("xiaoxiang BMS"))
        assertEquals(DeviceKind.SEM, DeviceNames.kindOf("Voltcraft"))
        assertEquals(DeviceKind.SEM, DeviceNames.kindOf("SEM6000"))
        assertEquals(DeviceKind.SEM, DeviceNames.kindOf("Stecker 230 V"))
        assertNull(DeviceNames.kindOf("SmartSolar HQ2210"))
        assertNull(DeviceNames.kindOf("Mein DP04")) // BMS-Muster nur am Anfang
        assertNull(DeviceNames.kindOf(null))
    }

    @Test
    fun newDeviceId_isValid() {
        assertTrue(TechnikLimits.validId(newDeviceId()))
        assertTrue(TechnikLimits.validId(newDeviceId { "ABC-def" }))
    }

    /**
     * Die Regeln prüfen den Aufbau (erlaubte und Pflichtfelder, höchstens 12 Geräte); die Formate prüft nur die App
     * (Grenze von 1000 Ausdrücken je Anfrage). Felder und Höchstzahl müssen in beiden gleich bleiben.
     */
    @Test
    fun rulesUseTheSameFieldsAndLimit() {
        val file = listOf("../firebase/firestore.rules", "firebase/firestore.rules").map(::File).first { it.exists() }
        val rules = file.readText()
        val allFields = FirestoreTechnikRepository.toMap(victron().copy(pin = "0000", address = "AA:BB:CC:DD:EE:FF")).keys
        for (fragment in listOf(
            "hasOnly([${allFields.joinToString { "'$it'" }}])",
            "hasAll([${FirestoreTechnikRepository.toMap(bms()).keys.joinToString { "'$it'" }}])",
            "d.devices.size() <= ${TechnikLimits.MAX_DEVICES}",
            "technikDeviceAt(d.devices, ${TechnikLimits.MAX_DEVICES - 1})",
            "match /$TECHNIK_COLLECTION/$TECHNIK_CONFIG_DOC",
        )) {
            assertTrue("In den Regeln fehlt: $fragment", rules.contains(fragment))
        }
    }
}
