package de.hagi089.obelix.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import de.hagi089.obelix.R
import de.hagi089.obelix.ui.theme.ObelixIcons
import kotlin.reflect.KClass
import kotlinx.serialization.Serializable

// Typsichere Routen (Navigation Compose)
@Serializable data object DashboardRoute
@Serializable data object CalendarRoute
@Serializable data object TechnikRoute
@Serializable data object FinanceRoute
@Serializable data object TasksRoute
@Serializable data object CampsitesRoute
@Serializable data object DocumentsRoute
@Serializable data class DocumentFormRoute(val documentId: String? = null)
@Serializable data class DocumentViewRoute(val fileId: String, val name: String, val contentType: String, val sizeBytes: Long)
@Serializable data object SettingsRoute

/** „Mehr“ (Version 32): Liste mit Aufgaben, Stellplätzen, Dokumenten und Einstellungen. */
@Serializable data object MoreRoute

/** Formular für eine Buchung; bookingId = null legt eine neue an. */
@Serializable data class BookingFormRoute(val bookingId: String? = null)

/** Formular eines Kalendereintrags; entryId = null legt einen neuen an. */
@Serializable data class CalendarFormRoute(val entryId: String? = null)

/** Formular einer Auffälligkeit; repairId = null legt eine neue an. */
@Serializable data class RepairFormRoute(val repairId: String? = null)

/**
 * Formular eines Stellplatzes. Neu: [position] trägt die ermittelte Position (Text, siehe GeoFormat.encode), campsiteId = null.
 * Bearbeiten: campsiteId gesetzt. Die Position ist bewusst ein Text, damit keine Null-Zahlen als Navigationsargument nötig sind.
 */
@Serializable data class CampsiteFormRoute(val campsiteId: String? = null, val position: String? = null)

/** Liste der geplanten Ausgaben (aus dem Finanzbereich). */
@Serializable data object PlannedListRoute

/** Formular einer geplanten Ausgabe; plannedId = null legt eine neue an. */
@Serializable data class PlannedFormRoute(val plannedId: String? = null)

/** Anzeige eines Belegs (aus dem Buchungsformular). Die Angaben der Datei stehen in der Route. */
@Serializable data class ReceiptRoute(val fileId: String, val name: String, val contentType: String, val sizeBytes: Long)

/** Detailansicht eines Technik-Geräts (Version 31). */
@Serializable data class TechnikDetailRoute(val deviceId: String)

/** „Gerät hinzufügen – Suche in der Nähe“ (Version 31, nur ADMIN legt an). */
@Serializable data object TechnikNearbyRoute

/** Einmaliger Excel-Import (nur ADMIN, aus den Einstellungen). */
@Serializable data object ImportRoute

/**
 * Die Hauptbereiche der Navigationsleiste, Design A (Version 32): Start, Kalender, Technik, Finanzen, Mehr.
 * Aufgaben, Stellplätze, Dokumente und Einstellungen liegen unter „Mehr“ (siehe [MORE_ROUTES]).
 * Bis Version 31 waren es sieben Symbole ohne Beschriftung (Aufgaben, Stellplätze, Dokumente direkt in der Leiste).
 */
enum class TopLevelDestination(
    val route: Any,
    val icon: () -> ImageVector,
    @param:StringRes val labelRes: Int,
) {
    DASHBOARD(DashboardRoute, { ObelixIcons.Start }, R.string.nav_start),
    CALENDAR(CalendarRoute, { ObelixIcons.Calendar }, R.string.nav_calendar),
    TECHNIK(TechnikRoute, { ObelixIcons.Technik }, R.string.nav_technik),
    FINANCE(FinanceRoute, { ObelixIcons.Finance }, R.string.nav_finance),
    MORE(MoreRoute, { ObelixIcons.More }, R.string.nav_more),
}

/**
 * Bildschirme, die zu „Mehr“ gehören: In der Leiste ist dann „Mehr“ markiert, und erneutes Tippen auf „Mehr“
 * führt zur Liste zurück. Formulare der Bereiche zählen dazu.
 */
val MORE_ROUTES: Set<KClass<*>> = setOf(
    MoreRoute::class,
    TasksRoute::class,
    RepairFormRoute::class,
    CampsitesRoute::class,
    CampsiteFormRoute::class,
    DocumentsRoute::class,
    DocumentFormRoute::class,
    DocumentViewRoute::class,
    SettingsRoute::class,
    ImportRoute::class,
)
