package de.hagi089.obelix.data.dashboard

import de.hagi089.obelix.data.calendar.CalendarEntry
import de.hagi089.obelix.data.planned.Priority
import de.hagi089.obelix.data.repairs.Repair
import de.hagi089.obelix.data.repairs.RepairLogic
import de.hagi089.obelix.data.repairs.RepairStatus
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A-76: Karten „Nächste Termine“ und „Aufgaben“ des Dashboards (Version 33, Mockup des Benutzers). */
class DashboardPreviewTest {

    private val today = LocalDate.of(2026, 12, 12)

    private fun entry(id: String, start: String, end: String) = CalendarEntry(id, start, end, "u1", "Konto 1", null, "", "u1")

    private fun repair(id: String, status: RepairStatus, priority: Priority? = null, date: String = "2026-11-01") =
        Repair(id, "T$id", "D", date, status, priority, "", "u1")

    @Test
    fun nextEntries_onlyFuture_sorted_andLimitedToThree() {
        val entries = listOf(
            entry("past", "2026-11-01", "2026-11-03"),
            entry("running", "2026-12-11", "2026-12-13"),
            entry("d", "2027-02-01", "2027-02-02"),
            entry("b", "2026-12-27", "2027-01-04"),
            entry("c", "2027-01-04", "2027-01-04"),
            entry("a", "2026-12-20", "2026-12-21"),
        )
        assertEquals(listOf("a", "b", "c"), DashboardLogic.nextEntries(entries, today).map { it.id })
    }

    @Test
    fun nextEntries_firstIsAlwaysNextEntry() {
        val entries = listOf(entry("x", "2026-12-20", "2026-12-22"), entry("y", "2026-12-20", "2026-12-21"))
        assertEquals(DashboardLogic.nextEntry(entries, today), DashboardLogic.nextEntries(entries, today).first())
    }

    @Test
    fun nextEntries_emptyWithoutFutureEntries() {
        assertTrue(DashboardLogic.nextEntries(listOf(entry("running", "2026-12-12", "2026-12-12")), today).isEmpty())
    }

    @Test
    fun openRepairsPreview_onlyOpen_inListOrder_maxFour() {
        val repairs = listOf(
            repair("done", RepairStatus.DONE, Priority.HIGH),
            repair("1", RepairStatus.OPEN, Priority.LOW),
            repair("2", RepairStatus.OPEN, Priority.HIGH),
            repair("3", RepairStatus.OPEN),
            repair("4", RepairStatus.OPEN, Priority.MEDIUM),
            repair("5", RepairStatus.OPEN, Priority.MEDIUM, date = "2026-12-01"),
        )
        val preview = DashboardLogic.openRepairsPreview(repairs)
        assertEquals(4, preview.size)
        assertTrue(preview.none { it.status == RepairStatus.DONE })
        // Gleiche Reihenfolge wie im Bereich „Aufgaben“ (Filter „Offen“).
        val expected = RepairLogic.sorted(repairs.filter { it.status == RepairStatus.OPEN }).take(4).map { it.id }
        assertEquals(expected, preview.map { it.id })
        assertEquals("2", preview.first().id)
    }
}
