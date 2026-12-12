package de.hagi089.obelix.data.technik

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Konfiguration als JSON: Inhalt der lokalen (verschlüsselten) Ablage und – verschlüsselt – der Konfigurationsdatei.
 * Das Lesen ist streng: Ein ungültiges Gerät macht die ganze Konfiguration ungültig (lieber eine klare Meldung als
 * eine halb übernommene Liste).
 */
object TechnikJson {

    const val FORMAT = "obelix-technik-config"
    const val VERSION = 1

    private val json = Json { prettyPrint = false }

    fun encode(config: TechnikConfig): String {
        val devices = config.devices.map { d ->
            JsonObject(
                buildMap {
                    put("id", JsonPrimitive(d.id))
                    put("bleName", JsonPrimitive(d.bleName))
                    put("label", JsonPrimitive(d.label))
                    put("kind", JsonPrimitive(d.kind.name))
                    d.key?.let { put("key", JsonPrimitive(it)) }
                    d.pin?.let { put("pin", JsonPrimitive(it)) }
                    d.address?.let { put("address", JsonPrimitive(it)) }
                },
            )
        }
        val root = buildMap<String, JsonElement> {
            put("format", JsonPrimitive(FORMAT))
            put("v", JsonPrimitive(VERSION))
            put("devices", JsonArray(devices))
            put("updatedAt", config.updatedAtMillis?.let { JsonPrimitive(it) } ?: JsonNull)
        }
        return json.encodeToString(JsonObject.serializer(), JsonObject(root))
    }

    /** null, wenn der Text keine gültige Konfiguration ist. */
    fun decode(text: String): TechnikConfig? {
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return null
        if (root.string("format") != FORMAT) return null
        if ((root["v"] as? JsonPrimitive)?.longOrNull != VERSION.toLong()) return null
        val array = root["devices"] as? JsonArray ?: return null
        val devices = array.map { element ->
            val o = element as? JsonObject ?: return null
            TechnikDevice(
                id = o.string("id") ?: return null,
                bleName = o.string("bleName") ?: return null,
                label = o.string("label") ?: return null,
                kind = DeviceKind.from(o.string("kind")) ?: return null,
                key = o.string("key"),
                pin = o.string("pin"),
                address = o.string("address"),
            )
        }
        if (!TechnikValidator.isValid(devices)) return null
        val updatedAt = (root["updatedAt"] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.longOrNull
        return TechnikConfig(devices, updatedAt)
    }

    private fun JsonObject.string(name: String): String? =
        (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
}
