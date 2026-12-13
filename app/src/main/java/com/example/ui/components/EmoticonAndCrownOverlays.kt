package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.LinearEasing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.audio.LocalAtelierAudio
import com.example.data.model.ArchitectRank
import com.example.data.model.LeaderboardLeague
import com.example.ui.theme.GoldBright
import com.example.ui.theme.SapphireDeep
import com.example.ui.theme.SapphireRoyal
import kotlin.math.cos
import kotlin.math.sin

enum class EmoticonMotion {
    CLAP,
    CELEBRATE,
    BOUNCE,
    WOBBLE,
    PULSE
}

data class EmoticonPopupEvent(
    val id: Long,
    val emoji: String,
    val label: String,
    val tier: Int,
    val accentHex: Long,
    val motion: EmoticonMotion = EmoticonMotion.BOUNCE
)

@Composable
fun GameplayEmoticonOverlay(
    event: EmoticonPopupEvent?,
    modifier: Modifier = Modifier
) {
    val audio = LocalAtelierAudio.current
    val entryScale = remember { Animatable(0.55f) }
    LaunchedEffect(event?.id) {
        if (event != null) {
            audio?.playEmoticonSfx(event.tier)
            entryScale.snapTo(0.52f)
            entryScale.animateTo(
                targetValue = 1.0f,
                animationSpec = spring(dampingRatio = 0.42f, stiffness = 420f)
            )
        }
    }

    val motionTransition = rememberInfiniteTransition(label = "emoticonActionMotion")
    val clapScale by motionTransition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(250, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "clapScale"
    )
    val tiltSwing by motionTransition.animateFloat(
        initialValue = -16f,
        targetValue = 16f,
        animationSpec = infiniteRepeatable(
            animation = tween(290, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tiltSwing"
    )
    val hopOffset by motionTransition.animateFloat(
        initialValue = -11f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(320, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hopOffset"
    )
    val wobbleX by motionTransition.animateFloat(
        initialValue = -7f,
        targetValue = 7f,
        animationSpec = infiniteRepeatable(
            animation = tween(180, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wobbleX"
    )
    val sparkAngle by motionTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sparkAngle"
    )

    AnimatedVisibility(
        visible = event != null,
        enter = fadeIn(tween(130)) + scaleIn(initialScale = 0.65f),
        exit = fadeOut(tween(240)) + scaleOut(targetScale = 0.82f),
        modifier = modifier
    ) {
        if (event != null) {
            val accent = Color(event.accentHex)
            val emojiScaleX: Float
            val emojiScaleY: Float
            val emojiRotation: Float
            val emojiTransX: Float
            val emojiTransY: Float

            when (event.motion) {
                EmoticonMotion.CLAP -> {
                    emojiScaleX = clapScale
                    emojiScaleY = 2.08f - clapScale * 0.92f
                    emojiRotation = tiltSwing * 0.95f
                    emojiTransX = wobbleX * 0.45f
                    emojiTransY = hopOffset * 0.7f
                }
                EmoticonMotion.CELEBRATE -> {
                    emojiScaleX = clapScale * 1.04f
                    emojiScaleY = clapScale * 1.04f
                    emojiRotation = tiltSwing * 1.15f
                    emojiTransX = 0f
                    emojiTransY = hopOffset * 1.15f
                }
                EmoticonMotion.BOUNCE -> {
                    emojiScaleX = if (hopOffset < -3f) 0.94f else 1.12f
                    emojiScaleY = if (hopOffset < -3f) 1.14f else 0.92f
                    emojiRotation = tiltSwing * 0.35f
                    emojiTransX = 0f
                    emojiTransY = hopOffset
                }
                EmoticonMotion.WOBBLE -> {
                    emojiScaleX = 1.05f
                    emojiScaleY = 1.05f
                    emojiRotation = tiltSwing * 0.85f
                    emojiTransX = wobbleX
                    emojiTransY = 0f
                }
                EmoticonMotion.PULSE -> {
                    emojiScaleX = 0.96f + (clapScale - 0.90f) * 0.65f
                    emojiScaleY = 0.96f + (clapScale - 0.90f) * 0.65f
                    emojiRotation = tiltSwing * 0.25f
                    emojiTransX = 0f
                    emojiTransY = hopOffset * 0.35f
                }
            }

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = SapphireDeep.copy(alpha = 0.94f),
                border = BorderStroke(2.dp, accent.copy(alpha = 0.92f)),
                shadowElevation = 14.dp,
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = entryScale.value
                        scaleY = entryScale.value
                    }
                    .testTag("gameplay_emoticon_popup")
            ) {
                Row(
                    modifier = Modifier
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    accent.copy(alpha = 0.20f),
                                    SapphireRoyal.copy(alpha = 0.92f),
                                    SapphireDeep.copy(alpha = 0.96f)
                                )
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier.size(60.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(60.dp)) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(accent.copy(alpha = 0.42f), Color.Transparent),
                                    center = Offset(cx, cy),
                                    radius = size.minDimension * 0.50f
                                ),
                                radius = size.minDimension * 0.50f,
                                center = Offset(cx, cy)
                            )
                            val sparkCount = if (event.motion == EmoticonMotion.CELEBRATE || event.motion == EmoticonMotion.CLAP) 6 else 4
                            for (i in 0 until sparkCount) {
                                val rad = ((sparkAngle + i * (360f / sparkCount)) * Math.PI / 180.0)
                                val dist = size.minDimension * 0.41f
                                val sx = cx + (cos(rad) * dist).toFloat()
                                val sy = cy + (sin(rad) * dist).toFloat()
                                drawCircle(
                                    color = if (i % 2 == 0) GoldBright else accent,
                                    radius = if (i % 2 == 0) 2.8.dp.toPx() else 2.dp.toPx(),
                                    center = Offset(sx, sy)
                                )
                            }
                        }
                        Text(
                            text = event.emoji,
                            fontSize = 42.sp,
                            modifier = Modifier.graphicsLayer {
                                scaleX = emojiScaleX
                                scaleY = emojiScaleY
                                rotationZ = emojiRotation
                                translationX = emojiTransX * density
                                translationY = emojiTransY * density
                            }
                        )
                    }
                    Text(
                        text = event.label,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = accent
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun RankUpCrownDialog(
    rank: ArchitectRank,
    onDismiss: () -> Unit
) {
    val pulse = rememberInfiniteTransition(label = "crownPulse")
    val crownScale by pulse.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "crownScale"
    )
    val haloAlpha by pulse.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "haloAlpha"
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = SapphireDeep,
            border = BorderStroke(2.dp, GoldBright),
            shadowElevation = 18.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("rank_up_crown_dialog")
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(SapphireRoyal, SapphireDeep)
                        )
                    )
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.size(116.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(
                        modifier = Modifier
                            .size(112.dp)
                            .graphicsLayer {
                                scaleX = crownScale
                                scaleY = crownScale
                            }
                    ) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    GoldBright.copy(alpha = haloAlpha * 0.45f),
                                    Color.Transparent
                                ),
                                center = Offset(cx, cy),
                                radius = size.minDimension * 0.52f
                            ),
                            radius = size.minDimension * 0.52f,
                            center = Offset(cx, cy)
                        )
                        // Confetti sparkles around crown
                        for (i in 0 until 8) {
                            val angle = (i * 45.0) * Math.PI / 180.0
                            val r = size.minDimension * 0.42f
                            val px = cx + (cos(angle) * r).toFloat()
                            val py = cy + (sin(angle) * r).toFloat()
                            drawCircle(
                                color = if (i % 2 == 0) Color(0xFF00F5D4) else GoldBright,
                                radius = 4.dp.toPx(),
                                center = Offset(px, py)
                            )
                        }
                        // Imperial Crown silhouette
                        val crownPath = Path().apply {
                            moveTo(cx - size.width * 0.30f, cy + size.height * 0.18f)
                            lineTo(cx - size.width * 0.34f, cy - size.height * 0.14f)
                            lineTo(cx - size.width * 0.15f, cy + size.height * 0.02f)
                            lineTo(cx, cy - size.height * 0.24f)
                            lineTo(cx + size.width * 0.15f, cy + size.height * 0.02f)
                            lineTo(cx + size.width * 0.34f, cy - size.height * 0.14f)
                            lineTo(cx + size.width * 0.30f, cy + size.height * 0.18f)
                            close()
                        }
                        drawPath(
                            path = crownPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(Color(0xFFFFF3B0), GoldBright, Color(0xFFB6831B))
                            )
                        )
                        drawPath(
                            path = crownPath,
                            color = Color(0xFFFFFAE0),
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        // Crown jewels
                        drawCircle(Color(0xFFFF2A85), radius = 4.5.dp.toPx(), center = Offset(cx, cy - size.height * 0.01f))
                        drawCircle(Color(0xFF00F5D4), radius = 3.5.dp.toPx(), center = Offset(cx - size.width * 0.18f, cy + size.height * 0.06f))
                        drawCircle(Color(0xFF00F5D4), radius = 3.5.dp.toPx(), center = Offset(cx + size.width * 0.18f, cy + size.height * 0.06f))
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "NOUVEAU RANG ATTEINT !",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        color = GoldBright,
                        letterSpacing = 1.2.sp
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Félicitations ! Vous avez atteint le rang ${rank.tierNumber}/${com.example.data.model.WorldCatalog.totalRanksCount} :",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = Color.White.copy(alpha = 0.9f)
                    ),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = rank.title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFFFF3B0)
                    ),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Continuez votre ascension à travers les 1 000 mondes de l'Atelier !",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = Color.White.copy(alpha = 0.78f)
                    ),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoldBright,
                        contentColor = SapphireDeep
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("rank_up_continue_button")
                ) {
                    Text(
                        text = "Continuer",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                    )
                }
            }
        }
    }
}

