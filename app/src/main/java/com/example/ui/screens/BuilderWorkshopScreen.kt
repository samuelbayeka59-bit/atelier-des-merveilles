package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.LocalAtelierAudio
import com.example.audio.LocalAtelierVoice
import com.example.audio.PraiseCue
import com.example.data.model.MonumentSpec
import com.example.data.model.WorldCatalog
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAtelierStrings
import com.example.ui.components.WorldDioramaCanvas
import com.example.ui.theme.EmeraldBuilt
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldBurnished
import com.example.ui.theme.SapphireDeep
import com.example.ui.viewmodel.AtelierDashboardState

@Composable
fun BuilderWorkshopScreen(
    state: AtelierDashboardState,
    onBuildMonument: (MonumentSpec) -> Unit,
    modifier: Modifier = Modifier
) {
    val audio = LocalAtelierAudio.current
    val voice = LocalAtelierVoice.current
    val langState = LocalAppLanguage.current
    val strings = LocalAtelierStrings.current
    val haptics = LocalHapticFeedback.current
    val activeNextMonument = WorldCatalog.nextBuildableMonument(state.builtMonuments)
    val activeWorldDefault = activeNextMonument?.worldNumber
        ?: WorldCatalog.worldForLevel(state.profile.highestUnlockedLevel.toInt()).number
    var selectedWorldNum by rememberSaveable { mutableIntStateOf(activeWorldDefault) }
    val selectedWorld = WorldCatalog.worldForNumber(selectedWorldNum)
    val worldMonuments = WorldCatalog.monumentsForWorld(selectedWorldNum)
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
                    text = strings.builderTitle,
                    style = MaterialTheme.typography.headlineMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = strings.builderSubtitle(WorldCatalog.monuments.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = GoldBright.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, GoldBurnished.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("builder_active_bonus_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = GoldBurnished,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = strings.monumentBonusRuleHint(state.passiveBonusPerLevel),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (activeNextMonument != null && activeNextMonument.worldNumber != selectedWorldNum) {
                            OutlinedButton(
                                onClick = {
                                    audio?.playClick()
                                    selectedWorldNum = activeNextMonument.worldNumber
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("builder_jump_active_world_button")
                            ) {
                                Text(
                                    text = strings.jumpToActiveSiteBtn(activeNextMonument.worldNumber),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        text = strings.builderWorldXof100(selectedWorldNum),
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
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Monde suivant")
                    }
                }
            }
        }

        item {
            LazyRow(
                state = worldRowState,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(WorldCatalog.worlds, key = { it.number }) { world ->
                    FilterChip(
                        selected = world.number == selectedWorldNum,
                        onClick = {
                            audio?.playClick()
                            selectedWorldNum = world.number
                        },
                        label = {
                            Text("${world.number}. ${world.name}", style = MaterialTheme.typography.labelLarge)
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("builder_world_tab_${world.number}")
                    )
                }
            }
        }

        // Live Diorama Visualization
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WorldDioramaCanvas(
                    world = selectedWorld,
                    monuments = worldMonuments,
                    builtMap = state.builtMonuments
                )
                val builtInWorld = worldMonuments.count { (state.builtMonuments[it.id]?.tier ?: 0L) >= 1L }
                Text(
                    text = strings.monumentsBuiltInWorld(selectedWorld.name, builtInWorld, worldMonuments.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Monuments List
        items(worldMonuments, key = { it.id }) { spec ->
            val built = state.builtMonuments[spec.id]
            val currentTier = built?.tier?.toInt() ?: 0
            val nextCost = spec.costForNextTier(currentTier)
            val isMax = currentTier >= WorldCatalog.MAX_MONUMENT_TIER
            val prevSpec = WorldCatalog.previousMonument(spec)
            val prevTier = prevSpec?.let { state.builtMonuments[it.id]?.tier?.toInt() ?: 0 } ?: WorldCatalog.MAX_MONUMENT_TIER
            val isUnlocked = WorldCatalog.isMonumentUnlocked(spec, state.builtMonuments)
            val canAfford = isUnlocked && !isMax && state.profile.points >= nextCost
            val tierOneBonus = spec.bonusForTier(1)
            val activeSpecBonus = spec.bonusForTier(currentTier)
            val maxSpecBonus = spec.bonusForTier(WorldCatalog.MAX_MONUMENT_TIER)

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isUnlocked) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                    }
                ),
                border = if (isUnlocked && !isMax) BorderStroke(1.5.dp, GoldBurnished.copy(alpha = 0.65f)) else null,
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = if (isUnlocked) 3.dp else 1.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .testTag("monument_card_${spec.id}")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = when {
                                    currentTier >= 3 -> GoldBright.copy(alpha = 0.25f)
                                    currentTier in 1..2 -> EmeraldBuilt.copy(alpha = 0.14f)
                                    !isUnlocked -> MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = when {
                                        isMax -> Icons.Filled.CheckCircle
                                        !isUnlocked -> Icons.Filled.Lock
                                        else -> Icons.Filled.AccountBalance
                                    },
                                    contentDescription = null,
                                    tint = when {
                                        currentTier >= 3 -> GoldBurnished
                                        currentTier in 1..2 -> EmeraldBuilt
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = spec.name,
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = "${spec.architecturalStyle} • ${spec.tierLabel(currentTier)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (currentTier > 0) EmeraldBuilt else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (t in 1..3) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (t <= currentTier) GoldBurnished else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                    modifier = Modifier.size(width = 16.dp, height = 8.dp)
                                ) {}
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = spec.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = GoldBurnished,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = when {
                                isMax -> strings.activePassiveBonus(maxSpecBonus)
                                currentTier > 0 -> strings.monumentTierMaxBonus(activeSpecBonus, maxSpecBonus)
                                else -> strings.monumentTierMaxBonus(tierOneBonus, maxSpecBonus)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isMax) {
                            "Palier 3/3 atteint • +${spec.completionDiamonds} 💎 reçus"
                        } else {
                            "Achèvement Palier 3/3 : +${spec.completionDiamonds} 💎"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF00A896),
                        fontWeight = FontWeight.SemiBold
                    )

                    if (!isUnlocked && prevSpec != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("monument_locked_badge_${spec.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = strings.monumentLockedPrevRequired(
                                        prevSpec.name,
                                        prevSpec.worldNumber,
                                        prevTier
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (isMax) {
                        Surface(
                            color = GoldBright.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = strings.monumentMaxedBadge,
                                style = MaterialTheme.typography.labelLarge,
                                color = GoldBurnished,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        Button(
                            onClick = {
                                if (state.profile.hapticsEnabled) {
                                    runCatching {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                }
                                audio?.playBuild()
                                voice?.speakPraise(PraiseCue.WONDER_BUILT, langState.currentLanguage)
                                onBuildMonument(spec)
                            },
                            enabled = canAfford,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (currentTier == 0) MaterialTheme.colorScheme.primary else GoldBright,
                                contentColor = if (currentTier == 0) Color.White else SapphireDeep
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("build_button_${spec.id}")
                        ) {
                            Icon(
                                imageVector = if (isUnlocked) Icons.Filled.Build else Icons.Filled.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    !isUnlocked -> strings.monumentLockedBtn
                                    currentTier == 0 -> strings.buildBtn(nextCost)
                                    else -> strings.upgradeBtn(currentTier + 1, nextCost)
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}
