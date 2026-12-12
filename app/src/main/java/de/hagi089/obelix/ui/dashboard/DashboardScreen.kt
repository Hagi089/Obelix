package de.hagi089.obelix.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import de.hagi089.obelix.data.technik.live.BluetoothAvailability
import de.hagi089.obelix.data.technik.live.DashboardPower
import de.hagi089.obelix.data.technik.live.DeviceLive
import de.hagi089.obelix.data.technik.live.LiveStatus
import de.hagi089.obelix.data.technik.live.TechnikLiveState
import de.hagi089.obelix.data.technik.live.TileSummaries
import de.hagi089.obelix.ui.technik.KindIcon
import de.hagi089.obelix.ui.technik.levelColors
import de.hagi089.obelix.ui.technik.levelText
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.hagi089.obelix.R
import de.hagi089.obelix.core.money.Money
import de.hagi089.obelix.ui.calendar.entryDetails

/**
 * Dashboard: Kalender, Finanzen und Zähler aus den echten Daten (Phase 11). Jede Kachel öffnet ihren Bereich.
 * Fehlende Daten werden nie als Null dargestellt: Eine nicht geladene Quelle zeigt „Nicht geladen“.
 * Version 32 (Design A): Datum oben, Strom-Karte mit Live-Werten, Zähler zu zweit nebeneinander.
 */
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    power: DashboardPowerViewModel,
    onOpenCalendar: () -> Unit,
    onOpenTechnik: () -> Unit,
    onOpenFinance: () -> Unit,
    onOpenPlanned: () -> Unit,
    onOpenRepairs: () -> Unit,
    onOpenCampsites: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Beim Öffnen und nach der Rückkehr aus einem Bereich oder der App neu vom Server laden.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    // Strom-Karte: Scan nur, solange das Dashboard sichtbar ist (und Geräte eingerichtet sind).
    val powerState by power.state.collectAsStateWithLifecycle()
    val local by power.config.collectAsStateWithLifecycle()
    val deviceCount = DashboardPowerViewModel.count(local)
    LaunchedEffect(deviceCount) { power.onDeviceCount(deviceCount) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { power.onVisible() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { power.onHidden() }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = state.today.format(DATE_FORMAT),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        state.error?.let { error ->
            Text(
                text = stringResource(error.messageRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
            if (!state.isLoading) {
                Button(onClick = viewModel::refresh, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.action_retry))
                }
            }
        }
        CalendarCard(state = state, onClick = onOpenCalendar)
        PowerCard(state = powerState, deviceCount = deviceCount, onClick = onOpenTechnik)
        FinanceCard(state = state, onClick = onOpenFinance)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CounterCard(
                title = stringResource(R.string.repair_summary_open),
                value = state.openRepairs?.toString(),
                hasError = state.repairs.error != null,
                isLoading = state.isLoading,
                onClick = onOpenRepairs,
                modifier = Modifier.weight(1f),
            )
            CounterCard(
                title = stringResource(R.string.dashboard_campsites),
                value = state.campsiteCount?.toString(),
                hasError = state.campsites.error != null,
                isLoading = state.isLoading,
                onClick = onOpenCampsites,
                modifier = Modifier.weight(1f),
            )
        }
        PlannedCard(state = state, onClick = onOpenPlanned)
    }
}

private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)

/**
 * Strom-Karte (Version 32): bis zu drei Hauptwerte (Akkus, dann Solar …) mit den Geräte-Symbolen aus Entwurf A.
 * Tippen öffnet „Technik“, wo Berechtigungen und alle Werte stehen.
 */
