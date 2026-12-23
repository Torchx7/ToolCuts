package com.example

import com.example.core.DevProductivityUtils
import com.example.core.DiffLineKind
import com.example.core.NetSecurityProUtils
import com.example.core.SensorsFieldUtils
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets

class ProSuiteTest {

    // --- SensorsFieldUtils ---

    @Test
    fun `metal detector magnitude and labels`() {
        val mag = SensorsFieldUtils.magneticMagnitudeUt(3f, 4f, 0f)
        assertEquals(5f, mag, 0.001f)
        assertEquals("Normal Background", SensorsFieldUtils.metalLevelLabel(10f))
        assertEquals("Mild Anomaly", SensorsFieldUtils.metalLevelLabel(30f))
        assertEquals("Strong Anomaly", SensorsFieldUtils.metalLevelLabel(75f))
        assertEquals("Very Strong (Magnet / Metal)", SensorsFieldUtils.metalLevelLabel(150f))
    }

    @Test
    fun `lux descriptions cover dark to direct sunlight`() {
        assertEquals("Pitch Dark", SensorsFieldUtils.luxDescription(0.2f))
        assertEquals("Dim / Moonlight", SensorsFieldUtils.luxDescription(5f))
        assertEquals("Warm Indoor / Evening", SensorsFieldUtils.luxDescription(30f))
        assertEquals("Living Room / Cozy", SensorsFieldUtils.luxDescription(120f))
        assertEquals("Bright Office / Reading", SensorsFieldUtils.luxDescription(400f))
        assertEquals("Overcast / Bright Indoor", SensorsFieldUtils.luxDescription(1200f))
        assertEquals("Indirect Daylight", SensorsFieldUtils.luxDescription(5000f))
        assertEquals("Direct Sunlight", SensorsFieldUtils.luxDescription(30000f))
    }

    @Test
    fun `barometer altitude and trend calculations`() {
        assertEquals(0f, SensorsFieldUtils.estimateAltitudeMeters(1013.25f, 1013.25f), 0.5f)
        val highAlt = SensorsFieldUtils.estimateAltitudeMeters(900f, 1013.25f)
        assertTrue("Expected altitude around 988m, got $highAlt", highAlt in 970f..1010f)
        assertEquals(0f, SensorsFieldUtils.estimateAltitudeMeters(0f, 1013.25f), 0.001f)

        assertEquals("Collecting", SensorsFieldUtils.pressureTrendLabel(listOf(1013f, 1013.1f)))
        assertEquals("Steady", SensorsFieldUtils.pressureTrendLabel(listOf(1013f, 1013.02f, 1013.05f, 1013.01f)))
        assertEquals("Rising (Clearing)", SensorsFieldUtils.pressureTrendLabel(listOf(1010f, 1010f, 1011f, 1011f)))
        assertEquals("Falling (Unsettled)", SensorsFieldUtils.pressureTrendLabel(listOf(1014f, 1014f, 1013f, 1013f)))
    }

    @Test
    fun `ruler mm to px round trip`() {
        val px = SensorsFieldUtils.mmToPx(25.4f, 400f, calibrationScale = 1.0f)
        assertEquals(400f, px, 0.01f)
        val mm = SensorsFieldUtils.pxToMm(px, 400f, calibrationScale = 1.0f)
        assertEquals(25.4f, mm, 0.01f)
        assertEquals(0f, SensorsFieldUtils.pxToMm(100f, 0f), 0.001f)
    }

    @Test
    fun `morse encode decode and pulse generation`() {
        val sos = SensorsFieldUtils.textToMorse("SOS")
        assertEquals("... --- ...", sos)
        assertEquals("SOS", SensorsFieldUtils.morseToText(sos))

        val phrase = SensorsFieldUtils.textToMorse("HELLO WORLD!")
        assertTrue(phrase.contains(" / "))
        assertEquals("HELLO WORLD!", SensorsFieldUtils.morseToText(phrase))

        val pulses = SensorsFieldUtils.buildMorsePulses(".- / -", unitMs = 100L)
        assertTrue(pulses.isNotEmpty())
        assertEquals(true, pulses.first().isOn)
        assertEquals(100L, pulses.first().durationMs)
        assertTrue(pulses.any { !it.isOn && it.durationMs == 700L })
    }

    // --- NetSecurityProUtils (pure JVM parts) ---

    @Test
    fun `base64url decode matches utf8 text`() {
        val decoded = String(NetSecurityProUtils.decodeBase64Url("SGVsbG8td29ybGQ"), StandardCharsets.UTF_8)
        assertEquals("Hello-world", decoded)
    }

    @Test
    fun `totp matches official RFC 6238 SHA1 test vector`() {
        // RFC 6238 Appendix B: ASCII "12345678901234567890" base32 = GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ
        val secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
        val res59 = NetSecurityProUtils.generateTotpCode(
            secretBase32 = secret,
            epochSeconds = 59L,
            periodSeconds = 30,
            digits = 8,
            algorithm = "SHA1"
        )
        assertTrue(res59.isSuccess)
        assertEquals("94287082", res59.getOrThrow())

        val invalid = NetSecurityProUtils.generateTotpCode(secretBase32 = "INVALID!0189")
        assertTrue(invalid.isFailure)
    }

