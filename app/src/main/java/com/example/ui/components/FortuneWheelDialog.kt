package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.audio.LocalAtelierAudio
import com.example.audio.LocalAtelierVoice
import com.example.audio.PraiseCue
import com.example.data.model.UserProfile
import com.example.data.model.WheelRewardSpec
import com.example.data.model.WorldCatalog
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAtelierStrings
import com.example.ui.theme.EmeraldBuilt
import com.example.ui.theme.GoldBright
import com.example.ui.theme.SapphireDeep
import com.example.ui.viewmodel.WheelUiState
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun FortuneWheelDialog(
    wheelState: WheelUiState,
    profile: UserProfile,
    onSpinClick: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!wheelState.isDialogVisible) return

    val now = System.currentTimeMillis()
    val todayDay = now / 86_400_000L
    val freeAvailable = profile.canSpinWheelFree(todayDay)
    val adsUsedToday = profile.wheelAdsUsedToday(todayDay)
    val adsRemaining = (UserProfile.MAX_WHEEL_ADS_PER_DAY - adsUsedToday).coerceAtLeast(0)

    val audio = LocalAtelierAudio.current
    val voice = LocalAtelierVoice.current
    val langState = LocalAppLanguage.current
    val strings = LocalAtelierStrings.current
    var targetAngle by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(wheelState.isSpinning, wheelState.targetSegment) {
        val seg = wheelState.targetSegment
        if (wheelState.isSpinning && seg != null) {
            val segCount = WorldCatalog.wheelSegments.size
            val sliceAngle = 360f / segCount
            val desiredOffset = 360f - (seg.index + 0.5f) * sliceAngle
            val baseRevs = ((targetAngle / 360f).toInt() + 5) * 360f
            targetAngle = baseRevs + desiredOffset
        }
    }

    LaunchedEffect(wheelState.isSpinning) {
        if (wheelState.isSpinning) {
            val delays = listOf(80L, 85L, 90L, 95L, 105L, 115L, 130L, 145L, 165L, 190L, 220L, 260L, 310L, 380L)
            for (d in delays) {
                audio?.playWheelTick()
                delay(d)
            }
        }
    }

    LaunchedEffect(wheelState.lastRewardWon) {
        val won = wheelState.lastRewardWon ?: return@LaunchedEffect
        if (won.index >= 6) {
            audio?.playJackpot()
            voice?.speakPraise(PraiseCue.LEGENDARY, langState.currentLanguage)
        } else {
            audio?.playGain()
            voice?.speakPraise(PraiseCue.GOOD, langState.currentLanguage)
        }
    }

    val animatedRotation by animateFloatAsState(
        targetValue = targetAngle,
        animationSpec = tween(durationMillis = 2700, easing = FastOutSlowInEasing),
        label = "wheel_spin_anim"
    )

    Dialog(
        onDismissRequest = { if (!wheelState.isSpinning) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = SapphireDeep),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .testTag("fortune_wheel_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = strings.dailyWheelTitle,
                                style = MaterialTheme.typography.headlineSmall,
                                color = GoldBright
                            )
                            Text(
                                text = when {
                                    freeAvailable -> strings.wheelFreeAvailable
                                    wheelState.pendingAdSpinUnlocked -> strings.wheelBonusReady
                                    adsRemaining > 0 -> strings.wheelAdsRemaining(adsRemaining)
                                    else -> strings.wheelAdsLimitReached
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFD2DCEB)
                            )
                        }
                        IconButton(
                            onClick = {
                                audio?.playClick()
                                onDismiss()
                            },
                            enabled = !wheelState.isSpinning
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = strings.closeBtn, tint = Color.White)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Wheel Canvas + Top Pointer
                    Box(
                        modifier = Modifier.size(268.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val diameter = size.minDimension - 16.dp.toPx()
                            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                            val wheelSize = Size(diameter, diameter)
                            val radius = diameter / 2f
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val segments = WorldCatalog.wheelSegments
                            val sweep = 360f / segments.size

                            rotate(degrees = animatedRotation, pivot = center) {
                                segments.forEachIndexed { idx, seg ->
                                    val start = idx * sweep - 90f
                                    drawArc(
                                        color = Color(seg.colorHex),
                                        startAngle = start,
                                        sweepAngle = sweep,
                                        useCenter = true,
                                        topLeft = topLeft,
                                        size = wheelSize
                                    )
                                    drawArc(
                                        color = GoldBright.copy(alpha = 0.65f),
                                        startAngle = start,
                                        sweepAngle = sweep,
                                        useCenter = true,
                                        topLeft = topLeft,
                                        size = wheelSize,
                                        style = Stroke(width = 2.dp.toPx())
                                    )

                                    // Draw readable radial label
                                    val midRad = Math.toRadians((start + sweep / 2f).toDouble())
                                    val textRadius = radius * 0.62f
                                    val tx = center.x + (cos(midRad) * textRadius).toFloat()
                                    val ty = center.y + (sin(midRad) * textRadius).toFloat()
                                    drawContext.canvas.nativeCanvas.apply {
                                        save()
                                        translate(tx, ty)
                                        rotate(start + sweep / 2f + 90f)
                                        val paint = android.graphics.Paint().apply {
                                            color = if (seg.index == 7) android.graphics.Color.rgb(19, 34, 56) else android.graphics.Color.WHITE
                                            textSize = 11.dp.toPx()
                                            textAlign = android.graphics.Paint.Align.CENTER
                                            isFakeBoldText = true
                                            isAntiAlias = true
                                        }
                                        drawText(seg.shortLabel, 0f, 4f, paint)
                                        restore()
                                    }
                                }
                            }

                            // Outer golden rim
                            drawCircle(
                                color = GoldBright,
                                radius = radius,
                                center = center,
                                style = Stroke(width = 6.dp.toPx())
                            )

                            // Center hub
                            drawCircle(color = GoldBright, radius = 22.dp.toPx(), center = center)
                            drawCircle(color = SapphireDeep, radius = 14.dp.toPx(), center = center)

                            // Top Triangle Pointer
                            val pointer = Path().apply {
                                moveTo(center.x, center.y - radius + 14.dp.toPx())
                                lineTo(center.x - 13.dp.toPx(), center.y - radius - 8.dp.toPx())
                                lineTo(center.x + 13.dp.toPx(), center.y - radius - 8.dp.toPx())
                                close()
                            }
                            drawPath(pointer, color = Color(0xFFFFD166))
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    val won = wheelState.lastRewardWon
                    if (won != null) {
                        Surface(
                            color = EmeraldBuilt.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = GoldBright)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.wheelWonBanner(won.label),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    } else {
                        Text(
                            text = strings.wheelLegend,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFB8C6DB),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    val canSpin = !wheelState.isSpinning && (freeAvailable || wheelState.pendingAdSpinUnlocked || adsRemaining > 0)
                    Button(
                        onClick = {
                            audio?.playClick()
                            onSpinClick()
                        },
                        enabled = canSpin,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldBright,
                            contentColor = SapphireDeep,
                            disabledContainerColor = Color.White.copy(alpha = 0.14f),
                            disabledContentColor = Color.White.copy(alpha = 0.5f)
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("wheel_spin_button")
                    ) {
                        Icon(
                            imageVector = if (!freeAvailable && !wheelState.pendingAdSpinUnlocked) Icons.Filled.PlayCircle else Icons.Filled.Refresh,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                wheelState.isSpinning -> strings.wheelSpinningLabel
                                freeAvailable || wheelState.pendingAdSpinUnlocked -> strings.wheelSpinNowLabel
                                adsRemaining > 0 -> strings.wheelAdSpinLabel(adsRemaining)
                                else -> strings.wheelComeTomorrowLabel
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}
