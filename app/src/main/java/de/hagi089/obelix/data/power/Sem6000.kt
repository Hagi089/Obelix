package de.hagi089.obelix.data.power

import kotlin.math.max

/**
 * Voltcraft SEM6000 (Zwischenstecker 230 V). Rahmen: `0F Länge Befehl(2) Daten Prüfsumme FF FF`.
 * Länge zählt ab dem Befehl bis einschließlich Prüfsumme. Prüfsumme = (Summe Befehl+Daten + 1) & 0xFF.
 */
object Sem6000 {
    const val CMD_MEASURE = 0x04
    const val CMD_DAY = 0x0A
    const val CMD_YEAR = 0x0C
    const val CMD_LOGIN = 0x17

    private fun frame(vararg body: Int): ByteArray {
        val checksum = (1 + body.sum()) and 0xFF
        return bytes(0x0F, body.size + 1, *body, checksum, 0xFF, 0xFF)
    }

    fun measureRequest(): ByteArray = frame(CMD_MEASURE, 0, 0, 0)

    fun dayRequest(): ByteArray = frame(CMD_DAY, 0, 0, 0)

    fun yearRequest(): ByteArray = frame(CMD_YEAR, 0, 0, 0)

    /** Leerzeichen werden entfernt; nur genau 4 Ziffern sind gültig. */
    fun cleanPin(input: String?): String? {
        val pin = input.orEmpty().filterNot { it.isWhitespace() }
        return pin.takeIf { it.length == 4 && it.all { c -> c in '0'..'9' } }
    }

    fun loginRequest(pin: String?): ByteArray? {
        val p = cleanPin(pin) ?: return null
        return frame(CMD_LOGIN, 0, 0, p[0] - '0', p[1] - '0', p[2] - '0', p[3] - '0', 0, 0, 0, 0)
    }

    /**
     * Sicherheit: Der Stecker kann schalten und Einstellungen ändern. Vor jedem Senden prüfen; erlaubt sind nur
     * die Anmeldung mit der eigenen PIN und die drei Lese-Anfragen.
     */
    fun isAllowedRequest(request: ByteArray, pin: String?): Boolean =
        request.contentEquals(measureRequest()) ||
            request.contentEquals(dayRequest()) ||
            request.contentEquals(yearRequest()) ||
            loginRequest(pin)?.let { request.contentEquals(it) } == true

    /**
     * [newHardware]: Längenbyte war um 2 zu klein. [loose]: trotz falscher Prüfsumme angenommen (nur
     * Tages- und Jahresverlauf, siehe [Assembler]).
     */
    class Frame(val cmd: Int, val sub: Int, val data: ByteArray, val newHardware: Boolean, val loose: Boolean)

    /** Setzt die in Häppchen eintreffenden Funkmeldungen zu Rahmen zusammen. Eine Instanz je Verbindung. */
    class Assembler {
        private val buffer = ArrayList<Int>()
        var badCount = 0
            private set

        fun push(chunk: ByteArray): List<Frame> {
            val out = mutableListOf<Frame>()
            chunk.forEach { buffer.add(it.toInt() and 0xFF) }
            while (true) {
                // Endmarke FF FF eines vorigen Rahmens und Müll überspringen.
                while (buffer.isNotEmpty() && buffer[0] != 0x0F) buffer.removeAt(0)
                if (buffer.size < 2) break
                val need = 2 + buffer[1]
                if (buffer[1] < 3) {
                    badCount += 1
                    buffer.removeAt(0)
                    continue
                }
                if (buffer.size < need) break
                // Neuere Hardware meldet bei Messwerten eine um 2 zu kleine Länge: dann mit +2 prüfen.
                var hit = 0
                for (n in intArrayOf(need, need + 2)) {
                    if (buffer.size < n) continue
                    var sum = 1
                    for (k in 2 until n - 1) sum += buffer[k]
                    if ((sum and 0xFF) == buffer[n - 1]) {
                        hit = n
                        break
                    }
                }
                // Prüfsumme passt (noch) nicht und es fehlen Bytes für die +2-Variante: auf die nächste Meldung warten.
                if (hit == 0 && buffer.size < need + 2) break
                // Tages- (0A) und Jahresverlauf (0C): Das Gerät rechnet einen nicht mitgeschickten Wert in die
                // Prüfsumme ein (herausfallende Stunde bzw. Monat), sie stimmt dann nicht. Angenommen wird der Rahmen
                // nur bei passender Länge (48 Datenbyte) und Endmarke FF FF direkt dahinter. Messwerte und Anmeldung
                // mit falscher Prüfsumme werden weiter verworfen.
                val loose = hit == 0 && (buffer[2] == CMD_DAY || buffer[2] == CMD_YEAR) && buffer[1] == 0x33 &&
                    buffer.size >= need + 2 && buffer[need] == 0xFF && buffer[need + 1] == 0xFF
                if (loose) hit = need
                if (hit != 0) {
                    out += Frame(
                        cmd = buffer[2],
                        sub = buffer[3],
                        data = ByteArray(hit - 5) { buffer[4 + it].toByte() },
                        newHardware = hit != need,
                        loose = loose,
                    )
                    buffer.subList(0, hit).clear()
                } else {
                    badCount += 1
                    buffer.removeAt(0)
                }
            }
            if (buffer.size > 512) buffer.clear()
            return out
        }
    }

