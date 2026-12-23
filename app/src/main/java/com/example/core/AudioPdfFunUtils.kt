package com.example.core

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.SecureRandom
import kotlin.math.PI
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.sin

// --- Pitch Tuner & Metronome ---

data class PitchNoteReading(
    val frequencyHz: Float,
    val noteName: String,
    val octave: Int,
    val centsOff: Float
) {
    val label: String get() = "$noteName$octave"
    val isInTune: Boolean get() = kotlin.math.abs(centsOff) <= 6f
}

object MusicToolsEngine {

    private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    fun frequencyToNote(freqHz: Float, a4Hz: Float = 440f): PitchNoteReading? {
        if (freqHz < 50f || freqHz > 2000f || a4Hz <= 0f) return null
        val midiFloat = 69.0 + 12.0 * log2((freqHz / a4Hz).toDouble())
        val midiNearest = midiFloat.roundToInt()
        val cents = ((midiFloat - midiNearest) * 100.0).toFloat().coerceIn(-50f, 50f)
        val noteIdx = ((midiNearest % 12) + 12) % 12
        val octave = (midiNearest / 12) - 1
        return PitchNoteReading(
            frequencyHz = freqHz,
            noteName = NOTE_NAMES[noteIdx],
            octave = octave,
            centsOff = cents
        )
    }

    /**
     * Normalized autocorrelation pitch detector suitable for guitar, voice, and tuning forks.
     */
    fun detectPitchHz(samples: ShortArray, sampleRate: Int): Float? {
        if (samples.size < 512 || sampleRate <= 0) return null
        var sumSq = 0.0
        for (s in samples) {
            val v = s / 32768.0
            sumSq += v * v
        }
        val rms = kotlin.math.sqrt(sumSq / samples.size)
        if (rms < 0.015) return null // Ignore silence / noise floor

        val minLag = (sampleRate / 1200).coerceAtLeast(16)
        val maxLag = (sampleRate / 65).coerceAtMost(samples.size / 2)
        if (maxLag <= minLag) return null

        var bestLag = -1
        var bestCorr = 0.0
        for (lag in minLag..maxLag) {
            var corr = 0.0
            var e1 = 0.0
            var e2 = 0.0
            val limit = samples.size - lag
            var i = 0
            while (i < limit) {
                val a = samples[i].toDouble()
                val b = samples[i + lag].toDouble()
                corr += a * b
                e1 += a * a
                e2 += b * b
                i += 2 // stride by 2 for snappy mobile CPU usage
            }
            val denom = kotlin.math.sqrt(e1 * e2)
            if (denom > 0.0) {
                val norm = corr / denom
                if (norm > bestCorr) {
                    bestCorr = norm
                    bestLag = lag
                }
            }
        }
        return if (bestLag > 0 && bestCorr > 0.55) {
            sampleRate.toFloat() / bestLag.toFloat()
        } else {
            null
        }
    }

    fun calculateTapBpm(tapTimesMs: List<Long>): Int? {
        if (tapTimesMs.size < 2) return null
        val recent = tapTimesMs.takeLast(6)
        val intervals = recent.zipWithNext { a, b -> b - a }.filter { it in 200L..2500L }
        if (intervals.isEmpty()) return null
        val avgMs = intervals.average()
        return (60_000.0 / avgMs).roundToInt().coerceIn(40, 240)
    }

    fun buildClickPcm(accent: Boolean, sampleRate: Int = 44_100): ShortArray {
        val len = (sampleRate * 0.032).toInt()
        val freq = if (accent) 1320.0 else 880.0
        val out = ShortArray(len)
        for (i in 0 until len) {
            val env = 1.0 - (i.toDouble() / len)
            out[i] = (sin(2.0 * PI * freq * i / sampleRate) * env * env * 28_000.0).toInt().toShort()
        }
        return out
    }

