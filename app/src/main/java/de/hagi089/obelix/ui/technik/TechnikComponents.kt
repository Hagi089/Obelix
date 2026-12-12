package de.hagi089.obelix.ui.technik

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.ElectricalServices
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.hagi089.obelix.R
import de.hagi089.obelix.bluetooth.BluetoothPermissions
import de.hagi089.obelix.data.power.Level
import de.hagi089.obelix.data.technik.DeviceKind
import de.hagi089.obelix.data.technik.live.BluetoothAvailability
import de.hagi089.obelix.data.technik.live.DeviceLive
import de.hagi089.obelix.data.technik.live.LiveStatus
import de.hagi089.obelix.data.technik.live.TechnikLiveState
import de.hagi089.obelix.data.technik.live.TileKind

/** Farben einer Geräteart: kräftig ([strong], Symbol, Balken) und zart ([soft], Hintergrund). Werte aus dem Monitor (style.css) bzw. Entwurf A. */
@Immutable
data class KindColors(val strong: Color, val soft: Color)

/** Warnfarben (Text und Hintergrund) für gelb, rot und „gut“. */
@Immutable
data class LevelColors(val ok: Color, val okBg: Color, val warn: Color, val warnBg: Color, val bad: Color, val badBg: Color)

@Composable
internal fun isDarkSurface(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

@Composable
internal fun kindColors(kind: TileKind): KindColors {
    val dark = isDarkSurface()
    return when (kind) {
        TileKind.BATTERY -> if (dark) KindColors(Color(0xFF22C55E), Color(0xFF13261B)) else KindColors(Color(0xFF15803D), Color(0xFFECF8F0))
        TileKind.LITHIUM -> if (dark) KindColors(Color(0xFF22B8D6), Color(0xFF0F252B)) else KindColors(Color(0xFF0E7490), Color(0xFFE6F6F9))
        TileKind.SOLAR -> if (dark) KindColors(Color(0xFFF5A524), Color(0xFF2B2312)) else KindColors(Color(0xFFB45309), Color(0xFFFEF6E7))
        TileKind.CHARGER -> if (dark) KindColors(Color(0xFFA78BFA), Color(0xFF221C33)) else KindColors(Color(0xFF6D28D9), Color(0xFFF3EEFE))
        TileKind.SOCKET -> if (dark) KindColors(Color(0xFF60A5FA), Color(0xFF142035)) else KindColors(Color(0xFF1D4ED8), Color(0xFFEBF1FE))
        TileKind.DEVICE -> if (dark) KindColors(Color(0xFF8B93A3), Color(0xFF1E2129)) else KindColors(Color(0xFF475569), Color(0xFFF1F3F6))
    }
}

@Composable
internal fun levelColors(): LevelColors = if (isDarkSurface()) {
    LevelColors(Color(0xFF34D399), Color(0xFF0F2E23), Color(0xFFFBBF24), Color(0xFF352A0C), Color(0xFFF87171), Color(0xFF3B1717))
} else {
    LevelColors(Color(0xFF047857), Color(0xFFDCFCE7), Color(0xFFB45309), Color(0xFFFEF3C7), Color(0xFFDC2626), Color(0xFFFEE2E2))
}

/** Textfarbe einer Warnstufe; null = normale Farbe. */
@Composable
internal fun levelText(level: Level): Color? {
    val c = levelColors()
    return when (level) {
        Level.OK -> c.ok
        Level.WARN -> c.warn
        Level.BAD -> c.bad
        Level.NONE -> null
    }
}

/** Hintergrund einer Warnstufe; null = keiner. */
@Composable
internal fun levelBackground(level: Level): Color? {
    val c = levelColors()
    return when (level) {
        Level.WARN -> c.warnBg
        Level.BAD -> c.badBg
        else -> null
    }
}

internal fun kindIcon(kind: TileKind): ImageVector = when (kind) {
    TileKind.BATTERY -> Icons.Filled.BatteryStd
    TileKind.LITHIUM -> Icons.Filled.BatteryChargingFull
    TileKind.SOLAR -> Icons.Filled.WbSunny
    TileKind.CHARGER -> Icons.Filled.Power
    TileKind.SOCKET -> Icons.Filled.ElectricalServices
    TileKind.DEVICE -> Icons.Filled.Bluetooth
}

@Composable
internal fun KindIcon(kind: TileKind, size: Int = 32) {
    val colors = kindColors(kind)
    Box(
        modifier = Modifier.size(size.dp).clip(RoundedCornerShape(12.dp)).background(colors.soft),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = kindIcon(kind), contentDescription = null, tint = colors.strong, modifier = Modifier.size((size * 0.6f).dp))
    }
}

/** Balken für Prozentwerte (Ladezustand). */
@Composable
internal fun PercentBar(percent: Float, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(modifier = Modifier.fillMaxWidth(percent.coerceIn(0f, 1f)).height(8.dp).background(color))
    }
}

