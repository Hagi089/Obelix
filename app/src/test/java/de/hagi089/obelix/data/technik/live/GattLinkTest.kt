package de.hagi089.obelix.data.technik.live

import de.hagi089.obelix.data.power.Sem6000
import de.hagi089.obelix.data.power.bytes
import de.hagi089.obelix.data.technik.DeviceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A-70: GATT-Verbindung mit Abfrage-Takt, Wächter und Sende-Sperre (Port von connectBms/connectSem, Entscheidung 56). */
class GattLinkTest {

    private val port = FakePort()

    private fun bms(address: String? = BMS_ADDRESS) = GattLink("b1", DeviceKind.BMS, port) { 12 }.also { it.address = address }

    private fun sem(pin: String? = "1234", address: String? = SEM_ADDRESS) =
        GattLink("s1", DeviceKind.SEM, port) { 12 }.also {
            it.address = address
            it.pin = pin
        }

    /** Verbindet und meldet „bereit“ zum Zeitpunkt [at]. */
    private fun GattLink.connectedAt(at: Long): GattLink {
        tick(at, active = true)
        onReady(at)
        return this
    }

    @Test
    fun akkuFragtAlle2SekundenBasisdatenUndNach700msZellenAb() {
        val link = bms()
        link.tick(0, active = true)
        assertEquals(listOf(FakePort.Call.Connect("b1", BMS_ADDRESS, DeviceKind.BMS)), port.calls)
        link.onReady(100)
        link.tick(100, active = true)
        link.tick(799, active = true)
        assertEquals(listOf(BASIC), port.writes())
        link.tick(800, active = true)
        link.tick(2099, active = true)
        assertEquals(listOf(BASIC, CELLS), port.writes())
        link.tick(2100, active = true)
        link.tick(2800, active = true)
        assertEquals(listOf(BASIC, CELLS, BASIC, CELLS), port.writes())
    }

    @Test
    fun ohneAdresseOderInaktivKeineVerbindung() {
        bms(address = null).tick(0, active = true)
        assertTrue(port.calls.isEmpty())
        val link = bms().connectedAt(0)
        port.clear()
        link.tick(1000, active = false)
        assertEquals(listOf(FakePort.Call.Disconnect("b1")), port.calls)
        assertEquals(GattLink.Phase.IDLE, link.phase)
        port.clear()
        link.tick(2000, active = false)
        assertTrue("getrennt bleibt getrennt", port.calls.isEmpty())
    }

    @Test
    fun akkuDatenErgebenLiveWerteUndVeraltenNach15Sekunden() {
        val link = bms().connectedAt(0)
        // In Häppchen wie über Funk (20 Byte je Benachrichtigung).
        val frame = bmsBasicFrame() + bmsCellsFrame(3321, 3324, 3318, 3322)
        frame.toList().chunked(20).forEach { link.onBytes(it.toByteArray(), 1000) }
        val readout = link.readout!!
        assertEquals("78", readout.metrics[0].value)
        assertEquals(listOf(3.321, 3.324, 3.318, 3.322), link.cells)
        assertEquals(LiveStatus.LIVE, link.status(1000 + LiveTiming.STALE_MS, 0, seen = true))
        assertEquals(LiveStatus.STALE, link.status(1001 + LiveTiming.STALE_MS, 0, seen = true))
    }

    @Test
    fun waechterVerbindetNeuNach30SekundenStille() {
        val link = bms().connectedAt(0)
        link.onBytes(bmsBasicFrame(), 500)
        port.clear()
        link.tick(500 + LiveTiming.SILENT_MS, active = true)
        assertTrue(port.disconnects().isEmpty())
        port.clear()
        link.tick(501 + LiveTiming.SILENT_MS, active = true)
        assertEquals(listOf(FakePort.Call.Disconnect("b1"), FakePort.Call.Connect("b1", BMS_ADDRESS, DeviceKind.BMS)), port.calls)
        assertEquals(GattLink.Phase.CONNECTING, link.phase)
    }

    @Test
    fun neuerVersuchNach10SekundenNachMehrAls3FehlschlaegenNach30() {
        val link = bms()
        var now = 0L
        repeat(4) {
            link.tick(now, active = true)
            link.onFailed()
            now += LiveTiming.RETRY_MS
        }
        assertEquals(4, link.failCount)
        assertEquals(4, port.connects().size)
        // Der vierte Versuch (30 s) wurde mit 3 Fehlschlägen gestartet → nächster nach 10 s, also jetzt (40 s).
        link.tick(now, active = true)
        assertEquals(5, port.connects().size)
        link.onFailed()
        // Der fünfte Versuch wurde mit 4 Fehlschlägen gestartet → der nächste erst 30 s danach.
        link.tick(now + LiveTiming.RETRY_MS, active = true)
        assertEquals(5, port.connects().size)
        link.tick(now + LiveTiming.RETRY_SLOW_MS - 1, active = true)
        assertEquals(5, port.connects().size)
        link.tick(now + LiveTiming.RETRY_SLOW_MS, active = true)
        assertEquals(6, port.connects().size)
    }

