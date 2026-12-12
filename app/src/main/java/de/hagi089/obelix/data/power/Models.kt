package de.hagi089.obelix.data.power

/**
 * Bereich „Technik“ (Thread 1, Bluetooth-Kern): Kotlin-Port des PURE-Blocks aus `app.js` des Repos
 * `Hagi089/victron-monitor`. Die Anzeige- und Rechenregeln sind vom Benutzer festgelegt (DOKUMENTATION.md des
 * Monitors, Abschnitt 5) und dürfen nicht ohne Rückfrage geändert werden.
 *
 * Alles hier ist reine Logik ohne Android und ohne Funk. Die Bezeichnungen sind wie im Monitor fertige deutsche
 * Texte, damit beide dieselben Werte zeigen.
 */
enum class Level { NONE, OK, WARN, BAD }

/** Ein Messwert: Bezeichnung, fertig formatierter Text, Einheit, Warnstufe. */
data class Metric(val label: String, val value: String, val unit: String, val level: Level = Level.NONE)

/**
 * Eine Geräteansicht. **Der erste Eintrag in [metrics] ist der große Hauptwert.**
 * [plausible] und [check] dienen der Schlüsselprüfung beim Einrichten.
 */
data class DeviceReadout(
    val stateText: String,
    val stateLevel: Level,
    val alarm: String,
    val metrics: List<Metric>,
    val info: String = "",
    val plausible: Boolean = true,
    val check: String = "",
)
