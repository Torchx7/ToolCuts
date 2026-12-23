package com.example.core

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File

data class VoiceMemoItem(
    val file: File,
    val uri: Uri,
    val fileName: String,
    val durationMs: Long,
    val sizeBytes: Long
)

class AudioMemoRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var currentFile: File? = null
    private var startedAtMs: Long = 0L

    fun startRecording(): Result<File> = runCatching {
        stopRecording()
        stopPlayback()
        val dir = File(context.cacheDir, "voice_memos").apply { mkdirs() }
        val file = File(dir, "ToolCuts_Memo_${System.currentTimeMillis()}.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.setAudioSource(MediaRecorder.AudioSource.MIC)
        mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        mr.setAudioEncodingBitRate(96_000)
        mr.setAudioSamplingRate(44_100)
        mr.setOutputFile(file.absolutePath)
        mr.prepare()
        mr.start()
        recorder = mr
        currentFile = file
        startedAtMs = System.currentTimeMillis()
        file
    }

    fun readAmplitudeNormalized(): Float {
        val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
        return (amp / 22_000f).coerceIn(0f, 1f)
    }

    fun currentElapsedMs(): Long =
        if (recorder != null) (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L) else 0L

    fun stopRecording(): VoiceMemoItem? {
        val mr = recorder ?: return null
        val file = currentFile
        val elapsed = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)
        recorder = null
        currentFile = null
        runCatching { mr.stop() }
        runCatching { mr.release() }
        if (file == null || !file.exists() || file.length() == 0L) return null
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return VoiceMemoItem(
            file = file,
            uri = uri,
            fileName = file.name,
            durationMs = elapsed,
            sizeBytes = file.length()
        )
    }

    fun play(file: File, onComplete: () -> Unit): Result<Unit> = runCatching {
        stopPlayback()
        val mp = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            setOnCompletionListener {
                stopPlayback()
                onComplete()
            }
            prepare()
            start()
        }
        player = mp
    }

    fun stopPlayback() {
        val mp = player ?: return
        player = null
        runCatching { mp.stop() }
        runCatching { mp.release() }
    }

    fun release() {
        stopRecording()
        stopPlayback()
    }
}
