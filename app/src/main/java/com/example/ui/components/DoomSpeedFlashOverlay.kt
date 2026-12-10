package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.ObsidianBlack
import kotlinx.coroutines.delay

@Composable
fun DoomSpeedFlashOverlay(
    triggerKey: Int,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    SplitSecondThemeFlashOverlay(
        triggerKey = triggerKey,
        drawableRes = R.drawable.img_doom_red,
        flashText = "DOOM!",
        contentDescription = "DOOM speed test flash",
        contentScale = ContentScale.Crop,
        testTagName = "speed_doom_flash_overlay",
        onFinished = onFinished,
        modifier = modifier
    )
}

@Composable
fun CastFlameFlashOverlay(
    triggerKey: Int,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    SplitSecondThemeFlashOverlay(
        triggerKey = triggerKey,
        drawableRes = R.drawable.img_flame_on_red,
        flashText = "FLAME ON!!",
        contentDescription = "FLAME ON cast flash",
        contentScale = ContentScale.Fit,
        testTagName = "cast_flame_flash_overlay",
        onFinished = onFinished,
        modifier = modifier
    )
}

@Composable
fun SplitSecondThemeFlashOverlay(
    triggerKey: Int,
    @DrawableRes drawableRes: Int,
    flashText: String,
    contentDescription: String,
    contentScale: ContentScale,
    testTagName: String,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val alphaAnim = remember(triggerKey) { Animatable(0f) }
    val scaleAnim = remember(triggerKey) { Animatable(1.12f) }

    LaunchedEffect(triggerKey) {
        alphaAnim.snapTo(1f)
        scaleAnim.snapTo(1.14f)
        scaleAnim.animateTo(
            targetValue = 1.0f,
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
        )
        delay(180)
        alphaAnim.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 150)
        )
        onFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .alpha(alphaAnim.value)
            .background(ObsidianBlack)
            .testTag(testTagName),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            CrimsonPrimary.copy(alpha = 0.42f),
                            ObsidianBlack
                        )
                    )
                )
        )

        Image(
            painter = painterResource(id = drawableRes),
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = Modifier
                .fillMaxSize()
                .scale(scaleAnim.value)
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            CrimsonPrimary.copy(alpha = 0.12f),
                            Color.Black.copy(alpha = 0.56f)
                        )
                    )
                )
        )

        Text(
            text = flashText,
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = if (flashText.length > 6) 54.sp else 68.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 5.sp,
                shadow = Shadow(
                    color = CrimsonBright,
                    offset = Offset(0f, 0f),
                    blurRadius = 28f
                )
            ),
            color = Color.White,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 88.dp)
                .scale(scaleAnim.value)
        )
    }
}
