package de.hagi089.obelix.data.power

import kotlin.math.abs

/**
 * Zellspannungs-Wächter für LiFePO4, je einzelne Zelle:
 * - immer (unter Last und während der Erholung): rot unter 3,0 V
 * - in Ruhe (weniger als 0,5 A seit mindestens 5 Minuten): rot unter 3,2 V
 * Zum Zurückschalten braucht es 0,05 V mehr. Eine Instanz je Akku.
 */
class CellGuard {
    data class Result(val low: Boolean, val text: String)

    private var lastMs: Long? = null
    private var restSinceMs: Long? = null
    private var low = false

    fun check(basic: JbdBms.Basic, cells: List<Double>, nowMs: Long): Result {
        // Nach einer langen Funkpause beginnt die Ruhezeit neu.
        val previous = lastMs
        if (previous != null && nowMs - previous > STATE_GAP_MS) restSinceMs = null
        lastMs = nowMs
        if (abs(basic.ampere) < REST_CURRENT_A) {
            if (restSinceMs == null) restSinceMs = nowMs
        } else {
            restSinceMs = null
        }
        val rested = restSinceMs?.let { nowMs - it >= REST_DELAY_MS } ?: false
        // Nur plausible Werte der vorhandenen Zellen: Ein Lesefehler (0 V) soll keinen Alarm auslösen.
        val count = if (basic.cellCount > 0) basic.cellCount else cells.size
        val values = cells.take(count).filter { it >= 1 && it <= 5 }
        if (values.isEmpty()) return Result(false, "")
        val minimum = values.min()
        val limit = if (rested) MIN_REST else MIN_LOAD
        low = minimum < limit + if (low) HYSTERESIS else 0.0
        val text = if (!low) {
            ""
        } else {
            "Zellspannung zu niedrig: " + formatGerman(minimum, 3) + " V" +
                if (rested) {
                    " in Ruhe (Grenze " + formatGerman(MIN_REST, 1) + " V)"
                } else {
                    " (Grenze " + formatGerman(MIN_LOAD, 1) + " V)"
                }
        }
        return Result(low, text)
    }

    private companion object {
        const val MIN_LOAD = 3.0
        const val MIN_REST = 3.2
        const val HYSTERESIS = 0.05
        const val REST_CURRENT_A = 0.5
        const val REST_DELAY_MS = 300_000L
        const val STATE_GAP_MS = 120_000L
    }
}

