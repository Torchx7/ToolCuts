package com.example.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

data class LanHostEntry(
    val ipAddress: String,
    val hostName: String,
    val openPorts: List<Int>,
    val latencyMs: Long
)

object NetworkLanTools {

    suspend fun scanSubnet(
        localIp: String,
        onProgress: (Int) -> Unit
    ): List<LanHostEntry> = withContext(Dispatchers.IO) {
        val parts = localIp.split(".")
        if (parts.size != 4 || localIp == "127.0.0.1") {
            return@withContext emptyList()
        }
        val prefix = "${parts[0]}.${parts[1]}.${parts[2]}"
        val semaphore = Semaphore(24)
        val commonPorts = listOf(80, 443, 22, 445, 8060, 8008, 8787)
        var scannedCount = 0

        coroutineScope {
            val jobs = (1..254).map { octet ->
                async {
                    semaphore.withPermit {
                        val ip = "$prefix.$octet"
                        val start = System.currentTimeMillis()
                        val open = mutableListOf<Int>()
                        for (port in commonPorts) {
                            val connected = runCatching {
                                Socket().use { s -> s.connect(InetSocketAddress(ip, port), 180) }
                                true
                            }.getOrDefault(false)
                            if (connected) open.add(port)
                        }
                        val reachable = if (open.isNotEmpty()) {
                            true
                        } else {
                            runCatching { InetAddress.getByName(ip).isReachable(220) }.getOrDefault(false)
                        }
                        synchronized(commonPorts) {
                            scannedCount += 1
                            if (scannedCount % 16 == 0 || scannedCount == 254) {
                                onProgress(scannedCount)
                            }
                        }
                        if (reachable) {
                            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                            val host = runCatching {
                                val resolved = InetAddress.getByName(ip).canonicalHostName
                                if (resolved == ip) "LAN Device" else resolved
                            }.getOrDefault("LAN Device")
                            LanHostEntry(
                                ipAddress = ip,
                                hostName = host,
                                openPorts = open,
                                latencyMs = elapsed
                            )
                        } else {
                            null
                        }
                    }
                }
            }
            jobs.awaitAll().filterNotNull().sortedBy {
                it.ipAddress.substringAfterLast('.').toIntOrNull() ?: 999
            }
        }
    }

    suspend fun sendWakeOnLan(
        macAddress: String,
        broadcastIp: String = "255.255.255.255",
        port: Int = 9
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = macAddress.trim().replace(":", "").replace("-", "").replace(".", "")
            require(cleaned.length == 12 && cleaned.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
                "Enter a valid 12-hex MAC address (e.g. AA:BB:CC:DD:EE:FF)"
            }
            val macBytes = ByteArray(6) { idx ->
                cleaned.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
            }
            val packetBytes = ByteArray(6 + 16 * 6)
            for (i in 0 until 6) packetBytes[i] = 0xFF.toByte()
            for (rep in 1..16) {
                System.arraycopy(macBytes, 0, packetBytes, rep * 6, 6)
            }

            val address = InetAddress.getByName(broadcastIp.trim().ifBlank { "255.255.255.255" })
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.send(DatagramPacket(packetBytes, packetBytes.size, address, port))
            }
            "Magic packet sent to $macAddress via $broadcastIp:$port"
        }
    }
}
