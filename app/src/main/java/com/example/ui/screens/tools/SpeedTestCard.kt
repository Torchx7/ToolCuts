package com.example.ui.screens.tools

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.SpeedTestEngine
import com.example.core.SpeedTestPhase
import com.example.core.SpeedTestServer
import com.example.ui.components.PrecisionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.ToolsLabUiState
import com.example.ui.viewmodel.ToolsLabViewModel
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpeedTestCard(
    labState: ToolsLabUiState,
    labViewModel: ToolsLabViewModel
) {
    val st = labState.speedTest
    val isRunning = st.phase == SpeedTestPhase.PING_JITTER ||
        st.phase == SpeedTestPhase.DOWNLOAD ||
        st.phase == SpeedTestPhase.UPLOAD

    val displayedMbps = when (st.phase) {
        SpeedTestPhase.DOWNLOAD -> st.downloadMbps
        SpeedTestPhase.UPLOAD -> st.uploadMbps
        SpeedTestPhase.COMPLETE -> st.downloadMbps
        else -> st.liveGaugeMbps
    }

    val targetFraction = mbpsToGaugeFraction(displayedMbps)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "speed_gauge_sweep"
    )

    val phaseTitle = when (st.phase) {
        SpeedTestPhase.IDLE -> "READY TO TEST"
        SpeedTestPhase.PING_JITTER -> "MEASURING PING & JITTER"
        SpeedTestPhase.DOWNLOAD -> "DOWNLOADING"
        SpeedTestPhase.UPLOAD -> "UPLOADING"
        SpeedTestPhase.COMPLETE -> "TEST COMPLETE"
        SpeedTestPhase.ERROR -> "TEST ERROR"
    }

    PrecisionCard(accentBorder = isRunning || st.phase == SpeedTestPhase.COMPLETE) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Internet Speed Test",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${labState.networkSnapshot.transportLabel} • ${st.serverLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                StatusPill(
                    label = if (isRunning) "LIVE" else labState.networkSnapshot.transportLabel,
                    isActive = isRunning || labState.networkSnapshot.isConnected
                )
            }

            // Server selector + Quick mode toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SpeedTestServer.entries.forEach { server ->
                    FilterChip(
                        selected = labState.selectedSpeedServer == server,
                        enabled = !isRunning,
                        onClick = { labViewModel.setSpeedServer(server) },
                        label = { Text(server.shortLabel, maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("speed_server_${server.name.lowercase()}")
                    )
                }
                FilterChip(
                    selected = labState.quickSpeedTestMode,
                    enabled = !isRunning,
                    onClick = { labViewModel.toggleQuickSpeedMode() },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.Bolt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Quick", maxLines = 1, softWrap = false) },
                    modifier = Modifier.testTag("speed_quick_mode")
                )
            }

            // Main Material 3 Radial Speedometer Gauge
            MainSpeedometerGauge(
                fraction = animatedFraction,
                mbps = displayedMbps,
                phaseLabel = phaseTitle,
                isUpload = st.phase == SpeedTestPhase.UPLOAD
            )

            if (isRunning) {
                LinearProgressIndicator(
                    progress = { st.phaseProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (st.phase == SpeedTestPhase.UPLOAD) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                )
            }

            // Live Download / Upload Sparkline
            if (st.downloadSamples.size >= 2 || st.uploadSamples.size >= 2) {
                SpeedSparklineBox(
                    downloadSamples = st.downloadSamples,
                    uploadSamples = st.uploadSamples
                )
            }

            // Three Material 3 Mini Gauges: Download, Upload, Jitter (equal height)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniMetricGaugeCard(
                    title = "Download",
                    valueText = formatMbps(st.downloadMbps),
                    unitText = "Mbps",
                    fraction = mbpsToGaugeFraction(st.downloadMbps),
                    accentColor = MaterialTheme.colorScheme.primary,
                    icon = Icons.Filled.ArrowDownward,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                MiniMetricGaugeCard(
                    title = "Upload",
                    valueText = formatMbps(st.uploadMbps),
                    unitText = "Mbps",
                    fraction = mbpsToGaugeFraction(st.uploadMbps),
                    accentColor = MaterialTheme.colorScheme.secondary,
                    icon = Icons.Filled.ArrowUpward,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                MiniMetricGaugeCard(
                    title = "Jitter",
                    valueText = String.format(Locale.US, "%.1f", st.jitterMs),
                    unitText = "ms",
                    fraction = (1f - (st.jitterMs / 50f)).coerceIn(0.08f, 1f),
                    accentColor = SignalGreen,
                    icon = Icons.Filled.Timeline,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }

            if (st.pingMs > 0f) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "Ping: ${st.pingMs.toInt()} ms  •  Jitter: ${String.format(Locale.US, "%.1f", st.jitterMs)} ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Quality Rating & Real-World Download Time Estimator
            if (st.phase == SpeedTestPhase.COMPLETE && st.downloadMbps > 0f) {
                val quality = SpeedTestEngine.evaluateQuality(
                    downloadMbps = st.downloadMbps,
                    uploadMbps = st.uploadMbps,
                    pingMs = st.pingMs,
                    jitterMs = st.jitterMs
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, SignalGreen.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = SignalGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Quality: ${quality.grade}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = SignalGreen
                                )
                            }
                            Text(
                                text = "100 MB: ${SpeedTestEngine.formatEstimatedDownloadTime(100.0, st.downloadMbps)}  •  1 GB: ${SpeedTestEngine.formatEstimatedDownloadTime(1024.0, st.downloadMbps)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = quality.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ReadinessBadge("4K Video", quality.supports4k)
                            ReadinessBadge("HD Calls", quality.supportsHdCalls)
                            ReadinessBadge("Gaming", quality.supportsLowPingGaming)
                        }
                    }
                }
            }

            st.errorMessage?.let { err ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Button(
                onClick = {
                    if (isRunning) labViewModel.stopSpeedTest() else labViewModel.startSpeedTest()
                },
                colors = if (isRunning) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                } else ButtonDefaults.buttonColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tools_speed_test_toggle")
            ) {
                Icon(if (isRunning) Icons.Filled.Stop else Icons.Filled.Speed, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isRunning) "Stop Speed Test" else "Start Speed Test")
            }

            if (labState.speedTestHistory.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent Speed Runs (${labState.speedTestHistory.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(
                            onClick = { labViewModel.clearSpeedTestHistory() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("speed_clear_history")
                        ) {
                            Icon(
                                Icons.Filled.DeleteSweep,
                                contentDescription = "Clear speed test history",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    labState.speedTestHistory.forEach { rec ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${rec.transportLabel} • ↓ ${formatMbps(rec.downloadMbps)}  ↑ ${formatMbps(rec.uploadMbps)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${rec.pingMs.toInt()}ms • ${rec.serverLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadinessBadge(label: String, ready: Boolean) {
    val tint = if (ready) SignalGreen else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = if (ready) SignalGreen.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer
    ) {
        Text(
            text = if (ready) "✓ $label" else "• $label",
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SpeedSparklineBox(
    downloadSamples: List<Float>,
    uploadSamples: List<Float>
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth()
    ) {
        val dlColor = MaterialTheme.colorScheme.primary
        val ulColor = MaterialTheme.colorScheme.secondary
        val gridLineColor = MaterialTheme.colorScheme.outlineVariant
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Live Throughput Curve", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("● DL", style = MaterialTheme.typography.labelSmall, color = dlColor)
                    Text("● UL", style = MaterialTheme.typography.labelSmall, color = ulColor)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                val maxVal = maxOf(
                    downloadSamples.maxOrNull() ?: 1f,
                    uploadSamples.maxOrNull() ?: 1f,
                    1f
                ) * 1.15f

                // Baseline grid lines
                drawLine(gridLineColor, Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.5f), 1.dp.toPx())
                drawLine(gridLineColor, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())

                fun drawSeries(samples: List<Float>, color: Color) {
                    if (samples.size < 2) return
                    val path = Path()
                    val stepX = size.width / (samples.size - 1).coerceAtLeast(1)
                    samples.forEachIndexed { idx, value ->
                        val x = idx * stepX
                        val y = size.height - ((value / maxVal).coerceIn(0f, 1f) * (size.height - 4.dp.toPx())) - 2.dp.toPx()
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = color,
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                drawSeries(downloadSamples, dlColor)
                drawSeries(uploadSamples, ulColor)
            }
        }
    }
}

@Composable
private fun MainSpeedometerGauge(
    fraction: Float,
    mbps: Float,
    phaseLabel: String,
    isUpload: Boolean
) {
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val arcBrush = if (isUpload) {
        Brush.sweepGradient(listOf(secondaryColor, tertiaryColor, primaryColor))
    } else {
        Brush.sweepGradient(listOf(primaryColor, secondaryColor, SignalGreen))
    }

    Box(
        modifier = Modifier.size(214.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 16.dp.toPx()
            val inset = strokePx / 2f + 10.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            val startAngle = 150f
            val sweepTotal = 240f

            drawArc(
                color = trackColor,
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            val activeSweep = (sweepTotal * fraction).coerceIn(0f, sweepTotal)
            if (activeSweep > 1f) {
                drawArc(
                    brush = arcBrush,
                    startAngle = startAngle,
                    sweepAngle = activeSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }

            val center = Offset(size.width / 2f, size.height / 2f)
            val tickOuter = arcSize.width / 2f - strokePx * 0.85f
            val tickInner = tickOuter - 8.dp.toPx()
            for (i in 0..12) {
                val deg = startAngle + (sweepTotal / 12f) * i
                val rad = deg * (PI / 180.0)
                val x1 = center.x + (tickInner * cos(rad)).toFloat()
                val y1 = center.y + (tickInner * sin(rad)).toFloat()
                val x2 = center.x + (tickOuter * cos(rad)).toFloat()
                val y2 = center.y + (tickOuter * sin(rad)).toFloat()
                drawLine(
                    color = if (i / 12f <= fraction) secondaryColor else tickColor,
                    start = Offset(x1, y1),
                    end = Offset(x2, y2),
                    strokeWidth = if (i % 3 == 0) 2.5.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            val needleRad = (startAngle + activeSweep) * (PI / 180.0)
            val markerRadius = arcSize.width / 2f
            val mx = center.x + (markerRadius * cos(needleRad)).toFloat()
            val my = center.y + (markerRadius * sin(needleRad)).toFloat()
            drawCircle(
                color = Color.White,
                radius = 5.dp.toPx(),
                center = Offset(mx, my)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = formatMbps(mbps),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Mbps",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = phaseLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun MiniMetricGaugeCard(
    title: String,
    valueText: String,
    unitText: String,
    fraction: Float,
    accentColor: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "mini_gauge"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceContainerLowest

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier.size(52.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 5.dp.toPx()
                    val inset = stroke / 2f
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(
                        color = trackColor,
                        startAngle = 135f,
                        sweepAngle = 270f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = accentColor,
                        startAngle = 135f,
                        sweepAngle = 270f * animated,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = unitText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun mbpsToGaugeFraction(mbps: Float): Float {
    if (mbps <= 0f) return 0f
    val normalized = ln(1.0 + mbps.toDouble()) / ln(1001.0)
    return normalized.toFloat().coerceIn(0f, 1f)
}

private fun formatMbps(mbps: Float): String {
    return when {
        mbps >= 100f -> String.format(Locale.US, "%.0f", mbps)
        mbps >= 10f -> String.format(Locale.US, "%.1f", mbps)
        else -> String.format(Locale.US, "%.2f", mbps)
    }
}
