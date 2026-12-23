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

enum class SpeedTestServer(val label: String, val shortLabel: String) {
    AUTO("Auto (Best)", "Auto"),
    CLOUDFLARE("Cloudflare Edge (1.1.1.1)", "Cloudflare"),
    CACHEFLY("CacheFly CDN", "CacheFly"),
    OVH("OVH Proof", "OVH")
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
    val downloadSamples: List<Float> = emptyList(),
    val uploadSamples: List<Float> = emptyList(),
    val bytesDownloaded: Long = 0L,
    val bytesUploaded: Long = 0L,
    val errorMessage: String? = null
)

data class SpeedTestRecord(
    val timestamp: Long = System.currentTimeMillis(),
    val transportLabel: String,
    val serverLabel: String = "Cloudflare",
    val pingMs: Float,
    val jitterMs: Float,
    val downloadMbps: Float,
    val uploadMbps: Float
)

data class SpeedQualityRating(
    val grade: String,
    val summary: String,
    val supports4k: Boolean,
    val supportsHdCalls: Boolean,
    val supportsLowPingGaming: Boolean
)

object SpeedTestEngine {

    private const val PING_HOST = "speed.cloudflare.com"
    private const val USER_AGENT = "ToolCutsRaft/1.2 (Android)"
    private val DOWNLOAD_ENDPOINTS = listOf(
        Triple("https://speed.cloudflare.com/__down?bytes=10000000", "Cloudflare Edge (1.1.1.1)", SpeedTestServer.CLOUDFLARE),
        Triple("https://speed.cloudflare.com/__down?bytes=5000000", "Cloudflare Edge (5 MB)", SpeedTestServer.CLOUDFLARE),
        Triple("https://cachefly.cachefly.net/10mb.test", "CacheFly CDN", SpeedTestServer.CACHEFLY),
        Triple("https://proof.ovh.net/files/10Mb.dat", "OVH Proof", SpeedTestServer.OVH)
    )
    private const val UPLOAD_URL = "https://speed.cloudflare.com/__up"

    fun orderedEndpointsFor(selection: SpeedTestServer): List<Pair<String, String>> {
        val preferred = if (selection == SpeedTestServer.AUTO) {
            DOWNLOAD_ENDPOINTS
        } else {
            DOWNLOAD_ENDPOINTS.filter { it.third == selection } +
                DOWNLOAD_ENDPOINTS.filter { it.third != selection }
        }
        return preferred.map { it.first to it.second }
    }

    fun evaluateQuality(downloadMbps: Float, uploadMbps: Float, pingMs: Float, jitterMs: Float): SpeedQualityRating {
        val supports4k = downloadMbps >= 25f
        val supportsHdCalls = downloadMbps >= 5f && uploadMbps >= 2f && jitterMs < 35f
        val supportsGaming = pingMs in 0.1f..60f && jitterMs < 15f && downloadMbps >= 5f
        val (grade, summary) = when {
            downloadMbps >= 100f && uploadMbps >= 20f && pingMs < 40f -> "Excellent" to "Ideal for 4K streaming, cloud backups & competitive gaming"
            downloadMbps >= 40f && uploadMbps >= 8f -> "Great" to "Smooth 4K streaming, video calls & fast downloads"
            downloadMbps >= 15f -> "Good" to "Ready for HD streaming, browsing & video calls"
            downloadMbps >= 5f -> "Fair" to "Fine for browsing, music & single HD stream"
            else -> "Slow" to "Best for messaging, email & light browsing"
        }
        return SpeedQualityRating(
            grade = grade,
            summary = summary,
            supports4k = supports4k,
            supportsHdCalls = supportsHdCalls,
            supportsLowPingGaming = supportsGaming
        )
    }

    fun formatEstimatedDownloadTime(fileSizeMb: Double, downloadMbps: Float): String {
        if (downloadMbps <= 0.05f) return "—"
        val totalSeconds = (fileSizeMb * 8.0) / downloadMbps.toDouble()
        return when {
            totalSeconds < 1.0 -> "< 1s"
            totalSeconds < 60.0 -> "${totalSeconds.toInt()}s"
            totalSeconds < 3600.0 -> {
                val mins = (totalSeconds / 60.0).toInt()
                val secs = (totalSeconds % 60.0).toInt()
                if (secs == 0) "${mins}m" else "${mins}m ${secs}s"
            }
            else -> {
                val hrs = (totalSeconds / 3600.0).toInt()
                val mins = ((totalSeconds % 3600.0) / 60.0).toInt()
                "${hrs}h ${mins}m"
            }
        }
    }

