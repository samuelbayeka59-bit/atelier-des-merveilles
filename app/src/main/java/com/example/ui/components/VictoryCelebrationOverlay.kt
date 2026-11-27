package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.ui.theme.EmeraldBuilt
import com.example.ui.theme.GoldBright
import com.example.ui.theme.RubyHeart
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

private data class GlitterPaillette(
    val startX: Float,
    val startY: Float,
    val fallSpeed: Float,
    val swayAmplitude: Float,
    val swayFreq: Float,
    val swayPhase: Float,
    val spinSpeed: Float,
    val twinkleFreq: Float,
    val baseSize: Float,
    val color: Color,
    val shapeKind: Int // 0 = 4-point star, 1 = diamond prism, 2 = metallic ribbon
)

private data class FireworkBurst(
    val triggerTimeSec: Float,
    val centerX: Float,
    val centerY: Float,
    val primaryColor: Color,
    val secondaryColor: Color,
    val maxRadiusFrac: Float,
    val rayCount: Int,
    val seedOffset: Float
)

@Composable
fun VictoryCelebrationOverlay(
    visible: Boolean,
    isBoss: Boolean,
    modifier: Modifier = Modifier
) {
    if (!visible) return

    var elapsedSeconds by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(visible) {
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                elapsedSeconds = (now - startNanos) / 1_000_000_000f
            }
        }
    }

    val paillettes = remember(isBoss) {
        val rng = Random(if (isBoss) 9901 else 4407)
        val palette = listOf(
            GoldBright,
            Color(0xFFFFF59D),
            EmeraldBuilt,
            Color(0xFF38BDF8),
            Color(0xFFF472B6),
            Color(0xFFA78BFA),
            RubyHeart,
            Color.White
        )
        List(120) { idx ->
            GlitterPaillette(
                startX = rng.nextFloat(),
                startY = -0.05f - rng.nextFloat() * 0.95f,
                fallSpeed = 0.24f + rng.nextFloat() * 0.34f,
                swayAmplitude = 0.015f + rng.nextFloat() * 0.045f,
                swayFreq = 2.0f + rng.nextFloat() * 4.5f,
                swayPhase = rng.nextFloat() * (2f * PI.toFloat()),
                spinSpeed = (if (rng.nextBoolean()) 1f else -1f) * (110f + rng.nextFloat() * 240f),
                twinkleFreq = 4f + rng.nextFloat() * 10f,
                baseSize = 7f + rng.nextFloat() * 11f,
                color = palette[idx % palette.size],
                shapeKind = idx % 3
            )
        }
    }

    val bursts = remember(isBoss) {
        listOf(
            FireworkBurst(0.10f, 0.22f, 0.19f, GoldBright, Color.White, 0.24f, 26, 0.1f),
            FireworkBurst(0.46f, 0.78f, 0.21f, Color(0xFF38BDF8), Color(0xFFFFF59D), 0.27f, 28, 1.3f),
            FireworkBurst(0.90f, 0.50f, 0.14f, Color(0xFFF472B6), GoldBright, 0.28f, 30, 2.7f),
            FireworkBurst(1.36f, 0.18f, 0.56f, EmeraldBuilt, Color(0xFFFFF59D), 0.25f, 26, 4.1f),
            FireworkBurst(1.80f, 0.82f, 0.54f, if (isBoss) RubyHeart else Color(0xFFA78BFA), Color.White, 0.26f, 28, 5.4f),
            FireworkBurst(2.15f, 0.50f, 0.26f, GoldBright, Color(0xFF38BDF8), 0.30f, 32, 6.8f)
        )
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val t = elapsedSeconds

        // 1. Fireworks explosions (synced with multi-burst audio)
        for (burst in bursts) {
            val cycleT = t - burst.triggerTimeSec
            if (cycleT in 0f..1.45f) {
                drawFireworkBurst(burst, cycleT, w, h)
            }
        }

        // 2. Continuous falling & sparkling paillettes from top to bottom
        for (p in paillettes) {
            val rawY = p.startY + t * p.fallSpeed
            val wrappedY = if (rawY > 1.08f) ((rawY + 0.08f) % 1.16f) - 0.08f else rawY
            val cx = (p.startX + sin(t * p.swayFreq + p.swayPhase) * p.swayAmplitude) * w
            val cy = wrappedY * h
            val shimmer = (0.55f + 0.45f * sin(t * p.twinkleFreq + p.swayPhase)).coerceIn(0.25f, 1f)
            val angle = t * p.spinSpeed + p.swayPhase * 40f

            rotate(degrees = angle, pivot = Offset(cx, cy)) {
                val sz = p.baseSize * (0.85f + 0.25f * shimmer)
                when (p.shapeKind) {
                    0 -> drawFourPointSparkle(Offset(cx, cy), sz, p.color.copy(alpha = shimmer))
                    1 -> drawDiamondPaillette(Offset(cx, cy), sz, p.color.copy(alpha = shimmer * 0.95f))
                    else -> {
                        val widthScale = (0.35f + 0.65f * absCos(t * 6f + p.swayPhase))
                        drawRect(
                            color = p.color.copy(alpha = shimmer * 0.92f),
                            topLeft = Offset(cx - sz * 0.55f, cy - sz * 0.24f * widthScale),
                            size = Size(sz * 1.1f, (sz * 0.48f * widthScale).coerceAtLeast(2f))
                        )
                    }
                }
            }
        }
    }
}

