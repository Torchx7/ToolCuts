package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.SectionHeader
import com.example.ui.screens.tools.AudioToolsCard
import com.example.ui.screens.tools.CompassGpsCard
import com.example.ui.screens.tools.DeviceAndDevToolsCard
import com.example.ui.screens.tools.ExifAndNfcCards
import com.example.ui.screens.tools.HardwareAndUnitCard
import com.example.ui.screens.tools.NetworkDiagnosticCard
import com.example.ui.screens.tools.NetworkPlusToolsCard
import com.example.ui.screens.tools.OcrAndPdfToolsCard
import com.example.ui.screens.tools.RegexAndMarkdownCards
import com.example.ui.screens.tools.SecurityTimerCard
import com.example.ui.screens.tools.SpeedTestCard
import com.example.ui.screens.tools.WifiAnalyzerCard
import com.example.ui.viewmodel.ToolCategoryFilter
import com.example.ui.viewmodel.ToolsLabViewModel
import com.example.ui.viewmodel.ToolsViewModel

@Composable
fun ToolsScreen(
    viewModel: ToolsViewModel,
    labViewModel: ToolsLabViewModel,
    onTranslateText: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val labState by labViewModel.uiState.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        viewModel.startMotionSensors()
        onDispose { viewModel.stopMotionSensors() }
    }

    val filter = uiState.selectedCategory

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 820.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionHeader(
                title = "ToolCuts Utility Lab",
                subtitle = "Speed Test, Wi-Fi Analyzer, Diagnostics, OCR/PDF, EXIF, Audio, LAN, Regex, Markdown, NFC & Dev"
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ToolCategoryFilter.entries) { cat ->
                    FilterChip(
                        selected = filter == cat,
                        onClick = { viewModel.selectCategory(cat) },
                        label = { Text(cat.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("tools_filter_${cat.name.lowercase()}")
                    )
                }
            }
        }

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.SPEED_TEST || filter == ToolCategoryFilter.NETWORK) {
            item {
                SpeedTestCard(
                    labState = labState,
                    labViewModel = labViewModel
                )
            }
        }

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.DIAGNOSTICS || filter == ToolCategoryFilter.NETWORK) {
            item {
                NetworkDiagnosticCard(
                    labState = labState,
                    labViewModel = labViewModel
                )
            }
        }

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.OCR_PDF) {
            item {
                OcrAndPdfToolsCard(
                    labState = labState,
                    labViewModel = labViewModel,
                    onTranslateText = onTranslateText
                )
            }
        }

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.AUDIO) {
            item {
                AudioToolsCard(
                    uiState = uiState,
                    viewModel = viewModel
                )
            }
        }

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.NETWORK) {
            item {
                NetworkPlusToolsCard(
                    labState = labState,
                    labViewModel = labViewModel
                )
            }
        }

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.COMPASS_GPS) {
            item {
                CompassGpsCard(
                    uiState = uiState,
                    viewModel = viewModel
                )
            }
        }

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.SECURITY) {
            item {
                SecurityTimerCard(
                    toolsState = uiState,
                    toolsViewModel = viewModel,
                    labState = labState,
                    labViewModel = labViewModel
                )
            }
        }

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.HARDWARE) {
            item {
                HardwareAndUnitCard(
                    uiState = uiState,
                    viewModel = viewModel
                )
            }
        }

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.DEVICE_DEV) {
            item {
                DeviceAndDevToolsCard(
                    labState = labState,
                    labViewModel = labViewModel
                )
            }
        }

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.WIFI_ANALYZER || filter == ToolCategoryFilter.NETWORK) {
            item {
                WifiAnalyzerCard(
                    labState = labState,
                    labViewModel = labViewModel
                )
            }
        }

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.PRO_LAB || filter == ToolCategoryFilter.OCR_PDF) {
            item {
                ExifAndNfcCards(
                    labState = labState,
                    labViewModel = labViewModel
                )
            }
        }

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.PRO_LAB || filter == ToolCategoryFilter.DEVICE_DEV) {
            item {
                RegexAndMarkdownCards(
                    labState = labState,
                    labViewModel = labViewModel
                )
            }
        }
    }
}
