package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DailyChallengeSpec
import com.example.data.model.UserProfile
import com.example.data.model.WorldCatalog
import com.example.ui.theme.EmeraldBuilt
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldBurnished

@Composable
fun DailyOnlineStreakCard(
    profile: UserProfile,
    isOnline: Boolean,
    todayEpochDay: Long,
    modifier: Modifier = Modifier
) {
    val streak = profile.currentWeekStreakDay(todayEpochDay)
    val weekNum = profile.currentWeekNumber(todayEpochDay)
    val validatedToday = profile.lastLoginStreakDay == todayEpochDay

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (validatedToday) GoldBurnished.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("daily_streak_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        tint = Color(0xFFFF7A00),
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Série de Connexion • Semaine $weekNum",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = when {
                                validatedToday && streak == 7 ->
                                    "7e jour validé (+${UserProfile.WEEKLY_STREAK_BONUS_DIAMONDS} 💎) ! Nouveau cycle dès demain"
                                validatedToday ->
                                    "Jour $streak/7 validé en ligne • Fin de semaine : +${UserProfile.WEEKLY_STREAK_BONUS_DIAMONDS} 💎"
                                streak == 0 && !isOnline ->
                                    "Nouvelle semaine prête • Connectez-vous pour lancer le Jour 1 !"
                                !isOnline ->
                                    "Connectez-vous à Internet aujourd'hui pour garder la série !"
                                else ->
                                    "Synchronisation de votre présence en ligne..."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isOnline) EmeraldBuilt.copy(alpha = 0.14f) else Color(0xFFB91C1C).copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isOnline) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = if (isOnline) EmeraldBuilt else Color(0xFFDC2626),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isOnline) "En ligne" else "Hors ligne",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = if (isOnline) EmeraldBuilt else Color(0xFFDC2626)
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                for (day in 1..7) {
                    val filled = day <= streak
                    val isChestDay = day == 7
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            filled -> EmeraldBuilt
                            isChestDay -> GoldBright.copy(alpha = 0.16f)
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                filled -> GoldBright
                                isChestDay -> GoldBurnished.copy(alpha = 0.65f)
                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = if (isChestDay) "💎" else "J$day",
                                fontSize = if (isChestDay) 14.sp else 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (filled) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isChestDay) "+25" else if (filled) "✓" else "•",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (filled) Color(0xFFFFF3B0) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DailyMiniChallengesCard(
    profile: UserProfile,
    progressMap: Map<String, Int>,
    todayEpochDay: Long,
    onClaimChallenge: (DailyChallengeSpec) -> Unit,
    modifier: Modifier = Modifier
) {
    val claimedToday = profile.resolvedClaimedChallengeIds(todayEpochDay)
    val todaysChallenges = WorldCatalog.dailyChallengesForDay(todayEpochDay)

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("daily_challenges_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = null,
                        tint = GoldBurnished,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Défis Diamants du Jour",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Nouveaux défis chaque jour • Gagnez jusqu'à +15 💎 par objectif",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                todaysChallenges.forEach { spec ->
                    val cur = (progressMap[spec.id] ?: 0).coerceAtMost(spec.targetCount)
                    val isClaimed = spec.id in claimedToday
                    val canClaim = !isClaimed && cur >= spec.targetCount
                    val frac = (cur.toFloat() / spec.targetCount.coerceAtLeast(1)).coerceIn(0f, 1f)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = spec.title,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${spec.description} ($cur/${spec.targetCount})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { frac },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = if (isClaimed || canClaim) Color(0xFF00C2A8) else GoldBurnished
                                )
                            }

                            if (isClaimed) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Défi réclamé",
                                    tint = EmeraldBuilt,
                                    modifier = Modifier.size(28.dp)
                                )
                            } else {
                                Button(
                                    onClick = { onClaimChallenge(spec) },
                                    enabled = canClaim,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (canClaim) EmeraldBuilt else MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = if (canClaim) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("claim_challenge_${spec.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Diamond,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "+${spec.rewardDiamonds}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
