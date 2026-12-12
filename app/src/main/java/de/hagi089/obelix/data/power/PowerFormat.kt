package de.hagi089.obelix.data.power

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Deutsche Zahlendarstellung wie `toLocaleString('de-DE')` im Monitor: feste Nachkommastellen, Tausenderpunkt.
 * Gerundet wird wie im Browser auf der **kürzesten** Dezimaldarstellung der Zahl, halb auf (1.005 → „1,01“,
 * obwohl der Binärwert knapp darunter liegt). Einzige Abweichung vom Browser: Es gibt kein „-0,0“.
 */
internal fun formatGerman(value: Double, decimals: Int): String {
    val rounded = shortestDecimal(value).setScale(decimals, RoundingMode.HALF_UP)
    val pattern = if (decimals > 0) "#,##0." + "0".repeat(decimals) else "#,##0"
    return DecimalFormat(pattern, DecimalFormatSymbols(Locale.GERMANY)).format(rounded)
}

/** Kürzeste Dezimalzahl, die beim Einlesen wieder genau [value] ergibt (unabhängig von der Java-Version). */
private fun shortestDecimal(value: Double): BigDecimal {
    if (value == 0.0 || value.isNaN() || value.isInfinite()) return BigDecimal.ZERO
    val exact = BigDecimal(value)
    for (digits in 1..17) {
        val candidate = exact.round(MathContext(digits, RoundingMode.HALF_EVEN))
        if (candidate.toDouble() == value) return candidate
    }
    return exact
}
