package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonDeep
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.IceSilver
import com.example.ui.theme.ObsidianBlack
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

private enum class IntroToolShape {
    SCREWDRIVER,
    WRENCH,
    GEAR,
    BOLT,
    HAMMER
}

private data class IntroToolParticle(
    val normX: Float,
    val normY: Float,
    val delay: Float,
    val baseRotation: Float,
    val spinVelocity: Float,
    val scale: Float,
    val shape: IntroToolShape,
    val primaryColor: Color,
    val accentColor: Color,
    val blastAngle: Float,
    val blastSpeed: Float
)

private data class ExplosionSpark(
    val angle: Float,
    val speed: Float,
    val radiusDp: Float,
    val color: Color
)

@Composable
fun ToolCutsIntroOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = remember { Animatable(0f) }

    val tools = remember {
        val rng = Random(4279)
        val shapes = IntroToolShape.entries
        val palette = listOf(
            CrimsonPrimary to ObsidianBlack,
            CrimsonBright to CharcoalSurface,
            ObsidianBlack to CrimsonPrimary,
            CarbonElevated to CrimsonBright,
            CrimsonDeep to IceSilver,
            IceSilver to CrimsonPrimary
        )
        // Grid-jittered distribution so tools genuinely pack and fill the whole screen
        val cols = 6
        val rows = 7
        val list = ArrayList<IntroToolParticle>(cols * rows)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val nx = ((c + 0.5f) / cols) + (rng.nextFloat() - 0.5f) * 0.13f
                val ny = ((r + 0.5f) / rows) + (rng.nextFloat() - 0.5f) * 0.11f
                val pair = palette[(r * cols + c) % palette.size]
                val dx = nx - 0.5f
                val dy = ny - 0.5f
                val angle = kotlin.math.atan2(dy, dx) + (rng.nextFloat() - 0.5f) * 0.45f
                list.add(
                    IntroToolParticle(
                        normX = nx.coerceIn(0.05f, 0.95f),
                        normY = ny.coerceIn(0.06f, 0.94f),
                        delay = ((r + c) / (cols + rows).toFloat()) * 0.22f + rng.nextFloat() * 0.06f,
                        baseRotation = rng.nextFloat() * 360f,
                        spinVelocity = (if (rng.nextBoolean()) 1f else -1f) * (180f + rng.nextFloat() * 320f),
                        scale = 0.85f + rng.nextFloat() * 0.65f,
                        shape = shapes[(r * 3 + c) % shapes.size],
                        primaryColor = pair.first,
                        accentColor = pair.second,
                        blastAngle = angle,
                        blastSpeed = 0.8f + rng.nextFloat() * 1.1f
                    )
                )
            }
        }
        list
    }

    val sparks = remember {
        val rng = Random(9182)
        val colors = listOf(CrimsonBright, CrimsonPrimary, EmberOrange, IceSilver, CrimsonDeep)
        List(44) { idx ->
            ExplosionSpark(
                angle = (idx / 44f) * (2f * PI.toFloat()) + (rng.nextFloat() - 0.5f) * 0.2f,
                speed = 0.45f + rng.nextFloat() * 0.95f,
                radiusDp = 3f + rng.nextFloat() * 6f,
                color = colors[idx % colors.size]
            )
        }
    }

    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2500, easing = LinearEasing)
        )
        onFinished()
    }

    val t = progress.value

    // Fade out entire overlay smoothly during the final black-to-app reveal (0.84 -> 1.0)
    val overlayAlpha = if (t >= 0.84f) {
        (1f - ((t - 0.84f) / 0.16f)).coerceIn(0f, 1f)
    } else 1f

    // Determine screen backdrop transitions:
    // 0.00..0.42: ObsidianBlack with pulsing crimson core
    // 0.42..0.66: Red explosion expands to solid CrimsonPrimary/CrimsonBright red screen
    // 0.66..0.84: Red screen transitions to ObsidianBlack
    // 0.84..1.00: Black screen fades away revealing the app normally
    val redBlastPhase = ((t - 0.42f) / 0.14f).coerceIn(0f, 1f)
    val redToBlackPhase = ((t - 0.64f) / 0.18f).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .testTag("toolcuts_intro_overlay")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val center = Offset(w / 2f, h / 2f)
            val maxRadius = kotlin.math.hypot(w.toDouble(), h.toDouble()).toFloat() * 0.65f

            val baseBg = when {
                t < 0.42f -> ObsidianBlack
                t < 0.64f -> lerp(ObsidianBlack, CrimsonPrimary, redBlastPhase.pow(1.4f))
                else -> lerp(CrimsonPrimary, ObsidianBlack, redToBlackPhase)
            }

            // Fill base background with final reveal alpha
            drawRect(color = baseBg.copy(alpha = overlayAlpha))

            // Core energy buildup before explosion (0.20 -> 0.44)
            if (t in 0.18f..0.46f) {
                val build = ((t - 0.18f) / 0.24f).coerceIn(0f, 1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CrimsonBright.copy(alpha = 0.65f * build * overlayAlpha),
                            CrimsonPrimary.copy(alpha = 0.28f * build * overlayAlpha),
                            Color.Transparent
                        ),
                        center = center,
                        radius = (maxRadius * 0.45f * build).coerceAtLeast(1f)
                    ),
                    radius = (maxRadius * 0.45f * build).coerceAtLeast(1f),
                    center = center
                )
            }

            // Tools swarm in to fill the screen (0.0 -> 0.42), then blast outward (0.42 -> 0.64)
            if (t < 0.66f) {
                val blastT = ((t - 0.42f) / 0.24f).coerceIn(0f, 1f)
                val toolUnit = (minOf(w, h) * 0.115f)

                tools.forEach { tool ->
                    val appear = ((t - tool.delay) / 0.20f).coerceIn(0f, 1f)
                    if (appear > 0f) {
                        // Overshoot pop-in scale
                        val pop = if (appear < 0.7f) {
                            (appear / 0.7f) * 1.15f
                        } else {
                            1.15f - ((appear - 0.7f) / 0.3f) * 0.15f
                        }

                        val blastOffset = blastT * blastT * maxRadius * tool.blastSpeed
                        val x = tool.normX * w + cos(tool.blastAngle) * blastOffset
                        val y = tool.normY * h + sin(tool.blastAngle) * blastOffset
                        val alpha = (1f - blastT * 1.15f).coerceIn(0f, 1f) * overlayAlpha

                        if (alpha > 0.01f) {
                            val currentScale = tool.scale * pop * (1f + blastT * 0.45f)
                            val rot = tool.baseRotation + tool.spinVelocity * (appear * 0.35f + blastT * 1.2f)
                            withTransform({
                                translate(left = x, top = y)
                                rotate(degrees = rot, pivot = Offset.Zero)
                                scale(scaleX = currentScale, scaleY = currentScale, pivot = Offset.Zero)
                            }) {
                                drawToolShape(
                                    shape = tool.shape,
                                    unit = toolUnit,
                                    primary = tool.primaryColor.copy(alpha = alpha),
                                    accent = tool.accentColor.copy(alpha = alpha)
                                )
                            }
                        }
                    }
                }
            }

            // Red explosion shockwave & sparks (0.42 -> 0.72)
            if (t in 0.42f..0.72f) {
                val expT = ((t - 0.42f) / 0.30f).coerceIn(0f, 1f)
                val shockRadius = (expT.pow(0.75f) * maxRadius * 1.35f).coerceAtLeast(1f)
                val shockAlpha = (1f - expT).coerceIn(0f, 1f) * overlayAlpha

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CrimsonBright.copy(alpha = 0.95f * shockAlpha),
                            CrimsonPrimary.copy(alpha = 0.85f * shockAlpha),
                            CrimsonDeep.copy(alpha = 0.0f)
                        ),
                        center = center,
                        radius = shockRadius
                    ),
                    radius = shockRadius,
                    center = center
                )

                drawCircle(
                    color = IceSilver.copy(alpha = 0.65f * shockAlpha),
                    radius = (shockRadius * 0.92f).coerceAtLeast(1f),
                    center = center,
                    style = Stroke(width = (14.dp.toPx() * (1f - expT)).coerceAtLeast(1f))
                )

                sparks.forEach { spark ->
                    val dist = expT * maxRadius * spark.speed
                    val sx = center.x + cos(spark.angle) * dist
                    val sy = center.y + sin(spark.angle) * dist
                    drawCircle(
                        color = spark.color.copy(alpha = shockAlpha),
                        radius = spark.radiusDp.dp.toPx() * (1f - expT * 0.5f),
                        center = Offset(sx, sy)
                    )
                }
            }

            // Solid red flash crest into red -> black screen transition (0.46 -> 0.84)
            if (t in 0.46f..0.84f) {
                val redFlashAlpha = when {
                    t < 0.56f -> ((t - 0.46f) / 0.10f).coerceIn(0f, 1f)
                    t < 0.64f -> 1f
                    else -> (1f - ((t - 0.64f) / 0.16f)).coerceIn(0f, 1f)
                } * overlayAlpha
                if (redFlashAlpha > 0.01f) {
                    drawRect(color = CrimsonPrimary.copy(alpha = redFlashAlpha))
                }
            }
        }

        if (t < 0.85f) {
            TextButton(
                onClick = onFinished,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(12.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("intro_skip_button")
            ) {
                Text(
                    text = "Skip",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = IceSilver.copy(alpha = 0.82f)
                )
            }
        }
    }
}

