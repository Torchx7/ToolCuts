package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.QrHistoryEntity
import com.example.ui.components.PrecisionCard
import com.example.ui.components.QrCodePreviewBox
import com.example.ui.components.SectionHeader
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.QrTabMode
import com.example.ui.viewmodel.QrViewModel
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

@Composable
fun QrScreen(
    viewModel: QrViewModel,
    onTranslateText: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val galleryScannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.scanGalleryImage(it) }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 820.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionHeader(
                title = "QR & Barcode Suite",
                subtitle = "Real-time ML Kit scanner & high-contrast QR creator"
            )
            Spacer(modifier = Modifier.height(8.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = uiState.mode == QrTabMode.SCANNER,
                    onClick = { viewModel.setMode(QrTabMode.SCANNER) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { Icon(Icons.Filled.QrCodeScanner, contentDescription = null) },
                    modifier = Modifier.testTag("qr_mode_scanner")
                ) {
                    Text("Scan")
                }
                SegmentedButton(
                    selected = uiState.mode == QrTabMode.GENERATOR,
                    onClick = { viewModel.setMode(QrTabMode.GENERATOR) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = { Icon(Icons.Filled.QrCode2, contentDescription = null) },
                    modifier = Modifier.testTag("qr_mode_generator")
                ) {
                    Text("Generate")
                }
            }
        }

        if (uiState.mode == QrTabMode.SCANNER) {
            item {
                if (hasCameraPermission) {
                    CameraQrPreviewCard(
                        torchEnabled = uiState.torchEnabled,
                        isPaused = uiState.isScanningPaused,
                        onToggleTorch = { viewModel.toggleTorch() },
                        onResumeScan = { viewModel.resumeScanning() },
                        onBarcodesDetected = { viewModel.onBarcodeDetected(it) }
                    )
                } else {
                    PrecisionCard(accentBorder = true) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CameraAlt,
                                contentDescription = "Camera permission",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "Enable Camera for Live Scanning",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = stringResource(R.string.camera_permission_rationale),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("qr_grant_camera")
                            ) {
                                Text("Allow Camera Access")
                            }
                        }
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = {
                        galleryScannerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("qr_scan_from_gallery")
                ) {
                    Icon(Icons.Filled.ImageSearch, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Scan QR / Barcode from Photo")
                }
                uiState.galleryError?.let { err ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            uiState.lastScanned?.let { result ->
                item {
                    PrecisionCard(accentBorder = true) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${result.formatLabel} • ${result.valueTypeLabel}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                TextButton(
                                    onClick = { viewModel.resumeScanning() },
                                    modifier = Modifier.testTag("qr_scan_again")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Scan Again")
                                }
                            }

                            Text(
                                text = result.rawValue,
                                style = MaterialTheme.typography.bodyLarge
                            )

                            if (!result.wifiSsid.isNullOrBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Text(
                                            text = "SSID: ${result.wifiSsid}  •  Pass: ${result.wifiPassword ?: "None"}",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { copyToClipboard(context, "QR Content", result.rawValue) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("qr_copy_result")
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Copy")
                                }
                                FilledTonalButton(
                                    onClick = { onTranslateText(result.rawValue) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("qr_translate_result")
                                ) {
                                    Icon(Icons.Filled.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Translate")
                                }
                            }

                            if (result.isUrl) {
                                Button(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(result.rawValue)))
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("qr_open_url")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Open Link")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // QR Generator Mode
            item {
                PrecisionCard(accentBorder = true) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !uiState.useWifiTemplate,
                                onClick = { viewModel.setWifiTemplateMode(false) },
                                label = { Text("Text / URL") },
                                modifier = Modifier.testTag("qr_gen_text_chip")
                            )
                            FilterChip(
                                selected = uiState.useWifiTemplate,
                                onClick = { viewModel.setWifiTemplateMode(true) },
                                label = { Text("Wi-Fi Access") },
                                modifier = Modifier.testTag("qr_gen_wifi_chip")
                            )
                        }

                        if (!uiState.useWifiTemplate) {
                            OutlinedTextField(
                                value = uiState.generatorText,
                                onValueChange = { viewModel.updateGeneratorText(it) },
                                label = { Text("URL, message, or code content") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("qr_gen_input"),
                                minLines = 2
                            )
                        } else {
                            OutlinedTextField(
                                value = uiState.wifiSsidInput,
                                onValueChange = { viewModel.updateWifiCredentials(it, uiState.wifiPassInput) },
                                label = { Text("Wi-Fi Network Name (SSID)") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("qr_gen_wifi_ssid")
                            )
                            OutlinedTextField(
                                value = uiState.wifiPassInput,
                                onValueChange = { viewModel.updateWifiCredentials(uiState.wifiSsidInput, it) },
                                label = { Text("Wi-Fi Password") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("qr_gen_wifi_pass")
                            )
                        }

                        QrCodePreviewBox(
                            bitmap = uiState.generatedBitmap,
                            contentDescription = "Generated QR code preview",
                            size = 210.dp
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.saveGeneratedToHistory() },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("qr_gen_save")
                            ) {
                                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save")
                            }
                            Button(
                                onClick = {
                                    viewModel.exportGeneratedQr { uri ->
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "image/png"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        runCatching {
                                            context.startActivity(Intent.createChooser(share, "Share QR Image"))
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("qr_gen_share")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share PNG")
                            }
                        }
                    }
                }
            }
        }

        // Scan & Generation History
        item {
            SectionHeader(
                title = "History (${history.size})",
                subtitle = "Saved locally on this device",
                trailing = if (history.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { viewModel.clearHistory() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("qr_clear_history")
                        ) {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear QR history")
                        }
                    }
                } else null
            )
        }

        if (history.isEmpty()) {
            item {
                PrecisionCard {
                    Text(
                        text = "Scanned and generated QR codes will appear here for quick copy or translation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(history, key = { it.id }) { entry ->
                QrHistoryRow(
                    item = entry,
                    onCopy = { copyToClipboard(context, "QR History", entry.content) },
                    onTranslate = { onTranslateText(entry.content) },
                    onDelete = { viewModel.deleteHistoryItem(entry.id) }
                )
            }
        }
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraQrPreviewCard(
    torchEnabled: Boolean,
    isPaused: Boolean,
    onToggleTorch: () -> Unit,
    onResumeScan: () -> Unit,
    onBarcodesDetected: (List<com.google.mlkit.vision.barcode.common.Barcode>) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    val previewView = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    LaunchedEffect(torchEnabled, boundCamera) {
        runCatching { boundCamera?.cameraControl?.enableTorch(torchEnabled) }
    }

    DisposableEffect(lifecycleOwner) {
        val executor = Executors.newSingleThreadExecutor()
        val scanner = BarcodeScanning.getClient()
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        var providerRef: ProcessCameraProvider? = null
        var isDisposed = false

        cameraProviderFuture.addListener({
            if (isDisposed) return@addListener
            runCatching {
                val provider = cameraProviderFuture.get()
                if (isDisposed) return@runCatching
                providerRef = provider
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { imgAnalysis ->
                        imgAnalysis.setAnalyzer(executor) { imageProxy ->
                            val mediaImage = imageProxy.image
                            if (mediaImage != null && !isDisposed) {
                                val input = InputImage.fromMediaImage(
                                    mediaImage,
                                    imageProxy.imageInfo.rotationDegrees
                                )
                                scanner.process(input)
                                    .addOnSuccessListener { barcodes ->
                                        if (!isDisposed && barcodes.isNotEmpty()) {
                                            onBarcodesDetected(barcodes)
                                        }
                                    }
                                    .addOnCompleteListener {
                                        imageProxy.close()
                                    }
                            } else {
                                imageProxy.close()
                            }
                        }
                    }

                provider.unbindAll()
                boundCamera = provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            isDisposed = true
            boundCamera = null
            runCatching { providerRef?.unbindAll() }
            runCatching { scanner.close() }
            executor.shutdown()
        }
    }

    PrecisionCard(accentBorder = true) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(270.dp)
                .clip(MaterialTheme.shapes.medium)
        ) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )

            // Precision Theme Reticle Overlay
            val reticleColor = MaterialTheme.colorScheme.primary
            Canvas(modifier = Modifier.fillMaxSize()) {
                val boxSize = minOf(size.width, size.height) * 0.56f
                val left = (size.width - boxSize) / 2f
                val top = (size.height - boxSize) / 2f
                val right = left + boxSize
                val bottom = top + boxSize
                val corner = 28.dp.toPx()
                val stroke = 3.5.dp.toPx()

                // Top-left
                drawLine(reticleColor, Offset(left, top), Offset(left + corner, top), stroke, StrokeCap.Round)
                drawLine(reticleColor, Offset(left, top), Offset(left, top + corner), stroke, StrokeCap.Round)
                // Top-right
                drawLine(reticleColor, Offset(right - corner, top), Offset(right, top), stroke, StrokeCap.Round)
                drawLine(reticleColor, Offset(right, top), Offset(right, top + corner), stroke, StrokeCap.Round)
                // Bottom-left
                drawLine(reticleColor, Offset(left, bottom - corner), Offset(left, bottom), stroke, StrokeCap.Round)
                drawLine(reticleColor, Offset(left, bottom), Offset(left + corner, bottom), stroke, StrokeCap.Round)
                // Bottom-right
                drawLine(reticleColor, Offset(right - corner, bottom), Offset(right, bottom), stroke, StrokeCap.Round)
                drawLine(reticleColor, Offset(right, bottom - corner), Offset(right, bottom), stroke, StrokeCap.Round)
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                ) {
                    Text(
                        text = if (isPaused) "Paused • Result captured" else "Point at any QR or barcode",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isPaused) {
                        FilledTonalButton(
                            onClick = onResumeScan,
                            modifier = Modifier.testTag("qr_resume_preview")
                        ) {
                            Text("Resume")
                        }
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                    ) {
                        IconButton(
                            onClick = onToggleTorch,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("qr_toggle_torch")
                        ) {
                            Icon(
                                imageVector = if (torchEnabled) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                                contentDescription = "Toggle scanner flashlight",
                                tint = if (torchEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QrHistoryRow(
    item: QrHistoryEntity,
    onCopy: () -> Unit,
    onTranslate: () -> Unit,
    onDelete: () -> Unit
) {
    PrecisionCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (item.isGenerated) "Generated • ${item.formatLabel}" else "Scanned • ${item.formatLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = item.content,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2
                )
            }
            Row {
                IconButton(onClick = onCopy, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy item")
                }
                IconButton(onClick = onTranslate, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Filled.Translate, contentDescription = "Translate item")
                }
                IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete item")
                }
            }
        }
    }
}
