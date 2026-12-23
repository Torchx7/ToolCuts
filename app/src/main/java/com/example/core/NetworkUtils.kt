package com.example.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

data class NetworkSnapshot(
    val isConnected: Boolean = false,
    val transportLabel: String = "Offline",
    val localIp: String = "127.0.0.1",
    val linkSpeedMbps: Int? = null,
    val frequencyMhz: Int? = null,
    val signalRssiDbm: Int? = null
)

data class PingResult(
    val host: String,
    val port: Int?,
    val reachable: Boolean,
    val latencyMs: Long,
    val detail: String
)

object NetworkUtils {

    fun getLocalIpv4Address(): String {
        val interfaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList() }.getOrNull()
            .orEmpty()
        var fallbackIp: String? = null
        for (intf in interfaces) {
            if (!intf.isUp || intf.isLoopback) continue
            val isWifi = intf.name.startsWith("wlan", ignoreCase = true) ||
                intf.name.startsWith("ap", ignoreCase = true)
            for (addr in intf.inetAddresses) {
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    val hostAddr = addr.hostAddress ?: continue
                    if (isWifi) return hostAddr
                    if (fallbackIp == null) fallbackIp = hostAddr
                }
            }
        }
        return fallbackIp ?: "127.0.0.1"
    }

    @Suppress("DEPRECATION")
    fun getNetworkSnapshot(context: Context): NetworkSnapshot {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkSnapshot()
        val activeNetwork = cm.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        if (caps == null) {
            return NetworkSnapshot(isConnected = false, transportLabel = "Offline", localIp = getLocalIpv4Address())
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

        return NetworkSnapshot(
            isConnected = true,
            transportLabel = transport,
            localIp = getLocalIpv4Address(),
            linkSpeedMbps = wifiInfo?.linkSpeed?.takeIf { it > 0 },
            frequencyMhz = wifiInfo?.frequency?.takeIf { it > 0 },
            signalRssiDbm = wifiInfo?.rssi?.takeIf { it in -120..-10 }
        )
    }

    suspend fun probeHost(host: String, port: Int? = null, timeoutMs: Int = 2500): PingResult =
        withContext(Dispatchers.IO) {
            val cleanHost = host.trim()
            if (cleanHost.isEmpty()) {
                return@withContext PingResult(cleanHost, port, false, 0L, "Enter a valid host or IP")
            }
            val start = System.currentTimeMillis()
            return@withContext try {
                if (port != null && port in 1..65535) {
                    Socket().use { socket ->
                        socket.connect(InetSocketAddress(cleanHost, port), timeoutMs)
                    }
                    val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                    PingResult(cleanHost, port, true, elapsed, "TCP port $port open")
                } else {
                    val addr = InetAddress.getByName(cleanHost)
                    val ok = addr.isReachable(timeoutMs)
                    val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                    if (ok) {
                        PingResult(cleanHost, null, true, elapsed, "Resolved ${addr.hostAddress}")
                    } else {
                        // Try TCP 443/80 fallback since ICMP is often blocked on Android
                        val tcp443 = runCatching {
                            Socket().use { it.connect(InetSocketAddress(addr, 443), timeoutMs) }
                            true
                        }.getOrDefault(false)
                        val tcp80 = if (!tcp443) {
                            runCatching {
                                Socket().use { it.connect(InetSocketAddress(addr, 80), timeoutMs) }
                                true
                            }.getOrDefault(false)
                        } else false
                        val openFallbackPort = when {
                            tcp443 -> 443
                            tcp80 -> 80
                            else -> null
                        }
                        val totalElapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                        PingResult(
                            cleanHost,
                            openFallbackPort,
                            openFallbackPort != null,
                            totalElapsed,
                            when (openFallbackPort) {
                                443 -> "Reachable via HTTPS (443)"
                                80 -> "Reachable via HTTP (80)"
                                else -> "Host unreachable / ICMP filtered"
                            }
                        )
                    }
                }
            } catch (e: Exception) {
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                PingResult(cleanHost, port, false, elapsed, e.localizedMessage ?: "Connection failed")
            }
        }
}