    @Test
    fun aufbauLaengerAls20SekundenGiltAlsFehlschlag() {
        val link = bms()
        link.tick(0, active = true)
        port.clear()
        link.tick(LiveTiming.CONNECT_TIMEOUT_MS + 1, active = true)
        assertEquals(1, link.failCount)
        assertTrue(port.calls.first() is FakePort.Call.Disconnect)
        assertEquals(LiveStatus.CONNECTING, link.status(LiveTiming.CONNECT_TIMEOUT_MS + 1, 0, seen = true))
        link.onFailed()
        assertEquals(LiveStatus.CONNECT_FAILED, link.status(LiveTiming.CONNECT_TIMEOUT_MS + 2, 0, seen = true))
    }

    @Test
    fun trennenWaehrendDesAufbausZaehltAlsFehlschlagDanachNicht() {
        val link = bms()
        link.tick(0, active = true)
        link.onDisconnected()
        assertEquals(1, link.failCount)
        link.tick(LiveTiming.RETRY_MS, active = true)
        link.onReady(LiveTiming.RETRY_MS)
        link.onDisconnected()
        assertEquals(1, link.failCount)
        assertEquals(GattLink.Phase.IDLE, link.phase)
    }

    @Test
    fun akkuOhneAntwortMeldetBelegtNach15Sekunden() {
        val link = bms().connectedAt(0)
        assertEquals(LiveStatus.WAITING, link.status(LiveTiming.NO_ANSWER_MS, 0, seen = true))
        assertEquals(LiveStatus.NO_ANSWER, link.status(LiveTiming.NO_ANSWER_MS + 1, 0, seen = true))
    }

    @Test
    fun ohneAdresseErstSuchenDannNichtInReichweite() {
        val link = bms(address = null)
        assertEquals(LiveStatus.SEARCHING, link.status(LiveTiming.SEARCH_MS, 0, seen = false))
        assertEquals(LiveStatus.NOT_IN_RANGE, link.status(LiveTiming.SEARCH_MS + 1, 0, seen = false))
    }

    @Test
    fun steckerOhnePinVerbindetNicht() {
        val link = sem(pin = null)
        link.tick(0, active = true)
        assertTrue(port.calls.isEmpty())
        assertEquals(LiveStatus.PIN_MISSING, link.status(0, 0, seen = true))
    }

    @Test
    fun steckerMeldetSichAnUndFragtDannMesswerteTagUndJahrAb() {
        val link = sem().connectedAt(0)
        assertEquals(listOf(Sem6000.loginRequest("1234")!!.toList()), port.writes())
        link.tick(5000, active = true)
        assertEquals("vor der Anmeldung keine Abfrage", 1, port.writes().size)
        link.onBytes(SEM_LOGIN_OK, 6000)
        link.tick(6700, active = true)
        link.tick(7400, active = true)
        assertEquals(listOf(MEASURE, DAY, YEAR), port.writes().drop(1))
        link.tick(8000, active = true)
        assertEquals("Verlauf nur jede Minute", listOf(MEASURE, DAY, YEAR, MEASURE), port.writes().drop(1))
        link.onBytes(SEM_MEASURE, 8100)
        assertEquals("412", link.readout!!.metrics[0].value)
        assertEquals(LiveStatus.LIVE, link.status(8100, 0, seen = true))
    }

    /** Echte Rahmen vom 12.12.2026 19:32 (Tag Prüfsumme 7B, Jahr BD), in 20-Byte-Häppchen. */
    private val realDay = bytes(
        0x0F, 0x33, 0x0A, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x01, 0x04, 0x5E, 0x04, 0x2C, 0x03, 0x6C, 0x00, 0xAF,
        0x00, 0xCC, 0x00, 0xB2, 0x00, 0xC1, 0x00, 0xCC, 0x00, 0x9F, 0x00, 0xCD, 0x03, 0x34, 0x01, 0xFF, 0x00, 0xBB,
        0x00, 0x8E, 0x00, 0xBE, 0x00, 0x9B, 0x00, 0xBB, 0x00, 0xB9, 0x00, 0xA1, 0x00, 0xC6, 0x00, 0xEF, 0x7B, 0xFF, 0xFF,
    )
    private val realYear = bytes(0x0F, 0x33, 0x0C, 0x00, *IntArray(45), 0x1C, 0xBC, 0x00, 0xBD, 0xFF, 0xFF)

    private fun GattLink.feed(raw: ByteArray, at: Long) = raw.toList().chunked(20).forEach { onBytes(it.toByteArray(), at) }

