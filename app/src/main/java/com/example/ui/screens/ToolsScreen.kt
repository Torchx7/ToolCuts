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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.SectionHeader
import com.example.ui.screens.tools.AudioToolsCard
import com.example.ui.screens.tools.CompassGpsCard
import com.example.ui.screens.tools.DevProCards
import com.example.ui.screens.tools.DevProductivityCards
import com.example.ui.screens.tools.DeviceAndDevToolsCard
import com.example.ui.screens.tools.ExifAndNfcCards
import com.example.ui.screens.tools.FieldToolsCard
import com.example.ui.screens.tools.HardwareAndUnitCard
import com.example.ui.screens.tools.MediaEverydayCards
import com.example.ui.screens.tools.NetSecurityProCards
import com.example.ui.screens.tools.NetworkDiagnosticCard
import com.example.ui.screens.tools.NetworkPlusToolsCard
import com.example.ui.screens.tools.OcrAndPdfToolsCard
import com.example.ui.screens.tools.PortMusicPdfFunCards
import com.example.ui.screens.tools.RegexAndMarkdownCards
import com.example.ui.screens.tools.SecurityTimerCard
import com.example.ui.screens.tools.SensorsRulerCards
import com.example.ui.screens.tools.SpeedTestCard
import com.example.ui.screens.tools.WifiAnalyzerCard
import com.example.ui.viewmodel.ProSuiteViewModel
import com.example.ui.viewmodel.ToolCategoryFilter
import com.example.ui.viewmodel.ToolsLabViewModel
import com.example.ui.viewmodel.ToolsViewModel
import com.example.ui.viewmodel.UltraSuiteViewModel

@Composable
fun ToolsScreen(
    viewModel: ToolsViewModel,
    labViewModel: ToolsLabViewModel,
    proSuiteViewModel: ProSuiteViewModel,
    ultraSuiteViewModel: UltraSuiteViewModel,
    onTranslateText: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val labState by labViewModel.uiState.collectAsStateWithLifecycle()
    val proState by proSuiteViewModel.uiState.collectAsStateWithLifecycle()
    val ultraState by ultraSuiteViewModel.uiState.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        viewModel.startMotionSensors()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.startMotionSensors()
                Lifecycle.Event.ON_PAUSE -> viewModel.stopMotionSensors()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopMotionSensors()
        }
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
                subtitle = "49 Tools: Speed, Wi-Fi, Sensors, Video, Audio, JWT/SSL/TOTP, HTTP, Cron, IDs, Chmod, Ports, Tuner, PDF & Dice"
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

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.FIELD_TOOLS) {
            item {
                FieldToolsCard(
                    uiState = uiState,
                    viewModel = viewModel
                )
            }
        }

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.GPS_UNITS) {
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

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.GPS_UNITS) {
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

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.SENSORS_FIELD) {
            item {
                SensorsRulerCards(
                    state = proState,
                    viewModel = proSuiteViewModel
                )
            }
        }

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.MEDIA_EVERYDAY) {
            item {
                MediaEverydayCards(
                    state = proState,
                    viewModel = proSuiteViewModel
                )
            }
        }

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.NET_SECURITY) {
            item {
                NetSecurityProCards(
                    state = proState,
                    viewModel = proSuiteViewModel
                )
            }
        }

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.DEV_PRODUCTIVITY) {
            item {
                DevProductivityCards(
                    state = proState,
                    viewModel = proSuiteViewModel
                )
            }
        }

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.DEV_PRO || filter == ToolCategoryFilter.DEVICE_DEV) {
            item {
                DevProCards(
                    state = ultraState,
                    viewModel = ultraSuiteViewModel
                )
            }
        }

        if (filter == ToolCategoryFilter.ALL || filter == ToolCategoryFilter.PORTS_MUSIC_FUN || filter == ToolCategoryFilter.NETWORK) {
            item {
                PortMusicPdfFunCards(
                    state = ultraState,
                    viewModel = ultraSuiteViewModel
                )
            }
        }
    }
}
