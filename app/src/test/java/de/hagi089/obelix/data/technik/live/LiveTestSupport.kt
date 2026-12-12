package de.hagi089.obelix.data.technik.live

import de.hagi089.obelix.data.power.JbdBms
import de.hagi089.obelix.data.power.Sem6000
import de.hagi089.obelix.data.power.VictronInstantReadout
import de.hagi089.obelix.data.power.bytes
import de.hagi089.obelix.data.power.jbdFrame
import de.hagi089.obelix.data.power.semRaw
import de.hagi089.obelix.data.power.setBits
import de.hagi089.obelix.data.power.u16
import de.hagi089.obelix.data.technik.DeviceKind
import de.hagi089.obelix.data.technik.TEST_KEY

/** Zeichnet alle Aufrufe auf; jede Anfrage wird zusätzlich gegen die Sende-Sperre geprüft. */
internal class FakePort : GattPort {
    sealed interface Call {
        data class Connect(val id: String, val address: String, val kind: DeviceKind) : Call
        data class Write(val id: String, val request: List<Byte>) : Call
        data class Disconnect(val id: String) : Call
    }

    val calls = mutableListOf<Call>()

    override fun connect(id: String, address: String, kind: DeviceKind) {
        calls += Call.Connect(id, address, kind)
    }

    /** Antwort von [write]; false simuliert „Android hat die Anfrage nicht angenommen“. */
    var writeAccepted = true

    override fun write(id: String, request: ByteArray): Boolean {
        calls += Call.Write(id, request.toList())
        return writeAccepted
    }

    override fun disconnect(id: String) {
        calls += Call.Disconnect(id)
    }

    fun connects() = calls.filterIsInstance<Call.Connect>()
    fun writes() = calls.filterIsInstance<Call.Write>().map { it.request }
    fun disconnects() = calls.filterIsInstance<Call.Disconnect>()
    fun clear() = calls.clear()
}

internal val BASIC = JbdBms.basicRequest().toList()
internal val CELLS = JbdBms.cellsRequest().toList()
internal val MEASURE = Sem6000.measureRequest().toList()
internal val DAY = Sem6000.dayRequest().toList()
internal val YEAR = Sem6000.yearRequest().toList()

internal const val BMS_ADDRESS = "AA:BB:CC:DD:EE:01"
internal const val SEM_ADDRESS = "AA:BB:CC:DD:EE:02"
internal const val VICTRON_ADDRESS = "AA:BB:CC:DD:EE:03"

/** Basisdaten des Akkus (13,28 V, Ladezustand [soc], 4 Zellen, eine Temperatur), wie im JbdBmsTest. */
internal fun bmsBasicFrame(soc: Int = 78, centiAmps: Int = 185) = jbdFrame(
    3,
    u16(1328) + u16(centiAmps and 0xFFFF) + u16(soc * 200) + u16(20000) + u16(23) +
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, soc, 3, 4, 1) + u16(2731 + 145),
)

internal fun bmsCellsFrame(vararg millivolts: Int) = jbdFrame(4, millivolts.flatMap { u16(it).toList() }.toIntArray())

internal val SEM_LOGIN_OK = semRaw(intArrayOf(0x17, 0x00, 0x00))
internal val SEM_LOGIN_REJECTED = semRaw(intArrayOf(0x17, 0x00, 0x01))
internal val SEM_MEASURE = semRaw(intArrayOf(0x04, 0x00, 1, 0x06, 0x49, 0x60, 231, 0x07, 0x44, 50, 0, 0, 0x96, 0xD1), short = true)

/** Victron-Solar-Datensatz (Ladezustand 3 = „Laden“), verschlüsselt mit dem Testschlüssel. */
internal fun victronSolarMessage(type: Int = 0x01, keyCheck: Int = 0x01, iv: Int = 0x1234): ByteArray {
    val plain = ByteArray(12).also {
        setBits(it, 0, 8, 3)
        setBits(it, 64, 16, 38)
        setBits(it, 80, 9, 0x1FF)
    }
    return bytes(0x10, 0x00, 0xA0, 0xA0, type, iv and 255, iv shr 8, keyCheck) + VictronInstantReadout.decrypt(TEST_KEY, iv, plain)
}

internal fun victronData(message: ByteArray = victronSolarMessage()) = mapOf(VictronInstantReadout.COMPANY_ID to message)
