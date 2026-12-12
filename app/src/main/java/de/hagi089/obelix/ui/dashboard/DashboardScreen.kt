package de.hagi089.obelix.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.rotate
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.hagi089.obelix.R
import de.hagi089.obelix.core.money.Money
import de.hagi089.obelix.data.calendar.CalendarEntry
import de.hagi089.obelix.data.calendar.PersonColor
import de.hagi089.obelix.data.planned.Priority
import de.hagi089.obelix.data.repairs.Repair
import de.hagi089.obelix.data.technik.live.BluetoothAvailability
import de.hagi089.obelix.data.technik.live.DashboardPower
import de.hagi089.obelix.data.technik.live.DeviceLive
import de.hagi089.obelix.data.technik.live.LiveStatus
import de.hagi089.obelix.data.technik.live.TechnikLiveState
import de.hagi089.obelix.data.technik.live.TileSummaries
import de.hagi089.obelix.ui.calendar.asColor
import de.hagi089.obelix.ui.calendar.periodText
import de.hagi089.obelix.ui.components.CardHead
import de.hagi089.obelix.ui.components.CheckMark
import de.hagi089.obelix.ui.components.DateBox
import de.hagi089.obelix.ui.components.DesignCard
import de.hagi089.obelix.ui.components.HeadChevron
import de.hagi089.obelix.ui.components.HeadTrailing
import de.hagi089.obelix.ui.components.HeroWelcome
import de.hagi089.obelix.ui.components.PrimaryButton
import de.hagi089.obelix.ui.components.RowLine
import de.hagi089.obelix.ui.components.SecondaryButton
import de.hagi089.obelix.ui.finance.formatDay
import de.hagi089.obelix.ui.planned.priorityLabel
import de.hagi089.obelix.ui.technik.KindIcon
import de.hagi089.obelix.ui.technik.levelColors
import de.hagi089.obelix.ui.technik.levelText
import de.hagi089.obelix.ui.theme.ObelixIcons
import de.hagi089.obelix.ui.theme.ObelixTheme
import de.hagi089.obelix.data.calendar.CALENDAR_COLLECTION
import de.hagi089.obelix.data.campsites.CAMPSITES_COLLECTION
import de.hagi089.obelix.data.dashboard.RecentAction
import de.hagi089.obelix.data.dashboard.RecentChange
import de.hagi089.obelix.data.documents.DOCUMENTS_COLLECTION
import de.hagi089.obelix.data.finance.BOOKINGS_COLLECTION
import de.hagi089.obelix.data.finance.PLANNED_COLLECTION
import de.hagi089.obelix.data.notifications.Stamp
import de.hagi089.obelix.data.repairs.REPAIRS_COLLECTION
import de.hagi089.obelix.ui.components.IconBox
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Start (Dashboard): Kalender, Finanzen, Aufgaben, Stellplätze, Technik und geplante Ausgaben aus den echten Daten
 * (Phase 11). Jede Karte öffnet ihren Bereich. Fehlende Daten werden nie als Null dargestellt: Eine nicht geladene
 * Quelle zeigt „Nicht geladen“.
 *
 * Version 33 (Mockup des Benutzers): Begrüßung mit Foto, Karten mit Kopf (Symbolfeld, Titel) und Knopf „Alle … →“,
 * Raster mit 1 Spalte am Handy, 2 ab 600 dp, 3 ab 1100 dp, Hintergrund oben dunkelblau mit Verlauf (360 dp) zu
 * Hellblau. Neu: die nächsten 3 Termine, Liste offener Aufgaben; Version 35: Karte „Letzte Änderungen“ statt Uhrzeit.
 */
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    power: DashboardPowerViewModel,
    userName: String?,
    onOpenCalendar: () -> Unit,
    onOpenTechnik: () -> Unit,
    onOpenFinance: () -> Unit,
    onOpenPlanned: () -> Unit,
    onOpenRepairs: () -> Unit,
    onOpenRepair: (String) -> Unit,
    onOpenCampsites: () -> Unit,
    onOpenRecent: (RecentChange) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Beim Öffnen und nach der Rückkehr aus einem Bereich oder der App neu vom Server laden.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    // Strom: Scan nur, solange das Dashboard sichtbar ist (und Geräte eingerichtet sind).
    val powerState by power.state.collectAsStateWithLifecycle()
    val local by power.config.collectAsStateWithLifecycle()
    val deviceCount = DashboardPowerViewModel.count(local)
    LaunchedEffect(deviceCount) { power.onDeviceCount(deviceCount) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { power.onVisible() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { power.onHidden() }

    val gradientEnd = with(LocalDensity.current) { 360.dp.toPx() }
    val background = Brush.verticalGradient(
        colors = listOf(ObelixTheme.extra.gradientTop, MaterialTheme.colorScheme.background),
        startY = 0f,
        endY = gradientEnd,
    )
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columns = when {
            maxWidth < 600.dp -> 1
            maxWidth < 1100.dp -> 2
            else -> 3
        }
        val sidePadding: Dp = if (maxWidth < 850.dp) 14.dp else 24.dp
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).background(background)) {
            HeroWelcome(name = userName)
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = sidePadding, end = sidePadding, top = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                state.error?.let { error ->
                    // Auf weißer Karte, damit die Meldung auf dem dunklen Verlauf lesbar bleibt.
                    DesignCard {
                        Text(
                            text = stringResource(error.messageRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                        )
                        if (!state.isLoading) PrimaryButton(text = stringResource(R.string.action_retry), onClick = viewModel::refresh)
                    }
                }
                val cells = listOf<GridCell>(
                    GridCell(1) { RecentCard(state, onOpenRecent, it) },
                    GridCell(1) { CalendarCard(state, onOpenCalendar, it) },
                    GridCell(1) { FinanceCard(state, onOpenFinance, it) },
                    GridCell(1) { TasksCard(state, onOpenRepairs, onOpenRepair, it) },
                    GridCell(1) { CampsitesCard(state, onOpenCampsites, it) },
                    GridCell(1) { PowerCard(powerState, deviceCount, onOpenTechnik, it) },
                    GridCell(if (columns == 3) 2 else 1) { PlannedCard(state, onOpenPlanned, it) },
                )
                CardGrid(columns = columns, cells = cells, gap = if (columns == 1) 12.dp else 18.dp)
            }
        }
    }
}

