package com.example.ui.screens

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.formatBytes
import com.example.ui.components.PrecisionCard
import com.example.ui.components.QrCodePreviewBox
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.viewmodel.ShareViewModel

@Composable
fun ShareScreen(
    viewModel: ShareViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val serverStatus by viewModel.serverStatus.collectAsStateWithLifecycle()
    val receivedFiles by viewModel.receivedFiles.collectAsStateWithLifecycle()
    val nearbyPeers by viewModel.nearbyPeers.collectAsStateWithLifecycle()
    val transferLogs by viewModel.transferLogs.collectAsStateWithLifecycle()

    val mediaMultiPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        viewModel.addFiles(uris)
    }

    val docMultiPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.addFiles(uris)
    }

    val bluetoothPerms = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            emptyArray()
        }
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        viewModel.loadPairedBluetoothDevices(allGranted)
    }

    LaunchedEffect(Unit) {
        val granted = bluetoothPerms.isEmpty() || bluetoothPerms.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        viewModel.loadPairedBluetoothDevices(granted)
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
                title = "Fast File Share",
                subtitle = "High-speed Wi-Fi Drop, NSD Peers & Bluetooth Beam",
                trailing = {
                    StatusPill(
                        label = if (serverStatus.isRunning) "Portal Live" else uiState.networkSnapshot.transportLabel,
                        isActive = serverStatus.isRunning || uiState.networkSnapshot.isConnected
                    )
                }
            )
        }

        // 1. File Selection Queue
        item {
            PrecisionCard(accentBorder = true) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Files to Send (${uiState.queuedFiles.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (uiState.queuedFiles.isNotEmpty()) {
                            TextButton(onClick = { viewModel.clearQueuedFiles() }) {
                                Text("Clear")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                mediaMultiPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_pick_media")
                        ) {
                            Icon(Icons.Filled.PermMedia, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Photos / Videos")
                        }
                        OutlinedButton(
                            onClick = { docMultiPicker.launch(arrayOf("*/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_pick_documents")
                        ) {
                            Icon(Icons.Filled.AttachFile, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Any Files")
                        }
                    }

                    uiState.queuedFiles.forEach { file ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = file.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                Text(
                                    text = "${formatBytes(file.sizeBytes)} • ${file.mimeType}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { viewModel.removeFile(file.uri) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Remove file")
                            }
                        }
                    }
                }
            }
        }

        // 2. Wi-Fi / LAN Two-Way Drop Portal
        item {
            PrecisionCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Wifi,
                            contentDescription = "Wi-Fi Drop",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Wi-Fi & Hotspot Drop Portal",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Any phone or PC on your Wi-Fi/Hotspot can download queued files or upload files back to this device via browser.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (!serverStatus.isRunning) {
                        Button(
                            onClick = { viewModel.startWifiDropServer() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("share_start_wifi_portal")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Start Wi-Fi Transfer Portal")
                        }
                    } else {
                        QrCodePreviewBox(
                            bitmap = uiState.portalQrBitmap,
                            contentDescription = "Wi-Fi File Drop QR Code"
                        )
                        Text(
                            text = serverStatus.baseUrl,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (serverStatus.lastEvent.isNotBlank()) {
                            Text(
                                text = serverStatus.lastEvent,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { copyToClipboard(context, "Drop URL", serverStatus.baseUrl) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("share_copy_portal_url")
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy URL")
                            }
                            Button(
                                onClick = { viewModel.stopWifiDropServer() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("share_stop_wifi_portal")
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Stop")
                            }
                        }
                    }
                }
            }
        }

        // 3. Nearby ToolCuts Peers (NSD)
        if (nearbyPeers.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Nearby ToolCuts Devices (${nearbyPeers.size})",
                    subtitle = "Auto-discovered on the same Wi-Fi"
                )
            }
            items(nearbyPeers, key = { it.serviceName }) { peer ->
                PrecisionCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(text = peer.serviceName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = peer.dropUrl,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(peer.dropUrl)))
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Connect")
                        }
                    }
                }
            }
        }

        // 4. Bluetooth & System Share Beam
        item {
            PrecisionCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bluetooth,
                                contentDescription = "Bluetooth Sharing",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(text = "Bluetooth & Quick Share", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (uiState.bluetoothEnabled) "Bluetooth active • ${uiState.pairedBluetoothDevices.size} paired" else "Bluetooth off or unavailable",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (!uiState.bluetoothEnabled) {
                            TextButton(
                                onClick = {
                                    val intent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
                                    runCatching { context.startActivity(intent) }.onFailure {
                                        runCatching {
                                            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                                        }.onFailure {
                                            Toast.makeText(context, "Unable to open Bluetooth settings", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            ) {
                                Text("Enable")
                            }
                        }
                    }

                    if (!uiState.bluetoothPermissionGranted && bluetoothPerms.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.bluetooth_permission_rationale),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { bluetoothPermissionLauncher.launch(bluetoothPerms) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("share_grant_bluetooth")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.BluetoothSearching, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Discover Paired Bluetooth Devices")
                        }
                    } else if (uiState.pairedBluetoothDevices.isNotEmpty()) {
                        uiState.pairedBluetoothDevices.take(4).forEach { dev ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = dev.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = dev.address,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            val files = uiState.queuedFiles
                            if (files.isEmpty()) {
                                Toast.makeText(context, "Select files above first", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val shareIntent = if (files.size == 1) {
                                Intent(Intent.ACTION_SEND).apply {
                                    type = files.first().mimeType
                                    putExtra(Intent.EXTRA_STREAM, files.first().uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                            } else {
                                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                    type = "*/*"
                                    putParcelableArrayListExtra(
                                        Intent.EXTRA_STREAM,
                                        ArrayList(files.map { it.uri })
                                    )
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                            }
                            viewModel.logSystemShare("Bluetooth / System Share")
                            runCatching {
                                context.startActivity(Intent.createChooser(shareIntent, "Send via Bluetooth, Quick Share, or Nearby"))
                            }.onFailure {
                                Toast.makeText(context, "No compatible sharing app found", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("share_bluetooth_beam")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Beam Queued Files (Bluetooth / Quick Share)")
                    }
                }
            }
        }

        // 5. Files Received via Wi-Fi Portal
        if (receivedFiles.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Received Files (${receivedFiles.size})",
                    subtitle = "Uploaded to this device via Wi-Fi Drop"
                )
            }
            items(receivedFiles, key = { it.file.absolutePath }) { entry ->
                PrecisionCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = entry.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            Text(
                                text = formatBytes(entry.sizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        entry.file
                                    )
                                    val ext = entry.file.extension.lowercase()
                                    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
                                    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, mime)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    runCatching { context.startActivity(viewIntent) }.onFailure {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = mime
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        runCatching {
                                            context.startActivity(Intent.createChooser(share, "Open or Export File"))
                                        }.onFailure {
                                            Toast.makeText(context, "No app available to open this file", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = "Open received file")
                            }
                            IconButton(
                                onClick = { viewModel.deleteReceivedFile(entry) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete received file")
                            }
                        }
                    }
                }
            }
        }

        // 6. Transfer Logs
        item {
            SectionHeader(
                title = "Transfer Activity (${transferLogs.size})",
                trailing = if (transferLogs.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { viewModel.clearLogs() },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear transfer logs")
                        }
                    }
                } else null
            )
        }

        if (transferLogs.isEmpty()) {
            item {
                PrecisionCard {
                    Text(
                        text = "Completed Wi-Fi, Bluetooth, and Cast transfers will be logged here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(transferLogs, key = { it.id }) { log ->
                PrecisionCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = log.fileName, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                            Text(
                                text = "${log.direction} • ${log.channel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = formatBytes(log.fileSizeBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
