package de.hagi089.obelix.ui.dashboard

import androidx.lifecycle.ViewModel
import de.hagi089.obelix.data.technik.LocalTechnik
import de.hagi089.obelix.data.technik.live.DashboardPower
import de.hagi089.obelix.data.technik.live.TechnikLiveSource
import de.hagi089.obelix.data.technik.live.TechnikLiveState
import kotlinx.coroutines.flow.StateFlow

/**
 * Strom-Karte des Dashboards (Version 32). Wie bei den Technik-Bildschirmen wird genau ein acquire/release an der
 * Quelle gehalten – aber nur, solange das Dashboard sichtbar ist und Geräte eingerichtet sind
 * ([DashboardPower.shouldScan]). Der Wechsel Dashboard ↔ Technik nutzt den Nachlauf des Controllers (5 s).
 */
class DashboardPowerViewModel(
    private val source: TechnikLiveSource,
    val config: StateFlow<LocalTechnik?>,
) : ViewModel() {

    val state: StateFlow<TechnikLiveState> = source.state

    private var visible = false
    private var holding = false
    private var deviceCount = count(config.value)

    fun onVisible() {
        visible = true
        deviceCount = count(config.value)
        update()
        if (holding) source.refresh()
    }

    fun onHidden() {
        visible = false
        update()
    }

    /** Die Gerätekonfiguration hat sich geändert (z. B. nach dem Abgleich mit dem Server). */
    fun onDeviceCount(count: Int) {
        deviceCount = count
        update()
    }

    private fun update() {
        val want = DashboardPower.shouldScan(visible, deviceCount)
        if (want && !holding) {
            holding = true
            source.acquire()
        } else if (!want && holding) {
            holding = false
            source.release()
        }
    }

    public override fun onCleared() = onHidden()

    companion object {
        fun count(local: LocalTechnik?): Int = local?.config?.devices?.size ?: 0
    }
}