/** Eine Karte im Raster; [span] = Anzahl Spalten (Mockup `.card.wide` = 2 ab 1100 dp). */
private class GridCell(val span: Int, val content: @Composable (Modifier) -> Unit)

/** Einfaches Raster: Karten zeilenweise, gleiche Höhe je Zeile (wie CSS-Grid im Mockup). */
@Composable
private fun CardGrid(columns: Int, cells: List<GridCell>, gap: Dp) {
    if (columns == 1) {
        Column(verticalArrangement = Arrangement.spacedBy(gap)) { cells.forEach { it.content(Modifier.fillMaxWidth()) } }
        return
    }
    val rows = mutableListOf<MutableList<GridCell>>()
    var used = columns
    cells.forEach { cell ->
        val span = cell.span.coerceAtMost(columns)
        if (used + span > columns) {
            rows.add(mutableListOf())
            used = 0
        }
        rows.last().add(cell)
        used += span
    }
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        rows.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { cell ->
                    Box(modifier = Modifier.weight(cell.span.coerceAtMost(columns).toFloat()).fillMaxHeight()) {
                        cell.content(Modifier.fillMaxSize())
                    }
                }
                val free = columns - row.sumOf { it.span.coerceAtMost(columns) }
                if (free > 0) Spacer(modifier = Modifier.weight(free.toFloat()))
            }
        }
    }
}

private val TODAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d. MMM yyyy", Locale.GERMAN)
private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.GERMAN)
private val DAY_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm", Locale.GERMAN)
private val MONTH_SHORT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", Locale.GERMAN)

/**
 * Karte „Letzte Änderungen“ (Version 35, Wunsch des Benutzers; ersetzt die Uhrzeit der Karte „Heute“): die letzten
 * 5 angelegten oder geänderten Einträge aus Kalender, Finanzen, geplanten Ausgaben, Aufgaben, Stellplätzen und
 * Dokumenten, von allen Benutzern. Antippen einer Zeile öffnet genau diesen Eintrag. Seit Version 36 standardmäßig
 * zugeklappt (nur Kopf mit Datum und Pfeil), Antippen der Überschrift klappt sie auf bzw. zu.
 */
