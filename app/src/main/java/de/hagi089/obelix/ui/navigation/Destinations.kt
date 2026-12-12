package de.hagi089.obelix.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Euro
import androidx.compose.material.icons.filled.Place
import androidx.compose.ui.graphics.vector.ImageVector
import de.hagi089.obelix.R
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
 * Die Hauptbereiche der Navigationsleiste (Entscheidung vom 30.09.2026). Version 31: „Technik“ nach dem Kalender
 * (Reihenfolge wie Entwurf A); die Leiste mit „Mehr“ folgt in Thread 4 (Version 32).
 */
enum class TopLevelDestination(
    val route: Any,
    val icon: ImageVector,
    @param:StringRes val labelRes: Int,
) {
    DASHBOARD(DashboardRoute, Icons.Filled.Dashboard, R.string.nav_dashboard),
    CALENDAR(CalendarRoute, Icons.Filled.CalendarMonth, R.string.nav_calendar),
    TECHNIK(TechnikRoute, Icons.Filled.Bolt, R.string.nav_technik),
    FINANCE(FinanceRoute, Icons.Filled.Euro, R.string.nav_finance),
    TASKS(TasksRoute, Icons.Filled.Build, R.string.nav_tasks),
    CAMPSITES(CampsitesRoute, Icons.Filled.Place, R.string.nav_campsites),
    DOCUMENTS(DocumentsRoute, Icons.Filled.Description, R.string.nav_documents),
}
