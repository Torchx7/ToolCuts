package com.example.ui.screens.tools

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.CompassMath
import com.example.core.CompassSensorMode
import com.example.ui.components.PrecisionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.ToolsUiState
import com.example.ui.viewmodel.ToolsViewModel
import com.example.ui.viewmodel.TorchMode
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun FieldToolsCard(
    uiState: ToolsUiState,
    viewModel: ToolsViewModel
) {
    val cardinal = CompassMath.cardinalDirection(uiState.compassAzimuthDeg)
    val accuracyText = CompassMath.accuracyLabel(uiState.compassAccuracy)
    val animatedDialAngle by animateFloatAsState(
        targetValue = -uiState.compassUnwrappedDeg,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "compass_dial_angle"
    )
    val isLevel = abs(uiState.rollDeg) < 1.5f && abs(uiState.pitchDeg) < 1.5f

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 1. Digital Compass (Fusion + Display-Remapped)
        PrecisionCard(accentBorder = true) {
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
                        Icon(
                            Icons.Filled.Explore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Digital Compass",
                                style = MaterialTheme.typography.titleMedium
                            )
                            val fieldLabel = if (uiState.compassFieldUt > 0f) {
                                String.format(Locale.US, " • %.0f µT", uiState.compassFieldUt)
                            } else ""
                            Text(
                                text = "${uiState.compassSensorSource} • $accuracyText$fieldLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(
                            label = "${uiState.compassAzimuthDeg.toInt()}° $cardinal",
                            isActive = uiState.hasCompassSensor && !uiState.compassNeedsCalibration && !uiState.compassHasInterference
                        )
                        IconButton(
                            onClick = { viewModel.recalibrateCompass() },
                            modifier = Modifier.testTag("compass_recalibrate_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Reset compass sensors",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (uiState.hasCompassSensor) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompassSensorMode.entries.forEach { mode ->
                            FilterChip(
                                selected = uiState.compassSensorMode == mode,
                                onClick = { viewModel.setCompassSensorMode(mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("compass_mode_${mode.name.lowercase()}")
                            )
                        }
                    }
                }

                val dialBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                val tickMuted = MaterialTheme.colorScheme.onSurfaceVariant
                val primaryColor = MaterialTheme.colorScheme.primary
                val labelTextColor = MaterialTheme.colorScheme.onSurface.toArgb()
                val northTextColor = primaryColor.toArgb()

                Canvas(
                    modifier = Modifier
                        .size(184.dp)
                        .testTag("compass_dial_canvas")
                ) {
                    val r = size.minDimension / 2f - 6.dp.toPx()
                    val c = Offset(size.width / 2f, size.height / 2f)

                    // Dial background and ring
                    drawCircle(color = dialBg, radius = r, center = c)
                    drawCircle(
                        color = primaryColor.copy(alpha = 0.72f),
                        radius = r - 1.5.dp.toPx(),
                        center = c,
                        style = Stroke(width = 2.dp.toPx())
                    )

                    // Fixed top lubber pointer (shows where the top of the phone points)
                    val lubber = Path().apply {
                        moveTo(c.x, c.y - r + 2.dp.toPx())
                        lineTo(c.x - 6.dp.toPx(), c.y - r - 6.dp.toPx())
                        lineTo(c.x + 6.dp.toPx(), c.y - r - 6.dp.toPx())
                        close()
                    }
                    drawPath(lubber, color = primaryColor)

                    // Rotating compass rose
                    rotate(animatedDialAngle, pivot = c) {
                        for (deg in 0 until 360 step 10) {
                            val isMajor = deg % 90 == 0
                            val isMedium = deg % 30 == 0
                            val tickLen = when {
                                isMajor -> 12.dp.toPx()
                                isMedium -> 8.dp.toPx()
                                else -> 4.dp.toPx()
                            }
                            rotate(deg.toFloat(), pivot = c) {
                                drawLine(
                                    color = if (deg == 0) primaryColor else tickMuted.copy(alpha = if (isMedium) 0.9f else 0.45f),
                                    start = Offset(c.x, c.y - r + 5.dp.toPx()),
                                    end = Offset(c.x, c.y - r + 5.dp.toPx() + tickLen),
                                    strokeWidth = if (isMajor) 2.6.dp.toPx() else 1.2.dp.toPx()
                                )
                            }
                        }

                        // N, E, S, W cardinal letters upright around the dial
                        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            textAlign = Paint.Align.CENTER
                            textSize = 13.dp.toPx()
                            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        }
                        val labelRadius = r - 28.dp.toPx()
                        val cardinals = listOf(
                            0.0 to "N",
                            90.0 to "E",
                            180.0 to "S",
                            270.0 to "W"
                        )
                        cardinals.forEach { (deg, letter) ->
                            val rad = Math.toRadians(deg - 90.0)
                            val lx = c.x + (cos(rad) * labelRadius).toFloat()
                            val ly = c.y + (sin(rad) * labelRadius).toFloat() + 4.5.dp.toPx()
                            textPaint.color = if (letter == "N") northTextColor else labelTextColor
                            drawContext.canvas.nativeCanvas.drawText(letter, lx, ly, textPaint)
                        }

                        // North needle (theme primary)
                        val northPath = Path().apply {
                            moveTo(c.x, c.y - r * 0.56f)
                            lineTo(c.x - 9.dp.toPx(), c.y)
                            lineTo(c.x + 9.dp.toPx(), c.y)
                            close()
                        }
                        drawPath(northPath, color = primaryColor)

                        // South needle (silver)
                        val southPath = Path().apply {
                            moveTo(c.x, c.y + r * 0.56f)
                            lineTo(c.x - 9.dp.toPx(), c.y)
                            lineTo(c.x + 9.dp.toPx(), c.y)
                            close()
                        }
                        drawPath(southPath, color = tickMuted.copy(alpha = 0.8f))
                    }
                    drawCircle(color = Color.White, radius = 4.5.dp.toPx(), center = c)
                }

                if (!uiState.hasCompassSensor) {
                    Text(
                        text = "Compass sensors (rotation vector or magnetometer) are unavailable on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (uiState.compassHasInterference || uiState.compassNeedsCalibration) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            val warningMsg = if (uiState.compassHasInterference) {
                                String.format(
                                    Locale.US,
                                    "Magnetic interference (%.0f µT, normal 25–65 µT) — move away from magnets, cases, or metal.",
                                    uiState.compassFieldUt
                                )
                            } else {
                                "Low accuracy — move your phone in a figure-8 away from metal or magnetic cases, or tap Reset."
                            }
                            Text(
                                text = warningMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Hold flat and point the top edge—or upright and aim the rear camera—toward a landmark.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 2. Precision Spirit Level
        PrecisionCard(accentBorder = isLevel) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.Straighten,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(text = "Precision Spirit Level", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = if (isLevel) "LEVEL" else "TILTED",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isLevel) SignalGreen else MaterialTheme.colorScheme.primary
                    )
                }

                val levelBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                val gridLine = MaterialTheme.colorScheme.outlineVariant
                val levelAccent = MaterialTheme.colorScheme.primary

                Canvas(modifier = Modifier.size(154.dp)) {
                    val radius = size.minDimension / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(color = levelBg, radius = radius, center = center)
                    drawCircle(
                        color = if (isLevel) SignalGreen else levelAccent,
                        radius = radius - 2.dp.toPx(),
                        center = center,
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                    drawCircle(
                        color = gridLine,
                        radius = radius * 0.25f,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                    drawLine(
                        color = gridLine.copy(alpha = 0.7f),
                        start = Offset(center.x - radius, center.y),
                        end = Offset(center.x + radius, center.y),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawLine(
                        color = gridLine.copy(alpha = 0.7f),
                        start = Offset(center.x, center.y - radius),
                        end = Offset(center.x, center.y + radius),
                        strokeWidth = 1.dp.toPx()
                    )
                    val maxTravel = radius * 0.72f
                    val dx = (uiState.rollDeg / 45f).coerceIn(-1f, 1f) * maxTravel
                    val dy = (uiState.pitchDeg / 45f).coerceIn(-1f, 1f) * maxTravel
                    drawCircle(
                        color = if (isLevel) SignalGreen else levelAccent,
                        radius = 15.dp.toPx(),
                        center = Offset(center.x + dx, center.y + dy)
                    )
                }

                Text(
                    text = String.format(Locale.US, "Roll: %+.1f°   •   Pitch: %+.1f°", uiState.rollDeg, uiState.pitchDeg),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        // 3. Tactical Torch, Strobe & SOS
        PrecisionCard(accentBorder = uiState.torchMode != TorchMode.OFF) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Filled.FlashlightOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(text = "Tactical Torch, Strobe & SOS", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (uiState.torchSupported) "Hardware LED flash ready" else "No camera flash LED detected",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TorchMode.entries.forEach { mode ->
                        FilterChip(
                            selected = uiState.torchMode == mode,
                            enabled = uiState.torchSupported,
                            onClick = { viewModel.setTorchMode(mode) },
                            label = { Text(mode.name) },
                            modifier = Modifier.testTag("tools_torch_${mode.name.lowercase()}")
                        )
                    }
                }

                if (uiState.torchMode == TorchMode.STROBE) {
                    Text(
                        text = "Strobe Pulse: ${uiState.strobeIntervalMs} ms",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Slider(
                        value = uiState.strobeIntervalMs.toFloat(),
                        onValueChange = { viewModel.updateStrobeSpeed(it.toLong()) },
                        valueRange = 60f..500f
                    )
                }
            }
        }
    }
}
