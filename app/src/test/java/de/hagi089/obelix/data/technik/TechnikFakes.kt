package de.hagi089.obelix.data.technik

/** Ersatz für den Keystore: XOR mit einem Schlüssel, der „zerstört“ werden kann. */
internal class FakeBox : SecretBox {
    var secret: Byte = 0x5A
    var destroyed = 0
    override fun encrypt(plain: ByteArray) = byteArrayOf(1) + plain.map { (it.toInt() xor secret.toInt()).toByte() }
    override fun decrypt(sealed: ByteArray): ByteArray {
        require(sealed[0] == 1.toByte())
        return sealed.drop(1).map { (it.toInt() xor secret.toInt()).toByte() }.toByteArray()
    }
    override fun destroy() {
        destroyed++
        secret = (secret + 1).toByte()
    }
}

internal class MapStore : TextStore {
    val map = mutableMapOf<String, String>()
    override fun read(name: String) = map[name]
    override fun write(name: String, value: String?) {
        if (value == null) map.remove(name) else map[name] = value
    }
}

/**
 * Firestore-Ersatz: [devices] ist der Serverstand (null = Dokument fehlt). [load] überschreibt das Laden, [failWrite]
 * lässt das Schreiben scheitern (z. B. MEMBER ohne Recht). Wie Firestore: Wirft die Umwandlung, wird nichts geschrieben.
 */
internal class FakeTechnikRepository(
    var devices: List<TechnikDevice>? = null,
    var load: Result<TechnikConfig?>? = null,
    var failWrite: Throwable? = null,
) : TechnikRepository {
    var writes = 0
    var lastUid: String? = null

    override suspend fun load(): Result<TechnikConfig?> = load ?: Result.success(devices?.let { TechnikConfig(it, 1) })

    override suspend fun update(adminUid: String, transform: (List<TechnikDevice>) -> List<TechnikDevice>): Result<List<TechnikDevice>> {
        failWrite?.let { return Result.failure(it) }
        return runCatching {
            val next = transform(devices.orEmpty())
            require(TechnikValidator.isValid(next))
            devices = next
            writes++
            lastUid = adminUid
            next
        }
    }
}
