package de.hagi089.obelix.data.technik.live

import de.hagi089.obelix.data.power.DeviceReadout
import de.hagi089.obelix.data.power.Metric

/**
 * Kurzfassung einer Geräteansicht für die Liste (Design A): großer Hauptwert, Zustandszeile und eine Detailzeile.
 * Die Detailansicht zeigt dagegen alle Werte wie der Monitor.
 */
data class TileSummary(val hero: Metric?, val stateLine: String, val detail: String?)

object TileSummaries {

    /** [big] = große Akku-Kachel (Zustand mit Leistung, Detail = Rest), sonst Zeile (Detail = Ertrag/Heute bzw. zweiter Wert). */
    fun of(readout: DeviceReadout, big: Boolean): TileSummary {
        val hero = readout.metrics.firstOrNull()
        val power = readout.metrics.firstOrNull { it.label == "Leistung" }?.takeIf { big && it !== hero }
        val stateLine = listOfNotNull(readout.stateText.takeIf { it.isNotBlank() }, power?.let(::valueText)).joinToString(" · ")
        val detail = if (big) {
            readout.metrics.firstOrNull { it.label == "Rest nutzbar" } ?: readout.metrics.firstOrNull { it.label.startsWith(REST_OF) }
        } else {
            readout.metrics.firstOrNull { it.label == "Ertrag heute" || it.label == "Heute" } ?: readout.metrics.getOrNull(1)
        }?.takeIf { it !== hero }
        return TileSummary(hero, stateLine, detail?.let(::describe))
    }

    /** „156,0 Ah von 200 Ah“ für „Rest von 200 Ah“, sonst „Bezeichnung Wert Einheit“. */
    fun describe(metric: Metric): String =
        if (metric.label.startsWith(REST_OF)) {
            valueText(metric) + " " + metric.label.removePrefix("Rest ")
        } else {
            metric.label + " " + valueText(metric)
        }

    fun valueText(metric: Metric): String = (metric.value + " " + metric.unit).trim()

    private const val REST_OF = "Rest von "
}
