package de.hagi089.obelix.data.power

internal fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }
