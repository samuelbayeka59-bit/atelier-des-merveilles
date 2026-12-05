package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.UserProfile
import com.example.i18n.AtelierStrings
import com.example.ui.theme.EmeraldBuilt
import com.example.ui.theme.GoldBurnished
import com.example.ui.theme.RubyHeart
import com.example.ui.theme.SapphireDeep
import java.util.Locale
import kotlin.math.abs

fun formatWinPercentage(winRatePercent: Double, gamesPlayed: Long): String {
    if (gamesPlayed <= 0L) return "0 %"
    val clamped = winRatePercent.coerceIn(0.0, 100.0)
    val rounded = clamped.toInt().toDouble()
    return if (abs(clamped - rounded) < 0.05) {
        "${clamped.toInt()} %"
    } else {
        String.format(Locale.getDefault(), "%.1f %%", clamped)
    }
}

fun formatWinPercentage(profile: UserProfile): String =
    formatWinPercentage(profile.winRatePercent, profile.gamesPlayedCount)

@Composable
fun MatchStatsCard(
    profile: UserProfile,
    strings: AtelierStrings,
    modifier: Modifier = Modifier
) {
    val played = profile.gamesPlayedCount
    val won = profile.gamesWonCount.coerceAtLeast(0L)
    val lost = profile.gamesLostCount.coerceAtLeast(0L)
    val winPctText = formatWinPercentage(profile)
    val winFraction = if (played > 0L) (won.toFloat() / played.toFloat()).coerceIn(0f, 1f) else 0f

    val badgeColor = when {
        played == 0L -> MaterialTheme.colorScheme.surfaceVariant
        winFraction >= 0.5f -> EmeraldBuilt
        else -> GoldBurnished
    }
    val badgeTextColor = if (played == 0L) MaterialTheme.colorScheme.onSurfaceVariant else Color.White

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = modifier.testTag("match_stats_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                        color = SapphireDeep,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Equalizer,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = strings.matchStatsTitle,
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                Surface(
                    color = badgeColor,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("match_stats_win_rate_badge")
                ) {
                    Text(
                        text = "${strings.matchStatsWinRateLabel} : $winPctText",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = badgeTextColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Visual Win/Loss Ratio Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (played > 0L) {
                    Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                        if (winFraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .weight(winFraction.coerceAtLeast(0.01f))
                                    .fillMaxHeight()
                                    .background(EmeraldBuilt)
                            )
                        }
                        val lossFraction = (1f - winFraction)
                        if (lossFraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .weight(lossFraction.coerceAtLeast(0.01f))
                                    .fillMaxHeight()
                                    .background(RubyHeart)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MatchStatMetricPill(
                    icon = Icons.Filled.SportsEsports,
                    tint = MaterialTheme.colorScheme.primary,
                    value = "$played",
                    label = strings.matchStatsPlayedLabel,
                    tag = "match_stats_played_count",
                    modifier = Modifier.weight(1f)
                )
                MatchStatMetricPill(
                    icon = Icons.Filled.CheckCircle,
                    tint = EmeraldBuilt,
                    value = "$won",
                    label = strings.matchStatsWonLabel,
                    tag = "match_stats_won_count",
                    modifier = Modifier.weight(1f)
                )
                MatchStatMetricPill(
                    icon = Icons.Filled.Cancel,
                    tint = RubyHeart,
                    value = "$lost",
                    label = strings.matchStatsLostLabel,
                    tag = "match_stats_lost_count",
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = if (played > 0L) {
                    strings.matchStatsSummaryLine(winPctText, won, played)
                } else {
                    strings.matchStatsEmptyHint
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MatchStatMetricPill(
    icon: ImageVector,
    tint: Color,
    value: String,
    label: String,
    tag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.testTag(tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = tint
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
