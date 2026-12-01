package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.EmeraldBuilt
import com.example.ui.theme.GoldBright
import com.example.ui.theme.RubyHeart
import com.example.ui.theme.SapphireDeep
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.cos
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
            Color(0xFFBAE6FD)
        )
        List(38) { idx ->
            val glitter = idx % 3 == 0
            AmbientWinterParticle(
                startX = rng.nextFloat(),
                startY = rng.nextFloat(),
                fallSpeed = if (glitter) (0.045f + rng.nextFloat() * 0.065f) else (0.032f + rng.nextFloat() * 0.055f),
                swayAmplitude = 0.012f + rng.nextFloat() * 0.025f,
                swayFreq = 0.7f + rng.nextFloat() * 1.4f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                radius = if (glitter) (4.5f + rng.nextFloat() * 5.5f) else (2.4f + rng.nextFloat() * 4.0f),
                isGlitter = glitter,
                color = if (glitter) glitterColors[idx % glitterColors.size] else Color.White,
                twinkleSpeed = 2.5f + rng.nextFloat() * 4.5f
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
            val twinkle = (0.42f + 0.58f * ((sin(t * p.twinkleSpeed + p.phase) + 1f) * 0.5f)).coerceIn(0f, 1f)

            if (p.isGlitter) {
                rotate(degrees = t * 55f + p.phase * 30f, pivot = Offset(cx, cy)) {
                    drawMiniChristmasSparkle(
                        path = sparklePath,
                        center = Offset(cx, cy),
                        radius = p.radius * (0.75f + 0.35f * twinkle),
                        color = p.color.copy(alpha = (0.68f * twinkle).coerceIn(0f, 1f))
                    )
                }
            } else {
                drawCircle(
                    color = p.color.copy(alpha = (0.42f * twinkle).coerceIn(0f, 1f)),
                    radius = p.radius,
                    center = Offset(cx, cy)
                )
                if (p.radius > 4.4f) {
                    drawSnowflakeArms(
                        center = Offset(cx, cy),
                        armLength = p.radius * 1.4f,
                        color = Color.White.copy(alpha = (0.36f * twinkle).coerceIn(0f, 1f))
                    )
                }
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

/**
 * Festive Home Hero Card featuring an illustrated Christmas Tree with glowing star,
 * ornaments, gifts, and instant controls for Christmas carols & festive gifts.
 */
@Composable
fun ChristmasHomeBannerCard(
    currentTrackTitle: String,
    badgeText: String,
    titleText: String,
    songLabel: String,
    nextSongBtnText: String,
    giftsBtnText: String,
    onNextChristmasSong: () -> Unit,
    onOpenWheel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var animTime by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        delay(220L)
        val startNanos = System.nanoTime()
        while (isActive) {
            animTime = (System.nanoTime() - startNanos) / 1_000_000_000f
            delay(45L)
        }
    }

    val reusablePath = remember { Path() }

    Card(
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF102430)),
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .border(
                width = 1.8.dp,
                brush = Brush.horizontalGradient(listOf(GoldBright, RubyHeart, EmeraldBuilt, GoldBright)),
                shape = RoundedCornerShape(24.dp)
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF0B2B1E),
                            Color(0xFF132238),
                            Color(0xFF2B1022)
                        )
                    )
                )
        ) {
            Canvas(
                modifier = Modifier.matchParentSize()
            ) {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) return@Canvas

                for (i in 0 until 16) {
                    val sx = ((i * 73 + 19) % 100) / 100f * w
                    val sy = ((i * 41 + 11) % 90) / 100f * h
                    val glow = (0.35f + 0.65f * ((sin(animTime * 3.4f + i * 1.1f) + 1f) * 0.5f)).coerceIn(0f, 1f)
                    drawMiniChristmasSparkle(
                        path = reusablePath,
                        center = Offset(sx, sy),
                        radius = 4.5f + (i % 3) * 2f,
                        color = GoldBright.copy(alpha = (0.45f * glow).coerceIn(0f, 1f))
                    )
                }

                val treeCenterX = w * 0.83f
                val treeTopY = h * 0.14f
                val treeBottomY = h * 0.83f
                val treeHeight = treeBottomY - treeTopY
                val maxHalfW = minOf(w * 0.15f, 68f)

                drawRect(
                    color = Color(0xFF6D4C41),
                    topLeft = Offset(treeCenterX - maxHalfW * 0.14f, treeBottomY - 4f),
                    size = Size(maxHalfW * 0.28f, h * 0.11f)
                )

                val tiers = listOf(
                    Triple(0.0f, 0.44f, 0.52f),
                    Triple(0.24f, 0.70f, 0.78f),
                    Triple(0.48f, 1.0f, 1.0f)
                )
                tiers.forEachIndexed { idx, (topFrac, botFrac, widthFrac) ->
                    val yTop = treeTopY + treeHeight * topFrac
                    val yBot = treeTopY + treeHeight * botFrac
                    val half = maxHalfW * widthFrac
                    reusablePath.reset()
                    reusablePath.moveTo(treeCenterX, yTop)
                    reusablePath.lineTo(treeCenterX + half, yBot)
                    reusablePath.lineTo(treeCenterX - half, yBot)
                    reusablePath.close()
                    drawPath(
                        path = reusablePath,
                        color = if (idx % 2 == 0) Color(0xFF15803D) else Color(0xFF166534)
                    )
                }

                val starPulse = (0.75f + 0.25f * sin(animTime * 4.5f)).coerceIn(0.4f, 1f)
                drawCircle(
                    color = GoldBright.copy(alpha = (0.32f * starPulse).coerceIn(0f, 1f)),
                    radius = 22f,
                    center = Offset(treeCenterX, treeTopY - 2f)
                )
                drawMiniChristmasSparkle(
                    path = reusablePath,
                    center = Offset(treeCenterX, treeTopY - 2f),
                    radius = 13f * starPulse,
                    color = GoldBright
                )

                val ornaments = listOf(
                    Triple(0.0f, 0.28f, RubyHeart),
                    Triple(-0.26f, 0.48f, GoldBright),
                    Triple(0.28f, 0.52f, Color(0xFF38BDF8)),
                    Triple(-0.42f, 0.72f, Color(0xFFF472B6)),
                    Triple(0.12f, 0.74f, RubyHeart),
                    Triple(0.46f, 0.80f, GoldBright),
                    Triple(-0.18f, 0.88f, Color(0xFFBAE6FD))
                )
                ornaments.forEachIndexed { i, (xOffFrac, yFrac, c) ->
                    val blink = (0.65f + 0.35f * sin(animTime * 4.0f + i * 1.4f)).coerceIn(0f, 1f)
                    val ox = treeCenterX + maxHalfW * xOffFrac
                    val oy = treeTopY + treeHeight * yFrac
                    drawCircle(color = c.copy(alpha = (0.35f * blink).coerceIn(0f, 1f)), radius = 9f, center = Offset(ox, oy))
                    drawCircle(color = c, radius = 4.6f, center = Offset(ox, oy))
                }

                drawRoundRect(
                    color = RubyHeart,
                    topLeft = Offset(treeCenterX - maxHalfW * 0.72f, treeBottomY - 2f),
                    size = Size(22f, 18f),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawRect(
                    color = GoldBright,
                    topLeft = Offset(treeCenterX - maxHalfW * 0.72f + 9f, treeBottomY - 2f),
                    size = Size(4f, 18f)
                )
                drawRoundRect(
                    color = Color(0xFF2563EB),
                    topLeft = Offset(treeCenterX + maxHalfW * 0.22f, treeBottomY + 2f),
                    size = Size(20f, 14f),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawRect(
                    color = Color.White,
                    topLeft = Offset(treeCenterX + maxHalfW * 0.22f + 8f, treeBottomY + 2f),
                    size = Size(4f, 14f)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = RubyHeart,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AcUnit,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleLarge,
                    color = GoldBright,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.fillMaxWidth(0.76f)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(0.76f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = Color(0xFF6EE7B7),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "$songLabel $currentTrackTitle",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onNextChristmasSong,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldBright,
                            contentColor = SapphireDeep
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("home_next_christmas_song_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = nextSongBtnText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenWheel,
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("home_christmas_gifts_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CardGiftcard,
                            contentDescription = null,
                            tint = GoldBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = giftsBtnText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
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

private fun DrawScope.drawSnowflakeArms(center: Offset, armLength: Float, color: Color) {
    for (k in 0 until 3) {
        val a = k * (PI.toFloat() / 3f)
        val dx = cos(a) * armLength
        val dy = sin(a) * armLength
        drawLine(
            color = color,
            start = Offset(center.x - dx, center.y - dy),
            end = Offset(center.x + dx, center.y + dy),
            strokeWidth = 1.6f,
            cap = StrokeCap.Round
        )
    }
}
