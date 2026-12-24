package com.example.core

import android.content.Context
import android.media.MediaRouter
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.net.URLEncoder

enum class CastTargetKind {
    MEDIA_ROUTER,
    DLNA_UPNP,
    ROKU_ECP,
    GOOGLE_CAST,
    AIRPLAY,
    FIRE_TV,
    DIAL_TV,
    MANUAL_HOST
}

data class DiscoveredCastDevice(
    val id: String,
    val name: String,
    val protocol: String,
    val hostOrDetail: String,
    val kind: CastTargetKind,
    val hostIp: String? = null,
    val avTransportControlUrl: String? = null,
    val isSelectedRoute: Boolean = false
)

class CastDiscoveryManager(private val context: Context) {

    private val mediaRouter = context.getSystemService(Context.MEDIA_ROUTER_SERVICE) as? MediaRouter
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager

    private val _devices = MutableStateFlow<List<DiscoveredCastDevice>>(emptyList())
    val devices: StateFlow<List<DiscoveredCastDevice>> = _devices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val nsdListeners = mutableListOf<NsdManager.DiscoveryListener>()
    private val discoveredMap = LinkedHashMap<String, DiscoveredCastDevice>()
    private val routeInfoMap = LinkedHashMap<String, MediaRouter.RouteInfo>()
    private val resolveQueue = ArrayDeque<Pair<NsdServiceInfo, Pair<String, CastTargetKind>>>()
    private var isResolvingNsd = false

    private val routerCallback = object : MediaRouter.SimpleCallback() {
        override fun onRouteAdded(router: MediaRouter, info: MediaRouter.RouteInfo) = syncMediaRouterRoutes()
        override fun onRouteRemoved(router: MediaRouter, info: MediaRouter.RouteInfo) = syncMediaRouterRoutes()
        override fun onRouteChanged(router: MediaRouter, info: MediaRouter.RouteInfo) = syncMediaRouterRoutes()
        override fun onRouteSelected(router: MediaRouter, type: Int, info: MediaRouter.RouteInfo) = syncMediaRouterRoutes()
    }

    fun startDiscovery() {
        _isScanning.value = true
        runCatching {
            mediaRouter?.addCallback(
                MediaRouter.ROUTE_TYPE_LIVE_AUDIO or MediaRouter.ROUTE_TYPE_LIVE_VIDEO,
                routerCallback,
                MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN
            )
        }
        syncMediaRouterRoutes()
        startMdnsMultiScan()
    }

    fun stopDiscovery() {
        _isScanning.value = false
        runCatching { mediaRouter?.removeCallback(routerCallback) }
        stopMdnsMultiScan()
    }

    fun selectMediaRouterRoute(deviceId: String): Boolean {
        val router = mediaRouter ?: return false
        val route = routeInfoMap[deviceId] ?: return false
        return runCatching {
            router.selectRoute(
                MediaRouter.ROUTE_TYPE_LIVE_AUDIO or MediaRouter.ROUTE_TYPE_LIVE_VIDEO,
                route
            )
            syncMediaRouterRoutes()
            true
        }.getOrDefault(false)
    }

    fun syncMediaRouterRoutes() {
        val router = mediaRouter ?: return
        val selectedRoute = runCatching {
            router.getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_VIDEO or MediaRouter.ROUTE_TYPE_LIVE_AUDIO)
        }.getOrNull()

