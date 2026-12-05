package com.example.bluetoothfinder

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class BleDevice(
    val address: String,
    val name: String?,
    val type: DeviceType,
    val manufacturer: String?,
    val rssi: Float,      // utjämnad signalstyrka (dBm)
    val rawRssi: Int,     // senaste råa mätvärdet (dBm), används för riktning
    val lastSeen: Long
)

/** Namn att visa när enheten saknar eget namn. */
fun BleDevice.displayName(): String =
    if (type == DeviceType.OTHER) manufacturer ?: "Okänd enhet" else type.label

/** Undertext: typ, eller tillverkare för enheter utan särskild typ. */
fun BleDevice.subtitle(): String =
    if (type == DeviceType.OTHER) manufacturer ?: "Okänd tillverkare" else type.label

class BleScanner(context: Context) {

    private val adapter =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter

    init {
        ManufacturerNames.load(context.applicationContext)
    }

    private val _devices = MutableStateFlow<Map<String, BleDevice>>(emptyMap())
    val devices: StateFlow<Map<String, BleDevice>> = _devices

    private var scanning = false
    private val alpha = 0.3f          // lägre = jämnare men trögare
    private val staleMs = 30_000L     // släng enheter vi inte sett på 30 s

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val now = System.currentTimeMillis()
            val address = result.device.address
            val prev = _devices.value[address]
            val found = DeviceClassifier.classify(result.scanRecord)
            // Behåll tidigare typ om detta paket saknar identifierande data
            val type = if (found == DeviceType.OTHER && prev != null) prev.type else found
            val manufacturer = DeviceClassifier.manufacturerId(result.scanRecord)
                ?.let { ManufacturerNames.nameOf(it) } ?: prev?.manufacturer
            val smoothed = if (prev == null) result.rssi.toFloat()
            else prev.rssi + alpha * (result.rssi - prev.rssi)

            val updated = BleDevice(
                address = address,
                name = result.scanRecord?.deviceName ?: prev?.name,
                type = type,
                manufacturer = manufacturer,
                rssi = smoothed,
                rawRssi = result.rssi,
                lastSeen = now
            )
            _devices.value = (_devices.value + (address to updated))
                .filterValues { now - it.lastSeen < staleMs }
        }
    }

    @SuppressLint("MissingPermission") // behörighet kontrolleras i MainActivity
    fun start() {
        if (scanning) return
        val scanner = adapter?.bluetoothLeScanner ?: return
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        scanner.startScan(null, settings, callback)
        scanning = true
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        if (!scanning) return
        adapter?.bluetoothLeScanner?.stopScan(callback)
        scanning = false
    }
}