package de.hagi089.obelix.ui.settings

import de.hagi089.obelix.core.error.AppError
import de.hagi089.obelix.core.error.AppException
import de.hagi089.obelix.data.technik.ConfigFileCrypto
import de.hagi089.obelix.data.technik.ConfigSource
import de.hagi089.obelix.data.technik.DeviceKind
import de.hagi089.obelix.data.technik.DeviceProblem
import de.hagi089.obelix.data.technik.FakeBox
import de.hagi089.obelix.data.technik.FakeTechnikRepository
import de.hagi089.obelix.data.technik.MapStore
import de.hagi089.obelix.data.technik.TEST_KEY
import de.hagi089.obelix.data.technik.TechnikConfig
import de.hagi089.obelix.data.technik.TechnikConfigSync
import de.hagi089.obelix.data.technik.TechnikDevice
import de.hagi089.obelix.data.technik.TechnikLocalStore
import de.hagi089.obelix.data.technik.bms
import de.hagi089.obelix.data.technik.sem
import de.hagi089.obelix.data.technik.victron
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TechnikViewModelTest {

    private val repo = FakeTechnikRepository()
    private val local = TechnikLocalStore(FakeBox(), MapStore())

    private fun viewModel() = TechnikViewModel(
        repository = repo,
        localStore = local,
        sync = TechnikConfigSync(repo, local),
        uid = "admin",
        ioDispatcher = Dispatchers.Unconfined,
        cpuDispatcher = Dispatchers.Unconfined,
        scopeOverride = CoroutineScope(Dispatchers.Unconfined),
    )

    private val monitorFile = """{"keys":{"SmartShunt HQ1":"$TEST_KEY"},"names":{"SmartShunt HQ1":"AGM","Voltcraft":"230 Volt","Unbekannt":"X"}}"""

    @Test
    fun refresh_storesTheServerConfigLocally_orReportsWhyNot() {
        val vm = viewModel()
        vm.refresh()
        assertEquals(TechnikMessage.NothingOnServer, vm.state.value.message)
        repo.devices = listOf(victron())
        vm.refresh()
        assertEquals(TechnikMessage.Synced, vm.state.value.message)
        assertEquals(listOf(victron()), vm.state.value.local?.config?.devices)
        assertEquals(ConfigSource.SERVER, vm.state.value.local?.source)
        repo.load = Result.failure(IOException())
        vm.refresh()
        assertEquals(TechnikMessage.SyncFailed, vm.state.value.message)
        assertEquals(listOf(victron()), vm.state.value.local?.config?.devices) // bleibt
        assertFalse(vm.state.value.isBusy)
    }

    @Test
    fun importMonitorFile_writesToTheServer_andUpdatesTheLocalList() {
        val vm = viewModel()
        vm.importMonitorFile { monitorFile }
        assertEquals(TechnikMessage.Imported(added = 2, updated = 0, invalidKeys = emptyList(), skipped = listOf("Unbekannt")), vm.state.value.message)
        assertEquals("admin", repo.lastUid)
        assertEquals(setOf(DeviceKind.VICTRON, DeviceKind.SEM), repo.devices!!.map { it.kind }.toSet())
        assertEquals(repo.devices, vm.state.value.local?.config?.devices)
    }

    @Test
    fun importMonitorFile_problems_writeNothing() {
        val vm = viewModel()
        vm.importMonitorFile { "{kaputt" }
        assertEquals(TechnikMessage.ImportNotJson, vm.state.value.message)
        vm.importMonitorFile { "{}" }
        assertEquals(TechnikMessage.ImportUnknownFormat, vm.state.value.message)
        vm.importMonitorFile { null }
        assertEquals(TechnikMessage.FileUnreadable, vm.state.value.message)
        vm.importMonitorFile { "x".repeat(20_001) }
        assertEquals(TechnikMessage.FileTooLarge, vm.state.value.message)
        vm.importMonitorFile { throw IOException() }
        assertEquals(TechnikMessage.FileUnreadable, vm.state.value.message)
        assertEquals(0, repo.writes)
    }

    @Test
    fun memberWithoutPermission_getsTheMappedError() {
        repo.failWrite = AppException(AppError.PERMISSION_DENIED)
        val vm = viewModel()
        vm.importMonitorFile { monitorFile }
        assertEquals(TechnikMessage.Failed(AppError.PERMISSION_DENIED), vm.state.value.message)
        vm.saveDevice(bms())
        assertEquals(TechnikMessage.Failed(AppError.PERMISSION_DENIED), vm.state.value.message)
    }

    @Test
    fun saveDevice_addsOrReplaces_deleteRemoves() {
        val vm = viewModel()
        assertEquals(setOf(DeviceProblem.KEY_MISSING), vm.validate(victron(key = null)))
        vm.saveDevice(victron(key = null)) // ungültig → nichts
        assertEquals(0, repo.writes)
        vm.saveDevice(victron(key = "01234567 89ABCDEF 01234567 89abcdef")) // wird gesäubert
        assertEquals(TechnikMessage.DeviceSaved, vm.state.value.message)
        assertEquals(TEST_KEY, repo.devices!!.single().key)
        vm.saveDevice(victron(label = "Neu"))
        assertEquals("Neu", repo.devices!!.single().label)
        vm.saveDevice(sem())
        assertEquals(2, vm.state.value.local?.config?.devices?.size)
        vm.deleteDevice("v1")
        assertEquals(TechnikMessage.DeviceDeleted, vm.state.value.message)
        assertEquals(listOf(sem()), repo.devices)
    }

    @Test
    fun saveDevice_duplicateNameOrTooMany_isRejected() {
        repo.devices = (1..12).map { victron(id = "d$it", name = "Gerät $it") }
        val vm = viewModel()
        vm.saveDevice(bms(id = "neu"))
        assertEquals(TechnikMessage.TooManyDevices, vm.state.value.message)
        repo.devices = listOf(victron())
        vm.saveDevice(victron(id = "zweites")) // gleicher BLE-Name
        assertEquals(TechnikMessage.Failed(AppError.CONFLICT), vm.state.value.message)
        assertEquals(1, repo.devices!!.size)
    }

    @Test
    fun encryptedFile_roundTrip_toAnotherDevice() {
        repo.devices = listOf(victron(), bms(), sem())
        val admin = viewModel()
        admin.refresh()
        val out = ByteArrayOutputStream()
        val pw = "Wohnmobil-2026".toCharArray()
        admin.createEncryptedFile(pw, "Wohnmobil-2026".toCharArray()) { out }
        assertEquals(TechnikMessage.FileCreated(3), admin.state.value.message)
        assertArrayEquals(CharArray(pw.size), pw) // Passwort überschrieben

        // anderes Gerät ohne Serverkonfiguration
        val otherRepo = FakeTechnikRepository()
        val otherLocal = TechnikLocalStore(FakeBox(), MapStore())
        val other = TechnikViewModel(otherRepo, otherLocal, TechnikConfigSync(otherRepo, otherLocal), "member",
            Dispatchers.Unconfined, Dispatchers.Unconfined, CoroutineScope(Dispatchers.Unconfined))
        other.loadEncryptedFile("falsch-falsch".toCharArray()) { out.toString(Charsets.UTF_8) }
        assertEquals(TechnikMessage.WrongPassword, other.state.value.message)
        other.loadEncryptedFile("Wohnmobil-2026".toCharArray()) { out.toString(Charsets.UTF_8) }
        assertEquals(TechnikMessage.FileLoaded(3, serverWins = false), other.state.value.message)
        assertEquals(ConfigSource.FILE, otherLocal.current.value?.source)
        assertEquals(listOf(victron(), bms(), sem()), otherLocal.current.value?.config?.devices)
        assertEquals(0, otherRepo.writes) // die Datei ändert nie den Server
    }

    @Test
    fun loadFile_overAServerConfig_warnsThatTheServerWinsLater() {
        repo.devices = listOf(victron())
        val vm = viewModel()
        vm.refresh()
        val text = ConfigFileCrypto.encrypt(TechnikConfig(listOf(bms())), "1234567890".toCharArray(), ConfigFileCrypto.ACCEPTED_ITERATIONS.first)
        vm.loadEncryptedFile("1234567890".toCharArray()) { text }
        assertEquals(TechnikMessage.FileLoaded(1, serverWins = true), vm.state.value.message)
        vm.loadEncryptedFile("1234567890".toCharArray()) { "kein json" }
        assertEquals(TechnikMessage.InvalidFile, vm.state.value.message)
    }

    @Test
    fun createFile_checksPasswordAndContent_andStorageErrors() {
        val vm = viewModel()
        vm.createEncryptedFile("1234567890".toCharArray(), "1234567890".toCharArray()) { ByteArrayOutputStream() }
        assertEquals(TechnikMessage.NothingToExport, vm.state.value.message)
        repo.devices = listOf(victron())
        vm.refresh()
        vm.createEncryptedFile("kurz".toCharArray(), "kurz".toCharArray()) { ByteArrayOutputStream() }
        assertEquals(TechnikMessage.PasswordTooShort, vm.state.value.message)
        vm.createEncryptedFile("1234567890".toCharArray(), "1234567891".toCharArray()) { ByteArrayOutputStream() }
        assertEquals(TechnikMessage.PasswordMismatch, vm.state.value.message)
        vm.createEncryptedFile("1234567890".toCharArray(), "1234567890".toCharArray()) { null }
        assertEquals(TechnikMessage.Failed(AppError.STORAGE), vm.state.value.message)
        assertTrue(vm.validate(TechnikDevice("x", "n", "l", DeviceKind.BMS)).isEmpty())
    }
}
