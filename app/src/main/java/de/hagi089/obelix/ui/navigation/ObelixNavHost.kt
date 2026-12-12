package de.hagi089.obelix.ui.navigation

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import de.hagi089.obelix.AppContainer
import de.hagi089.obelix.R
import de.hagi089.obelix.data.calendar.CALENDAR_COLLECTION
import de.hagi089.obelix.data.campsites.CAMPSITES_COLLECTION
import de.hagi089.obelix.data.dashboard.RecentChange
import de.hagi089.obelix.data.documents.DOCUMENTS_COLLECTION
import de.hagi089.obelix.data.finance.BOOKINGS_COLLECTION
import de.hagi089.obelix.data.finance.PLANNED_COLLECTION
import de.hagi089.obelix.data.repairs.REPAIRS_COLLECTION
import de.hagi089.obelix.data.auth.AuthUser
import de.hagi089.obelix.data.files.FileRef
import de.hagi089.obelix.data.notifications.ChangeArea
import de.hagi089.obelix.ui.calendar.CalendarFormScreen
import de.hagi089.obelix.ui.calendar.CalendarFormViewModel
import de.hagi089.obelix.ui.calendar.CalendarScreen
import de.hagi089.obelix.ui.calendar.CalendarViewModel
import de.hagi089.obelix.ui.dashboard.DashboardScreen
import de.hagi089.obelix.ui.dashboard.DashboardViewModel
import de.hagi089.obelix.ui.screens.SettingsScreen
import de.hagi089.obelix.ui.finance.BookingFormScreen
import de.hagi089.obelix.ui.finance.BookingFormViewModel
import de.hagi089.obelix.ui.finance.FinanceScreen
import de.hagi089.obelix.ui.finance.FinanceViewModel
import de.hagi089.obelix.ui.documents.DocumentFormScreen
import de.hagi089.obelix.ui.documents.DocumentFormViewModel
import de.hagi089.obelix.ui.documents.DocumentListScreen
import de.hagi089.obelix.ui.documents.DocumentListViewModel
import de.hagi089.obelix.ui.finance.ReceiptScreen
import de.hagi089.obelix.ui.finance.ReceiptViewModel
import de.hagi089.obelix.ui.importing.ImportScreen
import de.hagi089.obelix.ui.importing.ImportViewModel
import de.hagi089.obelix.ui.planned.PlannedFormScreen
import de.hagi089.obelix.ui.planned.PlannedFormViewModel
import de.hagi089.obelix.ui.planned.PlannedListScreen
import de.hagi089.obelix.ui.planned.PlannedListViewModel
import de.hagi089.obelix.data.campsites.GeoFormat
import de.hagi089.obelix.ui.campsites.CampsiteFormScreen
import de.hagi089.obelix.ui.campsites.CampsiteFormViewModel
import de.hagi089.obelix.ui.campsites.CampsiteListScreen
import de.hagi089.obelix.ui.campsites.CampsiteListViewModel
import de.hagi089.obelix.ui.repairs.RepairFormScreen
import de.hagi089.obelix.ui.repairs.RepairFormViewModel
import de.hagi089.obelix.ui.repairs.RepairListScreen
import de.hagi089.obelix.ui.repairs.RepairListViewModel
import de.hagi089.obelix.ui.settings.CategoriesViewModel
import de.hagi089.obelix.ui.settings.BackupViewModel
import de.hagi089.obelix.ui.settings.SettingsViewModel
import de.hagi089.obelix.ui.settings.TechnikViewModel
import de.hagi089.obelix.ui.technik.TechnikDetailScreen
import de.hagi089.obelix.ui.technik.TechnikLiveViewModel
import de.hagi089.obelix.ui.technik.TechnikNearbyScreen
import de.hagi089.obelix.ui.technik.TechnikScreen
import de.hagi089.obelix.ui.dashboard.DashboardPowerViewModel
import de.hagi089.obelix.ui.more.MoreItem
import de.hagi089.obelix.ui.more.MoreScreen

