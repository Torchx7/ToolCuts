package com.example

import com.example.core.NetworkDiagnosticEngine
import com.example.core.NetworkLanTools
import com.example.core.NetworkUtils
import com.example.core.SecurityToolsUtils
import com.example.core.SpeedTestEngine
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.ServerSocket

class CoreEnginesTest {

    @Test
    fun `computeJitter handles empty, single, identical, and varying samples`() {
        assertEquals(0f, SpeedTestEngine.computeJitter(emptyList()), 0.001f)
        assertEquals(0f, SpeedTestEngine.computeJitter(listOf(25f)), 0.001f)
        assertEquals(0f, SpeedTestEngine.computeJitter(listOf(20f, 20f, 20f)), 0.001f)
        // diffs: |30-20|=10, |25-30|=5, |35-25|=10 -> avg = 25/3
        assertEquals(25f / 3f, SpeedTestEngine.computeJitter(listOf(20f, 30f, 25f, 35f)), 0.01f)
    }

    @Test
    fun `measureDownload returns positive throughput on 200 OK`() = runTest {
        val payload = ByteArray(256 * 1024) { 0x41 }
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/down") { exchange ->
            exchange.sendResponseHeaders(200, payload.size.toLong())
            exchange.responseBody.use { it.write(payload) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/down"
            val result = SpeedTestEngine.measureDownload(
                downloadUrl = url,
                durationMs = 450L,
                workerCount = 2
            ) { _, _ -> }
            assertTrue("Expected bytes > 0, got ${result.bytesTransferred}", result.bytesTransferred > 0L)
            assertTrue("Expected mbps > 0, got ${result.mbps}", result.mbps > 0f)
            assertNull(result.errorMessage)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `measureDownload reports clean error without raw url on HTTP 403`() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/forbidden") { exchange ->
            exchange.sendResponseHeaders(403, 0)
            exchange.responseBody.close()
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/forbidden"
            val result = SpeedTestEngine.measureDownload(
                downloadUrl = url,
                durationMs = 350L,
                workerCount = 1
            ) { _, _ -> }
            assertEquals(0L, result.bytesTransferred)
            assertNotNull(result.errorMessage)
            assertTrue(result.errorMessage!!.contains("403"))
            assertFalse("Error must not leak raw URL", result.errorMessage!!.startsWith("http"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `measureUpload measures throughput on 200 OK and captures 500 error`() = runTest {
        val okServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        okServer.createContext("/up") { exchange ->
            exchange.requestBody.use { it.readBytes() }
            exchange.sendResponseHeaders(200, 0)
            exchange.responseBody.close()
        }
        okServer.start()
        try {
            val okUrl = "http://127.0.0.1:${okServer.address.port}/up"
            val okResult = SpeedTestEngine.measureUpload(
                uploadUrl = okUrl,
                durationMs = 400L,
                workerCount = 1
            ) { _, _ -> }
            assertTrue(okResult.bytesTransferred > 0L)
            assertTrue(okResult.mbps > 0f)
        } finally {
            okServer.stop(0)
        }

        val errServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        errServer.createContext("/up500") { exchange ->
            exchange.requestBody.use { it.readBytes() }
            exchange.sendResponseHeaders(500, 0)
            exchange.responseBody.close()
        }
        errServer.start()
        try {
            val errUrl = "http://127.0.0.1:${errServer.address.port}/up500"
            val errResult = SpeedTestEngine.measureUpload(
                uploadUrl = errUrl,
                durationMs = 400L,
                workerCount = 1
            ) { _, _ -> }
            assertEquals("HTTP 500", errResult.errorMessage)
        } finally {
            errServer.stop(0)
        }
    }

    @Test
    fun `NetworkDiagnosticEngine explains HTTP codes and has unique knowledge base entries`() {
        assertTrue(NetworkDiagnosticEngine.explainHttpCode(200).contains("Success"))
        assertTrue(NetworkDiagnosticEngine.explainHttpCode(301).contains("Redirect"))
        assertTrue(NetworkDiagnosticEngine.explainHttpCode(302).contains("Redirect"))
        assertTrue(NetworkDiagnosticEngine.explainHttpCode(400).contains("400"))
        assertTrue(NetworkDiagnosticEngine.explainHttpCode(401).contains("Unauthorized"))
        assertTrue(NetworkDiagnosticEngine.explainHttpCode(403).contains("Forbidden"))
        assertTrue(NetworkDiagnosticEngine.explainHttpCode(404).contains("Not Found"))
        assertTrue(NetworkDiagnosticEngine.explainHttpCode(429).contains("429"))
        assertTrue(NetworkDiagnosticEngine.explainHttpCode(500).contains("Internal Server Error"))
        assertTrue(NetworkDiagnosticEngine.explainHttpCode(502).contains("Bad Gateway"))
        assertTrue(NetworkDiagnosticEngine.explainHttpCode(503).contains("Service Unavailable"))
        assertTrue(NetworkDiagnosticEngine.explainHttpCode(418).contains("418"))

        val kb = NetworkDiagnosticEngine.knowledgeBase
        assertTrue(kb.isNotEmpty())
        assertEquals(kb.size, kb.map { it.id }.toSet().size)
    }

    @Test
    fun `inspectDomainAndHttp validates empty host`() = runTest {
        val result = NetworkDiagnosticEngine.inspectDomainAndHttp("   https://   ")
        assertNotNull(result.error)
        assertTrue(result.resolvedIps.isEmpty())
    }

    @Test
    fun `NetworkLanTools rejects invalid subnets and sends valid WakeOnLan packet`() = runTest {
        assertTrue(NetworkLanTools.scanSubnet("127.0.0.1") {}.isEmpty())
        assertTrue(NetworkLanTools.scanSubnet("999.1.1.1") {}.isEmpty())
        assertTrue(NetworkLanTools.scanSubnet("192.168.1") {}.isEmpty())

        val invalidMac = NetworkLanTools.sendWakeOnLan("NOT-A-MAC", "127.0.0.1")
        assertTrue(invalidMac.isFailure)

        DatagramSocket(0).use { receiver ->
            receiver.soTimeout = 1500
            val port = receiver.localPort
            val sendResult = NetworkLanTools.sendWakeOnLan("AA:BB:CC:DD:EE:FF", "127.0.0.1", port)
            assertTrue(sendResult.isSuccess)

            val buf = ByteArray(102)
            val pkt = DatagramPacket(buf, buf.size)
            receiver.receive(pkt)
            assertEquals(102, pkt.length)
            for (i in 0 until 6) {
                assertEquals(0xFF.toByte(), buf[i])
            }
            assertEquals(0xAA.toByte(), buf[6])
            assertEquals(0xFF.toByte(), buf[11])
        }
    }

    @Test
    fun `NetworkUtils probeHost reaches local TCP port and rejects empty host`() = runTest {
        val emptyRes = NetworkUtils.probeHost("   ")
        assertFalse(emptyRes.reachable)

        ServerSocket(0).use { server ->
            val res = NetworkUtils.probeHost("127.0.0.1", port = server.localPort, timeoutMs = 1000)
            assertTrue(res.reachable)
            assertEquals(server.localPort, res.port)
        }
    }

    @Test
    fun `SecurityToolsUtils generatePassword guarantees selected character classes and length bounds`() {
        val res = SecurityToolsUtils.generatePassword(
            length = 12,
            includeUpper = true,
            includeLower = true,
            includeDigits = true,
            includeSymbols = true
        )
        assertEquals(12, res.password.length)
        assertTrue("Must contain uppercase", res.password.any { it in 'A'..'Z' })
        assertTrue("Must contain lowercase", res.password.any { it in 'a'..'z' })
        assertTrue("Must contain digit", res.password.any { it in '0'..'9' })
        assertTrue("Must contain symbol", res.password.any { !it.isLetterOrDigit() })
        assertTrue(res.entropyBits > 0)

        assertEquals(
            6,
            SecurityToolsUtils.generatePassword(2, false, false, false, false).password.length
        )
        assertEquals(
            64,
            SecurityToolsUtils.generatePassword(200, true, false, false, false).password.length
        )
    }
}
