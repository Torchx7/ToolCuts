package com.example.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import kotlin.math.abs

enum class DiagnosticHealth {
    HEALTHY,
    DEGRADED,
    ACTION_NEEDED,
    OFFLINE
}

data class DiagnosticFinding(
    val title: String,
    val status: String,
    val isOk: Boolean,
    val explanation: String,
    val tip: String
)

data class NetworkDiagnosticReport(
    val health: DiagnosticHealth,
    val headline: String,
    val summaryExplanation: String,
    val interfaceName: String,
    val transport: String,
    val localAddresses: List<String>,
    val gatewayIp: String?,
    val dnsServers: List<String>,
    val wifiBand: String?,
    val signalDbm: Int?,
    val linkSpeedMbps: Int?,
    val isMetered: Boolean,
    val isValidatedInternet: Boolean,
    val isCaptivePortal: Boolean,
    val publicIp: String?,
    val edgeLocation: String?,
    val dnsLookupMs: Long?,
    val httpsPingMs: Long?,
    val findings: List<DiagnosticFinding>
)

data class DnsInspectResult(
    val host: String,
    val resolvedIps: List<String>,
    val lookupMs: Long,
    val httpStatusCode: Int?,
    val httpStatusSummary: String?,
    val serverHeader: String?,
    val error: String? = null
)

data class NetworkExplainerItem(
    val id: String,
    val title: String,
    val category: String, // "Metric", "Port", "HTTP", "Fix"
    val summary: String,
    val healthyRange: String,
    val troubleshooting: String,
    val samplePort: Int? = null
)

object NetworkDiagnosticEngine {

