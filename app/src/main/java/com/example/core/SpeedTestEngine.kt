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
    private const val DOWNLOAD_URL = "https://speed.cloudflare.com/__down?bytes=15000000"
    private const val UPLOAD_URL = "https://speed.cloudflare.com/__up"

    fun runTest(): Flow<SpeedTestProgress> = flow {
        emit(SpeedTestProgress(phase = SpeedTestPhase.PING_JITTER, phaseProgress = 0.05f))

        // 1. Latency & Jitter (1 warmup + 8 TCP 443 RTT samples)
        val rttSamples = mutableListOf<Float>()
        // Warmup DNS + TLS route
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

        // 2. Download Speed (concurrent streams bounded to ~6.5s)
        emit(
            SpeedTestProgress(
                phase = SpeedTestPhase.DOWNLOAD,
                pingMs = finalPing,
                jitterMs = finalJitter,
                phaseProgress = 0f
            )
        )

        val dlBytes = AtomicLong(0L)
        val dlStartNs = System.nanoTime()
        val dlDurationMs = 6500L
        var dlError: String? = null

        coroutineScope {
            val workers = List(3) {
                launch(Dispatchers.IO) {
                    val buf = ByteArray(64 * 1024)
                    while (isActive && (System.nanoTime() - dlStartNs) / 1_000_000L < dlDurationMs) {
                        var conn: HttpURLConnection? = null
                        try {
                            conn = (URL(DOWNLOAD_URL).openConnection() as HttpURLConnection).apply {
                                connectTimeout = 4000
                                readTimeout = 4000
                                useCaches = false
                            }
                            conn.inputStream.use { input ->
                                while (isActive && (System.nanoTime() - dlStartNs) / 1_000_000L < dlDurationMs) {
                                    val read = input.read(buf)
                                    if (read <= 0) break
                                    dlBytes.addAndGet(read.toLong())
                                }
                            }
                        } catch (e: Exception) {
                            if (dlBytes.get() == 0L) dlError = e.localizedMessage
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
                emit(
                    SpeedTestProgress(
                        phase = SpeedTestPhase.DOWNLOAD,
                        liveGaugeMbps = mbps,
                        pingMs = finalPing,
                        jitterMs = finalJitter,
                        downloadMbps = mbps,
                        phaseProgress = (elapsedMs.toFloat() / dlDurationMs.toFloat()).coerceIn(0f, 1f)
                    )
                )
                if (elapsedMs >= dlDurationMs) break
                delay(140L)
            }
            workers.forEach { it.cancel() }
        }

        val dlElapsedSec = ((System.nanoTime() - dlStartNs) / 1_000_000_000.0).coerceAtLeast(0.1)
        val finalDownloadMbps = (dlBytes.get() * 8.0 / dlElapsedSec / 1_000_000.0).toFloat()

        if (dlBytes.get() == 0L) {
            emit(
                SpeedTestProgress(
                    phase = SpeedTestPhase.ERROR,
                    pingMs = finalPing,
                    jitterMs = finalJitter,
                    errorMessage = dlError ?: "Download test failed."
                )
            )
            return@flow
        }

        // 3. Upload Speed (streamed HTTPS POST payloads bounded to ~5.5s)
        emit(
            SpeedTestProgress(
                phase = SpeedTestPhase.UPLOAD,
                pingMs = finalPing,
                jitterMs = finalJitter,
                downloadMbps = finalDownloadMbps,
                phaseProgress = 0f
            )
        )

        val ulBytes = AtomicLong(0L)
        val ulStartNs = System.nanoTime()
        val ulDurationMs = 5500L
        val payloadChunk = ByteArray(32 * 1024) { 0x54 } // 'T'
        val perPostBytes = 2 * 1024 * 1024

        coroutineScope {
            val workers = List(2) {
                launch(Dispatchers.IO) {
                    while (isActive && (System.nanoTime() - ulStartNs) / 1_000_000L < ulDurationMs) {
                        var conn: HttpURLConnection? = null
                        try {
                            conn = (URL(UPLOAD_URL).openConnection() as HttpURLConnection).apply {
                                requestMethod = "POST"
                                connectTimeout = 4000
                                readTimeout = 4000
                                doOutput = true
                                setFixedLengthStreamingMode(perPostBytes)
                                setRequestProperty("Content-Type", "application/octet-stream")
                            }
                            BufferedOutputStream(conn.outputStream, 32 * 1024).use { out ->
                                var sent = 0
                                while (sent < perPostBytes && isActive &&
                                    (System.nanoTime() - ulStartNs) / 1_000_000L < ulDurationMs
                                ) {
                                    val toWrite = minOf(payloadChunk.size, perPostBytes - sent)
                                    out.write(payloadChunk, 0, toWrite)
                                    sent += toWrite
                                    ulBytes.addAndGet(toWrite.toLong())
                                }
                                out.flush()
                            }
                            runCatching { conn.responseCode }
                        } catch (_: Exception) {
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
                emit(
                    SpeedTestProgress(
                        phase = SpeedTestPhase.UPLOAD,
                        liveGaugeMbps = mbps,
                        pingMs = finalPing,
                        jitterMs = finalJitter,
                        downloadMbps = finalDownloadMbps,
                        uploadMbps = mbps,
                        phaseProgress = (elapsedMs.toFloat() / ulDurationMs.toFloat()).coerceIn(0f, 1f)
                    )
                )
                if (elapsedMs >= ulDurationMs) break
                delay(140L)
            }
            workers.forEach { it.cancel() }
        }

        val ulElapsedSec = ((System.nanoTime() - ulStartNs) / 1_000_000_000.0).coerceAtLeast(0.1)
        val finalUploadMbps = (ulBytes.get() * 8.0 / ulElapsedSec / 1_000_000.0).toFloat()

        emit(
            SpeedTestProgress(
                phase = SpeedTestPhase.COMPLETE,
                liveGaugeMbps = finalDownloadMbps,
                pingMs = finalPing,
                jitterMs = finalJitter,
                downloadMbps = finalDownloadMbps,
                uploadMbps = finalUploadMbps,
                phaseProgress = 1f
            )
        )
    }.flowOn(Dispatchers.IO)

    private fun computeJitter(samples: List<Float>): Float {
        if (samples.size < 2) return 0f
        var diffSum = 0f
        for (i in 1 until samples.size) {
            diffSum += abs(samples[i] - samples[i - 1])
        }
        return diffSum / (samples.size - 1)
    }
}
