package de.hagi089.obelix.data.technik

import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Verschlüsselte Konfigurationsdatei (Zusatzweg zur Verteilung, Technik-Plan): AES-256-GCM, Schlüssel aus dem Passwort
 * per PBKDF2-HMAC-SHA256 mit zufälligem Salz. Der ADMIN erstellt die Datei und gibt Datei und Passwort getrennt weiter.
 *
 * Aufbau (JSON, Text):
 * `{"format":"obelix-technik","v":1,"kdf":"PBKDF2-HMAC-SHA256","iter":600000,"salt":<B64>,"iv":<B64>,"data":<B64>}`
 * `data` = verschlüsselte [TechnikJson]-Konfiguration samt 128-Bit-Prüfwert. Format, Version und Iterationen sind als
 * Zusatzdaten (AAD) gebunden: Wer sie verändert, bekommt beim Öffnen einen Fehler statt einer schwächeren Ableitung.
 *
 * Reine JVM-Logik (javax.crypto), läuft auf Android 8+ und in den Unit-Tests gleich.
 */
object ConfigFileCrypto {

    const val FORMAT = "obelix-technik"
    const val VERSION = 1
    const val KDF = "PBKDF2-HMAC-SHA256"

    /** Empfehlung OWASP (Password Storage Cheat Sheet) für PBKDF2-HMAC-SHA256. */
    const val ITERATIONS = 600_000

    /** Beim Lesen angenommener Bereich (schützt vor manipulierten Dateien, die das Handy minutenlang rechnen lassen). */
    val ACCEPTED_ITERATIONS = 100_000..2_000_000

    const val MIN_PASSWORD_LENGTH = 10
    const val MAX_FILE_BYTES = 64 * 1024

    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val KEY_BITS = 256

    sealed interface OpenResult {
        data class Ok(val config: TechnikConfig) : OpenResult

        /** Passwort falsch oder Datei verändert (GCM-Prüfwert passt nicht) – beides ist nicht unterscheidbar. */
        data object WrongPassword : OpenResult

        /** Keine OBELIX-Konfigurationsdatei oder unbekannte Version. */
        data object InvalidFile : OpenResult
    }

    private val json = Json { prettyPrint = true }

    fun isPasswordStrongEnough(password: CharArray): Boolean = password.size >= MIN_PASSWORD_LENGTH

    fun encrypt(
        config: TechnikConfig,
        password: CharArray,
        iterations: Int = ITERATIONS,
        random: SecureRandom = SecureRandom(),
    ): String {
        require(isPasswordStrongEnough(password)) { "Passwort zu kurz" }
        require(iterations in ACCEPTED_ITERATIONS) { "Iterationen außerhalb des Bereichs" }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        // Der Stand des Servers gehört nicht in die Datei.
        val plain = TechnikJson.encode(config.copy(updatedAtMillis = null)).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(aad(iterations))
        val data = cipher.doFinal(plain)
        val b64 = Base64.getEncoder()
        val root = JsonObject(
            linkedMapOf(
                "format" to JsonPrimitive(FORMAT),
                "v" to JsonPrimitive(VERSION),
                "kdf" to JsonPrimitive(KDF),
                "iter" to JsonPrimitive(iterations),
                "salt" to JsonPrimitive(b64.encodeToString(salt)),
                "iv" to JsonPrimitive(b64.encodeToString(iv)),
                "data" to JsonPrimitive(b64.encodeToString(data)),
            ),
        )
        return json.encodeToString(JsonObject.serializer(), root)
    }

    fun decrypt(text: String, password: CharArray): OpenResult {
        if (text.length > MAX_FILE_BYTES) return OpenResult.InvalidFile
        val root = runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return OpenResult.InvalidFile
        fun str(name: String) = (root[name] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
        if (str("format") != FORMAT || (root["v"] as? JsonPrimitive)?.intOrNull != VERSION || str("kdf") != KDF) {
            return OpenResult.InvalidFile
        }
        val iterations = (root["iter"] as? JsonPrimitive)?.intOrNull ?: return OpenResult.InvalidFile
        if (iterations !in ACCEPTED_ITERATIONS) return OpenResult.InvalidFile
        val b64 = Base64.getDecoder()
        val salt = str("salt")?.let { runCatching { b64.decode(it) }.getOrNull() } ?: return OpenResult.InvalidFile
        val iv = str("iv")?.let { runCatching { b64.decode(it) }.getOrNull() } ?: return OpenResult.InvalidFile
        val data = str("data")?.let { runCatching { b64.decode(it) }.getOrNull() } ?: return OpenResult.InvalidFile
        if (salt.size != SALT_BYTES || iv.size != IV_BYTES || data.size <= TAG_BITS / 8) return OpenResult.InvalidFile
        if (password.isEmpty()) return OpenResult.WrongPassword

        val plain = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(aad(iterations))
            cipher.doFinal(data)
        } catch (e: AEADBadTagException) {
            return OpenResult.WrongPassword
        } catch (e: GeneralSecurityException) {
            return OpenResult.WrongPassword
        }
        val config = TechnikJson.decode(String(plain, Charsets.UTF_8)) ?: return OpenResult.InvalidFile
        return OpenResult.Ok(config)
    }

    private fun aad(iterations: Int) = "$FORMAT|$VERSION|$KDF|$iterations".toByteArray(Charsets.UTF_8)

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
