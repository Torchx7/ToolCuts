package com.example.ui.screens.tools

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ui.components.PrecisionCard
import com.example.ui.screens.copyToClipboard
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.ToolsUiState
import com.example.ui.viewmodel.ToolsViewModel
import java.util.Locale

@Composable
fun CompassGpsCard(
    uiState: ToolsUiState,
    viewModel: ToolsViewModel
) {
    val context = LocalContext.current
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.any { it }) {
            viewModel.startGpsUpdates()
        }
    }

    val cardinal = when (((uiState.compassAzimuthDeg + 22.5f) % 360f).toInt() / 45) {
        0 -> "N"
        1 -> "NE"
        2 -> "E"
        3 -> "SE"
        4 -> "S"
        5 -> "SW"
        6 -> "W"
        else -> "NW"
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 1. Digital Compass
        PrecisionCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Explore, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(text = "Digital Compass", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "${uiState.compassAzimuthDeg.toInt()}° $cardinal",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Canvas(modifier = Modifier.size(164.dp)) {
                    val r = size.minDimension / 2f
                    val c = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(color = Color(0xFF1A1A22), radius = r, center = c)
                    drawCircle(
                        color = CrimsonPrimary.copy(alpha = 0.7f),
                        radius = r - 2.dp.toPx(),
                        center = c,
                        style = Stroke(width = 2.dp.toPx())
                    )

                    rotate(-uiState.compassAzimuthDeg, pivot = c) {
                        // Tick marks
                        for (deg in 0 until 360 step 30) {
                            rotate(deg.toFloat(), pivot = c) {
                                drawLine(
                                    color = if (deg == 0) CrimsonPrimary else Color(0xFF71717A),
                                    start = Offset(c.x, c.y - r + 6.dp.toPx()),
                                    end = Offset(c.x, c.y - r + 14.dp.toPx()),
                                    strokeWidth = if (deg == 0) 3.dp.toPx() else 1.5.dp.toPx()
                                )
                            }
                        }
                        // North needle (crimson)
                        val northPath = Path().apply {
                            moveTo(c.x, c.y - r * 0.68f)
                            lineTo(c.x - 10.dp.toPx(), c.y)
                            lineTo(c.x + 10.dp.toPx(), c.y)
                            close()
                        }
                        drawPath(northPath, color = CrimsonPrimary)

                        // South needle (silver)
                        val southPath = Path().apply {
                            moveTo(c.x, c.y + r * 0.68f)
                            lineTo(c.x - 10.dp.toPx(), c.y)
                            lineTo(c.x + 10.dp.toPx(), c.y)
                            close()
                        }
                        drawPath(southPath, color = Color(0xFFD4D4DC))
                    }
                    drawCircle(color = Color.White, radius = 5.dp.toPx(), center = c)
                }

                if (!uiState.hasMagnetometer) {
                    Text(
                        text = "Magnetometer sensor unavailable on this device/emulator.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 2. GPS Coordinates, Altimeter & Speed
        PrecisionCard(accentBorder = uiState.gpsActive) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(text = "GPS, Altimeter & Speed", style = MaterialTheme.typography.titleMedium)
                    }
                    if (uiState.gpsActive) {
                        Text(
                            text = "LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = SignalGreen
                        )
                    }
                }

                if (uiState.gpsLatitude != null && uiState.gpsLongitude != null) {
                    val coordStr = String.format(
                        Locale.US,
                        "%.6f, %.6f",
                        uiState.gpsLatitude,
                        uiState.gpsLongitude
                    )
                    Text(
                        text = coordStr,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = buildString {
                            uiState.gpsAltitudeM?.let { append(String.format(Locale.US, "Altitude: %.1f m  •  ", it)) }
                            uiState.gpsSpeedKmh?.let { append(String.format(Locale.US, "Speed: %.1f km/h", it)) }
                            uiState.gpsAccuracyM?.let { append(String.format(Locale.US, "  •  ±%.0f m", it)) }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { copyToClipboard(context, "GPS Coordinates", coordStr) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy")
                        }
                        OutlinedButton(
                            onClick = {
                                val geoUri = Uri.parse("geo:${uiState.gpsLatitude},${uiState.gpsLongitude}?q=${uiState.gpsLatitude},${uiState.gpsLongitude}")
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, geoUri)) }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Maps")
                        }
                    }
                } else {
                    Text(
                        text = "Tap Start GPS to read exact latitude, longitude, elevation, and speed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                uiState.gpsError?.let {
                    Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                Button(
                    onClick = {
                        if (uiState.gpsActive) {
                            viewModel.stopGpsUpdates()
                        } else {
                            val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                                PackageManager.PERMISSION_GRANTED
                            val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                                PackageManager.PERMISSION_GRANTED
                            if (fine || coarse) {
                                viewModel.startGpsUpdates()
                            } else {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        }
                    },
                    colors = if (uiState.gpsActive) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    } else ButtonDefaults.buttonColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tools_gps_toggle")
                ) {
                    Icon(if (uiState.gpsActive) Icons.Filled.Stop else Icons.Filled.LocationOn, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (uiState.gpsActive) "Stop GPS" else "Start GPS Readout")
                }
            }
        }
    }
}