/** Prozentwert aus deutschem Text („78,5“ → 0,785); null, wenn keine Zahl. */
internal fun percentOf(value: String): Float? = value.replace(".", "").replace(',', '.').toFloatOrNull()?.div(100f)

/** „vor 3 s“ bzw. „vor 2 min“ oder „noch keine Messdaten“. */
@Composable
internal fun ageText(device: DeviceLive, nowMs: Long): String {
    val last = device.lastDataMs ?: return stringResource(R.string.live_no_data)
    val seconds = ((nowMs - last) / 1000).coerceAtLeast(0).toInt()
    return if (seconds < 120) stringResource(R.string.live_age, seconds) else stringResource(R.string.live_age_min, seconds / 60)
}

/** Hinweistext zum Zustand; null bei Live-Werten. */
@Composable
internal fun statusMessage(device: DeviceLive): String? = when (device.status) {
    LiveStatus.LIVE -> null
    LiveStatus.SEARCHING -> stringResource(R.string.live_state_searching)
    LiveStatus.NOT_IN_RANGE -> stringResource(R.string.live_state_not_in_range)
    LiveStatus.WAITING -> stringResource(R.string.live_state_waiting)
    LiveStatus.STALE -> stringResource(R.string.live_state_stale)
    LiveStatus.KEY_MISSING -> stringResource(R.string.live_state_key_missing)
    LiveStatus.KEY_MISMATCH -> stringResource(R.string.live_state_key_mismatch, "%02x".format(device.expectedKeyByte ?: 0))
    LiveStatus.UNSUPPORTED -> stringResource(R.string.live_state_unsupported, Integer.toHexString(device.unsupportedType ?: 0))
    LiveStatus.CONNECTING -> stringResource(R.string.live_state_connecting)
    LiveStatus.NO_ANSWER -> stringResource(R.string.live_state_no_answer_bms)
    LiveStatus.CONNECT_FAILED -> stringResource(
        if (device.kind == DeviceKind.SEM) R.string.live_state_failed_sem else R.string.live_state_failed_bms,
    )
    LiveStatus.PIN_MISSING -> stringResource(R.string.live_state_pin_missing)
    LiveStatus.PIN_REJECTED -> stringResource(R.string.live_state_pin_rejected)
}

/** Ob der Hinweis ein Fehler ist (rot) oder nur eine Info. */
internal fun LiveStatus.isProblem(): Boolean = this in setOf(
    LiveStatus.KEY_MISSING, LiveStatus.KEY_MISMATCH, LiveStatus.NO_ANSWER, LiveStatus.CONNECT_FAILED,
    LiveStatus.PIN_MISSING, LiveStatus.PIN_REJECTED,
)

/**
 * Hinweis, wenn Bluetooth nicht bereit ist, mit der passenden Aktion (Berechtigung, Bluetooth einschalten, Standort,
 * erneut versuchen). Nichts, wenn alles bereit ist.
 */
@SuppressLint("MissingPermission") // ACTION_REQUEST_ENABLE erscheint erst, wenn die Berechtigung erteilt ist (Zustand OFF)
@Composable
internal fun BluetoothGate(state: TechnikLiveState, onChanged: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onChanged() }
    val enable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onChanged() }
    val text: String
    val actions: List<Pair<String, () -> Unit>>
    when (state.availability) {
        BluetoothAvailability.READY -> return
        BluetoothAvailability.NO_ADAPTER -> {
            text = stringResource(R.string.live_bt_no_adapter)
            actions = emptyList()
        }
        BluetoothAvailability.NO_PERMISSION -> {
            text = stringResource(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) R.string.live_bt_no_permission else R.string.live_bt_no_permission_old)
            actions = listOf(
                stringResource(R.string.live_bt_allow) to { permissions.launch(BluetoothPermissions.required()) },
                stringResource(R.string.live_bt_app_settings) to {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                    )
                },
            )
        }
        BluetoothAvailability.OFF -> {
            text = stringResource(R.string.live_bt_off)
            actions = listOf(
                stringResource(R.string.live_bt_turn_on) to {
                    runCatching { enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
                    Unit
                },
            )
        }
        BluetoothAvailability.LOCATION_OFF -> {
            text = stringResource(R.string.live_location_off)
            actions = listOf(
                stringResource(R.string.live_location_turn_on) to {
                    runCatching { enable.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                    Unit
                },
            )
        }
        BluetoothAvailability.SCAN_FAILED -> {
            text = stringResource(R.string.live_scan_failed, state.scanError ?: 0)
            actions = listOf(stringResource(R.string.live_retry) to onChanged)
        }
    }
    val colors = levelColors()
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.warnBg),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            if (actions.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    actions.forEachIndexed { index, (label, action) ->
                        if (index == 0) Button(onClick = action) { Text(label) } else TextButton(onClick = action) { Text(label) }
                    }
                }
            }
        }
    }
}