    @Test
    fun steckerZeigtHeuteUndGesamtAusEchtenRahmenUndDiagnose() {
        val link = GattLink("s1", DeviceKind.SEM, port) { 19 }.also {
            it.address = SEM_ADDRESS
            it.pin = "1234"
        }.connectedAt(0)
        link.onBytes(SEM_LOGIN_OK, 100)
        link.tick(800, active = true)
        link.tick(1500, active = true)
        link.onBytes(SEM_MEASURE, 1600)
        link.feed(realDay, 1700)
        link.feed(realYear, 1800)
        assertEquals("6,24 kWh", link.readout!!.metrics.first { it.label == "Heute" }.let { "${it.value} ${it.unit}" })
        assertEquals("7,356 kWh", link.readout!!.metrics.first { it.label == "Gesamt" }.let { "${it.value} ${it.unit}" })
        val text = link.semDiagnostics!!.text()
        assertTrue(text, text.contains("Verbindungen 1, angemeldet 1 · MTU –"))
        assertTrue(link.semDiagnostics!!.text(247).contains("· MTU 247"))
        assertTrue(text, text.contains("Gesendet M/T/J: 1/1/1 · nicht angenommen: 0/0/0"))
        assertTrue(text, text.contains("Rahmen M/T/J: 1/1/1 · trotz Prüfsumme T/J: 1/1"))
        assertTrue(text, text.contains("Letzte andere Meldung: 0f 33 0c 00"))
    }

    @Test
    fun diagnoseZaehltNichtAngenommeneAnfragenUndAkkuHatKeine() {
        port.writeAccepted = false
        val link = sem().connectedAt(0)
        link.onBytes(SEM_LOGIN_OK, 100)
        link.tick(800, active = true)
        link.tick(1500, active = true)
        assertTrue(link.semDiagnostics!!.text().contains("Gesendet M/T/J: 1/1/1 · nicht angenommen: 1/1/1"))
        assertEquals(null, bms().semDiagnostics)
    }

    @Test
    fun abgelehntePinTrenntUndVersuchtEsNichtWeiterBisZurNeuenPin() {
        val link = sem().connectedAt(0)
        port.clear()
        link.onBytes(SEM_LOGIN_REJECTED, 100)
        assertEquals(listOf(FakePort.Call.Disconnect("s1")), port.calls)
        assertEquals(LiveStatus.PIN_REJECTED, link.status(200, 0, seen = true))
        link.tick(60_000, active = true)
        assertEquals(1, port.calls.size)
        link.pin = "4321"
        assertFalse(link.pinRejected)
        link.tick(60_000, active = true)
        assertTrue(port.calls.last() is FakePort.Call.Connect)
    }

    @Test
    fun sendeSperreLaesstNurLeseAnfragenDurch() {
        assertTrue(SendGuard.isAllowed(DeviceKind.BMS, JbdBmsRequests.basic, null))
        assertFalse("BMS: MOSFET-Steuerung (Schreibbefehl 0xE1)", SendGuard.isAllowed(DeviceKind.BMS, bytes(0xDD, 0x5A, 0xE1, 0x02, 0x00, 0x03, 0xFF, 0x1A, 0x77), null))
        assertTrue(SendGuard.isAllowed(DeviceKind.SEM, Sem6000.loginRequest("1234")!!, "1234"))
        assertFalse("fremde PIN", SendGuard.isAllowed(DeviceKind.SEM, Sem6000.loginRequest("9999")!!, "1234"))
        assertFalse("Stecker schalten (0x03)", SendGuard.isAllowed(DeviceKind.SEM, bytes(0x0F, 0x06, 0x03, 0x00, 0x01, 0x00, 0x00, 0x05, 0xFF, 0xFF), "1234"))
        assertFalse("Victron wird nie beschrieben", SendGuard.isAllowed(DeviceKind.VICTRON, JbdBmsRequests.basic, null))
    }

    @Test
    fun allesGesendeteIstErlaubt() {
        val b = bms().connectedAt(0)
        val s = sem().connectedAt(0)
        s.onBytes(SEM_LOGIN_OK, 10)
        for (t in 0L..130_000L step 100) {
            b.tick(t, active = true)
            s.tick(t, active = true)
            if (t % 1000 == 0L) {
                b.onBytes(bmsBasicFrame(), t)
                s.onBytes(SEM_MEASURE, t)
            }
        }
        val writes = port.calls.filterIsInstance<FakePort.Call.Write>()
        assertTrue(writes.size > 100)
        writes.forEach {
            val kind = if (it.id == "b1") DeviceKind.BMS else DeviceKind.SEM
            assertTrue(SendGuard.isAllowed(kind, it.request.toByteArray(), "1234"))
        }
    }

    private object JbdBmsRequests {
        val basic = de.hagi089.obelix.data.power.JbdBms.basicRequest()
    }
}
