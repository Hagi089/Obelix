package de.hagi089.obelix.data.power

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VictronInstantReadoutTest {

    /** Nur Testschlüssel, nie ein echter. */
    private val key = "0123456789abcdef0123456789abcdef"

    private fun solarPlain() = ByteArray(12).also {
        setBits(it, 0, 8, 3)
        setBits(it, 64, 16, 38)
        setBits(it, 80, 9, 0x1FF)
    }

    /** CTR ist symmetrisch: Verschlüsseln ist derselbe Vorgang wie Entschlüsseln. */
    private fun message(type: Int, plain: ByteArray, iv: Int = 0x1234): ByteArray =
        bytes(0x10, 0x00, 0xA0, 0xA0, type, iv and 255, iv shr 8, 0x01) +
            VictronInstantReadout.decrypt(key, iv, plain)

    @Test
    fun parsesHeader() {
        val p = VictronInstantReadout.parse(message(1, solarPlain(), 0xBEEF))!!
        assertEquals(0xA0A0, p.model)
        assertEquals(1, p.type)
        assertEquals(0xBEEF, p.iv)
        assertEquals(1, p.keyCheck)
        assertEquals(12, p.encrypted.size)
    }

    @Test
    fun rejectsShortOrForeignData() {
        assertNull(VictronInstantReadout.parse(ByteArray(8)))
        assertNull(VictronInstantReadout.parse(ByteArray(20)))
    }

    @Test
    fun decryptsAndDecodes() {
        val plain = solarPlain()
        val p = VictronInstantReadout.parse(message(1, plain))!!
        assertArrayEquals(plain, VictronInstantReadout.decrypt(key, p.iv, p.encrypted))
        val result = VictronInstantReadout.read(p, key.uppercase(), null, 0)
        assertEquals("38 W", (result as VictronInstantReadout.Result.Ok).readout.text("PV-Leistung"))
    }

    @Test
    fun wrongOrMissingKey() {
        val p = VictronInstantReadout.parse(message(1, solarPlain()))!!
        assertEquals(VictronInstantReadout.Result.KeyMismatch(1), VictronInstantReadout.read(p, "ff".repeat(16), null, 0))
        assertEquals(VictronInstantReadout.Result.InvalidKey, VictronInstantReadout.read(p, "abc", null, 0))
        assertEquals(VictronInstantReadout.Result.InvalidKey, VictronInstantReadout.read(p, null, null, 0))
    }

    @Test
    fun unsupportedType() {
        val p = VictronInstantReadout.parse(message(0x04, ByteArray(12)))!!
        assertTrue(VictronInstantReadout.read(p, key, null, 0) is VictronInstantReadout.Result.Unsupported)
    }

    @Test
    fun cleansKey() {
        assertEquals("0f1e2d3c4b5a69788796a5b4c3d2e1f0", VictronInstantReadout.cleanKey(" 0F1E 2D3C4B5A69788796A5B4C3D2E1F0 "))
        assertNull(VictronInstantReadout.cleanKey("abc"))
    }
}
