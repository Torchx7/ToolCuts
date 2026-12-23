package com.example.core

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class DecibelMeterEngine {
    private var job: Job? = null

    @SuppressLint("MissingPermission")
    fun start(
        scope: CoroutineScope,
        onReading: (db: Float) -> Unit,
        onError: (String) -> Unit
    ) {
        stop()
        job = scope.launch(Dispatchers.IO) {
            val sampleRate = 44100
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) {
                onError("Microphone audio configuration unsupported on this device.")
                return@launch
            }
            val bufferSize = maxOf(minBuf, 4096)
            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
            }.getOrNull()

            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder?.release()
                onError("Unable to initialize microphone.")
                return@launch
            }

            val samples = ShortArray(bufferSize / 2)
            try {
                recorder.startRecording()
                while (isActive) {
                    val read = recorder.read(samples, 0, samples.size)
                    if (read == AudioRecord.ERROR_INVALID_OPERATION || read == AudioRecord.ERROR_BAD_VALUE) {
                        onError("Microphone read failed (error $read).")
                        break
                    }
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val v = samples[i].toDouble()
                            sumSq += v * v
                        }
                        val rms = sqrt(sumSq / read).coerceAtLeast(1.0)
                        // Map 16-bit PCM RMS (~1..32767) to ~20..110 dB SPL scale
                        val db = (20.0 * log10(rms) + 12.0).toFloat().coerceIn(15f, 115f)
                        onReading(db)
                    }
                }
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Audio capture stopped")
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }
}

class ToneGeneratorEngine {
    private var job: Job? = null

    @Volatile
    private var currentHz: Float = 440f

    fun updateFrequency(hz: Float) {
        currentHz = hz.coerceIn(60f, 18000f)
    }

    fun start(scope: CoroutineScope, initialHz: Float) {
        stop()
        currentHz = initialHz.coerceIn(60f, 18000f)
        job = scope.launch(Dispatchers.IO) {
            val sampleRate = 44100
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull()

            if (track == null || track.state != AudioTrack.STATE_INITIALIZED) {
                runCatching { track?.release() }
                return@launch
            }

            val chunk = ShortArray(1024)
            var phase = 0.0
            try {
                track.play()
                while (isActive) {
                    val phaseStep = 2.0 * PI * currentHz / sampleRate
                    for (i in chunk.indices) {
                        chunk[i] = (sin(phase) * 18000.0).toInt().toShort()
                        phase += phaseStep
                        if (phase > 2.0 * PI) phase -= 2.0 * PI
                    }
                    track.write(chunk, 0, chunk.size)
                }
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }
}
