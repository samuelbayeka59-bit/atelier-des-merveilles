package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.LocalAtelierAudio
import com.example.data.model.LeaderboardDisplayRow
import com.example.data.model.WorldCatalog
import com.example.i18n.AtelierStrings
import com.example.i18n.LocalAtelierStrings
import com.example.nexus.NexusAccountSummary
import com.example.ui.components.MatchStatsCard
import com.example.ui.components.PseudoRegistrationDialog
import com.example.ui.components.formatWinPercentage
import com.example.ui.theme.AmberStar
import com.example.ui.theme.EmeraldBuilt
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldBurnished
import com.example.ui.theme.SapphireDeep
import com.example.ui.viewmodel.AtelierDashboardState

@Composable
fun ProfileAndTrophiesScreen(
    state: AtelierDashboardState,
    cloudEmail: String?,
    isCloudMode: Boolean,
    nexusAccount: NexusAccountSummary?,
    onRenamePseudo: (String) -> Unit,
    onSignOutNexus: () -> Unit,
    onOpenNexusAuth: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAtelierStrings.current
    val profile = state.profile
    val rank = WorldCatalog.rankForPoints(profile.totalPointsEarned)
    val nextRank = WorldCatalog.nextRankFor(rank)
    val nextPoints = rank.nextPoints
    val rankProgress = if (nextPoints != null) {
        ((profile.totalPointsEarned - rank.minPoints).toFloat() / (nextPoints - rank.minPoints).coerceAtLeast(1L)).coerceIn(0f, 1f)
    } else {
        1f
    }

    val audio = LocalAtelierAudio.current
    val unlockedTrophies = WorldCatalog.trophies.count { it.isUnlocked(profile) }
    val snapshot = state.leaderboard
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showRenameDialog by rememberSaveable { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = {
                    audio?.playClick()
                    selectedTab = 0
                },
                text = { Text(strings.tabWorldRank) },
                modifier = Modifier.testTag("tab_leaderboard")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = {
                    audio?.playClick()
                    selectedTab = 1
                },
                text = { Text(strings.tabTrophiesProfile) },
                modifier = Modifier.testTag("tab_trophies")
            )
        }

        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Global Rank Summary Banner
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SapphireDeep),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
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
                                    Icon(
                                        imageVector = Icons.Filled.Public,
                                        contentDescription = null,
                                        tint = GoldBright,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = strings.globalRankTitle,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = Color.White
                                        )
                                        Text(
                                            text = when {
                                                !isCloudMode && snapshot.currentUserRow.rank == 0 ->
                                                    "Mode Visiteur • Non inscrit au classement"
                                                snapshot.isCloudSource -> strings.cloudLeagueLive
                                                else -> strings.top100LeagueSubtitle
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFFB8C6DB)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = GoldBright,
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text(
                                        text = if (snapshot.currentUserRow.rank > 0) {
                                            "#${snapshot.currentUserRow.rank} / ${snapshot.totalParticipantsCount}"
                                        } else {
                                            "Visiteur"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = SapphireDeep,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (snapshot.currentUserRow.rank > 0) {
                                    strings.architectPointsSummary(profile.displayName, profile.totalPointsEarned)
                                } else {
                                    "Mode Visiteur : vous jouez librement sans apparaître dans le classement mondial (${profile.totalPointsEarned} pts locaux)."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFE0E8F5)
                            )
                            if (!isCloudMode) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = {
                                        audio?.playClick()
                                        onOpenNexusAuth()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = GoldBright,
                                        contentColor = SapphireDeep
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("leaderboard_connect_nexus_button")
                                ) {
                                    Icon(Icons.Filled.CloudUpload, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Rejoindre le classement (Compte Nexus)", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = strings.top100Header,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .padding(top = 4.dp)
                    )
                }

                items(snapshot.topHundred, key = { "top_${it.rank}_${it.userId}" }) { row ->
                    LeaderboardRowCard(
                        row = row,
                        strings = strings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                    )
                }

                if (snapshot.currentUserRow.rank > 100) {
                    item {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp)
                                .padding(vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = strings.yourCurrentRank,
                                style = MaterialTheme.typography.labelMedium,
                                color = GoldBurnished,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    item {
                        LeaderboardRowCard(
                            row = snapshot.currentUserRow,
                            strings = strings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp)
                                .testTag("leaderboard_user_rank_card")
                        )
                    }
                }

                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                    ) {
                        Text(
                            text = strings.realRankEmptyHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Architect Identity Card
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(24.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = GoldBright,
                                        modifier = Modifier.size(56.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.MilitaryTech,
                                            contentDescription = null,
                                            tint = Color(0xFF132238),
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column {
                                        Text(
                                            text = profile.displayName,
                                            style = MaterialTheme.typography.headlineSmall
                                        )
                                        Text(
                                            text = if (snapshot.currentUserRow.rank > 0) {
                                                "Rang ${rank.tierNumber}/${WorldCatalog.totalRanksCount} • ${rank.title} (${strings.worldRankTag(snapshot.currentUserRow.rank)})"
                                            } else {
                                                "Rang ${rank.tierNumber}/${WorldCatalog.totalRanksCount} • ${rank.title}"
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = GoldBurnished
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        audio?.playClick()
                                        showRenameDialog = true
                                    },
                                    modifier = Modifier.testTag("edit_pseudo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = strings.pseudoLabel,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Text(
                                text = if (nextPoints != null) {
                                    strings.rankProgressLine(profile.totalPointsEarned, nextPoints)
                                } else {
                                    strings.supremeRankLine(profile.totalPointsEarned)
                                },
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { rankProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp)),
                                color = GoldBurnished
                            )
                            if (nextRank != null) {
                                val remainingPts = (nextRank.minPoints - profile.totalPointsEarned).coerceAtLeast(0L)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = strings.nextRankRemainingLine(remainingPts, nextRank.title),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = GoldBurnished,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Match Statistics Card (Played / Won / Lost / Win %)
                item {
                    MatchStatsCard(
                        profile = profile,
                        strings = strings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                    )
                }

                // Career Stats Grid
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatTile(strings.statLevels, "${profile.levelsCompletedCount}/50 000", Modifier.weight(1f))
                        StatTile(strings.statStars, "${profile.totalStars}/150 000", Modifier.weight(1f))
                        StatTile(strings.statMonuments, "${profile.monumentsBuiltCount}/${WorldCatalog.monuments.size}", Modifier.weight(1f))
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatTile(strings.statTotalPoints, "${profile.totalPointsEarned}", Modifier.weight(1f))
                        StatTile(strings.statAdsWatched, "${profile.adsWatchedCount}", Modifier.weight(1f))
                        StatTile(strings.statTrophies, "$unlockedTrophies/${WorldCatalog.trophies.size}", Modifier.weight(1f))
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatTile("Diamants", "${profile.diamonds} 💎", Modifier.weight(1f))
                        StatTile("Meilleur Combo", "${profile.bestComboStreak}", Modifier.weight(1f))
                        StatTile("Fantastiques", "${profile.fantasticLevelsCompleted}/10 000", Modifier.weight(1f))
                    }
                }

                // Trophies Section Header
                item {
                    Text(
                        text = strings.trophiesHeader(unlockedTrophies, WorldCatalog.trophies.size),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .padding(top = 6.dp)
                    )
                }

                items(WorldCatalog.trophies, key = { it.id }) { trophy ->
                    val unlocked = trophy.isUnlocked(profile)
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (unlocked) {
                                MaterialTheme.colorScheme.surface
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            }
                        ),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (unlocked) GoldBright.copy(alpha = 0.25f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                modifier = Modifier.size(46.dp)
                            ) {
                                Icon(
                                    imageVector = if (unlocked) Icons.Filled.EmojiEvents else Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = if (unlocked) GoldBurnished else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(11.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = trophy.title,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = trophy.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (unlocked) EmeraldBuilt.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = if (unlocked) strings.obtainedBadge else trophy.requirementText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (unlocked) EmeraldBuilt else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Compte Cloud / Synchronisation Multi-appareils Card
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = when {
                                    isCloudMode && !cloudEmail.isNullOrBlank() -> "Compte Nexus Cloud actif ($cloudEmail)"
                                    nexusAccount != null -> "${strings.cloudSaveActive} (@${nexusAccount.username})"
                                    else -> "Mode Visiteur (hors classement)"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isCloudMode) {
                                    "ID Joueur : ${profile.userId}\nConnectez-vous à Internet pour sauvegarder vos parties, points et classement dans le Cloud et tout retrouver sur un autre téléphone."
                                } else {
                                    "Mode Visiteur : vos parties et classements restent visibles sans Internet sur cet appareil. Connectez-vous à Internet et à un Compte Nexus pour sauvegarder vos parties dans le Cloud."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val gamesToShow = profile.linkedGames.ifEmpty { listOf(profile.currentGameName) }
                            if (gamesToShow.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Jeu actif : ${profile.currentGameName} • Jeux liés : ${gamesToShow.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = GoldBurnished,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            if (isCloudMode || nexusAccount != null) {
                                OutlinedButton(
                                    onClick = {
                                        audio?.playClick()
                                        onSignOutNexus()
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("profile_sign_out_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Changer de compte / Déconnexion", style = MaterialTheme.typography.labelLarge)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        audio?.playClick()
                                        onOpenNexusAuth()
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("profile_connect_nexus_button")
                                ) {
                                    Icon(Icons.Filled.CloudUpload, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Connecter un Compte Nexus", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }

    if (showRenameDialog) {
        PseudoRegistrationDialog(
            initialName = profile.displayName,
            isDismissible = true,
            onConfirmPseudo = { newName ->
                onRenamePseudo(newName)
                showRenameDialog = false
            },
            onDismiss = { showRenameDialog = false }
        )
    }
}

@Composable
private fun LeaderboardRowCard(
    row: LeaderboardDisplayRow,
    strings: AtelierStrings,
    modifier: Modifier = Modifier
) {
    val badgeColor = when (row.rank) {
        1 -> Color(0xFFFFD700)
        2 -> Color(0xFFC0C0C0)
        3 -> Color(0xFFCD7F32)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val badgeTextColor = if (row.rank <= 3) SapphireDeep else MaterialTheme.colorScheme.onSurfaceVariant

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (row.isCurrentUser) {
                GoldBright.copy(alpha = 0.16f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = if (row.isCurrentUser) BorderStroke(1.5.dp, GoldBurnished) else null,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = badgeColor,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "#${row.rank}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = badgeTextColor
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            val played = row.gamesWonCount + row.gamesLostCount
            val winPctText = formatWinPercentage(row.winRatePercent, played)
            val winPctColor = when {
                played <= 0L -> MaterialTheme.colorScheme.onSurfaceVariant
                row.winRatePercent >= 50.0 -> EmeraldBuilt
                else -> GoldBurnished
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (row.isCurrentUser) "${row.displayName} ${strings.youTag}" else row.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (row.isCurrentUser || row.rank <= 3) FontWeight.Bold else FontWeight.Medium
                )
                Text(
                    text = strings.levelOf5000Short(row.highestLevel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = strings.leaderboardWinRateShort(winPctText),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = winPctColor,
                    modifier = Modifier.testTag("leaderboard_row_win_rate_${row.rank}")
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (row.rank <= 3) {
                    Icon(
                        imageVector = Icons.Filled.EmojiEvents,
                        contentDescription = null,
                        tint = AmberStar,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = "${row.totalPointsEarned} ${strings.ptsUnit}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = GoldBurnished
                )
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
