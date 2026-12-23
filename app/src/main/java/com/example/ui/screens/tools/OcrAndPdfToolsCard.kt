package com.example.ui.screens.tools

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.PdfAndImageUtils
import com.example.core.formatBytes
import com.example.ui.components.PrecisionCard
import com.example.ui.screens.copyToClipboard
import com.example.ui.viewmodel.ToolsLabUiState
import com.example.ui.viewmodel.ToolsLabViewModel

@Composable
fun OcrAndPdfToolsCard(
    labState: ToolsLabUiState,
    labViewModel: ToolsLabViewModel,
    onTranslateText: (String) -> Unit
) {
    val context = LocalContext.current
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            labViewModel.runOcrOnImage(uri)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            runCatching {
                val uri = PdfAndImageUtils.createTempCameraImageUri(context)
                pendingCameraUri = uri
                cameraCaptureLauncher.launch(uri)
            }
        }
    }

    val ocrGalleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { labViewModel.runOcrOnImage(it) }
    }

    val toolkitImagesPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        labViewModel.setToolkitImages(uris)
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 1. Camera OCR & Document PDF Scanner
        PrecisionCard(accentBorder = true) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.DocumentScanner, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(text = "Camera OCR & PDF Scanner", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Extract editable text from photos, translate it, or export as a clean PDF.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED
                            if (hasCam) {
                                runCatching {
                                    val uri = PdfAndImageUtils.createTempCameraImageUri(context)
                                    pendingCameraUri = uri
                                    cameraCaptureLauncher.launch(uri)
                                }
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tools_ocr_camera")
                    ) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Snap Doc")
                    }
                    OutlinedButton(
                        onClick = {
                            ocrGalleryPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tools_ocr_gallery")
                    ) {
                        Icon(Icons.Filled.PermMedia, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("From Photo")
                    }
                }

                if (labState.isOcrRunning) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(text = "Recognizing text...", style = MaterialTheme.typography.bodySmall)
                    }
                }

                labState.ocrError?.let {
                    Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                OutlinedTextField(
                    value = labState.ocrText,
                    onValueChange = { labViewModel.updateOcrText(it) },
                    label = { Text("Extracted Document Text") },
                    minLines = 3,
                    maxLines = 7,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tools_ocr_text_output")
                )

                if (labState.ocrText.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { copyToClipboard(context, "OCR Text", labState.ocrText) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Copy")
                        }
                        OutlinedButton(
                            onClick = { onTranslateText(labState.ocrText) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Translate")
                        }
                    }

                    Button(
                        onClick = {
                            labViewModel.exportOcrAsPdf { res ->
                                shareFileUri(context, res.uri, "application/pdf", "Share OCR PDF")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tools_ocr_export_pdf")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Export & Share as PDF")
                    }
                }
            }
        }

        // 2. Image Compressor & Multi-Image PDF Builder
        PrecisionCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Compress, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(text = "Image Compressor & PDF Merger", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Shrink photos before sharing or combine multiple images into one PDF.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        toolkitImagesPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tools_media_pick_images")
                ) {
                    Icon(Icons.Filled.PermMedia, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (labState.selectedImagesForToolkit.isEmpty()) "Select Images (1 or Multiple)"
                        else "${labState.selectedImagesForToolkit.size} Image(s) Selected"
                    )
                }

                if (labState.selectedImagesForToolkit.isNotEmpty()) {
                    Text(
                        text = "JPEG Quality: ${labState.compressQuality}% • Max Edge: ${labState.compressMaxDim}px",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Slider(
                        value = labState.compressQuality.toFloat(),
                        onValueChange = {
                            labViewModel.updateCompressSettings(it.toInt(), labState.compressMaxDim)
                        },
                        valueRange = 20f..95f
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { labViewModel.compressFirstSelectedImage() },
                            enabled = !labState.isMediaToolkitBusy,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tools_compress_image")
                        ) {
                            Text("Compress")
                        }
                        Button(
                            onClick = { labViewModel.mergeSelectedImagesToPdf() },
                            enabled = !labState.isMediaToolkitBusy,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tools_merge_images_pdf")
                        ) {
                            Text("Merge to PDF")
                        }
                    }
                }

                labState.compressedImage?.let { res ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Compressed: ${res.width}x${res.height}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${formatBytes(res.originalBytes)} → ${formatBytes(res.compressedBytes)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        FilledTonalButton(
                            onClick = { shareFileUri(context, res.uri, "image/jpeg", "Share Compressed Image") }
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Share")
                        }
                    }
                }

                labState.mergedPdf?.let { pdf ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "PDF Ready (${pdf.pageCount} page${if (pdf.pageCount == 1) "" else "s"})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${pdf.fileName} • ${formatBytes(pdf.sizeBytes)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        FilledTonalButton(
                            onClick = { shareFileUri(context, pdf.uri, "application/pdf", "Share PDF") }
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Share")
                        }
                    }
                }

                labState.mediaToolkitError?.let {
                    Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

private fun shareFileUri(context: android.content.Context, uri: Uri, mime: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, title))
    }
}
