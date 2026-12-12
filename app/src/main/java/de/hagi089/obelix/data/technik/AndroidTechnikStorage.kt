package de.hagi089.obelix.data.technik

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AES-256-GCM mit einem Schlüssel im Android Keystore (verlässt das Gerät nie, nicht exportierbar).
 * Ablage: 12 Byte IV + verschlüsselter Text samt Prüfwert. Keine neue Bibliothek nötig.
 */
class KeystoreSecretBox(private val alias: String = ALIAS) : SecretBox {

    private fun keyStore(): KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

    private fun key(): SecretKey {
        (keyStore().getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    override fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key()) // IV erzeugt der Keystore selbst (zufällig)
        val iv = cipher.iv
        check(iv.size == IV_BYTES) { "Unerwartete IV-Länge" }
        return iv + cipher.doFinal(plain)
    }

    override fun decrypt(sealed: ByteArray): ByteArray {
        require(sealed.size > IV_BYTES) { "Zu kurz" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES))
        return cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)
    }

    override fun destroy() {
        keyStore().deleteEntry(alias)
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "obelix_technik"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}

/** Eigene SharedPreferences-Datei (nur verschlüsselte Inhalte; Auto-Backup ist in der App ohnehin aus). */
class SharedPrefsTextStore(context: Context, file: String = FILE) : TextStore {
    private val prefs = context.applicationContext.getSharedPreferences(file, Context.MODE_PRIVATE)

    override fun read(name: String): String? = prefs.getString(name, null)

    override fun write(name: String, value: String?) {
        val editor = prefs.edit()
        if (value == null) editor.remove(name) else editor.putString(name, value)
        editor.apply()
    }

    private companion object {
        const val FILE = "obelix_technik"
    }
}
