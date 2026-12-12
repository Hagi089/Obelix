package de.hagi089.obelix.bluetooth

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import de.hagi089.obelix.data.technik.live.BluetoothAvailability
import de.hagi089.obelix.data.technik.live.bluetoothAvailability

/**
 * Bluetooth-Berechtigungen (Version 31).
 * - Android 12+: „Geräte in der Nähe“ = BLUETOOTH_SCAN (mit `neverForLocation`, kein Standort nötig) und BLUETOOTH_CONNECT.
 * - Android 11 und älter: Scannen braucht die genaue Standortberechtigung und eingeschalteten Standort.
 */
object BluetoothPermissions {

    fun required(): Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    fun granted(context: Context): Boolean =
        required().all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    fun availability(context: Context): BluetoothAvailability {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        val hasLe = context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val location = context.getSystemService(LocationManager::class.java)
        return bluetoothAvailability(
            hasAdapter = adapter != null && hasLe,
            permissionsGranted = granted(context),
            enabled = runCatching { adapter?.isEnabled == true }.getOrDefault(false),
            sdkInt = Build.VERSION.SDK_INT,
            locationOn = location != null && LocationManagerCompat.isLocationEnabled(location),
        )
    }
}
