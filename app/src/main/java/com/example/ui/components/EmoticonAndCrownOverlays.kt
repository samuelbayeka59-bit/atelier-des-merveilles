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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.ArchitectRank
import com.example.ui.theme.GoldBright
import com.example.ui.theme.SapphireDeep
import com.example.ui.theme.SapphireRoyal
import kotlin.math.cos
import kotlin.math.sin

data class EmoticonPopupEvent(
    val id: Long,
    val emoji: String,
    val label: String,
    val tier: Int,
    val accentHex: Long
)

@Composable
fun GameplayEmoticonOverlay(
    event: EmoticonPopupEvent?,
    modifier: Modifier = Modifier
) {
    val scaleBounce = remember { Animatable(0.75f) }
    LaunchedEffect(event?.id) {
        if (event != null) {
            scaleBounce.snapTo(0.68f)
            scaleBounce.animateTo(
                targetValue = 1.0f,
                animationSpec = spring(dampingRatio = 0.48f, stiffness = 420f)
            )
        }
    }

    AnimatedVisibility(
        visible = event != null,
        enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.72f),
        exit = fadeOut(tween(240)) + scaleOut(targetScale = 0.85f),
        modifier = modifier
    ) {
        if (event != null) {
            val accent = Color(event.accentHex)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SapphireDeep.copy(alpha = 0.90f),
                border = BorderStroke(1.5.dp, accent.copy(alpha = 0.85f)),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = scaleBounce.value
                        scaleY = scaleBounce.value
                    }
                    .testTag("gameplay_emoticon_popup")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = event.emoji,
                        fontSize = 26.sp
                    )
                    Text(
                        text = event.label,
                        style = MaterialTheme.typography.titleSmall.copy(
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
                    text = "Félicitations ! Vous avez atteint le rang ${rank.tierNumber} :",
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
