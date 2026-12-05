package com.example.bluetoothfinder

import android.bluetooth.le.ScanRecord
import android.os.ParcelUuid

enum class DeviceType(val label: String) {
    AIRTAG_FINDMY("AirTag / Find My"),
    AIRPODS("AirPods"),
    APPLE("Apple (övrig)"),
    SAMSUNG_ANDROID("Samsung / Android"),
    GOOGLE("Google / Fast Pair"),
    TILE("Tile"),
    MICROSOFT("Microsoft"),
    OTHER("Övrigt")
}

/**
 * Heuristisk klassificering utifrån annonseringsdata. Värdena nedan är från min
 * kännedom om Apples/Bluetooth SIG:s format – verifiera mot egna skanningar.
 */
object DeviceClassifier {
    private const val APPLE = 0x004C
    private const val SAMSUNG = 0x0075
    private const val GOOGLE = 0x00E0
    private const val MICROSOFT = 0x0006

    fun classify(record: ScanRecord?): DeviceType {
        if (record == null) return DeviceType.OTHER

        record.getManufacturerSpecificData(APPLE)?.let { data ->
            // Första byten i Apples data är meddelandetypen
            return when (data.firstOrNull()?.toInt()?.and(0xFF)) {
                0x12 -> DeviceType.AIRTAG_FINDMY // Find My (AirTag, även förlorade AirPods m.fl.)
                0x07 -> DeviceType.AIRPODS       // "Proximity pairing" (AirPods nära sin låda)
                else -> DeviceType.APPLE
            }
        }

        val shortUuids = buildSet {
            record.serviceUuids?.forEach { shortOf(it)?.let(::add) }
            record.serviceData?.keys?.forEach { shortOf(it)?.let(::add) }
        }
        return when {
            "fe2c" in shortUuids -> DeviceType.GOOGLE                       // Fast Pair
            "feed" in shortUuids || "feec" in shortUuids -> DeviceType.TILE
            "fd59" in shortUuids || "fd5a" in shortUuids -> DeviceType.SAMSUNG_ANDROID // SmartTag
            record.getManufacturerSpecificData(SAMSUNG) != null -> DeviceType.SAMSUNG_ANDROID
            record.getManufacturerSpecificData(GOOGLE) != null -> DeviceType.GOOGLE
            record.getManufacturerSpecificData(MICROSOFT) != null -> DeviceType.MICROSOFT
            else -> DeviceType.OTHER
        }
    }

    /** Tillverkar-ID (Bluetooth SIG company identifier) från annonseringen, om det finns. */
    fun manufacturerId(record: ScanRecord?): Int? {
        val data = record?.manufacturerSpecificData ?: return null
        return if (data.size() > 0) data.keyAt(0) else null
    }

    private fun shortOf(uuid: ParcelUuid): String? {
        val s = uuid.toString().lowercase()
        return if (s.endsWith("-0000-1000-8000-00805f9b34fb")) s.substring(4, 8) else null
    }

    // Förväntad signalstyrka på 1 m. Kalibreras per enhetstyp med knappen i spårningsvyn.
    private const val DEFAULT_RSSI_AT_1M = -59f
    // Path-loss-exponent: ~2 på fri sikt, 3–4 inomhus med väggar/möbler/kropp
    private const val PATH_LOSS = 2.5
    private val rssiAt1m = mutableMapOf<DeviceType, Float>()

    fun calibrate(type: DeviceType, rssiAtOneMeter: Float) {
        rssiAt1m[type] = rssiAtOneMeter
    }

    fun distanceMeters(rssi: Float, type: DeviceType): Float {
        val ref = rssiAt1m[type] ?: DEFAULT_RSSI_AT_1M
        return Math.pow(10.0, (ref - rssi) / (10.0 * PATH_LOSS)).toFloat()
    }

    fun distanceLabel(rssi: Float, type: DeviceType): String {
        val d = distanceMeters(rssi, type)
        return if (d < 10f) "~%.1f m".format(d) else "~%.0f m".format(d)
    }

    fun proximityLabel(rssi: Float): String = when {
        rssi > -50f -> "Mycket nära"
        rssi > -65f -> "Nära"
        rssi > -80f -> "Medel"
        else -> "Långt bort"
    }
}