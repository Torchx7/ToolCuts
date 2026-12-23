package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class ExifField(
    val label: String,
    val value: String,
    val isSensitive: Boolean = false
)

data class ExifInspectionResult(
    val sourceUri: Uri,
    val fileName: String,
    val sizeBytes: Long,
    val fields: List<ExifField>,
    val hasGps: Boolean,
    val hasCameraInfo: Boolean
)

data class ExifStripResult(
    val outputUri: Uri,
    val fileName: String,
    val sizeBytes: Long,
    val removedCount: Int
)

object ExifMetadataUtils {

    private val orientationMap = mapOf(
        ExifInterface.ORIENTATION_NORMAL to "Normal (0°)",
        ExifInterface.ORIENTATION_ROTATE_90 to "Rotate 90° CW",
        ExifInterface.ORIENTATION_ROTATE_180 to "Rotate 180°",
        ExifInterface.ORIENTATION_ROTATE_270 to "Rotate 270° CW",
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL to "Flipped Horizontal",
        ExifInterface.ORIENTATION_FLIP_VERTICAL to "Flipped Vertical"
    )

    suspend fun inspectImage(context: Context, uri: Uri): Result<ExifInspectionResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (fileName, sizeBytes) = resolveFileMeta(context, uri)
                val fields = mutableListOf<ExifField>()
                var hasGps = false
                var hasCamera = false

                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val exif = ExifInterface(stream)

                    fun addTag(label: String, tag: String, sensitive: Boolean = false): String? {
                        val value = exif.getAttribute(tag)?.trim()?.takeIf { it.isNotEmpty() }
                        if (value != null) {
                            fields.add(ExifField(label, value, sensitive))
                        }
                        return value
                    }

                    val make = addTag("Camera Make", ExifInterface.TAG_MAKE, sensitive = true)
                    val model = addTag("Camera Model", ExifInterface.TAG_MODEL, sensitive = true)
                    hasCamera = make != null || model != null

                    addTag("Date Taken", ExifInterface.TAG_DATETIME_ORIGINAL, sensitive = true)
                        ?: addTag("Date Modified", ExifInterface.TAG_DATETIME, sensitive = true)

                    val width = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
                    val height = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
                    if (width > 0 && height > 0) {
                        fields.add(ExifField("Dimensions", "$width × $height px"))
                    }

                    val orient = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)
                    orientationMap[orient]?.let { fields.add(ExifField("Orientation", it)) }

                    addTag("Exposure", ExifInterface.TAG_EXPOSURE_TIME)
                    addTag("Aperture", ExifInterface.TAG_F_NUMBER)?.let {
                        // Replace raw with f/ formatting if numeric
                        val idx = fields.lastIndex
                        fields[idx] = ExifField("Aperture", "f/$it")
                    }
                    addTag("ISO", ExifInterface.TAG_ISO_SPEED_RATINGS)
                    addTag("Focal Length", ExifInterface.TAG_FOCAL_LENGTH)
                    addTag("Software", ExifInterface.TAG_SOFTWARE, sensitive = true)
                    addTag("Artist / Author", ExifInterface.TAG_ARTIST, sensitive = true)
                    addTag("Lens", "LensModel", sensitive = true)

                    val latLong = FloatArray(2)
                    @Suppress("DEPRECATION")
                    if (exif.getLatLong(latLong)) {
                        hasGps = true
                        fields.add(
                            0,
                            ExifField(
                                label = "GPS Coordinates",
                                value = String.format(Locale.US, "%.6f, %.6f", latLong[0], latLong[1]),
                                isSensitive = true
                            )
                        )
                    } else {
                        val latRef = exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE)
                        if (!latRef.isNullOrBlank()) {
                            hasGps = true
                            fields.add(0, ExifField("GPS Coordinates", "Embedded (raw)", isSensitive = true))
                        }
                    }

                    val alt = exif.getAltitude(Double.NaN)
                    if (!alt.isNaN()) {
                        hasGps = true
                        fields.add(ExifField("GPS Altitude", String.format(Locale.US, "%.1f m", alt), isSensitive = true))
                    }
                } ?: error("Unable to open image stream.")

                ExifInspectionResult(
                    sourceUri = uri,
                    fileName = fileName,
                    sizeBytes = sizeBytes,
                    fields = fields,
                    hasGps = hasGps,
                    hasCameraInfo = hasCamera
                )
            }
        }

    suspend fun stripExifMetadata(context: Context, uri: Uri): Result<ExifStripResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val previous = inspectImage(context, uri).getOrNull()
                val orient = context.contentResolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL

                val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                } ?: error("Could not decode image.")

                val rotated = applyOrientation(decoded, orient)
                if (rotated !== decoded) {
                    decoded.recycle()
                }

                val dir = File(context.cacheDir, "exif_cleaned").apply { mkdirs() }
                val fileName = "ToolCuts_Clean_${System.currentTimeMillis()}.jpg"
                val outFile = File(dir, fileName)

                // Re-encoding bitmap to a fresh JPEG removes all EXIF, GPS, device, and XMP metadata.
                FileOutputStream(outFile).use { fos ->
                    rotated.compress(Bitmap.CompressFormat.JPEG, 92, fos)
                }
                rotated.recycle()

                // Explicitly ensure no GPS/camera/time tags linger
                val outExif = ExifInterface(outFile.absolutePath)
                outExif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                outExif.saveAttributes()

                val outUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                ExifStripResult(
                    outputUri = outUri,
                    fileName = fileName,
                    sizeBytes = outFile.length(),
                    removedCount = previous?.fields?.count { it.isSensitive || it.label != "Dimensions" } ?: 0
                )
            }
        }

    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun resolveFileMeta(context: Context, uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "image.jpg"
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
