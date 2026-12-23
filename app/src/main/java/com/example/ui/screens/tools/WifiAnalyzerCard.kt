package com.example.ui.screens.tools

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.WifiAnalysisReport
import com.example.core.WifiAnalyzerEngine
import com.example.ui.components.PrecisionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.ToolsLabUiState
import com.example.ui.viewmodel.ToolsLabViewModel

@Composable
fun WifiAnalyzerCard(
    labState: ToolsLabUiState,
    labViewModel: ToolsLabViewModel
) {
    val context = LocalContext.current
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasLocationPermission = granted
        labViewModel.scanWifiChannels(triggerScan = granted)
    }

    DisposableEffect(Unit) {
        labViewModel.scanWifiChannels(triggerScan = hasLocationPermission)
        onDispose {
            labViewModel.stopWifiMonitoring()
        }
    }

    val report: WifiAnalysisReport = labState.wifiReport
    val rssiQuality = if (report.connectedRssiDbm in -119..-1) {
        WifiAnalyzerEngine.signalQualityLabel(report.connectedRssiDbm)
    } else {
        "Offline"
    }

    PrecisionCard(accentBorder = true) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Wifi,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Wi-Fi Channel & Signal Analyzer",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (report.wifiEnabled && report.connectedChannel > 0) {
                                "${report.connectedSsid} • ${report.connectedBand.label} • Ch ${report.connectedChannel}"
                            } else {
                                "Live RSSI graph & channel congestion tips"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                StatusPill(
                    label = if (report.wifiEnabled) rssiQuality else "Off",
                    isActive = report.wifiEnabled && report.connectedRssiDbm >= -72
                )
            }

            // Metrics summary strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WifiMetricChip(
                    label = "Signal",
                    value = if (report.connectedRssiDbm in -119..-1) "${report.connectedRssiDbm} dBm" else "—",
                    modifier = Modifier.weight(1f)
                )
                WifiMetricChip(
                    label = "Channel",
                    value = if (report.connectedChannel > 0) "Ch ${report.connectedChannel}" else "—",
                    modifier = Modifier.weight(1f)
                )
                WifiMetricChip(
                    label = "Link",
                    value = if (report.linkSpeedMbps > 0) "${report.linkSpeedMbps} Mbps" else "—",
                    modifier = Modifier.weight(1f)
                )
            }

            // Live RSSI Sparkline
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Live RSSI History",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (labState.isWifiMonitoring) "Monitoring live" else "${labState.wifiRssiHistory.size} sample(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (labState.isWifiMonitoring) SignalGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    RssiHistoryGraph(
                        samples = labState.wifiRssiHistory,
                        lineColor = MaterialTheme.colorScheme.primary,
                        gridColor = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }

            // Action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (labState.isWifiMonitoring) {
                            labViewModel.stopWifiMonitoring()
                        } else {
                            labViewModel.startWifiMonitoring()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wifi_monitor_toggle")
                ) {
                    Icon(
                        if (labState.isWifiMonitoring) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (labState.isWifiMonitoring) "Stop Live" else "Live Graph")
                }

                FilledTonalButton(
                    onClick = {
                        if (!hasLocationPermission) {
                            permLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                        } else {
                            labViewModel.scanWifiChannels(triggerScan = true)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wifi_scan_channels")
                ) {
                    Icon(
                        if (!hasLocationPermission) Icons.Filled.LocationOn else Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (!hasLocationPermission) "Allow & Scan" else "Scan APs")
                }
            }

            // Recommendation callout
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Router,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = report.recommendationText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // 2.4 GHz channel congestion bar chart
            if (report.channelLoads24.isNotEmpty() && report.accessPoints.isNotEmpty()) {
                Text(
                    text = "2.4 GHz Channel Congestion (lower is cleaner • best: Ch ${report.recommendedChannel24})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ChannelLoadChart(
                    loads = report.channelLoads24.map { it.channel to it.congestionScore },
                    recommendedChannel = report.recommendedChannel24,
                    connectedChannel = if (report.connectedChannel in 1..13) report.connectedChannel else -1,
                    primaryColor = MaterialTheme.colorScheme.primary,
                    goodColor = SignalGreen,
                    neutralColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            // Nearby access points
            if (report.accessPoints.isNotEmpty()) {
                Text(
                    text = "Nearby Access Points (${report.accessPoints.size})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    report.accessPoints.take(8).forEach { ap ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (ap.isConnected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                    }
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (ap.isConnected) "${ap.ssid} (Connected)" else ap.ssid,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (ap.isConnected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${ap.band.label} • Ch ${ap.channel} (${ap.frequencyMhz} MHz)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "${ap.rssiDbm} dBm",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (ap.rssiDbm >= -65) SignalGreen else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WifiMetricChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RssiHistoryGraph(
    samples: List<Int>,
    lineColor: Color,
    gridColor: Color
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
    ) {
        val w = size.width
        val h = size.height
        // Reference grid lines (-40, -65, -90 dBm)
        listOf(0.15f, 0.5f, 0.85f).forEach { frac ->
            drawLine(
                color = gridColor.copy(alpha = 0.5f),
                start = Offset(0f, h * frac),
                end = Offset(w, h * frac),
                strokeWidth = 1.dp.toPx()
            )
        }
        if (samples.isEmpty()) return@Canvas
        val minDbm = -95f
        val maxDbm = -30f
        fun yFor(dbm: Int): Float {
            val norm = ((dbm - minDbm) / (maxDbm - minDbm)).coerceIn(0f, 1f)
            return h - norm * (h - 6.dp.toPx()) - 3.dp.toPx()
        }
        if (samples.size == 1) {
            drawCircle(
                color = lineColor,
                radius = 4.dp.toPx(),
                center = Offset(w / 2f, yFor(samples.first()))
            )
            return@Canvas
        }
        val stepX = w / (samples.size - 1).coerceAtLeast(1)
        val path = Path()
        val fill = Path()
        samples.forEachIndexed { i, dbm ->
            val x = i * stepX
            val y = yFor(dbm)
            if (i == 0) {
                path.moveTo(x, y)
                fill.moveTo(x, h)
                fill.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fill.lineTo(x, y)
            }
        }
        fill.lineTo((samples.size - 1) * stepX, h)
        fill.close()
        drawPath(
            path = fill,
            brush = Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.35f), Color.Transparent))
        )
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun ChannelLoadChart(
    loads: List<Pair<Int, Int>>,
    recommendedChannel: Int,
    connectedChannel: Int,
    primaryColor: Color,
    goodColor: Color,
    neutralColor: Color
) {
    val maxScore = (loads.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
    Column(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
        ) {
            val count = loads.size.coerceAtLeast(1)
            val gap = 4.dp.toPx()
            val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(4f)
            loads.forEachIndexed { idx, (ch, score) ->
                val ratio = (score.toFloat() / maxScore).coerceIn(0.06f, 1f)
                val barHeight = size.height * ratio
                val color = when {
                    ch == recommendedChannel -> goodColor
                    ch == connectedChannel -> primaryColor
                    else -> neutralColor
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(idx * (barWidth + gap), size.height - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            loads.forEach { (ch, _) ->
                Text(
                    text = ch.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = when (ch) {
                        recommendedChannel -> goodColor
                        connectedChannel -> primaryColor
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = if (ch == recommendedChannel || ch == connectedChannel) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}