    fun playClickBurst(accent: Boolean) {
        runCatching {
            val sampleRate = 44_100
            val pcm = buildClickPcm(accent, sampleRate)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread {
                runCatching { Thread.sleep(80L) }
                runCatching { track.stop(); track.release() }
            }.start()
        }
    }
}

class PitchTunerEngine {
    private var job: Job? = null
    private var audioRecord: AudioRecord? = null

    @SuppressLint("MissingPermission")
    fun start(
        scope: CoroutineScope,
        onReading: (PitchNoteReading?) -> Unit,
        onError: (String) -> Unit
    ) {
        stop()
        job = scope.launch(Dispatchers.IO) {
            val sampleRate = 22_050
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) {
                onError("Microphone buffer unavailable.")
                return@launch
            }
            val bufSize = maxOf(minBuf, 4096)
            val rec = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufSize
                )
            }.getOrElse {
                onError(it.localizedMessage ?: "Cannot access microphone.")
                return@launch
            }
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                onError("Microphone initialization failed.")
                return@launch
            }
            audioRecord = rec
            val samples = ShortArray(2048)
            try {
                rec.startRecording()
                while (isActive) {
                    val read = rec.read(samples, 0, samples.size)
                    if (read > 512) {
                        val slice = if (read == samples.size) samples else samples.copyOf(read)
                        val hz = MusicToolsEngine.detectPitchHz(slice, sampleRate)
                        onReading(hz?.let { MusicToolsEngine.frequencyToNote(it) })
                    }
                }
            } finally {
                runCatching { rec.stop(); rec.release() }
                audioRecord = null
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        runCatching { audioRecord?.stop(); audioRecord?.release() }
        audioRecord = null
    }
}

// --- PDF Text Extractor & Page Reorder ---

data class PdfPageItem(
    val originalIndex: Int,
    val label: String,
    val thumbnail: Bitmap? = null,
    val included: Boolean = true
)

data class PdfLoadedDoc(
    val uri: Uri,
    val fileName: String,
    val totalPages: Int,
    val pages: List<PdfPageItem>
)

object PdfLabUtils {

