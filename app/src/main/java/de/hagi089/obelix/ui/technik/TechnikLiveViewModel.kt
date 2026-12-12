package de.hagi089.obelix.ui.technik

import androidx.lifecycle.ViewModel
import de.hagi089.obelix.data.technik.live.TechnikLiveSource
import de.hagi089.obelix.data.technik.live.TechnikLiveState
import kotlinx.coroutines.flow.StateFlow

/**
 * Technik-Bildschirme (Version 31). Der Bildschirm meldet „sichtbar“ ([onVisible]) und „nicht mehr sichtbar“
 * ([onHidden]); daraus wird genau ein acquire/release an der Quelle – auch wenn Android das ViewModel ohne
 * vorheriges onHidden abräumt.
 */
class TechnikLiveViewModel(private val source: TechnikLiveSource) : ViewModel() {

    val state: StateFlow<TechnikLiveState> = source.state

    private var holding = false

    fun onVisible() {
        if (!holding) {
            holding = true
            source.acquire()
        }
        source.refresh()
    }

    fun onHidden() {
        if (holding) {
            holding = false
            source.release()
        }
    }

    /** Nach einer erteilten Berechtigung oder eingeschaltetem Bluetooth sofort neu prüfen. */
    fun refresh() = source.refresh()

    public override fun onCleared() = onHidden()
}
