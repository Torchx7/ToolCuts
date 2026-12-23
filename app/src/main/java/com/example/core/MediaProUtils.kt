package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt

enum class ImageOutputFormat(val label: String, val extension: String, val mimeType: String) {
    JPEG("JPEG", "jpg", "image/jpeg"),
    PNG("PNG", "png", "image/png"),
    WEBP("WebP", "webp", "image/webp")
}

data class VideoMetadataInfo(
    val uri: Uri,
    val fileName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val sizeBytes: Long
)

data class ExtractedFrameResult(
    val uri: Uri,
    val fileName: String,
    val timestampMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long
)

data class TrimmedVideoResult(
    val uri: Uri,
    val fileName: String,
    val startMs: Long,
    val endMs: Long,
    val sizeBytes: Long
)

data class ConvertedImageItem(
    val uri: Uri,
    val fileName: String,
    val originalBytes: Long,
    val outputBytes: Long,
    val width: Int,
    val height: Int,
    val format: ImageOutputFormat
)

object MediaProUtils {

    suspend fun inspectVideo(context: Context, uri: Uri): Result<VideoMetadataInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (fileName, sizeBytes) = resolveMeta(context, uri, "video.mp4")
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    val mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) ?: "video/*"
                    VideoMetadataInfo(
                        uri = uri,
                        fileName = fileName,
                        durationMs = duration,
                        width = width,
                        height = height,
                        mimeType = mime,
                        sizeBytes = sizeBytes
                    )
                } finally {
                    runCatching { retriever.release() }
                }
            }
        }

    suspend fun extractVideoFrame(
        context: Context,
        uri: Uri,
        timestampMs: Long
    ): Result<ExtractedFrameResult> = withContext(Dispatchers.IO) {
        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val frame = retriever.getFrameAtTime(
                    timestampMs.coerceAtLeast(0L) * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                ) ?: error("Unable to extract frame at ${timestampMs / 1000f}s.")
                val dir = File(context.cacheDir, "video_frames").apply { mkdirs() }
                val fileName = "ToolCuts_Frame_${System.currentTimeMillis()}.png"
                val outFile = File(dir, fileName)
                FileOutputStream(outFile).use { fos ->
                    frame.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }
                val w = frame.width
                val h = frame.height
                frame.recycle()
                val outUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                ExtractedFrameResult(
                    uri = outUri,
                    fileName = fileName,
                    timestampMs = timestampMs,
                    width = w,
                    height = h,
                    sizeBytes = outFile.length()
                )
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    /**
     * Losslessly trims a video between [startMs] and [endMs] using MediaExtractor + MediaMuxer.
     */
    suspend fun trimVideoClip(
        context: Context,
        uri: Uri,
        startMs: Long,
        endMs: Long
    ): Result<TrimmedVideoResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(endMs > startMs + 300L) { "End time must be at least 0.3s after start time." }
            val dir = File(context.cacheDir, "video_trims").apply { mkdirs() }
            val fileName = "ToolCuts_Trim_${System.currentTimeMillis()}.mp4"
            val outFile = File(dir, fileName)

            val extractor = MediaExtractor()
            var muxer: MediaMuxer? = null
            var muxerStarted = false
            try {
                extractor.setDataSource(context, uri, null)
                muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

                val trackMap = HashMap<Int, Int>()
                var maxBufSize = 256 * 1024
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                        extractor.selectTrack(i)
                        val dst = muxer.addTrack(format)
                        trackMap[i] = dst
                        if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                            maxBufSize = max(maxBufSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                        }
                    }
                }
                require(trackMap.isNotEmpty()) { "No supported video or audio tracks found." }

                val startUs = startMs.coerceAtLeast(0L) * 1000L
                val endUs = endMs * 1000L
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

                val buffer = ByteBuffer.allocate(maxBufSize)
                val info = MediaCodec.BufferInfo()
                muxer.start()
                muxerStarted = true

                while (true) {
                    info.offset = 0
                    val sampleSize = extractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break
                    val sampleTimeUs = extractor.sampleTime
                    if (sampleTimeUs > endUs) break
                    val srcTrack = extractor.sampleTrackIndex
                    val dstTrack = trackMap[srcTrack]
                    if (dstTrack != null) {
                        info.size = sampleSize
                        info.presentationTimeUs = (sampleTimeUs - startUs).coerceAtLeast(0L)
                        val flags = extractor.sampleFlags
                        info.flags = if ((flags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                            MediaCodec.BUFFER_FLAG_KEY_FRAME
                        } else {
                            0
                        }
                        muxer.writeSampleData(dstTrack, buffer, info)
                    }
                    extractor.advance()
                }
            } finally {
                if (muxerStarted) {
                    runCatching { muxer?.stop() }
                }
                runCatching { muxer?.release() }
                runCatching { extractor.release() }
            }

            require(outFile.exists() && outFile.length() > 0L) { "Trim produced an empty file." }
            val outUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            TrimmedVideoResult(
                uri = outUri,
                fileName = fileName,
                startMs = startMs,
                endMs = endMs,
                sizeBytes = outFile.length()
            )
        }
    }

    suspend fun bulkResizeAndConvert(
        context: Context,
        uris: List<Uri>,
        format: ImageOutputFormat,
        maxDimensionPx: Int,
        quality: Int
    ): Result<List<ConvertedImageItem>> = withContext(Dispatchers.IO) {
        runCatching {
            require(uris.isNotEmpty()) { "Select at least one image." }
            val dir = File(context.cacheDir, "converted_images").apply { mkdirs() }
            val results = mutableListOf<ConvertedImageItem>()
            val q = quality.coerceIn(20, 100)

            uris.forEachIndexed { idx, uri ->
                val (origName, origBytes) = resolveMeta(context, uri, "image_$idx")
                val rawBmp = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it)
                } ?: error("Could not decode $origName")

                val scaled = if (maxDimensionPx > 0 && max(rawBmp.width, rawBmp.height) > maxDimensionPx) {
                    val ratio = maxDimensionPx.toFloat() / max(rawBmp.width, rawBmp.height).toFloat()
                    val newW = (rawBmp.width * ratio).roundToInt().coerceAtLeast(1)
                    val newH = (rawBmp.height * ratio).roundToInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(rawBmp, newW, newH, true).also {
                        if (it !== rawBmp) rawBmp.recycle()
                    }
                } else {
                    rawBmp
                }

                val baseName = origName.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9_-]"), "_").take(24)
                    .ifBlank { "image_$idx" }
                val fileName = "${baseName}_${idx}_${System.currentTimeMillis()}.${format.extension}"
                val outFile = File(dir, fileName)
                val compressFormat = when (format) {
                    ImageOutputFormat.JPEG -> Bitmap.CompressFormat.JPEG
                    ImageOutputFormat.PNG -> Bitmap.CompressFormat.PNG
                    ImageOutputFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                }
                FileOutputStream(outFile).use { fos ->
                    scaled.compress(compressFormat, q, fos)
                }
                val w = scaled.width
                val h = scaled.height
                scaled.recycle()

                val outUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                results.add(
                    ConvertedImageItem(
                        uri = outUri,
                        fileName = fileName,
                        originalBytes = origBytes,
                        outputBytes = outFile.length(),
                        width = w,
                        height = h,
                        format = format
                    )
                )
            }
            results
        }
    }

    private fun resolveMeta(context: Context, uri: Uri, fallbackName: String): Pair<String, Long> {
        var name = fallbackName
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nIdx >= 0 && !cursor.isNull(nIdx)) name = cursor.getString(nIdx)
                        if (sIdx >= 0 && !cursor.isNull(sIdx)) size = cursor.getLong(sIdx)
                    }
                }
        }
        return name to size
    }
}
