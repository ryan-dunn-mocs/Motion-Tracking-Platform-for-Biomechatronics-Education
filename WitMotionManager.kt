package com.example.motiontracking.sensors

import com.inuker.bluetooth.library.Constants.STATUS_CONNECTED
import com.wit.example.ble5.Bwt901ble
import com.wit.example.ble5.interfaces.IBluetoothConnectStatusObserver
import com.wit.example.ble5.interfaces.IBwt901bleRecordObserver
import com.wit.witsdk.sensor.modular.connector.modular.bluetooth.BluetoothBLE
import com.wit.witsdk.sensor.modular.connector.modular.bluetooth.BluetoothSPP
import com.wit.witsdk.sensor.modular.connector.modular.bluetooth.WitBluetoothManager
import com.wit.witsdk.sensor.modular.connector.modular.bluetooth.exceptions.BluetoothBLEException
import com.wit.witsdk.sensor.modular.connector.modular.bluetooth.interfaces.IBluetoothFoundObserver
import com.wit.witsdk.sensor.modular.device.exceptions.OpenDeviceException
import com.wit.example.ble5.data.WitSensorKey
import java.util.concurrent.ConcurrentHashMap

/**
 * Kotlin adapter around the WIT Java SDK.
 *
 * Pair each discovered sensor's MAC address with its physical suit label using
 * assignSensorId(mac, SensorIds.X) before that sensor's samples are routed.
 */
class WitMotionManager(
    private val onQuaternion: (SensorData) -> Unit,
    private val onConnectionChanged: (mac: String, connected: Boolean) -> Unit = { _, _ -> },
    private val onError: (String, Throwable?) -> Unit = { _, _ -> }
) : IBluetoothFoundObserver, IBwt901bleRecordObserver, IBluetoothConnectStatusObserver {

    private val bluetoothManager = WitBluetoothManager.getInstance()
    private val devicesByMac = ConcurrentHashMap<String, Bwt901ble>()
    private val sensorIdByMac = ConcurrentHashMap<String, String>()

    /** Associate a physical WIT sensor with its assignment label (RRU, FRU, etc.). */
    fun assignSensorId(mac: String, sensorId: String) {
        require(sensorId in SensorIds.ALL) { "Unknown sensor ID: $sensorId" }
        sensorIdByMac[mac] = sensorId
    }

    /** Call only after the app has obtained the Bluetooth permissions required by Android. */
    fun startDiscovery() {
        try {
            @Suppress("UNCHECKED_CAST")
            WitBluetoothManager.DeviceNameFilter = listOf("WT")
            bluetoothManager.registerObserver(this)
            bluetoothManager.startDiscovery()
        } catch (e: BluetoothBLEException) {
            onError("Could not start WIT Bluetooth discovery", e)
        } catch (e: SecurityException) {
            onError("Bluetooth permission is missing", e)
        }
    }

    fun stopDiscovery() {
        try {
            bluetoothManager.removeObserver(this)
            bluetoothManager.stopDiscovery()
        } catch (e: BluetoothBLEException) {
            onError("Could not stop WIT Bluetooth discovery", e)
        } catch (e: SecurityException) {
            onError("Bluetooth permission is missing", e)
        }
    }

    override fun onFoundBle(bluetoothBLE: BluetoothBLE) {
        val mac = bluetoothBLE.mac ?: return
        if (devicesByMac.containsKey(mac)) return

        val device = Bwt901ble(bluetoothBLE)
        devicesByMac[mac] = device
        device.registerStatusObserver(this)
        device.registerRecordObserver(this)
        try {
            device.open()
        } catch (e: OpenDeviceException) {
            onError("Could not open WIT sensor $mac", e)
        }
    }

    override fun onFoundSPP(bluetoothSPP: BluetoothSPP) {
        
    }

    override fun onFoundDual(bluetoothBLE: BluetoothBLE) {
        
    }

    override fun onRecord(device: Bwt901ble) {
        val mac = device.mac ?: return
        val sensorId = sensorIdByMac[mac] ?: return // Do not guess which body segment this is.
        val q0 = device.getDeviceData(WitSensorKey.Q0)?.toFloatOrNull() ?: return
        val q1 = device.getDeviceData(WitSensorKey.Q1)?.toFloatOrNull() ?: return
        val q2 = device.getDeviceData(WitSensorKey.Q2)?.toFloatOrNull() ?: return
        val q3 = device.getDeviceData(WitSensorKey.Q3)?.toFloatOrNull() ?: return
        val sample = SensorData(sensorId, q0, q1, q2, q3)
        if (sample.isValid()) onQuaternion(sample)
    }

    override fun onStatusChanged(mac: String, status: Int) {
        // Use the connection-state constant from the Inuker BLE library.
        onConnectionChanged(mac, status == STATUS_CONNECTED)
    }

    fun close() {
        stopDiscovery()
        devicesByMac.values.forEach { device ->
            try {
                device.removeRecordObserver(this)
                device.removeStatusObserver(this)
                device.close()
            } catch (e: Exception) {
                onError("Error closing WIT sensor ${device.mac}", e)
            }
        }
        devicesByMac.clear()
    }
}
