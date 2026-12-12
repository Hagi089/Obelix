package de.hagi089.obelix.ui.technik

import de.hagi089.obelix.data.technik.DeviceKind
import de.hagi089.obelix.data.technik.TechnikLimits
import de.hagi089.obelix.data.technik.TechnikValidator
import de.hagi089.obelix.data.technik.live.NearbyDevice
import de.hagi089.obelix.data.technik.live.TechnikLiveSource
import de.hagi089.obelix.data.technik.live.TechnikLiveState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A-73: Sichtbarkeit → genau ein acquire/release; Vorbelegung „Gerät hinzufügen“ (Entscheidung 56). */
class TechnikLiveViewModelTest {

    private class FakeSource : TechnikLiveSource {
        override val state: StateFlow<TechnikLiveState> = MutableStateFlow(TechnikLiveState())
        var holders = 0
        var refreshes = 0
        override fun acquire() { holders++ }
        override fun release() { holders-- }
        override fun refresh() { refreshes++ }
    }

    @Test
    fun sichtbarUndVerstecktSindAusgeglichen() {
        val source = FakeSource()
        val vm = TechnikLiveViewModel(source)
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
        vm.onCleared()
        assertEquals(0, source.holders)
    }

    private fun found(name: String?, kind: DeviceKind?) =
        NearbyDevice("AA:BB:CC:DD:EE:01", name, -60, 0, victron = kind == DeviceKind.VICTRON, guessedKind = kind, configuredId = null, addressDiffers = false)

    @Test
    fun vorbelegungAusDerSucheInDerNaehe() {
        val akku = draftFor(found("DP04S007L4S100A", DeviceKind.BMS))
        assertEquals("DP04S007L4S100A", akku.bleName)
        assertEquals("DP04S007L4S100A", akku.label)
        assertEquals(DeviceKind.BMS, akku.kind)
        assertEquals("AA:BB:CC:DD:EE:01", akku.address)
        assertTrue("gültig ohne weitere Angaben", TechnikValidator.problems(akku).isEmpty())

        val ohneName = draftFor(found(null, null))
        assertEquals("ohne Namen die MAC als Bluetooth-Name", "AA:BB:CC:DD:EE:01", ohneName.bleName)
        assertEquals("unbekannt → Victron (Schlüssel nötig)", DeviceKind.VICTRON, ohneName.kind)

        val lang = draftFor(found("x".repeat(80), DeviceKind.SEM))
        assertEquals(TechnikLimits.MAX_BLE_NAME, lang.bleName.length)
        assertEquals(TechnikLimits.MAX_LABEL, lang.label.length)
    }
}
