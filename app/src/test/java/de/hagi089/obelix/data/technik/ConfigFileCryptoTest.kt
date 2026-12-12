package de.hagi089.obelix.data.technik

import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigFileCryptoTest {

    // Schnellere Ableitung für die Tests (kleinster erlaubter Wert); die App nutzt ITERATIONS.
    private val fast = ConfigFileCrypto.ACCEPTED_ITERATIONS.first
    private val password = "Wohnmobil-2026".toCharArray()
    private val config = TechnikConfig(listOf(victron(), bms(), sem()), updatedAtMillis = 123)

    private fun file() = ConfigFileCrypto.encrypt(config, password, fast)

    @Test
    fun roundTrip_withCorrectPassword_withoutServerTimestamp() {
        val result = ConfigFileCrypto.decrypt(file(), password)
        assertEquals(ConfigFileCrypto.OpenResult.Ok(config.copy(updatedAtMillis = null)), result)
    }

    @Test
    fun defaultIterations_followOwasp() {
        assertEquals(600_000, ConfigFileCrypto.ITERATIONS)
        val text = ConfigFileCrypto.encrypt(config, password)
        assertEquals(600_000, Json.parseToJsonElement(text).jsonObject["iter"]!!.jsonPrimitive.content.toInt())
        assertTrue(ConfigFileCrypto.decrypt(text, password) is ConfigFileCrypto.OpenResult.Ok)
    }

    @Test
    fun wrongOrEmptyPassword() {
        assertEquals(ConfigFileCrypto.OpenResult.WrongPassword, ConfigFileCrypto.decrypt(file(), "Wohnmobil-2027".toCharArray()))
        assertEquals(ConfigFileCrypto.OpenResult.WrongPassword, ConfigFileCrypto.decrypt(file(), CharArray(0)))
    }

    @Test
    fun noSecretInPlainText_andEveryFileIsDifferent() {
        val a = file()
        val b = file()
        assertFalse(a.contains(TEST_KEY))
        assertFalse(a.contains("Voltcraft"))
        assertFalse(a.contains("0000\""))
        assertNotEquals(a, b) // zufälliges Salz und IV
    }

    @Test
    fun tamperedFile_isRejected() {
        val root = Json.parseToJsonElement(file()).jsonObject
        fun changed(name: String, value: JsonPrimitive) = JsonObject(root + (name to value)).toString()
        val data = Base64.getDecoder().decode(root["data"]!!.jsonPrimitive.content)
        data[0] = (data[0].toInt() xor 1).toByte()
        assertEquals(ConfigFileCrypto.OpenResult.WrongPassword, ConfigFileCrypto.decrypt(changed("data", JsonPrimitive(Base64.getEncoder().encodeToString(data))), password))
        // Iterationen gesenkt (gebunden als Zusatzdaten) → nicht zu öffnen
        assertEquals(ConfigFileCrypto.OpenResult.WrongPassword, ConfigFileCrypto.decrypt(changed("iter", JsonPrimitive(fast + 1)), password))
        // außerhalb des erlaubten Bereichs → gar nicht erst rechnen
        assertEquals(ConfigFileCrypto.OpenResult.InvalidFile, ConfigFileCrypto.decrypt(changed("iter", JsonPrimitive(1000)), password))
        assertEquals(ConfigFileCrypto.OpenResult.InvalidFile, ConfigFileCrypto.decrypt(changed("iter", JsonPrimitive(50_000_000)), password))
    }

    @Test
    fun foreignFiles_areInvalid() {
        assertEquals(ConfigFileCrypto.OpenResult.InvalidFile, ConfigFileCrypto.decrypt("kein json", password))
        assertEquals(ConfigFileCrypto.OpenResult.InvalidFile, ConfigFileCrypto.decrypt("""{"keys":{"A":"$TEST_KEY"}}""", password))
        assertEquals(ConfigFileCrypto.OpenResult.InvalidFile, ConfigFileCrypto.decrypt(file().replace("\"v\": 1", "\"v\": 2"), password))
        assertEquals(ConfigFileCrypto.OpenResult.InvalidFile, ConfigFileCrypto.decrypt(file().replace("\"salt\": \"", "\"salt\": \"AAAA"), password))
        assertEquals(ConfigFileCrypto.OpenResult.InvalidFile, ConfigFileCrypto.decrypt("x".repeat(ConfigFileCrypto.MAX_FILE_BYTES + 1), password))
    }

    @Test
    fun passwordRules() {
        assertFalse(ConfigFileCrypto.isPasswordStrongEnough("kurz".toCharArray()))
        assertFalse(ConfigFileCrypto.isPasswordStrongEnough("123456789".toCharArray()))
        assertTrue(ConfigFileCrypto.isPasswordStrongEnough("1234567890".toCharArray()))
        assertTrue(runCatching { ConfigFileCrypto.encrypt(config, "kurz".toCharArray(), fast) }.isFailure)
    }

    @Test
    fun umlautsInThePassword_work() {
        val pw = "Grüße-aus-Ötztal".toCharArray()
        val text = ConfigFileCrypto.encrypt(config, pw, fast)
        assertTrue(ConfigFileCrypto.decrypt(text, pw) is ConfigFileCrypto.OpenResult.Ok)
    }
}
