package de.hagi089.obelix.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import de.hagi089.obelix.AppContainer
import de.hagi089.obelix.R
import de.hagi089.obelix.data.auth.AuthUser
import de.hagi089.obelix.data.notifications.ChangeArea
import de.hagi089.obelix.ui.auth.AuthScreens
import de.hagi089.obelix.ui.auth.AuthViewModel
import de.hagi089.obelix.ui.components.OfflineBanner
import de.hagi089.obelix.ui.navigation.BookingFormRoute
import de.hagi089.obelix.ui.navigation.CalendarFormRoute
import de.hagi089.obelix.ui.navigation.ImportRoute
import de.hagi089.obelix.ui.navigation.ObelixNavHost
import de.hagi089.obelix.ui.navigation.PlannedFormRoute
import de.hagi089.obelix.ui.navigation.PlannedListRoute
import de.hagi089.obelix.ui.navigation.DocumentFormRoute
import de.hagi089.obelix.ui.navigation.DocumentViewRoute
import de.hagi089.obelix.ui.navigation.ReceiptRoute
import de.hagi089.obelix.ui.navigation.CampsiteFormRoute
import de.hagi089.obelix.ui.navigation.RepairFormRoute
import de.hagi089.obelix.ui.navigation.SettingsRoute
import de.hagi089.obelix.ui.navigation.TechnikDetailRoute
import de.hagi089.obelix.ui.navigation.TechnikNearbyRoute
import de.hagi089.obelix.ui.navigation.CampsitesRoute
import de.hagi089.obelix.ui.navigation.DocumentsRoute
import de.hagi089.obelix.ui.navigation.MORE_ROUTES
import de.hagi089.obelix.ui.navigation.MoreRoute
import de.hagi089.obelix.ui.navigation.TasksRoute
import de.hagi089.obelix.ui.navigation.navigateToMoreItem
import de.hagi089.obelix.ui.theme.ObelixIcons
import androidx.compose.ui.text.font.FontWeight
import de.hagi089.obelix.ui.navigation.TopLevelDestination
import de.hagi089.obelix.ui.navigation.navigateToTopLevel
import de.hagi089.obelix.ui.onboarding.AccessCodeScreen
import de.hagi089.obelix.ui.onboarding.AccessCodeViewModel
import de.hagi089.obelix.ui.notifications.ChangeNotificationSetup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ObelixApp(container: AppContainer, openArea: ChangeArea? = null, onAreaOpened: () -> Unit = {}) {
    if (!container.isFirebaseConfigured) {
        FirebaseMissingScreen()
        return
    }
    val isOnline by container.networkMonitor.isOnline.collectAsStateWithLifecycle(initialValue = true)
    val sessionViewModel: SessionViewModel = viewModel(
        factory = viewModelFactory { initializer { SessionViewModel(container.authRepository, container.userRepository) } },
    )
    val session by sessionViewModel.session.collectAsStateWithLifecycle()

    // Version 26: Nach dem Abmelden keine Hintergrundprüfung mehr; nach der nächsten Anmeldung beginnt sie neu.
    val signedOut = session == SessionState.SignedOut
    LaunchedEffect(signedOut) {
        if (signedOut) {
            container.changeCheckScheduler.cancel()
            container.changeNotificationPreference.clearAllWatermarks()
            // Version 30: Schlüssel und PIN der Technik-Geräte bleiben nicht auf dem Gerät eines Abgemeldeten.
            withContext(Dispatchers.IO) { container.technikLocalStore.clear() }
        }
    }

    when (val current = session) {
        SessionState.Loading -> LoadingScreen()
        SessionState.SignedOut -> {
            val authViewModel: AuthViewModel = viewModel(
                factory = viewModelFactory { initializer { AuthViewModel(container.authRepository, container.registrationHandoff) } },
            )
            AuthScreens(viewModel = authViewModel, isOnline = isOnline)
        }
        is SessionState.SignedIn -> when (val profile = current.profile) {
            ProfileState.Loading -> LoadingScreen()
            ProfileState.None -> {
                val codeViewModel: AccessCodeViewModel = viewModel(
                    key = "access-code-${current.user.uid}",
                    factory = viewModelFactory {
                        initializer {
                            AccessCodeViewModel(
                                container.userRepository,
                                container.authRepository,
                                container.registrationHandoff,
                                current.user.uid,
                            )
                        }
                    },
                )
                AccessCodeScreen(
                    viewModel = codeViewModel,
                    isOnline = isOnline,
                    onFinished = sessionViewModel::reloadProfile,
                    onSignOut = sessionViewModel::signOut,
                )
            }
            is ProfileState.Failed -> ProfileErrorScreen(
                error = profile.error,
                isOnline = isOnline,
                onRetry = sessionViewModel::reloadProfile,
                onSignOut = sessionViewModel::signOut,
            )
            is ProfileState.Ready -> {
                ChangeNotificationSetup(container, current.user.uid)
                // Version 30: Gerätekonfiguration nach der Anmeldung einmal vom Server holen und verschlüsselt ablegen.
                LaunchedEffect(current.user.uid) {
                    withContext(Dispatchers.IO) { container.technikConfigSync.refresh() }
                }
                ObelixMainScaffold(
                    user = current.user,
                    isAdmin = profile.profile.isAdmin,
                    container = container,
                    isOnline = isOnline,
                    onSignOut = sessionViewModel::signOut,
                    openArea = openArea,
                    onAreaOpened = onAreaOpened,
                )
            }
        }
    }
}