    suspend fun loadPdfPages(context: Context, uri: Uri, maxThumbPages: Int = 24): Result<PdfLoadedDoc> =
        withContext(Dispatchers.IO) {
            runCatching {
                var name = "document.pdf"
                runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0 && !c.isNull(idx)) name = c.getString(idx)
                        }
                    }
                }
                val pfd: ParcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: error("Could not open PDF file.")
                pfd.use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        val total = renderer.pageCount
                        require(total > 0) { "PDF has no pages." }
                        val limit = total.coerceAtMost(maxThumbPages)
                        val pages = (0 until limit).map { i ->
                            val thumb = runCatching {
                                renderer.openPage(i).use { page ->
                                    val targetW = 140
                                    val targetH = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * targetW).roundToInt().coerceIn(80, 220)
                                    Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888).apply {
                                        eraseColor(Color.WHITE)
                                        page.render(this, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    }
                                }
                            }.getOrNull()
                            PdfPageItem(originalIndex = i, label = "Page ${i + 1}", thumbnail = thumb, included = true)
                        }
                        PdfLoadedDoc(uri = uri, fileName = name, totalPages = total, pages = pages)
                    }
                }
            }
        }

    suspend fun exportReorderedPdf(
        context: Context,
        sourceUri: Uri,
        orderedOriginalIndices: List<Int>
    ): Result<ExportedPdfResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(orderedOriginalIndices.isNotEmpty()) { "Include at least one page to export." }
            val pfd = context.contentResolver.openFileDescriptor(sourceUri, "r")
                ?: error("Could not open source PDF.")
            val outDir = File(context.cacheDir, "pdf_exports").apply { mkdirs() }
            val fileName = "ToolCuts_Reordered_${System.currentTimeMillis()}.pdf"
            val outFile = File(outDir, fileName)

            val doc = PdfDocument()
            try {
                pfd.use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        orderedOriginalIndices.forEachIndexed { outIdx, origIdx ->
                            if (origIdx in 0 until renderer.pageCount) {
                                renderer.openPage(origIdx).use { srcPage ->
                                    val scale = 2
                                    val bmp = Bitmap.createBitmap(
                                        (srcPage.width * scale).coerceAtMost(1800),
                                        (srcPage.height * scale).coerceAtMost(2400),
                                        Bitmap.Config.ARGB_8888
                                    ).apply {
                                        eraseColor(Color.WHITE)
                                        srcPage.render(this, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                    }
                                    val info = PdfDocument.PageInfo.Builder(srcPage.width, srcPage.height, outIdx + 1).create()
                                    val page = doc.startPage(info)
                                    val dest = android.graphics.Rect(0, 0, srcPage.width, srcPage.height)
                                    page.canvas.drawBitmap(bmp, null, dest, null)
                                    doc.finishPage(page)
                                    bmp.recycle()
                                }
                            }
                        }
                    }
                }
                FileOutputStream(outFile).use { fos -> doc.writeTo(fos) }
            } finally {
                doc.close()
            }
            val outUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            ExportedPdfResult(
                uri = outUri,
                fileName = fileName,
                pageCount = orderedOriginalIndices.size,
                sizeBytes = outFile.length()
            )
        }
    }

    suspend fun extractTextViaOcr(
        context: Context,
        sourceUri: Uri,
        pageIndices: List<Int>,
        maxPages: Int = 5
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val selected = pageIndices.take(maxPages)
            require(selected.isNotEmpty()) { "Select at least one page." }
            val pfd = context.contentResolver.openFileDescriptor(sourceUri, "r")
                ?: error("Could not open PDF file.")
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val sb = StringBuilder()
            try {
                pfd.use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        selected.forEach { idx ->
                            if (idx in 0 until renderer.pageCount) {
                                val bmp = renderer.openPage(idx).use { page ->
                                    val w = (page.width * 2).coerceIn(600, 1600)
                                    val h = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * w).roundToInt().coerceIn(600, 2200)
                                    Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                                        eraseColor(Color.WHITE)
                                        page.render(this, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                    }
                                }
                                val res = recognizer.process(InputImage.fromBitmap(bmp, 0)).await()
                                bmp.recycle()
                                sb.appendLine("--- Page ${idx + 1} ---")
                                sb.appendLine(res.text.trim().ifBlank { "(No readable text detected)" })
                                sb.appendLine()
                            }
                        }
                    }
                }
            } finally {
                runCatching { recognizer.close() }
            }
            sb.toString().trim()
        }
    }
}

// --- Dice, Coin Flip & Decision Wheel ---

object RandomizerUtils {
    private val rng = SecureRandom()

    fun rollDice(count: Int, sides: Int): List<Int> {
        val safeCount = count.coerceIn(1, 10)
        val safeSides = sides.coerceIn(2, 100)
        return List(safeCount) { rng.nextInt(safeSides) + 1 }
    }

    fun flipCoin(): Boolean = rng.nextBoolean()

    fun parseWheelOptions(raw: String): List<String> =
        raw.split(Regex("[,\\n]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(16)

    /**
     * Given the wheel rotation angle in degrees clockwise (where pointer sits at top / -90° / 270°),
     * determines which wedge index is under the pointer.
     */
    fun wheelWinnerIndex(optionCount: Int, finalRotationDeg: Float): Int {
        if (optionCount <= 0) return -1
        val sweep = 360f / optionCount
        val normalized = ((finalRotationDeg % 360f) + 360f) % 360f
        // Slices start at -90° (top) going clockwise; rotating wheel clockwise shifts pointer backwards
        val pointerAngle = (360f - normalized) % 360f
        return (pointerAngle / sweep).toInt().coerceIn(0, optionCount - 1)
    }
}
