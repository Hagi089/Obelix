package de.hagi089.obelix.data.technik.live

import de.hagi089.obelix.data.power.CellGuard
import de.hagi089.obelix.data.power.DeviceReadout
import de.hagi089.obelix.data.power.JbdBms
import de.hagi089.obelix.data.power.Sem6000
import de.hagi089.obelix.data.technik.DeviceKind

/**
 * GATT-Anbindung, von der Logik aus gesehen. Die Android-Seite (`AndroidGattPort`) meldet Ereignisse über
 * [TechnikEngine.onGattReady], [TechnikEngine.onGattBytes], [TechnikEngine.onGattDisconnected] und
 * [TechnikEngine.onGattFailed] zurück.
 */
interface GattPort {
    /** Verbindung zu [address] aufbauen, Dienst suchen und Benachrichtigungen einschalten. */
    fun connect(id: String, address: String, kind: DeviceKind)

    /**
     * Eine Anfrage senden. Wird nur mit Anfragen aufgerufen, die [SendGuard.isAllowed] erlaubt. Rückgabe: true, wenn
     * die Anfrage an den Funk übergeben wurde (nur für die Diagnose).
     */
    fun write(id: String, request: ByteArray): Boolean

    /** Verbindung trennen und freigeben (auch während des Aufbaus). */
    fun disconnect(id: String)

    /** Ausgehandelte Paketgröße (MTU) der Verbindung, nur für die Diagnose; null = unbekannt. */
    fun mtu(id: String): Int? = null
}

/**
 * Sicherheitsregel aus dem Monitor (DOKUMENTATION.md, Abschnitt 8.4): Akku und Stecker kennen Schalt- und
 * Schreibbefehle. Gesendet werden ausschließlich die festen Lese-Anfragen (und beim Stecker die Anmeldung mit der
 * eigenen PIN). Wird vor jedem Senden aufgerufen – in der Logik und noch einmal direkt vor dem Funk. Niemals erweitern.
 */
object SendGuard {
    fun isAllowed(kind: DeviceKind, request: ByteArray, pin: String?): Boolean = when (kind) {
        DeviceKind.BMS -> JbdBms.isAllowedRequest(request)
        DeviceKind.SEM -> Sem6000.isAllowedRequest(request, pin)
        DeviceKind.VICTRON -> false
    }
}

/**
 * Eine GATT-Verbindung (Akku oder Stecker) mit Abfrage-Takt und Wächter, Port von `connectBms`/`connectSem` und dem
 * Wächter aus `app.js` des Monitors:
 * - Akku: alle 2 s Basisdaten, 700 ms später Zellen.
 * - Stecker: Anmeldung mit PIN, danach alle 2 s Messwerte, jede Minute Tages- (+700 ms) und Jahresverlauf (+1400 ms).
 * - Wächter: neu verbinden, wenn die Verbindung weg ist oder seit 30 s nichts ankam; nächster Versuch nach 10 s,
 *   nach mehr als 3 Fehlschlägen nach 30 s. Ein Aufbau über 20 s gilt als fehlgeschlagen.
 *
 * Nicht threadsicher: alle Aufrufe aus einem Thread (der Controller sorgt dafür).
 */