    val knowledgeBase: List<NetworkExplainerItem> = listOf(
        NetworkExplainerItem(
            id = "metric_rssi",
            title = "Wi-Fi Signal Strength (RSSI dBm)",
            category = "Metric",
            summary = "Measures how strong the radio signal from your router is at your phone, expressed as negative decibels (closer to 0 is stronger).",
            healthyRange = "-30 to -60 dBm (Excellent) • -61 to -70 dBm (Good) • Below -78 dBm (Weak/Drops)",
            troubleshooting = "Move closer to the router, avoid thick concrete/metal walls, or switch from 5 GHz to 2.4 GHz for longer wall-penetrating range."
        ),
        NetworkExplainerItem(
            id = "metric_band",
            title = "Wi-Fi Frequency Band (2.4 GHz vs 5 GHz vs 6 GHz)",
            category = "Metric",
            summary = "2.4 GHz travels farther through walls but is slower and crowded; 5 GHz & 6 GHz deliver much faster speeds and lower latency at shorter range.",
            healthyRange = "5 GHz / 6 GHz for speed, streaming, and casting • 2.4 GHz for distant rooms",
            troubleshooting = "If speeds drop unexpectedly far from the router, check if your device is stuck on weak 5 GHz or crowded 2.4 GHz channel 1/6/11."
        ),
        NetworkExplainerItem(
            id = "metric_ping_jitter",
            title = "Latency (Ping) vs Jitter",
            category = "Metric",
            summary = "Ping is the round-trip time for a packet to reach a server and return. Jitter is how wildly that ping fluctuates from packet to packet.",
            healthyRange = "Ping < 40 ms (Great) • Jitter < 10 ms (Stable for calls/gaming)",
            troubleshooting = "High jitter (>25 ms) causes voice crackles and video stutters even on fast Mbps plans. Pause background uploads, move closer to Wi-Fi, or disable congested VPNs."
        ),
        NetworkExplainerItem(
            id = "metric_dns",
            title = "DNS (Domain Name System)",
            category = "Metric",
            summary = "Translates human domain names (like google.com) into numeric IP addresses. Slow or broken DNS makes websites hang before loading.",
            healthyRange = "DNS lookup < 40 ms • Validated IPv4/IPv6 servers (e.g., 1.1.1.1, 8.8.8.8)",
            troubleshooting = "If your Gateway is reachable but websites don't open, set Private DNS in Android Settings to 1dot1dot1dot1.cloudflare-dns.com or dns.google."
        ),
        NetworkExplainerItem(
            id = "metric_gateway",
            title = "Default Gateway (Router IP)",
            category = "Metric",
            summary = "Your local router's address (often 192.168.1.1 or 192.168.0.1). Every internet packet passes through it first.",
            healthyRange = "Gateway reachable in < 10 ms",
            troubleshooting = "If the Gateway fails, the problem is between your phone and router (toggle Wi-Fi or reboot router). If Gateway succeeds but internet fails, your ISP/modem is offline."
        ),
        NetworkExplainerItem(
            id = "metric_captive",
            title = "Captive Portal",
            category = "Fix",
            summary = "A login or terms-acceptance webpage intercepted by hotel, airport, or café Wi-Fi before granting real internet access.",
            healthyRange = "No captive portal",
            troubleshooting = "Open any non-HTTPS page or tap the Android 'Sign in to Wi-Fi network' notification to complete the login screen."
        ),
        NetworkExplainerItem(
            id = "port_80_443",
            title = "Ports 80 (HTTP) & 443 (HTTPS)",
            category = "Port",
            summary = "Standard web traffic ports. Port 80 is unencrypted HTTP; Port 443 is TLS-encrypted HTTPS used by modern sites and APIs.",
            healthyRange = "Open outbound for internet browsing",
            troubleshooting = "If 443 fails on all hosts, check firewall rules, captive portals, or VPN blocks.",
            samplePort = 443
        ),
        NetworkExplainerItem(
            id = "port_53",
            title = "Port 53 (DNS)",
            category = "Port",
            summary = "Handles standard unencrypted DNS name lookups (UDP/TCP 53).",
            healthyRange = "Open to your router or public DNS",
            troubleshooting = "Blocked port 53 without DNS-over-TLS/HTTPS breaks domain resolution.",
            samplePort = 53
        ),
        NetworkExplainerItem(
            id = "port_22",
            title = "Port 22 (SSH / SFTP)",
            category = "Port",
            summary = "Encrypted remote terminal and secure file transfer for Linux servers, Raspberry Pis, and NAS devices.",
            healthyRange = "Open only on trusted LAN/admin hosts",
            troubleshooting = "If connection is refused, verify sshd is running and firewall allows port 22.",
            samplePort = 22
        ),
        NetworkExplainerItem(
            id = "port_8060",
            title = "Port 8060 (Roku ECP) & 8008 (Chromecast)",
            category = "Port",
            summary = "Local control ports used by Smart TVs and streaming sticks (Roku External Control Protocol on 8060; Google Cast on 8008/8009).",
            healthyRange = "Open on same Wi-Fi LAN (disable AP Isolation)",
            troubleshooting = "If ToolCuts Cast can't see your TV, check router settings and disable 'AP Isolation' or 'Client Isolation'.",
            samplePort = 8060
        ),
        NetworkExplainerItem(
            id = "port_8787",
            title = "Port 8787 (ToolCuts Drop & TV Receiver)",
            category = "Port",
            summary = "Local HTTP port opened by ToolCuts Raft when you run Fast File Share or Universal TV Cast Receiver.",
            healthyRange = "Listening while Share/Cast server is active",
            troubleshooting = "Ensure both devices are on the same Wi-Fi network without Guest/AP isolation.",
            samplePort = 8787
        ),
        NetworkExplainerItem(
            id = "http_200_300",
            title = "HTTP 200 OK & 301/302 Redirect",
            category = "HTTP",
            summary = "200 means the server responded normally. 301/302 means the address moved or redirected (common on login portals or http→https upgrades).",
            healthyRange = "200–299 Success • 301–308 Redirect",
            troubleshooting = "Unexpected 302 redirects on public Wi-Fi usually indicate a Captive Portal login wall."
        ),
        NetworkExplainerItem(
            id = "http_401_403_404",
            title = "HTTP 401, 403 & 404 (Client Errors)",
            category = "HTTP",
            summary = "401 = login/token missing; 403 = server understood request but refuses permission; 404 = path/file does not exist on that server.",
            healthyRange = "Expected only on protected/missing paths",
            troubleshooting = "Check URL spelling (404), authentication credentials (401), or IP/VPN allowlists (403)."
        ),
        NetworkExplainerItem(
            id = "http_500_502_503",
            title = "HTTP 500, 502 & 503 (Server Errors)",
            category = "HTTP",
            summary = "The remote server or upstream proxy crashed (500), got a bad response from its backend (502), or is overloaded/in maintenance (503).",
            healthyRange = "Should not occur on healthy services",
            troubleshooting = "Wait and retry—this indicates an issue on the website's server rather than your Wi-Fi."
        )
    )

