package de.hagi089.obelix.data.dashboard

import de.hagi089.obelix.data.notifications.CHANGE_COLLECTIONS
import de.hagi089.obelix.data.notifications.Stamp

/**
 * Ein Eintrag mit seinen Audit-Feldern und einer kurzen Bezeichnung für die Dashboard-Karte „Letzte Änderungen“
 * (Version 35). [title] ist je Sammlung das sprechendste Feld (Beschreibung, Titel, Name, Ziel); kann fehlen.
 */
data class RecentRecord(
    val collection: String,
    val id: String,
    val title: String?,
    val createdAt: Stamp?,
    val createdBy: String?,
    val updatedAt: Stamp?,
    val updatedBy: String?,
)

/** Art der letzten Änderung eines Eintrags. */
enum class RecentAction { CREATED, UPDATED }

/** Eine Zeile der Karte: wer hat wann welchen Eintrag angelegt bzw. zuletzt geändert. */
data class RecentChange(
    val collection: String,
    val id: String,
    val title: String?,
    val uid: String?,
    val action: RecentAction,
    val at: Stamp,
)

/** Lädt je Sammlung die zuletzt angelegten und zuletzt geänderten Einträge (nur lesen, keine Regeländerung). */
interface RecentChangesSource {
    suspend fun loadLatest(perCollection: Int): Result<List<RecentRecord>>
}

/**
 * Reine Logik der Karte „Letzte Änderungen“ (Version 35, Wunsch des Benutzers): je Eintrag **eine** Zeile mit der
 * jüngsten Aktion (geändert, wenn `updatedAt` gesetzt ist, sonst angelegt), alle Benutzer einschließlich des eigenen,
 * neueste zuerst, höchstens [limit]. Gelöschte Einträge hinterlassen keine Spur und erscheinen nicht.
 */
object RecentChanges {
    const val LIMIT = 5

    fun latest(records: List<RecentRecord>, limit: Int = LIMIT): List<RecentChange> =
        records
            .filter { it.collection in CHANGE_COLLECTIONS }
            .distinctBy { it.collection to it.id }
            .mapNotNull { r ->
                when {
                    r.updatedAt != null -> RecentChange(r.collection, r.id, r.title, r.updatedBy, RecentAction.UPDATED, r.updatedAt)
                    r.createdAt != null -> RecentChange(r.collection, r.id, r.title, r.createdBy, RecentAction.CREATED, r.createdAt)
                    else -> null
                }
            }
            .sortedWith(compareByDescending<RecentChange> { it.at }.thenBy { it.collection }.thenBy { it.id })
            .take(limit)
}
