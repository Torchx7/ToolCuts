package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.core.DevProductivityUtils
import com.example.core.ImageOutputFormat
import com.example.core.MediaProUtils
import com.example.core.NetSecurityProUtils
import androidx.core.content.FileProvider
import com.example.ui.viewmodel.ToolCategoryFilter
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProSuiteRobolectricTest {

    @Before
    fun resetFileProviderCache() {
        // FileProvider caches absolute root paths statically per authority across Robolectric tests
        val field = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        (field.get(null) as? MutableMap<*, *>)?.clear()
    }

    private fun encodeJwtPart(json: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray(Charsets.UTF_8))

    @Test
    fun `jwt decoder handles active expired bearer and invalid tokens`() {
        val header = encodeJwtPart("""{"alg":"HS256","typ":"JWT"}""")
        val activePayload = encodeJwtPart("""{"sub":"user1","iat":1700000000,"exp":1700003600}""")
        val activeToken = "Bearer $header.$activePayload.signature1234567890abcdef"
        val active = NetSecurityProUtils.decodeJwt(activeToken, nowEpochSec = 1700000600L)
        assertNull(active.error)
        assertFalse(active.isExpired)
        assertEquals("HS256", active.algorithm)
        assertTrue(active.statusBadge.startsWith("ACTIVE"))
        assertNotNull(active.issuedAtText)
        assertNotNull(active.expiresAtText)

        val expired = NetSecurityProUtils.decodeJwt("$header.$activePayload.sig", nowEpochSec = 1700009000L)
        assertNull(expired.error)
        assertTrue(expired.isExpired)
        assertEquals("EXPIRED", expired.statusBadge)

        val invalid = NetSecurityProUtils.decodeJwt("only.one")
        assertNotNull(invalid.error)
    }

    @Test
    fun `otpauth URI parser validates scheme secret and parameters`() {
        val uri = "otpauth://totp/ToolCuts:alice@example.com?secret=JBSWY3DPEHPK3PXP&issuer=ToolCuts&digits=8&period=60&algorithm=SHA256"
        val parsed = NetSecurityProUtils.parseOtpAuthUri(uri).getOrThrow()
        assertEquals("ToolCuts", parsed.issuer)
        assertEquals("alice@example.com", parsed.label)
        assertEquals("JBSWY3DPEHPK3PXP", parsed.secretBase32)
        assertEquals(8, parsed.digits)
        assertEquals(60, parsed.periodSeconds)
        assertEquals("SHA256", parsed.algorithm)

        assertTrue(NetSecurityProUtils.parseOtpAuthUri("https://example.com").isFailure)
        assertTrue(NetSecurityProUtils.parseOtpAuthUri("otpauth://totp/NoSecret").isFailure)
    }

    @Test
    fun `csv to json and json to csv round trip`() {
        val csv = "name,role\nAlice,Admin\nBob,\"Dev, Lead\""
        val (json, table) = DevProductivityUtils.csvToJson(csv).getOrThrow()
        assertEquals(listOf("name", "role"), table.headers)
        assertEquals(2, table.rows.size)
        assertTrue(json.contains("\"Dev, Lead\""))

        val (backToCsv, backTable) = DevProductivityUtils.jsonToCsv(json).getOrThrow()
        assertEquals(listOf("name", "role"), backTable.headers)
        assertEquals(2, backTable.rows.size)
        assertTrue(backToCsv.contains("\"Dev, Lead\""))
        assertTrue(DevProductivityUtils.jsonToCsv("{\"not\":\"array\"}").isFailure)
    }

    @Test
    fun `bulk image resizer converts and scales JPEG to PNG and WebP`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val srcFile = File(context.cacheDir, "test_src_200x100.jpg")
        val bmp = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
        FileOutputStream(srcFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, fos)
        }
        bmp.recycle()
        val srcUri = Uri.fromFile(srcFile)

        val pngItems = MediaProUtils.bulkResizeAndConvert(
            context = context,
            uris = listOf(srcUri),
            format = ImageOutputFormat.PNG,
            maxDimensionPx = 100,
            quality = 90
        ).getOrThrow()
        assertEquals(1, pngItems.size)
        assertEquals(100, pngItems[0].width)
        assertEquals(50, pngItems[0].height)
        assertTrue(pngItems[0].outputBytes > 0L)
        assertTrue(pngItems[0].fileName.endsWith(".png"))

        val webpItems = MediaProUtils.bulkResizeAndConvert(
            context = context,
            uris = listOf(srcUri),
            format = ImageOutputFormat.WEBP,
            maxDimensionPx = 100,
            quality = 80
        ).getOrThrow()
        assertEquals(1, webpItems.size)
        assertEquals(ImageOutputFormat.WEBP, webpItems[0].format)
        assertTrue(webpItems[0].fileName.endsWith(".webp"))
        srcFile.delete()
    }

    @Test
    fun `http client pretty-prints JSON response in Android runtime`() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        server.createContext("/json") { exchange ->
            val bytes = """{"app":"ToolCuts","ok":true}""".toByteArray(StandardCharsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val resp = NetSecurityProUtils.sendHttpRequest("GET", "http://127.0.0.1:$port/json")
            assertNull(resp.error)
            assertEquals(200, resp.statusCode)
            assertTrue("Expected pretty-printed JSON with newline", resp.body.contains("\n"))
            assertTrue(resp.body.contains("\"app\": \"ToolCuts\""))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `all four new v1_5 tool category filters exist`() {
        val names = ToolCategoryFilter.entries.map { it.name }.toSet()
        assertTrue(names.contains("SENSORS_FIELD"))
        assertTrue(names.contains("MEDIA_EVERYDAY"))
        assertTrue(names.contains("NET_SECURITY"))
        assertTrue(names.contains("DEV_PRODUCTIVITY"))
    }
}
