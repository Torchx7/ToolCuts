package com.example.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

data class PortScanEntry(
    val port: Int,
    val serviceName: String,
    val isOpen: Boolean,
    val latencyMs: Long
)

data class PortScanSummary(
    val host: String,
    val resolvedIp: String,
    val scannedCount: Int,
    val openCount: Int,
    val elapsedMs: Long,
    val entries: List<PortScanEntry>
)

object NetPortScannerUtils {

    val PRESET_WEB = listOf(80, 443, 8000, 8080, 8443, 3000, 5000, 8787)
    val PRESET_ADMIN = listOf(21, 22, 23, 25, 53, 110, 143, 445, 3389, 5900)
    val PRESET_DATABASE = listOf(1433, 1521, 3306, 5432, 6379, 27017)
    val PRESET_CAST_MEDIA = listOf(554, 1900, 5000, 7000, 8008, 8009, 8060, 8787, 9080, 32400)

    private val SERVICE_NAMES = mapOf(
        21 to "FTP", 22 to "SSH", 23 to "Telnet", 25 to "SMTP", 53 to "DNS",
        80 to "HTTP", 110 to "POP3", 143 to "IMAP", 443 to "HTTPS", 445 to "SMB",
        554 to "RTSP", 1433 to "MSSQL", 1521 to "Oracle", 1900 to "SSDP",
        3000 to "Dev Web", 3306 to "MySQL", 3389 to "RDP", 5000 to "AirPlay/HTTP",
        5432 to "PostgreSQL", 5900 to "VNC", 6379 to "Redis", 7000 to "AirPlay",
        8000 to "HTTP Alt", 8008 to "Cast HTTP", 8009 to "Cast TLS", 8060 to "Roku ECP",
        8080 to "HTTP Proxy", 8443 to "HTTPS Alt", 8787 to "ToolCuts Portal",
        9080 to "Media", 27017 to "MongoDB", 32400 to "Plex"
    )

    fun parsePortSpec(raw: String, maxPorts: Int = 64): Result<List<Int>> = runCatching {
        val clean = raw.trim()
        require(clean.isNotEmpty()) { "Enter ports like 22,80,443 or 8000-8010" }
        val ports = linkedSetOf<Int>()
        for (token in clean.split(Regex("[,\\s]+"))) {
            if (token.isEmpty()) continue
            if (token.contains('-')) {
                val bounds = token.split('-')
                require(bounds.size == 2) { "Invalid range '$token'" }
                val start = bounds[0].toIntOrNull() ?: error("Invalid port '${bounds[0]}'")
                val end = bounds[1].toIntOrNull() ?: error("Invalid port '${bounds[1]}'")
                require(start in 1..65535 && end in 1..65535 && start <= end) {
                    "Range '$token' must be within 1–65535"
                }
                for (p in start..end) {
                    ports.add(p)
                    if (ports.size >= maxPorts) break
                }
            } else {
                val p = token.toIntOrNull() ?: error("Invalid port '$token'")
                require(p in 1..65535) { "Port $p must be within 1–65535" }
                ports.add(p)
            }
            if (ports.size >= maxPorts) break
        }
        require(ports.isNotEmpty()) { "No valid ports specified." }
        ports.sorted()
    }

    suspend fun scanPorts(
        rawHost: String,
        ports: List<Int>,
        timeoutMs: Int = 450,
        concurrency: Int = 12
    ): Result<PortScanSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val host = rawHost.trim()
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore("/")
                .substringBefore(":")
            require(host.isNotBlank()) { "Enter a hostname or IP address." }
            require(ports.isNotEmpty()) { "Provide at least one port to scan." }

            val startNs = System.nanoTime()
            val resolved = InetAddress.getByName(host)
            val resolvedIp = resolved.hostAddress ?: host
            val semaphore = Semaphore(concurrency.coerceIn(1, 24))
            val safeTimeout = timeoutMs.coerceIn(150, 2500)

            val entries = ports.map { port ->
                async {
                    semaphore.withPermit {
                        val t0 = System.nanoTime()
                        val open = runCatching {
                            Socket().use { sock ->
                                sock.connect(InetSocketAddress(resolved, port), safeTimeout)
                            }
                            true
                        }.getOrDefault(false)
                        val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                        PortScanEntry(
                            port = port,
                            serviceName = SERVICE_NAMES[port] ?: "TCP",
                            isOpen = open,
                            latencyMs = ms
                        )
                    }
                }
            }.awaitAll().sortedBy { it.port }

            val elapsed = (System.nanoTime() - startNs) / 1_000_000L
            PortScanSummary(
                host = host,
                resolvedIp = resolvedIp,
                scannedCount = entries.size,
                openCount = entries.count { it.isOpen },
                elapsedMs = elapsed,
                entries = entries
            )
        }
    }
}
