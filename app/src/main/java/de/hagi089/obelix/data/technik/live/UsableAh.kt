package de.hagi089.obelix.data.technik.live

import de.hagi089.obelix.data.power.DeviceReadout
import de.hagi089.obelix.data.power.formatGerman

/**
 * Anzeige „Rest nutzbar“ beim AGM-Akku (Victron SmartShunt) in Ah statt in Prozent (Version 40, Wunsch des Benutzers):
 * „Rest nutzbar“ = „Rest von 200 Ah“ × 0,5 (beim AGM ist etwa die Hälfte nutzbar).
 *
 * Der Decoder in `data/power` bleibt bitgleich zum Victron-Monitor (Abgleichtest); umgerechnet wird erst hier.
 * Die Farbstufe (gelb/rot) bleibt die des Decoders. Ohne „Rest von …“ (Verbrauch nicht gemeldet) steht „–“.
 */
object UsableAh {
    const val LABEL = "Rest nutzbar"
    const val FACTOR = 0.5
    private const val REST_OF = "Rest von "

    fun apply(readout: DeviceReadout): DeviceReadout {
        val index = readout.metrics.indexOfFirst { it.label == LABEL }
        if (index < 0) return readout
        val restAh = readout.metrics.firstOrNull { it.label.startsWith(REST_OF) }?.value?.let(::parseGerman)
        val old = readout.metrics[index]
        val replaced = if (restAh == null) {
            old.copy(value = "–", unit = "")
        } else {
            old.copy(value = formatGerman(restAh * FACTOR, 1), unit = "Ah")
        }
        return readout.copy(metrics = readout.metrics.toMutableList().also { it[index] = replaced })
    }

    /** „1.234,5“ → 1234.5; null, wenn keine Zahl. */
    internal fun parseGerman(text: String): Double? = text.replace(".", "").replace(',', '.').toDoubleOrNull()
}
