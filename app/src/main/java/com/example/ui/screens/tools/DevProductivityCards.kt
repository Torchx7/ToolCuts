package com.example.ui.screens.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.DevProductivityUtils
import com.example.core.DiffLineKind
import com.example.ui.components.PrecisionCard
import com.example.ui.screens.copyToClipboard
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.PomodoroPhase
import com.example.ui.viewmodel.ProSuiteUiState
import com.example.ui.viewmodel.ProSuiteViewModel

@Composable
fun DevProductivityCards(
    state: ProSuiteUiState,
    viewModel: ProSuiteViewModel
) {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 13. Unix Timestamp & Timezone Converter
        PrecisionCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Unix Timestamp & World Clocks", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = state.nowEpochSec.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = state.epochInput,
                        onValueChange = { viewModel.updateEpochInput(it) },
                        label = { Text("Epoch (sec or ms)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("epoch_input")
                    )
                    FilledTonalButton(onClick = { viewModel.setEpochToNow() }, modifier = Modifier.testTag("epoch_now_button")) {
                        Text("Now")
                    }
                }
                if (state.epochError != null) {
                    Text(state.epochError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                } else {
                    Text("UTC: ${state.epochUtcResult}", style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace)
                    Text("Local: ${state.epochLocalResult}", style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace)
                }
                OutlinedTextField(
                    value = state.isoInput,
                    onValueChange = { viewModel.updateIsoInput(it) },
                    label = { Text("Date → Epoch (YYYY-MM-DD HH:MM:SS)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (state.isoEpochResult.isNotEmpty()) {
                    Text(state.isoEpochResult, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.worldClocks.forEach { wc ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${wc.city} (${wc.offsetLabel})", style = MaterialTheme.typography.labelSmall)
                            Text(wc.timeText, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // 14. Text Diff Checker
        PrecisionCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Compare, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Text Diff Checker", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "+${state.diffReport.addedCount} / -${state.diffReport.removedCount}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedTextField(
                    value = state.diffLeft,
                    onValueChange = { viewModel.updateDiffLeft(it) },
                    label = { Text("Original") },
                    minLines = 2,
                    maxLines = 5,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().testTag("diff_left_input")
                )
                OutlinedTextField(
                    value = state.diffRight,
                    onValueChange = { viewModel.updateDiffRight(it) },
                    label = { Text("Modified") },
                    minLines = 2,
                    maxLines = 5,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().testTag("diff_right_input")
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    state.diffReport.lines.take(40).forEach { line ->
                        val bg = when (line.kind) {
                            DiffLineKind.ADDED -> SignalGreen.copy(alpha = 0.16f)
                            DiffLineKind.REMOVED -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                            DiffLineKind.SAME -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                        }
                        val prefix = when (line.kind) {
                            DiffLineKind.ADDED -> "+ "
                            DiffLineKind.REMOVED -> "- "
                            DiffLineKind.SAME -> "  "
                        }
                        Text(
                            text = prefix + line.text,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(bg)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        // 15. CSV <-> JSON Converter
        PrecisionCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.TableChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("CSV ↔ JSON Converter", style = MaterialTheme.typography.titleMedium)
                    }
                    IconButton(
                        onClick = { copyToClipboard(context, "Converted Data", state.csvJsonOutput) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy output")
                    }
                }
                OutlinedTextField(
                    value = state.csvJsonInput,
                    onValueChange = { viewModel.updateCsvJsonInput(it) },
                    label = { Text("Paste CSV or JSON array") },
                    minLines = 3,
                    maxLines = 6,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().testTag("csv_json_input")
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.convertCsvToJson() },
                        modifier = Modifier.weight(1f).testTag("csv_to_json_button")
                    ) { Text("CSV → JSON") }
                    FilledTonalButton(
                        onClick = { viewModel.convertJsonToCsv() },
                        modifier = Modifier.weight(1f).testTag("json_to_csv_button")
                    ) { Text("JSON → CSV") }
                }
                state.csvJsonError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                if (state.csvPreview.headers.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = state.csvPreview.headers.joinToString("  |  "),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        state.csvPreview.rows.take(5).forEach { r ->
                            Text(
                                text = r.joinToString("  |  "),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (state.csvJsonOutput.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Text(
                            text = state.csvJsonOutput.take(900),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        // 16. Pomodoro & Interval Timer
        val totalPhaseSec = when (state.pomoPhase) {
            PomodoroPhase.FOCUS -> state.pomoFocusMin * 60
            PomodoroPhase.SHORT_BREAK -> state.pomoShortBreakMin * 60
            PomodoroPhase.LONG_BREAK -> state.pomoLongBreakMin * 60
        }.coerceAtLeast(1)

        PrecisionCard(accentBorder = state.pomoRunning) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Pomodoro & Interval Timer", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "${state.pomoPhase.label} • #${state.pomoCompletedRounds + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (state.pomoPhase == PomodoroPhase.FOCUS) MaterialTheme.colorScheme.primary else SignalGreen,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = DevProductivityUtils.formatCountdown(state.pomoRemainingSec),
                    style = MaterialTheme.typography.displaySmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                LinearProgressIndicator(
                    progress = { (state.pomoRemainingSec.toFloat() / totalPhaseSec).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = state.pomoFocusMin == 25,
                        onClick = { viewModel.applyPomodoroPreset(25, 5, 15, 4) },
                        label = { Text("25/5 Classic") }
                    )
                    FilterChip(
                        selected = state.pomoFocusMin == 50,
                        onClick = { viewModel.applyPomodoroPreset(50, 10, 20, 3) },
                        label = { Text("50/10 Deep") }
                    )
                    FilterChip(
                        selected = state.pomoFocusMin == 1,
                        onClick = { viewModel.applyPomodoroPreset(1, 1, 2, 6) },
                        label = { Text("1/1 HIIT") }
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.togglePomodoro() },
                        modifier = Modifier.weight(1f).testTag("pomo_toggle")
                    ) {
                        Icon(if (state.pomoRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (state.pomoRunning) "Pause" else "Start")
                    }
                    OutlinedButton(onClick = { viewModel.skipPomodoroPhase() }, modifier = Modifier.testTag("pomo_skip")) {
                        Icon(Icons.Filled.SkipNext, contentDescription = "Skip phase")
                    }
                    OutlinedButton(onClick = { viewModel.resetPomodoro() }, modifier = Modifier.testTag("pomo_reset")) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Reset timer")
                    }
                }
            }
        }
    }
}