@Composable
fun LeaguePromotionDialog(
    league: LeaderboardLeague,
    onViewLeaderboard: () -> Unit,
    onDismiss: () -> Unit
) {
    val audio = LocalAtelierAudio.current
    val primaryColor = Color(league.primaryHex)
    val secondaryColor = Color(league.secondaryHex)
    val accentColor = Color(league.accentHex)
    val borderColor = Color(league.borderHex)
    val surfaceTintColor = Color(league.surfaceTintHex)
    val onAccentColor = Color(league.onAccentHex)

    val entryScale = remember { Animatable(0.76f) }
    LaunchedEffect(league.index) {
        audio?.playEmoticonSfx(5)
        entryScale.snapTo(0.76f)
        entryScale.animateTo(
            targetValue = 1.0f,
            animationSpec = spring(dampingRatio = 0.56f, stiffness = 340f)
        )
    }

    val motion = rememberInfiniteTransition(label = "leaguePromotionMotion")
    val rayRotation by motion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(16_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rayRotation"
    )
    val emblemScale by motion.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(1050, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "emblemScale"
    )
    val haloPulse by motion.animateFloat(
        initialValue = 0.48f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "haloPulse"
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = surfaceTintColor,
            border = BorderStroke(2.5.dp, Brush.linearGradient(listOf(accentColor, borderColor, accentColor))),
            shadowElevation = 24.dp,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = entryScale.value
                    scaleY = entryScale.value
                }
                .testTag("league_promotion_dialog")
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(secondaryColor, primaryColor, surfaceTintColor)
                        )
                    )
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accentColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, borderColor.copy(alpha = 0.7f))
                ) {
                    Text(
                        text = "ASCENSION DE CLASSEMENT",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = accentColor,
                            letterSpacing = 1.6.sp
                        ),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Box(
                    modifier = Modifier.size(150.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(150.dp)) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val maxR = size.minDimension * 0.5f

                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = haloPulse * 0.42f),
                                    borderColor.copy(alpha = haloPulse * 0.18f),
                                    Color.Transparent
                                ),
                                center = Offset(cx, cy),
                                radius = maxR
                            ),
                            radius = maxR,
                            center = Offset(cx, cy)
                        )

                        // Rotating celestial light rays
                        rotate(degrees = rayRotation, pivot = Offset(cx, cy)) {
                            for (i in 0 until 12) {
                                val deg = i * 30.0
                                val rad1 = (deg - 6.0) * Math.PI / 180.0
                                val rad2 = (deg + 6.0) * Math.PI / 180.0
                                val innerR = maxR * 0.25f
                                val outerR = maxR * 0.96f
                                val rayPath = Path().apply {
                                    moveTo(cx + (cos(rad1) * innerR).toFloat(), cy + (sin(rad1) * innerR).toFloat())
                                    lineTo(cx + (cos(rad1) * outerR).toFloat(), cy + (sin(rad1) * outerR).toFloat())
                                    lineTo(cx + (cos(rad2) * outerR).toFloat(), cy + (sin(rad2) * outerR).toFloat())
                                    lineTo(cx + (cos(rad2) * innerR).toFloat(), cy + (sin(rad2) * innerR).toFloat())
                                    close()
                                }
                                drawPath(
                                    path = rayPath,
                                    color = accentColor.copy(alpha = if (i % 2 == 0) 0.15f else 0.06f)
                                )
                            }
                        }

                        // Orbiting gem sparkles
                        for (i in 0 until 10) {
                            val angleRad = ((rayRotation * 1.4f) + i * 36.0) * Math.PI / 180.0
                            val dist = maxR * (if (i % 2 == 0) 0.85f else 0.72f)
                            val sx = cx + (cos(angleRad) * dist).toFloat()
                            val sy = cy + (sin(angleRad) * dist).toFloat()
                            drawCircle(
                                color = if (i % 2 == 0) accentColor else Color.White.copy(alpha = 0.9f),
                                radius = if (i % 2 == 0) 3.4.dp.toPx() else 2.2.dp.toPx(),
                                center = Offset(sx, sy)
                            )
                        }

                        // Heraldic Shield Crest
                        val shieldPath = Path().apply {
                            moveTo(cx, cy - maxR * 0.62f)
                            lineTo(cx + maxR * 0.48f, cy - maxR * 0.42f)
                            lineTo(cx + maxR * 0.42f, cy + maxR * 0.16f)
                            lineTo(cx, cy + maxR * 0.62f)
                            lineTo(cx - maxR * 0.42f, cy + maxR * 0.16f)
                            lineTo(cx - maxR * 0.48f, cy - maxR * 0.42f)
                            close()
                        }
                        drawPath(
                            path = shieldPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(secondaryColor, primaryColor, surfaceTintColor)
                            )
                        )
                        drawPath(
                            path = shieldPath,
                            brush = Brush.linearGradient(listOf(accentColor, Color.White, borderColor)),
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )

                        // Double golden laurel arc ring
                        drawCircle(
                            color = accentColor.copy(alpha = 0.55f),
                            radius = maxR * 0.68f,
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .graphicsLayer {
                                scaleX = emblemScale
                                scaleY = emblemScale
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = league.badgeIcon,
                            fontSize = 42.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Félicitations !",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor
                    ),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Votre talent vous ouvre les portes d'un nouveau groupe d'élite :",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = Color.White.copy(alpha = 0.90f)
                    ),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = primaryColor.copy(alpha = 0.85f),
                    border = BorderStroke(1.5.dp, borderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "${league.badgeIcon}  ${league.title}",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            ),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = league.motto,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = accentColor.copy(alpha = 0.95f)
                            ),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = {
                        audio?.playClick()
                        onViewLeaderboard()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = onAccentColor
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("league_promo_view_leaderboard_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.EmojiEvents,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Voir mon Classement",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = {
                        audio?.playClick()
                        onDismiss()
                    },
                    border = BorderStroke(1.dp, borderColor.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("league_promo_continue_button")
                ) {
                    Text(
                        text = "Continuer l'aventure",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}
