package de.hagi089.obelix.data.technik.live

import de.hagi089.obelix.data.technik.DeviceKind
import de.hagi089.obelix.data.technik.TEST_KEY
import de.hagi089.obelix.data.technik.TEST_KEY_2
import de.hagi089.obelix.data.technik.bms
import de.hagi089.obelix.data.technik.sem
import de.hagi089.obelix.data.technik.victron
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A-71: Zuordnung, Victron-Entschlüsselung, Zustände, Verbindungen und Suche in der Nähe (Entscheidung 56). */
class TechnikEngineTest {

    private val port = FakePort()
    private val engine = TechnikEngine(port) { 12 }

    private fun TechnikEngine.live(id: String, now: Long) = snapshot(now).single { it.id == id }

    @Test
    fun victronMeldungMitPassendemNamenErgibtLiveWerte() {
        engine.setDevices(listOf(victron()))
        engine.setActive(true, 0)
        assertTrue(engine.onAdvertisement(VICTRON_ADDRESS, "SmartSolar HQ1", -62, victronData(), 1000))
        val live = engine.live("v1", 1000)
        assertEquals(LiveStatus.LIVE, live.status)
        assertEquals(TileKind.SOLAR, live.tileKind)
        assertEquals("Laden", live.readout!!.stateText)
        assertEquals(-62, live.rssi)
        assertEquals(VICTRON_ADDRESS, live.address)
        assertEquals(LiveStatus.STALE, engine.live("v1", 1001 + LiveTiming.STALE_MS).status)
    }

    @Test
    fun falscherSchluesselUndUnbekannterTyp() {
        engine.setDevices(listOf(victron(key = TEST_KEY_2)))
        engine.setActive(true, 0)
        engine.onAdvertisement(VICTRON_ADDRESS, "SmartSolar HQ1", -60, victronData(), 1000)
        val mismatch = engine.live("v1", 1000)
        assertEquals(LiveStatus.KEY_MISMATCH, mismatch.status)
        assertEquals(0x01, mismatch.expectedKeyByte)
        assertNull(mismatch.readout)

        engine.setDevices(listOf(victron()))
        engine.onAdvertisement(VICTRON_ADDRESS, "SmartSolar HQ1", -60, victronData(victronSolarMessage(type = 0x0C)), 2000)
        val unsupported = engine.live("v1", 2000)
        assertEquals(LiveStatus.UNSUPPORTED, unsupported.status)
        assertEquals(0x0C, unsupported.unsupportedType)
    }

    @Test
    fun nameAusFruehererMeldungGiltAuchFuerMeldungenOhneNamen() {
        engine.setDevices(listOf(victron()))
        engine.setActive(true, 0)
        engine.onAdvertisement(VICTRON_ADDRESS, "SmartSolar HQ1", -60, emptyMap(), 500)
        assertTrue(engine.onAdvertisement(VICTRON_ADDRESS.lowercase(), null, -61, victronData(), 1000))
        assertEquals(LiveStatus.LIVE, engine.live("v1", 1000).status)
    }

    @Test
    fun macAdresseHatVorrangVorDemNamen() {
        engine.setDevices(listOf(victron(id = "a", name = "Gleich").copy(address = VICTRON_ADDRESS), victron(id = "b", name = "SmartSolar HQ1")))
        engine.setActive(true, 0)
        engine.onAdvertisement(VICTRON_ADDRESS, "SmartSolar HQ1", -60, victronData(), 1000)
        assertEquals(LiveStatus.LIVE, engine.live("a", 1000).status)
        assertEquals(LiveStatus.SEARCHING, engine.live("b", 1000).status)
    }

    @Test
    fun ungesehenErstSuchenDannNichtInReichweite() {
        engine.setDevices(listOf(victron()))
        engine.setActive(true, 10_000)
        assertEquals(LiveStatus.SEARCHING, engine.live("v1", 10_000 + LiveTiming.SEARCH_MS).status)
        assertEquals(LiveStatus.NOT_IN_RANGE, engine.live("v1", 10_001 + LiveTiming.SEARCH_MS).status)
    }

    @Test
    fun gesehenOhneDatenWartetUndLangeWegIstNichtInReichweite() {
        engine.setDevices(listOf(victron()))
        engine.setActive(true, 0)
        engine.onAdvertisement(VICTRON_ADDRESS, "SmartSolar HQ1", -60, emptyMap(), 1000)
        assertEquals(LiveStatus.WAITING, engine.live("v1", 1000).status)
        engine.onAdvertisement(VICTRON_ADDRESS, null, -60, victronData(), 2000)
        assertEquals(LiveStatus.STALE, engine.live("v1", 2000 + LiveTiming.GONE_MS).status)
        assertEquals(LiveStatus.NOT_IN_RANGE, engine.live("v1", 2001 + LiveTiming.GONE_MS).status)
    }

