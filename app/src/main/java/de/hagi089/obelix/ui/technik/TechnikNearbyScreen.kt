package de.hagi089.obelix.ui.technik

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.hagi089.obelix.R
import de.hagi089.obelix.data.technik.DeviceKind
import de.hagi089.obelix.data.technik.TechnikDevice
import de.hagi089.obelix.data.technik.TechnikLimits
import de.hagi089.obelix.data.technik.live.NearbyDevice
import de.hagi089.obelix.data.technik.newDeviceId
import de.hagi089.obelix.ui.screens.DeviceDialog
import de.hagi089.obelix.ui.screens.MessageText
import de.hagi089.obelix.ui.screens.kindLabel
import de.hagi089.obelix.ui.settings.TechnikViewModel

/**
 * „Gerät hinzufügen – Suche in der Nähe“ (Version 31, aus Thread 2 verschoben): Liste aller Bluetooth-Geräte in
 * Reichweite. Nur der ADMIN legt Geräte an (wie in Einstellungen → Technik, gleiches Formular und gleiche Prüfung) oder
 * übernimmt die MAC-Adresse eines schon eingerichteten Geräts. Geschrieben wird über [TechnikViewModel] in `technik/config`.
 */
@Composable
fun TechnikNearbyScreen(live: TechnikLiveViewModel, settings: TechnikViewModel, isAdmin: Boolean) {
    val state by live.state.collectAsStateWithLifecycle()
    val config by settings.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { live.onVisible() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { live.onHidden() }
    var draft by remember { mutableStateOf<TechnikDevice?>(null) }
    val devices = config.local?.config?.devices.orEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                text = stringResource(if (isAdmin) R.string.nearby_intro else R.string.nearby_admin_only),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        item { BluetoothGate(state, onChanged = live::refresh) }
        config.message?.let { message -> item { MessageText(message) } }
        if (state.nearby.isEmpty()) {
            item { Text(stringResource(R.string.nearby_empty), style = MaterialTheme.typography.bodyMedium) }
        }
        items(state.nearby, key = { it.address }) { found ->
            val configured = devices.firstOrNull { it.id == found.configuredId }
            NearbyRow(
                found = found,
                configuredLabel = configured?.label,
                isAdmin = isAdmin,
                enabled = !config.isBusy,
                onAdd = { draft = draftFor(found) },
                onTakeAddress = { configured?.let { settings.saveDevice(it.copy(address = found.address)) } },
            )
        }
    }

    draft?.let { initial ->
        DeviceDialog(
            initial = initial,
            isNew = true,
            validate = settings::validate,
            onSave = { device ->
                settings.saveDevice(device)
                draft = null
            },
            onDismiss = { draft = null },
        )
    }
}

/** Vorbelegtes Gerät: Name als Bluetooth- und Kachelname (ohne Namen die MAC-Adresse), vermutete Geräteart, MAC-Adresse. */
internal fun draftFor(found: NearbyDevice): TechnikDevice {
    val name = found.name?.take(TechnikLimits.MAX_BLE_NAME) ?: found.address
    return TechnikDevice(
        id = newDeviceId(),
        bleName = name,
        label = name.take(TechnikLimits.MAX_LABEL),
        kind = found.guessedKind ?: DeviceKind.VICTRON,
        address = found.address,
    )
}

@Composable
private fun NearbyRow(
    found: NearbyDevice,
    configuredLabel: String?,
    isAdmin: Boolean,
    enabled: Boolean,
    onAdd: () -> Unit,
    onTakeAddress: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = found.name ?: stringResource(R.string.nearby_no_name),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            val details = listOfNotNull(
                found.address,
                found.rssi?.let { stringResource(R.string.live_rssi, it) },
                found.guessedKind?.let { stringResource(kindLabel(it)) } ?: stringResource(R.string.nearby_unknown_kind),
            )
            Text(text = details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            configuredLabel?.let {
                Text(text = stringResource(R.string.nearby_configured, it), style = MaterialTheme.typography.bodySmall, color = levelColors().ok)
            }
            if (isAdmin) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (configuredLabel == null) {
                        FilledTonalButton(onClick = onAdd, enabled = enabled) { Text(stringResource(R.string.nearby_add)) }
                    } else if (found.addressDiffers) {
                        OutlinedButton(onClick = onTakeAddress, enabled = enabled) { Text(stringResource(R.string.nearby_take_mac)) }
                    }
                }
            }
        }
    }
}
