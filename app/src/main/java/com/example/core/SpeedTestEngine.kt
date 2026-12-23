package com.example.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedOutputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

enum class SpeedTestPhase {
    IDLE,
    PING_JITTER,
    DOWNLOAD,
    UPLOAD,
    COMPLETE,
    ERROR
}

data class SpeedTestProgress(
    val phase: SpeedTestPhase = SpeedTestPhase.IDLE,
    val liveGaugeMbps: Float = 0f,
    val pingMs: Float = 0f,
    val jitterMs: Float = 0f,
    val downloadMbps: Float = 0f,
    val uploadMbps: Float = 0f,
    val phaseProgress: Float = 0f,
    val serverLabel: String = "Cloudflare Edge (1.1.1.1)",
    val errorMessage: String? = null
)

data class SpeedTestRecord(
    val timestamp: Long = System.currentTimeMillis(),
    val transportLabel: String,
    val pingMs: Float,
    val jitterMs: Float,
    val downloadMbps: Float,
    val uploadMbps: Float
)

object SpeedTestEngine {

    private const val PING_HOST = "speed.cloudflare.com"
    private const val USER_AGENT = "ToolCutsRaft/1.0 (Android)"
    private val DOWNLOAD_ENDPOINTS = listOf(
        "https://speed.cloudflare.com/__down?bytes=10000000" to "Cloudflare Edge (1.1.1.1)",
        "https://speed.cloudflare.com/__down?bytes=5000000" to "Cloudflare Edge (5 MB)",
        "https://proof.ovh.net/files/10Mb.dat" to "OVH Proof (Fallback)"
    )
    private const val UPLOAD_URL = "https://speed.cloudflare.com/__up"

    fun runTest(): Flow<SpeedTestProgress> = flow {
        emit(SpeedTestProgress(phase = SpeedTestPhase.PING_JITTER, phaseProgress = 0.05f))

        // 1. Latency & Jitter (1 warmup + 8 TCP 443 RTT samples)
        val rttSamples = mutableListOf<Float>()
        runCatching {
            Socket().use { it.connect(InetSocketAddress(PING_HOST, 443), 2500) }
        }

        for (i in 0 until 8) {
            if (!currentCoroutineContext().isActive) return@flow
            val t0 = System.nanoTime()
            val ok = runCatching {
                Socket().use { s -> s.connect(InetSocketAddress(PING_HOST, 443), 2500) }
                true
            }.getOrDefault(false)
            if (ok) {
                val rttMs = (System.nanoTime() - t0) / 1_000_000f
                rttSamples.add(rttMs)
            }
            val avgPing = if (rttSamples.isNotEmpty()) rttSamples.average().toFloat() else 0f
            val jitter = computeJitter(rttSamples)
            emit(
                SpeedTestProgress(
                    phase = SpeedTestPhase.PING_JITTER,
                    pingMs = avgPing,
                    jitterMs = jitter,
                    phaseProgress = (i + 1) / 8f
                )
            )
            delay(80L)
        }

        if (rttSamples.isEmpty()) {
            emit(
                SpeedTestProgress(
                    phase = SpeedTestPhase.ERROR,
                    errorMessage = "Unable to reach speed test server. Check internet connection."
                )
            )
            return@flow
        }

        val finalPing = rttSamples.average().toFloat()
        val finalJitter = computeJitter(rttSamples)

        // 2. Download Speed (concurrent streams bounded to ~6.5s with fallback endpoints)
        val activeEndpoint = pickWorkingDownloadEndpoint()
        val activeDownloadUrl = activeEndpoint.first
        val activeServerLabel = activeEndpoint.second

        emit(
            SpeedTestProgress(
                phase = SpeedTestPhase.DOWNLOAD,
                pingMs = finalPing,
                jitterMs = finalJitter,
                serverLabel = activeServerLabel,
                phaseProgress = 0f
            )
        )

        val dlResult = measureDownload(
            downloadUrl = activeDownloadUrl,
            durationMs = 6500L,
            onProgress = { mbps, progress ->
                emit(
                    SpeedTestProgress(
                        phase = SpeedTestPhase.DOWNLOAD,
                        liveGaugeMbps = mbps,
                        pingMs = finalPing,
                        jitterMs = finalJitter,
                        downloadMbps = mbps,
                        serverLabel = activeServerLabel,
                        phaseProgress = progress
                    )
                )
            }
        )

        if (dlResult.bytesTransferred == 0L) {
            emit(
                SpeedTestProgress(
                    phase = SpeedTestPhase.ERROR,
                    pingMs = finalPing,
                    jitterMs = finalJitter,
                    serverLabel = activeServerLabel,
                    errorMessage = dlResult.errorMessage ?: "Download test failed. Please retry."
                )
            )
            return@flow
        }

        val finalDownloadMbps = dlResult.mbps

        // 3. Upload Speed (streamed HTTPS POST payloads bounded to ~5.5s)
        emit(
            SpeedTestProgress(
                phase = SpeedTestPhase.UPLOAD,
                pingMs = finalPing,
                jitterMs = finalJitter,
                downloadMbps = finalDownloadMbps,
                serverLabel = activeServerLabel,
                phaseProgress = 0f
            )
        )

        val ulResult = measureUpload(
            uploadUrl = UPLOAD_URL,
            durationMs = 5500L,
            onProgress = { mbps, progress ->
                emit(
                    SpeedTestProgress(
                        phase = SpeedTestPhase.UPLOAD,
                        liveGaugeMbps = mbps,
                        pingMs = finalPing,
                        jitterMs = finalJitter,
                        downloadMbps = finalDownloadMbps,
                        uploadMbps = mbps,
                        serverLabel = activeServerLabel,
                        phaseProgress = progress
                    )
                )
            }
        )

        emit(
            SpeedTestProgress(
                phase = SpeedTestPhase.COMPLETE,
                liveGaugeMbps = finalDownloadMbps,
                pingMs = finalPing,
                jitterMs = finalJitter,
                downloadMbps = finalDownloadMbps,
                uploadMbps = ulResult.mbps,
                serverLabel = activeServerLabel,
                phaseProgress = 1f,
                errorMessage = if (ulResult.bytesTransferred == 0L && ulResult.errorMessage != null) {
                    "Upload unavailable: ${ulResult.errorMessage}"
                } else null
            )
        )
    }.flowOn(Dispatchers.IO)

