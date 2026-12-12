package de.hagi089.obelix.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.hagi089.obelix.R
import de.hagi089.obelix.data.technik.ConfigFileCrypto
import de.hagi089.obelix.data.technik.ConfigSource
import de.hagi089.obelix.data.technik.DeviceKind
import de.hagi089.obelix.data.technik.DeviceProblem
import de.hagi089.obelix.data.technik.MonitorImport
import de.hagi089.obelix.data.technik.TechnikLimits
import de.hagi089.obelix.data.technik.TechnikDevice
import de.hagi089.obelix.data.technik.newDeviceId
import de.hagi089.obelix.ui.settings.TechnikMessage
import de.hagi089.obelix.ui.settings.TechnikViewModel
import java.text.DateFormat
import java.util.Date

private const val FILE_MIME_TYPE = "application/json"
private const val FILE_NAME = "obelix-technik.json"

private sealed interface TechnikDialog {
    data class Edit(val device: TechnikDevice, val isNew: Boolean) : TechnikDialog
    data class Delete(val device: TechnikDevice) : TechnikDialog
    data object CreateFile : TechnikDialog
    data class LoadFile(val uri: Uri) : TechnikDialog
}

/**
 * Einstellungen → Technik (Version 30): Geräte und Schlüssel. Alle Benutzer sehen die Geräte (ohne Schlüssel) und können
 * abgleichen oder eine verschlüsselte Datei laden; nur der ADMIN bearbeitet die zentrale Konfiguration.
 */
@Composable
fun TechnikSection(viewModel: TechnikViewModel, isAdmin: Boolean, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var dialog by remember { mutableStateOf<TechnikDialog?>(null) }
    var pendingPassword by remember { mutableStateOf<CharArray?>(null) }

    // Dateidialoge von Android (keine Berechtigung nötig). Messenger ändern oft den Dateityp, deshalb „*/*“.
    val importMonitor = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importMonitorFile { readLimited(context, uri, MonitorImport.MAX_FILE_BYTES) }
    }
    val chooseFileToLoad = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) dialog = TechnikDialog.LoadFile(uri)
    }
    val chooseTarget = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(FILE_MIME_TYPE)) { uri ->
        val password = pendingPassword
        pendingPassword = null
        if (uri != null && password != null) {
            viewModel.createEncryptedFile(password, password.copyOf()) { context.contentResolver.openOutputStream(uri, "wt") }
        } else {
            password?.fill('\u0000')
        }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = stringResource(R.string.technik_title), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(if (isAdmin) R.string.technik_intro_admin else R.string.technik_intro_member),
            style = MaterialTheme.typography.bodyMedium,
        )
        val local = state.local
        Text(
            text = if (local == null) {
                stringResource(R.string.technik_status_none)
            } else {
                stringResource(
                    R.string.technik_status,
                    local.config.devices.size,
                    stringResource(if (local.source == ConfigSource.SERVER) R.string.technik_source_server else R.string.technik_source_file),
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(local.savedAtMillis)),
                )
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        local?.config?.devices?.forEach { device ->
            DeviceRow(
                device = device,
                isAdmin = isAdmin,
                enabled = !state.isBusy,
                onEdit = { dialog = TechnikDialog.Edit(device, isNew = false) },
                onDelete = { dialog = TechnikDialog.Delete(device) },
            )
        }
        if (state.isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        state.message?.let { MessageText(it) }

        OutlinedButton(onClick = viewModel::refresh, enabled = !state.isBusy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.technik_sync))
        }
        OutlinedButton(
            onClick = { chooseFileToLoad.launch(arrayOf("*/*")) },
            enabled = !state.isBusy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.technik_file_load)) }

        if (isAdmin) {
            Button(
                onClick = { dialog = TechnikDialog.Edit(TechnikDevice(newDeviceId(), "", "", DeviceKind.VICTRON), isNew = true) },
                enabled = !state.isBusy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.technik_add)) }
            OutlinedButton(
                onClick = { importMonitor.launch(arrayOf("*/*")) },
                enabled = !state.isBusy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.technik_import_monitor)) }
            OutlinedButton(
                onClick = { dialog = TechnikDialog.CreateFile },
                enabled = !state.isBusy && !local?.config?.devices.isNullOrEmpty(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.technik_file_create)) }
            Text(
                text = stringResource(R.string.technik_file_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    when (val d = dialog) {
        is TechnikDialog.Edit -> DeviceDialog(
            initial = d.device,
            isNew = d.isNew,
            validate = viewModel::validate,
            onSave = { device -> dialog = null; viewModel.saveDevice(device) },
            onDismiss = { dialog = null },
        )
        is TechnikDialog.Delete -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.technik_delete_title)) },
            text = { Text(stringResource(R.string.technik_delete_text, d.device.label)) },
            confirmButton = { TextButton(onClick = { dialog = null; viewModel.deleteDevice(d.device.id) }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
        TechnikDialog.CreateFile -> PasswordDialog(
            title = R.string.technik_file_create,
            text = R.string.technik_password_create_text,
            withRepeat = true,
            onConfirm = { password, repeat ->
                dialog = null
                if (password.contentEquals(repeat) && ConfigFileCrypto.isPasswordStrongEnough(password)) {
                    pendingPassword = password
                    repeat.fill('\u0000')
                    chooseTarget.launch(FILE_NAME)
                } else {
                    // Die Prüfung samt Meldung übernimmt das ViewModel.
                    viewModel.createEncryptedFile(password, repeat) { null }
                }
            },
            onDismiss = { dialog = null },
        )
        is TechnikDialog.LoadFile -> PasswordDialog(
            title = R.string.technik_file_load,
            text = R.string.technik_password_load_text,
            withRepeat = false,
            onConfirm = { password, _ ->
                dialog = null
                viewModel.loadEncryptedFile(password) { readLimited(context, d.uri, ConfigFileCrypto.MAX_FILE_BYTES) }
            },
            onDismiss = { dialog = null },
        )
        null -> Unit
    }
}

