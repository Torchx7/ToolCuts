package com.example.ui.screens.tools

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.NfcAvailability
import com.example.core.NfcWriteType
import com.example.core.formatBytes
import com.example.ui.components.PrecisionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.ToolsLabUiState
import com.example.ui.viewmodel.ToolsLabViewModel

@Composable
fun ExifAndNfcCards(
    labState: ToolsLabUiState,
    labViewModel: ToolsLabViewModel
) {
    val context = LocalContext.current
    val exifPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            labViewModel.inspectExifImage(uri)
        }
    }

    DisposableEffect(Unit) {
        labViewModel.refreshNfcAvailability()
        onDispose {}
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // EXIF Metadata Viewer & Stripper
        PrecisionCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "EXIF Metadata Viewer & Stripper",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Inspect & remove GPS, camera, and date tags before sharing",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            exifPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !labState.exifInspecting && !labState.exifStripping,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("exif_pick_photo")
                    ) {
                        if (labState.exifInspecting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Filled.PermMedia, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pick Photo")
                    }

                    if (labState.exifResult != null) {
                        FilledTonalButton(
                            onClick = {
                                labViewModel.stripExifFromCurrent { cleaned ->
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/jpeg"
                                        putExtra(Intent.EXTRA_STREAM, cleaned.outputUri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(
                                        Intent.createChooser(shareIntent, "Share clean photo")
                                    )
                                }
                            },
                            enabled = !labState.exifStripping,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("exif_strip_share")
                        ) {
                            Icon(
                                if (labState.exifStripping) Icons.Filled.CleaningServices else Icons.Filled.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (labState.exifStripping) "Cleaning..." else "Strip & Share")
                        }
                    }
                }

                labState.exifError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                labState.exifResult?.let { info ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = if (info.hasGps) {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (info.hasGps) Icons.Filled.Warning else Icons.Filled.Shield,
                                contentDescription = null,
                                tint = if (info.hasGps) MaterialTheme.colorScheme.error else SignalGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${info.fileName} • ${formatBytes(info.sizeBytes)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        info.hasGps -> "GPS location detected — strip metadata before posting publicly."
                                        info.fields.isEmpty() -> "No embedded EXIF tags found in this image."
                                        else -> "${info.fields.size} metadata tag(s) found (no GPS coordinates)."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (info.fields.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            info.fields.forEach { field ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = field.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (field.isSensitive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = field.value,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                labState.exifStripResult?.let { cleaned ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = SignalGreen.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "Saved clean copy: ${cleaned.fileName} (${formatBytes(cleaned.sizeBytes)}) • stripped ${cleaned.removedCount} tag(s).",
                            style = MaterialTheme.typography.bodySmall,
                            color = SignalGreen,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        // NFC Tag Reader & Writer
        PrecisionCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Nfc,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "NFC Tag Reader & Writer",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Inspect tags or write URL, Text & Wi-Fi credentials",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { labViewModel.refreshNfcAvailability() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("nfc_refresh")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh NFC status")
                    }
                }

                val statusLabel = when (labState.nfcAvailability) {
                    NfcAvailability.SUPPORTED_ENABLED -> "NFC Ready"
                    NfcAvailability.SUPPORTED_DISABLED -> "NFC Off"
                    NfcAvailability.NOT_SUPPORTED -> "No NFC"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        label = statusLabel,
                        isActive = labState.nfcAvailability == NfcAvailability.SUPPORTED_ENABLED
                    )
                    if (labState.nfcAvailability == NfcAvailability.SUPPORTED_DISABLED) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS))
                                }
                            },
                            modifier = Modifier.testTag("nfc_open_settings")
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Enable NFC")
                        }
                    }
                }

                // Write payload selector
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NfcWriteType.entries.forEach { type ->
                        FilterChip(
                            selected = labState.nfcWriteType == type,
                            onClick = { labViewModel.setNfcWriteType(type) },
                            label = { Text(type.label) },
                            modifier = Modifier.testTag("nfc_type_${type.name.lowercase()}")
                        )
                    }
                }

                OutlinedTextField(
                    value = labState.nfcWritePrimary,
                    onValueChange = { labViewModel.updateNfcWritePrimary(it) },
                    label = {
                        Text(
                            when (labState.nfcWriteType) {
                                NfcWriteType.URL -> "URL to write"
                                NfcWriteType.TEXT -> "Text message"
                                NfcWriteType.WIFI -> "Wi-Fi network name (SSID)"
                            }
                        )
                    },
                    singleLine = labState.nfcWriteType != NfcWriteType.TEXT,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("nfc_primary_input")
                )

                if (labState.nfcWriteType == NfcWriteType.WIFI) {
                    OutlinedTextField(
                        value = labState.nfcWriteWifiPassword,
                        onValueChange = { labViewModel.updateNfcWriteWifiPassword(it) },
                        label = { Text("Wi-Fi password (blank for open)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("nfc_wifi_password_input")
                    )
                }

                Button(
                    onClick = { labViewModel.toggleNfcWriteArmed() },
                    enabled = labState.nfcAvailability == NfcAvailability.SUPPORTED_ENABLED,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("nfc_write_arm")
                ) {
                    Icon(Icons.Filled.Nfc, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (labState.nfcWriteArmed) {
                            "Cancel Write Mode (Tap Tag Now)"
                        } else {
                            "Arm Write Mode (${labState.nfcWriteType.label})"
                        }
                    )
                }

                labState.nfcStatusMessage?.let { msg ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = if (labState.nfcWriteArmed) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        }
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                labState.nfcLastTag?.let { tag ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Last Tag • UID: ${tag.uidHex}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "${if (tag.isWritable) "Writable" else "Read-only"} • ${tag.usedSizeBytes}/${tag.maxSizeBytes} B • ${tag.techList.joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (tag.records.isEmpty()) {
                                Text(
                                    text = "No NDEF records on this tag.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                tag.records.forEachIndexed { idx, rec ->
                                    Text(
                                        text = "#${idx + 1} [${rec.typeLabel}] ${rec.content}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
