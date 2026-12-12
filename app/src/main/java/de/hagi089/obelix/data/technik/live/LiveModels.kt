package de.hagi089.obelix.data.technik.live

import de.hagi089.obelix.data.power.DeviceReadout
import de.hagi089.obelix.data.technik.DeviceKind

/**
 * Bereich „Technik“, Thread 3 (Version 31): Live-Werte der Strom-Geräte.
 *
 * Alles in diesem Paket ist reine Logik ohne Android: Zeit kommt immer als `nowMs`, Funk und GATT über die
 * Schnittstelle [GattPort]. Die Android-Anbindung liegt in `de.hagi089.obelix.bluetooth`.
 */

/** Zustand einer Kachel (die Oberfläche macht daraus Text). */
enum class LiveStatus {
    /** Suche läuft, Gerät noch nicht gesehen (die ersten [LiveTiming.SEARCH_MS]). */
    SEARCHING,

    /** Nach der Suchzeit nicht gesehen bzw. lange nichts mehr empfangen. */
    NOT_IN_RANGE,

    /** Gesehen bzw. verbunden, aber noch keine Messwerte. */
    WAITING,

    /** Messwerte nicht älter als [LiveTiming.STALE_MS]. */
    LIVE,

    /** Es gab Messwerte, sie sind aber älter als [LiveTiming.STALE_MS]. */
    STALE,

    /** Victron: kein gültiger Schlüssel hinterlegt. */
    KEY_MISSING,

    /** Victron: Schlüssel passt nicht zum Gerät (erstes Byte falsch). */
    KEY_MISMATCH,

    /** Victron: Gerätetyp wird nicht ausgewertet. */
    UNSUPPORTED,

    /** GATT: Verbindung wird aufgebaut. */
    CONNECTING,

    /** Akku: verbunden, aber seit [LiveTiming.NO_ANSWER_MS] keine Antwort (vermutlich LANGZEIT-App/iPad noch verbunden). */
    NO_ANSWER,

    /** GATT: Verbindung fehlgeschlagen (Verbindung belegt oder nicht in Reichweite); der Wächter versucht es weiter. */
    CONNECT_FAILED,

    /** Stecker: keine PIN hinterlegt. */
    PIN_MISSING,

    /** Stecker: PIN abgelehnt; kein weiterer Versuch, bis der ADMIN die PIN ändert. */
    PIN_REJECTED,
}

/** Farbe und Symbol einer Kachel wie im Monitor (`tileKind`): batt, lith, solar, plug, sock, dev. */
enum class TileKind { BATTERY, LITHIUM, SOLAR, CHARGER, SOCKET, DEVICE }

/**
 * Version 34 (Gerätefund): Art eines Victron-Geräts, **bevor** eine entschlüsselte Meldung den Typ liefert (z. B. nicht
 * in Reichweite). Bis Version 33 zeigte die Kachel dann das allgemeine Geräte-Symbol. Geschätzt wird nur aus Kachelname
 * und Bluetooth-Name; sobald Daten kommen, gilt der echte Typ. Ohne Treffer bleibt es beim allgemeinen Symbol.
 */
object TileKindGuess {
    private val CHARGER = listOf("ladeger", "charger", "ipc", "orion", "blue smart", "bluesmart", "phoenix smart")
    private val SOLAR = listOf("solar", "mppt")
    private val BATTERY = listOf("shunt", "bmv", "agm", "batter", "akku", "lifepo", "gel")

    fun fromNames(label: String, bleName: String): TileKind {
        val text = "$label $bleName".lowercase()
        return when {
            CHARGER.any { it in text } -> TileKind.CHARGER
            SOLAR.any { it in text } -> TileKind.SOLAR
            BATTERY.any { it in text } -> TileKind.BATTERY
            else -> TileKind.DEVICE
        }
    }
}

/** Ansicht eines eingerichteten Geräts. Enthält **keine** Schlüssel und keine PIN. */
data class DeviceLive(
    val id: String,
    val label: String,
    val kind: DeviceKind,
    val status: LiveStatus,
    val tileKind: TileKind,
    /** Letzte Messwerte (auch wenn veraltet); null, solange es keine gab. */
    val readout: DeviceReadout? = null,
    val lastDataMs: Long? = null,
    val rssi: Int? = null,
    /** Zuletzt gesehene MAC-Adresse (aus dem Scan oder der Konfiguration). */
    val address: String? = null,
    /** Akku: Zellspannungen in Volt. */
    val cells: List<Double> = emptyList(),
    /** Victron, [LiveStatus.KEY_MISMATCH]: Der Schlüssel muss mit diesem Byte beginnen. */
    val expectedKeyByte: Int? = null,
    /** Victron, [LiveStatus.UNSUPPORTED]: gemeldeter Typ. */
    val unsupportedType: Int? = null,
    /** Stecker: Diagnose-Text für die Detailansicht (Version 38); sonst null. */
    val diagnostics: String? = null,
)

/** Ein Gerät aus „Gerät hinzufügen – Suche in der Nähe“. */
data class NearbyDevice(
    val address: String,
    val name: String?,
    val rssi: Int?,
    val lastSeenMs: Long,
    /** Victron-Herstellerdaten (Company-ID 0x02E1) empfangen. */
    val victron: Boolean,
    /** Vermutete Geräteart: Victron über die Herstellerdaten, sonst am Namen; null = unbekannt. */
    val guessedKind: DeviceKind?,
    /** ID des eingerichteten Geräts, zu dem dieses passt (über MAC oder Bluetooth-Name); null = neu. */
    val configuredId: String?,
    /** true: passt über den Namen, die MAC-Adresse ist in der Konfiguration aber nicht (oder anders) hinterlegt. */
    val addressDiffers: Boolean,
)