    internal data class TransferMeasurement(
        val bytesTransferred: Long,
        val mbps: Float,
        val errorMessage: String?
    )

    private fun pickWorkingDownloadEndpoint(): Pair<String, String> {
        for (candidate in DOWNLOAD_ENDPOINTS) {
            var conn: HttpURLConnection? = null
            try {
                conn = openGetConnection(candidate.first)
                val code = conn.responseCode
                if (code in 200..299) return candidate
            } catch (_: Exception) {
                // Try next endpoint
            } finally {
                runCatching { conn?.disconnect() }
            }
        }
        return DOWNLOAD_ENDPOINTS.first()
    }

    internal suspend fun measureDownload(
        downloadUrl: String,
        durationMs: Long,
        workerCount: Int = 3,
        onProgress: suspend (mbps: Float, progress: Float) -> Unit
    ): TransferMeasurement {
        val dlBytes = AtomicLong(0L)
        val dlStartNs = System.nanoTime()
        val dlError = AtomicReference<String?>(null)

        coroutineScope {
            val workers = List(workerCount) {
                launch(Dispatchers.IO) {
                    val buf = ByteArray(64 * 1024)
                    while (isActive && (System.nanoTime() - dlStartNs) / 1_000_000L < durationMs) {
                        var conn: HttpURLConnection? = null
                        try {
                            conn = openGetConnection(downloadUrl)
                            val code = conn.responseCode
                            if (code !in 200..299) {
                                if (dlBytes.get() == 0L) {
                                    dlError.set("Server rejected download request (HTTP $code).")
                                }
                                break
                            }
                            conn.inputStream.use { input ->
                                while (isActive && (System.nanoTime() - dlStartNs) / 1_000_000L < durationMs) {
                                    val read = input.read(buf)
                                    if (read <= 0) break
                                    dlBytes.addAndGet(read.toLong())
                                }
                            }
                        } catch (e: Exception) {
                            if (dlBytes.get() == 0L) {
                                dlError.set(formatNetworkError("Download", e))
                            }
                            break
                        } finally {
                            runCatching { conn?.disconnect() }
                        }
                    }
                }
            }

            while (workers.any { it.isActive }) {
                val elapsedMs = ((System.nanoTime() - dlStartNs) / 1_000_000L).coerceAtLeast(1L)
                val mbps = (dlBytes.get() * 8.0 / (elapsedMs / 1000.0) / 1_000_000.0).toFloat()
                onProgress(mbps, (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f))
                if (elapsedMs >= durationMs) break
                delay(140L)
            }
            workers.forEach { it.cancel() }
        }

        val elapsedSec = ((System.nanoTime() - dlStartNs) / 1_000_000_000.0).coerceAtLeast(0.1)
        val total = dlBytes.get()
        val finalMbps = (total * 8.0 / elapsedSec / 1_000_000.0).toFloat()
        return TransferMeasurement(total, finalMbps, dlError.get())
    }

