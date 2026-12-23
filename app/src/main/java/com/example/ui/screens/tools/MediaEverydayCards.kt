package com.example.ui.screens.tools

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.VideoFile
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.ImageOutputFormat
import com.example.core.formatBytes
import com.example.ui.components.PrecisionCard
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.ProSuiteUiState
import com.example.ui.viewmodel.ProSuiteViewModel
import java.util.Locale

@Composable
fun MediaEverydayCards(
    state: ProSuiteUiState,
    viewModel: ProSuiteViewModel
) {
    val context = LocalContext.current
    var morseFlash by remember { mutableStateOf(true) }
    var morseSound by remember { mutableStateOf(true) }
    var morseVibrate by remember { mutableStateOf(true) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) viewModel.loadVideo(uri) }

    val multiImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(12)
    ) { uris -> if (uris.isNotEmpty()) viewModel.setConverterImages(uris) }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) viewModel.toggleRecordMemo() }

    DisposableEffect(Unit) {
        onDispose { viewModel.stopMorsePlayback() }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 5. Video Frame Extractor & Trim Clip
        PrecisionCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.VideoFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Video Frame & Clip Trimmer", style = MaterialTheme.typography.titleMedium)
                        Text("Lossless MP4 trim or extract PNG frame locally", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Button(
                    onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                    enabled = !state.videoBusy,
                    modifier = Modifier.fillMaxWidth().testTag("video_pick_button")
                ) {
                    if (state.videoBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Icon(Icons.Filled.PermMedia, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pick Video")
                }

                state.videoInfo?.let { info ->
                    val maxDur = info.durationMs.coerceAtLeast(1000L).toFloat()
                    Text(
                        text = "${info.fileName} • ${info.width}×${info.height} • ${String.format(Locale.US, "%.1fs", info.durationMs / 1000f)} • ${formatBytes(info.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = String.format(Locale.US, "Frame timestamp: %.1fs", state.videoFrameMs / 1000f),
                        style = MaterialTheme.typography.labelSmall
                    )
                    Slider(
                        value = state.videoFrameMs.toFloat().coerceIn(0f, maxDur),
                        onValueChange = { viewModel.updateVideoFrameMs(it.toLong()) },
                        valueRange = 0f..maxDur
                    )
                    Text(
                        text = String.format(Locale.US, "Trim range: %.1fs → %.1fs", state.videoTrimStartMs / 1000f, state.videoTrimEndMs / 1000f),
                        style = MaterialTheme.typography.labelSmall
                    )
                    val actualDur = info.durationMs.coerceAtLeast(0L)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Slider(
                            value = state.videoTrimStartMs.toFloat().coerceIn(0f, maxDur),
                            onValueChange = {
                                val start = it.toLong().coerceIn(0L, actualDur)
                                val end = maxOf(start + 300L, state.videoTrimEndMs).coerceAtMost(actualDur)
                                viewModel.updateVideoTrimRange(start, end)
                            },
                            valueRange = 0f..maxDur,
                            modifier = Modifier.weight(1f)
                        )
                        Slider(
                            value = state.videoTrimEndMs.toFloat().coerceIn(0f, maxDur),
                            onValueChange = {
                                val end = it.toLong().coerceIn(0L, actualDur)
                                val start = minOf(state.videoTrimStartMs, (end - 300L).coerceAtLeast(0L))
                                viewModel.updateVideoTrimRange(start, end)
                            },
                            valueRange = 0f..maxDur,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                viewModel.extractCurrentVideoFrame { frame ->
                                    val i = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/png"
                                        putExtra(Intent.EXTRA_STREAM, frame.uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(i, "Share extracted frame"))
                                }
                            },
                            enabled = !state.videoBusy,
                            modifier = Modifier.weight(1f).testTag("video_extract_frame")
                        ) {
                            Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Frame PNG")
                        }
                        Button(
                            onClick = {
                                viewModel.trimCurrentVideo { clip ->
                                    val i = Intent(Intent.ACTION_SEND).apply {
                                        type = "video/mp4"
                                        putExtra(Intent.EXTRA_STREAM, clip.uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(i, "Share trimmed clip"))
                                }
                            },
                            enabled = !state.videoBusy,
                            modifier = Modifier.weight(1f).testTag("video_trim_clip")
                        ) {
                            Icon(Icons.Filled.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Trim MP4")
                        }
                    }
                }
                state.videoError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                state.extractedFrame?.let {
                    Text("Extracted ${it.fileName} (${it.width}×${it.height}, ${formatBytes(it.sizeBytes)})", style = MaterialTheme.typography.labelSmall, color = SignalGreen)
                }
                state.trimmedVideo?.let {
                    Text("Trimmed ${it.fileName} (${formatBytes(it.sizeBytes)})", style = MaterialTheme.typography.labelSmall, color = SignalGreen)
                }
            }
        }

        // 6. Bulk Image Resizer & Format Converter
        PrecisionCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Image, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Bulk Image Resizer & Converter", style = MaterialTheme.typography.titleMedium)
                        Text("Batch convert to JPEG, PNG or WebP", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ImageOutputFormat.entries) { fmt ->
                        FilterChip(
                            selected = state.converterFormat == fmt,
                            onClick = { viewModel.setConverterFormat(fmt) },
                            label = { Text(fmt.label) },
                            modifier = Modifier.testTag("converter_fmt_${fmt.name.lowercase()}")
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(0 to "Original", 1920 to "1920px", 1280 to "1280px", 800 to "800px", 512 to "512px")) { (px, label) ->
                        FilterChip(
                            selected = state.converterMaxDim == px,
                            onClick = { viewModel.setConverterMaxDim(px) },
                            label = { Text(label) }
                        )
                    }
                }
                if (state.converterFormat != ImageOutputFormat.PNG) {
                    Text("Quality: ${state.converterQuality}%", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = state.converterQuality.toFloat(),
                        onValueChange = { viewModel.setConverterQuality(it.toInt()) },
                        valueRange = 25f..100f
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { multiImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f).testTag("converter_pick_images")
                    ) {
                        Text(if (state.converterSelectedUris.isEmpty()) "Select Photos" else "${state.converterSelectedUris.size} Selected")
                    }
                    Button(
                        onClick = {
                            viewModel.runBulkConvert { items ->
                                if (items.isNotEmpty()) {
                                    val uris = ArrayList(items.map { it.uri })
                                    val share = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                        type = state.converterFormat.mimeType
                                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(share, "Share converted images"))
                                }
                            }
                        },
                        enabled = state.converterSelectedUris.isNotEmpty() && !state.converterBusy,
                        modifier = Modifier.weight(1f).testTag("converter_run_button")
                    ) {
                        Text(if (state.converterBusy) "Converting..." else "Convert & Share")
                    }
                }
                state.converterError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                if (state.converterResults.isNotEmpty()) {
                    val totalOut = state.converterResults.sumOf { it.outputBytes }
                    Text(
                        text = "Converted ${state.converterResults.size} file(s) → ${formatBytes(totalOut)} (${state.converterFormat.label})",
                        style = MaterialTheme.typography.labelSmall,
                        color = SignalGreen
                    )
                }
            }
        }

        // 7. Voice Recorder & Waveform
        val barColor = MaterialTheme.colorScheme.primary
        PrecisionCard(accentBorder = state.isRecordingMemo) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = barColor)
                        Column {
                            Text("Voice Recorder & Waveform", style = MaterialTheme.typography.titleMedium)
                            Text("Local AAC M4A memos with live bars", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (state.isRecordingMemo) {
                        Text(
                            text = String.format(Locale.US, "%.1fs", state.memoElapsedMs / 1000f),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Canvas(modifier = Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 8.dp, vertical = 6.dp)) {
                        val bars = if (state.memoWaveform.isEmpty()) List(24) { 0.08f } else state.memoWaveform
                        val count = bars.size.coerceAtLeast(1)
                        val gap = 3.dp.toPx()
                        val w = ((size.width - gap * (count - 1)) / count).coerceAtLeast(3f)
                        bars.forEachIndexed { i, amp ->
                            val bh = (amp * size.height).coerceAtLeast(4.dp.toPx())
                            drawRoundRect(
                                color = barColor.copy(alpha = if (state.isRecordingMemo) 1f else 0.4f),
                                topLeft = Offset(i * (w + gap), (size.height - bh) / 2f),
                                size = Size(w, bh),
                                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (state.isRecordingMemo || granted) {
                            viewModel.toggleRecordMemo()
                        } else {
                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("voice_record_toggle")
                ) {
                    Icon(if (state.isRecordingMemo) Icons.Filled.Stop else Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (state.isRecordingMemo) "Stop & Save Memo" else "Record Voice Memo")
                }
                state.memoError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }

                state.recordedMemos.take(4).forEach { memo ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { viewModel.togglePlayMemo(memo) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(
                                if (state.playingMemoName == memo.fileName) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = "Play memo"
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(memo.fileName, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${String.format(Locale.US, "%.1fs", memo.durationMs / 1000f)} • ${formatBytes(memo.sizeBytes)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(
                            onClick = {
                                val i = Intent(Intent.ACTION_SEND).apply {
                                    type = "audio/mp4"
                                    putExtra(Intent.EXTRA_STREAM, memo.uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(i, "Share memo"))
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) { Icon(Icons.Filled.Share, contentDescription = "Share memo") }
                        IconButton(onClick = { viewModel.deleteMemo(memo) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete memo")
                        }
                    }
                }
            }
        }

        // 8. Morse Code Translator
        PrecisionCard(accentBorder = state.isPlayingMorse) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Morse Code Translator", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = state.morseTextInput,
                    onValueChange = { viewModel.updateMorseTextInput(it) },
                    label = { Text("Text → Morse") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("morse_text_input")
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Text(
                        text = state.morseOutput.ifBlank { "—" },
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = morseFlash,
                        onClick = { morseFlash = !morseFlash },
                        leadingIcon = { Icon(Icons.Filled.FlashlightOn, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Flash") }
                    )
                    FilterChip(
                        selected = morseSound,
                        onClick = { morseSound = !morseSound },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Tone") }
                    )
                    FilterChip(
                        selected = morseVibrate,
                        onClick = { morseVibrate = !morseVibrate },
                        leadingIcon = { Icon(Icons.Filled.Vibration, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Buzz") }
                    )
                }
                Button(
                    onClick = { viewModel.playMorse(morseFlash, morseSound, morseVibrate) },
                    modifier = Modifier.fillMaxWidth().testTag("morse_play_button")
                ) {
                    Icon(if (state.isPlayingMorse) Icons.Filled.Stop else Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (state.isPlayingMorse) "Stop Morse Playback" else "Play Morse")
                }

                OutlinedTextField(
                    value = state.morseCodeInput,
                    onValueChange = { viewModel.updateMorseCodeInput(it) },
                    label = { Text("Morse → Text (use . - and / for spaces)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("morse_code_input")
                )
                Text(
                    text = "Decoded: ${state.morseDecodedText.ifBlank { "—" }}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
