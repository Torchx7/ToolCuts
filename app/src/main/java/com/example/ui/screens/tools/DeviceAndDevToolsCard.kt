package com.example.ui.screens.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.formatBytes
import com.example.ui.components.PrecisionCard
import com.example.ui.screens.copyToClipboard
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.ToolsLabUiState
import com.example.ui.viewmodel.ToolsLabViewModel
import java.util.Locale

@Composable
fun DeviceAndDevToolsCard(
    labState: ToolsLabUiState,
    labViewModel: ToolsLabViewModel
) {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 1. Device & Battery Inspector
        PrecisionCard(accentBorder = true) {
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
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.PhoneAndroid, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Device & Battery Inspector", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = labState.deviceSnapshot?.manufacturerModel ?: "Loading...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = { labViewModel.refreshDeviceSnapshot() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("tools_device_refresh")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh device info")
                    }
                }

                labState.deviceSnapshot?.let { snap ->
                    // Battery bar
                    val battFrac = (snap.batteryPercent.coerceAtLeast(0)) / 100f
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.BatteryChargingFull, contentDescription = null, tint = SignalGreen, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Battery: ${if (snap.batteryPercent >= 0) "${snap.batteryPercent}%" else "—"} (${snap.batteryStatus})",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        Text(
                            text = buildString {
                                snap.batteryTempC?.let { append(String.format(Locale.US, "%.1f°C", it)) }
                                snap.batteryVoltageMv?.let {
                                    if (isNotEmpty()) append(" • ")
                                    append("${it}mV")
                                }
                            }.ifBlank { snap.batteryHealth },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LinearProgressIndicator(
                        progress = { battFrac },
                        modifier = Modifier.fillMaxWidth(),
                        color = if (snap.batteryPercent in 1..20) MaterialTheme.colorScheme.error else SignalGreen
                    )

                    // RAM bar
                    if (snap.ramTotalBytes > 0) {
                        val ramFrac = (snap.ramUsedBytes.toFloat() / snap.ramTotalBytes.toFloat()).coerceIn(0f, 1f)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Memory (RAM)", style = MaterialTheme.typography.labelMedium)
                            Text(
                                "${formatBytes(snap.ramUsedBytes)} / ${formatBytes(snap.ramTotalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LinearProgressIndicator(progress = { ramFrac }, modifier = Modifier.fillMaxWidth())
                    }

                    // Storage bar
                    if (snap.storageTotalBytes > 0) {
                        val used = (snap.storageTotalBytes - snap.storageFreeBytes).coerceAtLeast(0L)
                        val storeFrac = (used.toFloat() / snap.storageTotalBytes.toFloat()).coerceIn(0f, 1f)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Internal Storage", style = MaterialTheme.typography.labelMedium)
                            Text(
                                "${formatBytes(snap.storageFreeBytes)} free of ${formatBytes(snap.storageTotalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LinearProgressIndicator(progress = { storeFrac }, modifier = Modifier.fillMaxWidth())
                    }

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            InfoLine("Android", "${snap.androidVersion} (API ${snap.sdkInt})")
                            InfoLine("CPU ABI", snap.abi)
                            InfoLine("Display", "${snap.screenResolution} @ ${snap.densityDpi} dpi")
                            InfoLine("Battery Health", snap.batteryHealth)
                        }
                    }
                }
            }
        }

        // 2. IPv4 CIDR Subnet Calculator
        PrecisionCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lan, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("CIDR / Subnet Calculator", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Network range, mask, broadcast & host count",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = labState.subnetInput,
                        onValueChange = { labViewModel.updateSubnetInput(it) },
                        label = { Text("IPv4 / CIDR") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tools_subnet_input")
                    )
                    FilledTonalButton(
                        onClick = { labViewModel.calculateSubnet() },
                        modifier = Modifier.testTag("tools_subnet_calc")
                    ) {
                        Text("Calc")
                    }
                }
                labState.subnetError?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                labState.subnetResult?.let { info ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            InfoLine("Network", info.networkAddress)
                            InfoLine("Broadcast", info.broadcastAddress)
                            InfoLine("Subnet Mask", info.subnetMask)
                            InfoLine("Wildcard", info.wildcardMask)
                            InfoLine("Host Range", "${info.firstUsableHost} – ${info.lastUsableHost}")
                            InfoLine("Usable Hosts", "${info.usableHosts} (of ${info.totalAddresses})")
                            InfoLine("Type", "${info.ipClass} • ${if (info.isPrivate) "Private" else "Public"}")
                        }
                    }
                }
            }
        }

        // 3. Base64 & URL Encoder / Decoder
        PrecisionCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Base64 & URL Codec", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Encode or decode tokens, links & text offline",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedTextField(
                    value = labState.codecInput,
                    onValueChange = { labViewModel.updateCodecInput(it) },
                    label = { Text("Input text") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tools_codec_input")
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(onClick = { labViewModel.runBase64Encode() }, modifier = Modifier.weight(1f)) {
                        Text("B64 Enc", maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(onClick = { labViewModel.runBase64Decode() }, modifier = Modifier.weight(1f)) {
                        Text("B64 Dec", maxLines = 1, softWrap = false)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(onClick = { labViewModel.runUrlEncode() }, modifier = Modifier.weight(1f)) {
                        Text("URL Enc", maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(onClick = { labViewModel.runUrlDecode() }, modifier = Modifier.weight(1f)) {
                        Text("URL Dec", maxLines = 1, softWrap = false)
                    }
                }
                labState.codecError?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                if (labState.codecOutput.isNotEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = labState.codecOutput,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { labViewModel.swapCodecOutput() },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Use as Input", maxLines = 1, softWrap = false)
                                }
                                Button(
                                    onClick = { copyToClipboard(context, "Codec Output", labState.codecOutput) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. JSON Formatter & Validator
        PrecisionCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.DataObject, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("JSON Formatter & Validator", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Validate, pretty-print, or minify API payloads",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedTextField(
                    value = labState.jsonInput,
                    onValueChange = { labViewModel.updateJsonInput(it) },
                    label = { Text("JSON payload") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tools_json_input")
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { labViewModel.formatJsonPretty() },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tools_json_pretty")
                    ) {
                        Text("Format")
                    }
                    OutlinedButton(
                        onClick = { labViewModel.minifyJson() },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tools_json_minify")
                    ) {
                        Text("Minify")
                    }
                }
                labState.jsonResult.error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                if (labState.jsonResult.formatted.isNotEmpty()) {
                    Text(
                        text = labState.jsonResult.summary,
                        style = MaterialTheme.typography.labelSmall,
                        color = SignalGreen
                    )
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = labState.jsonResult.formatted,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                            )
                            OutlinedButton(
                                onClick = { copyToClipboard(context, "JSON", labState.jsonResult.formatted) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy Formatted JSON")
                            }
                        }
                    }
                }
            }
        }

        // 5. Color Picker & WCAG Contrast Checker
        PrecisionCard {
            val cr = labState.colorResult
            val previewColor = Color(labState.colorR, labState.colorG, labState.colorB)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Color & WCAG Contrast Checker", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Preview hex/RGB colors and accessibility ratios",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(previewColor)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "White Text (${String.format(Locale.US, "%.2f", cr.contrastOnWhite)}:1)",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Black Text (${String.format(Locale.US, "%.2f", cr.contrastOnBlack)}:1)",
                            color = Color.Black,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = labState.colorHexInput,
                        onValueChange = { labViewModel.updateColorHexInput(it) },
                        label = { Text("Hex") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tools_color_hex")
                    )
                    FilledTonalButton(onClick = { copyToClipboard(context, "Hex Color", cr.hex) }) {
                        Text("Copy Hex")
                    }
                }

                RgbSlider("R", labState.colorR, Color(0xFFEF4444)) { labViewModel.updateColorRgb(it, labState.colorG, labState.colorB) }
                RgbSlider("G", labState.colorG, Color(0xFF22C55E)) { labViewModel.updateColorRgb(labState.colorR, it, labState.colorB) }
                RgbSlider("B", labState.colorB, Color(0xFF3B82F6)) { labViewModel.updateColorRgb(labState.colorR, labState.colorG, it) }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ContrastBadge("On White", cr.whitePassesAA, cr.whitePassesAAA, Modifier.weight(1f))
                    ContrastBadge("On Black", cr.blackPassesAA, cr.blackPassesAAA, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RgbSlider(label: String, value: Int, tint: Color, onChange: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint, modifier = Modifier.width(16.dp))
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            valueRange = 0f..255f,
            modifier = Modifier.weight(1f)
        )
        Text(
            value.toString(),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier.width(30.dp)
        )
    }
}

@Composable
private fun ContrastBadge(label: String, aa: Boolean, aaa: Boolean, modifier: Modifier = Modifier) {
    val grade = when {
        aaa -> "AAA Pass"
        aa -> "AA Pass"
        else -> "Low Contrast"
    }
    val tint = if (aa) SignalGreen else MaterialTheme.colorScheme.error
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(grade, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = tint)
        }
    }
}
