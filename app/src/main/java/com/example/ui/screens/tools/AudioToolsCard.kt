package com.example.ui.screens.tools

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ui.components.PrecisionCard
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.ToolsUiState
import com.example.ui.viewmodel.ToolsViewModel
import java.util.Locale

@Composable
fun AudioToolsCard(
    uiState: ToolsUiState,
    viewModel: ToolsViewModel
) {
    val context = LocalContext.current
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.startDecibelMeter()
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 1. Live Sound Decibel (dB) Meter
        PrecisionCard(accentBorder = uiState.isDbMeterRunning) {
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
                        Icon(Icons.Filled.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(text = "Sound Decibel (dB) Meter", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = String.format(Locale.US, "%.1f dB", uiState.currentDb),
                        style = MaterialTheme.typography.titleLarge,
                        color = when {
                            uiState.currentDb >= 85f -> CrimsonPrimary
                            uiState.currentDb >= 65f -> EmberOrange
                            else -> SignalGreen
                        }
                    )
                }

                val progress = ((uiState.currentDb - 15f) / 95f).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp),
                    color = when {
                        uiState.currentDb >= 85f -> CrimsonPrimary
                        uiState.currentDb >= 65f -> EmberOrange
                        else -> SignalGreen
                    }
                )

                val envLabel = when {
                    !uiState.isDbMeterRunning -> "Tap Start to sample ambient sound level"
                    uiState.currentDb < 40f -> "Quiet library / whisper • Peak: ${String.format(Locale.US, "%.1f dB", uiState.peakDb)}"
                    uiState.currentDb < 65f -> "Normal conversation / office • Peak: ${String.format(Locale.US, "%.1f dB", uiState.peakDb)}"
                    uiState.currentDb < 85f -> "Busy street / loud room • Peak: ${String.format(Locale.US, "%.1f dB", uiState.peakDb)}"
                    else -> "High noise level (>85 dB) • Peak: ${String.format(Locale.US, "%.1f dB", uiState.peakDb)}"
                }
                Text(
                    text = envLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                uiState.dbError?.let {
                    Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                Button(
                    onClick = {
                        if (uiState.isDbMeterRunning) {
                            viewModel.stopDecibelMeter()
                        } else {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                PackageManager.PERMISSION_GRANTED
                            if (granted) viewModel.startDecibelMeter()
                            else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    colors = if (uiState.isDbMeterRunning) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    } else ButtonDefaults.buttonColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tools_db_toggle")
                ) {
                    Icon(if (uiState.isDbMeterRunning) Icons.Filled.Stop else Icons.Filled.Mic, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (uiState.isDbMeterRunning) "Stop Meter" else "Start Decibel Meter")
                }
            }
        }

        // 2. Frequency Tone Generator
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
                        Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(text = "Frequency Tone Generator", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "${uiState.toneFrequencyHz.toInt()} Hz",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Slider(
                    value = uiState.toneFrequencyHz,
                    onValueChange = { viewModel.updateToneFrequency(it) },
                    valueRange = 100f..16000f
                )

                val presets = listOf(
                    165f to "165 Hz (Water Eject)",
                    440f to "440 Hz (A4)",
                    1000f to "1 kHz (Ref)",
                    12000f to "12 kHz (High)"
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(presets) { (hz, label) ->
                        FilterChip(
                            selected = kotlin.math.abs(uiState.toneFrequencyHz - hz) < 20f,
                            onClick = { viewModel.updateToneFrequency(hz) },
                            label = { Text(label) }
                        )
                    }
                }

                Button(
                    onClick = { viewModel.toggleToneGenerator() },
                    colors = if (uiState.isTonePlaying) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    } else ButtonDefaults.buttonColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tools_tone_toggle")
                ) {
                    Icon(if (uiState.isTonePlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (uiState.isTonePlaying) "Stop Tone" else "Play Pure Sine Tone")
                }
            }
        }
    }
}