@Composable
private fun LoadingScreen() {
    Surface(modifier = Modifier.fillMaxSize()) {
        Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ObelixMainScaffold(
    user: AuthUser,
    isAdmin: Boolean,
    container: AppContainer,
    isOnline: Boolean,
    onSignOut: () -> Unit,
    openArea: ChangeArea?,
    onAreaOpened: () -> Unit,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val currentTopLevel = TopLevelDestination.entries.firstOrNull { currentDestination.isIn(it) }
    // Alles außer den Hauptbereichen (Einstellungen, Buchungs- und Kalenderformular, geplante Ausgaben, Import) ist ein Unterbildschirm mit Zurück-Pfeil.
    // Version 32: auch Aufgaben, Stellplätze und Dokumente (unter „Mehr“).
    val isSubScreen = currentDestination != null && currentTopLevel == null
    // Markierung in der Leiste: Bildschirme unter „Mehr“ markieren „Mehr“.
    val inMore = currentDestination != null && MORE_ROUTES.any { currentDestination.hasRoute(it) }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            TopLevelDestination.entries.forEach { destination ->
                val selected = currentDestination.isIn(destination) || (destination == TopLevelDestination.MORE && inMore)
                item(
                    selected = selected,
                    onClick = {
                        if (destination == TopLevelDestination.MORE && inMore) {
                            // Erneutes Tippen auf „Mehr“ führt aus einem Bereich zurück zur Liste.
                            navController.popBackStack(MoreRoute, inclusive = false)
                        } else {
                            navController.navigateToTopLevel(destination)
                        }
                    },
                    // Version 32 (Design A): fünf Einträge mit Beschriftung; das Symbol selbst bleibt für TalkBack ohne Beschreibung.
                    icon = { Icon(imageVector = destination.icon(), contentDescription = null) },
                    label = { Text(stringResource(destination.labelRes), maxLines = 1) },
                )
            }
        },
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        val titleRes = when {
                            currentDestination?.hasRoute(SettingsRoute::class) == true -> R.string.nav_settings
                            currentDestination?.hasRoute(BookingFormRoute::class) == true -> R.string.finance_form_title
                            currentDestination?.hasRoute(CalendarFormRoute::class) == true -> R.string.calendar_form_title
                            currentDestination?.hasRoute(RepairFormRoute::class) == true -> R.string.repair_form_title
                            currentDestination?.hasRoute(CampsiteFormRoute::class) == true -> R.string.campsite_form_title
                            currentDestination?.hasRoute(ReceiptRoute::class) == true -> R.string.receipt_title
                            currentDestination?.hasRoute(DocumentFormRoute::class) == true -> R.string.document_form_title
                            currentDestination?.hasRoute(DocumentViewRoute::class) == true -> R.string.document_title
                            currentDestination?.hasRoute(ImportRoute::class) == true -> R.string.import_title
                            currentDestination?.hasRoute(PlannedListRoute::class) == true -> R.string.planned_title
                            currentDestination?.hasRoute(PlannedFormRoute::class) == true -> R.string.planned_form_title
                            currentDestination?.hasRoute(TechnikDetailRoute::class) == true -> R.string.nav_technik
                            currentDestination?.hasRoute(TechnikNearbyRoute::class) == true -> R.string.nearby_title
                            currentDestination?.hasRoute(TasksRoute::class) == true -> R.string.nav_tasks
                            currentDestination?.hasRoute(CampsitesRoute::class) == true -> R.string.nav_campsites
                            currentDestination?.hasRoute(DocumentsRoute::class) == true -> R.string.nav_documents
                            currentTopLevel == TopLevelDestination.DASHBOARD -> R.string.app_name
                            currentTopLevel != null -> currentTopLevel.labelRes
                            else -> R.string.app_name
                        }
                        // Design A: Hauptbereiche mit großem, fettem Titel; Unterbildschirme normal.
                        if (isSubScreen) {
                            Text(stringResource(titleRes))
                        } else {
                            Text(stringResource(titleRes), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        }
                    },
                    navigationIcon = {
                        if (isSubScreen) {
                            IconButton(onClick = { navController.navigateUp() }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.action_back),
                                )
                            }
                        }
                    },
                    actions = {
                        // Design A: Zahnrad nur auf „Start“; sonst sind die Einstellungen unter „Mehr“.
                        if (currentTopLevel == TopLevelDestination.DASHBOARD) {
                            IconButton(onClick = { navController.navigateToMoreItem(SettingsRoute) }) {
                                Icon(
                                    imageVector = ObelixIcons.Settings,
                                    contentDescription = stringResource(R.string.action_open_settings),
                                )
                            }
                        }
                    },
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
            ) {
                if (!isOnline) OfflineBanner()
                ObelixNavHost(
                    navController = navController,
                    user = user,
                    container = container,
                    onSignOut = onSignOut,
                    openArea = openArea,
                    onAreaOpened = onAreaOpened,
                    isAdmin = isAdmin,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

private fun NavDestination?.isIn(destination: TopLevelDestination): Boolean =
    this?.hierarchy?.any { it.hasRoute(destination.route::class) } == true

/** Wird angezeigt, wenn der Build ohne google-services.json erstellt wurde. */
@Composable
private fun FirebaseMissingScreen() {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(imageVector = Icons.Filled.CloudOff, contentDescription = null)
            Text(
                text = stringResource(R.string.firebase_missing_title),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.firebase_missing_text),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}
