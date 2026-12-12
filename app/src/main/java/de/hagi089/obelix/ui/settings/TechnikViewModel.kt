package de.hagi089.obelix.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.hagi089.obelix.core.error.AppError
import de.hagi089.obelix.core.error.AppException
import de.hagi089.obelix.data.technik.ConfigFileCrypto
import de.hagi089.obelix.data.technik.ConfigProblem
import de.hagi089.obelix.data.technik.ConfigSource
import de.hagi089.obelix.data.technik.DeviceProblem
import de.hagi089.obelix.data.technik.LocalTechnik
import de.hagi089.obelix.data.technik.MonitorImport
import de.hagi089.obelix.data.technik.SyncOutcome
import de.hagi089.obelix.data.technik.TechnikConfigSync
import de.hagi089.obelix.data.technik.TechnikDevice
import de.hagi089.obelix.data.technik.TechnikLocalStore
import de.hagi089.obelix.data.technik.TechnikRepository
import de.hagi089.obelix.data.technik.TechnikValidator
import java.io.OutputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Rückmeldung des letzten Vorgangs (die Oberfläche macht daraus Text). */
sealed interface TechnikMessage {
    data object Synced : TechnikMessage
    data object NothingOnServer : TechnikMessage
    data object SyncFailed : TechnikMessage
    data class Imported(val added: Int, val updated: Int, val invalidKeys: List<String>, val skipped: List<String>) : TechnikMessage
    data object ImportNotJson : TechnikMessage
    data object ImportUnknownFormat : TechnikMessage
    data object TooManyDevices : TechnikMessage
    data object FileTooLarge : TechnikMessage
    data object FileUnreadable : TechnikMessage
    data object DeviceSaved : TechnikMessage
    data object DeviceDeleted : TechnikMessage
    data class FileCreated(val deviceCount: Int) : TechnikMessage
    data object NothingToExport : TechnikMessage
    data object PasswordTooShort : TechnikMessage
    data object PasswordMismatch : TechnikMessage
    data class FileLoaded(val deviceCount: Int, val serverWins: Boolean) : TechnikMessage
    data object WrongPassword : TechnikMessage
    data object InvalidFile : TechnikMessage
    data class Failed(val error: AppError) : TechnikMessage
}

data class TechnikUiState(
    val local: LocalTechnik? = null,
    val isBusy: Boolean = false,
    val message: TechnikMessage? = null,
)

/**
 * Einstellungen → Technik (Version 30). Alle Benutzer: Stand der lokalen Konfiguration, Abgleich mit dem Server,
 * verschlüsselte Datei laden. ADMIN zusätzlich: Monitor-Datei importieren, Geräte bearbeiten und löschen, verschlüsselte
 * Datei erstellen. Dateien kommen über Funktionen, die Ströme bzw. Text liefern – das ViewModel kennt weder Android
 * noch Firestore.
 */
