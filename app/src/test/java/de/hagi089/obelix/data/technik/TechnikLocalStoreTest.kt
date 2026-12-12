package de.hagi089.obelix.data.technik

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TechnikLocalStoreTest {

    private val config = TechnikConfig(listOf(victron(), sem()), updatedAtMillis = 5)

    @Test
    fun save_andReadAgainAfterRestart() {
        val box = FakeBox()
        val store = MapStore()
        TechnikLocalStore(box, store) { 1000 }.save(config, ConfigSource.SERVER)
        val again = TechnikLocalStore(box, store) { 2000 }
        assertEquals(LocalTechnik(config, ConfigSource.SERVER, 1000), again.current.value)
    }

    @Test
    fun nothingSecretIsStoredInPlainText() {
        val store = MapStore()
        TechnikLocalStore(FakeBox(), store).save(config, ConfigSource.FILE)
        assertTrue(store.map.isNotEmpty())
        assertFalse(store.map.values.any { it.contains(TEST_KEY) || it.contains("0000") || it.contains("Voltcraft") })
    }

    @Test
    fun clear_removesDataAndDestroysTheKey() {
        val box = FakeBox()
        val store = MapStore()
        val local = TechnikLocalStore(box, store)
        local.save(config, ConfigSource.SERVER)
        local.clear()
        assertNull(local.current.value)
        assertTrue(store.map.isEmpty())
        assertEquals(1, box.destroyed)
        assertNull(TechnikLocalStore(box, store).current.value)
    }

    @Test
    fun unreadableContent_isDiscarded() {
        val box = FakeBox()
        val store = MapStore()
        TechnikLocalStore(box, store).save(config, ConfigSource.SERVER)
        box.secret = 0x11 // z. B. Keystore-Schlüssel verloren
        assertNull(TechnikLocalStore(box, store).current.value)
        assertTrue(store.map.isEmpty())
        store.map["config"] = "kein base64 !!"
        store.map["meta"] = "SERVER|1"
        assertNull(TechnikLocalStore(box, store).current.value)
    }
}

class TechnikConfigSyncTest {

    private fun blocking(block: suspend () -> Unit) = kotlinx.coroutines.runBlocking { block() }

    @Test
    fun serverConfig_isStoredLocally_andReplacesAFileConfig() = blocking {
        val local = TechnikLocalStore(FakeBox(), MapStore())
        local.save(TechnikConfig(listOf(bms())), ConfigSource.FILE)
        val server = TechnikConfig(listOf(victron()), updatedAtMillis = 99)
        assertEquals(SyncOutcome.UPDATED, TechnikConfigSync(FakeTechnikRepository(load = Result.success(server)), local).refresh())
        assertEquals(server, local.current.value?.config)
        assertEquals(ConfigSource.SERVER, local.current.value?.source)
    }

    @Test
    fun nothingOnServer_orError_keepsTheLocalConfig() = blocking {
        val local = TechnikLocalStore(FakeBox(), MapStore())
        val fromFile = TechnikConfig(listOf(bms()))
        local.save(fromFile, ConfigSource.FILE)
        assertEquals(SyncOutcome.NOTHING_ON_SERVER, TechnikConfigSync(FakeTechnikRepository(load = Result.success(null)), local).refresh())
        assertEquals(fromFile, local.current.value?.config)
        assertEquals(SyncOutcome.FAILED, TechnikConfigSync(FakeTechnikRepository(load = Result.failure(RuntimeException())), local).refresh())
        assertEquals(fromFile, local.current.value?.config)
    }

    @Test
    fun emptyServerList_isAlsoTakenOver() = blocking {
        val local = TechnikLocalStore(FakeBox(), MapStore())
        local.save(TechnikConfig(listOf(bms())), ConfigSource.FILE)
        TechnikConfigSync(FakeTechnikRepository(load = Result.success(TechnikConfig(emptyList(), 1))), local).refresh()
        assertEquals(emptyList<TechnikDevice>(), local.current.value?.config?.devices)
    }
}
