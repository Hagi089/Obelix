package de.hagi089.obelix.data.technik.live

import de.hagi089.obelix.data.technik.ConfigSource
import de.hagi089.obelix.data.technik.DeviceKind
import de.hagi089.obelix.data.technik.LocalTechnik
import de.hagi089.obelix.data.technik.TechnikConfig
import de.hagi089.obelix.data.technik.TechnikDevice
import de.hagi089.obelix.ui.dashboard.DashboardPowerViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A-74: Strom-Karte des Dashboards – Auswahl der Werte und Scan nur bei sichtbarem Dashboard mit Geräten (Version 32). */
class DashboardPowerTest {

    private fun live(id: String, tile: TileKind) =
        DeviceLive(id = id, label = id, kind = DeviceKind.VICTRON, status = LiveStatus.LIVE, tileKind = tile)

    @Test
    fun akkusZuerstDannSolarHoechstensDrei() {
        val devices = listOf(
            live("Solar 100/20", TileKind.SOLAR),
            live("230 V", TileKind.SOCKET),
            live("AGM", TileKind.BATTERY),
            live("Solar 75/15", TileKind.SOLAR),
            live("Lithium", TileKind.LITHIUM),
            live("Ladegerät", TileKind.CHARGER),
        )
        assertEquals(listOf("Lithium", "AGM", "Solar 100/20"), DashboardPower.pick(devices).map { it.id })
    }

    @Test
    fun wenigeGeraeteUndLeer() {
        assertEquals(listOf("Stecker"), DashboardPower.pick(listOf(live("Stecker", TileKind.SOCKET))).map { it.id })
        assertTrue(DashboardPower.pick(emptyList()).isEmpty())
    }

    @Test
    fun scanNurSichtbarUndMitGeraeten() {
        assertTrue(DashboardPower.shouldScan(visible = true, deviceCount = 1))
        assertFalse(DashboardPower.shouldScan(visible = true, deviceCount = 0))
        assertFalse(DashboardPower.shouldScan(visible = false, deviceCount = 6))
    }

    private class FakeSource : TechnikLiveSource {
        override val state: StateFlow<TechnikLiveState> = MutableStateFlow(TechnikLiveState())
        var holders = 0
        var acquires = 0
        var refreshes = 0
        override fun acquire() { holders++; acquires++ }
        override fun release() { holders-- }
        override fun refresh() { refreshes++ }
    }

    private fun config(count: Int): LocalTechnik = LocalTechnik(
        TechnikConfig(List(count) { TechnikDevice("d$it", "Name$it", "Gerät $it", DeviceKind.SEM) }),
        ConfigSource.SERVER,
        0L,
    )

    @Test
    fun viewModelHaeltGenauEinAcquire() {
        val source = FakeSource()
        val local = MutableStateFlow<LocalTechnik?>(config(2))
        val vm = DashboardPowerViewModel(source, local)
        vm.onVisible()
        vm.onVisible()
        assertEquals(1, source.holders)
        assertEquals("jede Rückkehr prüft neu", 2, source.refreshes)
        vm.onHidden()
        vm.onHidden()
        assertEquals(0, source.holders)
        vm.onVisible()
        vm.onCleared()
        assertEquals("Abräumen gibt frei", 0, source.holders)
    }

    @Test
    fun ohneGeraeteKeinScanBisGeraeteKommen() {
        val source = FakeSource()
        val local = MutableStateFlow<LocalTechnik?>(null)
        val vm = DashboardPowerViewModel(source, local)
        vm.onVisible()
        assertEquals("ohne Geräte kein Scan", 0, source.acquires)
        vm.onDeviceCount(3)
        assertEquals("nach dem Abgleich startet der Scan", 1, source.holders)
        vm.onDeviceCount(0)
        assertEquals("Konfiguration gelöscht → frei", 0, source.holders)
        vm.onHidden()
        vm.onDeviceCount(3)
        assertEquals("unsichtbar kein Scan", 0, source.holders)
        assertEquals(3, DashboardPowerViewModel.count(config(3)))
        assertEquals(0, DashboardPowerViewModel.count(null))
    }
}