/**
 * Liest höchstens [maxBytes] + 1 Byte als UTF-8 (eine zu große Datei erkennt das ViewModel an der Länge, ohne sie ganz zu
 * laden). null, wenn die Datei nicht lesbar ist.
 */
private fun readLimited(context: Context, uri: Uri, maxBytes: Int): String? =
    context.contentResolver.openInputStream(uri)?.use { input ->
        val buffer = ByteArray(maxBytes + 1)
        var total = 0
        while (total < buffer.size) {
            val n = input.read(buffer, total, buffer.size - total)
            if (n < 0) break
            total += n
        }
        String(buffer, 0, total, Charsets.UTF_8)
    }

@Composable
private fun DeviceRow(device: TechnikDevice, isAdmin: Boolean, enabled: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    val details = buildList {
        add(stringResource(kindLabel(device.kind)))
        add(device.bleName)
        if (isAdmin && device.key != null) add(stringResource(R.string.technik_key_set))
        if (isAdmin && device.pin != null) add(stringResource(R.string.technik_pin_set))
    }.joinToString(" · ")
    ListItem(
        headlineContent = { Text(device.label) },
        supportingContent = { Text(details) },
        trailingContent = if (isAdmin) {
            {
                IconButton(onClick = { menuOpen = true }, enabled = enabled) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.technik_device_actions, device.label))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.technik_edit)) }, onClick = { menuOpen = false; onEdit() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.action_delete)) }, onClick = { menuOpen = false; onDelete() })
                }
            }
        } else {
            null
        },
    )
}

@StringRes
internal fun kindLabel(kind: DeviceKind): Int = when (kind) {
    DeviceKind.VICTRON -> R.string.technik_kind_victron
    DeviceKind.BMS -> R.string.technik_kind_bms
    DeviceKind.SEM -> R.string.technik_kind_sem
}

