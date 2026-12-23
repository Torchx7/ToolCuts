package com.example.ui.screens.tools

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.SpeedTestPhase
import com.example.core.SpeedTestProgress
import com.example.ui.components.PrecisionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.ToolsLabUiState
import com.example.ui.viewmodel.ToolsLabViewModel
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                    color = if (st.phase == SpeedTestPhase.UPLOAD) EmberOrange else MaterialTheme.colorScheme.primary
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
                    accentColor = CrimsonPrimary,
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
                    accentColor = EmberOrange,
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
                        text = "Ping Latency: ${st.pingMs.toInt()} ms  •  Jitter: ${String.format(Locale.US, "%.1f", st.jitterMs)} ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            st.errorMessage?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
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
                    Text(
                        text = "Recent Speed Runs",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                                    text = "${rec.transportLabel} • ↓ ${formatMbps(rec.downloadMbps)}  ↑ ${formatMbps(rec.uploadMbps)} Mbps",
                                    style = MaterialTheme.typography.labelSmall
                                )
                                Text(
                                    text = "Ping ${rec.pingMs.toInt()}ms • Jit ${String.format(Locale.US, "%.1f", rec.jitterMs)}ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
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
private fun MainSpeedometerGauge(
    fraction: Float,
    mbps: Float,
    phaseLabel: String,
    isUpload: Boolean
) {
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val arcBrush = if (isUpload) {
        Brush.sweepGradient(listOf(EmberOrange, CrimsonBright, CrimsonPrimary))
    } else {
        Brush.sweepGradient(listOf(CrimsonPrimary, CrimsonBright, SignalGreen))
    }

    Box(
        modifier = Modifier.size(220.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 16.dp.toPx()
            val inset = strokePx / 2f + 10.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            val startAngle = 150f
            val sweepTotal = 240f

            // Background track arc
            drawArc(
                color = trackColor,
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Active progress arc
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

            // Precision tick marks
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
                    color = if (i / 12f <= fraction) CrimsonBright else tickColor,
                    start = Offset(x1, y1),
                    end = Offset(x2, y2),
                    strokeWidth = if (i % 3 == 0) 2.5.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Needle tip marker dot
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
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
    // Logarithmic scale mapping 0..1000 Mbps smoothly across the 240-deg arc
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
