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
import androidx.compose.ui.graphics.drawscope.Stroke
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
    // 0 = 4-pt sparkle, 1 = 8-pt sunburst, 2 = diamond prism, 3 = curling metallic ribbon, 4 = 6-pt snowflake / bauble
    val shapeKind: Int
)

private data class FountainSpark(
    val leftSide: Boolean,
    val vxFrac: Float,
    val vyFrac: Float,
    val delaySec: Float,
    val speedScale: Float,
    val sizePx: Float,
    val color: Color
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
    modifier: Modifier = Modifier,
    christmasMode: Boolean = true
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

    val paillettes = remember(isBoss, christmasMode) {
        val rng = Random(if (isBoss) 9901 else 4407)
        val palette = if (christmasMode) {
            listOf(
                GoldBright,
                Color(0xFFFFF8B8),
                RubyHeart,
                EmeraldBuilt,
                Color(0xFF38BDF8),
                Color(0xFFF472B6),
                Color(0xFF6EE7B7),
                Color.White,
                Color(0xFFFFD166)
            )
        } else {
            listOf(
                GoldBright,
                Color(0xFFFFF59D),
                EmeraldBuilt,
                Color(0xFF38BDF8),
                Color(0xFFF472B6),
                Color(0xFFA78BFA),
                RubyHeart,
                Color.White
            )
        }
        val count = if (christmasMode) 240 else 180
        List(count) { idx ->
            GlitterPaillette(
                startX = rng.nextFloat(),
                startY = -0.05f - rng.nextFloat() * 1.05f,
                fallSpeed = 0.22f + rng.nextFloat() * 0.38f,
                swayAmplitude = 0.015f + rng.nextFloat() * 0.05f,
                swayFreq = 1.8f + rng.nextFloat() * 4.8f,
                swayPhase = rng.nextFloat() * (2f * PI.toFloat()),
                spinSpeed = (if (rng.nextBoolean()) 1f else -1f) * (100f + rng.nextFloat() * 260f),
                twinkleFreq = 4f + rng.nextFloat() * 11f,
                baseSize = 7.5f + rng.nextFloat() * 13f,
                color = palette[idx % palette.size],
                shapeKind = if (christmasMode) idx % 5 else idx % 4
            )
        }
    }

    val fountainSparks = remember(christmasMode) {
        val rng = Random(1225)
        val colors = listOf(GoldBright, Color(0xFFFFF8B8), RubyHeart, EmeraldBuilt, Color(0xFFBAE6FD), Color.White)
        List(90) { idx ->
            val left = idx % 2 == 0
            FountainSpark(
                leftSide = left,
                vxFrac = (if (left) 1f else -1f) * (0.08f + rng.nextFloat() * 0.42f),
                vyFrac = -(0.65f + rng.nextFloat() * 0.65f),
                delaySec = (idx / 2) * 0.035f,
                speedScale = 0.85f + rng.nextFloat() * 0.45f,
                sizePx = 5f + rng.nextFloat() * 7f,
                color = colors[idx % colors.size]
            )
        }
    }

    val bursts = remember(isBoss, christmasMode) {
        listOf(
            FireworkBurst(0.06f, 0.20f, 0.18f, GoldBright, Color.White, 0.25f, 28, 0.1f),
            FireworkBurst(0.28f, 0.80f, 0.20f, RubyHeart, Color(0xFFFFF8B8), 0.27f, 30, 1.3f),
            FireworkBurst(0.55f, 0.50f, 0.13f, EmeraldBuilt, GoldBright, 0.29f, 32, 2.7f),
            FireworkBurst(0.84f, 0.16f, 0.48f, Color(0xFF38BDF8), Color(0xFFFFF59D), 0.26f, 28, 4.1f),
            FireworkBurst(1.12f, 0.84f, 0.50f, Color(0xFFF472B6), GoldBright, 0.27f, 28, 5.4f),
            FireworkBurst(1.40f, 0.34f, 0.32f, GoldBright, RubyHeart, 0.28f, 30, 6.2f),
            FireworkBurst(1.66f, 0.68f, 0.30f, Color(0xFF6EE7B7), Color.White, 0.28f, 30, 7.1f),
            FireworkBurst(1.92f, 0.50f, 0.23f, GoldBright, Color(0xFF38BDF8), 0.32f, 36, 8.3f),
            FireworkBurst(2.16f, 0.25f, 0.68f, if (isBoss) RubyHeart else EmeraldBuilt, GoldBright, 0.25f, 28, 9.0f),
            FireworkBurst(2.34f, 0.75f, 0.66f, Color(0xFFA78BFA), Color.White, 0.26f, 28, 9.8f)
        )
    }

    val reusablePath = remember { Path() }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val t = elapsedSeconds

        // 1. Fireworks explosions (10 staggered bursts with glowing halo rings)
        for (burst in bursts) {
            val cycleT = t - burst.triggerTimeSec
            if (cycleT in 0f..1.55f) {
                drawFireworkBurst(reusablePath, burst, cycleT, w, h)
            }
        }

        // 2. Dual corner rising golden glitter fountain sparks
        for (spark in fountainSparks) {
            val localT = (t - spark.delaySec)
            if (localT >= 0f) {
                val period = 1.65f
                val phaseT = (localT % period) * spark.speedScale
                val norm = (phaseT / period).coerceIn(0f, 1f)
                val originX = if (spark.leftSide) w * 0.08f else w * 0.92f
                val originY = h * 0.96f
                val sx = originX + spark.vxFrac * w * phaseT
                val sy = originY + spark.vyFrac * h * phaseT + (0.48f * h * phaseT * phaseT)
                val alpha = (1f - norm * norm).coerceIn(0f, 1f)
                if (alpha > 0.05f) {
                    drawFourPointSparkle(
                        path = reusablePath,
                        center = Offset(sx, sy),
                        radius = spark.sizePx * (1.1f - 0.35f * norm),
                        color = spark.color.copy(alpha = (alpha * 0.95f).coerceIn(0f, 1f))
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = (alpha * 0.75f).coerceIn(0f, 1f)),
                        radius = (spark.sizePx * 0.24f).coerceAtLeast(1.4f),
                        center = Offset(sx, sy)
                    )
                }
            }
        }

        // 3. Dense falling & shimmering paillettes, metallic ribbons, sunbursts & snowflakes
        for (p in paillettes) {
            val rawY = p.startY + t * p.fallSpeed
            val wrappedY = if (rawY > 1.08f) ((rawY + 0.08f) % 1.16f) - 0.08f else rawY
            val cx = (p.startX + sin(t * p.swayFreq + p.swayPhase) * p.swayAmplitude) * w
            val cy = wrappedY * h
            val shimmer = (0.55f + 0.45f * sin(t * p.twinkleFreq + p.swayPhase)).coerceIn(0.30f, 1f)
            val angle = t * p.spinSpeed + p.swayPhase * 40f

            rotate(degrees = angle, pivot = Offset(cx, cy)) {
                val sz = p.baseSize * (0.85f + 0.32f * shimmer)
                when (p.shapeKind) {
                    0 -> {
                        drawFourPointSparkle(reusablePath, Offset(cx, cy), sz, p.color.copy(alpha = shimmer))
                        drawCircle(Color.White.copy(alpha = (shimmer * 0.85f).coerceIn(0f, 1f)), radius = sz * 0.16f, center = Offset(cx, cy))
                    }
                    1 -> {
                        drawSunburstSparkle(reusablePath, Offset(cx, cy), sz * 1.05f, p.color.copy(alpha = shimmer))
                    }
                    2 -> {
                        drawDiamondPaillette(reusablePath, Offset(cx, cy), sz, p.color.copy(alpha = (shimmer * 0.95f).coerceIn(0f, 1f)))
                    }
                    3 -> {
                        val widthScale = 0.32f + 0.68f * absCos(t * 7f + p.swayPhase)
                        drawRect(
                            color = p.color.copy(alpha = (shimmer * 0.94f).coerceIn(0f, 1f)),
                            topLeft = Offset(cx - sz * 0.65f, cy - sz * 0.25f * widthScale),
                            size = Size(sz * 1.3f, (sz * 0.50f * widthScale).coerceAtLeast(2.2f))
                        )
                    }
                    else -> {
                        if (p.color == Color.White || p.color == Color(0xFF38BDF8)) {
                            drawSnowflakeCrystal(Offset(cx, cy), sz * 0.9f, Color.White.copy(alpha = (shimmer * 0.92f).coerceIn(0f, 1f)))
                        } else {
                            drawCircle(
                                color = p.color.copy(alpha = (shimmer * 0.92f).coerceIn(0f, 1f)),
                                radius = sz * 0.45f,
                                center = Offset(cx, cy)
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = (shimmer * 0.7f).coerceIn(0f, 1f)),
                                radius = sz * 0.14f,
                                center = Offset(cx - sz * 0.15f, cy - sz * 0.15f)
                            )
                        }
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
    path: Path,
    burst: FireworkBurst,
    localT: Float,
    w: Float,
    h: Float
) {
    val dur = 1.55f
    val progress = (localT / dur).coerceIn(0f, 1f)
    val easeOut = 1f - (1f - progress).pow(3f)
    val fade = (1f - progress).pow(1.30f).coerceIn(0f, 1f)
    val origin = Offset(burst.centerX * w, burst.centerY * h)
    val maxR = minOf(w, h) * burst.maxRadiusFrac

    if (progress < 0.35f) {
        val flashAlpha = ((1f - progress / 0.35f) * 0.88f).coerceIn(0f, 1f)
        drawCircle(
            color = Color.White.copy(alpha = flashAlpha),
            radius = maxR * 0.22f * (progress / 0.35f + 0.2f),
            center = origin
        )
        drawCircle(
            color = burst.primaryColor.copy(alpha = (flashAlpha * 0.65f).coerceIn(0f, 1f)),
            radius = maxR * 0.65f * easeOut,
            center = origin,
            style = Stroke(width = 3.5f)
        )
    }

    for (i in 0 until burst.rayCount) {
        val angle = ((i.toFloat() / burst.rayCount.toFloat()) * 2f * PI.toFloat()) + burst.seedOffset
        val speedScale = 0.72f + 0.36f * ((sin(i * 3.7f + burst.seedOffset) + 1f) * 0.5f)
        val dist = maxR * easeOut * speedScale
        val gravityDrop = (maxR * 0.24f) * progress * progress

        val head = Offset(
            origin.x + cos(angle) * dist,
            origin.y + sin(angle) * dist + gravityDrop
        )
        val tailDist = dist * 0.50f
        val tail = Offset(
            origin.x + cos(angle) * tailDist,
            origin.y + sin(angle) * tailDist + gravityDrop * 0.55f
        )

        val rayColor = if (i % 2 == 0) burst.primaryColor else burst.secondaryColor
        drawLine(
            color = rayColor.copy(alpha = (fade * 0.85f).coerceIn(0f, 1f)),
            start = tail,
            end = head,
            strokeWidth = 4.5f * (1f - progress * 0.45f),
            cap = StrokeCap.Round
        )
        drawCircle(
            color = Color.White.copy(alpha = fade),
            radius = (4.8f - progress * 2.2f).coerceAtLeast(1.5f),
            center = head
        )

        if (progress > 0.25f && i % 2 == 0) {
            val subProgress = ((progress - 0.25f) / 0.75f).coerceIn(0f, 1f)
            val subFade = (fade * (1f - subProgress * 0.45f)).coerceIn(0f, 1f)
            val subAngle = angle + 0.35f * sin(i + localT * 12f)
            val sparklePos = Offset(
                head.x + cos(subAngle) * (maxR * 0.14f * subProgress),
                head.y + sin(subAngle) * (maxR * 0.14f * subProgress)
            )
            drawFourPointSparkle(path, sparklePos, 7.8f * subFade + 2.2f, burst.secondaryColor.copy(alpha = subFade))
        }
    }
}

private fun DrawScope.drawFourPointSparkle(path: Path, center: Offset, radius: Float, color: Color) {
    val inner = radius * 0.26f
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

private fun DrawScope.drawSunburstSparkle(path: Path, center: Offset, radius: Float, color: Color) {
    drawFourPointSparkle(path, center, radius, color)
    rotate(degrees = 45f, pivot = center) {
        drawFourPointSparkle(path, center, radius * 0.72f, Color.White.copy(alpha = (color.alpha * 0.88f).coerceIn(0f, 1f)))
    }
}

private fun DrawScope.drawDiamondPaillette(path: Path, center: Offset, sizePx: Float, color: Color) {
    path.reset()
    path.moveTo(center.x, center.y - sizePx * 0.65f)
    path.lineTo(center.x + sizePx * 0.45f, center.y)
    path.lineTo(center.x, center.y + sizePx * 0.65f)
    path.lineTo(center.x - sizePx * 0.45f, center.y)
    path.close()
    drawPath(path = path, color = color)
}

private fun DrawScope.drawSnowflakeCrystal(center: Offset, radius: Float, color: Color) {
    for (k in 0 until 3) {
        val angle = k * (PI.toFloat() / 3f)
        val dx = cos(angle) * radius
        val dy = sin(angle) * radius
        drawLine(
            color = color,
            start = Offset(center.x - dx, center.y - dy),
            end = Offset(center.x + dx, center.y + dy),
            strokeWidth = 2.0f,
            cap = StrokeCap.Round
        )
    }
}