@Composable
internal fun DeviceDialog(
    initial: TechnikDevice,
    isNew: Boolean,
    validate: (TechnikDevice) -> Set<DeviceProblem>,
    onSave: (TechnikDevice) -> Unit,
    onDismiss: () -> Unit,
) {
    var label by remember { mutableStateOf(initial.label) }
    var bleName by remember { mutableStateOf(initial.bleName) }
    var kind by remember { mutableStateOf(initial.kind) }
    var key by remember { mutableStateOf(initial.key.orEmpty()) }
    var pin by remember { mutableStateOf(initial.pin.orEmpty()) }
    var address by remember { mutableStateOf(initial.address.orEmpty()) }
    var problems by remember { mutableStateOf(emptySet<DeviceProblem>()) }

    fun current() = initial.copy(
        label = label,
        bleName = bleName,
        kind = kind,
        key = key.takeIf { kind == DeviceKind.VICTRON },
        pin = pin.takeIf { kind == DeviceKind.SEM },
        address = address,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isNew) R.string.technik_add else R.string.technik_edit)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    DeviceKind.entries.forEachIndexed { index, k ->
                        SegmentedButton(
                            selected = kind == k,
                            onClick = { kind = k },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = DeviceKind.entries.size),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text(stringResource(kindLabel(k)), maxLines = 1) }
                    }
                }
                Field(label, { label = it }, R.string.technik_field_label, DeviceProblem.LABEL in problems, R.string.technik_error_label)
                Field(bleName, { bleName = it }, R.string.technik_field_ble_name, DeviceProblem.BLE_NAME in problems, R.string.technik_error_ble_name)
                if (kind == DeviceKind.VICTRON) {
                    Field(
                        key, { key = it }, R.string.technik_field_key,
                        DeviceProblem.KEY_MISSING in problems || DeviceProblem.KEY_INVALID in problems, R.string.technik_error_key,
                        secret = true,
                    )
                }
                if (kind == DeviceKind.SEM) {
                    Field(pin, { pin = it }, R.string.technik_field_pin, DeviceProblem.PIN_INVALID in problems, R.string.technik_error_pin, secret = true, numeric = true)
                }
                Field(address, { address = it }, R.string.technik_field_address, DeviceProblem.ADDRESS in problems, R.string.technik_error_address)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val device = current()
                problems = validate(device)
                if (problems.isEmpty()) onSave(device)
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    @StringRes label: Int,
    isError: Boolean,
    @StringRes errorText: Int,
    secret: Boolean = false,
    numeric: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        isError = isError,
        supportingText = if (isError) {
            { Text(stringResource(errorText)) }
        } else {
            null
        },
        singleLine = true,
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = when {
                numeric -> KeyboardType.NumberPassword
                secret -> KeyboardType.Password
                else -> KeyboardType.Text
            },
            autoCorrectEnabled = false,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PasswordDialog(
    @StringRes title: Int,
    @StringRes text: Int,
    withRepeat: Boolean,
    onConfirm: (CharArray, CharArray) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(text, ConfigFileCrypto.MIN_PASSWORD_LENGTH))
                Field(password, { password = it }, R.string.technik_password, false, R.string.technik_password, secret = true)
                if (withRepeat) Field(repeat, { repeat = it }, R.string.technik_password_repeat, false, R.string.technik_password_repeat, secret = true)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(password.toCharArray(), (if (withRepeat) repeat else password).toCharArray()) }) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
internal fun MessageText(message: TechnikMessage) {
    val isError = when (message) {
        TechnikMessage.Synced, TechnikMessage.NothingOnServer, TechnikMessage.DeviceSaved, TechnikMessage.DeviceDeleted,
        is TechnikMessage.FileCreated, is TechnikMessage.FileLoaded, is TechnikMessage.Imported,
        -> false
        else -> true
    }
    val text = when (message) {
        TechnikMessage.Synced -> stringResource(R.string.technik_msg_synced)
        TechnikMessage.NothingOnServer -> stringResource(R.string.technik_msg_nothing_on_server)
        TechnikMessage.SyncFailed -> stringResource(R.string.technik_msg_sync_failed)
        is TechnikMessage.Imported -> buildString {
            append(stringResource(R.string.technik_msg_imported, message.added, message.updated))
            if (message.invalidKeys.isNotEmpty()) append(' ').append(stringResource(R.string.technik_msg_invalid_keys, message.invalidKeys.joinToString()))
            if (message.skipped.isNotEmpty()) append(' ').append(stringResource(R.string.technik_msg_skipped, message.skipped.joinToString()))
        }
        TechnikMessage.ImportNotJson -> stringResource(R.string.technik_msg_not_json)
        TechnikMessage.ImportUnknownFormat -> stringResource(R.string.technik_msg_unknown_format)
        TechnikMessage.TooManyDevices -> stringResource(R.string.technik_msg_too_many, TechnikLimits.MAX_DEVICES)
        TechnikMessage.FileTooLarge -> stringResource(R.string.technik_msg_too_large)
        TechnikMessage.FileUnreadable -> stringResource(R.string.technik_msg_unreadable)
        TechnikMessage.DeviceSaved -> stringResource(R.string.technik_msg_saved)
        TechnikMessage.DeviceDeleted -> stringResource(R.string.technik_msg_deleted)
        is TechnikMessage.FileCreated -> stringResource(R.string.technik_msg_file_created, message.deviceCount)
        TechnikMessage.NothingToExport -> stringResource(R.string.technik_msg_nothing_to_export)
        TechnikMessage.PasswordTooShort -> stringResource(R.string.technik_msg_password_short, ConfigFileCrypto.MIN_PASSWORD_LENGTH)
        TechnikMessage.PasswordMismatch -> stringResource(R.string.technik_msg_password_mismatch)
        is TechnikMessage.FileLoaded -> stringResource(
            if (message.serverWins) R.string.technik_msg_file_loaded_server else R.string.technik_msg_file_loaded,
            message.deviceCount,
        )
        TechnikMessage.WrongPassword -> stringResource(R.string.technik_msg_wrong_password)
        TechnikMessage.InvalidFile -> stringResource(R.string.technik_msg_invalid_file)
        is TechnikMessage.Failed -> stringResource(message.error.messageRes)
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.semantics { liveRegion = if (isError) LiveRegionMode.Assertive else LiveRegionMode.Polite },
    )
}
