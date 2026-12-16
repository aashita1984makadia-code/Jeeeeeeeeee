package com.example.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppQosSettings
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.BluetoothDeviceUi
import com.example.model.WirePacket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.Executors

class JeelBluetoothManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onLog: (direction: String, summary: String, detail: String) -> Unit,
    private val onIncomingPacket: (sourceName: String, packet: WirePacket) -> Unit
) {
    companion object {
        val JEEL_RFCOMM_UUID: UUID = UUID.fromString("8E3D9A10-4B2C-4F1D-9C22-4A7E8B10C101")
        val JEEL_BLE_SERVICE_UUID: UUID = UUID.fromString("8E3D9A10-4B2C-4F1D-9C22-4A7E8B10C102")
        val JEEL_BLE_CHAR_RX_UUID: UUID = UUID.fromString("8E3D9A10-4B2C-4F1D-9C22-4A7E8B10C103")

        // Standard USB HID Boot Keyboard + Mouse Report Descriptor
        private val HID_REPORT_DESCRIPTOR = byteArrayOf(
            // Keyboard (Report ID 1)
            0x05, 0x01, 0x09, 0x06, 0xA1.toByte(), 0x01,
            0x85.toByte(), 0x01, 0x05, 0x07, 0x19, 0xE0.toByte(), 0x29, 0xE7.toByte(),
            0x15, 0x00, 0x25, 0x01, 0x75, 0x01, 0x95.toByte(), 0x08, 0x81.toByte(), 0x02,
            0x95.toByte(), 0x01, 0x75, 0x08, 0x81.toByte(), 0x01,
            0x95.toByte(), 0x06, 0x75, 0x08, 0x15, 0x00, 0x25, 0x65,
            0x05, 0x07, 0x19, 0x00, 0x29, 0x65, 0x81.toByte(), 0x00,
            0xC0.toByte(),
            // Mouse (Report ID 2)
            0x05, 0x01, 0x09, 0x02, 0xA1.toByte(), 0x01,
            0x85.toByte(), 0x02, 0x09, 0x01, 0xA1.toByte(), 0x00,
            0x05, 0x09, 0x19, 0x01, 0x29, 0x03, 0x15, 0x00, 0x25, 0x01,
            0x95.toByte(), 0x03, 0x75, 0x01, 0x81.toByte(), 0x02,
            0x95.toByte(), 0x01, 0x75, 0x05, 0x81.toByte(), 0x01,
            0x05, 0x01, 0x09, 0x30, 0x09, 0x31, 0x09, 0x38,
            0x15, 0x81.toByte(), 0x25, 0x7F, 0x75, 0x08, 0x95.toByte(), 0x03, 0x81.toByte(), 0x06,
            0xC0.toByte(), 0xC0.toByte()
        )
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? = btManager?.adapter

    private val _isSupported = MutableStateFlow(adapter != null)
    val isSupported: StateFlow<Boolean> = _isSupported.asStateFlow()

    private val _isEnabled = MutableStateFlow(adapter?.isEnabled == true)
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _bondedDevices = MutableStateFlow<List<BluetoothDeviceUi>>(emptyList())
    val bondedDevices: StateFlow<List<BluetoothDeviceUi>> = _bondedDevices.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<BluetoothDeviceUi>>(emptyList())
    val discoveredDevices: StateFlow<List<BluetoothDeviceUi>> = _discoveredDevices.asStateFlow()

    private val _hidStatus = MutableStateFlow("Not initialized")
    val hidStatus: StateFlow<String> = _hidStatus.asStateFlow()

    private val _hidHostConnected = MutableStateFlow<String?>(null)
    val hidHostConnected: StateFlow<String?> = _hidHostConnected.asStateFlow()

    private val _activeRfcommDevice = MutableStateFlow<String?>(null)
    val activeRfcommDevice: StateFlow<String?> = _activeRfcommDevice.asStateFlow()

    private var hidDeviceProxy: BluetoothHidDevice? = null
    private var hidConnectedHost: BluetoothDevice? = null
    private var rfcommServerSocket: BluetoothServerSocket? = null
    private var rfcommAcceptJob: Job? = null
    private var rfcommClientSocket: BluetoothSocket? = null
    private var rfcommOut: OutputStream? = null
    private var gattClient: BluetoothGatt? = null
    private var gattServer: BluetoothGattServer? = null
    private var bleScanCallback: ScanCallback? = null

    fun hasBluetoothPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) == PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshState() {
        _isSupported.value = adapter != null
        _isEnabled.value = adapter?.isEnabled == true
        if (!hasBluetoothPermissions() || adapter == null) return
        val bt = adapter ?: return
        val bonded = runCatching {
            bt.bondedDevices.orEmpty().map { dev ->
                BluetoothDeviceUi(
                    name = dev.name ?: "Bluetooth Device",
                    address = dev.address,
                    isBonded = true,
                    isBle = dev.type == BluetoothDevice.DEVICE_TYPE_LE
                )
            }
        }.getOrDefault(emptyList())
        _bondedDevices.value = bonded
    }

    @SuppressLint("MissingPermission")
    fun startBleAndClassicScan() {
        val bt = adapter
        if (!hasBluetoothPermissions() || bt == null || !bt.isEnabled) {
            onLog("ERR", "Bluetooth scan skipped", "Missing permission or Bluetooth disabled")
            return
        }
        stopScan()
        _isScanning.value = true
        _discoveredDevices.value = emptyList()

        // BLE Scan
        runCatching {
            val scanner = bt.bluetoothLeScanner
            val callback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    val dev = result.device ?: return
                    val name = dev.name ?: result.scanRecord?.deviceName ?: return
                    val ui = BluetoothDeviceUi(
                        name = name,
                        address = dev.address,
                        isBonded = dev.bondState == BluetoothDevice.BOND_BONDED,
                        isBle = true,
                        rssi = result.rssi
                    )
                    val current = _discoveredDevices.value.toMutableList()
                    if (current.none { it.address == ui.address }) {
                        current.add(ui)
                        _discoveredDevices.value = current
                    }
                }
            }
            bleScanCallback = callback
            scanner?.startScan(callback)
        }

        // Classic discovery
        runCatching {
            val filter = IntentFilter(BluetoothDevice.ACTION_FOUND)
            context.registerReceiver(classicReceiver, filter)
            bt.startDiscovery()
        }
        onLog("SYS", "Bluetooth Classic & BLE scan active", "Scanning nearby peripherals")
    }

    private val classicReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == BluetoothDevice.ACTION_FOUND) {
                val dev = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                } ?: return
                val name = runCatching { dev.name }.getOrNull() ?: return
                val ui = BluetoothDeviceUi(
                    name = name,
                    address = dev.address,
                    isBonded = runCatching { dev.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false),
                    isBle = false
                )
                val current = _discoveredDevices.value.toMutableList()
                if (current.none { it.address == ui.address }) {
                    current.add(ui)
                    _discoveredDevices.value = current
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        _isScanning.value = false
        val bt = adapter
        if (!hasBluetoothPermissions() || bt == null) return
        runCatching { bleScanCallback?.let { bt.bluetoothLeScanner?.stopScan(it) } }
        bleScanCallback = null
        runCatching { if (bt.isDiscovering) bt.cancelDiscovery() }
        runCatching { context.unregisterReceiver(classicReceiver) }
    }

    @SuppressLint("MissingPermission")
    fun startRfcommReceiverServer() {
        val bt = adapter
        if (!hasBluetoothPermissions() || bt == null || !bt.isEnabled) return
        stopRfcommReceiverServer()
        rfcommAcceptJob = scope.launch(Dispatchers.IO) {
            runCatching {
                rfcommServerSocket = bt.listenUsingRfcommWithServiceRecord("JEEL_WIRELESS_RECEIVER", JEEL_RFCOMM_UUID)
                onLog("SYS", "Bluetooth RFCOMM server listening", "SPP UUID $JEEL_RFCOMM_UUID")
                while (isActive) {
                    val sock = rfcommServerSocket?.accept() ?: break
                    launch(Dispatchers.IO) {
                        val remoteName = runCatching { sock.remoteDevice.name }.getOrNull() ?: sock.remoteDevice.address
                        val reader = BufferedReader(InputStreamReader(sock.inputStream))
                        while (isActive) {
                            val line = reader.readLine() ?: break
                            runCatching { json.decodeFromString(WirePacket.serializer(), line) }.getOrNull()?.let { pkt ->
                                onIncomingPacket(remoteName, pkt)
                            }
                        }
                        runCatching { sock.close() }
                    }
                }
            }.onFailure {
                onLog("ERR", "BT RFCOMM listen error", it.message ?: "Unavailable")
            }
        }
    }

    fun stopRfcommReceiverServer() {
        rfcommAcceptJob?.cancel()
        runCatching { rfcommServerSocket?.close() }
        rfcommServerSocket = null
    }

    @SuppressLint("MissingPermission")
    fun startBleGattServer() {
        val mgr = btManager
        if (!hasBluetoothPermissions() || mgr == null) return
        runCatching {
            gattServer = mgr.openGattServer(context, object : BluetoothGattServerCallback() {
                override fun onCharacteristicWriteRequest(
                    device: BluetoothDevice,
                    requestId: Int,
                    characteristic: BluetoothGattCharacteristic,
                    preparedWrite: Boolean,
                    responseNeeded: Boolean,
                    offset: Int,
                    value: ByteArray?
                ) {
                    if (characteristic.uuid == JEEL_BLE_CHAR_RX_UUID && value != null) {
                        val raw = String(value, Charsets.UTF_8)
                        runCatching { json.decodeFromString(WirePacket.serializer(), raw) }.getOrNull()?.let { pkt ->
                            onIncomingPacket(device.name ?: device.address, pkt)
                        }
                    }
                    if (responseNeeded) {
                        gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
                    }
                }
            })
            val service = BluetoothGattService(JEEL_BLE_SERVICE_UUID, BluetoothGattService.SERVICE_TYPE_PRIMARY)
            val rxChar = BluetoothGattCharacteristic(
                JEEL_BLE_CHAR_RX_UUID,
                BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
                BluetoothGattCharacteristic.PERMISSION_WRITE
            )
            service.addCharacteristic(rxChar)
            gattServer?.addService(service)
            onLog("SYS", "BLE GATT Receiver service registered", "UUID $JEEL_BLE_SERVICE_UUID")
        }
    }

    fun stopBleGattServer() {
        runCatching { gattServer?.close() }
        gattServer = null
    }

    @SuppressLint("MissingPermission")
    fun connectRfcommClient(address: String, onConnected: (Boolean, String) -> Unit) {
        if (!hasBluetoothPermissions() || adapter == null) {
            onConnected(false, "Bluetooth permissions missing")
            return
        }
        scope.launch(Dispatchers.IO) {
            runCatching {
                stopScan()
                val device = adapter.getRemoteDevice(address)
                val sock = device.createRfcommSocketToServiceRecord(JEEL_RFCOMM_UUID)
                sock.connect()
                rfcommClientSocket = sock
                rfcommOut = sock.outputStream
                _activeRfcommDevice.value = device.name ?: address
                onLog("SYS", "Bluetooth RFCOMM connected", _activeRfcommDevice.value ?: address)
                onConnected(true, _activeRfcommDevice.value ?: address)
            }.onFailure { err ->
                onLog("ERR", "BT RFCOMM connect failed", err.message ?: "No JEEL receiver on device")
                onConnected(false, err.message ?: "Connection failed")
            }
        }
    }

    fun sendPacketOverBluetooth(packet: WirePacket): Boolean {
        val out = rfcommOut ?: return false
        return runCatching {
            val line = json.encodeToString(WirePacket.serializer(), packet) + "\n"
            out.write(line.toByteArray(Charsets.UTF_8))
            out.flush()
            true
        }.getOrDefault(false)
    }

    fun disconnectRfcommClient() {
        runCatching { rfcommClientSocket?.close() }
        rfcommClientSocket = null
        rfcommOut = null
        _activeRfcommDevice.value = null
    }

    @SuppressLint("MissingPermission")
    fun enableBluetoothHidDeviceProfile() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            _hidStatus.value = "Requires Android 9+ (API 28)"
            return
        }
        if (!hasBluetoothPermissions() || adapter == null || !adapter.isEnabled) {
            _hidStatus.value = "Enable Bluetooth and grant permissions first"
            return
        }
        _hidStatus.value = "Registering Bluetooth HID Profile..."
        adapter.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (profile == BluetoothProfile.HID_DEVICE) {
                    val hid = proxy as BluetoothHidDevice
                    hidDeviceProxy = hid
                    val sdp = BluetoothHidDeviceAppSdpSettings(
                        "JEEL Wireless HID",
                        "Universal Wireless Keyboard & Mouse",
                        "JEEL Wireless",
                        BluetoothHidDevice.SUBCLASS1_COMBO,
                        HID_REPORT_DESCRIPTOR
                    )
                    val qos = BluetoothHidDeviceAppQosSettings(
                        BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
                        800, 9, 0, 11250, BluetoothHidDeviceAppQosSettings.MAX
                    )
                    val executor = Executors.newSingleThreadExecutor()
                    val registered = hid.registerApp(sdp, null, qos, executor, object : BluetoothHidDevice.Callback() {
                        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
                            _hidStatus.value = if (registered) {
                                "HID Ready — Pair this phone from PC/TV Bluetooth settings"
                            } else {
                                "HID Unregistered"
                            }
                            onLog("SYS", "Bluetooth HID app status", "registered=$registered")
                        }

                        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
                            when (state) {
                                BluetoothProfile.STATE_CONNECTED -> {
                                    hidConnectedHost = device
                                    _hidHostConnected.value = runCatching { device.name }.getOrNull() ?: device.address
                                    onLog("SYS", "HID Host connected", _hidHostConnected.value ?: "")
                                }
                                BluetoothProfile.STATE_DISCONNECTED -> {
                                    hidConnectedHost = null
                                    _hidHostConnected.value = null
                                }
                            }
                        }
                    })
                    if (!registered) {
                        _hidStatus.value = "Device firmware denied HID_DEVICE registration"
                    }
                }
            }

            override fun onServiceDisconnected(profile: Int) {
                hidDeviceProxy = null
                hidConnectedHost = null
                _hidHostConnected.value = null
                _hidStatus.value = "HID Disconnected"
            }
        }, BluetoothProfile.HID_DEVICE)
    }

    @SuppressLint("MissingPermission")
    fun sendHidMouseMove(dx: Int, dy: Int, leftDown: Boolean = false, rightDown: Boolean = false, wheel: Int = 0): Boolean {
        val hid = hidDeviceProxy ?: return false
        val host = hidConnectedHost ?: return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val buttons = (if (leftDown) 1 else 0) or (if (rightDown) 2 else 0)
        val report = byteArrayOf(
            buttons.toByte(),
            dx.coerceIn(-127, 127).toByte(),
            dy.coerceIn(-127, 127).toByte(),
            wheel.coerceIn(-127, 127).toByte()
        )
        return runCatching { hid.sendReport(host, 2, report) }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun sendHidKeyTap(hidUsageCode: Int, modifierMask: Int = 0): Boolean {
        val hid = hidDeviceProxy ?: return false
        val host = hidConnectedHost ?: return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val down = byteArrayOf(modifierMask.toByte(), 0, hidUsageCode.toByte(), 0, 0, 0, 0, 0)
        val up = ByteArray(8)
        return runCatching {
            hid.sendReport(host, 1, down)
            hid.sendReport(host, 1, up)
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun connectBleGattClient(address: String) {
        if (!hasBluetoothPermissions() || adapter == null) return
        val dev = adapter.getRemoteDevice(address)
        gattClient = dev.connectGatt(context, false, object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    onLog("SYS", "BLE GATT connected", dev.name ?: address)
                    gatt.discoverServices()
                }
            }
        })
    }

    fun cleanup() {
        stopScan()
        stopRfcommReceiverServer()
        stopBleGattServer()
        disconnectRfcommClient()
        runCatching { gattClient?.close() }
    }
}
