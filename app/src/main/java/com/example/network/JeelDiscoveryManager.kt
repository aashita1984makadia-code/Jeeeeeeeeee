package com.example.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.example.model.DeviceCategory
import com.example.model.DiscoveredDevice
import com.example.model.TransportType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap

class JeelDiscoveryManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onLog: (direction: String, summary: String, detail: String) -> Unit
) {
    companion object {
        const val NSD_SERVICE_TYPE = "_jeelctrl._tcp."
        const val UDP_DISCOVERY_PORT = 47890
    }

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var udpResponderJob: Job? = null
    private var scanJob: Job? = null

    private val discoveredMap = ConcurrentHashMap<String, DiscoveredDevice>()
    private val _discoveredDevices = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredDevice>> = _discoveredDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    fun registerReceiverService(
        deviceId: String,
        deviceName: String,
        category: DeviceCategory,
        wsPort: Int,
        httpPort: Int,
        onRegistered: (Boolean) -> Unit
    ) {
        unregisterReceiverService()
        // NSD mDNS Registration
        runCatching {
            val info = NsdServiceInfo().apply {
                serviceName = deviceName.take(32)
                serviceType = NSD_SERVICE_TYPE
                port = wsPort
                setAttribute("id", deviceId)
                setAttribute("cat", category.name)
                setAttribute("http", httpPort.toString())
                setAttribute("enc", "1")
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                    onRegistered(true)
                    onLog("SYS", "mDNS registered", "${serviceInfo.serviceName} ($NSD_SERVICE_TYPE)")
                }
                override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    onRegistered(false)
                    onLog("ERR", "mDNS registration failed", "Code $errorCode")
                }
                override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {
                    onRegistered(false)
                }
                override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            }
            registrationListener = listener
            nsdManager?.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            onRegistered(false)
        }

        // UDP Broadcast Responder (for Windows/Linux/macOS/Web/Android discovery)
        udpResponderJob = scope.launch(Dispatchers.IO) {
            runCatching {
                DatagramSocket(null).use { socket ->
                    socket.reuseAddress = true
                    socket.bind(InetSocketAddress(UDP_DISCOVERY_PORT))
                    val buffer = ByteArray(2048)
                    while (isActive) {
                        val packet = DatagramPacket(buffer, buffer.size)
                        socket.receive(packet)
                        val msg = String(packet.data, 0, packet.length, Charsets.UTF_8).trim()
                        if (msg.startsWith("JEEL_DISCOVER")) {
                            val localIp = NetworkUtils.getLocalIpv4Address()
                            val telemetry = NetworkUtils.getTelemetry(context)
                            val reply = "JEEL_ANNOUNCE|$deviceId|$deviceName|${category.name}|$localIp|$wsPort|$httpPort|1|${telemetry.batteryPercent}"
                            val replyBytes = reply.toByteArray(Charsets.UTF_8)
                            val outPacket = DatagramPacket(replyBytes, replyBytes.size, packet.address, packet.port)
                            socket.send(outPacket)
                        }
                    }
                }
            }
        }
    }

    fun unregisterReceiverService() {
        registrationListener?.let { listener ->
            runCatching { nsdManager?.unregisterService(listener) }
        }
        registrationListener = null
        udpResponderJob?.cancel()
        udpResponderJob = null
    }

    fun startDiscovery(enableNsd: Boolean, enableUdp: Boolean, enableSmartTvSsdp: Boolean = true) {
        stopDiscovery()
        _isScanning.value = true
        onLog("SYS", "Local network discovery started", "NSD=$enableNsd UDP=$enableUdp SSDP=$enableSmartTvSsdp")

        if (enableNsd) {
            startNsdDiscovery()
        }

        scanJob = scope.launch(Dispatchers.IO) {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val multicastLock = runCatching {
                wifiManager?.createMulticastLock("jeel_discovery_lock")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }.getOrNull()

            try {
                if (enableUdp) {
                    launch { runUdpDiscoveryProbe() }
                }
                if (enableSmartTvSsdp) {
                    launch { runSsdpSmartTvProbe() }
                }
                delay(7000)
            } finally {
                runCatching { multicastLock?.release() }
                _isScanning.value = false
            }
        }
    }

    fun stopDiscovery() {
        discoveryListener?.let { listener ->
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
        }
        discoveryListener = null
        scanJob?.cancel()
        _isScanning.value = false
    }

    fun clearDiscovered() {
        discoveredMap.clear()
        _discoveredDevices.value = emptyList()
    }

    private fun startNsdDiscovery() {
        runCatching {
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {}
                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    if (serviceInfo.serviceType.contains("_jeelctrl")) {
                        resolveNsdService(serviceInfo)
                    }
                }
                override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    onLog("ERR", "NSD discovery failed", "Code $errorCode")
                }
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            }
            discoveryListener = listener
            nsdManager?.discoverServices(NSD_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveNsdService(serviceInfo: NsdServiceInfo) {
        runCatching {
            nsdManager?.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                override fun onServiceResolved(info: NsdServiceInfo) {
                    val host = info.host?.hostAddress ?: return
                    val idAttr = info.attributes["id"]?.let { String(it) } ?: "nsd-$host:${info.port}"
                    val catAttr = info.attributes["cat"]?.let { String(it) } ?: DeviceCategory.OTHER.name
                    val httpPort = info.attributes["http"]?.let { String(it).toIntOrNull() } ?: 47892
                    val category = DeviceCategory.entries.firstOrNull { it.name == catAttr } ?: DeviceCategory.OTHER
                    upsertDiscovered(
                        DiscoveredDevice(
                            id = idAttr,
                            name = info.serviceName ?: "JEEL Receiver",
                            category = category,
                            host = host,
                            port = info.port,
                            httpPort = httpPort,
                            transport = TransportType.WIFI_WS,
                            supportsEncryption = true,
                            supportsInputProtocol = true,
                            osNotes = "Discovered via mDNS ($NSD_SERVICE_TYPE)"
                        )
                    )
                }
            })
        }
    }

    private fun runUdpDiscoveryProbe() {
        runCatching {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.soTimeout = 3500
                val payload = "JEEL_DISCOVER|${Build.MODEL}".toByteArray(Charsets.UTF_8)
                val broadcast = DatagramPacket(payload, payload.size, InetAddress.getByName("255.255.255.255"), UDP_DISCOVERY_PORT)
                socket.send(broadcast)

                val buf = ByteArray(2048)
                val endAt = System.currentTimeMillis() + 3500
                while (System.currentTimeMillis() < endAt) {
                    val pkt = DatagramPacket(buf, buf.size)
                    runCatching { socket.receive(pkt) }.onSuccess {
                        val raw = String(pkt.data, 0, pkt.length, Charsets.UTF_8).trim()
                        if (raw.startsWith("JEEL_ANNOUNCE|")) {
                            val parts = raw.split("|")
                            if (parts.size >= 6) {
                                val id = parts[1]
                                val name = parts[2]
                                val cat = DeviceCategory.entries.firstOrNull { it.name == parts[3] } ?: DeviceCategory.OTHER
                                val host = parts[4].ifBlank { pkt.address.hostAddress.orEmpty() }
                                val wsPort = parts[5].toIntOrNull() ?: 47891
                                val httpPort = parts.getOrNull(6)?.toIntOrNull() ?: 47892
                                val enc = parts.getOrNull(7) == "1"
                                val battery = parts.getOrNull(8)?.toIntOrNull()
                                upsertDiscovered(
                                    DiscoveredDevice(
                                        id = id,
                                        name = name,
                                        category = cat,
                                        host = host,
                                        port = wsPort,
                                        httpPort = httpPort,
                                        transport = TransportType.WIFI_WS,
                                        supportsEncryption = enc,
                                        supportsInputProtocol = true,
                                        batteryPercent = battery,
                                        osNotes = "Discovered via LAN UDP Beacon"
                                    )
                                )
                            }
                        }
                    }.onFailure { return }
                }
            }
        }
    }

    private fun runSsdpSmartTvProbe() {
        runCatching {
            DatagramSocket().use { socket ->
                socket.soTimeout = 2500
                val search = buildString {
                    append("M-SEARCH * HTTP/1.1\r\n")
                    append("HOST: 239.255.255.250:1900\r\n")
                    append("MAN: \"ssdp:discover\"\r\n")
                    append("MX: 2\r\n")
                    append("ST: urn:dial-multiscreen-org:service:dial:1\r\n\r\n")
                }.toByteArray(Charsets.UTF_8)
                val dest = InetAddress.getByName("239.255.255.250")
                socket.send(DatagramPacket(search, search.size, dest, 1900))

                val buf = ByteArray(2048)
                val deadline = System.currentTimeMillis() + 2500
                while (System.currentTimeMillis() < deadline) {
                    val pkt = DatagramPacket(buf, buf.size)
                    runCatching { socket.receive(pkt) }.onSuccess {
                        val resp = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                        val host = pkt.address.hostAddress ?: return@onSuccess
                        val serverLine = resp.lines().firstOrNull { it.startsWith("SERVER:", true) }
                            ?.substringAfter(":")?.trim() ?: "Smart TV (DIAL/SSDP)"
                        upsertDiscovered(
                            DiscoveredDevice(
                                id = "ssdp-$host",
                                name = serverLine.take(28),
                                category = DeviceCategory.SMART_TV,
                                host = host,
                                port = 8008,
                                transport = TransportType.SMART_TV_SSDP,
                                supportsEncryption = false,
                                supportsInputProtocol = false,
                                osNotes = "Smart TV detected via SSDP/DIAL. Install JEEL Android TV Receiver or pair via Bluetooth HID if vendor blocks 3rd-party input."
                            )
                        )
                    }.onFailure { return }
                }
            }
        }
    }

    private fun upsertDiscovered(device: DiscoveredDevice) {
        val localIp = NetworkUtils.getLocalIpv4Address()
        if (device.host == localIp && device.transport == TransportType.WIFI_WS) {
            // Keep self identifiable or still skip self-echo
        }
        discoveredMap[device.id] = device
        _discoveredDevices.value = discoveredMap.values.sortedByDescending { it.lastSeenMs }
        onLog("RX", "Discovered ${device.name}", "${device.host}:${device.port} (${device.transport.displayName})")
    }
}
