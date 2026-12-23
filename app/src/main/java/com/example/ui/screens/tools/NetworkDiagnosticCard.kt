package com.example.ui.screens.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.DiagnosticHealth
import com.example.core.NetworkDiagnosticReport
import com.example.ui.components.PrecisionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.ToolsLabUiState
import com.example.ui.viewmodel.ToolsLabViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetworkDiagnosticCard(
    labState: ToolsLabUiState,
    labViewModel: ToolsLabViewModel
) {
    val explainerCategories = listOf("All", "Metric", "Port", "HTTP", "Fix")

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 1. Full Network Health Diagnostic
        PrecisionCard(accentBorder = labState.isRunningDiagnostics || labState.diagnosticReport != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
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
                        Icon(
                            imageVector = Icons.Filled.NetworkCheck,
                            contentDescription = "Network Diagnostic",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(text = "Network Diagnostic", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Gateway, DNS, signal, captive portal & HTTPS edge trace",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(
                        label = when (labState.diagnosticReport?.health) {
                            DiagnosticHealth.HEALTHY -> "HEALTHY"
                            DiagnosticHealth.DEGRADED -> "DEGRADED"
                            DiagnosticHealth.ACTION_NEEDED -> "PORTAL"
                            DiagnosticHealth.OFFLINE -> "OFFLINE"
                            null -> labState.networkSnapshot.transportLabel
                        },
                        isActive = labState.diagnosticReport?.health == DiagnosticHealth.HEALTHY ||
                            (labState.diagnosticReport == null && labState.networkSnapshot.isConnected)
                    )
                }

                Button(
                    onClick = { labViewModel.runFullDiagnostics() },
                    enabled = !labState.isRunningDiagnostics,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tools_diag_run")
                ) {
                    if (labState.isRunningDiagnostics) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Running Diagnostic...")
                    } else {
                        Icon(Icons.Filled.NetworkCheck, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Run Full Diagnostic")
                    }
                }

                labState.diagnosticReport?.let { report ->
                    DiagnosticReportSection(report = report)
                }
            }
        }

        // 2. DNS & HTTP Status Inspector
        PrecisionCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Dns,
                        contentDescription = "DNS and HTTP Inspector",
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(text = "DNS & HTTP Status Inspector", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Resolve IPv4/IPv6 addresses and explain live HTTPS status codes",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = labState.dnsInspectInput,
                        onValueChange = { labViewModel.updateDnsInspectInput(it) },
                        label = { Text("Domain or URL") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tools_dns_input")
                    )
                    FilledTonalButton(
                        onClick = { labViewModel.runDnsAndHttpInspect() },
                        enabled = !labState.isInspectingDns,
                        modifier = Modifier.testTag("tools_dns_run")
                    ) {
                        if (labState.isInspectingDns) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Inspect")
                        }
                    }
                }

                labState.dnsInspectResult?.let { dns ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (dns.error != null) {
                                Text(
                                    text = dns.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = dns.host,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "DNS ${dns.lookupMs} ms",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SignalGreen
                                    )
                                }
                                if (dns.resolvedIps.isNotEmpty()) {
                                    Text(
                                        text = dns.resolvedIps.joinToString("\n"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                dns.httpStatusSummary?.let { summary ->
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Text(
                                        text = summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                dns.serverHeader?.let { srv ->
                                    Text(
                                        text = "Server Header: $srv",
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

        // 3. Interactive Network Explainer (Metrics, Ports, HTTP & Fixes)
        PrecisionCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = "Network Explainer",
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(text = "Network Metrics & Error Explainer", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Plain-English guide to dBm, jitter, DNS, ports & HTTP error codes",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = labState.explainerQuery,
                    onValueChange = { labViewModel.updateExplainerFilter(query = it) },
                    label = { Text("Search term (e.g. RSSI, 403, 8060, Jitter)") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tools_explainer_search")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    explainerCategories.forEach { cat ->
                        FilterChip(
                            selected = labState.explainerCategory == cat,
                            onClick = { labViewModel.updateExplainerFilter(category = cat) },
                            label = { Text(cat) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("tools_explainer_cat_${cat.lowercase()}")
                        )
                    }
                }

                // Inline latest port probe feedback when probing from explainer items
                labState.pingHistory.firstOrNull { it.port != null }?.let { latestProbe ->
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
                                text = "Last Port Probe: ${latestProbe.host}:${latestProbe.port} (${latestProbe.detail})",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (latestProbe.reachable) "${latestProbe.latencyMs} ms" else "BLOCKED",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (latestProbe.reachable) SignalGreen else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                if (labState.explainerItems.isEmpty()) {
                    Text(
                        text = "No matching topics. Try searching \"DNS\", \"404\", or \"RSSI\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    labState.explainerItems.forEach { item ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = MaterialTheme.shapes.extraSmall,
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = item.category,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = item.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Healthy: ${item.healthyRange}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SignalGreen
                                )
                                Text(
                                    text = "Fix: ${item.troubleshooting}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                item.samplePort?.let { port ->
                                    OutlinedButton(
                                        onClick = { labViewModel.probeExplainerPort(port) },
                                        modifier = Modifier.testTag("tools_explainer_probe_$port")
                                    ) {
                                        Text("Probe Port $port (1.1.1.1)")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiagnosticReportSection(report: NetworkDiagnosticReport) {
    val accentColor: Color = when (report.health) {
        DiagnosticHealth.HEALTHY -> SignalGreen
        DiagnosticHealth.DEGRADED -> EmberOrange
        DiagnosticHealth.ACTION_NEEDED, DiagnosticHealth.OFFLINE -> CrimsonPrimary
    }
    val verdictIcon = when (report.health) {
        DiagnosticHealth.HEALTHY -> Icons.Filled.CheckCircle
        DiagnosticHealth.DEGRADED -> Icons.Filled.Warning
        DiagnosticHealth.ACTION_NEEDED, DiagnosticHealth.OFFLINE -> Icons.Filled.Error
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Verdict Banner
        Surface(
            shape = MaterialTheme.shapes.small,
            color = accentColor.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = verdictIcon,
                    contentDescription = report.headline,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = report.headline,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = accentColor
                    )
                    Text(
                        text = report.summaryExplanation,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Technical Interface & Path Readout Chips
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DiagMetricChip("Interface", "${report.interfaceName} (${report.transport})")
            report.gatewayIp?.let { DiagMetricChip("Gateway", it) }
            if (report.localAddresses.isNotEmpty()) {
                DiagMetricChip("Local IP", report.localAddresses.first())
            }
            if (report.dnsServers.isNotEmpty()) {
                DiagMetricChip("DNS", report.dnsServers.take(2).joinToString(", "))
            }
            report.publicIp?.let { ip ->
                val edge = report.edgeLocation?.let { " ($it)" } ?: ""
                DiagMetricChip("Public IP", "$ip$edge")
            }
            report.wifiBand?.let { DiagMetricChip("Band", it) }
            report.signalDbm?.let { DiagMetricChip("RSSI", "$it dBm") }
            report.linkSpeedMbps?.let { DiagMetricChip("Link Speed", "$it Mbps") }
            DiagMetricChip("Metered", if (report.isMetered) "Yes" else "No (Unmetered)")
            DiagMetricChip("Validated", if (report.isValidatedInternet) "Yes" else "No")
        }

        // Detailed Findings
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            report.findings.forEach { finding ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (finding.isOk) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = if (finding.isOk) SignalGreen else EmberOrange,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = finding.title,
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            Text(
                                text = finding.status,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (finding.isOk) SignalGreen else EmberOrange
                            )
                        }
                        Text(
                            text = finding.explanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Tip: ${finding.tip}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagMetricChip(label: String, value: String) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
