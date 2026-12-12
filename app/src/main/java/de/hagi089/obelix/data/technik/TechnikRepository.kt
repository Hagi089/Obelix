package de.hagi089.obelix.data.technik

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import de.hagi089.obelix.core.error.AppException
import de.hagi089.obelix.core.util.await
import de.hagi089.obelix.core.util.repositoryCall

/** Sammlung und Dokument der Gerätekonfiguration (Namen wie in firebase/firestore.rules). */
const val TECHNIK_COLLECTION = "technik"
const val TECHNIK_CONFIG_DOC = "config"

/**
 * Zentrale Gerätekonfiguration in Firestore (`technik/config`). Lesen dürfen alle Benutzer, schreiben nur der ADMIN
 * (Regeln). Ein einziges Dokument mit der Liste `devices`, damit alle Geräte immer zusammen gelesen und geschrieben werden.
 */
interface TechnikRepository {
    /** Frisch vom Server; `null`, wenn der ADMIN noch nichts eingerichtet hat. */
    suspend fun load(): Result<TechnikConfig?>

    /**
     * Liest die Liste in einer Transaktion, wendet [transform] an und schreibt das Ergebnis (nur ADMIN). [transform]
     * kann mehrfach laufen (Firestore wiederholt Transaktionen bei Konflikten) und muss deshalb ohne Nebenwirkung sein;
     * wirft es eine [AppException], wird nichts geschrieben.
     */
    suspend fun update(adminUid: String, transform: (List<TechnikDevice>) -> List<TechnikDevice>): Result<List<TechnikDevice>>
}

class FirestoreTechnikRepository(private val db: FirebaseFirestore) : TechnikRepository {

    private val doc get() = db.collection(TECHNIK_COLLECTION).document(TECHNIK_CONFIG_DOC)

    override suspend fun load(): Result<TechnikConfig?> = repositoryCall {
        val snapshot = doc.get(Source.SERVER).await()
        if (!snapshot.exists()) null else TechnikConfig(snapshot.devices(), snapshot.getTimestamp(FIELD_UPDATED_AT)?.toDate()?.time)
    }

    override suspend fun update(
        adminUid: String,
        transform: (List<TechnikDevice>) -> List<TechnikDevice>,
    ): Result<List<TechnikDevice>> = repositoryCall {
        db.runTransaction(
            Transaction.Function<List<TechnikDevice>> { tx ->
                val current = tx.get(doc).let { if (it.exists()) it.devices() else emptyList() }
                val next = transform(current)
                require(TechnikValidator.isValid(next)) { "Ungültige Gerätekonfiguration" }
                tx.set(
                    doc,
                    mapOf(
                        FIELD_DEVICES to next.map(::toMap),
                        FIELD_UPDATED_AT to FieldValue.serverTimestamp(),
                        FIELD_UPDATED_BY to adminUid,
                    ),
                )
                next
            },
        ).await()
    }

    companion object {
        const val FIELD_DEVICES = "devices"
        const val FIELD_UPDATED_AT = "updatedAt"
        const val FIELD_UPDATED_BY = "updatedBy"

        /** Schreibform eines Geräts (nur gesetzte optionale Felder, passend zu `technikDeviceAt` in den Regeln). */
        fun toMap(d: TechnikDevice): Map<String, Any> = buildMap {
            put("id", d.id)
            put("bleName", d.bleName)
            put("label", d.label)
            put("kind", d.kind.name)
            d.key?.let { put("key", it) }
            d.pin?.let { put("pin", it) }
            d.address?.let { put("address", it) }
        }

        /** Leseform; ungültige Einträge werden ausgelassen (die Regeln prüfen nur den Aufbau, die Formate prüft [TechnikValidator]). */
        fun fromMap(raw: Any?): TechnikDevice? {
            val m = raw as? Map<*, *> ?: return null
            fun s(name: String) = m[name] as? String
            val device = TechnikDevice(
                id = s("id") ?: return null,
                bleName = s("bleName") ?: return null,
                label = s("label") ?: return null,
                kind = DeviceKind.from(s("kind")) ?: return null,
                key = s("key"),
                pin = s("pin"),
                address = s("address"),
            )
            return device.takeIf { TechnikValidator.problems(it).isEmpty() }
        }

        private fun DocumentSnapshot.devices(): List<TechnikDevice> =
            (get(FIELD_DEVICES) as? List<*>).orEmpty().mapNotNull(::fromMap)
    }
}
