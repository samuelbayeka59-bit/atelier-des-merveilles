package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.data.model.Direction
import com.example.data.model.PuzzleCell
import com.example.data.model.TileType
import com.example.ui.theme.BoardPatternStyle
import com.example.ui.theme.EmeraldBuilt
import com.example.ui.theme.GoldBright
import com.example.ui.theme.SapphireDeep
import com.example.ui.theme.WorldThemes
import com.example.ui.theme.WorldVisualTheme

@Composable
fun PuzzleBoardCanvas(
    gridSize: Int,
    cells: List<PuzzleCell>,
    hapticsEnabled: Boolean,
    lastHintedIndex: Int?,
    worldTheme: WorldVisualTheme = WorldThemes.themeFor(1),
    guidedTileIndex: Int? = null,
    onTileTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseValue"
    )
    val ghostShimmer by infiniteTransition.animateFloat(
        initialValue = 0.36f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(1700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ghostShimmer"
    )
    val fingerBounce by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(620, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "fingerBounce"
    )

    val tileSpacing = when {
        gridSize >= 11 -> 2.dp
        gridSize >= 9 -> 3.dp
        gridSize >= 7 -> 4.dp
        else -> 6.dp
    }
    val boardPadding = when {
        gridSize >= 9 -> 6.dp
        gridSize >= 7 -> 8.dp
        else -> 10.dp
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 460.dp)
            .aspectRatio(1f)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(worldTheme.boardBgStart, worldTheme.boardBgEnd)
                )
            )
            .border(
                width = if (worldTheme.isGhostBoss) 2.5.dp else 2.dp,
                color = worldTheme.boardBorder.copy(alpha = if (worldTheme.isGhostBoss) 0.75f else 0.55f),
                shape = RoundedCornerShape(24.dp)
            )
    ) {
        // World-specific architectural backdrop motif
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawWorldBoardPattern(worldTheme.patternStyle, worldTheme.patternColor)
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(boardPadding)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(tileSpacing)
            ) {
                for (r in 0 until gridSize) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(tileSpacing)
                    ) {
                        for (c in 0 until gridSize) {
                            val idx = r * gridSize + c
                            val cell = cells.getOrNull(idx)
                            if (cell != null) {
                                PuzzleTileView(
                                    cell = cell,
                                    gridSize = gridSize,
                                    pulse = pulse,
                                    ghostShimmer = ghostShimmer,
                                    isHinted = idx == lastHintedIndex,
                                    isGuided = idx == guidedTileIndex,
                                    worldTheme = worldTheme,
                                    onClick = {
                                        if (cell.type.isRotatable && !cell.isLocked) {
                                            if (hapticsEnabled) {
                                                runCatching {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            }
                                            onTileTap(idx)
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize()
                                        .testTag("puzzle_tile_${r}_$c")
                                )
                            }
                        }
                    }
                }
            }

            // Interactive Level 1 finger overlay pointing to the exact tile to tap next
            val guidedCell = guidedTileIndex?.let { cells.getOrNull(it) }
            if (guidedCell != null && gridSize > 0) {
                val targetRow by animateFloatAsState(
                    targetValue = guidedCell.row.toFloat(),
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                    label = "guideRow"
                )
                val targetCol by animateFloatAsState(
                    targetValue = guidedCell.col.toFloat(),
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                    label = "guideCol"
                )
                val cellWidth = (maxWidth - tileSpacing * (gridSize - 1)) / gridSize
                val cellHeight = (maxHeight - tileSpacing * (gridSize - 1)) / gridSize
                val centerX = (cellWidth + tileSpacing) * targetCol + cellWidth / 2f
                val centerY = (cellHeight + tileSpacing) * targetRow + cellHeight / 2f
                val ringSize = (cellWidth * 0.76f).coerceIn(28.dp, 56.dp)
                val fingerBadgeSize = (cellWidth * 0.62f).coerceIn(30.dp, 46.dp)
                val bounceShift = (fingerBounce * 7f).dp

                // Non-blocking pulsing target ring over the tile
                Box(
                    modifier = Modifier
                        .offset(x = centerX - ringSize / 2f, y = centerY - ringSize / 2f)
                        .size(ringSize)
                        .border(
                            width = 2.5.dp,
                            color = GoldBright.copy(alpha = 0.55f + 0.40f * fingerBounce),
                            shape = CircleShape
                        )
                )

                // Pointing finger badge sliding smoothly from tile to tile
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset(
                            x = (centerX - fingerBadgeSize * 0.10f + bounceShift * 0.35f)
                                .coerceIn(0.dp, maxWidth - fingerBadgeSize),
                            y = (centerY + cellHeight * 0.10f - fingerBadgeSize * 0.15f + bounceShift)
                                .coerceIn(0.dp, maxHeight - fingerBadgeSize)
                        )
                        .size(fingerBadgeSize)
                        .shadow(8.dp, CircleShape)
                        .background(GoldBright, CircleShape)
                        .border(2.dp, Color.White, CircleShape)
                        .testTag("puzzle_guide_finger")
                ) {
                    Icon(
                        imageVector = Icons.Filled.TouchApp,
                        contentDescription = null,
                        tint = SapphireDeep,
                        modifier = Modifier.size(fingerBadgeSize * 0.62f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PuzzleTileView(
    cell: PuzzleCell,
    gridSize: Int,
    pulse: Float,
    ghostShimmer: Float,
    isHinted: Boolean,
    isGuided: Boolean,
    worldTheme: WorldVisualTheme,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cornerRadiusDp = when {
        gridSize >= 11 -> (worldTheme.tileCornerDp * 0.55f).dp
        gridSize >= 9 -> (worldTheme.tileCornerDp * 0.72f).dp
        else -> worldTheme.tileCornerDp.dp
    }
    val tileShape = RoundedCornerShape(cornerRadiusDp)
    val tileBackground = when {
        cell.type == TileType.OBSTACLE -> worldTheme.tileObstacle
        cell.type == TileType.SOURCE -> worldTheme.tileSource
        cell.type == TileType.SANCTUARY && cell.isPowered -> worldTheme.tileSanctuaryPowered
        isGuided -> GoldBright.copy(alpha = 0.22f)
        cell.isPowered -> worldTheme.tilePowered
        worldTheme.isGhostBoss -> worldTheme.tileUnpowered.copy(alpha = 0.85f)
        else -> worldTheme.tileUnpowered
    }

    val borderColor = when {
        isGuided -> GoldBright
        isHinted -> EmeraldBuilt
        cell.type == TileType.SOURCE -> worldTheme.sourceColor
        cell.type == TileType.SANCTUARY && cell.isPowered -> worldTheme.borderSanctuaryPowered
        cell.isFixedAnchor -> Color(0xFFFF2A85).copy(alpha = 0.85f)
        cell.isMandatoryCrystal && cell.isPowered -> Color(0xFF00F5D4)
        cell.isMandatoryCrystal -> worldTheme.crystalColor.copy(alpha = 0.85f)
        cell.isLocked && cell.type.isRotatable -> EmeraldBuilt.copy(alpha = 0.78f)
        cell.isPowered -> worldTheme.borderPowered.copy(alpha = 0.82f)
        worldTheme.isGhostBoss -> worldTheme.borderUnpowered.copy(alpha = ghostShimmer * 0.85f)
        else -> worldTheme.borderUnpowered
    }

    val targetRotation = cell.rotation * 90f
    val animatedAngle by animateFloatAsState(
        targetValue = targetRotation,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "tileRotation"
    )

    val tileDescription = when {
        cell.type == TileType.SOURCE -> "Source d'énergie"
        cell.type == TileType.SANCTUARY -> if (cell.isPowered) "Sanctuaire illuminé" else "Sanctuaire à relier"
        cell.type == TileType.OBSTACLE -> "Pilier de pierre fixe"
        cell.type == TileType.EMPTY -> "Case décorative"
        cell.isFixedAnchor -> "Ancre d'obsidienne figée, ligne ${cell.row + 1} colonne ${cell.col + 1}"
        cell.isMandatoryCrystal -> "Relais cristal obligatoire, ligne ${cell.row + 1} colonne ${cell.col + 1}"
        else -> "Conduit orientable, ligne ${cell.row + 1} colonne ${cell.col + 1}"
    }

    Box(
        modifier = modifier
            .clip(tileShape)
            .background(tileBackground)
            .border(
                width = if (isGuided || isHinted || cell.type == TileType.SOURCE || (cell.type == TileType.SANCTUARY && cell.isPowered) || cell.isFixedAnchor || cell.isMandatoryCrystal) 2.5.dp else 1.dp,
                color = borderColor,
                shape = tileShape
            )
            .semantics { contentDescription = tileDescription }
            .clickable(enabled = cell.type.isRotatable && !cell.isLocked, onClick = onClick)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val strokeWidth = size.minDimension * 0.20f

            when (cell.type) {
                TileType.EMPTY -> {
                    drawCircle(
                        color = worldTheme.borderUnpowered.copy(alpha = 0.45f),
                        radius = size.minDimension * 0.08f,
                        center = center
                    )
                }

                TileType.OBSTACLE -> {
                    val pad = size.minDimension * 0.20f
                    drawRoundRect(
                        color = worldTheme.obstacleBlock,
                        topLeft = Offset(pad, pad),
                        size = Size(size.width - pad * 2f, size.height - pad * 2f),
                        cornerRadius = CornerRadius(worldTheme.tileCornerDp * 0.6f, worldTheme.tileCornerDp * 0.6f)
                    )
                    if (worldTheme.biomeIndex % 2 == 0) {
                        drawLine(
                            color = worldTheme.obstacleAccent,
                            start = Offset(pad * 1.3f, pad * 1.3f),
                            end = Offset(size.width - pad * 1.3f, size.height - pad * 1.3f),
                            strokeWidth = 3.5f,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = worldTheme.obstacleAccent,
                            start = Offset(size.width - pad * 1.3f, pad * 1.3f),
                            end = Offset(pad * 1.3f, size.height - pad * 1.3f),
                            strokeWidth = 3.5f,
                            cap = StrokeCap.Round
                        )
                    } else {
                        val r = size.minDimension * 0.16f
                        val seal = Path().apply {
                            moveTo(center.x, center.y - r)
                            lineTo(center.x + r, center.y)
                            lineTo(center.x, center.y + r)
                            lineTo(center.x - r, center.y)
                            close()
                        }
                        drawPath(seal, color = worldTheme.obstacleAccent, style = Stroke(width = 3f))
                    }
                }

                TileType.SOURCE -> {
                    drawOmniSpokes(center, strokeWidth, worldTheme.sourceColor)
                    drawCircle(
                        color = worldTheme.sourceColor.copy(alpha = 0.28f),
                        radius = size.minDimension * 0.35f * pulse,
                        center = center
                    )
                    drawCircle(
                        color = worldTheme.sourceColor,
                        radius = size.minDimension * 0.24f,
                        center = center
                    )
                    drawCircle(
                        color = Color.White,
                        radius = size.minDimension * 0.10f,
                        center = center
                    )
                }

                TileType.SANCTUARY -> {
                    val spokeColor = if (cell.isPowered) {
                        worldTheme.sanctuaryPoweredColor
                    } else if (worldTheme.isGhostBoss) {
                        worldTheme.sanctuaryUnpoweredColor.copy(alpha = ghostShimmer)
                    } else {
                        worldTheme.sanctuaryUnpoweredColor
                    }
                    drawOmniSpokes(center, strokeWidth * 0.85f, spokeColor)
                    if (cell.isPowered) {
                        drawCircle(
                            color = worldTheme.sanctuaryPoweredColor.copy(alpha = 0.32f),
                            radius = size.minDimension * 0.35f * pulse,
                            center = center
                        )
                    }
                    val r = size.minDimension * 0.26f
                    val domePath = Path().apply {
                        moveTo(center.x, center.y - r)
                        lineTo(center.x + r, center.y)
                        lineTo(center.x, center.y + r)
                        lineTo(center.x - r, center.y)
                        close()
                    }
                    drawPath(
                        path = domePath,
                        color = if (cell.isPowered) worldTheme.sanctuaryPoweredColor else worldTheme.sanctuaryUnpoweredColor
                    )
                    drawPath(
                        path = domePath,
                        color = if (cell.isPowered) Color.White else worldTheme.pipeUnpowered,
                        style = Stroke(width = 3.2f)
                    )
                }

                TileType.STRAIGHT, TileType.CORNER, TileType.TEE, TileType.CROSS -> {
                    val ghostAlpha = if (worldTheme.isGhostBoss && !cell.isPowered) ghostShimmer else 1f
                    val pipeColor = if (cell.isPowered) {
                        worldTheme.pipePowered
                    } else {
                        worldTheme.pipeUnpowered.copy(alpha = worldTheme.pipeUnpowered.alpha * ghostAlpha)
                    }
                    val glowColor = if (cell.isPowered) worldTheme.energyGlow.copy(alpha = 0.34f) else Color.Transparent

                    val baseAngleOffset = animatedAngle - (cell.rotation * 90f)
                    rotate(degrees = baseAngleOffset, pivot = center) {
                        val dirs = cell.connections()
                        if (cell.isPowered) {
                            drawConduitArms(dirs, center, strokeWidth * 1.48f, glowColor)
                        }
                        drawConduitArms(dirs, center, strokeWidth, pipeColor)

                        drawCircle(
                            color = pipeColor,
                            radius = strokeWidth * 0.56f,
                            center = center
                        )
                        if (cell.isPowered) {
                            drawCircle(
                                color = worldTheme.energyHubCore,
                                radius = strokeWidth * 0.26f,
                                center = center
                            )
                        }
                    }

                    if (cell.hasCrystal || cell.isMandatoryCrystal) {
                        val r = size.minDimension * if (cell.isMandatoryCrystal) 0.22f else 0.16f
                        if (cell.isMandatoryCrystal) {
                            drawCircle(
                                color = (if (cell.isPowered) Color(0xFF00F5D4) else worldTheme.crystalColor).copy(alpha = 0.28f),
                                radius = r * 1.35f * pulse,
                                center = center
                            )
                        }
                        val crystalPath = Path().apply {
                            moveTo(center.x, center.y - r)
                            lineTo(center.x + r * 0.8f, center.y)
                            lineTo(center.x, center.y + r)
                            lineTo(center.x - r * 0.8f, center.y)
                            close()
                        }
                        drawPath(
                            path = crystalPath,
                            color = if (cell.isPowered) {
                                if (cell.isMandatoryCrystal) Color(0xFF00F5D4) else worldTheme.crystalColor
                            } else {
                                worldTheme.crystalColor.copy(alpha = 0.72f)
                            }
                        )
                        drawPath(
                            path = crystalPath,
                            color = Color.White,
                            style = Stroke(width = if (cell.isMandatoryCrystal) 2.8f else 2.2f)
                        )
                    }

                    if (cell.isFixedAnchor) {
                        val pinR = size.minDimension * 0.10f
                        val pinOffset = size.minDimension * 0.28f
                        listOf(
                            Offset(center.x - pinOffset, center.y - pinOffset),
                            Offset(center.x + pinOffset, center.y - pinOffset),
                            Offset(center.x - pinOffset, center.y + pinOffset),
                            Offset(center.x + pinOffset, center.y + pinOffset)
                        ).forEach { corner ->
                            drawCircle(color = Color(0xFFFF2A85), radius = pinR * 0.55f, center = corner)
                            drawCircle(color = Color.White, radius = pinR * 0.22f, center = corner)
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawWorldBoardPattern(style: BoardPatternStyle, color: Color) {
    val w = size.width
    val h = size.height
    when (style) {
        BoardPatternStyle.WAVES, BoardPatternStyle.RIPPLES -> {
            for (i in 1..4) {
                drawCircle(
                    color = color,
                    radius = (w * 0.18f) * i,
                    center = Offset(w * 0.5f, h * 0.5f),
                    style = Stroke(width = 3f)
                )
            }
        }
        BoardPatternStyle.CHEVRONS -> {
            val step = h / 5f
            for (i in 0..5) {
                val y = i * step
                val p = Path().apply {
                    moveTo(0f, y + step * 0.4f)
                    lineTo(w * 0.5f, y)
                    lineTo(w, y + step * 0.4f)
                }
                drawPath(p, color = color, style = Stroke(width = 3f))
            }
        }
        BoardPatternStyle.ZELLIGE, BoardPatternStyle.STARBURST -> {
            val step = w / 4f
            for (gx in 0..4) {
                for (gy in 0..4) {
                    val cx = gx * step
                    val cy = gy * step
                    val r = step * 0.35f
                    val diamond = Path().apply {
                        moveTo(cx, cy - r)
                        lineTo(cx + r, cy)
                        lineTo(cx, cy + r)
                        lineTo(cx - r, cy)
                        close()
                    }
                    drawPath(diamond, color = color, style = Stroke(width = 2.5f))
                }
            }
        }
        BoardPatternStyle.CONSTELLATION, BoardPatternStyle.AURORA -> {
            val step = w / 5f
            for (i in 1..4) {
                drawLine(color, Offset(i * step, 0f), Offset(w, i * step), strokeWidth = 2.5f)
                drawLine(color, Offset(0f, i * step), Offset(i * step, h), strokeWidth = 2.5f)
            }
        }
        BoardPatternStyle.BOTANICAL -> {
            drawCircle(color, radius = w * 0.42f, center = Offset(0f, 0f), style = Stroke(width = 4f))
            drawCircle(color, radius = w * 0.42f, center = Offset(w, h), style = Stroke(width = 4f))
            drawCircle(color, radius = w * 0.30f, center = Offset(w, 0f), style = Stroke(width = 3f))
            drawCircle(color, radius = w * 0.30f, center = Offset(0f, h), style = Stroke(width = 3f))
        }
        BoardPatternStyle.STEPPED, BoardPatternStyle.HEX_FORGE -> {
            val step = w / 6f
            for (i in 1..5) {
                drawLine(color, Offset(i * step, 0f), Offset(i * step, h), strokeWidth = 2f)
                drawLine(color, Offset(0f, i * step), Offset(w, i * step), strokeWidth = 2f)
            }
        }
        BoardPatternStyle.PHANTOM_MIST -> {
            drawCircle(color, radius = w * 0.46f, center = Offset(w * 0.5f, h * 0.5f), style = Stroke(width = 5f))
            drawCircle(color, radius = w * 0.26f, center = Offset(w * 0.5f, h * 0.5f), style = Stroke(width = 4f))
            drawLine(color, Offset(0f, 0f), Offset(w, h), strokeWidth = 2.5f)
            drawLine(color, Offset(w, 0f), Offset(0f, h), strokeWidth = 2.5f)
        }
    }
}

private fun DrawScope.drawOmniSpokes(center: Offset, strokeWidth: Float, color: Color) {
    val halfW = size.width / 2f
    val halfH = size.height / 2f
    drawLine(color, center, Offset(center.x, 0f), strokeWidth = strokeWidth, cap = StrokeCap.Butt)
    drawLine(color, center, Offset(size.width, center.y), strokeWidth = strokeWidth, cap = StrokeCap.Butt)
    drawLine(color, center, Offset(center.x, size.height), strokeWidth = strokeWidth, cap = StrokeCap.Butt)
    drawLine(color, center, Offset(0f, center.y), strokeWidth = strokeWidth, cap = StrokeCap.Butt)
    drawCircle(color, radius = strokeWidth * 0.52f, center = Offset(halfW, halfH))
}

private fun DrawScope.drawConduitArms(
    dirs: Set<Direction>,
    center: Offset,
    strokeWidth: Float,
    color: Color
) {
    for (dir in dirs) {
        val end = when (dir) {
            Direction.UP -> Offset(center.x, 0f)
            Direction.RIGHT -> Offset(size.width, center.y)
            Direction.DOWN -> Offset(center.x, size.height)
            Direction.LEFT -> Offset(0f, center.y)
        }
        drawLine(
            color = color,
            start = center,
            end = end,
            strokeWidth = strokeWidth,
            cap = StrokeCap.Butt
        )
    }
}