class TechnikViewModel(
    private val repository: TechnikRepository,
    private val localStore: TechnikLocalStore,
    private val sync: TechnikConfigSync,
    private val uid: String,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val cpuDispatcher: CoroutineDispatcher = Dispatchers.Default,
    scopeOverride: CoroutineScope? = null,
) : ViewModel() {

    private val scope: CoroutineScope = scopeOverride ?: viewModelScope

    private val _state = MutableStateFlow(TechnikUiState(local = localStore.current.value))
    val state: StateFlow<TechnikUiState> = _state.asStateFlow()

    init {
        scope.launch { localStore.current.collect { local -> _state.update { it.copy(local = local) } } }
    }

    /** Abgleich mit dem Server (Knopf „Jetzt abgleichen“). */
    fun refresh() = launchOnce {
        val message = sync.refresh().toMessage()
        _state.update { it.copy(message = message) }
    }

    /** Prüft ein Gerät aus dem Formular (leere Menge = in Ordnung), ohne zu speichern. */
    fun validate(device: TechnikDevice): Set<DeviceProblem> = TechnikValidator.problems(TechnikValidator.normalize(device))

    /** ADMIN: legt ein Gerät an oder ersetzt das mit derselben ID. */
    fun saveDevice(device: TechnikDevice) {
        val clean = TechnikValidator.normalize(device)
        if (TechnikValidator.problems(clean).isNotEmpty()) return
        launchOnce {
            var listProblem: ConfigProblem? = null
            val result = repository.update(uid) { current ->
                val next = if (current.any { it.id == clean.id }) current.map { if (it.id == clean.id) clean else it } else current + clean
                listProblem = TechnikValidator.problems(next).firstOrNull()
                if (listProblem != null) throw AppException(AppError.CONFLICT)
                next
            }
            val message = when {
                listProblem == ConfigProblem.TOO_MANY -> TechnikMessage.TooManyDevices
                listProblem != null -> TechnikMessage.Failed(AppError.CONFLICT)
                else -> result.fold({ afterWrite(TechnikMessage.DeviceSaved) }, ::failed)
            }
            _state.update { it.copy(message = message) }
        }
    }

    /** ADMIN: entfernt ein Gerät. */
    fun deleteDevice(id: String) = launchOnce {
        val result = repository.update(uid) { current -> current.filterNot { it.id == id } }
        val message = result.fold({ afterWrite(TechnikMessage.DeviceDeleted) }, ::failed)
        _state.update { it.copy(message = message) }
    }

    /** ADMIN: Import der `obelix-config.json` aus dem Victron-Monitor (zusammenführen, nichts löschen). */
    fun importMonitorFile(read: () -> String?) = launchOnce {
        val text = readText(read, MonitorImport.MAX_FILE_BYTES) ?: return@launchOnce
        var outcome: MonitorImport.Result? = null
        val result = repository.update(uid) { current ->
            val merged = MonitorImport.merge(text, current)
            outcome = merged
            (merged as? MonitorImport.Result.Ok)?.devices ?: throw AppException(AppError.CONFLICT)
        }
        val message = when (val o = outcome) {
            is MonitorImport.Result.Ok -> result.fold({ afterWrite(TechnikMessage.Imported(o.added, o.updated, o.invalidKeys, o.skipped)) }, ::failed)
            MonitorImport.Result.NotJson -> TechnikMessage.ImportNotJson
            MonitorImport.Result.UnknownFormat -> TechnikMessage.ImportUnknownFormat
            MonitorImport.Result.TooManyDevices -> TechnikMessage.TooManyDevices
            null -> failed(result.exceptionOrNull() ?: IllegalStateException())
        }
        _state.update { it.copy(message = message) }
    }

    /**
     * ADMIN: verschlüsselte Datei mit der aktuellen Konfiguration dieses Geräts erstellen. Das Passwort wird nach
     * Gebrauch überschrieben.
     */
    fun createEncryptedFile(password: CharArray, repeat: CharArray, open: () -> OutputStream?) {
        val problem = when {
            !password.contentEquals(repeat) -> TechnikMessage.PasswordMismatch
            !ConfigFileCrypto.isPasswordStrongEnough(password) -> TechnikMessage.PasswordTooShort
            _state.value.local?.config?.devices.isNullOrEmpty() -> TechnikMessage.NothingToExport
            else -> null
        }
        repeat.fill('\u0000')
        if (problem != null) {
            password.fill('\u0000')
            _state.update { it.copy(message = problem) }
            return
        }
        val config = _state.value.local!!.config
        launchOnce {
            val text = try {
                withContext(cpuDispatcher) { ConfigFileCrypto.encrypt(config, password) }
            } finally {
                password.fill('\u0000')
            }
            val written = withContext(ioDispatcher) {
                runCatching { open()?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null }.getOrDefault(false)
            }
            _state.update {
                it.copy(message = if (written) TechnikMessage.FileCreated(config.devices.size) else TechnikMessage.Failed(AppError.STORAGE))
            }
        }
    }

    /** Alle Benutzer: verschlüsselte Datei laden und lokal ablegen (Ersatzweg, Technik-Plan). */
    fun loadEncryptedFile(password: CharArray, read: () -> String?) = launchOnce {
        val text = readText(read, ConfigFileCrypto.MAX_FILE_BYTES)
        if (text == null) {
            password.fill('\u0000')
            return@launchOnce
        }
        val result = try {
            withContext(cpuDispatcher) { ConfigFileCrypto.decrypt(text, password) }
        } finally {
            password.fill('\u0000')
        }
        val message = when (result) {
            is ConfigFileCrypto.OpenResult.Ok -> {
                val previous = _state.value.local
                val saved = withContext(ioDispatcher) { runCatching { localStore.save(result.config, ConfigSource.FILE) }.isSuccess }
                if (saved) {
                    TechnikMessage.FileLoaded(result.config.devices.size, serverWins = previous?.source == ConfigSource.SERVER)
                } else {
                    TechnikMessage.Failed(AppError.STORAGE)
                }
            }
            ConfigFileCrypto.OpenResult.WrongPassword -> TechnikMessage.WrongPassword
            ConfigFileCrypto.OpenResult.InvalidFile -> TechnikMessage.InvalidFile
        }
        _state.update { it.copy(message = message) }
    }

    fun clearMessage() = _state.update { it.copy(message = null) }

    /** Nach einem Schreibvorgang lokal aktualisieren, damit die Liste sofort stimmt (Fehler hier ändern die Meldung nicht). */
    private suspend fun afterWrite(message: TechnikMessage): TechnikMessage {
        sync.refresh()
        return message
    }

    private suspend fun readText(read: () -> String?, maxBytes: Int): String? {
        val text = withContext(ioDispatcher) { runCatching(read).getOrNull() }
        val problem = when {
            text == null -> TechnikMessage.FileUnreadable
            text.length > maxBytes -> TechnikMessage.FileTooLarge
            else -> null
        }
        if (problem != null) _state.update { it.copy(message = problem) }
        return text.takeIf { problem == null }
    }

    private fun failed(e: Throwable): TechnikMessage = TechnikMessage.Failed((e as? AppException)?.error ?: AppError.UNKNOWN)

    /** Ein Vorgang zur Zeit; währenddessen sind die Knöpfe gesperrt. */
    private fun launchOnce(block: suspend () -> Unit) {
        if (_state.value.isBusy) return
        _state.update { it.copy(isBusy = true, message = null) }
        scope.launch {
            try {
                block()
            } finally {
                _state.update { it.copy(isBusy = false) }
            }
        }
    }

    private fun SyncOutcome.toMessage(): TechnikMessage = when (this) {
        SyncOutcome.UPDATED -> TechnikMessage.Synced
        SyncOutcome.NOTHING_ON_SERVER -> TechnikMessage.NothingOnServer
        SyncOutcome.FAILED -> TechnikMessage.SyncFailed
    }
}
