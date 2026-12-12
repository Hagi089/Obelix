package de.hagi089.obelix.bluetooth

import android.content.Context
import de.hagi089.obelix.data.technik.DeviceKind
import de.hagi089.obelix.data.technik.TechnikLocalStore
import de.hagi089.obelix.data.technik.live.BluetoothAvailability
import de.hagi089.obelix.data.technik.live.GattPort
import de.hagi089.obelix.data.technik.live.SendGuard
import de.hagi089.obelix.data.technik.live.TechnikEngine
import de.hagi089.obelix.data.technik.live.TechnikLiveSource
import de.hagi089.obelix.data.technik.live.TechnikLiveState
import java.util.Calendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Scan-Lebenszyklus und GATT-Verbindungen des Technik-Bereichs (Version 31).
 *
 * - Gescannt und verbunden wird nur, solange mindestens ein Technik-Bildschirm sichtbar ist ([acquire]/[release]);
 *   nach dem letzten [release] wird 5 s später gestoppt (kurze Wechsel zwischen Liste und Detail starten den Scan
 *   nicht neu – Android drosselt mehr als 5 Scan-Starts in 30 s).
 * - Länger als 25 min am Stück wird nicht gescannt: Android stuft Scans nach 30 min herab; dann wird neu gestartet.
 * - Alle Aufrufe der [TechnikEngine] laufen auf einem einzigen Thread ([confined]); Funk-Rückmeldungen werden dorthin
 *   weitergereicht.
 * - Vor jedem Senden prüft [SendGuard] die Anfrage ein zweites Mal (das erste Mal in der Logik).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TechnikLiveController(context: Context, localStore: TechnikLocalStore) : TechnikLiveSource {

    private val appContext = context.applicationContext
    private val confined = Dispatchers.Default.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + confined)

    private val scanner = AndroidBleScanner(appContext)
    private val kinds = HashMap<String, DeviceKind>()
    private lateinit var engine: TechnikEngine

    private val androidPort = AndroidGattPort(appContext, object : GattEvents {
        override fun onReady(id: String) = post { engine.onGattReady(id, now()) }
        override fun onBytes(id: String, bytes: ByteArray) = post { if (engine.onGattBytes(id, bytes, now())) dirty = true }
        override fun onDisconnected(id: String) = post { engine.onGattDisconnected(id) }
        override fun onFailed(id: String) = post { engine.onGattFailed(id) }
    })

    /** Zweite Sende-Prüfung direkt vor dem Funk. */
    private val guardedPort = object : GattPort {
        override fun connect(id: String, address: String, kind: DeviceKind) = androidPort.connect(id, address, kind)
        override fun disconnect(id: String) = androidPort.disconnect(id)
        override fun mtu(id: String): Int? = androidPort.mtu(id)
        override fun write(id: String, request: ByteArray): Boolean {
            val kind = kinds[id] ?: return false
            return SendGuard.isAllowed(kind, request, engine.pinOf(id)) && androidPort.write(id, request)
        }
    }

    private val _state = MutableStateFlow(TechnikLiveState())
    override val state: StateFlow<TechnikLiveState> = _state.asStateFlow()

    private var users = 0
    private var loop: Job? = null
    private var stopJob: Job? = null
    private var dirty = true
    private var recheck = true
    private var availability = BluetoothAvailability.READY
    private var scanStartedMs: Long? = null
    private var scanFailedMs: Long? = null
    private var scanError: Int? = null

    init {
        engine = TechnikEngine(guardedPort) { ms -> Calendar.getInstance().apply { timeInMillis = ms }.get(Calendar.HOUR_OF_DAY) }
        scope.launch {
            localStore.current.collect { local ->
                val devices = local?.config?.devices.orEmpty()
                kinds.clear()
                devices.forEach { kinds[it.id] = it.kind }
                engine.setDevices(devices)
                dirty = true
            }
        }
    }

    /** Ein Technik-Bildschirm ist sichtbar. */
    override fun acquire() = post {
        users += 1
        stopJob?.cancel()
        stopJob = null
        if (loop?.isActive != true) loop = scope.launch { runLoop() }
    }

    /** Ein Technik-Bildschirm ist nicht mehr sichtbar. */
    override fun release() = post {
        users = (users - 1).coerceAtLeast(0)
        if (users == 0 && stopJob == null) {
            stopJob = scope.launch {
                delay(STOP_GRACE_MS)
                stopAll()
            }
        }
    }

    /** Sofort neu prüfen (z. B. nach erteilter Berechtigung oder eingeschaltetem Bluetooth). */
    override fun refresh() = post {
        scanFailedMs = null
        recheck = true
    }

    private suspend fun runLoop() {
        var lastAvailabilityMs = 0L
        var lastPublishMs = 0L
        while (scope.isActive) {
            val nowMs = now()
            if (nowMs - lastAvailabilityMs >= AVAILABILITY_EVERY_MS || recheck) {
                lastAvailabilityMs = nowMs
                recheck = false
                dirty = true
                updateScan(nowMs)
            }
            engine.tick(nowMs)
            if (dirty || nowMs - lastPublishMs >= PUBLISH_EVERY_MS) {
                lastPublishMs = nowMs
                dirty = false
                publish(nowMs)
            }
            delay(TICK_MS)
        }
    }

    private fun updateScan(nowMs: Long) {
        availability = BluetoothPermissions.availability(appContext)
        val failedRecently = scanFailedMs?.let { nowMs - it < SCAN_RETRY_MS } == true
        val ready = availability == BluetoothAvailability.READY && !failedRecently
        if (ready && scanner.isScanning && nowMs - (scanStartedMs ?: nowMs) > SCAN_RESTART_MS) {
            scanner.stop()
            scanStartedMs = null
        }
        if (ready && !scanner.isScanning) {
            val started = scanner.start(onEvent = { e ->
                post { if (engine.onAdvertisement(e.address, e.name, e.rssi, e.manufacturerData, now())) dirty = true }
            }, onFailed = { code ->
                post {
                    scanError = code
                    scanFailedMs = now()
                    scanStartedMs = null
                    dirty = true
                }
            })
            if (started) {
                scanStartedMs = nowMs
                scanError = null
            }
        }
        if (!ready && scanner.isScanning) {
            scanner.stop()
            scanStartedMs = null
        }
        engine.setActive(ready && scanner.isScanning, nowMs)
    }

    private fun stopAll() {
        loop?.cancel()
        loop = null
        stopJob = null
        scanner.stop()
        scanStartedMs = null
        engine.setActive(false, now())
        androidPort.disconnectAll()
        publish(now())
    }

    private fun publish(nowMs: Long) {
        val shownAvailability = if (availability == BluetoothAvailability.READY && scanError != null && !scanner.isScanning) {
            BluetoothAvailability.SCAN_FAILED
        } else {
            availability
        }
        _state.value = TechnikLiveState(
            availability = shownAvailability,
            scanning = scanner.isScanning,
            devices = engine.snapshot(nowMs),
            nearby = engine.nearby(nowMs),
            nowMs = nowMs,
            scanError = scanError,
        )
    }

    private fun post(block: () -> Unit) {
        scope.launch { block() }
    }

    private fun now() = System.currentTimeMillis()

    private companion object {
        const val TICK_MS = 100L
        const val PUBLISH_EVERY_MS = 1_000L
        const val AVAILABILITY_EVERY_MS = 1_000L
        const val STOP_GRACE_MS = 5_000L
        const val SCAN_RETRY_MS = 10_000L
        const val SCAN_RESTART_MS = 25L * 60 * 1000
    }
}
