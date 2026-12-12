package de.hagi089.obelix.ui.technik

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.hagi089.obelix.R
import de.hagi089.obelix.data.power.Metric
import de.hagi089.obelix.data.technik.live.DeviceLive
import de.hagi089.obelix.data.technik.live.LiveStatus
import de.hagi089.obelix.data.technik.live.TileKind
import java.text.NumberFormat
import java.util.Locale

/** Zellbalken: 2,5 V = leer, 3,65 V = voll (LiFePO4); unter 3,0 V rot (Grenze unter Last, Monitor Abschnitt 5). */
private const val CELL_EMPTY_V = 2.5
private const val CELL_FULL_V = 3.65
private const val CELL_LOW_V = 3.0

/**
 * Detailansicht eines Geräts (Version 31): alle Werte wie im Monitor (Hauptwert groß, übrige im Raster, Warnung,
 * Hinweis), beim Lithium-Akku zusätzlich die Zellen, dazu die Anzeigeregeln der Geräteart.
 */
@Composable
fun TechnikDetailScreen(viewModel: TechnikLiveViewModel, deviceId: String) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onVisible() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onHidden() }

    val device = state.devices.firstOrNull { it.id == deviceId }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BluetoothGate(state, onChanged = viewModel::refresh)
        if (device == null) {
            Text(stringResource(R.string.live_device_missing), style = MaterialTheme.typography.bodyLarge)
            return@Column
        }
        Header(device, state.nowMs)
        statusMessage(device)?.let { message ->
            val colors = levelColors()
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = if (device.status.isProblem()) colors.bad else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val readout = device.readout
        if (readout != null) {
            val dim = if (device.status == LiveStatus.LIVE) 1f else 0.5f
            if (readout.alarm.isNotBlank() && device.status == LiveStatus.LIVE) AlarmCard(readout.alarm)
            Column(modifier = Modifier.alpha(dim), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                readout.metrics.firstOrNull()?.let { HeroCard(device, it) }
                if (readout.metrics.size > 1) MetricsCard(readout.metrics.drop(1))
                if (device.cells.isNotEmpty()) CellsCard(device)
            }
            if (readout.info.isNotBlank()) {
                Text(
                    text = stringResource(R.string.live_info, readout.info),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        rulesText(device.tileKind)?.let {
            Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        device.address?.let {
            Text(text = stringResource(R.string.live_address, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        device.diagnostics?.let {
            // Diagnose Stecker (Version 38): markierbar, damit sie sich kopieren und weitergeben lässt.
            SelectionContainer {
                Text(
                    text = stringResource(R.string.live_diagnostics, it),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Header(device: DeviceLive, nowMs: Long) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        KindIcon(device.tileKind, size = 44)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = device.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            val parts = listOfNotNull(ageText(device, nowMs), device.rssi?.let { stringResource(R.string.live_rssi, it) })
            Text(text = parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val readout = device.readout
        if (readout != null && readout.stateText.isNotBlank()) {
            val text = levelText(readout.stateLevel) ?: MaterialTheme.colorScheme.onSurfaceVariant
            val background = when (readout.stateLevel) {
                de.hagi089.obelix.data.power.Level.OK -> levelColors().okBg
                de.hagi089.obelix.data.power.Level.WARN -> levelColors().warnBg
                de.hagi089.obelix.data.power.Level.BAD -> levelColors().badBg
                de.hagi089.obelix.data.power.Level.NONE -> MaterialTheme.colorScheme.surfaceVariant
            }
            Text(
                text = readout.stateText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = text,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(background).padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun AlarmCard(alarm: String) {
    val colors = levelColors()
    Card(
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(2.dp, colors.bad),
        colors = CardDefaults.cardColors(containerColor = colors.badBg),
    ) {
        Text(
            text = alarm,
            modifier = Modifier.padding(14.dp),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = colors.bad,
        )
    }
}

@Composable
private fun HeroCard(device: DeviceLive, hero: Metric) {
    val kind = kindColors(device.tileKind)
    val background = levelBackground(hero.level) ?: kind.soft
    val accent = levelText(hero.level) ?: kind.strong
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = background),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(text = hero.value, fontSize = 44.sp, fontWeight = FontWeight.Bold, color = levelText(hero.level) ?: MaterialTheme.colorScheme.onSurface)
                Text(text = " " + hero.unit, fontSize = 20.sp, modifier = Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.onSurface)
            }
            Text(text = hero.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (hero.unit == "%") percentOf(hero.value)?.let { PercentBar(it, accent) }
        }
    }
}

@Composable
private fun MetricsCard(metrics: List<Metric>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text = stringResource(R.string.live_values), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            metrics.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { MetricCell(it, Modifier.weight(1f)) }
                    repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun MetricCell(metric: Metric, modifier: Modifier) {
    val background = levelBackground(metric.level) ?: Color.Transparent
    Column(
        modifier = modifier.clip(RoundedCornerShape(10.dp)).background(background).padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(text = metric.value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = levelText(metric.level) ?: MaterialTheme.colorScheme.onSurface)
            if (metric.unit.isNotBlank()) {
                Text(text = " " + metric.unit, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 2.dp))
            }
        }
        Text(text = metric.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CellsCard(device: DeviceLive) {
    val colors = levelColors()
    val kind = kindColors(device.tileKind)
    val low = device.cells.any { it in 1.0..CELL_LOW_V }
    val volt = NumberFormat.getNumberInstance(Locale.GERMANY).apply {
        minimumFractionDigits = 3
        maximumFractionDigits = 3
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = stringResource(R.string.live_cells), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(if (low) R.string.live_cells_low else R.string.live_cells_ok),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (low) colors.bad else colors.ok,
                )
            }
            device.cells.forEachIndexed { index, v ->
                val cellLow = v in 1.0..CELL_LOW_V
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.live_cell, index + 1),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(56.dp),
                    )
                    PercentBar(
                        percent = ((v - CELL_EMPTY_V) / (CELL_FULL_V - CELL_EMPTY_V)).toFloat(),
                        color = if (cellLow) colors.bad else kind.strong,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = volt.format(v) + " V",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (cellLow) colors.bad else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(72.dp),
                    )
                }
            }
            val delta = (device.cells.max() - device.cells.min()) * 1000
            Row {
                Text(text = stringResource(R.string.live_cell_delta), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Text(text = "%.0f mV".format(Locale.GERMANY, delta), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun rulesText(kind: TileKind): String? = when (kind) {
    TileKind.BATTERY -> stringResource(R.string.live_rules_battery)
    TileKind.LITHIUM -> stringResource(R.string.live_rules_lithium)
    TileKind.SOLAR -> stringResource(R.string.live_rules_solar)
    TileKind.SOCKET -> stringResource(R.string.live_rules_socket)
    TileKind.CHARGER, TileKind.DEVICE -> null
}