/** Ob Bluetooth genutzt werden kann. */
enum class BluetoothAvailability {
    /** Gerät hat kein Bluetooth Low Energy. */
    NO_ADAPTER,

    /** Berechtigung fehlt (Android 12+: „Geräte in der Nähe“, darunter Standort). */
    NO_PERMISSION,

    /** Bluetooth ist ausgeschaltet. */
    OFF,

    /** Android 11 und älter: Scannen liefert nur mit eingeschaltetem Standort Ergebnisse. */
    LOCATION_OFF,

    /** Scannen ist fehlgeschlagen (Fehlercode des Systems). */
    SCAN_FAILED,

    READY,
}

/** Gesamtzustand für die Oberfläche. */
data class TechnikLiveState(
    val availability: BluetoothAvailability = BluetoothAvailability.READY,
    /** true, solange gescannt wird (Technik-Bereich offen und Bluetooth bereit). */
    val scanning: Boolean = false,
    val devices: List<DeviceLive> = emptyList(),
    val nearby: List<NearbyDevice> = emptyList(),
    /** Zeitpunkt dieses Stands (für „vor N s“). */
    val nowMs: Long = 0L,
    /** Fehlercode bei [BluetoothAvailability.SCAN_FAILED]. */
    val scanError: Int? = null,
)

/** Zeitgrenzen (wie im Monitor, siehe DOKUMENTATION.md Abschnitt 3/11 des Repos victron-monitor). */
object LiveTiming {
    /** Daten älter als 15 s gelten als veraltet (Monitor: Klasse `stale`). */
    const val STALE_MS = 15_000L

    /** So lange gilt ein noch nicht gesehenes Gerät als „wird gesucht“. */
    const val SEARCH_MS = 20_000L

    /** Gerät ohne Daten so lange nicht mehr gesehen → „nicht in Reichweite“. */
    const val GONE_MS = 60_000L

    /** Abfrage-Takt GATT (Monitor: alle 2 s). */
    const val POLL_MS = 2_000L

    /** Zweite Anfrage (Zellen bzw. Tagesverlauf) 700 ms nach der ersten, Jahresverlauf nach 1400 ms. */
    const val SECOND_REQUEST_MS = 700L
    const val THIRD_REQUEST_MS = 1_400L

    /** Stecker: Tages- und Jahresverlauf jede Minute. */
    const val SEM_HISTORY_MS = 60_000L

    /** Wächter: neu verbinden, wenn seit 30 s keine Daten kamen. */
    const val SILENT_MS = 30_000L

    /** Akku verbunden, aber nach 15 s keine Antwort → Hinweis „belegt?“. */
    const val NO_ANSWER_MS = 15_000L

    /** Wartezeit bis zum nächsten Versuch: 10 s, nach mehr als 3 Fehlschlägen 30 s. */
    const val RETRY_MS = 10_000L
    const val RETRY_SLOW_MS = 30_000L

    /** Verbindungsaufbau, der länger dauert, gilt als fehlgeschlagen (Android selbst bricht erst nach etwa 30 s ab). */
    const val CONNECT_TIMEOUT_MS = 20_000L

    /** Höchstzahl der Einträge in der Suche in der Nähe; ältere als [GONE_MS] fallen heraus. */
    const val MAX_NEARBY = 50
}

/** Ordnet eine Funkmeldung einem eingerichteten Gerät zu: zuerst über die MAC-Adresse, sonst über den Bluetooth-Namen. */
object DeviceMatcher {
    fun <T> match(items: List<T>, address: String?, name: String?, addressOf: (T) -> String?, nameOf: (T) -> String): T? {
        if (address != null) items.firstOrNull { addressOf(it)?.equals(address, ignoreCase = true) == true }?.let { return it }
        val clean = name?.trim().orEmpty()
        if (clean.isEmpty()) return null
        return items.firstOrNull { nameOf(it).trim() == clean }
    }
}

/**
 * Bluetooth-Bereitschaft aus den Einzelangaben (reine Regel, damit sie testbar ist).
 * [sdkInt] < 31 (Android 11 und älter): Scannen braucht Standortberechtigung **und** eingeschalteten Standort.
 */
fun bluetoothAvailability(hasAdapter: Boolean, permissionsGranted: Boolean, enabled: Boolean, sdkInt: Int, locationOn: Boolean): BluetoothAvailability = when {
    !hasAdapter -> BluetoothAvailability.NO_ADAPTER
    !permissionsGranted -> BluetoothAvailability.NO_PERMISSION
    !enabled -> BluetoothAvailability.OFF
    sdkInt < 31 && !locationOn -> BluetoothAvailability.LOCATION_OFF
    else -> BluetoothAvailability.READY
}

/** Quelle der Live-Werte (Android: `TechnikLiveController`). [acquire]/[release] steuern Scan und Verbindungen. */
interface TechnikLiveSource {
    val state: kotlinx.coroutines.flow.StateFlow<TechnikLiveState>
    fun acquire()
    fun release()
    fun refresh()
}
