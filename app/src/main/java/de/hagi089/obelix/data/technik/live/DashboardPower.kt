package de.hagi089.obelix.data.technik.live

/**
 * Strom-Karte des Dashboards (Version 32, Design A): welche Geräte sie zeigt und wann gescannt wird.
 * Reine Logik ohne Android.
 */
object DashboardPower {

    /** Höchstens so viele Werte stehen in der Karte (Entwurf A: Lithium, AGM, Solar). */
    const val MAX_VALUES = 3

    /** Reihenfolge der Gerätearten in der Karte: Akkus zuerst, dann Solar, Ladegerät, Steckdose, unbekannt. */
    private val ORDER = listOf(TileKind.LITHIUM, TileKind.BATTERY, TileKind.SOLAR, TileKind.CHARGER, TileKind.SOCKET, TileKind.DEVICE)

    /** Die Geräte der Karte: nach [ORDER], innerhalb einer Art in der eingerichteten Reihenfolge, höchstens [MAX_VALUES]. */
    fun pick(devices: List<DeviceLive>): List<DeviceLive> =
        devices.sortedBy { ORDER.indexOf(it.tileKind) }.take(MAX_VALUES)

    /**
     * Gescannt wird nur, solange das Dashboard sichtbar ist **und** Geräte eingerichtet sind – ohne Geräte gäbe es
     * nichts zu zeigen, und der Scan kostete nur Akku.
     */
    fun shouldScan(visible: Boolean, deviceCount: Int): Boolean = visible && deviceCount > 0
}
