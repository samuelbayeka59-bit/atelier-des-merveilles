package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.example.ui.theme.EmeraldBuilt
import com.example.ui.theme.GoldBright
import com.example.ui.theme.RubyHeart
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private data class AmbientWinterParticle(
    val startX: Float,
    val startY: Float,
    val fallSpeed: Float,
    val swayAmplitude: Float,
    val swayFreq: Float,
    val phase: Float,
    val radius: Float,
    val isGlitter: Boolean,
    val color: Color,
    val twinkleSpeed: Float
)

/**
 * Ambient non-interactive snowfall + shimmering gold/emerald/ruby glitter overlay.
 * Uses a throttled ~30fps ticker and pre-allocated Path so the UI thread never stalls.
 */
@Composable
fun ChristmasSnowAndGlitterOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    if (!visible) return

    var elapsedSeconds by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(visible) {
        delay(250L)
        val startNanos = System.nanoTime()
        while (isActive) {
            elapsedSeconds = (System.nanoTime() - startNanos) / 1_000_000_000f
            delay(33L)
        }
    }

    val particles = remember {
        val rng = Random(2512)
        val glitterColors = listOf(
            GoldBright,
            Color(0xFFFFF8C9),
            Color(0xFF6EE7B7),
            Color(0xFFFCA5A5),
            Color(0xFFBAE6FD),
            Color.White
        )
        List(44) { idx ->
            AmbientWinterParticle(
                startX = rng.nextFloat(),
                startY = rng.nextFloat(),
                fallSpeed = 0.042f + rng.nextFloat() * 0.068f,
                swayAmplitude = 0.014f + rng.nextFloat() * 0.028f,
                swayFreq = 0.8f + rng.nextFloat() * 1.5f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                radius = 4.2f + rng.nextFloat() * 5.8f,
                isGlitter = true,
                color = glitterColors[idx % glitterColors.size],
                twinkleSpeed = 2.8f + rng.nextFloat() * 4.8f
            )
        }
    }

    val sparklePath = remember { Path() }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val t = elapsedSeconds

        for (p in particles) {
            val cyFrac = ((p.startY + t * p.fallSpeed) % 1.06f) - 0.03f
            val cxFrac = p.startX + sin(t * p.swayFreq + p.phase) * p.swayAmplitude
            val cx = cxFrac * w
            val cy = cyFrac * h
            val twinkle = (0.45f + 0.55f * ((sin(t * p.twinkleSpeed + p.phase) + 1f) * 0.5f)).coerceIn(0f, 1f)

            rotate(degrees = t * 65f + p.phase * 30f, pivot = Offset(cx, cy)) {
                drawMiniChristmasSparkle(
                    path = sparklePath,
                    center = Offset(cx, cy),
                    radius = p.radius * (0.75f + 0.35f * twinkle),
                    color = p.color.copy(alpha = (0.76f * twinkle).coerceIn(0f, 1f))
                )
            }
        }
    }
}

/**
 * Compact twinkling string lights garland placed gracefully below the Top HUD bar.
 */
@Composable
fun ChristmasStringLightsBar(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    if (!visible) return

    var elapsedSeconds by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(visible) {
        delay(200L)
        val startNanos = System.nanoTime()
        while (isActive) {
            elapsedSeconds = (System.nanoTime() - startNanos) / 1_000_000_000f
            delay(45L)
        }
    }

    val bulbColors = remember {
        listOf(
            RubyHeart,
            GoldBright,
            EmeraldBuilt,
            Color(0xFF38BDF8),
            Color(0xFFF472B6)
        )
    }

    val wirePath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(26.dp)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF0A2E1F),
                        Color(0xFF132238),
                        Color(0xFF0A2E1F)
                    )
                )
            )
    ) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val count = 13
        val spacing = w / (count + 1)

        wirePath.reset()
        wirePath.moveTo(0f, 3f)
        for (i in 0..count) {
            val x1 = i * spacing
            val x2 = (i + 1) * spacing
            val midX = (x1 + x2) * 0.5f
            wirePath.quadraticTo(midX, h * 0.52f, x2.coerceAtMost(w), 4f)
        }
        drawPath(
            path = wirePath,
            color = Color(0xFF2B6B4F),
            style = Stroke(width = 3f, cap = StrokeCap.Round)
        )

        for (i in 1..count) {
            val bx = i * spacing
            val by = h * 0.45f
            val baseColor = bulbColors[i % bulbColors.size]
            val pulse = (0.55f + 0.45f * ((sin(elapsedSeconds * 3.8f + i * 0.9f) + 1f) * 0.5f)).coerceIn(0f, 1f)

            drawCircle(
                color = baseColor.copy(alpha = (0.34f * pulse).coerceIn(0f, 1f)),
                radius = 14f + 5f * pulse,
                center = Offset(bx, by + 5f)
            )
            drawRect(
                color = Color(0xFFD4AF37),
                topLeft = Offset(bx - 3.5f, by - 4f),
                size = Size(7f, 5f)
            )
            drawCircle(
                color = baseColor.copy(alpha = (0.80f + 0.20f * pulse).coerceIn(0f, 1f)),
                radius = 6.2f,
                center = Offset(bx, by + 5f)
            )
            drawCircle(
                color = Color.White.copy(alpha = (0.78f * pulse).coerceIn(0f, 1f)),
                radius = 2.2f,
                center = Offset(bx - 1.6f, by + 3.2f)
            )
        }
    }
}

private fun DrawScope.drawMiniChristmasSparkle(
    path: Path,
    center: Offset,
    radius: Float,
    color: Color
) {
    val inner = radius * 0.28f
    path.reset()
    path.moveTo(center.x, center.y - radius)
    path.lineTo(center.x + inner, center.y - inner)
    path.lineTo(center.x + radius, center.y)
    path.lineTo(center.x + inner, center.y + inner)
    path.lineTo(center.x, center.y + radius)
    path.lineTo(center.x - inner, center.y + inner)
    path.lineTo(center.x - radius, center.y)
    path.lineTo(center.x - inner, center.y - inner)
    path.close()
    drawPath(path = path, color = color)
}
