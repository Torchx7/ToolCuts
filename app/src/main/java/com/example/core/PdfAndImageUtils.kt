package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class ExportedPdfResult(
    val uri: Uri,
    val fileName: String,
    val sizeBytes: Long,
    val pageCount: Int
)

data class CompressedImageResult(
    val uri: Uri,
    val fileName: String,
    val originalBytes: Long,
    val compressedBytes: Long,
    val width: Int,
    val height: Int
)

object PdfAndImageUtils {

    fun createTempCameraImageUri(context: Context): Uri {
        val dir = File(context.cacheDir, "ocr_captures").apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    suspend fun exportTextToPdf(
        context: Context,
        title: String,
        bodyText: String
    ): Result<ExportedPdfResult> = withContext(Dispatchers.IO) {
        runCatching {
            val pageWidth = 595
            val pageHeight = 842
            val margin = 44
            val contentWidth = pageWidth - margin * 2

            val doc = PdfDocument()
            try {
                val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.BLACK
                    textSize = 18f
                    isFakeBoldText = true
                }
                val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.DKGRAY
                    textSize = 11.5f
                }

                val fullText = bodyText.trim().ifBlank { "(Empty document)" }
                val layout = StaticLayout.Builder.obtain(fullText, 0, fullText.length, bodyPaint, contentWidth)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(4f, 1.15f)
                    .build()

                var lineIdx = 0
                var pageNum = 1
                while (lineIdx < layout.lineCount) {
                    val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                    val page = doc.startPage(pageInfo)
                    val canvas: Canvas = page.canvas
                    canvas.drawColor(Color.WHITE)

                    var y = margin.toFloat()
                    if (pageNum == 1 && title.isNotBlank()) {
                        canvas.drawText(title, margin.toFloat(), y + 16f, titlePaint)
                        y += 34f
                    }

                    val maxBottom = (pageHeight - margin).toFloat()
                    while (lineIdx < layout.lineCount) {
                        val lineHeight = (layout.getLineBottom(lineIdx) - layout.getLineTop(lineIdx)).toFloat()
                        if (y + lineHeight > maxBottom && lineIdx > 0) break
                        val start = layout.getLineStart(lineIdx)
                        val end = layout.getLineEnd(lineIdx)
                        val lineText = fullText.substring(start, end).replace("\n", "")
                        canvas.drawText(lineText, margin.toFloat(), y - layout.getLineAscent(lineIdx), bodyPaint)
                        y += lineHeight
                        lineIdx++
                    }
                    doc.finishPage(page)
                    pageNum++
                }

                val dir = File(context.cacheDir, "pdf_exports").apply { mkdirs() }
                val fileName = "ToolCuts_OCR_${System.currentTimeMillis()}.pdf"
                val outFile = File(dir, fileName)
                FileOutputStream(outFile).use { fos -> doc.writeTo(fos) }

                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                ExportedPdfResult(
                    uri = uri,
                    fileName = fileName,
                    sizeBytes = outFile.length(),
                    pageCount = pageNum - 1
                )
            } finally {
                doc.close()
            }
        }
    }

    suspend fun mergeImagesToPdf(
        context: Context,
        imageUris: List<Uri>
    ): Result<ExportedPdfResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(imageUris.isNotEmpty()) { "Pick at least one image." }
            val pageWidth = 595
            val pageHeight = 842
            val margin = 24f

            val doc = PdfDocument()
            try {
                var pageNum = 1
                for (uri in imageUris) {
                    val bmp = decodeScaledBitmap(context, uri, 1600) ?: continue
                    val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                    val page = doc.startPage(pageInfo)
                    val canvas = page.canvas
                    canvas.drawColor(Color.WHITE)

                    val availW = pageWidth - margin * 2
                    val availH = pageHeight - margin * 2
                    val scale = minOf(availW / bmp.width.toFloat(), availH / bmp.height.toFloat())
                    val drawW = bmp.width * scale
                    val drawH = bmp.height * scale
                    val left = (pageWidth - drawW) / 2f
                    val top = (pageHeight - drawH) / 2f

                    val dest = android.graphics.RectF(left, top, left + drawW, top + drawH)
                    canvas.drawBitmap(bmp, null, dest, null)
                    bmp.recycle()
                    doc.finishPage(page)
                    pageNum++
                }
                require(pageNum > 1) { "Unable to decode selected images." }

                val dir = File(context.cacheDir, "pdf_exports").apply { mkdirs() }
                val fileName = "ToolCuts_Images_${System.currentTimeMillis()}.pdf"
                val outFile = File(dir, fileName)
                FileOutputStream(outFile).use { fos -> doc.writeTo(fos) }

                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                ExportedPdfResult(
                    uri = uri,
                    fileName = fileName,
                    sizeBytes = outFile.length(),
                    pageCount = pageNum - 1
                )
            } finally {
                doc.close()
            }
        }
    }

    suspend fun compressImage(
        context: Context,
        sourceUri: Uri,
        qualityPercent: Int,
        maxDimensionPx: Int
    ): Result<CompressedImageResult> = withContext(Dispatchers.IO) {
        runCatching {
            val meta = queryUriMetadata(context, sourceUri)
            val bmp = decodeScaledBitmap(context, sourceUri, maxDimensionPx)
                ?: error("Could not decode image")

            val dir = File(context.cacheDir, "compressed_images").apply { mkdirs() }
            val fileName = "compressed_${System.currentTimeMillis()}.jpg"
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, qualityPercent.coerceIn(10, 100), fos)
            }
            val w = bmp.width
            val h = bmp.height
            bmp.recycle()

            val outUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            CompressedImageResult(
                uri = outUri,
                fileName = fileName,
                originalBytes = meta.sizeBytes,
                compressedBytes = outFile.length(),
                width = w,
                height = h
            )
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val resolver = context.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        var inSample = 1
        while (maxOf(boundsOpts.outWidth, boundsOpts.outHeight) / inSample > maxDim * 2) {
            inSample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = inSample }
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null

        val largest = maxOf(decoded.width, decoded.height)
        if (largest <= maxDim) return decoded
        val ratio = maxDim.toFloat() / largest.toFloat()
        val targetW = (decoded.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (decoded.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
            if (it != decoded) decoded.recycle()
        }
    }
}
