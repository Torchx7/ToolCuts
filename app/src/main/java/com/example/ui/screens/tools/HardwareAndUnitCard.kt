package com.example.ui.screens.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.PrecisionCard
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.ToolsUiState
import com.example.ui.viewmodel.ToolsViewModel
import com.example.ui.viewmodel.TorchMode
import com.example.ui.viewmodel.UnitCategory
import java.util.Locale
import kotlin.math.abs

@Composable
fun HardwareAndUnitCard(
    uiState: ToolsUiState,
    viewModel: ToolsViewModel
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 1. Torch, Strobe & SOS
        PrecisionCard(accentBorder = uiState.torchMode != TorchMode.OFF) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.FlashlightOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(text = "Tactical Torch, Strobe & SOS", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (uiState.torchSupported) "Hardware LED flash ready" else "No camera flash LED detected",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TorchMode.entries.forEach { mode ->
                        FilterChip(
                            selected = uiState.torchMode == mode,
                            enabled = uiState.torchSupported,
                            onClick = { viewModel.setTorchMode(mode) },
                            label = { Text(mode.name) },
                            modifier = Modifier.testTag("tools_torch_${mode.name.lowercase()}")
                        )
                    }
                }

                if (uiState.torchMode == TorchMode.STROBE) {
                    Text(text = "Strobe Pulse: ${uiState.strobeIntervalMs} ms", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = uiState.strobeIntervalMs.toFloat(),
                        onValueChange = { viewModel.updateStrobeSpeed(it.toLong()) },
                        valueRange = 60f..500f
                    )
                }
            }
        }

        // 2. Spirit Bubble Level
        val isLevel = abs(uiState.rollDeg) < 1.5f && abs(uiState.pitchDeg) < 1.5f
        PrecisionCard {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Straighten, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(text = "Precision Spirit Level", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = if (isLevel) "LEVEL" else "TILTED",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isLevel) SignalGreen else MaterialTheme.colorScheme.primary
                    )
                }

                Canvas(modifier = Modifier.size(150.dp)) {
                    val radius = size.minDimension / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(color = Color(0xFF1F1F27), radius = radius, center = center)
                    drawCircle(
                        color = if (isLevel) SignalGreen else CrimsonPrimary,
                        radius = radius - 2.dp.toPx(),
                        center = center,
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                    drawCircle(
                        color = Color(0xFF525260),
                        radius = radius * 0.25f,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                    drawLine(
                        color = Color(0xFF3E3E4A),
                        start = Offset(center.x - radius, center.y),
                        end = Offset(center.x + radius, center.y),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawLine(
                        color = Color(0xFF3E3E4A),
                        start = Offset(center.x, center.y - radius),
                        end = Offset(center.x, center.y + radius),
                        strokeWidth = 1.dp.toPx()
                    )
                    val maxTravel = radius * 0.72f
                    val dx = (uiState.rollDeg / 45f).coerceIn(-1f, 1f) * maxTravel
                    val dy = (uiState.pitchDeg / 45f).coerceIn(-1f, 1f) * maxTravel
                    drawCircle(
                        color = if (isLevel) SignalGreen else CrimsonPrimary,
                        radius = 15.dp.toPx(),
                        center = Offset(center.x + dx, center.y + dy)
                    )
                }

                Text(
                    text = String.format(Locale.US, "Roll: %+.1f°   •   Pitch: %+.1f°", uiState.rollDeg, uiState.pitchDeg),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        // 3. Unit & Bandwidth Converter
        PrecisionCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(text = "Unit & Bandwidth Converter", style = MaterialTheme.typography.titleMedium)

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(UnitCategory.entries) { _, cat ->
                        FilterChip(
                            selected = uiState.unitCategory == cat,
                            onClick = { viewModel.selectUnitCategory(cat) },
                            label = { Text(cat.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = uiState.unitInputValue,
                    onValueChange = { viewModel.updateUnitInput(it) },
                    label = { Text("Value (${uiState.unitCategory.units[uiState.fromUnitIndex]})") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tools_unit_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "From: ${uiState.unitCategory.units[uiState.fromUnitIndex]}", style = MaterialTheme.typography.labelMedium)
                    IconButton(onClick = { viewModel.swapUnits() }, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Filled.SwapHoriz, contentDescription = "Swap units")
                    }
                    Text(text = "To: ${uiState.unitCategory.units[uiState.toUnitIndex]}", style = MaterialTheme.typography.labelMedium)
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(uiState.unitCategory.units) { idx, unit ->
                        FilterChip(
                            selected = uiState.fromUnitIndex == idx,
                            onClick = { viewModel.selectFromUnit(idx) },
                            label = { Text("In: $unit") }
                        )
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(uiState.unitCategory.units) { idx, unit ->
                        FilterChip(
                            selected = uiState.toUnitIndex == idx,
                            onClick = { viewModel.selectToUnit(idx) },
                            label = { Text("Out: $unit") }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = uiState.convertedOutput,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
