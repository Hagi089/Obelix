package de.hagi089.obelix.data.technik

/** Nur Testschlüssel und Test-PIN, nie echte Werte (Sicherheitsregel des Monitors, Abschnitt 8). */
internal const val TEST_KEY = "0123456789abcdef0123456789abcdef"
internal const val TEST_KEY_2 = "fedcba9876543210fedcba9876543210"

internal fun victron(id: String = "v1", name: String = "SmartSolar HQ1", label: String = "Solar", key: String? = TEST_KEY) =
    TechnikDevice(id, name, label, DeviceKind.VICTRON, key = key)

internal fun bms(id: String = "b1", name: String = "DP04S007L4S100A", label: String = "Lithium") =
    TechnikDevice(id, name, label, DeviceKind.BMS)

internal fun sem(id: String = "s1", name: String = "Voltcraft", label: String = "230 Volt", pin: String? = "0000") =
    TechnikDevice(id, name, label, DeviceKind.SEM, pin = pin)

/** Zählt die IDs hoch: id-1, id-2, … */
internal fun idSequence(): () -> String {
    var n = 0
    return { "id-${++n}" }
}
