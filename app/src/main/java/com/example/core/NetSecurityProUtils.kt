package com.example.core

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.math.pow

data class JwtDecodedResult(
    val headerPretty: String = "",
    val payloadPretty: String = "",
    val signatureHexPreview: String = "",
    val algorithm: String = "",
    val issuedAtText: String? = null,
    val expiresAtText: String? = null,
    val statusBadge: String = "Valid Structure",
    val isExpired: Boolean = false,
    val error: String? = null
)

data class SslCertificateReport(
    val host: String,
    val port: Int,
    val subject: String,
    val issuer: String,
    val protocol: String,
    val cipherSuite: String,
    val validFrom: String,
    val validUntil: String,
    val daysRemaining: Long,
    val sha256Fingerprint: String,
    val sanDomains: List<String>
)

data class TotpConfig(
    val issuer: String = "",
    val label: String = "Account",
    val secretBase32: String,
    val digits: Int = 6,
    val periodSeconds: Int = 30,
    val algorithm: String = "SHA1"
)

data class HttpClientResponse(
    val statusCode: Int,
    val statusMessage: String,
    val elapsedMs: Long,
    val contentLengthBytes: Int,
    val headersSummary: String,
    val body: String,
    val error: String? = null
)

object NetSecurityProUtils {

    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun decodeBase64Url(segment: String): ByteArray {
        val normalized = segment.trim().replace('-', '+').replace('_', '/')
        val padded = when (normalized.length % 4) {
            2 -> "$normalized=="
            3 -> "$normalized="
            else -> normalized
        }
        return decodeStandardBase64(padded)
    }

    private fun decodeStandardBase64(input: String): ByteArray {
        val table = IntArray(128) { -1 }
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        chars.forEachIndexed { idx, c -> table[c.code] = idx }
        val clean = input.filter { it != '\n' && it != '\r' && it != ' ' }
        val out = ByteArrayOutputStream()
        var i = 0
        while (i + 3 < clean.length) {
            val c0 = table.getOrElse(clean[i].code) { -1 }
            val c1 = table.getOrElse(clean[i + 1].code) { -1 }
            val c2 = if (clean[i + 2] == '=') -2 else table.getOrElse(clean[i + 2].code) { -1 }
            val c3 = if (clean[i + 3] == '=') -2 else table.getOrElse(clean[i + 3].code) { -1 }
            require(c0 >= 0 && c1 >= 0 && c2 != -1 && c3 != -1) { "Invalid Base64 data" }
            val triple = (c0 shl 18) or (c1 shl 12) or ((if (c2 >= 0) c2 else 0) shl 6) or (if (c3 >= 0) c3 else 0)
            out.write((triple shr 16) and 0xFF)
            if (c2 >= 0) out.write((triple shr 8) and 0xFF)
            if (c3 >= 0) out.write(triple and 0xFF)
            i += 4
        }
        return out.toByteArray()
    }

    fun decodeJwt(rawToken: String, nowEpochSec: Long = System.currentTimeMillis() / 1000L): JwtDecodedResult {
        val cleaned = rawToken.trim().removePrefix("Bearer ").trim()
        if (cleaned.isEmpty()) return JwtDecodedResult(error = "Paste a JWT token (header.payload.signature).")
        val parts = cleaned.split(".")
        if (parts.size < 2 || parts.size > 3) {
            return JwtDecodedResult(error = "JWT must contain 2 or 3 dot-separated segments.")
        }
        return try {
            val headerJson = JSONObject(String(decodeBase64Url(parts[0]), StandardCharsets.UTF_8))
            val payloadJson = JSONObject(String(decodeBase64Url(parts[1]), StandardCharsets.UTF_8))
            val alg = headerJson.optString("alg", "unknown")

            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val iat = if (payloadJson.has("iat")) payloadJson.optLong("iat", -1L).takeIf { it > 0 } else null
            val exp = if (payloadJson.has("exp")) payloadJson.optLong("exp", -1L).takeIf { it > 0 } else null
            val nbf = if (payloadJson.has("nbf")) payloadJson.optLong("nbf", -1L).takeIf { it > 0 } else null

            val isExpired = exp != null && exp < nowEpochSec
            val notYetValid = nbf != null && nbf > nowEpochSec
            val badge = when {
                isExpired -> "EXPIRED"
                notYetValid -> "NOT YET VALID"
                exp != null -> "ACTIVE (${(exp - nowEpochSec) / 60}m left)"
                else -> "NO EXPIRY"
            }

            val sigPreview = if (parts.size == 3 && parts[2].isNotEmpty()) {
                "${parts[2].take(20)}${if (parts[2].length > 20) "…" else ""}"
            } else {
                "(unsigned)"
            }

            JwtDecodedResult(
                headerPretty = headerJson.toString(2),
                payloadPretty = payloadJson.toString(2),
                signatureHexPreview = sigPreview,
                algorithm = alg,
                issuedAtText = iat?.let { fmt.format(Date(it * 1000L)) },
                expiresAtText = exp?.let { fmt.format(Date(it * 1000L)) },
                statusBadge = badge,
                isExpired = isExpired
            )
        } catch (e: Exception) {
            JwtDecodedResult(error = "Could not decode JWT: ${e.message ?: "Invalid format"}")
        }
    }