@Composable
private fun PowerCard(state: TechnikLiveState, deviceCount: Int, onClick: () -> Unit) {
    val picked = DashboardPower.pick(state.devices)
    val alarm = picked.any { it.status == LiveStatus.LIVE && it.readout?.alarm?.isNotBlank() == true }
    DashboardCard(
        title = stringResource(R.string.dashboard_power_title),
        onClick = onClick,
        border = if (alarm) BorderStroke(2.dp, levelColors().bad) else null,
        trailing = { if (deviceCount > 0) PowerStatus(state) },
    ) {
        when {
            deviceCount == 0 -> Text(text = stringResource(R.string.dashboard_power_none), style = MaterialTheme.typography.bodyLarge)
            picked.isEmpty() -> Text(text = stringResource(R.string.dashboard_loading), style = MaterialTheme.typography.bodyLarge)
            else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                picked.forEach { device -> PowerValue(device, modifier = Modifier.weight(1f)) }
                repeat(DashboardPower.MAX_VALUES - picked.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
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
private fun CalendarCard(state: DashboardState, onClick: () -> Unit) {
    val current = state.currentEntries
    val next = state.nextEntry
    DashboardCard(title = stringResource(R.string.nav_calendar), onClick = onClick) {
        when {
            current == null -> Placeholder(hasError = state.calendar.error != null, isLoading = state.isLoading)
            current.isEmpty() && next == null -> Text(
                text = stringResource(R.string.dashboard_calendar_none),
                style = MaterialTheme.typography.bodyLarge,
            )
            else -> {
                current.forEach { entry ->
                    Text(text = stringResource(R.string.calendar_current_title), style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = stringResource(R.string.calendar_row_person_period, entry.personName, entryDetails(entry)),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                if (next != null) {
                    Text(text = stringResource(R.string.dashboard_next_entry), style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = stringResource(R.string.calendar_row_person_period, next.personName, entryDetails(next)),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun FinanceCard(state: DashboardState, onClick: () -> Unit) {
    val summary = state.financeSummary
    val expenses = state.expensesOfYearCents
    DashboardCard(title = stringResource(R.string.nav_finance), onClick = onClick) {
        when {
            summary == null || expenses == null -> Placeholder(hasError = state.bookings.error != null, isLoading = state.isLoading)
            // Ohne Buchungen keine „0,00 €“: Das wäre eine Zahl ohne Daten.
            !state.hasBookings -> Text(text = stringResource(R.string.finance_empty), style = MaterialTheme.typography.bodyLarge)
            else -> {
                Text(text = stringResource(R.string.finance_balance), style = MaterialTheme.typography.labelLarge)
                Text(text = Money.format(summary.balanceCents), style = MaterialTheme.typography.headlineMedium)
                Line(label = stringResource(R.string.dashboard_expenses_year, state.today.year), value = Money.format(expenses))
                if (summary.openTotalCents > 0) {
                    Line(label = stringResource(R.string.finance_open_claims), value = Money.format(summary.openTotalCents))
                } else {
                    Text(text = stringResource(R.string.finance_no_open_claims), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun PlannedCard(state: DashboardState, onClick: () -> Unit) {
    val summary = state.plannedSummary
    DashboardCard(title = stringResource(R.string.planned_title), onClick = onClick) {
        if (summary == null) {
            Placeholder(hasError = state.planned.error != null, isLoading = state.isLoading)
        } else {
            Line(label = stringResource(R.string.planned_summary_open_count), value = summary.openCount.toString(), emphasized = true)
            if (summary.openCount > 0) {
                Line(label = stringResource(R.string.planned_summary_estimated), value = Money.format(summary.openEstimatedCents))
            }
            Text(text = stringResource(R.string.planned_summary_hint), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun CounterCard(
    title: String,
    value: String?,
    hasError: Boolean,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DashboardCard(title = title, onClick = onClick, modifier = modifier) {
        if (value == null) {
            Placeholder(hasError = hasError, isLoading = isLoading)
        } else {
            Text(text = value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DashboardCard(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    border: BorderStroke? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    // Design A: weiße (dunkel: #171a20) Karte mit 18 dp Ecken, Titel klein und gedämpft.
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        border = border,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                trailing?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun Placeholder(hasError: Boolean, isLoading: Boolean) {
    // Fehler hat Vorrang: Nach einem gescheiterten Laden steht „Nicht geladen“, nie eine Zahl.
    val textRes = if (hasError || !isLoading) R.string.dashboard_not_loaded else R.string.dashboard_loading
    Text(text = stringResource(textRes), style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Line(label: String, value: String, emphasized: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Text(
            text = label,
            style = if (emphasized) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = if (emphasized) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
        )
    }
}
