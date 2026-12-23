package com.example

import com.example.core.CompassMath
import com.example.core.DevAndDeviceUtils
import com.example.core.MarkdownBlock
import com.example.core.NetworkDiagnosticEngine
import com.example.core.NetworkLanTools
import com.example.core.NetworkUtils
import com.example.core.NfcTagHelper
import com.example.core.ProToolsUtils
import com.example.core.SecurityToolsUtils
import com.example.core.SpeedTestEngine
import com.example.core.SpeedTestServer
import com.example.core.WifiAccessPoint
import com.example.core.WifiAnalyzerEngine
import com.example.core.WifiBand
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
            val errMsg = result.errorMessage.orEmpty()
            assertTrue(errMsg.contains("403"))
            assertFalse("Error must not leak raw URL", errMsg.startsWith("http"))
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

    @Test
    fun `SpeedTestEngine orders endpoints, evaluates quality, and formats download ETAs`() {
        val autoOrder = SpeedTestEngine.orderedEndpointsFor(SpeedTestServer.AUTO)
        assertEquals(4, autoOrder.size)
        assertTrue(autoOrder.first().first.contains("cloudflare.com"))
        assertTrue(autoOrder.first().first.contains("bytes=10000000"))

        val ovhOrder = SpeedTestEngine.orderedEndpointsFor(SpeedTestServer.OVH)
        assertEquals(4, ovhOrder.size)
        assertTrue(ovhOrder.first().first.contains("ovh.net"))

        val cacheFlyOrder = SpeedTestEngine.orderedEndpointsFor(SpeedTestServer.CACHEFLY)
        assertTrue(cacheFlyOrder.first().first.contains("cachefly.net"))

        val excellent = SpeedTestEngine.evaluateQuality(150f, 40f, 18f, 3f)
        assertEquals("Excellent", excellent.grade)
        assertTrue(excellent.supports4k)
        assertTrue(excellent.supportsHdCalls)
        assertTrue(excellent.supportsLowPingGaming)

        val great = SpeedTestEngine.evaluateQuality(50f, 10f, 45f, 10f)
        assertEquals("Great", great.grade)
        assertTrue(great.supports4k)

        val good = SpeedTestEngine.evaluateQuality(20f, 3f, 80f, 20f)
        assertEquals("Good", good.grade)
        assertFalse(good.supports4k)
        assertTrue(good.supportsHdCalls)
        assertFalse(good.supportsLowPingGaming)

        val fair = SpeedTestEngine.evaluateQuality(8f, 1f, 90f, 40f)
        assertEquals("Fair", fair.grade)
        assertFalse(fair.supportsHdCalls)

        val slow = SpeedTestEngine.evaluateQuality(2f, 0.5f, 120f, 50f)
        assertEquals("Slow", slow.grade)

        assertEquals("—", SpeedTestEngine.formatEstimatedDownloadTime(100.0, 0f))
        assertEquals("< 1s", SpeedTestEngine.formatEstimatedDownloadTime(1.0, 100f))
        assertEquals("8s", SpeedTestEngine.formatEstimatedDownloadTime(100.0, 100f))
        assertEquals("1m 20s", SpeedTestEngine.formatEstimatedDownloadTime(100.0, 10f))
        assertEquals("2h 13m", SpeedTestEngine.formatEstimatedDownloadTime(1000.0, 1f))
    }

    @Test
    fun `DevAndDeviceUtils calculateSubnet handles standard, point-to-point, host, and invalid CIDRs`() {
        val lan = DevAndDeviceUtils.calculateSubnet("192.168.1.10/24").getOrThrow()
        assertEquals("192.168.1.0", lan.networkAddress)
        assertEquals("192.168.1.255", lan.broadcastAddress)
        assertEquals("255.255.255.0", lan.subnetMask)
        assertEquals("0.0.0.255", lan.wildcardMask)
        assertEquals("192.168.1.1", lan.firstUsableHost)
        assertEquals("192.168.1.254", lan.lastUsableHost)
        assertEquals(256L, lan.totalAddresses)
        assertEquals(254L, lan.usableHosts)
        assertEquals("Class C", lan.ipClass)
        assertTrue(lan.isPrivate)

        val p2p = DevAndDeviceUtils.calculateSubnet("10.0.0.0/31").getOrThrow()
        assertEquals(2L, p2p.usableHosts)
        assertEquals("10.0.0.0", p2p.firstUsableHost)
        assertEquals("10.0.0.1", p2p.lastUsableHost)
        assertTrue(p2p.isPrivate)

        val single = DevAndDeviceUtils.calculateSubnet("8.8.8.8/32").getOrThrow()
        assertEquals(1L, single.totalAddresses)
        assertEquals(1L, single.usableHosts)
        assertFalse(single.isPrivate)

        assertTrue(DevAndDeviceUtils.calculateSubnet("").isFailure)
        assertTrue(DevAndDeviceUtils.calculateSubnet("192.168.1.999/24").isFailure)
        assertTrue(DevAndDeviceUtils.calculateSubnet("192.168.1.1/33").isFailure)
        assertTrue(DevAndDeviceUtils.calculateSubnet("not-an-ip").isFailure)
    }

    @Test
    fun `WifiAnalyzerEngine maps frequencies to channels, bands, and recommends least crowded channel`() {
        assertEquals(1, WifiAnalyzerEngine.frequencyToChannel(2412))
        assertEquals(6, WifiAnalyzerEngine.frequencyToChannel(2437))
        assertEquals(11, WifiAnalyzerEngine.frequencyToChannel(2462))
        assertEquals(14, WifiAnalyzerEngine.frequencyToChannel(2484))
        assertEquals(36, WifiAnalyzerEngine.frequencyToChannel(5180))
        assertEquals(WifiBand.BAND_2_4, WifiAnalyzerEngine.frequencyToBand(2437))
        assertEquals(WifiBand.BAND_5, WifiAnalyzerEngine.frequencyToBand(5180))
        assertEquals(WifiBand.BAND_6, WifiAnalyzerEngine.frequencyToBand(5975))
        assertEquals("Excellent", WifiAnalyzerEngine.signalQualityLabel(-45))
        assertEquals("Weak", WifiAnalyzerEngine.signalQualityLabel(-88))

        val crowdedAps = listOf(
            WifiAccessPoint("BusyA", "01", -42, 2412, 1, WifiBand.BAND_2_4, "WPA2"),
            WifiAccessPoint("BusyB", "02", -48, 2412, 1, WifiBand.BAND_2_4, "WPA2"),
            WifiAccessPoint("BusyC", "03", -52, 2437, 6, WifiBand.BAND_2_4, "WPA2"),
            WifiAccessPoint("Clean5", "04", -60, 5180, 36, WifiBand.BAND_5, "WPA3")
        )
        val (loads, best24, pair) = WifiAnalyzerEngine.computeChannelAnalysis(crowdedAps, 1, WifiBand.BAND_2_4)
        assertEquals(13, loads.size)
        assertEquals(11, best24)
        assertNotNull(pair.first)
        assertTrue(pair.second.contains("Ch 11"))
    }

    @Test
    fun `ProToolsUtils evaluateRegex handles presets, groups, zero-width matches, and invalid syntax`() {
        val emailPreset = ProToolsUtils.regexPresets.first { it.label == "Email" }
        val res = ProToolsUtils.evaluateRegex(emailPreset.pattern, emailPreset.sampleText)
        assertNull(res.error)
        assertEquals(2, res.matches.size)
        assertEquals("support@toolcuts.app", res.matches.first().fullMatch)

        val grouped = ProToolsUtils.evaluateRegex("""(\w+)=(\d+)""", "a=12 b=34")
        assertNull(grouped.error)
        assertEquals(listOf("a", "12"), grouped.matches.first().groups)

        val zeroWidth = ProToolsUtils.evaluateRegex("""(?=a)""", "aba")
        assertNull(zeroWidth.error)
        assertEquals(2, zeroWidth.matches.size)

        val bad = ProToolsUtils.evaluateRegex("""[unclosed""", "abc")
        assertNotNull(bad.error)
    }

    @Test
    fun `ProToolsUtils Markdown parser and HTML export escape scripts and block javascript links`() {
        val md = """
            # Hello <script>alert(1)</script>
            - Item **one**
            > Quote
            ---
            Bad [click](javascript:alert(1)) and good [docs](https://toolcuts.app)
            ```kotlin
            val x = "<b>ok</b>"
            ```
        """.trimIndent()
        val blocks = ProToolsUtils.parseMarkdown(md)
        assertTrue(blocks.any { it is MarkdownBlock.Heading && it.level == 1 })
        assertTrue(blocks.any { it is MarkdownBlock.BulletItem })
        assertTrue(blocks.any { it is MarkdownBlock.Quote })
        assertTrue(blocks.any { it is MarkdownBlock.Divider })
        assertTrue(blocks.any { it is MarkdownBlock.CodeBlock })

        val html = ProToolsUtils.markdownToSafeHtmlDocument("Test", md)
        assertFalse("Raw script tag must be escaped", html.contains("<script>"))
        assertTrue(html.contains("&lt;script&gt;"))
        assertFalse("javascript: href must not be rendered", html.contains("href=\"javascript:"))
        assertTrue(html.contains("<a href=\"https://toolcuts.app\">docs</a>"))

        val plain = ProToolsUtils.stripMarkdownToPlainText(md)
        assertTrue(plain.contains("• Item one"))
    }

    @Test
    fun `NfcTagHelper formats UIDs and constructs valid WFA WSC Wi-Fi TLV payload`() {
        assertEquals("04:A1:2B:FF", NfcTagHelper.formatUidHex(byteArrayOf(0x04, 0xA1.toByte(), 0x2B, 0xFF.toByte())))
        assertEquals("—", NfcTagHelper.formatUidHex(null))

        val payload = NfcTagHelper.buildWifiWscPayload("RaftNet", "Secret123")
        // Outer Credential attribute type 0x100E
        assertEquals(0x10.toByte(), payload[0])
        assertEquals(0x0E.toByte(), payload[1])
        val text = String(payload, Charsets.UTF_8)
        assertTrue(text.contains("RaftNet"))
        assertTrue(text.contains("Secret123"))
    }

    @Test
    fun `CompassMath normalizes, smooths across North, unwraps, and labels cardinals`() {
        assertEquals(0f, CompassMath.normalizeAzimuth(360f), 0.001f)
        assertEquals(350f, CompassMath.normalizeAzimuth(-10f), 0.001f)
        assertEquals(0f, CompassMath.normalizeAzimuth(Float.NaN), 0.001f)

        // Crossing North from 355° to 5° is +10°, not -350°
        assertEquals(10f, CompassMath.shortestAngleDelta(355f, 5f), 0.001f)
        assertEquals(-10f, CompassMath.shortestAngleDelta(5f, 355f), 0.001f)

        val smoothed = CompassMath.smoothAzimuth(355f, 5f, alpha = 0.5f)
        assertEquals(0f, smoothed, 0.01f)

        assertEquals(365f, CompassMath.unwrapAngle(355f, 5f), 0.001f)
        assertEquals(-5f, CompassMath.unwrapAngle(5f, 355f), 0.001f)

        assertEquals("N", CompassMath.cardinalDirection(0f))
        assertEquals("N", CompassMath.cardinalDirection(359f))
        assertEquals("NE", CompassMath.cardinalDirection(45f))
        assertEquals("E", CompassMath.cardinalDirection(90f))
        assertEquals("S", CompassMath.cardinalDirection(180f))
        assertEquals("W", CompassMath.cardinalDirection(270f))
    }
}
