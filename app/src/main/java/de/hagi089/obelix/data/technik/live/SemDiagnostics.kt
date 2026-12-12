package de.hagi089.obelix.data.technik.live

import de.hagi089.obelix.data.power.Sem6000

/**
 * Diagnose für den Zwischenstecker (Version 38): zählt, was gesendet wurde und was ankam, damit am Gerät sichtbar
 * wird, warum „Heute“/„Gesamt“ leer bleiben. Ändert nichts an Abfrage oder Auswertung. Zähler laufen über
 * Neuverbindungen hinweg weiter (bis die App beendet wird).
 */
class SemDiagnostics {
    private val sent = IntArray(3)
    private val sendFailed = IntArray(3)
    private val frames = IntArray(3)
    private val loose = IntArray(3)
    private var connections = 0
    private var logins = 0
    private var notifications = 0
    private val sizes = sortedSetOf<Int>()
    private var dayRejected = 0
    private var dropped = 0
    private var lastOther: String? = null

    private fun slot(cmd: Int): Int? = when (cmd) {
        Sem6000.CMD_MEASURE -> 0
        Sem6000.CMD_DAY -> 1
        Sem6000.CMD_YEAR -> 2
        else -> null
    }

    fun onConnect() {
        connections += 1
    }

    fun onLogin() {
        logins += 1
    }

    /** Anfrage an den Funk übergeben; [ok] = Android hat sie angenommen. */
    fun onSend(request: ByteArray, ok: Boolean) {
        val s = (if (request.size > 2) slot(request[2].toInt() and 0xFF) else null) ?: return
        sent[s] += 1
        if (!ok) sendFailed[s] += 1
    }

    /** Rohe Benachrichtigung. Merkt sich den Anfang der letzten, die einen Rahmen beginnt, aber keine Messwerte ist. */
    fun onNotification(bytes: ByteArray) {
        notifications += 1
        if (sizes.size < 8) sizes += bytes.size
        val frameStart = bytes.size > 2 && (bytes[0].toInt() and 0xFF) == 0x0F
        if (frameStart && (bytes[2].toInt() and 0xFF) != Sem6000.CMD_MEASURE) {
            lastOther = bytes.take(24).joinToString(" ") { "%02x".format(it.toInt() and 0xFF) } + if (bytes.size > 24) " …" else ""
        }
    }

    fun onFrame(frame: Sem6000.Frame) {
        val s = slot(frame.cmd) ?: return
        frames[s] += 1
        if (frame.loose) loose[s] += 1
    }

    fun onDayRejected() {
        dayRejected += 1
    }

    fun setDropped(count: Int) {
        dropped = count
    }

    /** [mtu] = ausgehandelte Paketgröße der aktuellen Verbindung (null = unbekannt bzw. getrennt). */
    fun text(mtu: Int? = null): String = buildString {
        append("Verbindungen ").append(connections).append(", angemeldet ").append(logins)
        append(" · MTU ").append(mtu?.toString() ?: "–").append('\n')
        append("Gesendet M/T/J: ").append(sent.joinToString("/"))
        append(" · nicht angenommen: ").append(sendFailed.joinToString("/")).append('\n')
        append("Meldungen: ").append(notifications).append(" (Größen ").append(sizes.joinToString(", ")).append(")\n")
        append("Rahmen M/T/J: ").append(frames.joinToString("/"))
        append(" · trotz Prüfsumme T/J: ").append(loose[1]).append('/').append(loose[2])
        append(" · verworfen: ").append(dropped)
        append(" · Tag unplausibel: ").append(dayRejected)
        lastOther?.let { append('\n').append("Letzte andere Meldung: ").append(it) }
    }
}
