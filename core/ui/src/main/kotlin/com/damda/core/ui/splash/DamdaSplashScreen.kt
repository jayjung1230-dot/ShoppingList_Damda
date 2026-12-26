package com.damda.core.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.damda.core.ui.theme.DamdaColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Native Jetpack Compose port of docs/assets/damda_splash_animation.html.
 * Renders the ambient indigo glow, dual interlocking geometric "D" stroke drawing,
 * expanding hairline ripple ring, staggered "Damda" wordmark reveal, and "CURATED LIVING" tagline.
 */
@Composable
fun DamdaSplashScreen(
    onSplashFinished: () -> Unit,
) {
    val strokeEase = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
    val editorialEase = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

    val outerStroke = remember { Animatable(0f) }
    val innerStroke = remember { Animatable(0f) }
    val interlockShift = remember { Animatable(0f) }
    val rippleProgress = remember { Animatable(0f) }
    val letters = remember { listOf("D", "a", "m", "d", "a") }
    val letterAlphas = remember { letters.map { Animatable(0f) } }
    val taglineAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        // Total animation completes at 1,000ms (1.0s), then holds for 500ms (0.5s) before entering the app.
        launch {
            delay(50)
            outerStroke.animateTo(1f, tween(durationMillis = 500, easing = strokeEase))
        }
        launch {
            delay(130)
            innerStroke.animateTo(1f, tween(durationMillis = 500, easing = strokeEase))
        }
        launch {
            delay(380)
            interlockShift.animateTo(1f, tween(durationMillis = 350, easing = FastOutSlowInEasing))
        }
        launch {
            delay(480)
            rippleProgress.animateTo(1f, tween(durationMillis = 520, easing = editorialEase))
        }
        letterAlphas.forEachIndexed { index, anim ->
            launch {
                delay(500L + index * 40L)
                anim.animateTo(1f, tween(durationMillis = 280, easing = editorialEase))
            }
        }
        launch {
            delay(720)
            taglineAlpha.animateTo(0.45f, tween(durationMillis = 280))
        }
        // 1,000ms animation + 500ms hold delay = 1,500ms total
        delay(1500)
        onSplashFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DamdaColors.SoftOffWhite),
        contentAlignment = Alignment.Center,
    ) {
        // Subtle Ambient Indigo Glow Orbs
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x141D2B53), Color.Transparent),
                    center = Offset(size.width * 0.9f, size.height * 0.08f),
                    radius = size.minDimension * 0.65f,
                ),
                radius = size.minDimension * 0.65f,
                center = Offset(size.width * 0.9f, size.height * 0.08f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x102D3E75), Color.Transparent),
                    center = Offset(size.width * 0.1f, size.height * 0.92f),
                    radius = size.minDimension * 0.7f,
                ),
                radius = size.minDimension * 0.7f,
                center = Offset(size.width * 0.1f, size.height * 0.92f),
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Geometric Interlocking "D" Symbol + Hairline Ripple Ring
            Canvas(modifier = Modifier.size(120.dp)) {
                val scale = size.width / 120f
                val strokeWidthPx = 4.2f * scale
                val shiftPx = 2.5f * scale * interlockShift.value

                // Expanding Hairline Ripple Ring
                if (rippleProgress.value > 0f) {
                    val radius = (38f + 50f * rippleProgress.value) * scale
                    val alpha = (1f - rippleProgress.value) * 0.28f
                    drawCircle(
                        color = DamdaColors.DeepIndigo.copy(alpha = alpha),
                        radius = radius,
                        style = Stroke(width = 1.2f * scale),
                    )
                }

                // Outer "D" Path
                val outerPath = Path().apply {
                    moveTo(28f * scale, 24f * scale)
                    lineTo(54f * scale, 24f * scale)
                    cubicTo(82f * scale, 24f * scale, 96f * scale, 40f * scale, 96f * scale, 60f * scale)
                    cubicTo(96f * scale, 80f * scale, 82f * scale, 96f * scale, 54f * scale, 96f * scale)
                    lineTo(28f * scale, 96f * scale)
                    close()
                }
                val outerSegment = Path()
                PathMeasure().apply {
                    setPath(outerPath, false)
                    getSegment(0f, length * outerStroke.value, outerSegment, true)
                }
                withTransform({ translate(left = -shiftPx, top = shiftPx) }) {
                    drawPath(
                        path = outerSegment,
                        color = DamdaColors.DeepIndigo,
                        style = Stroke(
                            width = strokeWidthPx,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }

                // Inner Interlocking "D" Path
                val innerPath = Path().apply {
                    moveTo(38f * scale, 16f * scale)
                    lineTo(60f * scale, 16f * scale)
                    cubicTo(85f * scale, 16f * scale, 102f * scale, 35f * scale, 102f * scale, 58f * scale)
                    cubicTo(102f * scale, 81f * scale, 85f * scale, 100f * scale, 60f * scale, 100f * scale)
                    lineTo(38f * scale, 100f * scale)
                    close()
                }
                val innerSegment = Path()
                PathMeasure().apply {
                    setPath(innerPath, false)
                    getSegment(0f, length * innerStroke.value, innerSegment, true)
                }
                withTransform({ translate(left = shiftPx, top = -shiftPx) }) {
                    drawPath(
                        path = innerSegment,
                        color = DamdaColors.DeepIndigo,
                        style = Stroke(
                            width = strokeWidthPx,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Wordmark: Damda (staggered letter reveal)
            Row(horizontalArrangement = Arrangement.spacedBy(1.5.dp)) {
                letters.forEachIndexed { index, ch ->
                    val progress = letterAlphas[index].value
                    Text(
                        text = ch,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Normal,
                        color = DamdaColors.DeepIndigo,
                        modifier = Modifier.graphicsLayer {
                            alpha = progress
                            translationY = (1f - progress) * 24f
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "CURATED LIVING",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.6.sp,
                color = DamdaColors.DeepIndigo.copy(alpha = taglineAlpha.value),
            )
        }
    }
}
