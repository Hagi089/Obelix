package de.hagi089.obelix.data.power

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/** Ladezustände der Victron-Geräte, deutsch. */
object ChargeState {
    private val states: Map<Int, Pair<String, Level>> = mapOf(
        0 to ("Aus" to Level.NONE),
        1 to ("Sparmodus" to Level.WARN),
        2 to ("Fehler" to Level.BAD),
        3 to ("Laden" to Level.OK),
        4 to ("Konstantspannung" to Level.OK),
        5 to ("Erhaltungsladung" to Level.OK),
        6 to ("Lagerung" to Level.OK),
        7 to ("Ausgleich (manuell)" to Level.OK),
        9 to ("Wechselrichter" to Level.OK),
        11 to ("Netzteil" to Level.OK),
        245 to ("Startet" to Level.WARN),
        246 to ("Konstantspannung (wiederholt)" to Level.OK),
        247 to ("Auto-Ausgleich" to Level.OK),
        248 to ("Batterieschutz" to Level.WARN),
        252 to ("Externe Steuerung" to Level.WARN),
    )

    fun isKnown(state: Int): Boolean = state in states

    fun of(state: Int): Pair<String, Level> = states[state] ?: ("Zustand $state" to Level.WARN)
}

/** Nennkapazität der Batterie am SmartShunt in Ah (steht nicht in den Funkdaten). */
const val BATTERY_AH = 200

/** AGM: nur etwa 50 % sind nutzbar. */
const val USABLE_PERCENT = 50.0

private const val CURRENT_SMOOTH_MS = 60_000.0
private const val CURRENT_GAP_MS = 300_000L
private const val USABLE_WARN = 30.0
private const val USABLE_BAD = 15.0

/** Farbstufen für „Rest nutzbar“ und den Lithium-Ladezustand: bis 30 % gelb, bis 15 % rot. */
fun usableLevel(percent: Double): Level = when {
    percent <= USABLE_BAD -> Level.BAD
    percent <= USABLE_WARN -> Level.WARN
    else -> Level.NONE
}

/** Glättung des Entladestroms je SmartShunt (etwa eine Minute). Eine Instanz je Gerät. */
class CurrentSmoothing {
    private var lastMs: Long? = null
    private var average = 0.0

    fun update(drain: Double, nowMs: Long): Double {
        val last = lastMs
        if (last == null || nowMs - last > CURRENT_GAP_MS) {
            average = drain
        } else {
            average += (drain - average) * (1 - exp(-max(0L, nowMs - last) / CURRENT_SMOOTH_MS))
        }
        lastMs = nowMs
        return average
    }
}

/** Auswertung der entschlüsselten Victron-Datensätze (Instant Readout). */
object VictronDecoder {
    const val TYPE_SOLAR = 0x01
    const val TYPE_BATTERY = 0x02
    const val TYPE_CHARGER = 0x08

    /** Null bei unbekanntem Typ oder zu kurzen Daten. */
    fun decode(type: Int, data: ByteArray, smoothing: CurrentSmoothing?, nowMs: Long): DeviceReadout? = when {
        type == TYPE_SOLAR && data.size >= 12 -> solar(data)
        type == TYPE_BATTERY && data.size >= 15 -> battery(data, smoothing, nowMs)
        type == TYPE_CHARGER && data.size >= 13 -> charger(data)
        else -> null
    }

