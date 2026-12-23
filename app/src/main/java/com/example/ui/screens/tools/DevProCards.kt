package com.example.ui.screens.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.LockPerson
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.core.BitwiseOp
import com.example.core.IdFormat
import com.example.ui.components.PrecisionCard
import com.example.ui.screens.copyToClipboard
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.UltraSuiteUiState
import com.example.ui.viewmodel.UltraSuiteViewModel

@Composable
fun DevProCards(
    state: UltraSuiteUiState,
    viewModel: UltraSuiteViewModel
) {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 1. Cron Expression Explainer & Next Runs
        PrecisionCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Cron Explainer & Next Runs", style = MaterialTheme.typography.titleMedium)
                        Text("5-field schedules (min hour dom mon dow)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                OutlinedTextField(
                    value = state.cronInput,
                    onValueChange = { viewModel.updateCronInput(it) },
                    label = { Text("Cron expression") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().testTag("cron_input")
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(
                        listOf(
                            "*/15 * * * *" to "Every 15m",
                            "0 9 * * MON-FRI" to "Weekdays 9am",
                            "30 23 * * SUN" to "Sun 23:30",
                            "0 0 1 * *" to "Monthly"
                        )
                    ) { (expr, label) ->
                        FilterChip(
                            selected = state.cronInput.trim() == expr,
                            onClick = { viewModel.updateCronInput(expr) },
                            label = { Text(label) }
                        )
                    }
                }
                if (state.cronResult.error != null) {
                    Text(state.cronResult.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                } else {
                    Text(
                        text = state.cronResult.explanation,
                        style = MaterialTheme.typography.labelLarge,
                        color = SignalGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        state.cronResult.nextRunsUtc.forEachIndexed { idx, utc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("#${idx + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(utc, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }

        // 2. UUID / ULID / NanoID Generator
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
                        Icon(Icons.Filled.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("UUID / ULID / NanoID", style = MaterialTheme.typography.titleMedium)
                    }
                    IconButton(
                        onClick = { copyToClipboard(context, "Generated IDs", state.generatedIds.joinToString("\n")) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("ids_copy_all")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy all generated IDs")
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(IdFormat.entries) { fmt ->
                        FilterChip(
                            selected = state.idFormat == fmt,
                            onClick = { viewModel.setIdFormat(fmt) },
                            label = { Text(fmt.label) },
                            modifier = Modifier.testTag("id_fmt_${fmt.name.lowercase()}")
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(1, 5, 10).forEach { n ->
                        FilterChip(selected = state.idCount == n, onClick = { viewModel.setIdCount(n) }, label = { Text("×$n") })
                    }
                    FilterChip(
                        selected = state.idUppercase,
                        onClick = { viewModel.toggleIdUppercase() },
                        label = { Text("ABC") }
                    )
                    if (state.idFormat == IdFormat.UUID_V4) {
                        FilterChip(
                            selected = state.idStripDashes,
                            onClick = { viewModel.toggleIdStripDashes() },
                            label = { Text("No -") }
                        )
                    }
                }
                Button(
                    onClick = { viewModel.regenerateIds() },
                    modifier = Modifier.fillMaxWidth().testTag("ids_generate_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Generate ${state.idCount} ${state.idFormat.label}")
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        state.generatedIds.forEach { id ->
                            Text(
                                text = id,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 3. Chmod Permission Calculator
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
                        Icon(Icons.Filled.LockPerson, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Chmod Calculator", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = state.chmodState.symbolicString,
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = state.chmodOctalInput,
                        onValueChange = { viewModel.updateChmodOctalInput(it) },
                        label = { Text("Octal (e.g. 755)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("chmod_octal_input")
                    )
                    FilledTonalButton(
                        onClick = { copyToClipboard(context, "chmod command", state.chmodState.commandExample) },
                        modifier = Modifier.testTag("chmod_copy_cmd")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy")
                    }
                }
                state.chmodError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("644", "755", "600", "700", "444", "777")) { preset ->
                        FilterChip(
                            selected = state.chmodState.octalString == preset,
                            onClick = { viewModel.updateChmodOctalInput(preset) },
                            label = { Text(preset) }
                        )
                    }
                }
                // Permission Matrix
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    ChmodColumn("Owner", state.chmodState.ownerRead, state.chmodState.ownerWrite, state.chmodState.ownerExec,
                        { viewModel.updateChmodState { s -> s.copy(ownerRead = it) } },
                        { viewModel.updateChmodState { s -> s.copy(ownerWrite = it) } },
                        { viewModel.updateChmodState { s -> s.copy(ownerExec = it) } })
                    ChmodColumn("Group", state.chmodState.groupRead, state.chmodState.groupWrite, state.chmodState.groupExec,
                        { viewModel.updateChmodState { s -> s.copy(groupRead = it) } },
                        { viewModel.updateChmodState { s -> s.copy(groupWrite = it) } },
                        { viewModel.updateChmodState { s -> s.copy(groupExec = it) } })
                    ChmodColumn("Other", state.chmodState.otherRead, state.chmodState.otherWrite, state.chmodState.otherExec,
                        { viewModel.updateChmodState { s -> s.copy(otherRead = it) } },
                        { viewModel.updateChmodState { s -> s.copy(otherWrite = it) } },
                        { viewModel.updateChmodState { s -> s.copy(otherExec = it) } })
                }
                Text(
                    text = state.chmodState.commandExample,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = SignalGreen
                )
            }
        }

        // 4. Number Base Converter & Bitwise Lab
        PrecisionCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Calculate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Base Converter & Bitwise Lab", style = MaterialTheme.typography.titleMedium)
                        Text("Bin / Oct / Dec / Hex + 64-bit bitwise ops", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(2 to "BIN", 8 to "OCT", 10 to "DEC", 16 to "HEX").forEach { (radix, label) ->
                        FilterChip(
                            selected = state.baseInputRadix == radix,
                            onClick = { viewModel.updateBaseInput(state.baseInput, radix) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("base_radix_${label.lowercase()}")
                        )
                    }
                }
                OutlinedTextField(
                    value = state.baseInput,
                    onValueChange = { viewModel.updateBaseInput(it) },
                    label = { Text("Value (base ${state.baseInputRadix})") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().testTag("base_value_input")
                )
                if (state.baseResult.error != null) {
                    Text(state.baseResult.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("HEX: ${state.baseResult.hex}", style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace)
                            Text("DEC: ${state.baseResult.dec}", style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace)
                            Text("OCT: ${state.baseResult.oct}", style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace)
                            Text("BIN: ${state.baseResult.binGrouped}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.bitAInput,
                        onValueChange = { viewModel.updateBitwiseOperands(a = it) },
                        label = { Text("A (dec)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    if (state.bitOp != BitwiseOp.NOT_A) {
                        OutlinedTextField(
                            value = state.bitBInput,
                            onValueChange = { viewModel.updateBitwiseOperands(b = it) },
                            label = { Text("B (dec)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(BitwiseOp.entries) { op ->
                        FilterChip(
                            selected = state.bitOp == op,
                            onClick = { viewModel.updateBitwiseOperands(op = op) },
                            label = { Text("${op.label} (${op.symbol})") }
                        )
                    }
                }
                Text(
                    text = state.bitResult.error ?: "Result: ${state.bitResult.dec}  (0x${state.bitResult.hex}  •  ${state.bitResult.binGrouped})",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = if (state.bitResult.error != null) MaterialTheme.colorScheme.error else SignalGreen
                )
            }
        }
    }
}

@Composable
private fun ChmodColumn(
    title: String,
    r: Boolean,
    w: Boolean,
    x: Boolean,
    onR: (Boolean) -> Unit,
    onW: (Boolean) -> Unit,
    onX: (Boolean) -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = r, onCheckedChange = onR)
            Text("R", style = MaterialTheme.typography.labelMedium)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = w, onCheckedChange = onW)
            Text("W", style = MaterialTheme.typography.labelMedium)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = x, onCheckedChange = onX)
            Text("X", style = MaterialTheme.typography.labelMedium)
        }
    }
}
