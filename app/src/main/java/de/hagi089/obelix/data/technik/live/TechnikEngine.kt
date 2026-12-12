package de.hagi089.obelix.data.technik.live

import de.hagi089.obelix.data.power.CurrentSmoothing
import de.hagi089.obelix.data.power.DeviceReadout
import de.hagi089.obelix.data.power.VictronDecoder
import de.hagi089.obelix.data.power.VictronInstantReadout
import de.hagi089.obelix.data.technik.DeviceKind
import de.hagi089.obelix.data.technik.DeviceNames
import de.hagi089.obelix.data.technik.TechnikDevice

/**
 * Herzstück des Technik-Bereichs (Port der IIFE aus `app.js` des Monitors, ohne Oberfläche): ordnet Funkmeldungen den
 * eingerichteten Geräten zu, entschlüsselt Victron-Daten, führt je Akku/Stecker eine [GattLink] und merkt sich alle
 * Geräte in der Nähe für „Gerät hinzufügen“.
 *
 * Nicht threadsicher: Der Controller ruft alles aus einem Thread auf. Die Zeit kommt immer von außen ([nowMs]).
 */
class TechnikEngine(
    private val port: GattPort,
    private val hourOf: (Long) -> Int,
) {
    /** Je Victron-Gerät: Glättung, letzter Stand der Schlüsselprüfung, letzte Ansicht. */
    private class VictronState {
        val smoothing = CurrentSmoothing()
        var readout: DeviceReadout? = null
        var lastDataMs: Long? = null
        var type: Int? = null
        var result: VictronInstantReadout.Result? = null
    }

    /** Was der Scan über ein eingerichtetes Gerät weiß. */
    private class Sighting {
        var address: String? = null
        var rssi: Int? = null
        var lastSeenMs: Long? = null
    }

    private class NearbyEntry(val address: String) {
        var name: String? = null
        var rssi: Int? = null
        var lastSeenMs = 0L
        var victron = false
    }

    private var devices: List<TechnikDevice> = emptyList()
    private val victron = HashMap<String, VictronState>()
    private val links = HashMap<String, GattLink>()
    private val sightings = HashMap<String, Sighting>()
    private val nearby = LinkedHashMap<String, NearbyEntry>()

    /** Namen kommen manchmal erst mit einer späteren Meldung (Monitor, Abschnitt 11): einmal gesehen, gilt er für die Adresse. */
    private val nameByAddress = HashMap<String, String>()

    var active: Boolean = false
        private set
    private var scanStartMs = 0L

    /** Neue Gerätekonfiguration. Zustand unveränderter Geräte bleibt erhalten; entfernte Verbindungen werden getrennt. */
    fun setDevices(list: List<TechnikDevice>) {
        devices = list
        val ids = list.map { it.id }.toSet()
        links.keys.filter { it !in ids || list.first { d -> d.id == it }.kind.usesGatt().not() }.forEach { id ->
            links.remove(id)?.let { if (it.phase != GattLink.Phase.IDLE) port.disconnect(id) }
        }
        victron.keys.retainAll(list.filter { it.kind == DeviceKind.VICTRON }.map { it.id }.toSet())
        sightings.keys.retainAll(ids)
        list.filter { it.kind.usesGatt() }.forEach { d ->
            val link = links[d.id]?.takeIf { it.kind == d.kind } ?: GattLink(d.id, d.kind, port, hourOf).also { links[d.id] = it }
            link.pin = d.pin
            link.address = d.address ?: sightings[d.id]?.address
        }
    }

    /** Technik-Bereich geöffnet bzw. geschlossen (oder Bluetooth nicht mehr bereit). */
    fun setActive(value: Boolean, nowMs: Long) {
        if (value == active) return
        active = value
        if (value) {
            scanStartMs = nowMs
        } else {
            links.values.forEach { it.tick(nowMs, active = false) }
        }
    }

    /**
     * Eine Funkmeldung aus dem Scan. [manufacturerData] = Herstellerdaten je Company-ID **ohne** die zwei ID-Bytes
     * (so liefert sie Android). Gibt true zurück, wenn sich eine Kachel geändert hat.
     */
    fun onAdvertisement(address: String, name: String?, rssi: Int?, manufacturerData: Map<Int, ByteArray>, nowMs: Long): Boolean {
        val addr = address.uppercase()
        name?.trim()?.takeIf { it.isNotEmpty() }?.let { nameByAddress[addr] = it }
        val knownName = nameByAddress[addr]
        val victronData = manufacturerData[VictronInstantReadout.COMPANY_ID]

        val entry = nearby.getOrPut(addr) { NearbyEntry(addr) }
        entry.name = knownName
        entry.rssi = rssi ?: entry.rssi
        entry.lastSeenMs = nowMs
        if (victronData != null) entry.victron = true
        trimNearby(nowMs)

        val device = DeviceMatcher.match(devices, addr, knownName, { it.address }, { it.bleName }) ?: return false
        val sighting = sightings.getOrPut(device.id) { Sighting() }
        sighting.address = addr
        sighting.rssi = rssi ?: sighting.rssi
        sighting.lastSeenMs = nowMs
        links[device.id]?.let { if (it.address == null) it.address = addr }

        if (device.kind != DeviceKind.VICTRON || victronData == null) return true
        val packet = VictronInstantReadout.parse(victronData) ?: return true
        val state = victron.getOrPut(device.id) { VictronState() }
        state.type = packet.type
        val result = VictronInstantReadout.read(packet, device.key, state.smoothing, nowMs)
        state.result = result
        if (result is VictronInstantReadout.Result.Ok) {
            state.readout = result.readout
            state.lastDataMs = nowMs
        }
        return true
    }

    fun onGattReady(id: String, nowMs: Long) {
        links[id]?.onReady(nowMs)
    }

    fun onGattBytes(id: String, bytes: ByteArray, nowMs: Long): Boolean = links[id]?.onBytes(bytes, nowMs) ?: false

    fun onGattDisconnected(id: String) {
        links[id]?.onDisconnected()
    }

    fun onGattFailed(id: String) {
        links[id]?.onFailed()
    }

    /** Takt für Abfragen und Wächter (etwa alle 100 ms). */
    fun tick(nowMs: Long) {
        links.values.forEach { it.tick(nowMs, active) }
    }

    /** PIN eines Steckers für die zweite Prüfung direkt vor dem Funk. */
    fun pinOf(id: String): String? = devices.firstOrNull { it.id == id }?.pin

    /** Ansicht aller eingerichteten Geräte in der Reihenfolge der Konfiguration. */
    fun snapshot(nowMs: Long): List<DeviceLive> = devices.map { d ->
        val sighting = sightings[d.id]
        val seen = sighting?.lastSeenMs != null
        when (d.kind) {
            DeviceKind.VICTRON -> victronLive(d, victron[d.id], sighting, nowMs)
            DeviceKind.BMS, DeviceKind.SEM -> {
                val link = links.getValue(d.id)
                DeviceLive(
                    id = d.id,
                    label = d.label,
                    kind = d.kind,
                    status = link.status(nowMs, scanStartMs, seen),
                    tileKind = if (d.kind == DeviceKind.BMS) TileKind.LITHIUM else TileKind.SOCKET,
                    readout = link.readout,
                    lastDataMs = link.lastDataMs,
                    rssi = sighting?.rssi,
                    address = link.address,
                    cells = link.cells,
                    diagnostics = link.semDiagnostics?.text(port.mtu(d.id)),
                )
            }
        }
    }

    /** Geräte in der Nähe, stärkstes Signal zuerst. */
    fun nearby(nowMs: Long): List<NearbyDevice> {
        trimNearby(nowMs)
        return nearby.values.map { e ->
            val match = DeviceMatcher.match(devices, e.address, e.name, { it.address }, { it.bleName })
            NearbyDevice(
                address = e.address,
                name = e.name,
                rssi = e.rssi,
                lastSeenMs = e.lastSeenMs,
                victron = e.victron,
                guessedKind = if (e.victron) DeviceKind.VICTRON else DeviceNames.kindOf(e.name),
                configuredId = match?.id,
                addressDiffers = match != null && !match.address.equals(e.address, ignoreCase = true),
            )
        }.sortedWith(compareByDescending<NearbyDevice> { it.rssi ?: Int.MIN_VALUE }.thenBy { it.address })
    }

    private fun victronLive(d: TechnikDevice, state: VictronState?, sighting: Sighting?, nowMs: Long): DeviceLive {
        val data = state?.lastDataMs
        val lastSeen = sighting?.lastSeenMs
        val status = when {
            data != null && nowMs - data <= LiveTiming.STALE_MS -> LiveStatus.LIVE
            state?.result is VictronInstantReadout.Result.InvalidKey -> LiveStatus.KEY_MISSING
            state?.result is VictronInstantReadout.Result.KeyMismatch -> LiveStatus.KEY_MISMATCH
            state?.result is VictronInstantReadout.Result.Unsupported -> LiveStatus.UNSUPPORTED
            data != null && lastSeen != null && nowMs - lastSeen > LiveTiming.GONE_MS -> LiveStatus.NOT_IN_RANGE
            data != null -> LiveStatus.STALE
            lastSeen != null && nowMs - lastSeen <= LiveTiming.GONE_MS -> LiveStatus.WAITING
            lastSeen == null && nowMs - scanStartMs <= LiveTiming.SEARCH_MS -> LiveStatus.SEARCHING
            else -> LiveStatus.NOT_IN_RANGE
        }
        return DeviceLive(
            id = d.id,
            label = d.label,
            kind = d.kind,
            status = status,
            tileKind = when (state?.type) {
                VictronDecoder.TYPE_SOLAR -> TileKind.SOLAR
                VictronDecoder.TYPE_BATTERY -> TileKind.BATTERY
                VictronDecoder.TYPE_CHARGER -> TileKind.CHARGER
                // Version 34: ohne entschlüsselte Meldung aus dem Namen schätzen (statt immer „Gerät“).
                else -> TileKindGuess.fromNames(d.label, d.bleName)
            },
            readout = state?.readout,
            lastDataMs = data,
            rssi = sighting?.rssi,
            address = d.address ?: sighting?.address,
            expectedKeyByte = (state?.result as? VictronInstantReadout.Result.KeyMismatch)?.expectedFirstByte,
            unsupportedType = (state?.result as? VictronInstantReadout.Result.Unsupported)?.type,
        )
    }

    private fun trimNearby(nowMs: Long) {
        nearby.values.removeAll { nowMs - it.lastSeenMs > LiveTiming.GONE_MS }
        while (nearby.size > LiveTiming.MAX_NEARBY) {
            val oldest = nearby.values.minBy { it.lastSeenMs }
            nearby.remove(oldest.address)
        }
        // Namen nur für Adressen behalten, die noch gebraucht werden (Telefone wechseln ihre Adresse ständig).
        val keep = nearby.keys + sightings.values.mapNotNull { it.address }
        nameByAddress.keys.retainAll(keep)
    }

    private fun DeviceKind.usesGatt() = this == DeviceKind.BMS || this == DeviceKind.SEM
}