    data class Measure(
        val on: Boolean,
        val watt: Double,
        val volt: Int,
        val ampere: Double,
        val hertz: Int,
        val totalWh: Long?,
    )

    data class Day(val hoursWh: List<Int>, val todayWh: Int)

    data class Year(val monthsWh: List<Double>, val totalWh: Double)

    private fun ByteArray.u(i: Int): Int = this[i].toInt() and 0xFF

    fun decodeMeasure(d: ByteArray, newHardware: Boolean): Measure? {
        if (d.size < 8) return null
        val offset = if (d.size >= 14) 10 else 8
        var total: Long? = null
        if (d.size >= offset + 4) {
            val value = (d.u(offset).toLong() shl 24) or (d.u(offset + 1).toLong() shl 16) or
                (d.u(offset + 2).toLong() shl 8) or d.u(offset + 3).toLong()
            // Alte Hardware (lange Antwort, Länge stimmt) liefert hier immer 0.
            total = if (offset == 10 && value == 0L && !newHardware) null else value
        }
        return Measure(
            on = d.u(0) == 1,
            watt = ((d.u(1) shl 16) or (d.u(2) shl 8) or d.u(3)) / 1000.0,
            volt = d.u(4),
            ampere = ((d.u(5) shl 8) or d.u(6)) / 1000.0,
            hertz = d.u(7),
            totalWh = total,
        )
    }

    /** Mehr als 4000 Wh in einer Stunde sind unmöglich (höchstens 3680 W): dann ist die ganze Antwort unbrauchbar. */
    const val MAX_HOUR_WH = 4000

    /**
     * 24 Werte je 2 Byte in Wh, ältester zuerst. Heute = die letzten ([hourNow] + 1) Werte, [hourNow] 0 bis 23.
     * Null, wenn ein Stundenwert über [MAX_HOUR_WH] liegt.
     */
    fun decodeDay(d: ByteArray, hourNow: Int): Day? {
        if (d.size < 48) return null
        val start = d.size - 48
        val hours = List(24) { (d.u(start + 2 * it) shl 8) or d.u(start + 2 * it + 1) }
        if (hours.any { it > MAX_HOUR_WH }) return null
        return Day(hours, hours.takeLast(hourNow.coerceIn(0, 23) + 1).sum())
    }

    /**
     * 12 Monatswerte, ältester zuerst: je 3 Byte ganze Wh, bei 48 Byte Antwort dazu 1 Byte Bruchteil (1/256 Wh).
     * Gesamt = Summe der 12 Monate.
     */
    fun decodeYear(d: ByteArray): Year? {
        val width = when {
            d.size >= 48 -> 4
            d.size >= 36 -> 3
            else -> return null
        }
        val start = d.size - 12 * width
        val months = List(12) {
            val o = start + it * width
            d.u(o) * 65536.0 + d.u(o + 1) * 256.0 + d.u(o + 2) + if (width == 4) d.u(o + 3) / 256.0 else 0.0
        }
        return Year(months, months.sum())
    }

    /** Kachelansicht. [day] und [year] sind null, solange noch keine Antwort da ist. */
    fun view(measure: Measure, day: Day?, year: Year?): DeviceReadout {
        val today = day?.let {
            if (it.todayWh < 1000) {
                formatGerman(it.todayWh.toDouble(), 0) to "Wh"
            } else {
                formatGerman(it.todayWh / 1000.0, 2) to "kWh"
            }
        } ?: ("–" to "")
        // Gesamt aus dem 12-Monats-Verlauf; nie weniger als „Heute“ (der Monatswert kann etwas nachlaufen).
        val total = year?.let {
            val wh = max(it.totalWh, day?.todayWh?.toDouble() ?: 0.0)
            formatGerman(wh / 1000, if (wh < 10_000) 3 else 2) to "kWh"
        } ?: ("–" to "")
        return DeviceReadout(
            stateText = if (measure.on) "an" else "aus",
            stateLevel = if (measure.on) Level.OK else Level.NONE,
            alarm = "",
            metrics = listOf(
                Metric("Leistung", formatGerman(measure.watt, if (measure.watt < 10) 1 else 0), "W"),
                Metric("Spannung", formatGerman(measure.volt.toDouble(), 0), "V"),
                Metric("Strom", formatGerman(measure.ampere, 2), "A"),
                Metric("Heute", today.first, today.second),
                Metric("Gesamt", total.first, total.second),
            ),
            info = formatGerman(measure.hertz.toDouble(), 0) + " Hz",
        )
    }
}