    fun runTest(
        preferredServer: SpeedTestServer = SpeedTestServer.AUTO,
        quickMode: Boolean = false
    ): Flow<SpeedTestProgress> = flow {
        val downloadDurationMs = if (quickMode) 4000L else 6500L
        val uploadDurationMs = if (quickMode) 3200L else 5500L
        val pingSamplesCount = if (quickMode) 5 else 8
        val candidateEndpoints = orderedEndpointsFor(preferredServer)

        emit(
            SpeedTestProgress(
                phase = SpeedTestPhase.PING_JITTER,
                phaseProgress = 0.05f,
                serverLabel = candidateEndpoints.first().second
            )
        )

        // 1. Latency & Jitter (1 warmup + N TCP 443 RTT samples)
        val rttSamples = mutableListOf<Float>()
        val pingHost = if (preferredServer == SpeedTestServer.OVH) "proof.ovh.net" else PING_HOST
        runCatching {
            Socket().use { it.connect(InetSocketAddress(pingHost, 443), 2500) }
        }

        for (i in 0 until pingSamplesCount) {
            if (!currentCoroutineContext().isActive) return@flow
            val t0 = System.nanoTime()
            val ok = runCatching {
                Socket().use { s -> s.connect(InetSocketAddress(pingHost, 443), 2500) }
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
                    serverLabel = candidateEndpoints.first().second,
                    phaseProgress = (i + 1) / pingSamplesCount.toFloat()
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

        // 2. Download Speed with automatic endpoint failover (Range probe + full transfer)
        val probedOrder = prioritizeWorkingEndpoints(candidateEndpoints)
        var activeServerLabel = probedOrder.first().second
        var dlResult = TransferMeasurement(0L, 0f, "No download server responded.")
        val dlSamples = mutableListOf<Float>()

        for ((url, label) in probedOrder) {
            if (!currentCoroutineContext().isActive) return@flow
            activeServerLabel = label
            dlSamples.clear()
            emit(
                SpeedTestProgress(
                    phase = SpeedTestPhase.DOWNLOAD,
                    pingMs = finalPing,
                    jitterMs = finalJitter,
                    serverLabel = activeServerLabel,
                    phaseProgress = 0f
                )
            )

            dlResult = measureDownload(
                downloadUrl = url,
                durationMs = downloadDurationMs,
                workerCount = if (quickMode) 2 else 3,
                onProgress = { mbps, progress ->
                    if (mbps > 0f || dlSamples.isNotEmpty()) {
                        dlSamples.add(mbps)
                        if (dlSamples.size > 40) dlSamples.removeAt(0)
                    }
                    emit(
                        SpeedTestProgress(
                            phase = SpeedTestPhase.DOWNLOAD,
                            liveGaugeMbps = mbps,
                            pingMs = finalPing,
                            jitterMs = finalJitter,
                            downloadMbps = mbps,
                            serverLabel = activeServerLabel,
                            downloadSamples = dlSamples.toList(),
                            phaseProgress = progress
                        )
                    )
                }
            )
            if (dlResult.bytesTransferred > 0L) break
        }

        if (dlResult.bytesTransferred == 0L) {
            emit(
                SpeedTestProgress(
                    phase = SpeedTestPhase.ERROR,
                    pingMs = finalPing,
                    jitterMs = finalJitter,
                    serverLabel = activeServerLabel,
                    errorMessage = dlResult.errorMessage ?: "Download test failed across all servers. Please retry."
                )
            )
            return@flow
        }

        val finalDownloadMbps = dlResult.mbps

        // 3. Upload Speed (streamed HTTPS POST payloads)
        val ulSamples = mutableListOf<Float>()
        emit(
            SpeedTestProgress(
                phase = SpeedTestPhase.UPLOAD,
                pingMs = finalPing,
                jitterMs = finalJitter,
                downloadMbps = finalDownloadMbps,
                serverLabel = activeServerLabel,
                downloadSamples = dlSamples.toList(),
                bytesDownloaded = dlResult.bytesTransferred,
                phaseProgress = 0f
            )
        )

        val ulResult = measureUpload(
            uploadUrl = UPLOAD_URL,
            durationMs = uploadDurationMs,
            workerCount = 2,
            onProgress = { mbps, progress ->
                if (mbps > 0f || ulSamples.isNotEmpty()) {
                    ulSamples.add(mbps)
                    if (ulSamples.size > 40) ulSamples.removeAt(0)
                }
                emit(
                    SpeedTestProgress(
                        phase = SpeedTestPhase.UPLOAD,
                        liveGaugeMbps = mbps,
                        pingMs = finalPing,
                        jitterMs = finalJitter,
                        downloadMbps = finalDownloadMbps,
                        uploadMbps = mbps,
                        serverLabel = activeServerLabel,
                        downloadSamples = dlSamples.toList(),
                        uploadSamples = ulSamples.toList(),
                        bytesDownloaded = dlResult.bytesTransferred,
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
                downloadSamples = dlSamples.toList(),
                uploadSamples = ulSamples.toList(),
                bytesDownloaded = dlResult.bytesTransferred,
                bytesUploaded = ulResult.bytesTransferred,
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

    private fun prioritizeWorkingEndpoints(
        candidates: List<Pair<String, String>>
    ): List<Pair<String, String>> {
        val working = mutableListOf<Pair<String, String>>()
        val remaining = mutableListOf<Pair<String, String>>()
        for (candidate in candidates) {
            if (working.isNotEmpty()) {
                remaining.add(candidate)
                continue
            }
            if (probeEndpoint(candidate.first)) {
                working.add(candidate)
            } else {
                remaining.add(candidate)
            }
        }
        return working + remaining
    }

    private fun probeEndpoint(url: String): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3000
                readTimeout = 3000
                useCaches = false
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Range", "bytes=0-1023")
                setRequestProperty("Accept", "*/*")
            }
            val code = conn.responseCode
            code in 200..299
        } catch (_: Exception) {
            false
        } finally {
            runCatching { conn?.disconnect() }
        }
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