    fun explainHttpCode(code: Int): String = when (code) {
        in 200..299 -> "Success ($code) — Server responded normally."
        301, 308 -> "Permanent Redirect ($code) — Resource moved to a new URL."
        302, 303, 307 -> "Temporary Redirect ($code) — Server redirected request (check for login/captive portal)."
        400 -> "Bad Request (400) — Request syntax rejected by server."
        401 -> "Unauthorized (401) — Authentication required."
        403 -> "Forbidden (403) — Server blocked access (permission or firewall)."
        404 -> "Not Found (404) — Domain reachable, but that path does not exist."
        429 -> "Too Many Requests (429) — Rate limit exceeded."
        500 -> "Internal Server Error (500) — Remote server application failed."
        502 -> "Bad Gateway (502) — Upstream backend failed behind proxy."
        503 -> "Service Unavailable (503) — Server overloaded or down for maintenance."
        else -> "HTTP Status $code"
    }

    @Suppress("DEPRECATION")
    suspend fun runFullDiagnostics(context: Context): NetworkDiagnosticReport = withContext(Dispatchers.IO) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val linkProps = activeNetwork?.let { cm.getLinkProperties(it) }

        if (activeNetwork == null || caps == null) {
            return@withContext NetworkDiagnosticReport(
                health = DiagnosticHealth.OFFLINE,
                headline = "No Active Network Connection",
                summaryExplanation = "Your device has no active Wi-Fi, Cellular, or Ethernet interface. Enable Wi-Fi or Mobile Data to restore connectivity.",
                interfaceName = "None",
                transport = "Offline",
                localAddresses = emptyList(),
                gatewayIp = null,
                dnsServers = emptyList(),
                wifiBand = null,
                signalDbm = null,
                linkSpeedMbps = null,
                isMetered = true,
                isValidatedInternet = false,
                isCaptivePortal = false,
                publicIp = null,
                edgeLocation = null,
                dnsLookupMs = null,
                httpsPingMs = null,
                findings = listOf(
                    DiagnosticFinding(
                        title = "Network Interface",
                        status = "Offline",
                        isOk = false,
                        explanation = "Android reports no active default network.",
                        tip = "Turn off Airplane Mode and connect to Wi-Fi or Cellular."
                    )
                )
            )
        }

        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Network"
        }

        var wifiInfo: WifiInfo? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            wifiInfo = caps.transportInfo as? WifiInfo
        }
        if (wifiInfo == null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            wifiInfo = runCatching { wm?.connectionInfo }.getOrNull()
        }

        val freq = wifiInfo?.frequency?.takeIf { it > 0 }
        val band = freq?.let {
            when {
                it in 2400..2500 -> "2.4 GHz ($it MHz)"
                it in 4900..5900 -> "5 GHz ($it MHz)"
                it > 5900 -> "6 GHz ($it MHz)"
                else -> "$it MHz"
            }
        }
        val signalDbm = wifiInfo?.rssi?.takeIf { it in -120..-10 }
        val linkSpeed = wifiInfo?.linkSpeed?.takeIf { it > 0 }

        val localAddrs = linkProps?.linkAddresses?.map {
            "${it.address.hostAddress}/${it.prefixLength}"
        }.orEmpty().ifEmpty { listOf(NetworkUtils.getLocalIpv4Address()) }

        val gatewayIp = linkProps?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway != null }
            ?.gateway?.hostAddress
            ?: linkProps?.routes?.firstOrNull { it.gateway != null }?.gateway?.hostAddress

        val dnsServers = linkProps?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()
        val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val isCaptive = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
        val isMetered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)

        val findings = mutableListOf<DiagnosticFinding>()

        // 1. Signal Check (if Wi-Fi)
        if (signalDbm != null) {
            val signalOk = signalDbm >= -72
            findings.add(
                DiagnosticFinding(
                    title = "Wi-Fi Radio Signal",
                    status = "$signalDbm dBm${band?.let { " • $it" } ?: ""}",
                    isOk = signalOk,
                    explanation = when {
                        signalDbm >= -60 -> "Strong Wi-Fi signal with minimal packet loss."
                        signalDbm >= -72 -> "Usable Wi-Fi signal suitable for browsing and HD streaming."
                        else -> "Weak signal ($signalDbm dBm) — likely causing slow speeds, jitter, or dropouts."
                    },
                    tip = if (signalOk) "Signal quality is healthy." else "Move closer to the router or switch to 2.4 GHz if behind walls."
                )
            )
        }

        // 2. Gateway Check
        var gatewayOk = false
        if (!gatewayIp.isNullOrBlank()) {
            val gwStart = System.nanoTime()
            gatewayOk = runCatching { InetAddress.getByName(gatewayIp).isReachable(1200) }.getOrDefault(false) ||
                runCatching { Socket().use { it.connect(InetSocketAddress(gatewayIp, 80), 900) }; true }.getOrDefault(false) ||
                runCatching { Socket().use { it.connect(InetSocketAddress(gatewayIp, 53), 900) }; true }.getOrDefault(false)
            val gwMs = ((System.nanoTime() - gwStart) / 1_000_000L).coerceAtLeast(1L)
            findings.add(
                DiagnosticFinding(
                    title = "Router / Gateway ($gatewayIp)",
                    status = if (gatewayOk) "Reachable ($gwMs ms)" else "No Response",
                    isOk = gatewayOk,
                    explanation = if (gatewayOk) {
                        "Your phone can communicate cleanly with your local router/gateway."
                    } else {
                        "Gateway did not respond to ICMP or ports 80/53 (some routers block pings, or local link is stalled)."
                    },
                    tip = if (gatewayOk) "Local router link is healthy." else "If internet also fails, reconnect Wi-Fi or restart your router."
                )
            )
        }

        // 3. DNS Resolution Check
        var dnsMs: Long? = null
        val dnsOk = runCatching {
            val t0 = System.nanoTime()
            val resolved = InetAddress.getAllByName("cloudflare.com")
            dnsMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
            resolved.isNotEmpty()
        }.getOrDefault(false)
        findings.add(
            DiagnosticFinding(
                title = "DNS Name Resolution",
                status = if (dnsOk) "OK (${dnsMs} ms)" else "Failed",
                isOk = dnsOk,
                explanation = if (dnsOk) {
                    "Domains resolve cleanly using ${dnsServers.firstOrNull() ?: "system DNS"} in ${dnsMs} ms."
                } else {
                    "Your device could not convert domain names into IP addresses."
                },
                tip = if (dnsOk) "DNS lookup speed is healthy." else "Check Private DNS settings or switch DNS to 1.1.1.1 / 8.8.8.8."
            )
        )

        // 4. HTTPS Internet & Public IP Trace
        var httpsMs: Long? = null
        var publicIp: String? = null
        var edgeLoc: String? = null
        val httpsOk = runCatching {
            val t0 = System.nanoTime()
            val conn = (URL("https://1.1.1.1/cdn-cgi/trace").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 3500
                setRequestProperty("User-Agent", "ToolCutsRaft/1.0 (Android)")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) return@runCatching false
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                httpsMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                publicIp = Regex("^ip=(.+)$", RegexOption.MULTILINE).find(body)?.groupValues?.get(1)?.trim()
                edgeLoc = Regex("^colo=(.+)$", RegexOption.MULTILINE).find(body)?.groupValues?.get(1)?.trim()
                true
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)

        findings.add(
            DiagnosticFinding(
                title = "HTTPS Internet & Edge Path",
                status = if (httpsOk) "Connected (${httpsMs} ms)" else "Blocked / Offline",
                isOk = httpsOk,
                explanation = if (httpsOk) {
                    "Encrypted HTTPS traffic reaches the internet cleanly${publicIp?.let { " via public IP $it" } ?: ""}."
                } else {
                    "HTTPS traffic could not reach the internet."
                },
                tip = if (httpsOk) "End-to-end internet path is active." else if (isCaptive) "Sign in to the Wi-Fi Captive Portal login page." else "Check ISP modem status or VPN configuration."
            )
        )

        val health = when {
            isCaptive -> DiagnosticHealth.ACTION_NEEDED
            !httpsOk && !dnsOk -> DiagnosticHealth.OFFLINE
            !httpsOk || !dnsOk || (signalDbm != null && signalDbm < -75) || (httpsMs ?: 0L) > 1500L -> DiagnosticHealth.DEGRADED
            else -> DiagnosticHealth.HEALTHY
        }

        val headline = when (health) {
            DiagnosticHealth.HEALTHY -> "Connection Healthy"
            DiagnosticHealth.ACTION_NEEDED -> "Wi-Fi Login Required (Captive Portal)"
            DiagnosticHealth.DEGRADED -> "Degraded or Weak Connection"
            DiagnosticHealth.OFFLINE -> "No Internet Access"
        }

        val summaryExplanation = when (health) {
            DiagnosticHealth.HEALTHY -> "Your $transport connection has validated internet access, working DNS (${dnsMs ?: 0} ms), and responsive HTTPS (${httpsMs ?: 0} ms)."
            DiagnosticHealth.ACTION_NEEDED -> "You are connected to Wi-Fi, but a network login screen (Captive Portal) is blocking internet access."
            DiagnosticHealth.DEGRADED -> "You are online, but weak signal, high latency, or DNS issues may slow down browsing or casting."
            DiagnosticHealth.OFFLINE -> if (gatewayOk) "Your router is reachable, so your ISP modem or upstream DNS is likely down." else "Cannot reach the internet or upstream DNS."
        }

        NetworkDiagnosticReport(
            health = health,
            headline = headline,
            summaryExplanation = summaryExplanation,
            interfaceName = linkProps?.interfaceName ?: transport,
            transport = transport,
            localAddresses = localAddrs,
            gatewayIp = gatewayIp,
            dnsServers = dnsServers,
            wifiBand = band,
            signalDbm = signalDbm,
            linkSpeedMbps = linkSpeed,
            isMetered = isMetered,
            isValidatedInternet = isValidated,
            isCaptivePortal = isCaptive,
            publicIp = publicIp,
            edgeLocation = edgeLoc,
            dnsLookupMs = dnsMs,
            httpsPingMs = httpsMs,
            findings = findings
        )
    }

    suspend fun inspectDomainAndHttp(rawInput: String): DnsInspectResult = withContext(Dispatchers.IO) {
        val cleanHost = rawInput.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore(":")

        if (cleanHost.isEmpty()) {
            return@withContext DnsInspectResult(
                host = cleanHost,
                resolvedIps = emptyList(),
                lookupMs = 0L,
                httpStatusCode = null,
                httpStatusSummary = null,
                serverHeader = null,
                error = "Enter a domain name like cloudflare.com"
            )
        }

        try {
            val t0 = System.nanoTime()
            val addrs = InetAddress.getAllByName(cleanHost)
            val lookupMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
            val ips = addrs.mapNotNull { addr ->
                val tag = if (addr is Inet4Address) "IPv4" else "IPv6"
                addr.hostAddress?.let { "$tag: $it" }
            }.distinct()

            var statusCode: Int? = null
            var serverHdr: String? = null
            runCatching {
                val conn = (URL("https://$cleanHost/").openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    instanceFollowRedirects = false
                    connectTimeout = 3000
                    readTimeout = 3000
                    setRequestProperty("User-Agent", "ToolCutsRaft/1.0 (Android)")
                }
                try {
                    statusCode = conn.responseCode
                    serverHdr = conn.getHeaderField("Server")
                } finally {
                    conn.disconnect()
                }
                if (statusCode == 405) {
                    val getConn = (URL("https://$cleanHost/").openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        instanceFollowRedirects = false
                        connectTimeout = 3000
                        readTimeout = 3000
                        setRequestProperty("User-Agent", "ToolCutsRaft/1.0 (Android)")
                    }
                    try {
                        statusCode = getConn.responseCode
                        serverHdr = getConn.getHeaderField("Server")
                    } finally {
                        getConn.disconnect()
                    }
                }
            }

            DnsInspectResult(
                host = cleanHost,
                resolvedIps = ips,
                lookupMs = lookupMs,
                httpStatusCode = statusCode,
                httpStatusSummary = statusCode?.let { explainHttpCode(it) },
                serverHeader = serverHdr
            )
        } catch (e: Exception) {
            DnsInspectResult(
                host = cleanHost,
                resolvedIps = emptyList(),
                lookupMs = 0L,
                httpStatusCode = null,
                httpStatusSummary = null,
                serverHeader = null,
                error = "DNS failed: ${e.localizedMessage ?: "Host not found"}"
            )
        }
    }
}
