package de.hagi089.obelix.data.power

/** Hilfen für die Technik-Tests (Testvektoren wie in tests/unit.js des Victron-Monitors). */
internal fun setBits(b: ByteArray, offset: Int, count: Int, value: Long) {
    for (i in 0 until count) {
        if ((value shr i) and 1L == 1L) {
            val p = offset + i
            b[p shr 3] = (b[p shr 3].toInt() or (1 shl (p and 7))).toByte()
        }
    }
}

internal fun twos(value: Long, width: Int): Long = if (value < 0) (1L shl width) + value else value

internal fun hexBytes(hex: String): ByteArray = ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

internal fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it.toInt() and 0xFF) }

internal fun u16(v: Int): IntArray = intArrayOf((v shr 8) and 255, v and 255)

internal fun jbdFrame(cmd: Int, data: IntArray): ByteArray {
    val head = intArrayOf(0xDD, cmd, 0, data.size) + data
    val checksum = (0x10000 - head.drop(2).sum()) and 0xFFFF
    return bytes(*(head + intArrayOf(checksum shr 8, checksum and 255, 0x77)))
}

internal fun semRaw(body: IntArray, short: Boolean = false): ByteArray {
    val checksum = (1 + body.sum()) and 255
    return bytes(0x0F, body.size + 1 - if (short) 2 else 0, *body, checksum, 0xFF, 0xFF)
}

internal fun DeviceReadout.metric(label: String): Metric? = metrics.firstOrNull { it.label == label }

internal fun DeviceReadout.text(label: String): String? = metric(label)?.let { "${it.value} ${it.unit}" }
