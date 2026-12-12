package de.hagi089.obelix.data.dashboard

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import de.hagi089.obelix.core.util.await
import de.hagi089.obelix.core.util.repositoryCall
import de.hagi089.obelix.data.calendar.CALENDAR_COLLECTION
import de.hagi089.obelix.data.campsites.CAMPSITES_COLLECTION
import de.hagi089.obelix.data.documents.DOCUMENTS_COLLECTION
import de.hagi089.obelix.data.finance.BOOKINGS_COLLECTION
import de.hagi089.obelix.data.finance.PLANNED_COLLECTION
import de.hagi089.obelix.data.notifications.CHANGE_COLLECTIONS
import de.hagi089.obelix.data.notifications.Stamp
import de.hagi089.obelix.data.repairs.REPAIRS_COLLECTION

/**
 * Je Sammlung zwei Abfragen „neueste zuerst“ (`createdAt` bzw. `updatedAt` absteigend, begrenzt). Ein einzelnes
 * Sortierfeld braucht keinen eigenen Index; die Regeln erlauben das Auflisten jedem freigeschalteten Benutzer
 * (wie bei den Benachrichtigungen). Es wird nur gelesen; Kosten je Öffnen höchstens 6 × 2 × [perCollection].
 */
class FirestoreRecentChangesSource(private val db: FirebaseFirestore) : RecentChangesSource {

    override suspend fun loadLatest(perCollection: Int): Result<List<RecentRecord>> = repositoryCall(TIMEOUT_MS) {
        val byKey = linkedMapOf<Pair<String, String>, RecentRecord>()
        CHANGE_COLLECTIONS.keys.forEach { collection ->
            listOf(CREATED_AT, UPDATED_AT).forEach { field ->
                db.collection(collection)
                    .orderBy(field, Query.Direction.DESCENDING)
                    .limit(perCollection.toLong())
                    .get(Source.SERVER)
                    .await()
                    .documents
                    .forEach { doc -> byKey[collection to doc.id] = doc.toRecord(collection) }
            }
        }
        byKey.values.toList()
    }

    private fun DocumentSnapshot.toRecord(collection: String) = RecentRecord(
        collection = collection,
        id = id,
        title = titleOf(collection)?.trim()?.takeIf { it.isNotEmpty() },
        createdAt = getTimestamp(CREATED_AT)?.let { Stamp(it.seconds, it.nanoseconds) },
        createdBy = getString("createdBy"),
        updatedAt = getTimestamp(UPDATED_AT)?.let { Stamp(it.seconds, it.nanoseconds) },
        updatedBy = getString("updatedBy"),
    )

    private fun DocumentSnapshot.titleOf(collection: String): String? = when (collection) {
        BOOKINGS_COLLECTION -> getString("description")
        PLANNED_COLLECTION, REPAIRS_COLLECTION -> getString("title")
        CAMPSITES_COLLECTION -> getString("name") ?: getString("comment")
        DOCUMENTS_COLLECTION -> getString("name")
        CALENDAR_COLLECTION -> getString("destination")
        else -> null
    }

    private companion object {
        const val CREATED_AT = "createdAt"
        const val UPDATED_AT = "updatedAt"
        const val TIMEOUT_MS = 30_000L
    }
}
