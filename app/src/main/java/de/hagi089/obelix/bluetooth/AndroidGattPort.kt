package de.hagi089.obelix.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import de.hagi089.obelix.data.technik.DeviceKind
import de.hagi089.obelix.data.technik.live.GattPort
import java.util.UUID

/** Rückmeldungen der GATT-Verbindungen (kommen auf einem Binder-Thread an). */
interface GattEvents {
    fun onReady(id: String)
    fun onBytes(id: String, bytes: ByteArray)
    fun onDisconnected(id: String)
    fun onFailed(id: String)
}

/**
 * GATT für Akku (JBD, Dienst FF00, Notify FF01, Write FF02) und Stecker (SEM6000, Dienst FFF0, Write FFF3, Notify FFF4),
 * siehe DOKUMENTATION.md Abschnitt 4 des Monitors. Je Gerät höchstens eine Verbindung; Rückmeldungen einer alten
 * Verbindung werden ignoriert. Trennen schließt sofort (`close`), damit Akku und Stecker für andere Apps frei werden.
 *
 * Die Sende-Sperre prüft der Aufrufer ([de.hagi089.obelix.data.technik.live.SendGuard]); diese Klasse sendet, was sie bekommt.
 */
class AndroidGattPort(context: Context, private val events: GattEvents) : GattPort {

    private val appContext = context.applicationContext

    private class Conn(val gatt: BluetoothGatt, val kind: DeviceKind) {
        var write: BluetoothGattCharacteristic? = null
        /** Ausgehandelte Paketgröße (nur zur Anzeige in der Diagnose). */
        @Volatile var mtu: Int = DEFAULT_MTU
    }

    /** Ausgehandelte Paketgröße der Verbindung [id] (Diagnose); null ohne Verbindung. */
    override fun mtu(id: String): Int? = synchronized(conns) { conns[id]?.mtu }

    private val conns = HashMap<String, Conn>()

    @SuppressLint("MissingPermission") // Controller verbindet nur mit Berechtigung (BluetoothPermissions.granted)
    override fun connect(id: String, address: String, kind: DeviceKind) {
        disconnect(id)
        if (!BluetoothPermissions.granted(appContext)) return events.onFailed(id)
        val adapter = appContext.getSystemService(BluetoothManager::class.java)?.adapter ?: return events.onFailed(id)
        val device = runCatching { adapter.getRemoteDevice(address) }.getOrNull() ?: return events.onFailed(id)
        val gatt = runCatching { device.connectGatt(appContext, false, callback(id), BluetoothDevice.TRANSPORT_LE) }.getOrNull()
        synchronized(conns) {
            if (gatt != null) conns[id] = Conn(gatt, kind)
        }
        if (gatt == null) events.onFailed(id)
    }

    @SuppressLint("MissingPermission")
    override fun write(id: String, request: ByteArray): Boolean {
        val conn = synchronized(conns) { conns[id] } ?: return false
        val ch = conn.write ?: return false
        val type = if (ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        }
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                conn.gatt.writeCharacteristic(ch, request, type) == BluetoothStatusCodes.SUCCESS
            } else {
                writeLegacy(conn.gatt, ch, request, type)
            }
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    override fun disconnect(id: String) {
        val conn = synchronized(conns) { conns.remove(id) } ?: return
        runCatching { conn.gatt.disconnect() }
        runCatching { conn.gatt.close() }
    }

    /** Alle Verbindungen schließen (beim Verlassen des Technik-Bereichs). */
    fun disconnectAll() {
        synchronized(conns) { conns.keys.toList() }.forEach(::disconnect)
    }

    private fun current(id: String, gatt: BluetoothGatt): Conn? = synchronized(conns) { conns[id]?.takeIf { it.gatt === gatt } }

    private fun callback(id: String) = object : BluetoothGattCallback() {

        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (current(id, gatt) == null) {
                runCatching { gatt.close() }
                return
            }
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                // Größere Pakete anfordern (wie iOS es von selbst tut): Mit der Standardgröße (23 Byte) kamen vom
                // Stecker bei Tages- und Jahresverlauf nur die ersten 20 von 55 Byte an (Diagnose Version 38).
                // Weiter geht es in onMtuChanged; lehnt Android die Anfrage ab, gleich mit der Dienstsuche.
                val asked = runCatching { gatt.requestMtu(MTU) }.getOrDefault(false)
                if (!asked && !gatt.discoverServices()) fail(gatt)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                synchronized(conns) { conns.remove(id) }
                runCatching { gatt.close() }
                events.onDisconnected(id)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            val conn = current(id, gatt) ?: return
            conn.mtu = if (status == BluetoothGatt.GATT_SUCCESS) mtu else DEFAULT_MTU
            // Auch wenn das Gerät die größere MTU ablehnt: mit der Standardgröße weitermachen.
            if (!gatt.discoverServices()) fail(gatt)
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val conn = current(id, gatt) ?: return
            val uuids = if (conn.kind == DeviceKind.BMS) BMS else SEM
            val service = gatt.getService(uuids.service)
            val notify = service?.getCharacteristic(uuids.notify)
            val write = service?.getCharacteristic(uuids.write)
            if (status != BluetoothGatt.GATT_SUCCESS || notify == null || write == null) return fail(gatt)
            conn.write = write
            if (!gatt.setCharacteristicNotification(notify, true)) return fail(gatt)
            val cccd = notify.getDescriptor(CCCD)
            if (cccd == null) {
                // Ohne Beschreiber gibt es nichts einzuschalten; manche Geräte senden trotzdem.
                events.onReady(id)
                return
            }
            val value = if (notify.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) {
                BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            } else {
                BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            }
            val started = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeDescriptor(cccd, value) == BluetoothStatusCodes.SUCCESS
                } else {
                    writeDescriptorLegacy(gatt, cccd, value)
                }
            }.getOrDefault(false)
            if (!started) fail(gatt)
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            current(id, gatt) ?: return
            if (status == BluetoothGatt.GATT_SUCCESS) events.onReady(id) else fail(gatt)
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            current(id, gatt) ?: return
            events.onBytes(id, value.copyOf())
        }

        @Deprecated("Bis Android 12L")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            current(id, gatt) ?: return
            @Suppress("DEPRECATION")
            val value = characteristic.value ?: return
            events.onBytes(id, value.copyOf())
        }

        private fun fail(gatt: BluetoothGatt) {
            if (current(id, gatt) == null) return
            disconnect(id)
            events.onFailed(id)
        }
    }

    private class Uuids(val service: UUID, val notify: UUID, val write: UUID)

    private companion object {
        val BMS = Uuids(uuid("ff00"), uuid("ff01"), uuid("ff02"))
        val SEM = Uuids(uuid("fff0"), uuid("fff4"), uuid("fff3"))
        val CCCD: UUID = uuid("2902")
        const val MTU = 247
        const val DEFAULT_MTU = 23

        fun uuid(short: String): UUID = UUID.fromString("0000$short-0000-1000-8000-00805f9b34fb")

        @SuppressLint("MissingPermission")
        @Suppress("DEPRECATION")
        fun writeLegacy(gatt: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray, type: Int): Boolean {
            ch.writeType = type
            ch.value = value
            return gatt.writeCharacteristic(ch)
        }

        @SuppressLint("MissingPermission")
        @Suppress("DEPRECATION")
        fun writeDescriptorLegacy(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, value: ByteArray): Boolean {
            descriptor.value = value
            return gatt.writeDescriptor(descriptor)
        }
    }
}