    fun decodeBase32(raw: String): ByteArray {
        val cleaned = raw.uppercase(Locale.US).replace(Regex("[\\s=-]+"), "")
        require(cleaned.isNotEmpty()) { "Enter a Base32 secret key." }
        var buffer = 0
        var bitsLeft = 0
        val out = ByteArrayOutputStream()
        for (ch in cleaned) {
            val valIdx = BASE32_ALPHABET.indexOf(ch)
            require(valIdx >= 0) { "Invalid Base32 character '$ch'" }
            buffer = (buffer shl 5) or valIdx
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                out.write((buffer shr bitsLeft) and 0xFF)
            }
        }
        return out.toByteArray()
    }

    /**
     * Pure RFC 6238 TOTP generator supporting SHA1, SHA256, SHA512 and 6-8 digits.
     */
    fun generateTotpCode(
        secretBase32: String,
        epochSeconds: Long = System.currentTimeMillis() / 1000L,
        periodSeconds: Int = 30,
        digits: Int = 6,
        algorithm: String = "SHA1"
    ): Result<String> = runCatching {
        val key = decodeBase32(secretBase32)
        val period = periodSeconds.coerceIn(10, 120)
        val digitCount = digits.coerceIn(6, 8)
        val counter = epochSeconds / period
        val msg = ByteBuffer.allocate(8).putLong(counter).array()
        val hmacAlg = when (algorithm.uppercase(Locale.US)) {
            "SHA256" -> "HmacSHA256"
            "SHA512" -> "HmacSHA512"
            else -> "HmacSHA1"
        }
        val mac = Mac.getInstance(hmacAlg).apply { init(SecretKeySpec(key, hmacAlg)) }
        val hash = mac.doFinal(msg)
        val offset = hash.last().toInt() and 0x0F
        val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
            ((hash[offset + 1].toInt() and 0xFF) shl 16) or
            ((hash[offset + 2].toInt() and 0xFF) shl 8) or
            (hash[offset + 3].toInt() and 0xFF)
        val mod = 10.0.pow(digitCount.toDouble()).toInt()
        (binary % mod).toString().padStart(digitCount, '0')
    }

    fun parseOtpAuthUri(rawUri: String): Result<TotpConfig> = runCatching {
        val uri = Uri.parse(rawUri.trim())
        require(uri.scheme == "otpauth" && uri.host == "totp") {
            "URI must start with otpauth://totp/"
        }
        val secret = uri.getQueryParameter("secret")?.takeIf { it.isNotBlank() }
            ?: error("Missing 'secret' parameter in otpauth URI.")
        val label = uri.path?.trim('/') ?: "Account"
        val issuer = uri.getQueryParameter("issuer").orEmpty().ifBlank {
            if (label.contains(":")) label.substringBefore(":").trim() else ""
        }
        val digits = uri.getQueryParameter("digits")?.toIntOrNull()?.coerceIn(6, 8) ?: 6
        val period = uri.getQueryParameter("period")?.toIntOrNull()?.coerceIn(10, 120) ?: 30
        val alg = uri.getQueryParameter("algorithm")?.uppercase(Locale.US) ?: "SHA1"
        TotpConfig(
            issuer = issuer,
            label = label.substringAfter(":").trim().ifBlank { label },
            secretBase32 = secret,
            digits = digits,
            periodSeconds = period,
            algorithm = alg
        )
    }

    suspend fun inspectSslCertificate(rawHost: String, port: Int = 443): Result<SslCertificateReport> =
        withContext(Dispatchers.IO) {
            runCatching {
                val host = rawHost.trim()
                    .removePrefix("https://")
                    .removePrefix("http://")
                    .substringBefore("/")
                    .substringBefore(":")
                require(host.isNotBlank()) { "Enter a hostname (e.g. cloudflare.com)" }

                val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                (factory.createSocket(host, port) as SSLSocket).use { socket ->
                    socket.soTimeout = 6000
                    socket.startHandshake()
                    val session = socket.session
                    val cert = session.peerCertificates.firstOrNull() as? X509Certificate
                        ?: error("No X.509 certificate returned.")
                    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }
                    val nowMs = System.currentTimeMillis()
                    val daysLeft = (cert.notAfter.time - nowMs) / (1000L * 60 * 60 * 24)
                    val sha256 = MessageDigest.getInstance("SHA-256")
                        .digest(cert.encoded)
                        .joinToString(":") { "%02X".format(it) }
                    val sans = runCatching {
                        cert.subjectAlternativeNames.orEmpty()
                            .mapNotNull { entry -> entry.getOrNull(1)?.toString() }
                            .take(10)
                    }.getOrDefault(emptyList())

                    SslCertificateReport(
                        host = host,
                        port = port,
                        subject = cert.subjectX500Principal.name,
                        issuer = cert.issuerX500Principal.name,
                        protocol = session.protocol,
                        cipherSuite = session.cipherSuite,
                        validFrom = fmt.format(cert.notBefore),
                        validUntil = fmt.format(cert.notAfter),
                        daysRemaining = daysLeft,
                        sha256Fingerprint = sha256,
                        sanDomains = sans
                    )
                }
            }
        }

    suspend fun sendHttpRequest(
        method: String,
        rawUrl: String,
        rawHeaders: String = "",
        body: String = ""
    ): HttpClientResponse = withContext(Dispatchers.IO) {
        val cleanUrl = rawUrl.trim().let {
            if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
        }
        val startNs = System.nanoTime()
        var conn: HttpURLConnection? = null
        try {
            val url = URL(cleanUrl)
            val upperMethod = method.uppercase(Locale.US)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = upperMethod
                connectTimeout = 6000
                readTimeout = 8000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "ToolCutsRaft/1.5 (Android)")
            }
            // Parse "Key: Value" header lines
            rawHeaders.lines().forEach { line ->
                val idx = line.indexOf(':')
                if (idx > 0) {
                    val key = line.substring(0, idx).trim()
                    val value = line.substring(idx + 1).trim()
                    if (key.isNotEmpty()) conn.setRequestProperty(key, value)
                }
            }
            if ((upperMethod == "POST" || upperMethod == "PUT" || upperMethod == "PATCH") && body.isNotEmpty()) {
                conn.doOutput = true
                if (conn.getRequestProperty("Content-Type") == null) {
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
            }
            val code = conn.responseCode
            val msg = conn.responseMessage.orEmpty()
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            val headersText = conn.headerFields
                .filterKeys { it != null }
                .entries
                .joinToString("\n") { (k, v) -> "$k: ${v.joinToString(", ")}" }
            val previewBytes = if (bytes.size > 32_000) bytes.copyOf(32_000) else bytes
            val rawBody = String(previewBytes, StandardCharsets.UTF_8)
            val prettyBody = DevAndDeviceUtils.formatJson(rawBody, 2).let { res ->
                if (res.error == null) res.formatted else rawBody
            }
            HttpClientResponse(
                statusCode = code,
                statusMessage = msg,
                elapsedMs = elapsedMs,
                contentLengthBytes = bytes.size,
                headersSummary = headersText,
                body = prettyBody
            )
        } catch (e: Exception) {
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            HttpClientResponse(
                statusCode = 0,
                statusMessage = "Error",
                elapsedMs = elapsedMs,
                contentLengthBytes = 0,
                headersSummary = "",
                body = "",
                error = e.localizedMessage ?: "Request failed"
            )
        } finally {
            conn?.disconnect()
        }
    }
}
