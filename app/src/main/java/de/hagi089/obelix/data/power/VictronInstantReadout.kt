package de.hagi089.obelix.data.power

import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Victron „Instant Readout“: Herstellerdaten (ohne die Company-ID 0x02E1) zerlegen und entschlüsseln.
 * Aufbau: `10 | Modell (2) | Typ | IV (2, LE) | erstes Schlüsselbyte | verschlüsselte Nutzdaten`.
 */
object VictronInstantReadout {
    const val COMPANY_ID = 0x02E1

    class Packet(val model: Int, val type: Int, val iv: Int, val keyCheck: Int, val encrypted: ByteArray)

    sealed interface Result {
        data class Ok(val readout: DeviceReadout) : Result

        /** Der Schlüssel muss mit [expectedFirstByte] beginnen. */
        data class KeyMismatch(val expectedFirstByte: Int) : Result

        /** Entschlüsselt, aber dieser Gerätetyp wird nicht ausgewertet. */
        data class Unsupported(val type: Int) : Result

        /** Kein gültiger Schlüssel (32 Hex-Zeichen). */
        data object InvalidKey : Result
    }

    fun parse(data: ByteArray): Packet? {
        if (data.size < 9 || data[0] != 0x10.toByte()) return null
        fun at(i: Int) = data[i].toInt() and 0xFF
        return Packet(
            model = at(2) or (at(3) shl 8),
            type = at(4),
            iv = at(5) or (at(6) shl 8),
            keyCheck = at(7),
            encrypted = data.copyOfRange(8, data.size),
        )
    }

    /** Entfernt alles außer Hex-Zeichen; nur genau 32 Zeichen sind gültig. */
    fun cleanKey(input: String?): String? {
        val hex = input.orEmpty().filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }.lowercase()
        return hex.takeIf { it.length == 32 }
    }

    /**
     * AES-128-CTR wie im Monitor: Startzähler = IV (2 Byte, little endian), mit Nullen auf 16 Byte aufgefüllt.
     * [key] ist der bereinigte Schlüssel aus [cleanKey].
     */
    fun decrypt(key: String, iv: Int, encrypted: ByteArray): ByteArray {
        val keyBytes = ByteArray(16) { key.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        val counter = ByteArray(16)
        counter[0] = iv.toByte()
        counter[1] = (iv shr 8).toByte()
        val cipher = Cipher.getInstance("AES/CTR/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(counter))
        return cipher.doFinal(encrypted)
    }

    fun read(packet: Packet, key: String?, smoothing: CurrentSmoothing?, nowMs: Long): Result {
        val hex = cleanKey(key) ?: return Result.InvalidKey
        if (hex.substring(0, 2).toInt(16) != packet.keyCheck) return Result.KeyMismatch(packet.keyCheck)
        val plain = decrypt(hex, packet.iv, packet.encrypted)
        val readout = VictronDecoder.decode(packet.type, plain, smoothing, nowMs)
        return if (readout == null) Result.Unsupported(packet.type) else Result.Ok(readout)
    }
}