private fun DrawScope.drawToolShape(
    shape: IntroToolShape,
    unit: Float,
    primary: Color,
    accent: Color
) {
    when (shape) {
        IntroToolShape.SCREWDRIVER -> {
            // Red/theme handle + black grip stripe + steel blade
            drawRoundRect(
                color = primary,
                topLeft = Offset(-unit * 0.55f, -unit * 0.24f),
                size = Size(unit * 0.62f, unit * 0.48f),
                cornerRadius = CornerRadius(unit * 0.16f, unit * 0.16f)
            )
            drawRoundRect(
                color = accent,
                topLeft = Offset(-unit * 0.42f, -unit * 0.11f),
                size = Size(unit * 0.36f, unit * 0.22f),
                cornerRadius = CornerRadius(unit * 0.07f, unit * 0.07f)
            )
            drawRoundRect(
                color = IceSilver.copy(alpha = primary.alpha),
                topLeft = Offset(unit * 0.07f, -unit * 0.07f),
                size = Size(unit * 0.58f, unit * 0.14f),
                cornerRadius = CornerRadius(unit * 0.04f, unit * 0.04f)
            )
        }

        IntroToolShape.WRENCH -> {
            drawLine(
                color = primary,
                start = Offset(-unit * 0.5f, 0f),
                end = Offset(unit * 0.45f, 0f),
                strokeWidth = unit * 0.22f,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = primary,
                radius = unit * 0.28f,
                center = Offset(-unit * 0.45f, 0f)
            )
            drawCircle(
                color = accent,
                radius = unit * 0.13f,
                center = Offset(-unit * 0.52f, 0f)
            )
            drawCircle(
                color = primary,
                radius = unit * 0.24f,
                center = Offset(unit * 0.45f, 0f)
            )
            drawCircle(
                color = accent,
                radius = unit * 0.11f,
                center = Offset(unit * 0.45f, 0f)
            )
        }

        IntroToolShape.GEAR -> {
            val teeth = 8
            for (i in 0 until teeth) {
                val deg = i * (360f / teeth)
                rotate(deg, pivot = Offset.Zero) {
                    drawRoundRect(
                        color = primary,
                        topLeft = Offset(-unit * 0.11f, -unit * 0.56f),
                        size = Size(unit * 0.22f, unit * 0.24f),
                        cornerRadius = CornerRadius(unit * 0.04f, unit * 0.04f)
                    )
                }
            }
            drawCircle(color = primary, radius = unit * 0.40f, center = Offset.Zero)
            drawCircle(color = accent, radius = unit * 0.18f, center = Offset.Zero)
        }

        IntroToolShape.BOLT -> {
            val path = Path().apply {
                moveTo(unit * 0.08f, -unit * 0.58f)
                lineTo(-unit * 0.36f, unit * 0.04f)
                lineTo(unit * 0.02f, unit * 0.04f)
                lineTo(-unit * 0.10f, unit * 0.58f)
                lineTo(unit * 0.38f, -unit * 0.06f)
                lineTo(-unit * 0.02f, -unit * 0.06f)
                close()
            }
            drawPath(path = path, color = primary)
            drawCircle(color = accent, radius = unit * 0.09f, center = Offset.Zero)
        }

        IntroToolShape.HAMMER -> {
            drawRoundRect(
                color = accent,
                topLeft = Offset(-unit * 0.09f, -unit * 0.20f),
                size = Size(unit * 0.18f, unit * 0.72f),
                cornerRadius = CornerRadius(unit * 0.06f, unit * 0.06f)
            )
            drawRoundRect(
                color = primary,
                topLeft = Offset(-unit * 0.48f, -unit * 0.46f),
                size = Size(unit * 0.96f, unit * 0.32f),
                cornerRadius = CornerRadius(unit * 0.08f, unit * 0.08f)
            )
        }
    }
}
