package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.LocalAtelierAudio
import com.example.data.model.UserProfile
import com.example.data.model.WorldCatalog
import com.example.i18n.LocalAtelierStrings
import com.example.ui.components.PuzzleBoardCanvas
import com.example.ui.components.formatDurationMmSs
import com.example.ui.theme.AmberStar
import com.example.ui.theme.EmeraldBuilt
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldBurnished
import com.example.ui.theme.RubyHeart
import com.example.ui.theme.SapphireDeep
import com.example.ui.theme.WorldThemes
import com.example.ui.viewmodel.PuzzleSessionState

@Composable
fun PuzzlePlayScreen(
    session: PuzzleSessionState,
    profile: UserProfile,
    nowMs: Long,
    onTapTile: (Int) -> Unit,
    onUndo: () -> Unit,
    onHint: () -> Unit,
    onBonusMove: () -> Unit,
    onRetry: () -> Unit,
    onNextLevel: (Int) -> Unit,
    onWatchAdForLife: (Int) -> Unit,
    onOpenBuilder: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onExit() }

    val audio = LocalAtelierAudio.current
    val strings = LocalAtelierStrings.current
    var showTutorial by remember(session.level.levelNumber) {
        mutableStateOf(session.level.levelNumber == 1 && session.movesUsed == 0)
    }

    LaunchedEffect(session.victorySummary?.levelNumber) {
        val v = session.victorySummary ?: return@LaunchedEffect
        audio?.playVictory(v.isBossLevel)
    }

    LaunchedEffect(session.isOutOfMoves) {
        if (session.isOutOfMoves && session.victorySummary == null) {
            audio?.playError()
        }
    }

    val world = WorldCatalog.worldForNumber(session.level.worldNumber)
    val isBoss = session.level.isBossLevel
    val worldTheme = remember(world.number, isBoss) {
        WorldThemes.themeFor(world.number, isBoss)
    }
    val isUnlimited = profile.isUnlimitedLivesActive(nowMs)
    val effectiveLives = profile.effectiveLives(nowMs)
    val nextLifeMs = profile.nextLifeRemainingMs(nowMs)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(worldTheme.screenBgTop, worldTheme.screenBgBottom)
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = {
                    audio?.playClick()
                    onExit()
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("puzzle_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                if (isBoss) {
                    Surface(
                        color = RubyHeart,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.padding(bottom = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Whatshot, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = strings.boss2xBanner,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Text(
                    text = "${strings.levelBtn(session.level.levelNumber)} • ${session.level.title}",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${strings.worldXof100(world.number)} : ${world.name}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = {
                    audio?.playClick()
                    showTutorial = true
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = strings.howToPlayTitle)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Distinct World Atmosphere Strip (visually signals every world transition!)
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = worldTheme.boardBgStart),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .border(
                    width = 1.5.dp,
                    color = worldTheme.boardBorder.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(16.dp)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = world.imageRes),
                    contentDescription = world.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, worldTheme.boardBorder, RoundedCornerShape(10.dp))
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isBoss) strings.boss2xBanner else world.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = worldTheme.energyGlow,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isBoss) strings.ghostBossHint else "${world.subtitle} • ${worldTheme.styleLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    color = worldTheme.boardBorder.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "M${world.number}",
                        style = MaterialTheme.typography.labelMedium,
                        color = worldTheme.energyGlow,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Moves, Sanctuaries & Crystals Status Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .border(
                    width = 1.dp,
                    color = worldTheme.boardBorder.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(18.dp)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${session.remainingMoves}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = if (session.remainingMoves <= 2) RubyHeart else worldTheme.bannerAccent
                    )
                    Text(
                        text = strings.movesLeft,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${session.poweredSanctuaries}/${session.level.sanctuaryCount}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = EmeraldBuilt
                    )
                    Text(
                        text = strings.sanctuaries,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (session.level.crystalCount > 0) {
                        Text(
                            text = "${session.poweredCrystals}/${session.level.crystalCount}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = GoldBurnished
                        )
                        Text(
                            text = strings.crystalsPlus60,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "3 ★",
                            style = MaterialTheme.typography.headlineSmall,
                            color = AmberStar
                        )
                        Text(
                            text = "${session.level.maxMoves}/${session.level.maxMoves}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        PuzzleBoardCanvas(
            gridSize = session.level.gridSize,
            cells = session.cells,
            hapticsEnabled = profile.hapticsEnabled,
            lastHintedIndex = session.lastHintedIndex,
            worldTheme = worldTheme,
            onTileTap = { idx ->
                audio?.playRotate()
                onTapTile(idx)
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = strings.puzzleHintText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 460.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Action row: Undo (last 3 actions max), Hint, +4 Bonus Moves — NO Restart button!
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = {
                    audio?.playClick()
                    onUndo()
                },
                enabled = session.undoStack.isNotEmpty(),
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("puzzle_undo_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("${strings.undoBtn} (${session.undoStack.size}/3)", maxLines = 1)
            }

            FilledTonalButton(
                onClick = {
                    audio?.playHint()
                    onHint()
                },
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("puzzle_hint_button")
            ) {
                Icon(Icons.Filled.Lightbulb, contentDescription = null, tint = GoldBurnished, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(strings.hintBtn(profile.hints), maxLines = 1)
            }

            FilledTonalButton(
                onClick = {
                    audio?.playHint()
                    onBonusMove()
                },
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("puzzle_bonus_moves_button")
            ) {
                Icon(Icons.Filled.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("+4 (${profile.bonusMoves})", maxLines = 1)
            }
        }
    }

    if (showTutorial) {
        AlertDialog(
            onDismissRequest = { showTutorial = false },
            title = {
                Text(strings.howToPlayTitle, style = MaterialTheme.typography.headlineSmall)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.howToPlayStep1, style = MaterialTheme.typography.bodyLarge)
                    Text(strings.howToPlayStep2, style = MaterialTheme.typography.bodyLarge)
                    Text(strings.howToPlayStep3, style = MaterialTheme.typography.bodyLarge)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        audio?.playClick()
                        showTutorial = false
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.gotItBtn)
                }
            }
        )
    }

    val victory = session.victorySummary
    if (victory != null) {
        AlertDialog(
            onDismissRequest = {},
            icon = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (i in 1..3) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = if (i <= victory.stars) AmberStar else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
            },
            title = {
                Text(
                    text = if (victory.isBossLevel) strings.bossDefeatedTitle else strings.wonderLitTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ScoreLine(strings.rewardLevelLine(victory.levelNumber), "+${victory.basePoints} ${strings.ptsUnit}")
                    if (victory.efficiencyBonus > 0) {
                        ScoreLine(strings.efficiencyBonusLabel, "+${victory.efficiencyBonus} ${strings.ptsUnit}")
                    }
                    if (victory.crystalBonus > 0) {
                        ScoreLine(strings.crystalsLabel(victory.crystalsLit, victory.totalCrystals), "+${victory.crystalBonus} ${strings.ptsUnit}")
                    }
                    if (victory.monumentPassiveBonus > 0) {
                        ScoreLine(strings.monumentBonusLabel, "+${victory.monumentPassiveBonus} ${strings.ptsUnit}")
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.totalEarnedLabel, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "+${victory.totalPointsEarned} ${strings.ptsUnit}",
                                style = MaterialTheme.typography.titleLarge,
                                color = GoldBurnished,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (victory.levelNumber < WorldCatalog.TOTAL_LEVELS) {
                        Button(
                            onClick = {
                                audio?.playClick()
                                onNextLevel(victory.levelNumber + 1)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldBright,
                                contentColor = SapphireDeep
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("victory_next_level_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.levelBtn(victory.levelNumber + 1))
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            audio?.playClick()
                            onOpenBuilder()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.buildMonumentBtn)
                    }
                }
            }
        )
    }

    if (session.isOutOfMoves && victory == null) {
        val canRetryDirectly = isUnlimited || effectiveLives > 0L
        AlertDialog(
            onDismissRequest = {},
            icon = {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = RubyHeart,
                    modifier = Modifier.size(40.dp)
                )
            },
            title = {
                Text(
                    text = if (canRetryDirectly) strings.outOfMovesTitle else strings.noLivesTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Text(
                    text = when {
                        isUnlimited -> strings.unlimitedActiveRetryMsg
                        effectiveLives > 0L -> strings.lostLifeRetryMsg(effectiveLives, formatDurationMmSs(nextLifeMs))
                        else -> strings.zeroLivesWaitAdMsg(formatDurationMmSs(nextLifeMs))
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center
                )
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canRetryDirectly) {
                        Button(
                            onClick = {
                                audio?.playClick()
                                onRetry()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("defeat_retry_button")
                        ) {
                            Text(strings.retryLevelBtn)
                        }
                    } else {
                        Button(
                            onClick = {
                                audio?.playClick()
                                onWatchAdForLife(session.level.levelNumber)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldBurnished,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("defeat_watch_ad_button")
                        ) {
                            Text(strings.watchAd10sLifeBtn)
                        }
                    }
                    if (profile.bonusMoves > 0L) {
                        OutlinedButton(
                            onClick = {
                                audio?.playHint()
                                onBonusMove()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(strings.use4MovesBtn(profile.bonusMoves))
                        }
                    }
                    TextButton(
                        onClick = {
                            audio?.playClick()
                            onExit()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.exitToMapBtn)
                    }
                }
            }
        )
    }
}

@Composable
private fun ScoreLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleMedium, color = EmeraldBuilt)
    }
}
