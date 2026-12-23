package com.example.ui.screens.tools

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.NetPortScannerUtils
import com.example.core.formatBytes
import com.example.ui.components.PrecisionCard
import com.example.ui.components.StatusPill
import com.example.ui.screens.copyToClipboard
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.UltraSuiteUiState
import com.example.ui.viewmodel.UltraSuiteViewModel
import java.util.Locale

@Composable
fun PortMusicPdfFunCards(
    state: UltraSuiteUiState,
    viewModel: UltraSuiteViewModel
) {
    val context = LocalContext.current

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.loadPdf(uri) }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) viewModel.startTuner() }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopMetronome()
            viewModel.stopTuner()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 5. TCP Port Scanner
        PrecisionCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lan, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("TCP Port Scanner", style = MaterialTheme.typography.titleMedium)
                        Text("Concurrent port & latency sweep (up to 64 ports)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                OutlinedTextField(
                    value = state.portHostInput,
                    onValueChange = { viewModel.updatePortScanInputs(host = it) },
                    label = { Text("Host or IP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("port_scan_host")
                )
                OutlinedTextField(
                    value = state.portSpecInput,
                    onValueChange = { viewModel.updatePortScanInputs(spec = it) },
                    label = { Text("Ports (e.g. 22,80,443 or 8000-8010)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("port_scan_spec")
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(
                        listOf(
                            "Web" to NetPortScannerUtils.PRESET_WEB,
                            "Admin" to NetPortScannerUtils.PRESET_ADMIN,
                            "DB" to NetPortScannerUtils.PRESET_DATABASE,
                            "Cast/TV" to NetPortScannerUtils.PRESET_CAST_MEDIA
                        )
                    ) { (label, ports) ->
                        FilterChip(
                            selected = state.portSpecInput == ports.joinToString(","),
                            onClick = { viewModel.applyPortPreset(ports) },
                            label = { Text(label) }
                        )
                    }
                }
                Button(
                    onClick = { viewModel.runPortScan() },
                    enabled = !state.isScanningPorts,
                    modifier = Modifier.fillMaxWidth().testTag("port_scan_button")
                ) {
                    if (state.isScanningPorts) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Icon(Icons.Filled.Lan, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (state.isScanningPorts) "Scanning..." else "Scan Ports")
                }
                state.portScanError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                state.portScanSummary?.let { summary ->
                    Text(
                        text = "${summary.resolvedIp} • ${summary.openCount}/${summary.scannedCount} open • ${summary.elapsedMs} ms",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (summary.openCount > 0) SignalGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        summary.entries.filter { it.isOpen }.forEach { e ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(SignalGreen.copy(alpha = 0.14f))
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Port ${e.port} (${e.serviceName})", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                Text("OPEN • ${e.latencyMs} ms", style = MaterialTheme.typography.labelSmall, color = SignalGreen)
                            }
                        }
                        if (summary.openCount == 0) {
                            Text("All scanned ports appear closed or filtered.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // 6. Metronome & Pitch Tuner
        PrecisionCard(accentBorder = state.metronomeRunning || state.tunerRunning) {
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
                        Icon(Icons.Filled.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Metronome & Pitch Tuner", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "${state.metronomeBpm} BPM",
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Beat dots
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (b in 1..state.metronomeBeatsPerBar) {
                        val active = state.metronomeRunning && state.metronomeCurrentBeat == b
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 6.dp)
                                .size(if (b == 1) 18.dp else 14.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        active && b == 1 -> MaterialTheme.colorScheme.primary
                                        active -> SignalGreen
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    }
                                )
                        )
                    }
                }

                Slider(
                    value = state.metronomeBpm.toFloat(),
                    onValueChange = { viewModel.updateMetronomeBpm(it.toInt()) },
                    valueRange = 40f..220f
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(2, 3, 4, 6).forEach { b ->
                        FilterChip(
                            selected = state.metronomeBeatsPerBar == b,
                            onClick = { viewModel.setMetronomeBeatsPerBar(b) },
                            label = { Text("$b/4") }
                        )
                    }
                    FilterChip(
                        selected = state.metronomeVibrate,
                        onClick = { viewModel.toggleMetronomeVibrate() },
                        label = { Text("Buzz") }
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.toggleMetronome() },
                        modifier = Modifier.weight(1f).testTag("metronome_toggle")
                    ) {
                        Icon(if (state.metronomeRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (state.metronomeRunning) "Stop" else "Start Beat")
                    }
                    FilledTonalButton(onClick = { viewModel.tapTempo() }, modifier = Modifier.testTag("metronome_tap")) {
                        Text("Tap Tempo")
                    }
                }

                // Pitch Tuner
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val reading = state.tunerReading
                        Text(
                            text = reading?.label ?: "—",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (reading?.isInTune == true) SignalGreen else MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (reading != null) {
                                String.format(Locale.US, "%.1f Hz • %+.1f ¢", reading.frequencyHz, reading.centsOff)
                            } else {
                                "Tap Listen to tune voice or instrument"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace
                        )
                        LinearProgressIndicator(
                            progress = { if (reading != null) ((reading.centsOff + 50f) / 100f).coerceIn(0f, 1f) else 0.5f },
                            modifier = Modifier.fillMaxWidth(),
                            color = if (reading?.isInTune == true) SignalGreen else MaterialTheme.colorScheme.primary
                        )
                        OutlinedButton(
                            onClick = {
                                if (state.tunerRunning) {
                                    viewModel.stopTuner()
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    if (granted) viewModel.startTuner() else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("tuner_toggle")
                        ) {
                            Icon(if (state.tunerRunning) Icons.Filled.Stop else Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (state.tunerRunning) "Stop Tuner" else "Listen & Detect Pitch")
                        }
                        state.tunerError?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }

        // 7. PDF Text Extractor & Page Reorder
        PrecisionCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("PDF Extractor & Page Reorder", style = MaterialTheme.typography.titleMedium)
                        Text("Reorder/drop pages, export PDF or run OCR text pull", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Button(
                    onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                    enabled = !state.pdfBusy,
                    modifier = Modifier.fillMaxWidth().testTag("pdf_lab_pick")
                ) {
                    if (state.pdfBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open PDF")
                }

                state.pdfDoc?.let { doc ->
                    Text(
                        text = "${doc.fileName} • ${doc.totalPages} page(s) (showing ${doc.pages.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        doc.pages.forEachIndexed { idx, p ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (p.included) 0.5f else 0.2f))
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = p.included, onCheckedChange = { viewModel.togglePdfPageIncluded(idx) })
                                if (p.thumbnail != null) {
                                    Image(
                                        bitmap = p.thumbnail.asImageBitmap(),
                                        contentDescription = p.label,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(width = 36.dp, height = 46.dp).clip(RoundedCornerShape(4.dp))
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(p.label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = { viewModel.movePdfPage(idx, -1) },
                                    enabled = idx > 0,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) { Icon(Icons.Filled.ArrowUpward, contentDescription = "Move page up") }
                                IconButton(
                                    onClick = { viewModel.movePdfPage(idx, 1) },
                                    enabled = idx < doc.pages.lastIndex,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) { Icon(Icons.Filled.ArrowDownward, contentDescription = "Move page down") }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { viewModel.extractPdfText() },
                            enabled = !state.pdfBusy,
                            modifier = Modifier.weight(1f).testTag("pdf_extract_text")
                        ) {
                            Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Extract Text")
                        }
                        Button(
                            onClick = {
                                viewModel.exportReorderedPdf { res ->
                                    val i = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/pdf"
                                        putExtra(Intent.EXTRA_STREAM, res.uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(i, "Share reordered PDF"))
                                }
                            },
                            enabled = !state.pdfBusy,
                            modifier = Modifier.weight(1f).testTag("pdf_export_reordered")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export PDF")
                        }
                    }
                }
                state.pdfError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                state.pdfExported?.let {
                    Text("Exported ${it.fileName} (${it.pageCount}p, ${formatBytes(it.sizeBytes)})", style = MaterialTheme.typography.labelSmall, color = SignalGreen)
                }
                if (state.pdfExtractedText.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Extracted Text", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                IconButton(
                                    onClick = { copyToClipboard(context, "PDF Text", state.pdfExtractedText) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) { Icon(Icons.Filled.ContentCopy, contentDescription = "Copy extracted text") }
                            }
                            Text(
                                text = state.pdfExtractedText.take(1500),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        // 8. Dice, Coin Flip & Decision Wheel
        val wheelRotation by animateFloatAsState(
            targetValue = state.wheelTargetRotationDeg,
            animationSpec = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            label = "decision_wheel_spin"
        )
        val palette = listOf(
            Color(0xFFE11D48), Color(0xFF0EA5E9), Color(0xFF10B981), Color(0xFFF59E0B),
            Color(0xFF8B5CF6), Color(0xFFEC4899), Color(0xFF14B8A6), Color(0xFFEF4444)
        )
        PrecisionCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Casino, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Dice, Coin Flip & Decision Wheel", style = MaterialTheme.typography.titleMedium)
                }

                // Dice
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(4, 6, 8, 10, 12, 20, 100)) { sides ->
                        FilterChip(
                            selected = state.diceSides == sides,
                            onClick = { viewModel.setDiceConfig(sides = sides) },
                            label = { Text("d$sides") }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(1, 2, 3, 4, 6).forEach { cnt ->
                        FilterChip(
                            selected = state.diceCount == cnt,
                            onClick = { viewModel.setDiceConfig(count = cnt) },
                            label = { Text("×$cnt") }
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.rollDice() },
                        modifier = Modifier.weight(1f).testTag("dice_roll_button")
                    ) { Text("Roll ${state.diceCount}d${state.diceSides}") }
                    FilledTonalButton(
                        onClick = { viewModel.flipCoin() },
                        modifier = Modifier.weight(1f).testTag("coin_flip_button")
                    ) { Text("Flip Coin") }
                }
                if (state.diceResults.isNotEmpty()) {
                    Text(
                        text = "Roll: ${state.diceResults.joinToString(", ")}  (Total ${state.diceResults.sum()})",
                        style = MaterialTheme.typography.labelLarge,
                        color = SignalGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (state.coinHeadsCount + state.coinTailsCount > 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            label = if (state.coinLastHeads == true) "HEADS" else "TAILS",
                            isActive = state.coinLastHeads == true
                        )
                        Text(
                            text = "H: ${state.coinHeadsCount}  •  T: ${state.coinTailsCount}",
                            style = MaterialTheme.typography.labelMedium
                        )
                        IconButton(onClick = { viewModel.resetCoinTally() }, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Reset coin tally")
                        }
                    }
                }

                // Decision Wheel
                OutlinedTextField(
                    value = state.wheelOptionsText,
                    onValueChange = { viewModel.updateWheelOptionsText(it) },
                    label = { Text("Wheel options (comma-separated)") },
                    minLines = 1,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("wheel_options_input")
                )
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.size(164.dp)) {
                        val opts = state.wheelOptions.ifEmpty { listOf("Add options") }
                        val sweep = 360f / opts.size
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val diameter = size.minDimension - 16.dp.toPx()
                        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                        rotate(degrees = wheelRotation, pivot = Offset(cx, cy)) {
                            opts.forEachIndexed { idx, _ ->
                                drawArc(
                                    color = palette[idx % palette.size],
                                    startAngle = -90f + idx * sweep,
                                    sweepAngle = sweep,
                                    useCenter = true,
                                    topLeft = topLeft,
                                    size = Size(diameter, diameter)
                                )
                            }
                        }
                        // Top pointer triangle
                        val ptr = Path().apply {
                            moveTo(cx, 18.dp.toPx())
                            lineTo(cx - 8.dp.toPx(), 2.dp.toPx())
                            lineTo(cx + 8.dp.toPx(), 2.dp.toPx())
                            close()
                        }
                        drawPath(ptr, color = Color.White)
                    }
                }
                Button(
                    onClick = { viewModel.spinWheel() },
                    enabled = state.wheelOptions.size >= 2,
                    modifier = Modifier.fillMaxWidth().testTag("wheel_spin_button")
                ) { Text("Spin Decision Wheel") }
                state.wheelWinner?.let { win ->
                    Text(
                        text = "Winner: $win",
                        style = MaterialTheme.typography.titleMedium,
                        color = SignalGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
