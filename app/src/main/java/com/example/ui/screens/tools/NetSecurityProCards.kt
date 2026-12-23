package com.example.ui.screens.tools

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Token
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.formatBytes
import com.example.ui.components.PrecisionCard
import com.example.ui.components.StatusPill
import com.example.ui.screens.copyToClipboard
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.ProSuiteUiState
import com.example.ui.viewmodel.ProSuiteViewModel

@Composable
fun NetSecurityProCards(
    state: ProSuiteUiState,
    viewModel: ProSuiteViewModel
) {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 9. JWT Decoder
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
                        Icon(Icons.Filled.Token, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("JWT Decoder", style = MaterialTheme.typography.titleMedium)
                    }
                    if (state.jwtResult.error == null && state.jwtResult.payloadPretty.isNotEmpty()) {
                        StatusPill(
                            label = state.jwtResult.statusBadge,
                            isActive = !state.jwtResult.isExpired
                        )
                    }
                }
                OutlinedTextField(
                    value = state.jwtInput,
                    onValueChange = { viewModel.updateJwtInput(it) },
                    label = { Text("Paste JWT (Bearer token supported)") },
                    minLines = 2,
                    maxLines = 4,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().testTag("jwt_input")
                )
                state.jwtResult.error?.let { err ->
                    if (state.jwtInput.isNotBlank()) {
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
                if (state.jwtResult.payloadPretty.isNotEmpty()) {
                    Text(
                        text = buildString {
                            append("Alg: ${state.jwtResult.algorithm}")
                            state.jwtResult.issuedAtText?.let { append(" • iat: $it") }
                            state.jwtResult.expiresAtText?.let { append(" • exp: $it") }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Text(
                            text = state.jwtResult.payloadPretty,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        // 10. WHOIS / SSL Certificate Inspector
        PrecisionCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("SSL / TLS Certificate Inspector", style = MaterialTheme.typography.titleMedium)
                        Text("Check issuer, expiry, cipher & SAN domains", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = state.sslHostInput,
                        onValueChange = { viewModel.updateSslHost(it) },
                        label = { Text("Domain") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("ssl_host_input")
                    )
                    Button(
                        onClick = { viewModel.inspectSsl() },
                        enabled = !state.sslBusy,
                        modifier = Modifier.testTag("ssl_inspect_button")
                    ) {
                        if (state.sslBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Text("Check")
                        }
                    }
                }
                state.sslError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                state.sslReport?.let { rep ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${rep.host} • ${rep.daysRemaining} day(s) left",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (rep.daysRemaining > 14) SignalGreen else MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                            Text("Protocol: ${rep.protocol}", style = MaterialTheme.typography.labelSmall)
                            Text("Cipher: ${rep.cipherSuite}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                            Text("Issuer: ${rep.issuer}", style = MaterialTheme.typography.labelSmall)
                            Text("Valid: ${rep.validFrom} → ${rep.validUntil}", style = MaterialTheme.typography.labelSmall)
                            if (rep.sanDomains.isNotEmpty()) {
                                Text("SANs: ${rep.sanDomains.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // 11. OTP / 2FA Code Generator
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
                        Icon(Icons.Filled.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("OTP / 2FA Code Generator", style = MaterialTheme.typography.titleMedium)
                            Text("Offline RFC 6238 TOTP (${state.totpConfig.algorithm})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text("${state.totpSecondsLeft}s", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(
                    value = state.totpInput,
                    onValueChange = { viewModel.updateTotpInput(it) },
                    label = { Text("Base32 secret or otpauth://totp/... URI") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("totp_secret_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val formattedCode = if (state.totpCode.length == 6) {
                        "${state.totpCode.take(3)} ${state.totpCode.drop(3)}"
                    } else state.totpCode
                    Text(
                        text = formattedCode,
                        style = MaterialTheme.typography.headlineMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(
                        onClick = { copyToClipboard(context, "2FA Code", state.totpCode) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("totp_copy")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy OTP code")
                    }
                }
                LinearProgressIndicator(
                    progress = { (state.totpSecondsLeft.toFloat() / state.totpConfig.periodSeconds.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                state.totpError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        }

        // 12. HTTP Request Tester
        PrecisionCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Http, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("HTTP Request Tester", style = MaterialTheme.typography.titleMedium)
                        Text("Mini curl/API client with JSON pretty-print", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("GET", "POST", "PUT", "DELETE", "HEAD")) { method ->
                        FilterChip(
                            selected = state.httpMethod == method,
                            onClick = { viewModel.setHttpMethod(method) },
                            label = { Text(method) },
                            modifier = Modifier.testTag("http_method_${method.lowercase()}")
                        )
                    }
                }
                OutlinedTextField(
                    value = state.httpUrl,
                    onValueChange = { viewModel.updateHttpUrl(it) },
                    label = { Text("URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("http_url_input")
                )
                OutlinedTextField(
                    value = state.httpHeaders,
                    onValueChange = { viewModel.updateHttpHeaders(it) },
                    label = { Text("Headers (Key: Value per line)") },
                    minLines = 1,
                    maxLines = 4,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth()
                )
                if (state.httpMethod == "POST" || state.httpMethod == "PUT") {
                    OutlinedTextField(
                        value = state.httpBody,
                        onValueChange = { viewModel.updateHttpBody(it) },
                        label = { Text("Request body (JSON / text)") },
                        minLines = 2,
                        maxLines = 5,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Button(
                    onClick = { viewModel.sendHttpRequest() },
                    enabled = !state.httpBusy,
                    modifier = Modifier.fillMaxWidth().testTag("http_send_button")
                ) {
                    if (state.httpBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Send ${state.httpMethod}")
                }
                state.httpResponse?.let { resp ->
                    if (resp.error != null) {
                        Text(resp.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    } else {
                        Text(
                            text = "HTTP ${resp.statusCode} ${resp.statusMessage} • ${resp.elapsedMs} ms • ${formatBytes(resp.contentLengthBytes.toLong())}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (resp.statusCode in 200..299) SignalGreen else MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ) {
                            Text(
                                text = resp.body.take(1500).ifBlank { "(Empty response body)" },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
