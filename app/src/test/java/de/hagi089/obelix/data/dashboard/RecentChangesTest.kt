package de.hagi089.obelix.data.dashboard

import de.hagi089.obelix.data.notifications.Stamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A-79: Karte „Letzte Änderungen“ (Version 35) – jüngste Aktion je Eintrag, neueste zuerst, höchstens 5. */
class RecentChangesTest {

    private fun rec(
        collection: String,
        id: String,
        created: Long?,
        updated: Long? = null,
        by: String = "u1",
        updBy: String = "u2",
        title: String? = "T$id",
    ) = RecentRecord(collection, id, title, created?.let { Stamp(it, 0) }, by, updated?.let { Stamp(it, 0) }, updBy)

    @Test
    fun geaendertVorAngelegt_undNeuesteZuerst() {
        val list = RecentChanges.latest(
            listOf(
                rec("transactions", "a", created = 100),
                rec("repairs", "b", created = 50, updated = 300),
                rec("calendarEntries", "c", created = 200),
            ),
        )
        assertEquals(listOf("b", "c", "a"), list.map { it.id })
        assertEquals(RecentAction.UPDATED, list[0].action)
        assertEquals("u2", list[0].uid)
        assertEquals(RecentAction.CREATED, list[1].action)
        assertEquals("u1", list[1].uid)
    }

    @Test
    fun hoechstensFuenf_jeEintragNurEineZeile() {
        val records = (1..8).map { rec("documents", "d$it", created = it.toLong()) } +
            rec("documents", "d8", created = 8) // doppelt aus zwei Abfragen
        val list = RecentChanges.latest(records)
        assertEquals(5, list.size)
        assertEquals(listOf("d8", "d7", "d6", "d5", "d4"), list.map { it.id })
    }

    @Test
    fun ohneZeitstempelUndFremdeSammlungenEntfallen() {
        val list = RecentChanges.latest(
            listOf(
                rec("transactions", "x", created = null),
                rec("categories", "k", created = 999),
                rec("users", "u", created = 999),
                rec("plannedExpenses", "p", created = 1, title = null),
            ),
        )
        assertEquals(listOf("p"), list.map { it.id })
        assertEquals(null, list[0].title)
    }

    @Test
    fun leereListe() {
        assertTrue(RecentChanges.latest(emptyList()).isEmpty())
    }

    @Test
    fun nanosekundenEntscheiden() {
        val a = RecentRecord("repairs", "a", null, Stamp(10, 1), "u1", null, null)
        val b = RecentRecord("repairs", "b", null, Stamp(10, 2), "u1", null, null)
        assertEquals(listOf("b", "a"), RecentChanges.latest(listOf(a, b)).map { it.id })
    }
}
