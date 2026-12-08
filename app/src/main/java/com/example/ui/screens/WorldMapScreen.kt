package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.unit.dp
import com.example.audio.LocalAtelierAudio
import com.example.data.model.WorldCatalog
import com.example.i18n.LocalAtelierStrings
import com.example.ui.theme.AmberStar
import com.example.ui.theme.EmeraldBuilt
import com.example.ui.theme.GoldBright
import com.example.ui.theme.RubyHeart
import com.example.ui.theme.SapphireDeep
import com.example.ui.theme.WorldThemes
import com.example.ui.viewmodel.AtelierDashboardState

@Composable
fun WorldMapScreen(
    state: AtelierDashboardState,
    onSelectLevel: (Int) -> Unit,
    modifier: Modifier = Modifier,
    savedRemainingMoves: Map<Int, Int> = emptyMap()
) {
    val audio = LocalAtelierAudio.current
    val strings = LocalAtelierStrings.current
    val highestUnlocked = state.profile.highestUnlockedLevel.toInt().coerceIn(1, WorldCatalog.TOTAL_LEVELS)
    val initialWorld = WorldCatalog.worldForLevel(highestUnlocked).number
    var selectedWorldNum by rememberSaveable { mutableIntStateOf(initialWorld) }
    val selectedWorld = WorldCatalog.worldForNumber(selectedWorldNum)
    val selectedWorldTheme = WorldThemes.themeFor(selectedWorld.number, isBoss = false, isFantastic = selectedWorld.isFantastic)
    val worldLevels = selectedWorld.levelRange.toList()
    val worldRowState = rememberLazyListState()

    LaunchedEffect(selectedWorldNum) {
        worldRowState.animateScrollToItem((selectedWorldNum - 1).coerceIn(0, WorldCatalog.TOTAL_WORLDS - 1))
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Text(
                    text = strings.worldsMapTitle,
                    style = MaterialTheme.typography.headlineMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = strings.worldsMapSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Fast World Navigation Bar (-1, World X/100, +1, Active World Shortcut)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalIconButton(
                        onClick = {
                            audio?.playClick()
                            if (selectedWorldNum > 1) selectedWorldNum--
                        },
                        enabled = selectedWorldNum > 1,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null)
                    }
                    Text(
                        text = strings.worldXof100(selectedWorldNum),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FilledTonalIconButton(
                        onClick = {
                            audio?.playClick()
                            if (selectedWorldNum < WorldCatalog.TOTAL_WORLDS) selectedWorldNum++
                        },
                        enabled = selectedWorldNum < WorldCatalog.TOTAL_WORLDS,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    }
                }
                if (selectedWorldNum != initialWorld) {
                    TextButton(
                        onClick = {
                            audio?.playClick()
                            selectedWorldNum = initialWorld
                        }
                    ) {
                        Text(strings.currentWorldShortcut(initialWorld))
                    }
                }
            }
        }

        // Quick Jump across 1,000 worlds (Classic 1..800 & Fantastic 801..1000)
        item {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val quickJumps = listOf(
                    1 to "M1 Classique",
                    initialWorld to "Actuel (M$initialWorld)",
                    WorldCatalog.FANTASTIC_START_WORLD to "M801 Fantastique",
                    WorldCatalog.TOTAL_WORLDS to "M1000 Final"
                ).distinctBy { it.first }
                items(quickJumps, key = { "jump_${it.first}" }) { (targetWorld, label) ->
                    val isFantJump = targetWorld >= WorldCatalog.FANTASTIC_START_WORLD
                    FilterChip(
                        selected = selectedWorldNum == targetWorld,
                        onClick = {
                            audio?.playClick()
                            selectedWorldNum = targetWorld
                        },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (isFantJump) Color(0xFF00C2A8) else MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("world_jump_$targetWorld")
                    )
                }
            }
        }

        // World Tabs Carousel across all 1,000 worlds
        item {
            LazyRow(
                state = worldRowState,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(WorldCatalog.worlds, key = { it.number }) { world ->
                    val isSelected = world.number == selectedWorldNum
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            audio?.playClick()
                            selectedWorldNum = world.number
                        },
                        label = {
                            Text(
                                text = "${world.number}. ${world.name}",
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = selectedWorldTheme.bannerAccent,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("world_tab_${world.number}")
                    )
                }
            }
        }

        // Selected World Panorama Card
        item {
            val worldStars = worldLevels.sumOf { lvl -> (state.levelProgress[lvl]?.stars ?: 0L).toInt() }
            val worldDone = worldLevels.count { lvl -> state.levelProgress[lvl]?.completed == true }

            Card(
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .border(2.dp, selectedWorldTheme.boardBorder.copy(alpha = 0.85f), RoundedCornerShape(24.dp))
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = selectedWorld.imageRes),
                        contentDescription = selectedWorld.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(175.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(175.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        selectedWorldTheme.boardBgStart.copy(alpha = 0.25f),
                                        selectedWorldTheme.boardBgEnd.copy(alpha = 0.92f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (selectedWorld.isFantastic) {
                                Surface(color = Color(0xFF00C2A8), shape = RoundedCornerShape(8.dp)) {
                                    Text(
                                        text = strings.fantasticBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = selectedWorld.subtitle.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = selectedWorldTheme.energyGlow,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = selectedWorld.name,
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = selectedWorld.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFD5DFEE)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = strings.worldLevelsCount(worldDone),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "$worldStars/150 ★",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = GoldBright,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 50 Levels List for Selected World (Level 50 is the Boss!)
        items(worldLevels, key = { it }) { levelNum ->
            val progress = state.levelProgress[levelNum]
            val unlocked = levelNum <= highestUnlocked
            val completed = progress?.completed == true
            val stars = (progress?.stars ?: 0L).toInt()
            val isNextTarget = levelNum == highestUnlocked && !completed
            val isBoss = WorldCatalog.isBossLevel(levelNum)

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = when {
                        isBoss && unlocked -> RubyHeart.copy(alpha = 0.12f)
                        isNextTarget -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                        unlocked -> MaterialTheme.colorScheme.surface
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    }
                ),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .then(
                        when {
                            isBoss -> Modifier.border(2.dp, RubyHeart, RoundedCornerShape(18.dp))
                            isNextTarget -> Modifier.border(1.5.dp, GoldBright, RoundedCornerShape(18.dp))
                            else -> Modifier
                        }
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(enabled = unlocked) {
                        audio?.playClick()
                        onSelectLevel(levelNum)
                    }
                    .testTag("level_card_$levelNum")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = when {
                                completed -> EmeraldBuilt
                                isBoss && unlocked -> RubyHeart
                                unlocked -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.outline
                            },
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (!unlocked) {
                                    Icon(
                                        imageVector = if (isBoss) Icons.Filled.Whatshot else Icons.Filled.Lock,
                                        contentDescription = "Verrouillé",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else if (isBoss) {
                                    Icon(
                                        imageVector = Icons.Filled.Whatshot,
                                        contentDescription = "Boss",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                } else {
                                    Text(
                                        text = "$levelNum",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (isBoss) {
                                    Surface(color = RubyHeart, shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            text = "BOSS",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${strings.levelBtn(levelNum)} • ${WorldCatalog.levelTitle(levelNum)}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            val pausedLeft = savedRemainingMoves[levelNum]
                            Text(
                                text = when {
                                    pausedLeft != null -> "⏸ $pausedLeft ${strings.movesLeft}"
                                    completed -> strings.bestScoreLine(progress.bestScore)
                                    isBoss && unlocked -> strings.bossWorldChallengeDesc
                                    unlocked -> strings.readyToSolve
                                    else -> strings.unlockByCompleting(levelNum - 1)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (pausedLeft != null) AmberStar else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (completed) {
                            for (s in 1..3) {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = null,
                                    tint = if (s <= stars) AmberStar else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Terminé",
                                tint = EmeraldBuilt,
                                modifier = Modifier.size(22.dp)
                            )
                        } else if (unlocked) {
                            Surface(
                                shape = CircleShape,
                                color = if (isBoss) RubyHeart else GoldBright,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "Jouer",
                                    tint = if (isBoss) Color.White else SapphireDeep,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
