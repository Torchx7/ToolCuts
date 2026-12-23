package com.example

import android.app.Application
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.core.app.ApplicationProvider
import com.example.core.QrGenerator
import com.example.core.SecurityToolsUtils
import com.example.core.SharedFileItem
import com.example.core.WifiHttpServer
import com.example.ui.components.StatusPill
import com.example.ui.navigation.TopDestination
import com.example.ui.theme.ToolCutsTheme
import com.example.ui.viewmodel.ToolsViewModel
import com.example.ui.viewmodel.UnitCategory
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FeaturesRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `WifiHttpServer serves portal, safe tv receiver, state json, range requests, and multipart upload`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val server = WifiHttpServer(context)
        val tempFile = File(context.cacheDir, "sample_stream.txt").apply {
            writeText("0123456789ABCDEF", StandardCharsets.UTF_8)
        }
        server.updateFiles(
            listOf(
                SharedFileItem(
                    uri = Uri.fromFile(tempFile),
                    name = "sample_stream.txt",
                    mimeType = "text/plain",
                    sizeBytes = tempFile.length()
                )
            )
        )

        val port = server.start(preferredPort = 0)
        try {
            assertTrue(server.status.value.isRunning)

            // GET /
            val portalConn = URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection
            assertEquals(200, portalConn.responseCode)
            val portalHtml = portalConn.inputStream.bufferedReader().readText()
            assertTrue(portalHtml.contains("ToolCuts Raft Portal"))
            assertTrue(portalHtml.contains("sample_stream.txt"))
            portalConn.disconnect()

            // GET /tv (XSS-hardened)
            val tvConn = URL("http://127.0.0.1:$port/tv").openConnection() as HttpURLConnection
            assertEquals(200, tvConn.responseCode)
            val tvHtml = tvConn.inputStream.bufferedReader().readText()
            assertTrue(tvHtml.contains("textContent"))
            assertFalse("TV receiver HTML should not use innerHTML", tvHtml.contains("innerHTML"))
            tvConn.disconnect()

            // GET /tv/state JSON
            val stateConn = URL("http://127.0.0.1:$port/tv/state").openConnection() as HttpURLConnection
            assertEquals(200, stateConn.responseCode)
            val stateJson = JSONObject(stateConn.inputStream.bufferedReader().readText())
            assertEquals("standby", stateJson.getString("mode"))
            stateConn.disconnect()

            // GET unknown route -> 404
            val notFoundConn = URL("http://127.0.0.1:$port/does-not-exist").openConnection() as HttpURLConnection
            assertEquals(404, notFoundConn.responseCode)
            notFoundConn.disconnect()

            // Range request: bytes=0-3 -> 206 "0123"
            val rangeConn = (URL("http://127.0.0.1:$port/file/0/sample_stream.txt").openConnection() as HttpURLConnection).apply {
                setRequestProperty("Range", "bytes=0-3")
            }
            assertEquals(206, rangeConn.responseCode)
            assertEquals("0123", rangeConn.inputStream.bufferedReader().readText())
            rangeConn.disconnect()

            // Suffix range: bytes=-4 -> 206 "CDEF"
            val suffixConn = (URL("http://127.0.0.1:$port/file/0/sample_stream.txt").openConnection() as HttpURLConnection).apply {
                setRequestProperty("Range", "bytes=-4")
            }
            assertEquals(206, suffixConn.responseCode)
            assertEquals("CDEF", suffixConn.inputStream.bufferedReader().readText())
            suffixConn.disconnect()

            // Out-of-range -> 416
            val badRangeConn = (URL("http://127.0.0.1:$port/file/0/sample_stream.txt").openConnection() as HttpURLConnection).apply {
                setRequestProperty("Range", "bytes=999-1000")
            }
            assertEquals(416, badRangeConn.responseCode)
            badRangeConn.disconnect()

            // Multipart upload with malformed % sequence in filename
            val boundary = "----ToolCutsBoundary"
            val body = (
                "--$boundary\r\n" +
                    "Content-Disposition: form-data; name=\"file\"; filename=\"test%ZZnote.txt\"\r\n" +
                    "Content-Type: text/plain\r\n\r\n" +
                    "hello toolcuts\r\n" +
                    "--$boundary--\r\n"
                ).toByteArray(StandardCharsets.UTF_8)
            val uploadConn = (URL("http://127.0.0.1:$port/upload").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                setRequestProperty("Content-Length", body.size.toString())
            }
            uploadConn.outputStream.use { it.write(body) }
            assertEquals(200, uploadConn.responseCode)
            uploadConn.disconnect()

            val saved = File(context.filesDir, "received/test_ZZnote.txt")
            assertTrue("Uploaded file should exist safely", saved.exists())
            assertEquals("hello toolcuts", saved.readText(StandardCharsets.UTF_8))

            // Oversized Content-Length -> 413 Payload Too Large (raw socket so we don't send 51MB)
            Socket("127.0.0.1", port).use { sock ->
                val req = "POST /upload HTTP/1.1\r\n" +
                    "Host: 127.0.0.1:$port\r\n" +
                    "Content-Type: multipart/form-data; boundary=abc\r\n" +
                    "Content-Length: ${60L * 1024 * 1024}\r\n" +
                    "Connection: close\r\n\r\n"
                sock.getOutputStream().write(req.toByteArray(StandardCharsets.US_ASCII))
                sock.getOutputStream().flush()
                val respBuf = ByteArrayOutputStream()
                sock.getInputStream().copyTo(respBuf)
                assertTrue(respBuf.toString(StandardCharsets.US_ASCII.name()).startsWith("HTTP/1.1 413"))
            }
        } finally {
            server.stop()
            tempFile.delete()
        }
        assertFalse(server.status.value.isRunning)
    }

    @Test
    fun `QrGenerator creates bitmap for valid text and returns null for blank`() = runTest {
        assertNull(QrGenerator.generateQrBitmap("   "))
        val bmp = QrGenerator.generateQrBitmap("WIFI:T:WPA;S:My\\;Net;P:Secret\\:123;;", sizePx = 256)
        assertNotNull(bmp)
        assertEquals(256, bmp!!.width)
        assertEquals(256, bmp.height)
    }

    @Test
    fun `SecurityToolsUtils computeFileHashes matches known SHA-256 and MD5`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val file = File(context.cacheDir, "hash_fixture.bin").apply {
            writeText("ToolCuts", StandardCharsets.UTF_8)
        }
        try {
            val res = SecurityToolsUtils.computeFileHashes(context, Uri.fromFile(file)).getOrThrow()
            val expectedSha = MessageDigest.getInstance("SHA-256")
                .digest("ToolCuts".toByteArray(StandardCharsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            val expectedMd5 = MessageDigest.getInstance("MD5")
                .digest("ToolCuts".toByteArray(StandardCharsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            assertEquals(expectedSha, res.sha256)
            assertEquals(expectedMd5, res.md5)
        } finally {
            file.delete()
        }
    }

    @Test
    fun `ToolsViewModel converts all unit categories and handles invalid input`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = ToolsViewModel(app)

        // Default DATA_SIZE: 1024 MB -> 1.0000 GB
        assertEquals("1.0000 GB", vm.uiState.value.convertedOutput)

        // BANDWIDTH: 8 Mbps -> 1.0000 MB/s
        vm.selectUnitCategory(UnitCategory.BANDWIDTH)
        vm.updateUnitInput("8")
        assertEquals("1.0000 MB/s", vm.uiState.value.convertedOutput)

        // TEMPERATURE: 100 °C -> 212.0000 °F
        vm.selectUnitCategory(UnitCategory.TEMPERATURE)
        vm.updateUnitInput("100")
        assertEquals("212.0000 °F", vm.uiState.value.convertedOutput)

        // LENGTH: 1000 mm -> 100.0000 cm
        vm.selectUnitCategory(UnitCategory.LENGTH)
        vm.updateUnitInput("1000")
        assertEquals("100.0000 cm", vm.uiState.value.convertedOutput)

        // Invalid input
        vm.updateUnitInput("abc")
        assertEquals("—", vm.uiState.value.convertedOutput)
    }

    @Test
    fun `TopDestination short labels fit cleanly in compact bottom bar`() {
        assertEquals("Lang", TopDestination.TRANSLATE.shortLabel)
        TopDestination.entries.forEach { dest ->
            assertTrue(
                "shortLabel '${dest.shortLabel}' is too long",
                dest.shortLabel.length <= 6
            )
        }
    }

    @Test
    fun `StatusPill keeps Wi-Fi label on a single horizontal line`() {
        composeRule.setContent {
            ToolCutsTheme {
                Row(
                    modifier = Modifier.width(320.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Internet Speed Test • Cloudflare Edge (1.1.1.1)",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    StatusPill(label = "Wi-Fi", isActive = true)
                }
            }
        }
        composeRule.waitForIdle()

        val node = composeRule.onNodeWithText("Wi-Fi", useUnmergedTree = true)
        node.assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        val action = node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
        assertTrue(action.action?.invoke(layouts) == true)
        assertEquals("StatusPill must stay on 1 line", 1, layouts.first().lineCount)
    }
}
