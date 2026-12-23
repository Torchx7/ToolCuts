package com.example.ui.screens.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.NetworkPing
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.PrecisionCard
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.ToolsLabUiState
import com.example.ui.viewmodel.ToolsLabViewModel

@Composable
fun NetworkPlusToolsCard(
    labState: ToolsLabUiState,
    labViewModel: ToolsLabViewModel
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 1. LAN Subnet Scanner
        PrecisionCard(accentBorder = labState.isScanningLan) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Lan, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(text = "LAN Subnet Scanner", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Sweep active /24 Wi-Fi subnet (${labState.networkSnapshot.localIp})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = { labViewModel.refreshNetwork() },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh IP")
                    }
                }

                if (labState.isScanningLan) {
                    LinearProgressIndicator(
                        progress = { (labState.lanScanProgress / 254f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Probing ${labState.lanScanProgress} / 254 addresses...",
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                Button(
                    onClick = { labViewModel.scanLanSubnet() },
                    enabled = !labState.isScanningLan,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tools_scan_lan")
                ) {
                    Text(if (labState.isScanningLan) "Scanning Subnet..." else "Scan Wi-Fi Network")
                }

                labState.lanHosts.forEach { host ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "${host.ipAddress} (${host.hostName})", style = MaterialTheme.typography.bodyMedium)
                            val portsText = if (host.openPorts.isEmpty()) "ICMP Reachable" else "Ports: ${host.openPorts.joinToString()}"
                            Text(
                                text = portsText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${host.latencyMs} ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = SignalGreen
                        )
                    }
                }
            }
        }

        // 2. Wake-on-LAN (WoL)
        PrecisionCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.PowerSettingsNew, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(text = "Wake-on-LAN (Magic Packet)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Power on any sleeping PC or NAS on your LAN via UDP port 9.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = labState.wolMacInput,
                        onValueChange = { labViewModel.updateWolInputs(it, labState.wolBroadcastInput) },
                        label = { Text("MAC (AA:BB:CC:DD:EE:FF)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.5f)
                            .testTag("tools_wol_mac")
                    )
                    OutlinedTextField(
                        value = labState.wolBroadcastInput,
                        onValueChange = { labViewModel.updateWolInputs(labState.wolMacInput, it) },
                        label = { Text("Broadcast") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                FilledTonalButton(
                    onClick = { labViewModel.sendWakeOnLan() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tools_wol_send")
                ) {
                    Text("Send Wake-on-LAN Packet")
                }

                labState.wolStatus?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // 3. Host & Port Ping Probe
        PrecisionCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.NetworkPing, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(text = "Host & Port Ping Probe", style = MaterialTheme.typography.titleMedium)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = labState.pingHostInput,
                        onValueChange = { labViewModel.updatePingInputs(it, labState.pingPortInput) },
                        label = { Text("Host or IP") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(2f)
                            .testTag("tools_ping_host")
                    )
                    OutlinedTextField(
                        value = labState.pingPortInput,
                        onValueChange = { labViewModel.updatePingInputs(labState.pingHostInput, it) },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tools_ping_port")
                    )
                }

                Button(
                    onClick = { labViewModel.runPingProbe() },
                    enabled = !labState.isPinging,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tools_run_ping")
                ) {
                    if (labState.isPinging) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Probing...")
                    } else {
                        Text("Test Reachability / Ping")
                    }
                }

                labState.pingHistory.forEach { res ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${res.host}${res.port?.let { ":$it" } ?: ""} — ${res.detail}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (res.reachable) "${res.latencyMs} ms" else "FAIL",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (res.reachable) SignalGreen else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}