    internal suspend fun measureUpload(
        uploadUrl: String,
        durationMs: Long,
        workerCount: Int = 2,
        onProgress: suspend (mbps: Float, progress: Float) -> Unit
    ): TransferMeasurement {
        val ulBytes = AtomicLong(0L)
        val ulStartNs = System.nanoTime()
        val payloadChunk = ByteArray(32 * 1024) { 0x54 } // 'T'
        val perPostBytes = 1_500_000
        val ulError = AtomicReference<String?>(null)

        coroutineScope {
            val workers = List(workerCount) {
                launch(Dispatchers.IO) {
                    while (isActive && (System.nanoTime() - ulStartNs) / 1_000_000L < durationMs) {
                        var conn: HttpURLConnection? = null
                        try {
                            conn = (URL(uploadUrl).openConnection() as HttpURLConnection).apply {
                                requestMethod = "POST"
                                connectTimeout = 4500
                                readTimeout = 4500
                                doOutput = true
                                useCaches = false
                                instanceFollowRedirects = true
                                setFixedLengthStreamingMode(perPostBytes)
                                setRequestProperty("User-Agent", USER_AGENT)
                                setRequestProperty("Content-Type", "application/octet-stream")
                            }
                            var sentThisPost = 0L
                            BufferedOutputStream(conn.outputStream, 32 * 1024).use { out ->
                                var sent = 0
                                while (sent < perPostBytes && isActive &&
                                    (System.nanoTime() - ulStartNs) / 1_000_000L < durationMs
                                ) {
                                    val toWrite = minOf(payloadChunk.size, perPostBytes - sent)
                                    out.write(payloadChunk, 0, toWrite)
                                    sent += toWrite
                                    sentThisPost += toWrite.toLong()
                                    ulBytes.addAndGet(toWrite.toLong())
                                }
                                out.flush()
                            }
                            val code = runCatching { conn.responseCode }.getOrDefault(0)
                            if (code !in 200..299 && ulBytes.get() <= sentThisPost) {
                                ulError.set(if (code > 0) "HTTP $code" else "Connection interrupted")
                            }
                        } catch (e: Exception) {
                            if (ulBytes.get() == 0L) {
                                ulError.set(formatNetworkError("Upload", e))
                            }
                            break
                        } finally {
                            runCatching { conn?.disconnect() }
                        }
                    }
                }
            }

            while (workers.any { it.isActive }) {
                val elapsedMs = ((System.nanoTime() - ulStartNs) / 1_000_000L).coerceAtLeast(1L)
                val mbps = (ulBytes.get() * 8.0 / (elapsedMs / 1000.0) / 1_000_000.0).toFloat()
                onProgress(mbps, (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f))
                if (elapsedMs >= durationMs) break
                delay(140L)
            }
            workers.forEach { it.cancel() }
        }

        val elapsedSec = ((System.nanoTime() - ulStartNs) / 1_000_000_000.0).coerceAtLeast(0.1)
        val total = ulBytes.get()
        val finalMbps = (total * 8.0 / elapsedSec / 1_000_000.0).toFloat()
        return TransferMeasurement(total, finalMbps, ulError.get())
    }

    private fun openGetConnection(url: String): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 4500
            readTimeout = 4500
            useCaches = false
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "*/*")
        }
    }

    private fun formatNetworkError(stage: String, e: Exception): String {
        val msg = e.message.orEmpty()
        return when {
            msg.startsWith("http://") || msg.startsWith("https://") ->
                "$stage server unavailable or blocked the request."
            msg.isNotBlank() -> "$stage failed: $msg"
            else -> "$stage failed (${e.javaClass.simpleName})."
        }
    }

    internal fun computeJitter(samples: List<Float>): Float {
        if (samples.size < 2) return 0f
        var diffSum = 0f
        for (i in 1 until samples.size) {
            diffSum += abs(samples[i] - samples[i - 1])
        }
        return diffSum / (samples.size - 1)
    }
}
