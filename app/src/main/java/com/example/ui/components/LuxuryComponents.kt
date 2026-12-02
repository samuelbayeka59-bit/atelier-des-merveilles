package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ads.AtelierBannerAd
import com.example.audio.LocalAtelierAudio
import com.example.data.model.UserProfile
import com.example.i18n.LocalAtelierStrings
import com.example.ui.theme.EmeraldBuilt
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldBurnished
import com.example.ui.theme.RubyHeart
import com.example.ui.theme.SapphireDeep
import com.example.ui.viewmodel.RewardedAdPurpose
import com.example.ui.viewmodel.RewardedAdState
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

fun formatDurationMmSs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.FRANCE, "%02d:%02d", min, sec)
}

fun formatDurationHoursMinutes(ms: Long): String {
    val totalMin = (ms / 60_000L).coerceAtLeast(0L)
    val h = totalMin / 60L
    val m = totalMin % 60L
    return if (h >= 72L) {
        val d = h / 24L
        val remH = h % 24L
        String.format(Locale.FRANCE, "%dj %02dh", d, remH)
    } else {
        String.format(Locale.FRANCE, "%dh%02d", h, m)
    }
}

@Composable
fun AtelierTopHudBar(
    profile: UserProfile,
    nowMs: Long,
    isOnline: Boolean,
    showBannerActive: Boolean,
    musicEnabled: Boolean = true,
    onToggleMusic: () -> Unit = {},
    onWatchAdForLife: () -> Unit,
    onOnlineClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    nowMsFlow: StateFlow<Long>? = null
) {
    val audio = LocalAtelierAudio.current
    val strings = LocalAtelierStrings.current
    val effectiveNowMs = if (nowMsFlow != null) {
        val liveNow by nowMsFlow.collectAsStateWithLifecycle()
        liveNow
    } else {
        nowMs
    }
    val isUnlimited = profile.isUnlimitedLivesActive(effectiveNowMs)
    val effectiveLives = profile.effectiveLives(effectiveNowMs)
    val nextLifeMs = profile.nextLifeRemainingMs(effectiveNowMs)

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Lives Pill (live 10-min countdown or 24h Unlimited badge or tap for 10s ad)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = when {
                    isUnlimited -> GoldBright.copy(alpha = 0.22f)
                    effectiveLives <= 1L -> RubyHeart.copy(alpha = 0.14f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(enabled = !isUnlimited && effectiveLives < 5L) {
                        audio?.playClick()
                        onWatchAdForLife()
                    }
                    .testTag("hud_lives_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isUnlimited) Icons.Filled.AllInclusive else Icons.Filled.Favorite,
                        contentDescription = strings.livesRemainingDesc,
                        tint = if (isUnlimited) GoldBurnished else RubyHeart,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    if (isUnlimited) {
                        Text(
                            text = "∞ (${formatDurationHoursMinutes(profile.unlimitedLivesUntilMs - effectiveNowMs)})",
                            style = MaterialTheme.typography.titleSmall,
                            color = GoldBurnished,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Text(
                            text = if (effectiveLives < 5L && nextLifeMs > 0L) {
                                "$effectiveLives/5 • ${formatDurationMmSs(nextLifeMs)}"
                            } else {
                                "$effectiveLives/5"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (effectiveLives < 5L) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = CircleShape,
                                color = RubyHeart,
                                modifier = Modifier.size(20.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = strings.watchAd10sLifeBtn,
                                    tint = Color.White,
                                    modifier = Modifier.padding(2.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Connection / Ad Status Chip + Quick Music Mute Toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (showBannerActive) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            audio?.playClick()
                            onOnlineClick()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isOnline) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                            contentDescription = if (isOnline) strings.onlineLabel else strings.offlineLabel,
                            tint = if (isOnline) EmeraldBuilt else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (showBannerActive) strings.onlineLabel else strings.offlineLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = if (musicEnabled) GoldBright.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleMusic)
                        .testTag("hud_music_toggle")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (musicEnabled) Icons.Filled.MusicNote else Icons.Filled.MusicOff,
                            contentDescription = if (musicEnabled) strings.muteMusicDesc else strings.enableMusicDesc,
                            tint = if (musicEnabled) GoldBurnished else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Points Pill
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.testTag("hud_points_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = strings.ptsUnit,
                        tint = GoldBurnished,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${profile.points} ${strings.ptsUnit}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
    }
}

@Composable
fun AdMobBannerBar(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    AtelierBannerAd(
        visible = visible,
        modifier = modifier
    )
}

@Composable
fun OutOfLivesDialog(
    nextLifeRemainingMs: Long,
    onWatchAd: () -> Unit,
    onOpenShop: () -> Unit,
    onDismiss: () -> Unit,
    profile: UserProfile? = null,
    nowMsFlow: StateFlow<Long>? = null
) {
    val strings = LocalAtelierStrings.current
    val liveRemainingMs = if (profile != null && nowMsFlow != null) {
        val liveNow by nowMsFlow.collectAsStateWithLifecycle()
        profile.nextLifeRemainingMs(liveNow)
    } else {
        nextLifeRemainingMs
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Surface(
                shape = CircleShape,
                color = RubyHeart.copy(alpha = 0.15f),
                modifier = Modifier.size(56.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = RubyHeart,
                    modifier = Modifier.padding(14.dp)
                )
            }
        },
        title = {
            Text(
                text = strings.outOfLivesDialogTitle,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.outOfLivesTimerText(formatDurationMmSs(liveRemainingMs)),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = strings.outOfLivesAdHint,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            val audio = LocalAtelierAudio.current
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        audio?.playClick()
                        onWatchAd()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoldBurnished,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("watch_10s_ad_button")
                ) {
                    Icon(Icons.Filled.PlayCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.watchAd10sLifeBtn)
                }
                OutlinedButton(
                    onClick = {
                        audio?.playClick()
                        onOpenShop()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.shopPassNavBtn)
                }
                TextButton(
                    onClick = {
                        audio?.playClick()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.waitRechargeBtn)
                }
            }
        }
    )
}

@Composable
fun OutOfHintsDialog(
    onWatchAd: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAtelierStrings.current
    val audio = LocalAtelierAudio.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Surface(
                shape = CircleShape,
                color = GoldBright.copy(alpha = 0.20f),
                modifier = Modifier.size(56.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Lightbulb,
                    contentDescription = null,
                    tint = GoldBurnished,
                    modifier = Modifier.padding(14.dp)
                )
            }
        },
        title = {
            Text(
                text = strings.outOfHintsDialogTitle,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Text(
                text = strings.outOfHintsDialogMsg,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        audio?.playClick()
                        onWatchAd()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoldBurnished,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("watch_10s_ad_hint_button")
                ) {
                    Icon(Icons.Filled.PlayCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.watchAd10sHintBtn)
                }
                TextButton(
                    onClick = {
                        audio?.playClick()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("out_of_hints_cancel_button")
                ) {
                    Text(strings.cancelBtn)
                }
            }
        }
    )
}

@Composable
fun OutOfBonusMovesDialog(
    onWatchAd: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAtelierStrings.current
    val audio = LocalAtelierAudio.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Surface(
                shape = CircleShape,
                color = GoldBright.copy(alpha = 0.20f),
                modifier = Modifier.size(56.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AddCircle,
                    contentDescription = null,
                    tint = GoldBurnished,
                    modifier = Modifier.padding(14.dp)
                )
            }
        },
        title = {
            Text(
                text = strings.outOfBonusMovesDialogTitle,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Text(
                text = strings.outOfBonusMovesDialogMsg,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        audio?.playClick()
                        onWatchAd()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoldBurnished,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("watch_10s_ad_moves_button")
                ) {
                    Icon(Icons.Filled.PlayCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.watchAd10sMovesBtn)
                }
                TextButton(
                    onClick = {
                        audio?.playClick()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("out_of_bonus_moves_cancel_button")
                ) {
                    Text(strings.cancelBtn)
                }
            }
        }
    )
}

@Composable
fun RewardedAdLoadingOverlay(
    adState: RewardedAdState,
    onCancel: () -> Unit
) {
    if (!adState.isLoading) return

    val strings = LocalAtelierStrings.current
    val rewardText = when (adState.purpose) {
        RewardedAdPurpose.WHEEL_SPIN -> strings.rewardPlusWheel
        RewardedAdPurpose.HINT_TOKEN -> strings.rewardPlusHint
        RewardedAdPurpose.BONUS_MOVES_TOKEN -> strings.rewardPlusMovesToken
        RewardedAdPurpose.EXTRA_LIFE -> strings.rewardPlusLife
    }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = SapphireDeep),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .testTag("rewarded_ad_loading_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(
                        color = GoldBright,
                        strokeWidth = 4.dp,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = strings.adLoadingTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = GoldBright,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = strings.adLoadingDesc(rewardText),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFD2DCEB),
                        textAlign = TextAlign.Center
                    )
                    OutlinedButton(
                        onClick = onCancel,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFD2DCEB)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("cancel_ad_loading_button")
                    ) {
                        Text(strings.cancelBtn)
                    }
                }
            }
        }
    }
}

@Composable
fun OfficialStoreRequiredScreen(
    storeName: String,
    onOpenStore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAtelierStrings.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = SapphireDeep),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp)
                .testTag("official_store_required_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = GoldBright.copy(alpha = 0.20f),
                    modifier = Modifier.size(72.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ShoppingBag,
                        contentDescription = null,
                        tint = GoldBright,
                        modifier = Modifier.padding(18.dp)
                    )
                }
                Text(
                    text = strings.officialStoreRequiredTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = GoldBright,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = strings.officialStoreRequiredDesc(storeName),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color(0xFFE0E8F5),
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onOpenStore,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoldBright,
                        contentColor = SapphireDeep
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("open_priority_store_button")
                ) {
                    Text(
                        text = strings.officialStoreOpenBtn(storeName),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