        synchronized(discoveredMap) {
            discoveredMap.keys.filter { it.startsWith("mr:") }.forEach { discoveredMap.remove(it) }
            routeInfoMap.clear()

            val count = runCatching { router.routeCount }.getOrDefault(0)
            for (i in 0 until count) {
                val route = runCatching { router.getRouteAt(i) }.getOrNull() ?: continue
                val name = route.name?.toString()?.takeIf { it.isNotBlank() } ?: continue
                if (name.equals("Phone", ignoreCase = true)) continue
                val key = "mr:$name"
                routeInfoMap[key] = route
                discoveredMap[key] = DiscoveredCastDevice(
                    id = key,
                    name = name,
                    protocol = "Android Media Route",
                    hostOrDetail = route.description?.toString() ?: "Wireless Audio / Display",
                    kind = CastTargetKind.MEDIA_ROUTER,
                    isSelectedRoute = selectedRoute?.name == route.name
                )
            }
            _devices.value = discoveredMap.values.toList()
        }
    }

    suspend fun scanSsdpAllDevices() = withContext(Dispatchers.IO) {
        _isScanning.value = true
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = runCatching { wifiManager?.createMulticastLock("ToolCutsSSDP") }.getOrNull()
        runCatching { lock?.setReferenceCounted(false); lock?.acquire() }

        try {
            val searchTargets = listOf(
                "urn:schemas-upnp-org:device:MediaRenderer:1",
                "urn:schemas-upnp-org:service:AVTransport:1",
                "urn:dial-multiscreen-org:service:dial:1",
                "roku:ecp",
                "ssdp:all"
            )
            DatagramSocket().use { socket ->
                socket.soTimeout = 1600
                socket.broadcast = true
                val multicastAddr = InetAddress.getByName("239.255.255.250")
                for (st in searchTargets) {
                    val query = (
                        "M-SEARCH * HTTP/1.1\r\n" +
                            "HOST: 239.255.255.250:1900\r\n" +
                            "MAN: \"ssdp:discover\"\r\n" +
                            "MX: 2\r\n" +
                            "ST: $st\r\n\r\n"
                        ).toByteArray()
                    socket.send(DatagramPacket(query, query.size, multicastAddr, 1900))
                }

                val buf = ByteArray(4096)
                val deadline = System.currentTimeMillis() + 3000L
                val seenLocations = mutableSetOf<String>()
                while (System.currentTimeMillis() < deadline) {
                    val packet = DatagramPacket(buf, buf.size)
                    val received = runCatching {
                        socket.receive(packet)
                        true
                    }.getOrDefault(false)
                    if (!received) break

                    val text = String(packet.data, 0, packet.length)
                    val stHeader = Regex("ST:\\s*(.+)", RegexOption.IGNORE_CASE)
                        .find(text)?.groupValues?.get(1)?.trim().orEmpty()
                    val location = Regex("LOCATION:\\s*(.+)", RegexOption.IGNORE_CASE)
                        .find(text)?.groupValues?.get(1)?.trim()

                    if (stHeader.contains("roku:ecp", ignoreCase = true) ||
                        (location != null && location.contains(":8060"))
                    ) {
                        val hostIp = packet.address.hostAddress ?: location?.let { runCatching { URL(it).host }.getOrNull() }
                        if (hostIp != null && seenLocations.add("roku:$hostIp")) {
                            queryRokuDevice(hostIp)?.let { dev ->
                                addDiscovered(dev)
                            }
                        }
                        continue
                    }

                    if (location != null && seenLocations.add(location)) {
                        parseUpnpOrDialDescription(location, stHeader)?.let { device ->
                            addDiscovered(device)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Ignore multicast socket errors when offline
        } finally {
            runCatching { if (lock?.isHeld == true) lock.release() }
            _isScanning.value = false
        }
    }

    suspend fun probeManualHost(rawHost: String): DiscoveredCastDevice = withContext(Dispatchers.IO) {
        val cleanIp = rawHost.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore("/")
            .substringBefore(":")

        // Check Roku ECP (8060)
        queryRokuDevice(cleanIp)?.let { roku ->
            addDiscovered(roku)
            return@withContext roku
        }

        // Check common DLNA / UPnP XML descriptor ports
        val commonUpnpUrls = listOf(
            "http://$cleanIp:8008/ssdp/device-desc.xml",
            "http://$cleanIp:9197/dmr",
            "http://$cleanIp:7676/smp_2_",
            "http://$cleanIp:8200/rootDesc.xml",
            "http://$cleanIp:49152/description.xml"
        )
        for (url in commonUpnpUrls) {
            parseUpnpOrDialDescription(url, "")?.let { dlna ->
                addDiscovered(dlna)
                return@withContext dlna
            }
        }

        val reachable = runCatching {
            Socket().use { it.connect(InetSocketAddress(cleanIp, 80), 1200) }
            true
        }.getOrDefault(false) || runCatching {
            InetAddress.getByName(cleanIp).isReachable(1200)
        }.getOrDefault(false)

        val manual = DiscoveredCastDevice(
            id = "manual:$cleanIp",
            name = if (reachable) "Device ($cleanIp)" else "Target ($cleanIp)",
            protocol = if (reachable) "LAN Reachable • Browser / TV Receiver" else "Manual Host (Open /tv on device)",
            hostOrDetail = cleanIp,
            kind = CastTargetKind.MANUAL_HOST,
            hostIp = cleanIp
        )
        addDiscovered(manual)
        manual
    }

    private fun queryRokuDevice(hostIp: String): DiscoveredCastDevice? {
        return runCatching {
            val conn = (URL("http://$hostIp:8060/query/device-info").openConnection() as HttpURLConnection).apply {
                connectTimeout = 1500
                readTimeout = 1500
            }
            val xml = try {
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }
            val friendlyName = Regex("<friendly-device-name>(.*?)</friendly-device-name>", RegexOption.DOT_MATCHES_ALL)
                .find(xml)?.groupValues?.get(1)?.trim()
                ?: Regex("<model-name>(.*?)</model-name>", RegexOption.DOT_MATCHES_ALL)
                    .find(xml)?.groupValues?.get(1)?.trim()
                ?: "Roku TV ($hostIp)"

            DiscoveredCastDevice(
                id = "roku:$hostIp",
                name = friendlyName,
                protocol = "Roku ECP",
                hostOrDetail = hostIp,
                kind = CastTargetKind.ROKU_ECP,
                hostIp = hostIp
            )
        }.getOrNull()
    }

    private fun parseUpnpOrDialDescription(locationUrl: String, stHeader: String): DiscoveredCastDevice? {
        return runCatching {
            val url = URL(locationUrl)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 1800
                readTimeout = 1800
            }
            val xml = try {
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }

            val friendlyName = Regex("<friendlyName>(.*?)</friendlyName>", RegexOption.DOT_MATCHES_ALL)
                .find(xml)?.groupValues?.get(1)?.trim() ?: url.host
            val avTransportPath = Regex(
                "<serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>.*?<controlURL>(.*?)</controlURL>",
                RegexOption.DOT_MATCHES_ALL
            ).find(xml)?.groupValues?.get(1)?.trim()

            val controlUrl = avTransportPath?.let { path ->
                val base = "${url.protocol}://${url.host}:${if (url.port > 0) url.port else 80}"
                if (path.startsWith("http")) path
                else if (path.startsWith("/")) "$base$path"
                else "$base/$path"
            }

            if (controlUrl == null && !stHeader.contains("dial", ignoreCase = true) &&
                !xml.contains("MediaRenderer", ignoreCase = true)
            ) {
                return@runCatching null
            }

            val isDial = controlUrl == null
            DiscoveredCastDevice(
                id = "dlna:$locationUrl",
                name = friendlyName,
                protocol = if (isDial) "Smart TV (DIAL)" else "DLNA / Smart TV",
                hostOrDetail = url.host,
                kind = if (isDial) CastTargetKind.DIAL_TV else CastTargetKind.DLNA_UPNP,
                hostIp = url.host,
                avTransportControlUrl = controlUrl
            )
        }.getOrNull()
    }

    suspend fun castUrlToDlnaDevice(
        controlUrl: String,
        mediaUrl: String,
        title: String,
        mimeType: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val escapedMediaUrl = mediaUrl.replace("&", "&amp;")
            val escapedTitle = title.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            val didl = """
                <DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/">
                  <item id="0" parentID="-1" restricted="1">
                    <dc:title>$escapedTitle</dc:title>
                    <res protocolInfo="http-get:*:$mimeType:*">$escapedMediaUrl</res>
                  </item>
                </DIDL-Lite>
            """.trimIndent()
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")

            val setUriSoap = """
                <?xml version="1.0" encoding="utf-8"?>
                <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
                  <s:Body>
                    <u:SetAVTransportURI xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
                      <InstanceID>0</InstanceID>
                      <CurrentURI>$escapedMediaUrl</CurrentURI>
                      <CurrentURIMetaData>$didl</CurrentURIMetaData>
                    </u:SetAVTransportURI>
                  </s:Body>
                </s:Envelope>
            """.trimIndent()

            sendSoapAction(controlUrl, "urn:schemas-upnp-org:service:AVTransport:1#SetAVTransportURI", setUriSoap)

            val playSoap = """
                <?xml version="1.0" encoding="utf-8"?>
                <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
                  <s:Body>
                    <u:Play xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
                      <InstanceID>0</InstanceID>
                      <Speed>1</Speed>
                    </u:Play>
                  </s:Body>
                </s:Envelope>
            """.trimIndent()

            sendSoapAction(controlUrl, "urn:schemas-upnp-org:service:AVTransport:1#Play", playSoap)
            Unit
        }
    }

    suspend fun castUrlToRoku(
        hostIp: String,
        mediaUrl: String,
        title: String,
        mimeType: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val typeParam = when {
                mimeType.startsWith("audio/") -> "a"
                mimeType.startsWith("image/") -> "p"
                else -> "v"
            }
            val encodedUrl = URLEncoder.encode(mediaUrl, "UTF-8")
            val encodedTitle = URLEncoder.encode(title, "UTF-8")
            val endpoint = "http://$hostIp:8060/input/15985?t=$typeParam&u=$encodedUrl&videoName=$encodedTitle"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 2500
                readTimeout = 2500
                doOutput = true
            }
            val code = try {
                conn.responseCode
            } finally {
                conn.disconnect()
            }
            if (code !in 200..299) {
                // Fallback: launch Roku Media Player channel (2213)
                val launchConn = (URL("http://$hostIp:8060/launch/2213").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 2500
                    readTimeout = 2500
                }
                val launchCode = try {
                    launchConn.responseCode
                } finally {
                    launchConn.disconnect()
                }
                if (launchCode !in 200..299) {
                    error("Roku returned HTTP $code")
                }
            }
        }
    }

    private fun sendSoapAction(controlUrl: String, soapAction: String, envelope: String) {
        val conn = (URL(controlUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 3500
            readTimeout = 3500
            doOutput = true
            setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
            setRequestProperty("SOAPACTION", "\"$soapAction\"")
        }
        val code = try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(envelope) }
            conn.responseCode
        } finally {
            conn.disconnect()
        }
        if (code !in 200..299) {
            error("DLNA TV returned HTTP $code")
        }
    }

    private fun addDiscovered(device: DiscoveredCastDevice) {
        synchronized(discoveredMap) {
            discoveredMap[device.id] = device
            _devices.value = discoveredMap.values.toList()
        }
    }

    private fun enqueueResolve(serviceInfo: NsdServiceInfo, protocolLabel: String, kind: CastTargetKind) {
        synchronized(resolveQueue) {
            resolveQueue.addLast(serviceInfo to (protocolLabel to kind))
            if (!isResolvingNsd) {
                processNextResolve()
            }
        }
    }

    private fun processNextResolve() {
        val manager = nsdManager ?: return
        val next = synchronized(resolveQueue) {
            if (resolveQueue.isEmpty()) {
                isResolvingNsd = false
                null
            } else {
                isResolvingNsd = true
                resolveQueue.removeFirst()
            }
        } ?: return

        val (serviceInfo, meta) = next
        val (protocolLabel, kind) = meta
        val started = runCatching {
            @Suppress("DEPRECATION")
            manager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                    processNextResolve()
                }

                override fun onServiceResolved(resolved: NsdServiceInfo) {
                    val name = resolved.serviceName.ifBlank { protocolLabel }
                    @Suppress("DEPRECATION")
                    val host = resolved.host?.hostAddress
                    if (host != null) {
                        val key = "$kind:$name"
                        addDiscovered(
                            DiscoveredCastDevice(
                                id = key,
                                name = name,
                                protocol = protocolLabel,
                                hostOrDetail = "$host:${resolved.port}",
                                kind = kind,
                                hostIp = host
                            )
                        )
                    }
                    processNextResolve()
                }
            })
            true
        }.getOrDefault(false)
        if (!started) {
            processNextResolve()
        }
    }

    private fun startMdnsMultiScan() {
        val manager = nsdManager ?: return
        synchronized(nsdListeners) {
            if (nsdListeners.isNotEmpty()) return
        }

        val types = listOf(
            Triple("_googlecast._tcp.", "Google Cast / Android TV", CastTargetKind.GOOGLE_CAST),
            Triple("_airplay._tcp.", "AirPlay TV / Apple TV", CastTargetKind.AIRPLAY),
            Triple("_amzn-wplay._tcp.", "Amazon Fire TV", CastTargetKind.FIRE_TV)
        )

        for ((serviceType, protocolLabel, kind) in types) {
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {}
                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    enqueueResolve(serviceInfo, protocolLabel, kind)
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                    synchronized(discoveredMap) {
                        discoveredMap.remove("$kind:${serviceInfo.serviceName}")
                        _devices.value = discoveredMap.values.toList()
                    }
                }

                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    runCatching { manager.stopServiceDiscovery(this) }
                    synchronized(nsdListeners) { nsdListeners.remove(this) }
                }

                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    runCatching { manager.stopServiceDiscovery(this) }
                }
            }
            synchronized(nsdListeners) { nsdListeners.add(listener) }
            runCatching {
                manager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
            }
        }
    }

    private fun stopMdnsMultiScan() {
        val manager = nsdManager ?: return
        val copy = synchronized(nsdListeners) {
            nsdListeners.toList().also { nsdListeners.clear() }
        }
        synchronized(resolveQueue) {
            resolveQueue.clear()
            isResolvingNsd = false
        }
        copy.forEach { listener ->
            runCatching { manager.stopServiceDiscovery(listener) }
        }
    }
}
