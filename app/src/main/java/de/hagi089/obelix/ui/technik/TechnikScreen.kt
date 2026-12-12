package de.hagi089.obelix.ui.technik

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.hagi089.obelix.R
import de.hagi089.obelix.ui.components.PageHeader
import de.hagi089.obelix.data.power.Level
import de.hagi089.obelix.data.technik.live.DeviceLive
import de.hagi089.obelix.data.technik.live.LiveStatus
import de.hagi089.obelix.data.technik.live.TileKind
import de.hagi089.obelix.data.technik.live.TileSummaries

/** Akkus als große Kacheln (zwei nebeneinander), alle anderen Geräte als Zeilen – Entwurf A „Klar“. */
private val BIG_KINDS = setOf(TileKind.BATTERY, TileKind.LITHIUM)

/**
 * Bereich „Technik“ (Version 31): alle eingerichteten Strom-Geräte mit Live-Werten. Antippen öffnet die Detailansicht.
 * Gescannt wird nur, solange dieser Bildschirm (oder die Detailansicht) sichtbar ist.
 */
@Composable
fun TechnikScreen(
    viewModel: TechnikLiveViewModel,
    isAdmin: Boolean,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onVisible() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onHidden() }

    val perRow = if (LocalConfiguration.current.screenWidthDp >= 600) 2 else 1
    val big = state.devices.filter { it.tileKind in BIG_KINDS }
    val rows = state.devices.filterNot { it.tileKind in BIG_KINDS }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 0.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Version 33 (Mockup): Seitenkopf mit „＋ Gerät verbinden“ (nur ADMIN, wie bisher das „+“); Zählzeile darunter.
        item {
            PageHeader(
                title = stringResource(R.string.nav_technik),
                subtitle = stringResource(R.string.page_technik_subtitle),
                actionLabel = if (isAdmin) stringResource(R.string.page_technik_action) else null,
                actionDescription = stringResource(R.string.nearby_title),
                onAction = if (isAdmin) onAdd else null,
                horizontalPadding = 0.dp,
            )
        }
        item {
            Text(
                text = stringResource(
                    R.string.live_count,
                    state.devices.size,
                    stringResource(if (state.scanning) R.string.live_scanning else R.string.live_not_scanning),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item { BluetoothGate(state, onChanged = viewModel::refresh) }
        if (state.devices.isEmpty()) {
            item {
                Text(
                    text = stringResource(if (isAdmin) R.string.live_empty_admin else R.string.live_empty_member),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        // Version 34 (Gerätefund): am Handy jede Akku-Kachel über die ganze Breite wie die übrigen Geräte
        // (vorher zu zweit, eine einzelne Kachel stand halb breit mit gekürztem Namen); ab 600 dp weiter zu zweit.
        items(big.chunked(perRow), key = { pair -> pair.joinToString { it.id } }) { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { device ->
                    BigTile(device, state.nowMs, onClick = { onOpen(device.id) }, modifier = Modifier.weight(1f))
                }
                repeat(perRow - pair.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
        items(rows, key = { it.id }) { device ->
            RowTile(device, state.nowMs, onClick = { onOpen(device.id) })
        }
    }
}

@Composable
private fun tileBorder(device: DeviceLive): BorderStroke? {
    val alarm = device.status == LiveStatus.LIVE && device.readout?.alarm?.isNotBlank() == true
    return if (alarm) BorderStroke(2.dp, levelColors().bad) else null
}

@Composable
private fun BigTile(device: DeviceLive, nowMs: Long, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = kindColors(device.tileKind)
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        border = tileBorder(device),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Version 34: Kopf wie bei den übrigen Geräten (Symbol 36 dp, Name, darunter Alter der Werte).
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KindIcon(device.tileKind, size = 36)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = device.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = ageText(device, nowMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val readout = device.readout
            if (readout == null) {
                StatusLine(device)
                return@Column
            }
            val summary = TileSummaries.of(readout, big = true)
            val dim = if (device.status == LiveStatus.LIVE) 1f else 0.5f
            Column(modifier = Modifier.alpha(dim), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                summary.hero?.let { hero ->
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(text = hero.value, fontSize = 36.sp, fontWeight = FontWeight.Bold, color = levelText(hero.level) ?: MaterialTheme.colorScheme.onSurface)
                        Text(text = " " + hero.unit, fontSize = 16.sp, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    if (hero.unit == "%") {
                        percentOf(hero.value)?.let { PercentBar(it, levelText(hero.level) ?: colors.strong) }
                    }
                }
                Text(
                    text = summary.stateLine,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = levelText(readout.stateLevel) ?: colors.strong,
                )
                summary.detail?.let {
                    Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (device.status != LiveStatus.LIVE) StatusLine(device)
            AlarmLine(device)
        }
    }
}

@Composable
private fun RowTile(device: DeviceLive, nowMs: Long, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = tileBorder(device),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KindIcon(device.tileKind, size = 36)
                val readout = device.readout
                val summary = readout?.let { TileSummaries.of(it, big = false) }
                val dim = if (device.status == LiveStatus.LIVE) 1f else 0.5f
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = device.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        )
                    val sub = summary?.let { listOfNotNull(it.stateLine.takeIf { s -> s.isNotBlank() }, it.detail).joinToString(" · ") }
                    Text(
                        text = sub ?: ageText(device, nowMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.alpha(dim),
                    )
                }
                summary?.hero?.let { hero ->
                    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.alpha(dim)) {
                        Text(text = hero.value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = levelText(hero.level) ?: MaterialTheme.colorScheme.onSurface)
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(text = hero.unit, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 3.dp))
                    }
                }
            }
            if (device.status != LiveStatus.LIVE) StatusLine(device)
            AlarmLine(device)
        }
    }
}

@Composable
private fun StatusLine(device: DeviceLive) {
    val message = statusMessage(device) ?: return
    Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = if (device.status.isProblem()) levelColors().bad else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun AlarmLine(device: DeviceLive) {
    val alarm = device.readout?.alarm?.takeIf { it.isNotBlank() && device.status == LiveStatus.LIVE } ?: return
    Spacer(modifier = Modifier.height(2.dp))
    Text(text = alarm, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = levelText(Level.BAD) ?: levelColors().bad)
}