    /** Solar-Laderegler (Typ 0x01), mindestens 12 Byte. */
    fun solar(b: ByteArray): DeviceReadout {
        val state = bits(b, 0, 8).toInt()
        val error = bits(b, 8, 8).toInt()
        val vBat = signed(bits(b, 16, 16), 16) / 100.0
        val iBat = signed(bits(b, 32, 16), 16) / 10.0
        val yieldWh = bits(b, 48, 16) * 10
        val pvW = bits(b, 64, 16)
        val load = bits(b, 80, 9)
        val (stateText, stateLevel) = ChargeState.of(state)
        val metrics = mutableListOf(
            Metric("PV-Leistung", formatGerman(pvW.toDouble(), 0), "W"),
            Metric("Batterie", formatGerman(vBat, 2), "V"),
            Metric("Ladestrom", formatGerman(iBat, 1), "A"),
            Metric("Ertrag heute", formatGerman(yieldWh / 1000.0, 2), "kWh"),
        )
        if (load != 0x1FFL) metrics += Metric("Lastausgang", formatGerman(load / 10.0, 1), "A")
        return DeviceReadout(
            stateText = stateText,
            stateLevel = stateLevel,
            alarm = if (error != 0) "Fehlercode $error" else "",
            metrics = metrics,
            plausible = vBat > 5 && vBat < 70 && ChargeState.isKnown(state) && pvW < 5000 && abs(iBat) < 200,
            check = "Batterie " + formatGerman(vBat, 2) + " V",
        )
    }

    /** Batteriemonitor SmartShunt/BMV (Typ 0x02), mindestens 15 Byte. */
    fun battery(b: ByteArray, smoothing: CurrentSmoothing?, nowMs: Long): DeviceReadout {
        val v = signed(bits(b, 16, 16), 16) / 100.0
        val alarm = bits(b, 32, 16)
        val aux = bits(b, 48, 16)
        val auxMode = bits(b, 64, 2).toInt()
        val iRaw = bits(b, 66, 22)
        val cRaw = bits(b, 88, 20)
        val socRaw = bits(b, 108, 10)
        val i: Double? = if (iRaw == 0x1FFFFFL) null else signed(iRaw, 22) / 1000.0
        val soc: Double? = if (socRaw == 0x3FFL) null else socRaw / 10.0
        val consumed: Double? = if (cRaw == 0xFFFFFL) null else -cRaw / 10.0
        val usable: Double? = soc?.let { max(0.0, min(USABLE_PERCENT, USABLE_PERCENT - (100 - it))) }

        val metrics = mutableListOf<Metric>()
        metrics += Metric("Ladezustand", soc?.let { formatGerman(it, 1) } ?: "–", if (soc == null) "" else "%")
        metrics += Metric("Batterie", formatGerman(v, 2), "V")
        if (i != null) {
            metrics += Metric("Strom", plusSign(i) + formatGerman(i, 2), "A")
            metrics += Metric("Leistung", plusSign(i) + formatGerman(i * v, 0), "W")
        }
        if (consumed != null) {
            // Rest = Nennkapazität minus Verbrauch (negativ gemeldet), begrenzt auf 0 bis Nennkapazität.
            val rest = max(0.0, min(BATTERY_AH.toDouble(), BATTERY_AH + consumed))
            metrics += Metric("Rest von $BATTERY_AH Ah", formatGerman(rest, 1), "Ah")
            metrics += Metric("Verbraucht", formatGerman(consumed, 1), "Ah")
        }
        if (usable != null) metrics += Metric("Rest nutzbar", formatGerman(usable, 1), "%", usableLevel(usable))

        var drain: Double? = i?.let { max(0.0, -it) }
        if (drain != null && smoothing != null) drain = smoothing.update(drain, nowMs)
        metrics += remainingTime(drain, usable)

        if (aux != 0xFFFFL) {
            when (auxMode) {
                0 -> metrics += Metric("Starterbatterie", formatGerman(signed(aux, 16) / 100.0, 2), "V")
                1 -> metrics += Metric("Mittelpunkt", formatGerman(aux / 100.0, 2), "V")
                2 -> metrics += Metric("Temperatur", formatGerman(aux / 100.0 - 273.15, 1), "°C")
            }
        }

        val stateText: String
        var stateLevel: Level
        if (i == null || abs(i) < 0.05) {
            stateText = "Ruhe"
            stateLevel = Level.NONE
        } else if (i > 0) {
            stateText = "Lädt"
            stateLevel = Level.OK
        } else {
            stateText = "Entlädt"
            stateLevel = Level.WARN
        }
        if (soc != null && soc < 20) stateLevel = Level.BAD

        return DeviceReadout(
            stateText = stateText,
            stateLevel = stateLevel,
            alarm = if (alarm != 0L) "Alarm aktiv (Code $alarm)" else "",
            metrics = metrics,
            plausible = v > 5 && v < 70 && (soc == null || soc <= 100) && (i == null || abs(i) < 1000),
            check = "Batterie " + formatGerman(v, 2) + " V" +
                (soc?.let { ", " + formatGerman(it, 0) + " %" } ?: ""),
        )
    }