    @Test
    fun akkuVerbindetSobaldErImScanGesehenWurde() {
        engine.setDevices(listOf(bms()))
        engine.setActive(true, 0)
        engine.tick(0)
        assertTrue(port.connects().isEmpty())
        engine.onAdvertisement(BMS_ADDRESS, "DP04S007L4S100A", -70, emptyMap(), 500)
        engine.tick(600)
        assertEquals(listOf(FakePort.Call.Connect("b1", BMS_ADDRESS, DeviceKind.BMS)), port.connects())
        engine.onGattReady("b1", 700)
        engine.tick(700)
        assertEquals(listOf(BASIC), port.writes())
        assertTrue(engine.onGattBytes("b1", bmsBasicFrame() + bmsCellsFrame(3321, 3324, 3318, 3322), 900))
        val live = engine.live("b1", 900)
        assertEquals(LiveStatus.LIVE, live.status)
        assertEquals(TileKind.LITHIUM, live.tileKind)
        assertEquals(4, live.cells.size)
    }

    @Test
    fun konfigurierteMacReichtAuchOhneScan() {
        engine.setDevices(listOf(sem().copy(address = SEM_ADDRESS)))
        engine.setActive(true, 0)
        engine.tick(0)
        assertEquals(listOf(FakePort.Call.Connect("s1", SEM_ADDRESS, DeviceKind.SEM)), port.connects())
    }

    @Test
    fun schliessenUndEntfernenTrennenDieVerbindung() {
        engine.setDevices(listOf(bms().copy(address = BMS_ADDRESS), sem().copy(address = SEM_ADDRESS)))
        engine.setActive(true, 0)
        engine.tick(0)
        engine.setDevices(listOf(sem().copy(address = SEM_ADDRESS)))
        assertEquals(listOf(FakePort.Call.Disconnect("b1")), port.disconnects())
        engine.setActive(false, 100)
        assertEquals(listOf(FakePort.Call.Disconnect("b1"), FakePort.Call.Disconnect("s1")), port.disconnects())
        port.clear()
        engine.tick(200)
        assertTrue("inaktiv: keine neuen Verbindungen", port.calls.isEmpty())
    }

    @Test
    fun ansichtEnthaeltKeinenSchluesselUndKeinePin() {
        engine.setDevices(listOf(victron(), sem(pin = "4711")))
        engine.setActive(true, 0)
        engine.onAdvertisement(VICTRON_ADDRESS, "SmartSolar HQ1", -60, victronData(), 1000)
        val text = engine.snapshot(1000).toString() + engine.nearby(1000).toString()
        assertFalse(text.contains(TEST_KEY))
        assertFalse(text.contains("4711"))
    }

    @Test
    fun sucheInDerNaeheErkenntArtUndEingerichteteGeraete() {
        engine.setDevices(listOf(bms()))
        engine.setActive(true, 0)
        engine.onAdvertisement(VICTRON_ADDRESS, "SmartShunt", -80, victronData(), 1000)
        engine.onAdvertisement(BMS_ADDRESS, "DP04S007L4S100A", -50, emptyMap(), 1000)
        engine.onAdvertisement(SEM_ADDRESS, "Voltcraft", -65, emptyMap(), 1000)
        engine.onAdvertisement("11:22:33:44:55:66", null, null, emptyMap(), 1000)
        val list = engine.nearby(1000)
        assertEquals(listOf(BMS_ADDRESS, SEM_ADDRESS, VICTRON_ADDRESS, "11:22:33:44:55:66"), list.map { it.address })
        assertEquals(listOf(DeviceKind.BMS, DeviceKind.SEM, DeviceKind.VICTRON, null), list.map { it.guessedKind })
        val akku = list.first()
        assertEquals("b1", akku.configuredId)
        assertTrue("über den Namen gefunden, MAC nicht hinterlegt", akku.addressDiffers)
        assertNull(list[1].configuredId)

        engine.setDevices(listOf(bms().copy(address = BMS_ADDRESS)))
        assertFalse(engine.nearby(1000).first().addressDiffers)
    }

    @Test
    fun sucheInDerNaeheVergisstAlteUndBegrenztDieListe() {
        engine.setActive(true, 0)
        engine.onAdvertisement("00:00:00:00:00:FF", "alt", -40, emptyMap(), 0)
        for (i in 0 until 60) engine.onAdvertisement("00:00:00:00:01:%02X".format(i), null, -70, emptyMap(), 1000L + i)
        val list = engine.nearby(LiveTiming.GONE_MS + 1)
        assertEquals(LiveTiming.MAX_NEARBY, list.size)
        assertTrue(list.none { it.name == "alt" })
        assertTrue("die ältesten fallen heraus", list.none { it.address == "00:00:00:00:01:00" })
    }
}
