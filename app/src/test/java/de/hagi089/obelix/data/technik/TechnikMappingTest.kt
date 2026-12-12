package de.hagi089.obelix.data.technik

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Schreib- und Leseform in Firestore (muss zu validTechnikDevice in den Regeln passen, siehe R-14). */
class TechnikMappingTest {

    @Test
    fun writeForm_onlySetFields() {
        assertEquals(
            mapOf("id" to "v1", "bleName" to "SmartSolar HQ1", "label" to "Solar", "kind" to "VICTRON", "key" to TEST_KEY),
            FirestoreTechnikRepository.toMap(victron()),
        )
        assertEquals(setOf("id", "bleName", "label", "kind"), FirestoreTechnikRepository.toMap(bms()).keys)
        assertEquals("0000", FirestoreTechnikRepository.toMap(sem())["pin"])
    }

    @Test
    fun roundTrip_andUnreadableEntries() {
        val all = listOf(victron().copy(address = "AA:BB:CC:DD:EE:01"), bms(), sem())
        assertEquals(all, all.map { FirestoreTechnikRepository.fromMap(FirestoreTechnikRepository.toMap(it)) })
        assertNull(FirestoreTechnikRepository.fromMap("kein Objekt"))
        assertNull(FirestoreTechnikRepository.fromMap(mapOf("id" to "x")))
        assertNull(FirestoreTechnikRepository.fromMap(FirestoreTechnikRepository.toMap(victron()) + ("kind" to "SWITCH")))
        assertNull(FirestoreTechnikRepository.fromMap(FirestoreTechnikRepository.toMap(victron()) - "key"))
    }
}
