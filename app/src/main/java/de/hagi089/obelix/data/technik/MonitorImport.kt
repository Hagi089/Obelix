package de.hagi089.obelix.data.technik

import de.hagi089.obelix.data.power.VictronInstantReadout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Import der Datei `obelix-config.json` aus dem Victron-Monitor (DOKUMENTATION.md des Monitors, Abschnitt 7):
 * `{ "keys": {BLE-Name: Schlüssel}, "names": {BLE-Name: Kachelname} }`. Die PIN des Steckers ist dort nicht enthalten.
 *
 * Regeln wie `importConfig` im Monitor: Namen 1 bis 60 Zeichen, nie `__proto__`; Schlüssel mit `cleanKey` gesäubert
 * (genau 32 Hex-Zeichen), sonst als ungültig gemeldet; Kachelnamen höchstens 40 Zeichen (gekürzt).
 *
 * Zusammenführen (Annahme des Entwicklers): Ein Gerät mit gleichem BLE-Namen wird aktualisiert (Schlüssel, Kachelname),
 * ID, Art, PIN und MAC bleiben. Ein Name mit Schlüssel wird ein Victron-Gerät; ein Name nur in `names` wird als
 * Lithium-Akku bzw. Stecker angelegt, wenn der Name passt (Erkennung wie im Monitor), sonst übersprungen.
 * Nichts wird gelöscht.
 */
object MonitorImport {

    const val MAX_FILE_BYTES = 20_000

    sealed interface Result {
        data class Ok(
            val devices: List<TechnikDevice>,
            val added: Int,
            val updated: Int,
            /** Namen mit ungültigem Schlüssel (nicht 32 Hex-Zeichen). */
            val invalidKeys: List<String>,
            /** Namen ohne Schlüssel, deren Geräteart nicht erkennbar ist. */
            val skipped: List<String>,
        ) : Result

        data object NotJson : Result
        data object UnknownFormat : Result

        /** Nach dem Zusammenführen wären es mehr als [TechnikLimits.MAX_DEVICES] Geräte. */
        data object TooManyDevices : Result
    }

    fun merge(text: String, existing: List<TechnikDevice>, newId: () -> String = { newDeviceId() }): Result {
        val root = runCatching { Json.parseToJsonElement(text) }.getOrElse { return Result.NotJson }
        if (root !is JsonObject) return Result.UnknownFormat
        val keys = root["keys"] as? JsonObject ?: JsonObject(emptyMap())
        val names = root["names"] as? JsonObject ?: JsonObject(emptyMap())
        if (keys.isEmpty() && names.isEmpty()) return Result.UnknownFormat

        val result = existing.toMutableList()
        var added = 0
        var updated = 0
        val invalid = mutableListOf<String>()
        val skipped = mutableListOf<String>()

        fun labelFor(name: String): String? =
            (names[name] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.take(TechnikLimits.MAX_LABEL)?.takeIf { it.isNotEmpty() }

        for ((name, value) in keys) {
            if (!validName(name)) continue
            val raw = (value as? JsonPrimitive)?.takeIf { it.isString }?.content
            val key = VictronInstantReadout.cleanKey(raw)
            if (key == null) {
                invalid += name
                continue
            }
            val index = result.indexOfFirst { it.bleName == name }
            if (index >= 0) {
                val old = result[index]
                // Ein Name mit Schlüssel ist ein Victron-Gerät; PIN gibt es dort nicht.
                result[index] = old.copy(kind = DeviceKind.VICTRON, key = key, pin = null, label = labelFor(name) ?: old.label)
                updated++
            } else {
                result += TechnikDevice(newId(), name, labelFor(name) ?: name.take(TechnikLimits.MAX_LABEL), DeviceKind.VICTRON, key = key)
                added++
            }
        }
        for (name in names.keys) {
            if (!validName(name) || name in keys) continue
            val label = labelFor(name) ?: continue
            val index = result.indexOfFirst { it.bleName == name }
            if (index >= 0) {
                if (result[index].label != label) {
                    result[index] = result[index].copy(label = label)
                    updated++
                }
                continue
            }
            val kind = DeviceNames.kindOf(name)
            if (kind == null) {
                skipped += name
                continue
            }
            result += TechnikDevice(newId(), name, label, kind)
            added++
        }
        if (result.size > TechnikLimits.MAX_DEVICES) return Result.TooManyDevices
        return Result.Ok(result, added, updated, invalid, skipped)
    }

    private fun validName(name: String) = name.isNotEmpty() && name.length <= TechnikLimits.MAX_BLE_NAME && name != "__proto__" && name.isNotBlank()
}
