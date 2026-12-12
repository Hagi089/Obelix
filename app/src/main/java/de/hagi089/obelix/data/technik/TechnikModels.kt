package de.hagi089.obelix.data.technik

import de.hagi089.obelix.data.power.Sem6000
import de.hagi089.obelix.data.power.VictronInstantReadout

/**
 * Bereich „Technik“, Thread 2 (Version 30): Geräte und Schlüssel.
 *
 * Die Gerätekonfiguration steht zentral in Firestore (`technik/config`, schreiben nur ADMIN, lesen alle Benutzer) und
 * wird auf jedem Gerät verschlüsselt abgelegt (Android Keystore). Die Regeln (`firebase/firestore.rules`, `technikDeviceAt`)
 * prüfen nur den Aufbau und die Höchstzahl; die Formate prüft allein [TechnikValidator] (beim Schreiben und beim Lesen).
 */
enum class DeviceKind {
    /** Victron Instant Readout (SmartShunt, SmartSolar, Blue Smart): braucht einen Schlüssel. */
    VICTRON,

    /** JBD-BMS des Lithium-Akkus (GATT, nur lesen, kein Schlüssel). */
    BMS,

    /** Voltcraft SEM6000 Zwischenstecker (GATT, nur lesen, PIN optional). */
    SEM,
    ;

    companion object {
        fun from(value: String?): DeviceKind? = entries.firstOrNull { it.name == value }
    }
}

/**
 * Ein Gerät. [bleName] ist der Bluetooth-Name (wie im Monitor der Schlüssel der Zuordnung), [label] der Kachelname.
 * [key] gibt es nur bei [DeviceKind.VICTRON] (Pflicht), [pin] nur bei [DeviceKind.SEM] (optional).
 * [address] ist die MAC-Adresse (optional, für Thread 3: Android sieht sie zusätzlich zum Namen).
 */
data class TechnikDevice(
    val id: String,
    val bleName: String,
    val label: String,
    val kind: DeviceKind,
    val key: String? = null,
    val pin: String? = null,
    val address: String? = null,
)

/** Die ganze Konfiguration. [updatedAtMillis] = Stand auf dem Server (null, wenn unbekannt, z. B. aus einer Datei). */
data class TechnikConfig(
    val devices: List<TechnikDevice> = emptyList(),
    val updatedAtMillis: Long? = null,
)

/** Grenzen; [MAX_DEVICES] steht auch in den Regeln. */
object TechnikLimits {
    const val MAX_DEVICES = 12
    const val MAX_ID = 40
    const val MAX_BLE_NAME = 60
    const val MAX_LABEL = 40
    private val ID_PATTERN = Regex("^[a-z0-9-]+$")
    private val KEY_PATTERN = Regex("^[0-9a-f]{32}$")
    private val PIN_PATTERN = Regex("^[0-9]{4}$")
    private val ADDRESS_PATTERN = Regex("^([0-9A-F]{2}:){5}[0-9A-F]{2}$")

    fun validId(value: String) = value.length in 1..MAX_ID && ID_PATTERN.matches(value)
    fun validKey(value: String) = KEY_PATTERN.matches(value)
    fun validPin(value: String) = PIN_PATTERN.matches(value)
    fun validAddress(value: String) = ADDRESS_PATTERN.matches(value)
}

/** Fehler bei der Eingabe eines Geräts (für die Oberfläche). */
enum class DeviceProblem { ID, BLE_NAME, LABEL, KEY_MISSING, KEY_INVALID, KEY_NOT_ALLOWED, PIN_INVALID, PIN_NOT_ALLOWED, ADDRESS }

/** Problem der ganzen Liste. */
enum class ConfigProblem { TOO_MANY, DUPLICATE_ID, DUPLICATE_NAME }

object TechnikValidator {