    private fun remainingTime(drain: Double?, usable: Double?): Metric {
        val label = "Restlaufzeit"
        if (drain == null || usable == null) return Metric(label, "–", "")
        if (drain < 0.05) return Metric(label, "∞", "")
        val minutes = (usable / 100 * BATTERY_AH / drain * 60).roundToLong()
        if (minutes >= 60_000) return Metric(label, "> 999", "h")
        val hours = floor(minutes / 60.0).toLong()
        return Metric(label, "$hours:" + (minutes % 60).toString().padStart(2, '0'), "h")
    }

    /** AC-Ladegerät Blue Smart (Typ 0x08), mindestens 13 Byte. */
    fun charger(b: ByteArray): DeviceReadout {
        val state = bits(b, 0, 8).toInt()
        val error = bits(b, 8, 8).toInt()
        val outputs = (0 until 3).map { k ->
            val vRaw = bits(b, 16 + k * 24, 13)
            val iRaw = bits(b, 29 + k * 24, 11)
            (if (vRaw == 0x1FFFL) null else vRaw / 100.0) to (if (iRaw == 0x7FFL) null else iRaw / 10.0)
        }
        val tRaw = bits(b, 88, 7)
        val acRaw = bits(b, 95, 9)
        val (stateText, stateLevel) = ChargeState.of(state)
        val metrics = mutableListOf<Metric>()
        outputs.forEachIndexed { index, (volt, amps) ->
            val suffix = if (index == 0) "" else " ${index + 1}"
            if (volt != null) metrics += Metric("Batterie$suffix", formatGerman(volt, 2), "V")
            if (amps != null) metrics += Metric("Ladestrom$suffix", formatGerman(amps, 1), "A")
        }
        val (v1, i1) = outputs[0]
        if (v1 != null && i1 != null) metrics += Metric("Leistung", formatGerman(v1 * i1, 0), "W")
        if (tRaw != 0x7FL) metrics += Metric("Temperatur", formatGerman(tRaw - 40.0, 0), "°C")
        if (acRaw != 0x1FFL) metrics += Metric("Netzstrom", formatGerman(acRaw / 10.0, 1), "A")
        return DeviceReadout(
            stateText = stateText,
            stateLevel = stateLevel,
            alarm = if (error != 0) "Fehlercode $error" else "",
            metrics = metrics,
            plausible = (v1 == null || (v1 > 5 && v1 < 70)) && ChargeState.isKnown(state),
            check = if (v1 == null) stateText else "Batterie " + formatGerman(v1, 2) + " V",
        )
    }

    private fun plusSign(value: Double): String = if (value > 0) "+" else ""

    /** Bits von unten (LSB zuerst). Bits jenseits der Daten zählen als 0. */
    private fun bits(data: ByteArray, offset: Int, count: Int): Long {
        var value = 0L
        for (n in 0 until count) {
            val position = offset + n
            val index = position shr 3
            if (index < data.size) {
                value = value or (((data[index].toInt() shr (position and 7)) and 1).toLong() shl n)
            }
        }
        return value
    }

    private fun signed(value: Long, width: Int): Long =
        if (value >= 1L shl (width - 1)) value - (1L shl width) else value
}
