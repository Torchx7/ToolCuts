package com.example.ui.screens.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.SensorsFieldUtils
import com.example.ui.components.PrecisionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.ProSuiteUiState
import com.example.ui.viewmodel.ProSuiteViewModel
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SensorsRulerCards(
    state: ProSuiteUiState,
    viewModel: ProSuiteViewModel
) {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        viewModel.startEnvironmentSensors()
        onDispose { viewModel.stopEnvironmentSensors() }
    }

    val deltaUt = abs(state.magUt - state.magBaselineUt)
    val isAlert = deltaUt >= state.metalAlertThresholdUt

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 1. Metal / Magnetometer Detector
        PrecisionCard(accentBorder = isAlert) {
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
                        Icon(Icons.Filled.Radar, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Metal / Magnetometer Detector", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = SensorsFieldUtils.metalLevelLabel(deltaUt),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(
                        label = if (!state.hasMagnetometer) "No Sensor" else if (isAlert) "ALERT" else "Active",
                        isActive = state.hasMagnetometer && !isAlert
                    )
                }

                if (state.hasMagnetometer) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.1f µT", state.magUt),
                            style = MaterialTheme.typography.headlineSmall,
                            fontFamily = FontFamily.Monospace,
                            color = if (isAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = String.format(Locale.US, "Δ %.1f µT • Peak %.1f µT", deltaUt, state.magPeakUt),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (deltaUt / (state.metalAlertThresholdUt * 1.5f)).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = if (isAlert) MaterialTheme.colorScheme.error else SignalGreen
                    )
                    Text(
                        text = "Alert threshold: Δ ${state.metalAlertThresholdUt.toInt()} µT",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Slider(
                        value = state.metalAlertThresholdUt,
                        onValueChange = { viewModel.updateMetalThreshold(it) },
                        valueRange = 15f..200f
                    )
                    FilledTonalButton(
                        onClick = { viewModel.calibrateMetalBaseline() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("metal_zero_baseline")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Zero Baseline")
                    }
                } else {
                    Text(
                        text = "No magnetometer sensor detected on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 2. Light (Lux) & Proximity Meter
        PrecisionCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.BrightnessHigh, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Light (Lux) & Proximity Meter", style = MaterialTheme.typography.titleMedium)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Ambient Light", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = if (state.hasLightSensor) String.format(Locale.US, "%.0f lx", state.luxValue) else "N/A",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (state.hasLightSensor) SensorsFieldUtils.luxDescription(state.luxValue) else "No sensor",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        val isNear = state.hasProximitySensor && state.proximityCm < state.proximityMaxCm
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Proximity", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = when {
                                    !state.hasProximitySensor -> "N/A"
                                    isNear -> "NEAR"
                                    else -> "FAR"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isNear) MaterialTheme.colorScheme.primary else SignalGreen
                            )
                            Text(
                                text = if (state.hasProximitySensor) String.format(Locale.US, "%.1f / %.1f cm", state.proximityCm, state.proximityMaxCm) else "No sensor",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }

        // 3. Barometer & Altitude Estimator
        val altitudeM = if (state.hasBarometer && state.pressureHpa > 0f) {
            SensorsFieldUtils.estimateAltitudeMeters(state.pressureHpa, state.seaLevelRefHpa)
        } else 0f
        PrecisionCard {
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
                        Icon(Icons.Filled.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Barometer & Altitude", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Trend: ${SensorsFieldUtils.pressureTrendLabel(state.pressureHistory)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(
                        label = if (state.hasBarometer) "Live" else "No Sensor",
                        isActive = state.hasBarometer
                    )
                }

                if (state.hasBarometer) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = String.format(Locale.US, "%.2f hPa", state.pressureHpa),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = String.format(Locale.US, "Est. Alt: %.0f m", altitudeM),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                    }
                    Text(
                        text = String.format(Locale.US, "Sea-level ref: %.1f hPa", state.seaLevelRefHpa),
                        style = MaterialTheme.typography.labelSmall
                    )
                    Slider(
                        value = state.seaLevelRefHpa,
                        onValueChange = { viewModel.calibrateSeaLevelPressure(it) },
                        valueRange = 980f..1045f
                    )
                } else {
                    Text(
                        text = "No hardware barometer detected on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 4. Calibrated Ruler & Protractor
        val yDpi = context.resources.displayMetrics.ydpi.takeIf { it > 40f } ?: 400f
        val xDpi = context.resources.displayMetrics.xdpi.takeIf { it > 40f } ?: 400f
        val tickColor = MaterialTheme.colorScheme.onSurface
        val accentColor = MaterialTheme.colorScheme.primary
        val arcBg = MaterialTheme.colorScheme.outlineVariant
        PrecisionCard {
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
                        Icon(Icons.Filled.Straighten, contentDescription = null, tint = accentColor)
                        Text("Ruler & Protractor", style = MaterialTheme.typography.titleMedium)
                    }
                    FilterChip(
                        selected = state.rulerUseInches,
                        onClick = { viewModel.toggleRulerUnit() },
                        label = { Text(if (state.rulerUseInches) "Inches" else "mm / cm") },
                        modifier = Modifier.testTag("ruler_unit_toggle")
                    )
                }

                // Calibrated edge ruler
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                    ) {
                        val density = xDpi
                        if (state.rulerUseInches) {
                            val sixteenthPx = (density * state.rulerScale) / 16f
                            var step = 0
                            while (step * sixteenthPx < size.width) {
                                val x = step * sixteenthPx
                                val h = when {
                                    step % 16 == 0 -> 44.dp.toPx()
                                    step % 8 == 0 -> 30.dp.toPx()
                                    step % 4 == 0 -> 20.dp.toPx()
                                    else -> 12.dp.toPx()
                                }
                                drawLine(
                                    color = if (step % 16 == 0) accentColor else tickColor,
                                    start = Offset(x, 0f),
                                    end = Offset(x, h),
                                    strokeWidth = if (step % 16 == 0) 2.5.dp.toPx() else 1.dp.toPx()
                                )
                                step++
                            }
                        } else {
                            val mmPx = SensorsFieldUtils.mmToPx(1f, density, state.rulerScale)
                            var mm = 0
                            while (mm * mmPx < size.width) {
                                val x = mm * mmPx
                                val h = when {
                                    mm % 10 == 0 -> 44.dp.toPx()
                                    mm % 5 == 0 -> 28.dp.toPx()
                                    else -> 14.dp.toPx()
                                }
                                drawLine(
                                    color = if (mm % 10 == 0) accentColor else tickColor,
                                    start = Offset(x, 0f),
                                    end = Offset(x, h),
                                    strokeWidth = if (mm % 10 == 0) 2.5.dp.toPx() else 1.dp.toPx()
                                )
                                mm++
                            }
                        }
                    }
                }
                Text(
                    text = String.format(Locale.US, "Scale calibration: %.0f%% (DPI %.0f / %.0f)", state.rulerScale * 100f, xDpi, yDpi),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = state.rulerScale,
                    onValueChange = { viewModel.updateRulerScale(it) },
                    valueRange = 0.8f..1.25f
                )

                // Interactive Protractor
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Protractor Angle Finder (drag arc)", style = MaterialTheme.typography.labelMedium)
                    Text(
                        text = String.format(Locale.US, "%.1f°", state.protractorAngleDeg),
                        style = MaterialTheme.typography.titleMedium,
                        color = accentColor,
                        fontWeight = FontWeight.Bold
                    )
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .testTag("protractor_canvas")
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val cx = size.width / 2f
                                val cy = size.height - 16f
                                val dx = change.position.x - cx
                                val dy = (cy - change.position.y).coerceAtLeast(0f)
                                val deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                viewModel.updateProtractorAngle(deg.coerceIn(0f, 180f))
                            }
                        }
                ) {
                    val r = (size.minDimension - 24.dp.toPx()).coerceAtLeast(40f)
                    val center = Offset(size.width / 2f, size.height - 14.dp.toPx())
                    drawArc(
                        color = arcBg,
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(center.x - r, center.y - r),
                        size = androidx.compose.ui.geometry.Size(r * 2f, r * 2f),
                        style = Stroke(width = 4.dp.toPx())
                    )
                    // Sweep highlight
                    drawArc(
                        color = accentColor.copy(alpha = 0.35f),
                        startAngle = 180f + (180f - state.protractorAngleDeg),
                        sweepAngle = state.protractorAngleDeg,
                        useCenter = true,
                        topLeft = Offset(center.x - r, center.y - r),
                        size = androidx.compose.ui.geometry.Size(r * 2f, r * 2f)
                    )
                    // Pointer arm
                    val rad = Math.toRadians(state.protractorAngleDeg.toDouble())
                    val tip = Offset(
                        center.x + (cos(rad) * r).toFloat(),
                        center.y - (sin(rad) * r).toFloat()
                    )
                    drawLine(
                        color = accentColor,
                        start = center,
                        end = tip,
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = tickColor,
                        start = Offset(center.x - r, center.y),
                        end = Offset(center.x + r, center.y),
                        strokeWidth = 1.5.dp.toPx()
                    )
                    drawCircle(color = Color.White, radius = 5.dp.toPx(), center = center)
                }
            }
        }
    }
}
