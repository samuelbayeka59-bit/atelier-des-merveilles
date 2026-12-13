package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.LocalAtelierAudio
import com.example.data.model.LeaderboardDisplayRow
import com.example.data.model.LeaderboardLeague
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
            val league = snapshot.league
            val primaryColor = Color(league.primaryHex)
            val secondaryColor = Color(league.secondaryHex)
            val accentColor = Color(league.accentHex)
            val borderColor = Color(league.borderHex)
            val surfaceTintColor = Color(league.surfaceTintHex)
            val onAccentColor = Color(league.onAccentHex)
            val selfWinPct = formatWinPercentage(profile)

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                surfaceTintColor.copy(alpha = 0.28f),
                                MaterialTheme.colorScheme.background
                            )
                        )
                    ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                // Premium League Header Card
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = surfaceTintColor),
                        border = BorderStroke(1.5.dp, borderColor.copy(alpha = 0.85f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp)
                            .testTag("league_header_banner")
                    ) {
                        Column(
                            modifier = Modifier
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            secondaryColor,
                                            primaryColor,
                                            surfaceTintColor
                                        )
                                    )
                                )
                                .padding(18.dp)
                        ) {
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
                                        shape = CircleShape,
                                        color = accentColor.copy(alpha = 0.16f),
                                        border = BorderStroke(1.5.dp, borderColor),
                                        modifier = Modifier.size(50.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = league.badgeIcon,
                                                fontSize = 24.sp
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = league.title,
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = Color.White
                                        )
                                        Text(
                                            text = when {
                                                !isCloudMode && snapshot.currentUserRow.rank == 0 ->
                                                    "Mode Visiteur • Non inscrit au groupe"
                                                snapshot.isCloudSource ->
                                                    "Classement Officiel en Direct • Top 100"
                                                else ->
                                                    "Classement du Groupe • Top 100"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = accentColor
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = accentColor,
                                    shape = RoundedCornerShape(14.dp),
                                    shadowElevation = 2.dp
                                ) {
                                    Text(
                                        text = if (snapshot.currentUserRow.rank > 0) {
                                            "#${snapshot.currentUserRow.rank} / ${snapshot.totalParticipantsCount}"
                                        } else {
                                            "Visiteur"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = onAccentColor,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = league.motto,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.86f)
                            )
                            Spacer(modifier = Modifier.height(12.dp))

                            // Compact Player League Stats Strip
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.Black.copy(alpha = 0.24f),
                                border = BorderStroke(1.dp, borderColor.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LeagueStatChip(
                                        label = "Architecte",
                                        value = profile.displayName,
                                        accentColor = accentColor,
                                        modifier = Modifier.weight(1.25f)
                                    )
                                    LeagueStatChip(
                                        label = "Niveau",
                                        value = "Niv. ${profile.highestUnlockedLevel}",
                                        accentColor = accentColor,
                                        modifier = Modifier.weight(0.85f)
                                    )
                                    LeagueStatChip(
                                        label = "Victoires",
                                        value = selfWinPct,
                                        accentColor = accentColor,
                                        modifier = Modifier.weight(0.85f)
                                    )
                                    LeagueStatChip(
                                        label = "Points",
                                        value = formatLeaguePoints(profile.totalPointsEarned),
                                        accentColor = accentColor,
                                        modifier = Modifier.weight(1.0f)
                                    )
                                }
                            }

                            if (!isCloudMode) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = {
                                        audio?.playClick()
                                        onOpenNexusAuth()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = accentColor,
                                        contentColor = onAccentColor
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
                    Spacer(modifier = Modifier.height(14.dp))
                }

                // Premium League-Themed Table Header
                item {
                    Surface(
                        color = primaryColor,
                        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                        border = BorderStroke(1.25.dp, borderColor.copy(alpha = 0.8f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp)
                            .testTag("league_leaderboard_table_header")
                    ) {
                        Column(
                            modifier = Modifier
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(secondaryColor, primaryColor, secondaryColor)
                                    )
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${league.badgeIcon}  Top 100 • ${league.title}",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        color = accentColor
                                    )
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = accentColor.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, borderColor.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = "${snapshot.totalParticipantsCount} classé${if (snapshot.totalParticipantsCount > 1) "s" else ""}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = accentColor
                                        ),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            HorizontalDivider(color = borderColor.copy(alpha = 0.4f), thickness = 1.dp)

                            // Table Column Headers
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(surfaceTintColor.copy(alpha = 0.68f))
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "#",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        color = accentColor
                                    ),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.width(38.dp)
                                )
                                Text(
                                    text = "Joueur",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        color = accentColor
                                    ),
                                    modifier = Modifier
                                        .weight(1.30f)
                                        .padding(start = 6.dp)
                                )
                                Text(
                                    text = "Niv.",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        color = accentColor
                                    ),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(0.56f)
                                )
                                Text(
                                    text = "Victoire",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        color = accentColor
                                    ),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(0.68f)
                                )
                                Text(
                                    text = "Points",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        color = accentColor
                                    ),
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(0.86f)
                                )
                            }
                        }
                    }
                }

                if (snapshot.topHundred.isEmpty()) {
                    item {
                        Surface(
                            color = surfaceTintColor,
                            shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                            border = BorderStroke(1.dp, borderColor.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 640.dp)
                        ) {
                            Text(
                                text = "Aucun autre architecte classé dans la ${league.title} pour le moment. Connectez votre compte Nexus pour inscrire votre rang !",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.85f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                } else {
                    val lastTopIdx = snapshot.topHundred.lastIndex
                    itemsIndexed(
                        items = snapshot.topHundred,
                        key = { _, it -> "top_${it.rank}_${it.userId}" }
                    ) { index, row ->
                        LeagueTableRow(
                            row = row,
                            league = league,
                            strings = strings,
                            isEvenRow = index % 2 == 0,
                            isLastRow = index == lastTopIdx,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 640.dp)
                        )
                    }
                }

                if (snapshot.currentUserRow.rank > 100) {
                    item {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 640.dp)
                                .padding(vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = null,
                                tint = accentColor
                            )
                            Text(
                                text = strings.yourCurrentRank,
                                style = MaterialTheme.typography.labelMedium,
                                color = accentColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.5.dp, borderColor),
                            color = surfaceTintColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 640.dp)
                                .testTag("leaderboard_user_rank_card")
                        ) {
                            LeagueTableRow(
                                row = snapshot.currentUserRow,
                                league = league,
                                strings = strings,
                                isEvenRow = true,
                                isLastRow = true,
                                standaloneCard = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(12.dp))
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = surfaceTintColor.copy(alpha = 0.82f)
                        ),
                        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp)
                    ) {
                        Text(
                            text = "Votre position dans la ${league.title} est calculée en temps réel selon vos points cumulés. Progressez dans les mondes pour accéder aux divisions supérieures !",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.86f),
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
                                        Text(
                                            text = "${snapshot.league.badgeIcon} ${snapshot.league.title}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color(snapshot.league.borderHex),
                                            fontWeight = FontWeight.Bold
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

private fun formatLeaguePoints(points: Long): String {
    val digits = points.coerceAtLeast(0L).toString()
    if (digits.length <= 3) return digits
    val sb = StringBuilder(digits.length + digits.length / 3)
    var count = 0
    for (i in digits.length - 1 downTo 0) {
        if (count > 0 && count % 3 == 0) sb.append(' ')
        sb.append(digits[i])
        count++
    }
    return sb.reverse().toString()
}

@Composable
private fun LeagueStatChip(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.7f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.ExtraBold,
                color = accentColor
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LeagueTableRow(
    row: LeaderboardDisplayRow,
    league: LeaderboardLeague,
    strings: AtelierStrings,
    isEvenRow: Boolean,
    isLastRow: Boolean,
    standaloneCard: Boolean = false,
    modifier: Modifier = Modifier
) {
    val primaryColor = Color(league.primaryHex)
    val accentColor = Color(league.accentHex)
    val borderColor = Color(league.borderHex)
    val surfaceTintColor = Color(league.surfaceTintHex)

    val rowShape = when {
        standaloneCard -> RoundedCornerShape(18.dp)
        isLastRow -> RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)
        else -> RoundedCornerShape(0.dp)
    }

    val badgeColor = when (row.rank) {
        1 -> Color(0xFFFFD700)
        2 -> Color(0xFFD8DEE9)
        3 -> Color(0xFFCD7F32)
        else -> primaryColor.copy(alpha = 0.85f)
    }
    val badgeTextColor = if (row.rank <= 3) SapphireDeep else Color.White

    val played = row.gamesWonCount + row.gamesLostCount
    val winPctText = formatWinPercentage(row.winRatePercent, played)
    val winPctColor = when {
        played <= 0L -> Color.White.copy(alpha = 0.65f)
        row.winRatePercent >= 50.0 -> Color(0xFF6EE7B7)
        else -> accentColor
    }

    val baseBg = when {
        row.isCurrentUser -> accentColor.copy(alpha = 0.22f)
        row.rank == 1 -> Color(0xFFFFD700).copy(alpha = 0.14f)
        row.rank == 2 -> Color(0xFFE2E8F0).copy(alpha = 0.10f)
        row.rank == 3 -> Color(0xFFCD7F32).copy(alpha = 0.12f)
        isEvenRow -> surfaceTintColor
        else -> primaryColor.copy(alpha = 0.72f)
    }

    Box(
        modifier = modifier
            .clip(rowShape)
            .background(baseBg)
            .border(
                width = if (row.isCurrentUser) 1.75.dp else 0.75.dp,
                color = if (row.isCurrentUser) accentColor else borderColor.copy(alpha = 0.35f),
                shape = rowShape
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = badgeColor,
                    border = if (row.rank <= 3) BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)) else BorderStroke(1.dp, borderColor.copy(alpha = 0.45f)),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (row.rank == 1) "👑" else "#${row.rank}",
                            fontSize = if (row.rank == 1) 15.sp else 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = badgeTextColor,
                            maxLines = 1
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1.30f)
                        .padding(start = 8.dp, end = 4.dp)
                ) {
                    Text(
                        text = if (row.isCurrentUser) "${row.displayName} ${strings.youTag}" else row.displayName,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (row.isCurrentUser || row.rank <= 3) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (row.isCurrentUser) accentColor else Color.White
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (row.rank <= 3) {
                        Text(
                            text = when (row.rank) {
                                1 -> "Leader du groupe"
                                2 -> "2e du groupe"
                                else -> "3e du groupe"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            maxLines = 1
                        )
                    }
                }

                Text(
                    text = "${row.highestLevel}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.92f)
                    ),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(0.56f)
                )

                Text(
                    text = winPctText,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = winPctColor
                    ),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier
                        .weight(0.68f)
                        .testTag("leaderboard_row_win_rate_${row.rank}")
                )

                Row(
                    modifier = Modifier.weight(0.86f),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (row.rank <= 3) {
                        Icon(
                            imageVector = Icons.Filled.EmojiEvents,
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier
                                .size(13.dp)
                                .padding(end = 2.dp)
                        )
                    }
                    Text(
                        text = formatLeaguePoints(row.totalPointsEarned),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = if (row.rank == 1 || row.isCurrentUser) accentColor else Color.White
                        ),
                        textAlign = TextAlign.End,
                        maxLines = 1
                    )
                }
            }
            if (!isLastRow) {
                HorizontalDivider(
                    color = borderColor.copy(alpha = 0.22f),
                    thickness = 0.6.dp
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