class GattLink(
    private val id: String,
    val kind: DeviceKind,
    private val port: GattPort,
    private val hourOf: (Long) -> Int,
) {
    init {
        require(kind == DeviceKind.BMS || kind == DeviceKind.SEM) { "Nur Akku und Stecker nutzen GATT" }
    }

    enum class Phase { IDLE, CONNECTING, READY }

    var phase: Phase = Phase.IDLE
        private set

    /** Adresse aus der Konfiguration oder dem Scan; ohne Adresse wird nicht verbunden. */
    var address: String? = null

    /** PIN des Steckers. Eine neue PIN hebt eine Ablehnung auf. */
    var pin: String? = null
        set(value) {
            if (value != field) pinRejected = false
            field = value
        }

    var pinRejected: Boolean = false
        private set
    var failCount: Int = 0
        private set
    var lastDataMs: Long? = null
        private set
    var readout: DeviceReadout? = null
        private set
    var cells: List<Double> = emptyList()
        private set

    private var connectStartedMs = 0L
    private var readySinceMs = 0L
    private var nextTryMs = 0L
    private var nextPollMs: Long? = null
    private var semLoggedIn = false
    private var semHistoryAtMs: Long? = null
    private val pending = mutableListOf<Pair<Long, ByteArray>>()

    private var bmsAssembler = JbdBms.Assembler()
    private var semAssembler = Sem6000.Assembler()
    /** Verworfene Bytes früherer Verbindungen (nur Diagnose). */
    private var semDroppedBefore = 0
    private val cellGuard = CellGuard()
    private var basic: JbdBms.Basic? = null
    private var measure: Sem6000.Measure? = null
    private var day: Sem6000.Day? = null
    private var year: Sem6000.Year? = null

    /** Nur beim Stecker: Diagnose für die Detailansicht. */
    val semDiagnostics: SemDiagnostics? = if (kind == DeviceKind.SEM) SemDiagnostics() else null

    /** Ob eine Verbindung gewollt ist (Adresse bekannt; beim Stecker zusätzlich gültige, nicht abgelehnte PIN). */
    fun wanted(): Boolean = address != null && !(kind == DeviceKind.SEM && (Sem6000.cleanPin(pin) == null || pinRejected))

    /**
     * Regelmäßig aufrufen (etwa alle 100 ms). [active] = Technik-Bereich offen und Bluetooth bereit. Ist er nicht aktiv,
     * wird getrennt, damit die einzige Verbindung des Geräts für die LANGZEIT-/Voltcraft-App oder das iPad frei ist.
     */
    fun tick(nowMs: Long, active: Boolean) {
        if (!active || !wanted()) {
            if (phase != Phase.IDLE) {
                port.disconnect(id)
                toIdle()
            }
            return
        }
        if (phase == Phase.CONNECTING && nowMs - connectStartedMs > LiveTiming.CONNECT_TIMEOUT_MS) {
            port.disconnect(id)
            onFailed()
        }
        val silent = phase == Phase.READY && nowMs - maxOf(lastDataMs ?: 0L, readySinceMs) > LiveTiming.SILENT_MS
        if ((phase == Phase.IDLE || silent) && nowMs >= nextTryMs) {
            if (silent) port.disconnect(id)
            startConnect(nowMs)
            return
        }
        if (phase == Phase.READY) {
            schedulePolls(nowMs)
            flush(nowMs)
        }
    }

    /** Dienst gefunden, Benachrichtigungen an. */
    fun onReady(nowMs: Long) {
        if (phase != Phase.CONNECTING) return
        phase = Phase.READY
        readySinceMs = nowMs
        nextPollMs = if (kind == DeviceKind.BMS) nowMs else null
        if (kind == DeviceKind.SEM) {
            semLoggedIn = false
            Sem6000.loginRequest(pin)?.let { pending += nowMs to it }
        }
        flush(nowMs)
    }

    /** Verbindung beendet. Während des Aufbaus zählt das als Fehlschlag. */
    fun onDisconnected() {
        if (phase == Phase.CONNECTING) onFailed() else toIdle()
    }

    /** Aufbau fehlgeschlagen (Fehlerstatus, Dienst fehlt, Zeitüberschreitung). */
    fun onFailed() {
        failCount += 1
        toIdle()
    }

    /** Daten aus der Benachrichtigung. Gibt true zurück, wenn sich die Ansicht geändert hat. */
    fun onBytes(bytes: ByteArray, nowMs: Long): Boolean {
        if (phase != Phase.READY) return false
        return if (kind == DeviceKind.BMS) onBmsBytes(bytes, nowMs) else onSemBytes(bytes, nowMs)
    }

    /** Zustand für die Kachel. [scanStartMs] = Beginn der aktuellen Suche, [seen] = Gerät im Scan gesehen. */
    fun status(nowMs: Long, scanStartMs: Long, seen: Boolean): LiveStatus {
        val data = lastDataMs
        if (data != null && nowMs - data <= LiveTiming.STALE_MS) return LiveStatus.LIVE
        if (kind == DeviceKind.SEM && Sem6000.cleanPin(pin) == null) return LiveStatus.PIN_MISSING
        if (kind == DeviceKind.SEM && pinRejected) return LiveStatus.PIN_REJECTED
        return when {
            phase == Phase.CONNECTING -> LiveStatus.CONNECTING
            phase == Phase.READY && kind == DeviceKind.BMS && data == null &&
                nowMs - readySinceMs > LiveTiming.NO_ANSWER_MS -> LiveStatus.NO_ANSWER
            phase == Phase.READY && data == null -> LiveStatus.WAITING
            data != null -> LiveStatus.STALE
            failCount > 0 -> LiveStatus.CONNECT_FAILED
            address == null && !seen && nowMs - scanStartMs <= LiveTiming.SEARCH_MS -> LiveStatus.SEARCHING
            address == null -> LiveStatus.NOT_IN_RANGE
            else -> LiveStatus.CONNECTING
        }
    }

    private fun startConnect(nowMs: Long) {
        val target = address ?: return
        nextTryMs = nowMs + if (failCount > 3) LiveTiming.RETRY_SLOW_MS else LiveTiming.RETRY_MS
        toIdle()
        phase = Phase.CONNECTING
        connectStartedMs = nowMs
        semDiagnostics?.onConnect()
        port.connect(id, target, kind)
    }

    private fun toIdle() {
        phase = Phase.IDLE
        pending.clear()
        nextPollMs = null
        semLoggedIn = false
        semHistoryAtMs = null
        bmsAssembler = JbdBms.Assembler()
        semDroppedBefore += semAssembler.badCount
        semAssembler = Sem6000.Assembler()
    }

    private fun schedulePolls(nowMs: Long) {
        val due = nextPollMs ?: return
        if (nowMs < due) return
        nextPollMs = nowMs + LiveTiming.POLL_MS
        // Noch nicht gesendete Anfragen der letzten Runde verwerfen, damit sich nichts aufstaut.
        pending.clear()
        if (kind == DeviceKind.BMS) {
            pending += nowMs to JbdBms.basicRequest()
            pending += nowMs + LiveTiming.SECOND_REQUEST_MS to JbdBms.cellsRequest()
        } else {
            pending += nowMs to Sem6000.measureRequest()
            val history = semHistoryAtMs
            if (history == null || nowMs - history > LiveTiming.SEM_HISTORY_MS) {
                semHistoryAtMs = nowMs
                pending += nowMs + LiveTiming.SECOND_REQUEST_MS to Sem6000.dayRequest()
                pending += nowMs + LiveTiming.THIRD_REQUEST_MS to Sem6000.yearRequest()
            }
        }
    }

    private fun flush(nowMs: Long) {
        val due = pending.filter { it.first <= nowMs }
        if (due.isEmpty()) return
        pending.removeAll(due)
        due.forEach { (_, request) ->
            if (SendGuard.isAllowed(kind, request, pin)) {
                val ok = port.write(id, request)
                semDiagnostics?.onSend(request, ok)
            }
        }
    }

    private fun onBmsBytes(bytes: ByteArray, nowMs: Long): Boolean {
        var changed = false
        bmsAssembler.push(bytes).forEach { frame ->
            if (frame.status != 0) return@forEach
            when (frame.cmd) {
                JbdBms.CMD_BASIC -> JbdBms.decodeBasic(frame.data)?.let { basic = it }
                JbdBms.CMD_CELLS -> cells = JbdBms.decodeCells(frame.data)
            }
            val b = basic ?: return@forEach
            readout = JbdBms.view(b, cells, cellGuard, nowMs)
            lastDataMs = nowMs
            failCount = 0
            changed = true
        }
        return changed
    }

    private fun onSemBytes(bytes: ByteArray, nowMs: Long): Boolean {
        var changed = false
        val diag = semDiagnostics
        diag?.onNotification(bytes)
        val frames = semAssembler.push(bytes)
        diag?.setDropped(semDroppedBefore + semAssembler.badCount)
        frames.forEach { frame ->
            diag?.onFrame(frame)
            when (frame.cmd) {
                Sem6000.CMD_LOGIN -> {
                    if (frame.data.isNotEmpty() && frame.data[0].toInt() == 0) {
                        diag?.onLogin()
                        semLoggedIn = true
                        semHistoryAtMs = null
                        nextPollMs = nowMs
                        schedulePolls(nowMs)
                        flush(nowMs)
                    } else {
                        pinRejected = true
                        port.disconnect(id)
                        toIdle()
                        changed = true
                    }
                    return@forEach
                }
                Sem6000.CMD_DAY -> {
                    val decoded = Sem6000.decodeDay(frame.data, hourOf(nowMs))
                    if (decoded != null) day = decoded else diag?.onDayRejected()
                }
                Sem6000.CMD_YEAR -> Sem6000.decodeYear(frame.data)?.let { year = it }
                Sem6000.CMD_MEASURE -> Sem6000.decodeMeasure(frame.data, frame.newHardware)?.let { measure = it }
            }
            val m = measure ?: return@forEach
            readout = Sem6000.view(m, day, year)
            lastDataMs = nowMs
            failCount = 0
            changed = true
        }
        return changed
    }
}
