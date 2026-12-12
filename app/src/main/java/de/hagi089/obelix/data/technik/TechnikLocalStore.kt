package de.hagi089.obelix.data.technik

import java.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Woher die lokal gespeicherte Konfiguration stammt. */
enum class ConfigSource { SERVER, FILE }

/** Lokaler Stand: Konfiguration, Herkunft und Zeitpunkt der Ablage auf diesem Gerät. */
data class LocalTechnik(val config: TechnikConfig, val source: ConfigSource, val savedAtMillis: Long)

/** Ver- und Entschlüsselung mit einem Schlüssel, der das Gerät nie verlässt (Android: Keystore). */
interface SecretBox {
    fun encrypt(plain: ByteArray): ByteArray
    fun decrypt(sealed: ByteArray): ByteArray

    /** Löscht den Schlüssel (danach ist alles damit Verschlüsselte unlesbar). */
    fun destroy()
}

/** Einfache Text-Ablage (Android: eigene SharedPreferences-Datei). */
interface TextStore {
    fun read(name: String): String?
    fun write(name: String, value: String?)
}

/**
 * Lokale Ablage der Gerätekonfiguration (Technik-Plan: „Auf dem Gerät werden die Schlüssel verschlüsselt abgelegt“).
 * Gespeichert wird nur verschlüsselt ([SecretBox]); im Klartext stehen weder Schlüssel noch PIN auf dem Gerät.
 *
 * Damit funktioniert Thread 3 auch ohne Netz im Wohnmobil: Gelesen wird von hier, nicht aus Firestore.
 * Lässt sich der Inhalt nicht entschlüsseln (z. B. Keystore-Schlüssel nach einer Wiederherstellung weg), wird er
 * verworfen; die nächste Synchronisierung legt ihn neu an.
 */
class TechnikLocalStore(
    private val box: SecretBox,
    private val store: TextStore,
    private val now: () -> Long = System::currentTimeMillis,
) {

    private val _current = MutableStateFlow(readOrNull())
    val current: StateFlow<LocalTechnik?> = _current.asStateFlow()

    fun save(config: TechnikConfig, source: ConfigSource) {
        val savedAt = now()
        val sealed = box.encrypt(TechnikJson.encode(config).toByteArray(Charsets.UTF_8))
        store.write(KEY_DATA, Base64.getEncoder().encodeToString(sealed))
        store.write(KEY_META, "${source.name}|$savedAt")
        _current.value = LocalTechnik(config, source, savedAt)
    }

    /** Beim Abmelden: Inhalt und Schlüssel löschen. */
    fun clear() {
        store.write(KEY_DATA, null)
        store.write(KEY_META, null)
        runCatching { box.destroy() }
        _current.value = null
    }

    private fun readOrNull(): LocalTechnik? {
        val data = store.read(KEY_DATA) ?: return null
        val meta = store.read(KEY_META)?.split('|')
        val source = meta?.getOrNull(0)?.let { name -> ConfigSource.entries.firstOrNull { it.name == name } }
        val savedAt = meta?.getOrNull(1)?.toLongOrNull()
        val config = runCatching {
            TechnikJson.decode(String(box.decrypt(Base64.getDecoder().decode(data)), Charsets.UTF_8))
        }.getOrNull()
        if (config == null || source == null || savedAt == null) {
            store.write(KEY_DATA, null)
            store.write(KEY_META, null)
            return null
        }
        return LocalTechnik(config, source, savedAt)
    }

    private companion object {
        const val KEY_DATA = "config"
        const val KEY_META = "meta"
    }
}
