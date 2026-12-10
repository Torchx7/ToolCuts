package com.example.ui.screens.tools

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.formatBytes
import com.example.ui.components.PrecisionCard
import com.example.ui.screens.copyToClipboard
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.ToolsLabUiState
import com.example.ui.viewmodel.ToolsLabViewModel
import com.example.ui.viewmodel.ToolsUiState
import com.example.ui.viewmodel.ToolsViewModel
import java.util.Locale

@Composable
fun SecurityTimerCard(
    toolsState: ToolsUiState,
    toolsViewModel: ToolsViewModel,
    labState: ToolsLabUiState,
    labViewModel: ToolsLabViewModel
) {
    val context = LocalContext.current
    val hashFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { labViewModel.computeFileChecksum(it) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 1. Cryptographic Password Generator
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(text = "Password Generator", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "${labState.passwordEntropyBits}-bit entropy",
                        style = MaterialTheme.typography.labelSmall,
                        color = SignalGreen
                    )
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = labState.generatedPassword,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Row {
                            IconButton(
                                onClick = { labViewModel.regeneratePassword() },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("tools_pw_regen")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Regenerate password")
                            }
                            IconButton(
                                onClick = { copyToClipboard(context, "Password", labState.generatedPassword) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("tools_pw_copy")
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy password")
                            }
                        }
                    }
                }

                Text(text = "Length: ${labState.passwordLength}", style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = labState.passwordLength.toFloat(),
                    onValueChange = { labViewModel.updatePasswordOptions(length = it.toInt()) },
                    valueRange = 8f..48f
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = labState.useUpper,
                            onClick = { labViewModel.updatePasswordOptions(upper = !labState.useUpper) },
                            label = { Text("A-Z") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = labState.useLower,
                            onClick = { labViewModel.updatePasswordOptions(lower = !labState.useLower) },
                            label = { Text("a-z") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = labState.useDigits,
                            onClick = { labViewModel.updatePasswordOptions(digits = !labState.useDigits) },
                            label = { Text("0-9") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = labState.useSymbols,
                            onClick = { labViewModel.updatePasswordOptions(symbols = !labState.useSymbols) },
                            label = { Text("!@#") }
                        )
                    }
                }
            }
        }

        // 2. File Checksum (SHA-256 / MD5)
        PrecisionCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(text = "File SHA-256 / MD5 Checksum", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Verify APK, ZIP, or ISO integrity against an expected hash.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Button(
                    onClick = { hashFilePicker.launch(arrayOf("*/*")) },
                    enabled = !labState.isHashingFile,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tools_hash_pick_file")
                ) {
                    if (labState.isHashingFile) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Computing Hashes...")
                    } else {
                        Icon(Icons.Filled.AttachFile, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Select File to Hash")
                    }
                }

                labState.fileHashResult?.let { res ->
                    Text(
                        text = "${res.fileName} (${formatBytes(res.sizeBytes)})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(text = "SHA-256: ${res.sha256}", style = MaterialTheme.typography.labelSmall)
                    Text(text = "MD5: ${res.md5}", style = MaterialTheme.typography.labelSmall)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { copyToClipboard(context, "SHA-256", res.sha256) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Copy SHA-256")
                        }
                        OutlinedButton(
                            onClick = { copyToClipboard(context, "MD5", res.md5) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Copy MD5")
                        }
                    }

                    OutlinedTextField(
                        value = labState.expectedHashInput,
                        onValueChange = { labViewModel.updateExpectedHash(it) },
                        label = { Text("Paste expected SHA-256 or MD5 to verify") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    val expected = labState.expectedHashInput.trim().lowercase()
                    if (expected.isNotEmpty()) {
                        val matches = expected == res.sha256.lowercase() || expected == res.md5.lowercase()
                        Text(
                            text = if (matches) "MATCH VERIFIED" else "HASH MISMATCH",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (matches) SignalGreen else MaterialTheme.colorScheme.error
                        )
                    }
                }

                labState.hashError?.let {
                    Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        // 3. Precision Stopwatch & Laps
        PrecisionCard {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(text = "Precision Stopwatch", style = MaterialTheme.typography.titleMedium)
                }

                Text(
                    text = formatStopwatch(toolsState.stopwatchElapsedMs),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { toolsViewModel.toggleStopwatch() },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tools_stopwatch_toggle")
                    ) {
                        Icon(if (toolsState.stopwatchRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (toolsState.stopwatchRunning) "Pause" else "Start")
                    }
                    FilledTonalButton(
                        onClick = { toolsViewModel.lapStopwatch() },
                        enabled = toolsState.stopwatchRunning,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Lap")
                    }
                    OutlinedButton(
                        onClick = { toolsViewModel.resetStopwatch() },
                        modifier = Modifier.testTag("tools_stopwatch_reset")
                    ) {
                        Icon(Icons.Filled.Replay, contentDescription = "Reset stopwatch")
                    }
                }

                if (toolsState.stopwatchLaps.isNotEmpty()) {
                    toolsState.stopwatchLaps.forEachIndexed { idx, lapMs ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Lap ${toolsState.stopwatchLaps.size - idx}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(text = formatStopwatch(lapMs), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

private fun formatStopwatch(ms: Long): String {
    val minutes = (ms / 60_000L)
    val seconds = (ms / 1_000L) % 60L
    val centis = (ms % 1_000L) / 10L
    return String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, centis)
}