@Composable
fun ObelixNavHost(
    navController: NavHostController,
    user: AuthUser,
    container: AppContainer,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    openArea: ChangeArea? = null,
    onAreaOpened: () -> Unit = {},
    isAdmin: Boolean = false,
    /** Version 33: Name für die Begrüßung auf „Start“. */
    userName: String? = null,
) {
    NavHost(
        navController = navController,
        startDestination = DashboardRoute,
        modifier = modifier,
    ) {
        composable<DashboardRoute> {
            val dashboardViewModel: DashboardViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        DashboardViewModel(
                            finance = container.financeRepository,
                            calendar = container.calendarRepository,
                            repairs = container.repairRepository,
                            planned = container.plannedExpenseRepository,
                            campsites = container.campsiteRepository,
                            users = container.userRepository,
                            recent = container.recentChangesSource,
                        )
                    }
                },
            )
            // Version 32: Strom-Karte; gescannt wird, solange das Dashboard sichtbar ist und Geräte eingerichtet sind.
            val powerViewModel: DashboardPowerViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { DashboardPowerViewModel(container.technikLiveController, container.technikLocalStore.current) }
                },
            )
            DashboardScreen(
                viewModel = dashboardViewModel,
                power = powerViewModel,
                userName = userName,
                onOpenCalendar = { navController.navigateToTopLevel(TopLevelDestination.CALENDAR) },
                onOpenTechnik = { navController.navigateToTopLevel(TopLevelDestination.TECHNIK) },
                onOpenFinance = { navController.navigateToTopLevel(TopLevelDestination.FINANCE) },
                onOpenPlanned = { navController.navigate(PlannedListRoute) },
                onOpenRepairs = { navController.navigateToMoreItem(TasksRoute) },
                // Version 33: Zeile der Karte „Aufgaben“ öffnet das Formular; Zurück führt zur Liste „Aufgaben“.
                onOpenRepair = { id ->
                    navController.navigateToMoreItem(TasksRoute)
                    navController.navigate(RepairFormRoute(repairId = id))
                },
                onOpenCampsites = { navController.navigateToMoreItem(CampsitesRoute) },
                // Version 35: Zeile der Karte „Letzte Änderungen“ öffnet genau diesen Eintrag (Zurück → Bereich).
                onOpenRecent = { change -> navController.openRecent(change) },
            )
        }
        composable<MoreRoute> {
            MoreScreen(
                onOpen = { item ->
                    val route: Any = when (item) {
                        MoreItem.TASKS -> TasksRoute
                        MoreItem.CAMPSITES -> CampsitesRoute
                        MoreItem.DOCUMENTS -> DocumentsRoute
                        MoreItem.SETTINGS -> SettingsRoute
                    }
                    navController.navigate(route) { launchSingleTop = true }
                },
            )
        }
        composable<CalendarRoute> {
            val calendarViewModel: CalendarViewModel = viewModel(
                factory = viewModelFactory { initializer { CalendarViewModel(container.calendarRepository, container.userRepository) } },
            )
            CalendarScreen(
                viewModel = calendarViewModel,
                onAdd = { navController.navigate(CalendarFormRoute()) },
                onOpen = { id -> navController.navigate(CalendarFormRoute(entryId = id)) },
            )
        }
        composable<CalendarFormRoute> { entry ->
            val route = entry.toRoute<CalendarFormRoute>()
            val calendarFormViewModel: CalendarFormViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        CalendarFormViewModel(
                            entryId = route.entryId,
                            uid = user.uid,
                            calendar = container.calendarRepository,
                            users = container.userRepository,
                        )
                    }
                },
            )
            CalendarFormScreen(viewModel = calendarFormViewModel, onFinished = { navController.navigateUp() })
        }
        composable<TechnikRoute> {
            val liveViewModel: TechnikLiveViewModel = viewModel(
                factory = viewModelFactory { initializer { TechnikLiveViewModel(container.technikLiveController) } },
            )
            TechnikScreen(
                viewModel = liveViewModel,
                isAdmin = isAdmin,
                onOpen = { id -> navController.navigate(TechnikDetailRoute(id)) },
                onAdd = { navController.navigate(TechnikNearbyRoute) },
            )
        }
        composable<TechnikDetailRoute> { entry ->
            val route = entry.toRoute<TechnikDetailRoute>()
            val liveViewModel: TechnikLiveViewModel = viewModel(
                factory = viewModelFactory { initializer { TechnikLiveViewModel(container.technikLiveController) } },
            )
            TechnikDetailScreen(viewModel = liveViewModel, deviceId = route.deviceId)
        }
        composable<TechnikNearbyRoute> {
            val liveViewModel: TechnikLiveViewModel = viewModel(
                factory = viewModelFactory { initializer { TechnikLiveViewModel(container.technikLiveController) } },
            )
            val technikViewModel: TechnikViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        TechnikViewModel(container.technikRepository, container.technikLocalStore, container.technikConfigSync, user.uid)
                    }
                },
            )
            TechnikNearbyScreen(live = liveViewModel, settings = technikViewModel, isAdmin = isAdmin)
        }
        composable<FinanceRoute> {
            val financeViewModel: FinanceViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { FinanceViewModel(container.financeRepository, container.categoryRepository, container.userRepository) }
                },
            )
            FinanceScreen(
                viewModel = financeViewModel,
                onAdd = { navController.navigate(BookingFormRoute()) },
                onOpen = { id -> navController.navigate(BookingFormRoute(bookingId = id)) },
                onOpenPlanned = { navController.navigate(PlannedListRoute) },
            )
        }
        composable<PlannedListRoute> {
            val plannedListViewModel: PlannedListViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { PlannedListViewModel(container.plannedExpenseRepository, container.userRepository) }
                },
            )
            PlannedListScreen(
                viewModel = plannedListViewModel,
                onAdd = { navController.navigate(PlannedFormRoute()) },
                onOpen = { id -> navController.navigate(PlannedFormRoute(plannedId = id)) },
            )
        }
        composable<PlannedFormRoute> { entry ->
            val route = entry.toRoute<PlannedFormRoute>()
            val plannedFormViewModel: PlannedFormViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        PlannedFormViewModel(
                            plannedId = route.plannedId,
                            uid = user.uid,
                            planned = container.plannedExpenseRepository,
                            finance = container.financeRepository,
                            categories = container.categoryRepository,
                            users = container.userRepository,
                        )
                    }
                },
            )
            PlannedFormScreen(
                viewModel = plannedFormViewModel,
                onFinished = { navController.navigateUp() },
                onOpenBooking = { id -> navController.navigate(BookingFormRoute(bookingId = id)) },
            )
        }
        composable<BookingFormRoute> { entry ->
            val route = entry.toRoute<BookingFormRoute>()
            val formViewModel: BookingFormViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        BookingFormViewModel(
                            bookingId = route.bookingId,
                            uid = user.uid,
                            finance = container.financeRepository,
                            categories = container.categoryRepository,
                            users = container.userRepository,
                            fileReader = container.localFileReader,
                        )
                    }
                },
            )
            BookingFormScreen(
                viewModel = formViewModel,
                onFinished = { navController.navigateUp() },
                onViewReceipt = { ref ->
                    navController.navigate(ReceiptRoute(ref.fileId, ref.name, ref.contentType, ref.sizeBytes))
                },
            )
        }
        composable<ReceiptRoute> { entry ->
            val route = entry.toRoute<ReceiptRoute>()
            val ref = FileRef(route.fileId, route.name, route.contentType, route.sizeBytes)
            val receiptViewModel: ReceiptViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { ReceiptViewModel(ref, container.fileStore, container.receiptCache) }
                },
            )
            ReceiptScreen(viewModel = receiptViewModel, ref = ref)
        }
        composable<ImportRoute> {
            val importViewModel: ImportViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        ImportViewModel(user.uid, container.financeRepository, container.categoryRepository, container.userRepository)
                    }
                },
            )
            ImportScreen(viewModel = importViewModel)
        }
        composable<TasksRoute> {
            val repairListViewModel: RepairListViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { RepairListViewModel(container.repairRepository, container.userRepository) }
                },
            )
            RepairListScreen(
                viewModel = repairListViewModel,
                onAdd = { navController.navigate(RepairFormRoute()) },
                onOpen = { id -> navController.navigate(RepairFormRoute(repairId = id)) },
            )
        }
        composable<RepairFormRoute> { entry ->
            val route = entry.toRoute<RepairFormRoute>()
            val repairFormViewModel: RepairFormViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { RepairFormViewModel(repairId = route.repairId, uid = user.uid, repairs = container.repairRepository) }
                },
            )
            RepairFormScreen(viewModel = repairFormViewModel, onFinished = { navController.navigateUp() })
        }
        composable<CampsitesRoute> {
            val campsiteListViewModel: CampsiteListViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        CampsiteListViewModel(container.campsiteRepository, container.userRepository, container.locationProvider)
                    }
                },
            )
            CampsiteListScreen(
                viewModel = campsiteListViewModel,
                onLocated = { position -> navController.navigate(CampsiteFormRoute(position = GeoFormat.encode(position))) },
                onOpen = { id -> navController.navigate(CampsiteFormRoute(campsiteId = id)) },
            )
        }
        composable<CampsiteFormRoute> { entry ->
            val route = entry.toRoute<CampsiteFormRoute>()
            val campsiteFormViewModel: CampsiteFormViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        CampsiteFormViewModel(
                            campsiteId = route.campsiteId,
                            initialPosition = GeoFormat.decode(route.position),
                            uid = user.uid,
                            campsites = container.campsiteRepository,
                            fileReader = container.localFileReader,
                        )
                    }
                },
            )
            CampsiteFormScreen(
                viewModel = campsiteFormViewModel,
                newCaptureUri = container.photoCameraCache::newCaptureUri,
                onFinished = { navController.navigateUp() },
            )
        }
        composable<DocumentsRoute> {
            val documentListViewModel: DocumentListViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { DocumentListViewModel(container.documentRepository, container.userRepository) }
                },
            )
            DocumentListScreen(
                viewModel = documentListViewModel,
                onAdd = { navController.navigate(DocumentFormRoute()) },
                onOpen = { id -> navController.navigate(DocumentFormRoute(documentId = id)) },
                // Version 33 (Mockup): „Öffnen“ zeigt die Datei direkt, wie „Öffnen“ im Formular.
                onView = { file -> navController.navigate(DocumentViewRoute(file.fileId, file.name, file.contentType, file.sizeBytes)) },
            )
        }
        composable<DocumentFormRoute> { entry ->
            val route = entry.toRoute<DocumentFormRoute>()
            val documentFormViewModel: DocumentFormViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        DocumentFormViewModel(
                            documentId = route.documentId,
                            uid = user.uid,
                            documents = container.documentRepository,
                            fileReader = container.localFileReader,
                        )
                    }
                },
            )
            DocumentFormScreen(
                viewModel = documentFormViewModel,
                onFinished = { navController.navigateUp() },
                onOpenFile = { ref ->
                    navController.navigate(DocumentViewRoute(ref.fileId, ref.name, ref.contentType, ref.sizeBytes))
                },
            )
        }
        composable<DocumentViewRoute> { entry ->
            val route = entry.toRoute<DocumentViewRoute>()
            val ref = FileRef(route.fileId, route.name, route.contentType, route.sizeBytes)
            val documentViewModel: ReceiptViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { ReceiptViewModel(ref, container.fileStore, container.receiptCache) }
                },
            )
            ReceiptScreen(
                viewModel = documentViewModel,
                ref = ref,
                loadingRes = R.string.document_loading,
                imageDescriptionRes = R.string.document_image_description,
                pdfInfoRes = R.string.document_pdf_info,
            )
        }
        composable<SettingsRoute> {
            val settingsViewModel: SettingsViewModel = viewModel(
                factory = viewModelFactory { initializer { SettingsViewModel(container.userRepository, user.uid) } },
            )
            val categoriesViewModel: CategoriesViewModel = viewModel(
                factory = viewModelFactory { initializer { CategoriesViewModel(container.categoryRepository, user.uid) } },
            )
            val backupViewModel: BackupViewModel = viewModel(
                factory = viewModelFactory { initializer { BackupViewModel(container.backupRepository) } },
            )
            val technikViewModel: TechnikViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        TechnikViewModel(container.technikRepository, container.technikLocalStore, container.technikConfigSync, user.uid)
                    }
                },
            )
            val chosenDark by container.themePreference.darkMode.collectAsStateWithLifecycle()
            val isDark = chosenDark ?: isSystemInDarkTheme()
            val notificationsEnabled by container.changeNotificationPreference.enabled.collectAsStateWithLifecycle()
            SettingsScreen(
                viewModel = settingsViewModel,
                categoriesViewModel = categoriesViewModel,
                backupViewModel = backupViewModel,
                technikViewModel = technikViewModel,
                user = user,
                onSignOut = onSignOut,
                onOpenImport = { navController.navigate(ImportRoute) },
                isDark = isDark,
                onToggleTheme = { container.themePreference.setDarkMode(!isDark) },
                notificationsEnabled = notificationsEnabled,
                onNotificationsChange = container.changeNotificationPreference::setEnabled,
                lastCheck = container.changeNotificationPreference::lastCheck,
            )
        }
    }

    // Version 26: Antippen einer Benachrichtigung öffnet den Bereich. Erst nach dem NavHost, damit der Graph gesetzt ist.
    LaunchedEffect(openArea) {
        val area = openArea ?: return@LaunchedEffect
        when (area) {
            ChangeArea.CALENDAR -> navController.navigateToTopLevel(TopLevelDestination.CALENDAR)
            ChangeArea.FINANCE -> navController.navigateToTopLevel(TopLevelDestination.FINANCE)
            // Version 32: Aufgaben, Stellplätze und Dokumente liegen unter „Mehr“.
            ChangeArea.TASKS -> navController.navigateToMoreItem(TasksRoute)
            ChangeArea.CAMPSITES -> navController.navigateToMoreItem(CampsitesRoute)
            ChangeArea.DOCUMENTS -> navController.navigateToMoreItem(DocumentsRoute)
        }
        onAreaOpened()
    }
}

