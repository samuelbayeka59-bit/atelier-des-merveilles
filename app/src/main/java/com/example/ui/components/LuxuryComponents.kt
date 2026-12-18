package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.ShoppingBag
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ads.AtelierBannerAd
import com.example.ads.AtelierSquareBannerAd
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

fun formatHudPoints(points: Long): String {
    val safe = points.coerceAtLeast(0L)
    return when {
        safe >= 1_000_000L -> String.format(Locale.US, "%.1fM", safe / 1_000_000.0)
        else -> safe.toString()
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
    @Suppress("UNUSED_VARIABLE")
    val ignoredOnlineFlag = isOnline && showBannerActive

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            val useSingleRow = maxWidth >= 340.dp

            if (useSingleRow) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HudLivesPill(
                        isUnlimited = isUnlimited,
                        effectiveLives = effectiveLives,
                        nextLifeMs = nextLifeMs,
                        unlimitedUntilMs = profile.unlimitedLivesUntilMs,
                        effectiveNowMs = effectiveNowMs,
                        onClick = {
                            audio?.playClick()
                            onWatchAdForLife()
                        }
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    HudMusicToggleButton(
                        musicEnabled = musicEnabled,
                        onToggleMusic = onToggleMusic
                    )
                    HudDiamondsPill(diamonds = profile.diamonds)
                    HudPointsPill(
                        points = profile.points,
                        ptsUnit = strings.ptsUnit
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HudLivesPill(
                            isUnlimited = isUnlimited,
                            effectiveLives = effectiveLives,
                            nextLifeMs = nextLifeMs,
                            unlimitedUntilMs = profile.unlimitedLivesUntilMs,
                            effectiveNowMs = effectiveNowMs,
                            onClick = {
                                audio?.playClick()
                                onWatchAdForLife()
                            }
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        HudPointsPill(
                            points = profile.points,
                            ptsUnit = strings.ptsUnit
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(32.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HudDiamondsPill(diamonds = profile.diamonds)
                        HudMusicToggleButton(
                            musicEnabled = musicEnabled,
                            onToggleMusic = onToggleMusic
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HudLivesPill(
    isUnlimited: Boolean,
    effectiveLives: Long,
    nextLifeMs: Long,
    unlimitedUntilMs: Long,
    effectiveNowMs: Long,
    onClick: () -> Unit
) {
    val strings = LocalAtelierStrings.current
    Surface(
        shape = RoundedCornerShape(19.dp),
        color = when {
            isUnlimited -> GoldBright.copy(alpha = 0.22f)
            effectiveLives <= 1L -> RubyHeart.copy(alpha = 0.14f)
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(19.dp))
            .clickable(enabled = !isUnlimited && effectiveLives < 5L, onClick = onClick)
            .testTag("hud_lives_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isUnlimited) Icons.Filled.AllInclusive else Icons.Filled.Favorite,
                contentDescription = strings.livesRemainingDesc,
                tint = if (isUnlimited) GoldBurnished else RubyHeart,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            if (isUnlimited) {
                Text(
                    text = "∞ (${formatDurationHoursMinutes(unlimitedUntilMs - effectiveNowMs)})",
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    color = GoldBurnished,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            } else {
                Text(
                    text = if (effectiveLives < 5L && nextLifeMs > 0L) {
                        "$effectiveLives/5 • ${formatDurationMmSs(nextLifeMs)}"
                    } else {
                        "$effectiveLives/5"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
                if (effectiveLives < 5L) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = CircleShape,
                        color = RubyHeart,
                        modifier = Modifier.size(18.dp)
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
}

@Composable
private fun HudMusicToggleButton(
    musicEnabled: Boolean,
    onToggleMusic: () -> Unit
) {
    val strings = LocalAtelierStrings.current
    Surface(
        shape = CircleShape,
        color = if (musicEnabled) GoldBright.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .clickable(onClick = onToggleMusic)
            .testTag("hud_music_toggle")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (musicEnabled) Icons.Filled.MusicNote else Icons.Filled.MusicOff,
                contentDescription = if (musicEnabled) strings.muteMusicDesc else strings.enableMusicDesc,
                tint = if (musicEnabled) GoldBurnished else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun HudDiamondsPill(diamonds: Long) {
    Surface(
        shape = RoundedCornerShape(19.dp),
        color = Color(0xFF0E3A4A),
        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.65f)),
        modifier = Modifier
            .height(32.dp)
            .testTag("hud_diamonds_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Diamond,
                contentDescription = "Diamants",
                tint = Color(0xFF38BDF8),
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = formatHudPoints(diamonds),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = Color(0xFFE0F7FF),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun HudPointsPill(
    points: Long,
    ptsUnit: String
) {
    Surface(
        shape = RoundedCornerShape(19.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .height(38.dp)
            .widthIn(min = 96.dp)
            .testTag("hud_points_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = ptsUnit,
                tint = GoldBurnished,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = "${formatHudPoints(points)} $ptsUnit",
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
fun CloudSaveReminderBanner(
    isCloudMode: Boolean,
    isOnline: Boolean,
    onConnectClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAtelierStrings.current
    val audio = LocalAtelierAudio.current

    if (!isCloudMode) {
        Surface(
            onClick = {
                audio?.playClick()
                onConnectClick()
            },
            color = SapphireDeep,
            border = BorderStroke(1.dp, GoldBright.copy(alpha = 0.55f)),
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("top_cloud_connect_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudUpload,
                    contentDescription = strings.cloudReminderConnectBtn,
                    tint = GoldBright,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = strings.cloudReminderBannerText,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFF4EFE6),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = GoldBright,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = strings.cloudReminderConnectBtn,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = SapphireDeep,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    } else if (!isOnline) {
        Surface(
            color = Color(0xFF432810),
            border = BorderStroke(1.dp, GoldBright.copy(alpha = 0.7f)),
            modifier = modifier
                .fillMaxWidth()
                .testTag("top_offline_sync_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.WifiOff,
                    contentDescription = strings.offlineLabel,
                    tint = GoldBright,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = strings.cloudOfflineNoticeText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFFFF4DC),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    } else {
        Surface(
            color = SapphireDeep,
            border = BorderStroke(1.dp, EmeraldBuilt.copy(alpha = 0.6f)),
            modifier = modifier
                .fillMaxWidth()
                .testTag("top_cloud_online_reminder_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudDone,
                    contentDescription = strings.onlineLabel,
                    tint = EmeraldBuilt,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = strings.cloudOnlineReminderText,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFEAF7EF),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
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
fun AtelierSquareAdCard(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    AtelierSquareBannerAd(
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
fun OutOfUndosDialog(
    onWatchAd: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAtelierStrings.current
    val audio = LocalAtelierAudio.current
    val pulseTransition = rememberInfiniteTransition(label = "undoDialogPulse")
    val emblemPulse by pulseTransition.animateFloat(
        initialValue = 0.93f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "emblemPulse"
    )
    val haloAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "haloAlpha"
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = SapphireDeep,
            border = BorderStroke(2.dp, GoldBright),
            shadowElevation = 22.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .testTag("out_of_undos_dialog")
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF1D3557),
                                SapphireDeep,
                                Color(0xFF0A1628)
                            )
                        )
                    )
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = GoldBright.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, GoldBright.copy(alpha = 0.65f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = GoldBright,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = strings.undoPackRewardBadge,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = GoldBright,
                                letterSpacing = 1.sp
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Box(
                    modifier = Modifier.size(92.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(92.dp)) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFF38BDF8).copy(alpha = haloAlpha * 0.55f),
                                    GoldBright.copy(alpha = haloAlpha * 0.25f),
                                    Color.Transparent
                                ),
                                center = Offset(cx, cy),
                                radius = size.minDimension * 0.50f
                            ),
                            radius = size.minDimension * 0.50f,
                            center = Offset(cx, cy)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0F2942),
                        border = BorderStroke(2.5.dp, GoldBright),
                        modifier = Modifier
                            .size(68.dp)
                            .graphicsLayer {
                                scaleX = emblemPulse
                                scaleY = emblemPulse
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                contentDescription = null,
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = strings.outOfUndosDialogTitle,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    ),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = strings.outOfUndosDialogMsg,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = Color.White.copy(alpha = 0.86f)
                    ),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))

                // 1-Video -> +2 Undos Showcase Card
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = GoldBright.copy(alpha = 0.13f),
                    border = BorderStroke(1.5.dp, GoldBright.copy(alpha = 0.78f)),
                    modifier = Modifier.fillMaxWidth()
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayCircle,
                                contentDescription = null,
                                tint = GoldBright,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = strings.undoSingleVideoLabel,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            )
                        }
                        Text(
                            text = "➜",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = GoldBright
                            )
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                contentDescription = null,
                                tint = Color(0xFF00F5D4),
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = strings.undoSingleRewardValue,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF00F5D4)
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = strings.undoSingleVideoHint,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00F5D4)
                    ),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        audio?.playClick()
                        onWatchAd()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoldBright,
                        contentColor = SapphireDeep
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("watch_ad_undo_step_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayCircle,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.watchAdUndoBtn,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.ExtraBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                TextButton(
                    onClick = {
                        audio?.playClick()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("out_of_undos_cancel_button")
                ) {
                    Text(
                        text = strings.cancelBtn,
                        color = Color.White.copy(alpha = 0.78f),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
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
        RewardedAdPurpose.UNDO_PACK -> strings.undoPackRewardBadge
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

@Composable
fun AdUnavailableAlertDialog(
    title: String,
    message: String,
    okLabel: String,
    isOffline: Boolean = true,
    onDismiss: () -> Unit
) {
    val audio = LocalAtelierAudio.current
    val accentTint = if (isOffline) RubyHeart else GoldBurnished
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        ),
        icon = {
            Surface(
                shape = CircleShape,
                color = accentTint.copy(alpha = 0.16f),
                modifier = Modifier.size(56.dp)
            ) {
                Icon(
                    imageVector = if (isOffline) Icons.Filled.WifiOff else Icons.Filled.PlayCircle,
                    contentDescription = null,
                    tint = accentTint,
                    modifier = Modifier.padding(14.dp)
                )
            }
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    audio?.playClick()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = GoldBurnished,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("ad_unavailable_ok_button")
            ) {
                Text(okLabel, fontWeight = FontWeight.Bold)
            }
        }
    )
}
