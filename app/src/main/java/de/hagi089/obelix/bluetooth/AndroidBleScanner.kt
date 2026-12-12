package de.hagi089.obelix.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context

/** Eine Funkmeldung, wie die Logik sie braucht. Herstellerdaten je Company-ID ohne die zwei ID-Bytes. */
class ScanEvent(val address: String, val name: String?, val rssi: Int, val manufacturerData: Map<Int, ByteArray>)

/**
 * BLE-Scan im Vordergrund (nur solange der Technik-Bereich offen ist, kein Hintergrund). Ohne Filter, weil Victron-Geräte
 * keinen festen Dienst und keinen festen Namen haben; Android liefert Scans ohne Filter nur bei eingeschaltetem
 * Bildschirm – genau so ist es gewollt.
 */
class AndroidBleScanner(context: Context) {

    private val appContext = context.applicationContext
    private var callback: ScanCallback? = null

    /** Startet den Scan. false, wenn Bluetooth oder die Berechtigung fehlt. */
    @SuppressLint("MissingPermission") // geprüft über BluetoothPermissions.granted
    fun start(onEvent: (ScanEvent) -> Unit, onFailed: (Int) -> Unit): Boolean {
        if (callback != null) return true
        if (!BluetoothPermissions.granted(appContext)) return false
        val scanner = appContext.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner ?: return false
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) = deliver(result)

            override fun onBatchScanResults(results: MutableList<ScanResult>) = results.forEach(::deliver)

            override fun onScanFailed(errorCode: Int) {
                callback = null
                onFailed(errorCode)
            }

            private fun deliver(result: ScanResult) {
                val record = result.scanRecord
                val raw = record?.manufacturerSpecificData
                val data = HashMap<Int, ByteArray>()
                if (raw != null) for (i in 0 until raw.size()) data[raw.keyAt(i)] = raw.valueAt(i).copyOf()
                onEvent(ScanEvent(result.device.address, record?.deviceName, result.rssi, data))
            }
        }
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setReportDelay(0)
            .build()
        return runCatching { scanner.startScan(null, settings, cb) }
            .onSuccess { callback = cb }
            .isSuccess
    }

    @SuppressLint("MissingPermission") // ohne Berechtigung wurde nie gestartet; Fehler beim Stoppen sind egal
    fun stop() {
        val cb = callback ?: return
        callback = null
        runCatching { appContext.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner?.stopScan(cb) }
    }

    val isScanning: Boolean get() = callback != null
}
