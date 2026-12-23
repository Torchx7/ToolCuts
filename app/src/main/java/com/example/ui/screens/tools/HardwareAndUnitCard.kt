package com.example.ui.screens.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.PrecisionCard
import com.example.ui.viewmodel.ToolsUiState
import com.example.ui.viewmodel.ToolsViewModel
import com.example.ui.viewmodel.UnitCategory

@Composable
fun HardwareAndUnitCard(
    uiState: ToolsUiState,
    viewModel: ToolsViewModel
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Unit & Bandwidth Converter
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