    fun problems(d: TechnikDevice): Set<DeviceProblem> = buildSet {
        if (!TechnikLimits.validId(d.id)) add(DeviceProblem.ID)
        if (d.bleName.isBlank() || d.bleName.length > TechnikLimits.MAX_BLE_NAME) add(DeviceProblem.BLE_NAME)
        if (d.label.isBlank() || d.label.length > TechnikLimits.MAX_LABEL) add(DeviceProblem.LABEL)
        when {
            d.kind == DeviceKind.VICTRON && d.key == null -> add(DeviceProblem.KEY_MISSING)
            d.kind == DeviceKind.VICTRON && !TechnikLimits.validKey(d.key!!) -> add(DeviceProblem.KEY_INVALID)
            d.kind != DeviceKind.VICTRON && d.key != null -> add(DeviceProblem.KEY_NOT_ALLOWED)
        }
        when {
            d.pin == null -> Unit
            d.kind != DeviceKind.SEM -> add(DeviceProblem.PIN_NOT_ALLOWED)
            !TechnikLimits.validPin(d.pin) -> add(DeviceProblem.PIN_INVALID)
        }
        if (d.address != null && !TechnikLimits.validAddress(d.address)) add(DeviceProblem.ADDRESS)
    }

    fun problems(devices: List<TechnikDevice>): Set<ConfigProblem> = buildSet {
        if (devices.size > TechnikLimits.MAX_DEVICES) add(ConfigProblem.TOO_MANY)
        if (devices.map { it.id }.toSet().size != devices.size) add(ConfigProblem.DUPLICATE_ID)
        if (devices.map { it.bleName }.toSet().size != devices.size) add(ConfigProblem.DUPLICATE_NAME)
    }

    fun isValid(devices: List<TechnikDevice>): Boolean = problems(devices).isEmpty() && devices.all { problems(it).isEmpty() }

    /**
     * Bereinigt eine Eingabe aus dem Formular: Leerzeichen am Rand weg, Schlüssel wie im Monitor gesäubert (ungültig
     * bleibt als Text stehen, damit der Validator ihn meldet), PIN ohne Leerzeichen, MAC in Großbuchstaben, leere
     * optionale Felder = null.
     */
    fun normalize(d: TechnikDevice): TechnikDevice = d.copy(
        bleName = d.bleName.trim(),
        label = d.label.trim(),
        key = d.key?.trim()?.takeIf { it.isNotEmpty() }?.let { VictronInstantReadout.cleanKey(it) ?: it },
        pin = d.pin?.trim()?.takeIf { it.isNotEmpty() }?.let { Sem6000.cleanPin(it) ?: it },
        address = d.address?.trim()?.takeIf { it.isNotEmpty() }?.uppercase(),
    )
}

/**
 * Geräteart am Bluetooth-Namen erkennen (Port von `isBms`/`isSem` aus `app.js` des Monitors). Victron-Geräte haben
 * keine feste Namensform; sie werden über den Schlüssel bzw. die Herstellerdaten erkannt.
 */
object DeviceNames {
    private val BMS = Regex("^(DP\\d|SP\\d|xiaoxiang|JBD|LZ)", RegexOption.IGNORE_CASE)
    private val SEM = Regex("^(voltcraft|sem\\s?6)|230\\s?v", RegexOption.IGNORE_CASE)

    fun isBms(name: String?): Boolean = BMS.containsMatchIn(name.orEmpty())
    fun isSem(name: String?): Boolean = SEM.containsMatchIn(name.orEmpty())

    /** BMS vor SEM wie im Monitor; sonst null (unbekannt). */
    fun kindOf(name: String?): DeviceKind? = when {
        isBms(name) -> DeviceKind.BMS
        isSem(name) -> DeviceKind.SEM
        else -> null
    }
}

/** Neue Geräte-ID (klein, ohne Sonderzeichen außer „-“, passt zu [TechnikLimits.validId]). */
fun newDeviceId(random: () -> String = { java.util.UUID.randomUUID().toString() }): String = random().lowercase().take(TechnikLimits.MAX_ID)