    @Test
    fun `http client performs real GET POST and handles 404 against local server`() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        server.createContext("/echo") { exchange ->
            val reqBody = exchange.requestBody.readBytes().toString(StandardCharsets.UTF_8)
            val customHdr = exchange.requestHeaders.getFirst("X-ToolCuts") ?: "none"
            val resp = """{"method":"${exchange.requestMethod}","hdr":"$customHdr","body":"$reqBody"}"""
            val bytes = resp.toByteArray(StandardCharsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.createContext("/missing") { exchange ->
            val bytes = "not found".toByteArray(StandardCharsets.UTF_8)
            exchange.sendResponseHeaders(404, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val getResp = NetSecurityProUtils.sendHttpRequest(
                method = "GET",
                rawUrl = "http://127.0.0.1:$port/echo",
                rawHeaders = "X-ToolCuts: raft"
            )
            assertNull(getResp.error)
            assertEquals(200, getResp.statusCode)
            assertTrue(getResp.body.replace(Regex("\\s+"), "").contains("\"hdr\":\"raft\""))

            val postResp = NetSecurityProUtils.sendHttpRequest(
                method = "post", // verify lowercase normalization works
                rawUrl = "http://127.0.0.1:$port/echo",
                body = "ping"
            )
            assertNull(postResp.error)
            assertEquals(200, postResp.statusCode)
            val postCompact = postResp.body.replace(Regex("\\s+"), "")
            assertTrue(postCompact.contains("\"method\":\"POST\""))
            assertTrue(postCompact.contains("\"body\":\"ping\""))

            val notFoundResp = NetSecurityProUtils.sendHttpRequest(
                method = "GET",
                rawUrl = "http://127.0.0.1:$port/missing"
            )
            assertEquals(404, notFoundResp.statusCode)
            assertEquals("not found", notFoundResp.body)
        } finally {
            server.stop(0)
        }
    }

    // --- DevProductivityUtils (pure JVM parts) ---

    @Test
    fun `epoch parser handles seconds milliseconds and invalid strings`() {
        assertEquals(1_700_000_000_000L, DevProductivityUtils.parseEpochToMillis("1700000000").getOrThrow())
        assertEquals(1_700_000_000_123L, DevProductivityUtils.parseEpochToMillis("1700000000123").getOrThrow())
        assertTrue(DevProductivityUtils.parseEpochToMillis("abc").isFailure)
        assertTrue(DevProductivityUtils.parseEpochToMillis("").isFailure)
    }

    @Test
    fun `iso parser and world clocks format accurately`() {
        val ms = DevProductivityUtils.parseIsoToEpochMs("2026-01-02T03:04:05Z").getOrThrow()
        assertEquals("2026-01-02 03:04:05 UTC", DevProductivityUtils.formatMillisUtc(ms))
        assertTrue(DevProductivityUtils.parseIsoToEpochMs("not-a-date").isFailure)

        val clocks = DevProductivityUtils.buildWorldClocks(ms)
        assertEquals(7, clocks.size)
        assertTrue(clocks.any { it.city == "UTC" && it.offsetLabel == "UTC+0" })
    }

    @Test
    fun `line diff detects same added and removed lines`() {
        val report = DevProductivityUtils.computeLineDiff(
            leftText = "a\nb\nc",
            rightText = "a\nB\nc\nd"
        )
        assertEquals(2, report.unchangedCount)
        assertEquals(1, report.removedCount)
        assertEquals(2, report.addedCount)
        assertTrue(report.lines.any { it.kind == DiffLineKind.REMOVED && it.text == "b" })
        assertTrue(report.lines.any { it.kind == DiffLineKind.ADDED && it.text == "B" })
        assertTrue(report.lines.any { it.kind == DiffLineKind.ADDED && it.text == "d" })
        assertFalse(report.lines.isEmpty())
    }

    @Test
    fun `csv parser handles quoted commas and escaped quotes`() {
        val csv = "name,note,ver\n\"Tool, Cuts\",\"He said \"\"hi\"\"\",1.5"
        val table = DevProductivityUtils.parseCsv(csv)
        assertEquals(listOf("name", "note", "ver"), table.headers)
        assertEquals(1, table.rows.size)
        assertEquals("Tool, Cuts", table.rows[0][0])
        assertEquals("He said \"hi\"", table.rows[0][1])
        assertEquals("1.5", table.rows[0][2])
    }

    @Test
    fun `pomodoro countdown formatter pads minutes and seconds`() {
        assertEquals("25:00", DevProductivityUtils.formatCountdown(1500))
        assertEquals("00:05", DevProductivityUtils.formatCountdown(5))
        assertEquals("00:00", DevProductivityUtils.formatCountdown(-10))
    }
}
