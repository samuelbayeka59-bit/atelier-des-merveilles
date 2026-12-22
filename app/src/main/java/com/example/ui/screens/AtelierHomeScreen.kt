package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.data.model.DailyChallengeSpec
import com.example.data.model.UserProfile
import com.example.data.model.WorldCatalog
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAtelierStrings
import com.example.ui.components.AtelierSquareAdCard
import com.example.ui.components.DailyMiniChallengesCard
import com.example.ui.components.DailyOnlineStreakCard
import com.example.ui.components.MatchStatsCard
import com.example.ui.theme.AmberStar
import com.example.ui.theme.EmeraldBuilt
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldBurnished
import com.example.ui.theme.RubyHeart
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.StateFlow
import com.example.ui.theme.SapphireDeep
import com.example.ui.viewmodel.AtelierDashboardState

@Composable
fun AtelierHomeScreen(
    state: AtelierDashboardState,
    onPlayLevel: (Int) -> Unit,
    onOpenWorlds: () -> Unit,
    onOpenBuilder: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onOpenWheel: () -> Unit,
    onClaimDailyBonus: () -> Unit,
    onOpenLanguagePicker: () -> Unit,
    onShareGame: () -> Unit,
    onRateStore: () -> Unit,
    modifier: Modifier = Modifier,
    isOnline: Boolean = false,
    showSquareBannerAd: Boolean = false,
    christmasGiftClaimedToday: Boolean = false,
    onClaimChristmasGift: () -> Unit = {},
    dailyChallengeProgress: Map<String, Int> = emptyMap(),
    onClaimDailyChallenge: (DailyChallengeSpec) -> Unit = {},
    savedRemainingMoves: Map<Int, Int> = emptyMap(),
    nowMsFlow: StateFlow<Long>? = null
) {
    val audio = LocalAtelierAudio.current
    val strings = LocalAtelierStrings.current
    val langState = LocalAppLanguage.current
    val profile = state.profile
    val currentLevel = profile.highestUnlockedLevel.toInt().coerceIn(1, WorldCatalog.TOTAL_LEVELS)
    val isNextBoss = WorldCatalog.isBossLevel(currentLevel)
    val currentWorld = WorldCatalog.worldForLevel(currentLevel)
    val rank = WorldCatalog.rankForPoints(profile.totalPointsEarned)
    val nextRank = WorldCatalog.nextRankFor(rank)

    val liveNowMs = nowMsFlow?.collectAsState()
    val todayDay by remember(state.nowMs) {
        derivedStateOf { (liveNowMs?.value ?: state.nowMs) / 86_400_000L }
    }
    val canClaimDaily = profile.lastDailyClaimDay < todayDay
    val wheelFreeAvailable = profile.canSpinWheelFree(todayDay)
    val wheelAdsRemaining = (UserProfile.MAX_WHEEL_ADS_PER_DAY - profile.wheelAdsUsedToday(todayDay)).coerceAtLeast(0)

    val nextMonument = WorldCatalog.nextBuildableMonument(state.builtMonuments)
    val nextMonumentTier = nextMonument?.let { state.builtMonuments[it.id]?.tier?.toInt() ?: 0 } ?: 0
    val nextMonumentCost = nextMonument?.costForNextTier(nextMonumentTier) ?: 0L

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Welcome, Rank & Global Leaderboard Quick Rank Pill
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.helloName(profile.displayName),
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = strings.rankWithTierLine(rank.tierNumber, WorldCatalog.totalRanksCount, rank.title),
                            style = MaterialTheme.typography.titleMedium,
                            color = GoldBurnished
                        )
                        if (nextRank != null) {
                            val remainingPts = (nextRank.minPoints - profile.totalPointsEarned).coerceAtLeast(0L)
                            val span = (nextRank.minPoints - rank.minPoints).coerceAtLeast(1L)
                            val pct = ((profile.totalPointsEarned - rank.minPoints).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { pct },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 12.dp)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = GoldBurnished
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = strings.nextRankRemainingLine(remainingPts, nextRank.title),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    val league = state.leaderboard.league
                    Surface(
                        onClick = {
                            audio?.playClick()
                            onOpenLeaderboard()
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = Color(league.primaryHex),
                        border = BorderStroke(1.25.dp, Color(league.borderHex))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = league.badgeIcon,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (state.leaderboard.currentUserRow.rank > 0) {
                                        "#${state.leaderboard.currentUserRow.rank}"
                                    } else {
                                        strings.visitorBadgeLabel
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(league.accentHex)
                                )
                            }
                            Text(
                                text = league.shortName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }
        }

        // Featured Current World Hero Card + Primary Play CTA
        item {
            Card(
                shape = RoundedCornerShape(26.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = currentWorld.imageRes),
                        contentDescription = currentWorld.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(236.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(236.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0x330B1422), Color(0xEC0B1422))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(20.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                color = GoldBright,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = strings.worldBadge(currentWorld.number, WorldCatalog.TOTAL_WORLDS),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SapphireDeep,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            if (currentWorld.isFantastic) {
                                Surface(
                                    color = Color(0xFF00C2A8),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = strings.fantasticBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (isNextBoss) {
                                Surface(
                                    color = RubyHeart,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.Whatshot, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = strings.bossLevelBadge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = currentWorld.name,
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Text(
                            text = "${strings.levelOfTotal(currentLevel, WorldCatalog.TOTAL_LEVELS)} — ${WorldCatalog.levelTitle(currentLevel)}",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color(0xFFE0E8F5)
                        )
                        val pausedLeft = savedRemainingMoves[currentLevel]
                        if (pausedLeft != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                color = Color(0xCC0F172A),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "⏸ $pausedLeft ${strings.movesLeft}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = GoldBright,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = {
                                audio?.playClick()
                                onPlayLevel(currentLevel)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isNextBoss) RubyHeart else GoldBright,
                                contentColor = if (isNextBoss) Color.White else SapphireDeep
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("home_continue_level_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isNextBoss) strings.challengeBossBtn(currentLevel) else strings.playLevelBtn(currentLevel),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        // Compact second banner slot (center of the main screen, right below the Hero card)
        if (showSquareBannerAd) {
            item(key = "home_square_banner_slot") {
                AtelierSquareAdCard(
                    visible = showSquareBannerAd,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                )
            }
        }

        // Festive Christmas Gift Card (v1.4.4 daily holiday bundle)
        item(key = "home_christmas_gift_card") {
            ChristmasGiftCard(
                claimedToday = christmasGiftClaimedToday,
                onClaim = {
                    audio?.playClick()
                    onClaimChristmasGift()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            )
        }

        // Daily Online Streak Card (7-day connection bonus +25 Diamonds)
        item {
            DailyOnlineStreakCard(
                profile = profile,
                isOnline = isOnline,
                todayEpochDay = todayDay,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            )
        }

        // Daily Diamond Mini-Challenges Card
        item {
            DailyMiniChallengesCard(
                profile = profile,
                progressMap = dailyChallengeProgress,
                todayEpochDay = todayDay,
                onClaimChallenge = onClaimDailyChallenge,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            )
        }

        // Daily Fortune Wheel Prominent Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SapphireDeep),
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = GoldBright,
                            modifier = Modifier.size(50.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Casino,
                                contentDescription = null,
                                tint = SapphireDeep,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = strings.dailyWheelTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = GoldBright
                            )
                            Text(
                                text = when {
                                    wheelFreeAvailable -> strings.wheelFreeReady
                                    wheelAdsRemaining > 0 -> strings.wheelAdsLeft(wheelAdsRemaining, UserProfile.MAX_WHEEL_ADS_PER_DAY)
                                    else -> strings.wheelTomorrow
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFD2DCEB)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = {
                            audio?.playClick()
                            onOpenWheel()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldBright,
                            contentColor = SapphireDeep
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("home_open_wheel_button")
                    ) {
                        Text(strings.spinBtn, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Next Monument to Build Card
        if (nextMonument != null) {
            item {
                val canAfford = profile.points >= nextMonumentCost
                val progress = (profile.points.toFloat() / nextMonumentCost.coerceAtLeast(1L)).coerceIn(0f, 1f)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(22.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(46.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AccountBalance,
                                    contentDescription = null,
                                    tint = GoldBurnished,
                                    modifier = Modifier.padding(11.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.activeSiteWorld(nextMonument.worldNumber),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = GoldBurnished
                                )
                                Text(
                                    text = nextMonument.name,
                                    style = MaterialTheme.typography.titleLarge
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (canAfford) EmeraldBuilt.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "$nextMonumentCost ${strings.ptsUnit}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (canAfford) EmeraldBuilt else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = strings.monumentTierMaxBonus(
                                nextMonument.bonusForTier(nextMonumentTier + 1),
                                nextMonument.bonusForTier(WorldCatalog.MAX_MONUMENT_TIER)
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = if (canAfford) EmeraldBuilt else GoldBurnished
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedButton(
                            onClick = {
                                audio?.playClick()
                                onOpenBuilder()
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("home_open_builder_button")
                        ) {
                            Text(
                                text = if (canAfford) strings.buildNowBtn else strings.view100WorldsBtn,
                                style = MaterialTheme.typography.labelLarge
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Daily Chest + Explore 100 Worlds Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (canClaimDaily) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CardGiftcard,
                            contentDescription = null,
                            tint = GoldBurnished,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = strings.dailyChestTitle,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (canClaimDaily) strings.dailyChestReward else strings.dailyChestClaimed,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = {
                                audio?.playGain()
                                onClaimDailyBonus()
                            },
                            enabled = canClaimDaily,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("daily_chest_button")
                        ) {
                            Text(if (canClaimDaily) strings.openBtn else strings.tomorrowBtn)
                        }
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Explore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = strings.worlds5000CardTitle,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = strings.completedOf5000(profile.levelsCompletedCount),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                audio?.playClick()
                                onOpenWorlds()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("home_open_worlds_button")
                        ) {
                            Text(strings.exploreBtn)
                        }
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

        // Quick Language, Share & Play Store Actions Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = strings.communityCardTitle,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                audio?.playClick()
                                onOpenLanguagePicker()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("home_language_button")
                        ) {
                            Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(langState.currentLanguage.regionTag, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                audio?.playClick()
                                onShareGame()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("home_share_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.shareGameBtn, maxLines = 1)
                        }
                    }
                    Button(
                        onClick = {
                            audio?.playClick()
                            onRateStore()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldBright,
                            contentColor = SapphireDeep
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("home_rate_store_button")
                    ) {
                        Icon(Icons.Filled.RateReview, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.rateStoreBtn, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Passive Bonus Banner
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = AmberStar,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = strings.starsAndBonusLine(profile.totalStars, state.passiveBonusPerLevel),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun ChristmasGiftCard(
    claimedToday: Boolean,
    onClaim: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgBrush = if (claimedToday) {
        Brush.horizontalGradient(
            colors = listOf(Color(0xFF19322B), Color(0xFF16253A))
        )
    } else {
        Brush.horizontalGradient(
            colors = listOf(Color(0xFF7B1123), Color(0xFF165B33))
        )
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(
            width = 1.5.dp,
            color = if (claimedToday) GoldBurnished.copy(alpha = 0.45f) else GoldBright
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (claimedToday) 1.dp else 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(bgBrush)
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (claimedToday) GoldBurnished.copy(alpha = 0.25f) else GoldBright,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.CardGiftcard,
                                contentDescription = "Cadeaux de Noël",
                                tint = if (claimedToday) GoldBright else Color(0xFF7B1123),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Surface(
                            color = GoldBright.copy(alpha = 0.20f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "🎄 ÉDITION SPÉCIALE NOËL v1.4.4",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldBright,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (claimedToday) "Cadeau du jour ouvert" else "Cadeaux de Noël quotidiens",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Text(
                    text = "+250 pts • +15 diamants • +2 indices • +2 jetons • +2 annulations • +1 vie",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFF6E7C1),
                    fontWeight = FontWeight.Medium
                )

                Button(
                    onClick = onClaim,
                    enabled = !claimedToday,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoldBright,
                        contentColor = SapphireDeep,
                        disabledContainerColor = Color(0xFF2B4159),
                        disabledContentColor = Color(0xFFB8C6DB)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("claim_christmas_gift_button")
                ) {
                    Icon(
                        imageVector = if (claimedToday) Icons.Filled.AutoAwesome else Icons.Filled.CardGiftcard,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (claimedToday) "Déjà récupéré — Revenez demain" else "Ouvrir le cadeau",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