@Composable
private fun RecentCard(state: DashboardState, onOpen: (RecentChange) -> Unit, modifier: Modifier) {
    val changes = state.recentChanges
    // Version 36: beim Öffnen von Start zugeklappt; Tipp auf die Überschrift klappt auf und wieder zu.
    var expanded by rememberSaveable { mutableStateOf(false) }
    val stateText = stringResource(if (expanded) R.string.dashboard_recent_state_open else R.string.dashboard_recent_state_closed)
    val actionText = stringResource(if (expanded) R.string.dashboard_recent_action_close else R.string.dashboard_recent_action_open)
    DesignCard(modifier = modifier) {
        CardHead(
            icon = ObelixIcons.Clock,
            title = stringResource(R.string.dashboard_recent_title),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clickable(onClickLabel = actionText, role = Role.Button) { expanded = !expanded }
                .semantics { stateDescription = stateText },
        ) {
            HeadTrailing(state.today.format(TODAY_FORMAT))
            Icon(
                ObelixIcons.Chevron,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp).rotate(if (expanded) 90f else 0f),
            )
        }
        if (expanded) {
            when {
                changes == null -> Placeholder(hasError = state.recent.error != null, isLoading = state.isLoading)
                changes.isEmpty() -> Text(text = stringResource(R.string.dashboard_recent_none), style = MaterialTheme.typography.bodyLarge)
                else -> changes.forEach { change -> RecentRow(change, state, onClick = { onOpen(change) }) }
            }
        }
    }
}

