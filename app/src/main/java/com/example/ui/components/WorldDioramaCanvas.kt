package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.data.model.BuiltMonument
import com.example.data.model.MonumentSpec
import com.example.data.model.WorldInfo
import com.example.ui.theme.EmeraldBuilt
import com.example.ui.theme.GoldBright
import com.example.ui.theme.SapphireDeep

@Composable
fun WorldDioramaCanvas(
    world: WorldInfo,
    monuments: List<MonumentSpec>,
    builtMap: Map<String, BuiltMonument>,
    modifier: Modifier = Modifier
) {
    val worldPrimary = Color(world.primaryHex)
    val worldAccent = Color(world.accentHex)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(146.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(SapphireDeep, worldPrimary.copy(alpha = 0.85f))
                )
            )
            .border(1.5.dp, worldAccent.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val groundY = size.height * 0.80f
            // Horizon & ground terrace
            drawRect(
                color = Color(0xFF0E1B2D),
                topLeft = Offset(0f, groundY),
                size = Size(size.width, size.height - groundY)
            )
            drawLine(
                color = worldAccent.copy(alpha = 0.5f),
                start = Offset(0f, groundY),
                end = Offset(size.width, groundY),
                strokeWidth = 3f
            )

            // Stars / sky sparkles
            for (i in 0 until 12) {
                val sx = (size.width / 13f) * (i + 1)
                val sy = size.height * (0.14f + ((i * 37) % 30) / 100f)
                drawCircle(
                    color = Color.White.copy(alpha = 0.35f),
                    radius = if (i % 3 == 0) 3.5f else 2f,
                    center = Offset(sx, sy)
                )
            }

            // Draw each of the 5 monuments in silhouette -> built -> golden wonder
            val count = monuments.size.coerceAtLeast(1)
            val slotWidth = size.width / count
            monuments.forEachIndexed { index, spec ->
                val tier = builtMap[spec.id]?.tier?.toInt() ?: 0
                val cx = slotWidth * index + slotWidth / 2f
                val maxH = size.height * (0.44f + (index % 3) * 0.08f)
                val baseW = slotWidth * 0.62f

                when (tier) {
                    0 -> {
                        // Blueprint dashed outline
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.22f),
                            topLeft = Offset(cx - baseW / 2f, groundY - maxH * 0.55f),
                            size = Size(baseW, maxH * 0.55f),
                            cornerRadius = CornerRadius(8f, 8f),
                            style = Stroke(width = 2.5f)
                        )
                    }
                    1 -> {
                        // Foundations + stone pillars
                        val h = maxH * 0.62f
                        drawRoundRect(
                            color = Color(0xFF8CA0B8),
                            topLeft = Offset(cx - baseW / 2f, groundY - h),
                            size = Size(baseW, h),
                            cornerRadius = CornerRadius(6f, 6f)
                        )
                    }
                    2 -> {
                        // Sculpted edifice with dome/pediment
                        val h = maxH * 0.85f
                        drawRoundRect(
                            color = Color(0xFFD9CDB8),
                            topLeft = Offset(cx - baseW / 2f, groundY - h),
                            size = Size(baseW, h),
                            cornerRadius = CornerRadius(8f, 8f)
                        )
                        drawArc(
                            color = worldAccent,
                            startAngle = 180f,
                            sweepAngle = 180f,
                            useCenter = true,
                            topLeft = Offset(cx - baseW * 0.36f, groundY - h - baseW * 0.32f),
                            size = Size(baseW * 0.72f, baseW * 0.64f)
                        )
                    }
                    else -> {
                        // Tier 3 Golden Wonder with radiant aura!
                        drawCircle(
                            color = GoldBright.copy(alpha = 0.22f),
                            radius = baseW * 0.78f,
                            center = Offset(cx, groundY - maxH * 0.55f)
                        )
                        drawRoundRect(
                            color = Color(0xFFFFF1CE),
                            topLeft = Offset(cx - baseW / 2f, groundY - maxH),
                            size = Size(baseW, maxH),
                            cornerRadius = CornerRadius(10f, 10f)
                        )
                        drawArc(
                            color = GoldBright,
                            startAngle = 180f,
                            sweepAngle = 180f,
                            useCenter = true,
                            topLeft = Offset(cx - baseW * 0.4f, groundY - maxH - baseW * 0.36f),
                            size = Size(baseW * 0.8f, baseW * 0.72f)
                        )
                        // Spire finial
                        val spire = Path().apply {
                            moveTo(cx, groundY - maxH - baseW * 0.52f)
                            lineTo(cx - 6f, groundY - maxH - baseW * 0.32f)
                            lineTo(cx + 6f, groundY - maxH - baseW * 0.32f)
                            close()
                        }
                        drawPath(spire, color = EmeraldBuilt)
                    }
                }
            }
        }
    }
}