private fun absCos(rad: Float): Float {
    val v = cos(rad)
    return if (v < 0f) -v else v
}

private fun DrawScope.drawFireworkBurst(
    burst: FireworkBurst,
    localT: Float,
    w: Float,
    h: Float
) {
    val dur = 1.45f
    val progress = (localT / dur).coerceIn(0f, 1f)
    val easeOut = 1f - (1f - progress).pow(3f)
    val fade = (1f - progress).pow(1.35f).coerceIn(0f, 1f)
    val origin = Offset(burst.centerX * w, burst.centerY * h)
    val maxR = minOf(w, h) * burst.maxRadiusFrac

    // Shockwave flash at center
    if (progress < 0.28f) {
        val flashAlpha = (1f - progress / 0.28f) * 0.85f
        drawCircle(
            color = Color.White.copy(alpha = flashAlpha),
            radius = maxR * 0.22f * (progress / 0.28f + 0.2f),
            center = origin
        )
    }

    // Expanding radial trails & shimmering ember heads
    for (i in 0 until burst.rayCount) {
        val angle = ((i.toFloat() / burst.rayCount.toFloat()) * 2f * PI.toFloat()) + burst.seedOffset
        val speedScale = 0.72f + 0.34f * ((sin(i * 3.7f + burst.seedOffset) + 1f) * 0.5f)
        val dist = maxR * easeOut * speedScale
        val gravityDrop = (maxR * 0.24f) * progress * progress

        val head = Offset(
            origin.x + cos(angle) * dist,
            origin.y + sin(angle) * dist + gravityDrop
        )
        val tailDist = dist * 0.52f
        val tail = Offset(
            origin.x + cos(angle) * tailDist,
            origin.y + sin(angle) * tailDist + gravityDrop * 0.55f
        )

        val rayColor = if (i % 2 == 0) burst.primaryColor else burst.secondaryColor
        drawLine(
            color = rayColor.copy(alpha = fade * 0.82f),
            start = tail,
            end = head,
            strokeWidth = 4.2f * (1f - progress * 0.5f),
            cap = StrokeCap.Round
        )
        drawCircle(
            color = Color.White.copy(alpha = fade),
            radius = (4.5f - progress * 2.2f).coerceAtLeast(1.4f),
            center = head
        )

        // Secondary crackle sparks in outer third
        if (progress > 0.30f && i % 3 == 0) {
            val subProgress = ((progress - 0.30f) / 0.70f).coerceIn(0f, 1f)
            val subFade = fade * (1f - subProgress * 0.5f)
            val subAngle = angle + 0.35f * sin(i + localT * 12f)
            val sparklePos = Offset(
                head.x + cos(subAngle) * (maxR * 0.12f * subProgress),
                head.y + sin(subAngle) * (maxR * 0.12f * subProgress)
            )
            drawFourPointSparkle(sparklePos, 7f * subFade + 2f, burst.secondaryColor.copy(alpha = subFade))
        }
    }
}

private fun DrawScope.drawFourPointSparkle(center: Offset, radius: Float, color: Color) {
    val inner = radius * 0.26f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path = path, color = color)
}

private fun DrawScope.drawDiamondPaillette(center: Offset, sizePx: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - sizePx * 0.65f)
        lineTo(center.x + sizePx * 0.45f, center.y)
        lineTo(center.x, center.y + sizePx * 0.65f)
        lineTo(center.x - sizePx * 0.45f, center.y)
        close()
    }
    drawPath(path = path, color = color)
}
