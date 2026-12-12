package de.hagi089.obelix.data.power

import kotlin.math.abs

/** JBD-BMS (LANGZEIT-Lithium). Antwortrahmen: `DD cmd status len daten chkH chkL 77`. */
object JbdBms {
    const val CMD_BASIC = 0x03
    const val CMD_CELLS = 0x04

    /** Die einzigen zwei Anfragen, die je gesendet werden (nur lesen). Jeder Aufruf liefert eine neue Kopie. */
    fun basicRequest(): ByteArray = bytes(0xDD, 0xA5, 0x03, 0x00, 0xFF, 0xFD, 0x77)

    fun cellsRequest(): ByteArray = bytes(0xDD, 0xA5, 0x04, 0x00, 0xFF, 0xFC, 0x77)

    /**
     * Sicherheit: Das BMS kennt auch Schreibbefehle (z. B. Laden/Entladen abschalten). Vor jedem Senden prüfen;
     * alles außer den zwei Lese-Anfragen wird blockiert.
     */
    fun isAllowedRequest(request: ByteArray): Boolean =
        request.contentEquals(basicRequest()) || request.contentEquals(cellsRequest())

    class Frame(val cmd: Int, val status: Int, val data: ByteArray)

    /** Setzt die in Häppchen eintreffenden Funkmeldungen zu Rahmen zusammen. Eine Instanz je Verbindung. */
    class Assembler {
        private val buffer = ArrayList<Int>()
        var badCount = 0
            private set

        fun push(chunk: ByteArray): List<Frame> {
            val out = mutableListOf<Frame>()
            chunk.forEach { buffer.add(it.toInt() and 0xFF) }
            while (true) {
                while (buffer.isNotEmpty() && buffer[0] != 0xDD) buffer.removeAt(0)
                if (buffer.size < 4) break
                val need = 4 + buffer[3] + 3
                if (buffer.size < need) break
                if (buffer[need - 1] == 0x77 && checksumOk(need)) {
                    out += Frame(buffer[1], buffer[2], ByteArray(buffer[3]) { buffer[4 + it].toByte() })
                    buffer.subList(0, need).clear()
                } else {
                    // Kaputter Rahmen oder falscher Start: ein Byte weiter und neu suchen.
                    badCount += 1
                    buffer.removeAt(0)
                }
            }
            if (buffer.size > 512) buffer.clear()
            return out
        }

        /** Prüfsumme = 0x10000 minus (Status + Länge + Daten). */
        private fun checksumOk(need: Int): Boolean {
            var sum = 0
            for (i in 2 until need - 3) sum += buffer[i]
            val checksum = (buffer[need - 3] shl 8) or buffer[need - 2]
            return ((0x10000 - sum) and 0xFFFF) == checksum
        }
    }

    data class Basic(
        val volt: Double,
        val ampere: Double,
        val remainingAh: Double,
        val nominalAh: Double,
        val cycles: Int,
        val protection: Int,
        val soc: Int,
        val fet: Int,
        val cellCount: Int,
        val temperatures: List<Double>,
    )

    fun decodeBasic(d: ByteArray): Basic? {
        if (d.size < 23) return null
        fun byte(o: Int) = d[o].toInt() and 0xFF
        fun u16(o: Int) = (byte(o) shl 8) or byte(o + 1)
        val temperatures = mutableListOf<Double>()
        var k = 0
        while (k < byte(22) && 24 + 2 * k < d.size) {
            temperatures += (u16(23 + 2 * k) - 2731) / 10.0
            k++
        }
        val current = u16(2)
        return Basic(
            volt = u16(0) / 100.0,
            ampere = (if (current >= 0x8000) current - 0x10000 else current) / 100.0,
            remainingAh = u16(4) / 100.0,
            nominalAh = u16(6) / 100.0,
            cycles = u16(8),
            protection = u16(16),
            soc = byte(19),
            fet = byte(20),
            cellCount = byte(21),
            temperatures = temperatures,
        )
    }

    /** Zellspannungen in Volt. */
    fun decodeCells(d: ByteArray): List<Double> =
        (0 until d.size / 2).map { (((d[2 * it].toInt() and 0xFF) shl 8) or (d[2 * it + 1].toInt() and 0xFF)) / 1000.0 }

    private val protectionTexts = listOf(
        "Zelle Überspannung", "Zelle Unterspannung", "Akku Überspannung", "Akku Unterspannung",
        "Laden zu warm", "Laden zu kalt", "Entladen zu warm", "Entladen zu kalt", "Ladestrom zu hoch",
        "Entladestrom zu hoch", "Kurzschluss", "BMS-Fehler", "MOSFET gesperrt",
    )

    /** Kachelansicht. [cellGuard] ist der Zell-Wächter dieses Akkus. */
    fun view(basic: Basic, cells: List<Double>, cellGuard: CellGuard, nowMs: Long): DeviceReadout {
        val cellCheck = cellGuard.check(basic, cells, nowMs)
        val sign = if (basic.ampere > 0) "+" else ""
        val metrics = mutableListOf(
            Metric("Ladezustand", basic.soc.toString(), "%", usableLevel(basic.soc.toDouble())),
            Metric("Batterie", formatGerman(basic.volt, 2), "V"),
            Metric("Strom", sign + formatGerman(basic.ampere, 2), "A"),
            Metric("Leistung", sign + formatGerman(basic.ampere * basic.volt, 0), "W"),
            Metric("Rest von " + formatGerman(basic.nominalAh, 0) + " Ah", formatGerman(basic.remainingAh, 1), "Ah"),
        )
        if (basic.temperatures.isNotEmpty()) {
            metrics += Metric("Temperatur", formatGerman(basic.temperatures.max(), 1), "°C")
        }
        if (cells.isNotEmpty()) {
            val min = cells.min()
            metrics += Metric("Zelle min", formatGerman(min, 3), "V")
            metrics += Metric("Zell-Delta", formatGerman((cells.max() - min) * 1000, 0), "mV")
        }
        val alarms = protectionTexts.filterIndexed { k, _ -> basic.protection and (1 shl k) != 0 }.toMutableList()
        if (basic.fet and 1 == 0) alarms += "Laden abgeschaltet"
        if (basic.fet and 2 == 0) alarms += "Entladen abgeschaltet"

        val stateText: String
        var stateLevel: Level
        if (abs(basic.ampere) < 0.05) {
            stateText = "Ruhe"
            stateLevel = Level.NONE
        } else if (basic.ampere > 0) {
            stateText = "Lädt"
            stateLevel = Level.OK
        } else {
            stateText = "Entlädt"
            stateLevel = Level.WARN
        }
        if (usableLevel(basic.soc.toDouble()) == Level.BAD) stateLevel = Level.BAD
        if (cellCheck.low) {
            // Zellspannung zu niedrig: alles rot und Warnung.
            stateLevel = Level.BAD
            alarms.add(0, cellCheck.text)
        }
        return DeviceReadout(
            stateText = stateText,
            stateLevel = stateLevel,
            alarm = alarms.joinToString(" · "),
            metrics = if (cellCheck.low) metrics.map { it.copy(level = Level.BAD) } else metrics,
            info = "${basic.cycles} Ladezyklen",
        )
    }
}