/**
 * Öffnet einen Bereich unter „Mehr“ (Version 32): erst „Mehr“ als Hauptbereich, dann den Bereich darüber. So führt
 * der Zurück-Pfeil immer zur Liste „Mehr“, egal ob der Bereich aus dem Dashboard, einer Benachrichtigung oder „Mehr“ kam.
 */
fun NavHostController.navigateToMoreItem(route: Any) {
    navigateToTopLevel(TopLevelDestination.MORE)
    popBackStack(MoreRoute, inclusive = false)
    navigate(route) { launchSingleTop = true }
}

/**
 * Öffnet den Eintrag einer Zeile von „Letzte Änderungen“ (Version 35) in seinem Formular. Darunter liegt der Bereich,
 * sodass Zurück zur Liste führt (Kalender, Finanzen direkt; Aufgaben, Stellplätze, Dokumente unter „Mehr“).
 */
fun NavHostController.openRecent(change: RecentChange) {
    when (change.collection) {
        CALENDAR_COLLECTION -> {
            navigateToTopLevel(TopLevelDestination.CALENDAR)
            navigate(CalendarFormRoute(entryId = change.id))
        }
        BOOKINGS_COLLECTION -> {
            navigateToTopLevel(TopLevelDestination.FINANCE)
            navigate(BookingFormRoute(bookingId = change.id))
        }
        PLANNED_COLLECTION -> {
            navigateToTopLevel(TopLevelDestination.FINANCE)
            navigate(PlannedListRoute)
            navigate(PlannedFormRoute(plannedId = change.id))
        }
        REPAIRS_COLLECTION -> {
            navigateToMoreItem(TasksRoute)
            navigate(RepairFormRoute(repairId = change.id))
        }
        CAMPSITES_COLLECTION -> {
            navigateToMoreItem(CampsitesRoute)
            navigate(CampsiteFormRoute(campsiteId = change.id))
        }
        DOCUMENTS_COLLECTION -> {
            navigateToMoreItem(DocumentsRoute)
            navigate(DocumentFormRoute(documentId = change.id))
        }
    }
}

/** Wechselt zwischen Hauptbereichen, ohne den Back-Stack aufzublähen. */
fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