@Composable
private fun RecentRow(change: RecentChange, state: DashboardState, onClick: () -> Unit) {
    val name = state.userName(change.uid) ?: stringResource(R.string.dashboard_recent_someone)
    val area = stringResource(recentAreaLabel(change.collection))
    val verb = stringResource(if (change.action == RecentAction.CREATED) R.string.dashboard_recent_created else R.string.dashboard_recent_updated)
    val text = change.title
        ?.let { stringResource(R.string.dashboard_recent_line, name, area, it, verb) }
        ?: stringResource(R.string.dashboard_recent_line_untitled, name, area, verb)
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconBox(recentAreaIcon(change.collection), size = 32)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                text = recentTime(change.at, state.today),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun recentAreaLabel(collection: String): Int = when (collection) {
    CALENDAR_COLLECTION -> R.string.nav_calendar
    BOOKINGS_COLLECTION -> R.string.nav_finance
    PLANNED_COLLECTION -> R.string.planned_title
    REPAIRS_COLLECTION -> R.string.nav_tasks
    CAMPSITES_COLLECTION -> R.string.nav_campsites
    else -> R.string.nav_documents
}

private fun recentAreaIcon(collection: String) = when (collection) {
    CALENDAR_COLLECTION -> ObelixIcons.Calendar
    BOOKINGS_COLLECTION -> ObelixIcons.Finance
    PLANNED_COLLECTION -> ObelixIcons.Cart
    REPAIRS_COLLECTION -> ObelixIcons.Tasks
    CAMPSITES_COLLECTION -> ObelixIcons.Campsites
    else -> ObelixIcons.Documents
}

/** „heute, 14:03“, „gestern, 09:15“ oder „10.12.2026, 18:40“ (Gerätezeitzone). */
@Composable
private fun recentTime(at: Stamp, today: LocalDate): String {
    val time = Instant.ofEpochSecond(at.seconds).atZone(ZoneId.systemDefault())
    val clock = time.format(TIME_FORMAT)
    return when (time.toLocalDate()) {
        today -> stringResource(R.string.dashboard_recent_today, clock)
        today.minusDays(1) -> stringResource(R.string.dashboard_recent_yesterday, clock)
        else -> time.format(DAY_TIME_FORMAT)
    }
}

/** Karte „Nächste Termine“: laufende Nutzung und die nächsten 3 Termine mit Datumskästchen und Personenfarbe. */
@Composable
private fun CalendarCard(state: DashboardState, onClick: () -> Unit, modifier: Modifier) {
    val current = state.currentEntries
    val next = state.nextEntries
    val colors = state.personColors
    DesignCard(modifier = modifier, onClick = onClick) {
        CardHead(icon = ObelixIcons.Calendar, title = stringResource(R.string.dashboard_next_entries)) { HeadChevron() }
        when {
            current == null || next == null -> Placeholder(hasError = state.calendar.error != null, isLoading = state.isLoading)
            current.isEmpty() && next.isEmpty() -> Text(
                text = stringResource(R.string.dashboard_calendar_none),
                style = MaterialTheme.typography.bodyLarge,
            )
            else -> {
                if (current.isNotEmpty()) {
                    SectionLabel(stringResource(R.string.calendar_current_title))
                    current.forEach { EventRow(it, colors?.get(it.personUid)) }
                    if (next.isNotEmpty()) SectionLabel(stringResource(R.string.dashboard_upcoming))
                }
                next.forEach { EventRow(it, colors?.get(it.personUid)) }
            }
        }
        Spacer(modifier = Modifier.weight(1f, fill = false))
        SecondaryButton(
            text = stringResource(R.string.dashboard_all_entries) + " →",
            contentDescription = stringResource(R.string.dashboard_all_entries),
            onClick = onClick,
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text = text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun EventRow(entry: CalendarEntry, color: PersonColor?) {
    val start = runCatching { LocalDate.parse(entry.startDate) }.getOrNull()
    val title = listOfNotNull(entry.personName, entry.destination?.takeIf { it.isNotBlank() }).joinToString(" – ")
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (start != null) DateBox(day = start.dayOfMonth.toString(), month = start.format(MONTH_SHORT))
        // Farbpunkt wie im Kalender; nur Zusatz, der Name steht immer daneben.
        if (color != null) Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color.asColor()))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                text = periodText(entry.startDate, entry.endDate),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FinanceCard(state: DashboardState, onClick: () -> Unit, modifier: Modifier) {
    val summary = state.financeSummary
    val expenses = state.expensesOfYearCents
    DesignCard(modifier = modifier, onClick = onClick) {
        CardHead(icon = ObelixIcons.Finance, title = stringResource(R.string.nav_finance)) { HeadChevron() }
        when {
            summary == null || expenses == null -> Placeholder(hasError = state.bookings.error != null, isLoading = state.isLoading)
            // Ohne Buchungen keine „0,00 €“: Das wäre eine Zahl ohne Daten.
            !state.hasBookings -> Text(text = stringResource(R.string.finance_empty), style = MaterialTheme.typography.bodyLarge)
            else -> {
                Text(text = Money.format(summary.balanceCents), fontSize = 31.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp)
                Text(text = stringResource(R.string.finance_balance), color = MaterialTheme.colorScheme.onSurfaceVariant)
                RowLine(label = stringResource(R.string.dashboard_expenses_year, state.today.year), value = Money.format(expenses))
                if (summary.openTotalCents > 0) {
                    RowLine(label = stringResource(R.string.finance_open_claims), value = Money.format(summary.openTotalCents))
                } else {
                    RowLine(label = stringResource(R.string.finance_no_open_claims), value = "")
                }
            }
        }
        Spacer(modifier = Modifier.weight(1f, fill = false))
        SecondaryButton(
            text = stringResource(R.string.dashboard_open_finance) + " →",
            contentDescription = stringResource(R.string.dashboard_open_finance),
            onClick = onClick,
        )
    }
}

/** Karte „Aufgaben“: Anzahl offen und die ersten 4 offenen Auffälligkeiten; Antippen einer Zeile öffnet das Formular. */
@Composable
private fun TasksCard(state: DashboardState, onOpenAll: () -> Unit, onOpen: (String) -> Unit, modifier: Modifier) {
    val open = state.openRepairs
    val preview = state.openRepairsPreview
    DesignCard(modifier = modifier, onClick = onOpenAll) {
        CardHead(icon = ObelixIcons.Tasks, title = stringResource(R.string.nav_tasks)) {
            if (open != null) HeadTrailing(stringResource(R.string.dashboard_tasks_open_count, open))
        }
        when {
            open == null || preview == null -> Placeholder(hasError = state.repairs.error != null, isLoading = state.isLoading)
            preview.isEmpty() -> Text(text = stringResource(R.string.dashboard_tasks_none), style = MaterialTheme.typography.bodyLarge)
            else -> preview.forEach { repair -> TaskRow(repair, onClick = { onOpen(repair.id) }) }
        }
        Spacer(modifier = Modifier.weight(1f, fill = false))
        SecondaryButton(
            text = stringResource(R.string.dashboard_all_tasks) + " →",
            contentDescription = stringResource(R.string.dashboard_all_tasks),
            onClick = onOpenAll,
        )
    }
}

@Composable
private fun TaskRow(repair: Repair, onClick: () -> Unit) {
    val details = buildList {
        add(formatDay(repair.date))
        repair.priority?.let { add(stringResource(priorityLabel(it))) }
    }.joinToString(" · ")
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CheckMark(done = false)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = repair.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                text = details,
                style = MaterialTheme.typography.bodySmall,
                color = if (repair.priority == Priority.HIGH) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (repair.priority == Priority.HIGH) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
}

@Composable
private fun CampsitesCard(state: DashboardState, onClick: () -> Unit, modifier: Modifier) {
    val count = state.campsiteCount
    DesignCard(modifier = modifier, onClick = onClick) {
        CardHead(icon = ObelixIcons.Campsites, title = stringResource(R.string.nav_campsites)) { HeadChevron() }
        if (count == null) {
            Placeholder(hasError = state.campsites.error != null, isLoading = state.isLoading)
        } else {
            Text(text = count.toString(), fontSize = 31.sp, fontWeight = FontWeight.ExtraBold)
            Text(text = stringResource(R.string.dashboard_campsites), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.weight(1f, fill = false))
        SecondaryButton(
            text = stringResource(R.string.dashboard_all_campsites) + " →",
            contentDescription = stringResource(R.string.dashboard_all_campsites),
            onClick = onClick,
        )
    }
}

/**
 * Technik (Strom, Version 32): bis zu drei Hauptwerte (Akkus, dann Solar …) mit den Geräte-Symbolen.
 * Tippen öffnet „Technik“, wo Berechtigungen und alle Werte stehen.
 */
@Composable
private fun PowerCard(state: TechnikLiveState, deviceCount: Int, onClick: () -> Unit, modifier: Modifier) {
    val picked = DashboardPower.pick(state.devices)
    val alarm = picked.any { it.status == LiveStatus.LIVE && it.readout?.alarm?.isNotBlank() == true }
    DesignCard(modifier = modifier, onClick = onClick, border = if (alarm) BorderStroke(2.dp, levelColors().bad) else null) {
        CardHead(icon = ObelixIcons.Technik, title = stringResource(R.string.nav_technik)) { if (deviceCount > 0) PowerStatus(state) }
        when {
            deviceCount == 0 -> Text(text = stringResource(R.string.dashboard_power_none), style = MaterialTheme.typography.bodyLarge)
            picked.isEmpty() -> Text(text = stringResource(R.string.dashboard_loading), style = MaterialTheme.typography.bodyLarge)
            else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                picked.forEach { device -> PowerValue(device, modifier = Modifier.weight(1f)) }
                repeat(DashboardPower.MAX_VALUES - picked.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
        Spacer(modifier = Modifier.weight(1f, fill = false))
        SecondaryButton(
            text = stringResource(R.string.dashboard_open_technik) + " →",
            contentDescription = stringResource(R.string.dashboard_open_technik),
            onClick = onClick,
        )
    }
}

@Composable
private fun PowerStatus(state: TechnikLiveState) {
    val colors = levelColors()
    val (textRes, color) = when {
        state.availability != BluetoothAvailability.READY -> R.string.dashboard_power_not_ready to colors.warn
        state.scanning -> R.string.live_scanning to colors.ok
        else -> R.string.live_not_scanning to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(text = stringResource(textRes), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = color)
}

@Composable
private fun PowerValue(device: DeviceLive, modifier: Modifier = Modifier) {
    val hero = device.readout?.let { TileSummaries.of(it, big = false).hero }
    val value = hero?.let { TileSummaries.valueText(it) } ?: stringResource(R.string.dashboard_power_no_value)
    val dim = if (device.status == LiveStatus.LIVE || hero == null) 1f else 0.5f
    val description = stringResource(R.string.dashboard_power_value_description, device.label, value)
    Column(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        KindIcon(device.tileKind, size = 28)
        Text(
            text = value,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = hero?.let { levelText(it.level) } ?: MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.alpha(dim),
        )
        Text(
            text = device.label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PlannedCard(state: DashboardState, onClick: () -> Unit, modifier: Modifier) {
    val summary = state.plannedSummary
    DesignCard(modifier = modifier, onClick = onClick) {
        CardHead(icon = ObelixIcons.Cart, title = stringResource(R.string.planned_title)) { HeadChevron() }
        if (summary == null) {
            Placeholder(hasError = state.planned.error != null, isLoading = state.isLoading)
        } else {
            RowLine(label = stringResource(R.string.planned_summary_open_count), value = summary.openCount.toString())
            if (summary.openCount > 0) {
                RowLine(label = stringResource(R.string.planned_summary_estimated), value = Money.format(summary.openEstimatedCents))
            }
            Text(
                text = stringResource(R.string.planned_summary_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.weight(1f, fill = false))
        SecondaryButton(
            text = stringResource(R.string.dashboard_open_planned) + " →",
            contentDescription = stringResource(R.string.dashboard_open_planned),
            onClick = onClick,
        )
    }
}

@Composable
private fun Placeholder(hasError: Boolean, isLoading: Boolean) {
    // Fehler hat Vorrang: Nach einem gescheiterten Laden steht „Nicht geladen“, nie eine Zahl.
    val textRes = if (hasError || !isLoading) R.string.dashboard_not_loaded else R.string.dashboard_loading
    Text(text = stringResource(textRes), style = MaterialTheme.typography.bodyLarge)
}
