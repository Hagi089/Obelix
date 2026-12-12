package de.hagi089.obelix.data.power

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Deutsche Zahlendarstellung wie `toLocaleString('de-DE')` im Monitor: feste Nachkommastellen, Tausenderpunkt,
 * kaufmännisch gerundet auf dem exakten Binärwert. Einzige Abweichung: Es gibt kein „-0,0“.
 */
internal fun formatGerman(value: Double, decimals: Int): String {
    val rounded = BigDecimal(value).setScale(decimals, RoundingMode.HALF_UP)
    val pattern = if (decimals > 0) "#,##0." + "0".repeat(decimals) else "#,##0"
    return DecimalFormat(pattern, DecimalFormatSymbols(Locale.GERMANY)).format(rounded)
}
