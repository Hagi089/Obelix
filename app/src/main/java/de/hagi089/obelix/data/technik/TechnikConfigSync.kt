package de.hagi089.obelix.data.technik

/** Ergebnis eines Abgleichs mit dem Server. */
enum class SyncOutcome {
    /** Server-Konfiguration lokal gespeichert. */
    UPDATED,

    /** Der ADMIN hat noch nichts eingerichtet; die lokale Ablage bleibt unverändert (z. B. aus einer Datei). */
    NOTHING_ON_SERVER,

    /** Server nicht erreichbar oder Fehler; die lokale Ablage bleibt unverändert. */
    FAILED,
}

/**
 * Hauptweg der Verteilung (Technik-Plan): Nach der Anmeldung lädt jedes Gerät `technik/config` und legt es lokal
 * verschlüsselt ab. Benutzer müssen nichts tun.
 *
 * Vorrang (Annahme des Entwicklers): Gibt es eine Server-Konfiguration, gilt sie und ersetzt auch eine aus einer
 * Datei geladene. Ohne Server-Konfiguration bleibt die lokale Ablage, wie sie ist.
 */
class TechnikConfigSync(
    private val repository: TechnikRepository,
    private val store: TechnikLocalStore,
) {
    suspend fun refresh(): SyncOutcome {
        val config = repository.load().getOrElse { return SyncOutcome.FAILED } ?: return SyncOutcome.NOTHING_ON_SERVER
        return runCatching { store.save(config, ConfigSource.SERVER) }
            .fold(onSuccess = { SyncOutcome.UPDATED }, onFailure = { SyncOutcome.FAILED })
    }
}
