package de.hagi089.obelix.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.annotation.StringRes
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import de.hagi089.obelix.ui.components.BottomNavEntry
import de.hagi089.obelix.ui.components.ObelixBottomBar
import de.hagi089.obelix.ui.components.ObelixTopBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
                    userName = profile.profile.displayName,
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

@Composable
private fun ObelixMainScaffold(
    user: AuthUser,
    userName: String?,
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
    // Markierung in der Leiste: Bildschirme unter „Mehr“ markieren „Mehr“.
    val inMore = currentDestination != null && MORE_ROUTES.any { currentDestination.hasRoute(it) }
    // Version 33 (Mockup): Hauptbereiche und Aufgaben, Stellplätze, Dokumente zeigen ihren Titel selbst (Seitenkopf);
    // oben steht dann die Marke mit Profilkreis. Übrige Unterbildschirme (Formulare, Einstellungen …) zeigen den Titel oben.
    val ownHeader = currentTopLevel != null || PAGE_HEADER_ROUTES.any { currentDestination?.hasRoute(it) == true }
    val showBack = currentDestination != null && currentTopLevel == null

    val goBack: () -> Unit = { navController.navigateUp() }
    val openSettings: () -> Unit = { navController.navigateToMoreItem(SettingsRoute) }

    LightSystemBarIcons()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ObelixTopBar(
                title = if (ownHeader) null else stringResource(subScreenTitle(currentDestination)),
                onBack = if (showBack) goBack else null,
                initial = userName?.trim()?.firstOrNull()?.uppercase(),
                onAvatar = if (ownHeader) openSettings else null,
            )
        },
        bottomBar = {
            val entries = TopLevelDestination.entries.map { destination ->
                BottomNavEntry(
                    icon = destination.icon(),
                    label = stringResource(destination.labelRes),
                    selected = currentDestination.isIn(destination) || (destination == TopLevelDestination.MORE && inMore),
                    onClick = {
                        if (destination == TopLevelDestination.MORE && inMore) {
                            // Erneutes Tippen auf „Mehr“ führt aus einem Bereich zurück zur Liste.
                            navController.popBackStack(MoreRoute, inclusive = false)
                        } else {
                            navController.navigateToTopLevel(destination)
                        }
                    },
                )
            }
            ObelixBottomBar(entries)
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
                userName = userName,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Bildschirme unter „Mehr“, die wie die Hauptbereiche einen eigenen Seitenkopf haben (Version 33). */
private val PAGE_HEADER_ROUTES = listOf(TasksRoute::class, CampsitesRoute::class, DocumentsRoute::class)

/** Titel der Unterbildschirme in der Kopfleiste. */
@StringRes
private fun subScreenTitle(destination: NavDestination?): Int = when {
    destination?.hasRoute(SettingsRoute::class) == true -> R.string.nav_settings
    destination?.hasRoute(BookingFormRoute::class) == true -> R.string.finance_form_title
    destination?.hasRoute(CalendarFormRoute::class) == true -> R.string.calendar_form_title
    destination?.hasRoute(RepairFormRoute::class) == true -> R.string.repair_form_title
    destination?.hasRoute(CampsiteFormRoute::class) == true -> R.string.campsite_form_title
    destination?.hasRoute(ReceiptRoute::class) == true -> R.string.receipt_title
    destination?.hasRoute(DocumentFormRoute::class) == true -> R.string.document_form_title
    destination?.hasRoute(DocumentViewRoute::class) == true -> R.string.document_title
    destination?.hasRoute(ImportRoute::class) == true -> R.string.import_title
    destination?.hasRoute(PlannedListRoute::class) == true -> R.string.planned_title
    destination?.hasRoute(PlannedFormRoute::class) == true -> R.string.planned_form_title
    destination?.hasRoute(TechnikDetailRoute::class) == true -> R.string.nav_technik
    destination?.hasRoute(TechnikNearbyRoute::class) == true -> R.string.nearby_title
    destination?.hasRoute(TasksRoute::class) == true -> R.string.nav_tasks
    destination?.hasRoute(CampsitesRoute::class) == true -> R.string.nav_campsites
    destination?.hasRoute(DocumentsRoute::class) == true -> R.string.nav_documents
    else -> R.string.app_name
}

/**
 * Kopf und Leiste sind in hell und dunkel dunkelblau: Symbole der Systemleisten deshalb immer hell. Beim Verlassen
 * des Hauptbereichs (Abmelden) gilt wieder die Einstellung aus `MainActivity` (passend zur Darstellung).
 */
@Composable
private fun LightSystemBarIcons() {
    val view = LocalView.current
    val background = MaterialTheme.colorScheme.background
    DisposableEffect(view, background) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            val light = background.luminance() > 0.5f
            controller?.isAppearanceLightStatusBars = light
            controller?.isAppearanceLightNavigationBars = light
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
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
