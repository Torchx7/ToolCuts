package com.example.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.provider.Settings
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ScreenShare
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.formatBytes
import com.example.ui.components.PrecisionCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.viewmodel.CastContentMode
import com.example.ui.viewmodel.CastViewModel

@Composable
fun CastScreen(
    viewModel: CastViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val serverStatus by viewModel.serverStatus.collectAsStateWithLifecycle()
    val tvCastPayload by viewModel.tvCastPayload.collectAsStateWithLifecycle()
    val mirrorState by viewModel.screenMirrorState.collectAsStateWithLifecycle()

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.selectMediaForCast(it) }
    }

    val anyFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.selectMediaForCast(it) }
    }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            viewModel.startScreenMirror(result.resultCode, data)
        } else {
            Toast.makeText(context, "Screen capture permission canceled", Toast.LENGTH_SHORT).show()
        }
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
                title = "Universal Cast",
                subtitle = "Mirror & cast anything to any TV, PC, or browser",
                trailing = {
                    StatusPill(
                        label = if (uiState.isWifiConnected) uiState.localIp else "No Wi-Fi",
                        isActive = uiState.isWifiConnected
                    )
                }
            )
        }

        // Content Mode Selector
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                CastContentMode.entries.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = uiState.contentMode == mode,
                        onClick = { viewModel.setContentMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = idx,
                            count = CastContentMode.entries.size
                        ),
                        modifier = Modifier.testTag("cast_mode_${mode.name.lowercase()}")
                    ) {
                        Text(mode.label, maxLines = 1)
                    }
                }
            }
        }

        // Mode-specific Cast Controls
        when (uiState.contentMode) {
            CastContentMode.SCREEN -> {
                item {
                    PrecisionCard(accentBorder = true) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ScreenShare,
                                    contentDescription = "Screen Mirror",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Live Screen Mirroring",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "Mirror to ANY Smart TV or PC browser via Wi-Fi, or launch native Android Wireless Display (Miracast / Chromecast).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (mirrorState.isMirroring) {
                                Text(
                                    text = "Mirroring Live • ${mirrorState.width}x${mirrorState.height} • Frame #${mirrorState.frameCount}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Button(
                                    onClick = { viewModel.stopScreenMirror() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cast_stop_live_mirror")
                                ) {
                                    Icon(Icons.Filled.Stop, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Stop Live Screen Mirror")
                                }
                            } else {
                                Button(
                                    onClick = {
                                        runCatching {
                                            val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                                            screenCaptureLauncher.launch(mpm.createScreenCaptureIntent())
                                        }.onFailure {
                                            Toast.makeText(context, "Screen capture unavailable on this device", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cast_start_live_mirror")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ScreenShare, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Mirror Screen to Any TV / Browser")
                                }
                            }

                            OutlinedButton(
                                onClick = { openSystemCastSettings(context) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cast_open_system_mirroring")
                            ) {
                                Icon(Icons.Filled.Cast, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("System Wireless Display / Chromecast")
                            }
                        }
                    }
                }
            }

            CastContentMode.MEDIA -> {
                item {
                    PrecisionCard(accentBorder = true) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(text = "Cast Any Photo, Video, Audio, or File", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Streams over local Wi-Fi with full HTTP Range seeking for Smart TVs, Roku, DLNA renderers, and browsers.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        mediaPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cast_pick_media")
                                ) {
                                    Icon(Icons.Filled.PermMedia, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Photo / Video")
                                }
                                OutlinedButton(
                                    onClick = { anyFilePicker.launch(arrayOf("*/*")) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cast_pick_audio")
                                ) {
                                    Icon(Icons.Filled.AudioFile, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Audio / Any File")
                                }
                            }

                            uiState.selectedMedia?.let { media ->
                                Text(
                                    text = "Active: ${media.name} (${formatBytes(media.sizeBytes)})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            CastContentMode.URL_OR_TEXT -> {
                item {
                    PrecisionCard(accentBorder = true) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(text = "Cast Any Web / Stream URL", style = MaterialTheme.typography.titleMedium)
                            OutlinedTextField(
                                value = uiState.externalUrlInput,
                                onValueChange = { viewModel.updateUrlInput(it) },
                                label = { Text("Paste MP4, HLS (.m3u8), audio, or web link") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cast_external_url_input")
                            )
                            Button(
                                onClick = { viewModel.castExternalUrl() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cast_send_external_url")
                            ) {
                                Icon(Icons.Filled.Link, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Cast URL to TV / Receiver")
                            }

                            Text(text = "Cast Text / Presentation Board", style = MaterialTheme.typography.titleMedium)
                            OutlinedTextField(
                                value = uiState.boardTitleInput,
                                onValueChange = { viewModel.updateBoardInputs(it, uiState.boardBodyInput) },
                                label = { Text("Heading (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = uiState.boardBodyInput,
                                onValueChange = { viewModel.updateBoardInputs(uiState.boardTitleInput, it) },
                                label = { Text("Message, Wi-Fi info, or slide text for TV") },
                                minLines = 2,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cast_board_body_input")
                            )
                            FilledTonalButton(
                                onClick = { viewModel.castBoardText() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cast_send_board_text")
                            ) {
                                Icon(Icons.Filled.TextFields, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Display on TV Screen")
                            }
                        }
                    }
                }
            }
        }

        uiState.castFeedback?.let { feedback ->
            item {
                Text(
                    text = feedback,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        // Universal TV / Browser QR Receiver Card
        item {
            UniversalTvReceiverCard(
                serverStatus = serverStatus,
                tvCastPayload = tvCastPayload,
                tvQrBitmap = uiState.tvQrBitmap,
                onStartReceiver = { viewModel.ensureUniversalReceiverStarted() },
                onStopReceiver = { viewModel.stopUniversalServer() }
            )
        }

        // Manual TV / Device IP Connect
        item {
            PrecisionCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(text = "Direct Connect by TV / Device IP", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = uiState.manualIpInput,
                            onValueChange = { viewModel.updateManualIpInput(it) },
                            label = { Text("e.g. 192.168.1.45") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cast_manual_ip_input")
                        )
                        FilledTonalButton(
                            onClick = { viewModel.addManualIpDevice() },
                            enabled = !uiState.isPushingToTv,
                            modifier = Modifier.testTag("cast_manual_ip_add")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Probe")
                        }
                    }
                }
            }
        }

        // Discovered Receivers (DLNA, Roku, DIAL, Google Cast, AirPlay, Fire TV, MediaRouter)
        item {
            SectionHeader(
                title = "Detected TVs & Devices (${devices.size})",
                subtitle = "DLNA • Roku • Google Cast • AirPlay • Fire TV • MediaRouter",
                trailing = {
                    IconButton(
                        onClick = { viewModel.scanAllCastDevices() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("cast_scan_devices")
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Refresh, contentDescription = "Scan for TVs and devices")
                        }
                    }
                }
            )
        }

        if (devices.isEmpty()) {
            item {
                PrecisionCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tv,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(text = "Scanning network or use Universal Receiver above", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Even if your TV blocks discovery, opening ${serverStatus.tvReceiverUrl.ifBlank { "the TV Receiver URL" }} in the TV's browser works instantly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(devices, key = { it.id }) { device ->
                DiscoveredCastDeviceRow(
                    device = device,
                    isBusy = uiState.isPushingToTv,
                    onActionClick = {
                        viewModel.castToDevice(device) { openSystemCastSettings(context) }
                    }
                )
            }
        }
    }
}

private fun openSystemCastSettings(context: Context) {
    val intents = listOf(
        Intent("android.settings.CAST_SETTINGS"),
        Intent("android.settings.WIFI_DISPLAY_SETTINGS"),
        Intent(Settings.ACTION_DISPLAY_SETTINGS)
    )
    for (intent in intents) {
        val started = runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (started) return
    }
    Toast.makeText(context, "Open Settings > Connected devices > Cast", Toast.LENGTH_LONG).show()
}

internal fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}
