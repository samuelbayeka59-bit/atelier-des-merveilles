package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.AudioSettingsState
import com.example.audio.LocalAtelierAudio
import com.example.audio.LocalAtelierVoice
import com.example.audio.MusicTrackChoice
import com.example.data.model.ThemeMode
import com.example.data.model.UserProfile
import com.example.data.policies.GamePolicies
import com.example.data.policies.PolicyDocumentSpec
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAtelierStrings
import com.example.notifications.AtelierNotificationManager
import com.example.notifications.AtelierNotificationType
import com.example.util.CommunityActions
import com.example.util.ExternalLinkOpener
import com.example.util.LinkPreflightResult
import java.io.File
import kotlinx.coroutines.launch
import com.example.ui.components.formatDurationHoursMinutes
import com.example.ui.components.formatDurationMmSs
import com.example.ui.theme.EmeraldBuilt
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldBurnished
import com.example.ui.theme.RubyHeart
import com.example.ui.theme.SapphireDeep
import com.example.ui.viewmodel.AtelierDashboardState
import com.example.ui.viewmodel.BannerAdTestMode
import kotlinx.coroutines.flow.StateFlow

@Composable
fun PremiumSettingsAndShopScreen(
    state: AtelierDashboardState,
    isDeviceOnline: Boolean,
    bannerTestMode: BannerAdTestMode,
    onChangeBannerTestMode: (BannerAdTestMode) -> Unit,
    onTestRewardedAd: () -> Unit,
    onOpenWheel: () -> Unit,
    onActivateUnlimitedPass: (durationMs: Long, label: String) -> Unit,
    onPurchaseItem: (cost: Long, addLives: Long, addHints: Long, addMoves: Long, label: String) -> Unit,
    onUpdatePreferences: (seniorLargeText: Boolean, hapticsEnabled: Boolean, themeMode: ThemeMode) -> Unit,
    onShowFeedback: (String) -> Unit,
    onOpenLanguagePicker: () -> Unit,
    onShareGame: () -> Unit,
    onRatePlayStore: () -> Unit,
    onSendEmailFeedback: () -> Unit,
    modifier: Modifier = Modifier,
    nowMsFlow: StateFlow<Long>? = null
) {
    val strings = LocalAtelierStrings.current
    val langState = LocalAppLanguage.current
    val profile = state.profile
    val now = if (nowMsFlow != null) {
        val liveNow by nowMsFlow.collectAsStateWithLifecycle()
        liveNow
    } else {
        state.nowMs
    }
    val effectiveLives = profile.effectiveLives(now)
    val isUnlimited = profile.isUnlimitedLivesActive(now)
    val nextLifeMs = profile.nextLifeRemainingMs(now)
    val missingLives = (UserProfile.MAX_LIVES - effectiveLives).coerceAtLeast(0L)

    val context = LocalContext.current
    val audio = LocalAtelierAudio.current
    val audioState by (audio?.settings?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(AudioSettingsState()) })
    val voice = LocalAtelierVoice.current
    val voiceEnabled by (voice?.voiceEnabled?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(true) })
    val notifState by AtelierNotificationManager.state.collectAsStateWithLifecycle()
    var pendingTestNotificationAfterPerm by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        AtelierNotificationManager.loadState(context)
        if (granted) {
            AtelierNotificationManager.setMasterEnabled(context, true)
            AtelierNotificationManager.scheduleSmartReminders(context, profile, now)
            if (pendingTestNotificationAfterPerm) {
                pendingTestNotificationAfterPerm = false
                AtelierNotificationManager.sendNextSampleNotification(context, profile)
                onShowFeedback(strings.testNotificationSentMsg)
            }
        } else {
            pendingTestNotificationAfterPerm = false
            onShowFeedback(strings.notifPermissionRequiredMsg)
        }
    }

    LaunchedEffect(Unit) {
        AtelierNotificationManager.loadState(context)
    }

    val scope = rememberCoroutineScope()
    var pendingPassDurationMs by remember { mutableStateOf<Long?>(null) }
    var pendingPassLabel by remember { mutableStateOf("") }
    var activePolicyReader by remember { mutableStateOf<PolicyDocumentSpec?>(null) }
    var activePdfPreviewFile by remember { mutableStateOf<File?>(null) }
    var checkingPolicyId by remember { mutableStateOf<String?>(null) }
    var policyLinkIssue by remember { mutableStateOf<PolicyLinkIssueState?>(null) }

    val openPolicySafely: (PolicyDocumentSpec, String, String) -> Unit = { doc, externalUrl, checkKey ->
        if (checkingPolicyId == null) {
            if (!ExternalLinkOpener.hasValidatedInternet(context)) {
                policyLinkIssue = PolicyLinkIssueState(
                    doc = doc,
                    url = externalUrl,
                    title = strings.linkOfflineTitle,
                    message = strings.linkOfflinePolicyMsg,
                    allowForceChrome = false
                )
            } else {
                checkingPolicyId = checkKey
                scope.launch {
                    val result = ExternalLinkOpener.checkUrlReachable(externalUrl)
                    checkingPolicyId = null
                    when (result) {
                        LinkPreflightResult.Reachable -> {
                            if (!ExternalLinkOpener.openInBrowser(context, externalUrl)) {
                                activePolicyReader = doc
                            }
                        }
                        LinkPreflightResult.NoInternet -> {
                            policyLinkIssue = PolicyLinkIssueState(
                                doc = doc,
                                url = externalUrl,
                                title = strings.linkOfflineTitle,
                                message = strings.linkOfflinePolicyMsg,
                                allowForceChrome = false
                            )
                        }
                        LinkPreflightResult.NetworkSlowOrBlocked -> {
                            policyLinkIssue = PolicyLinkIssueState(
                                doc = doc,
                                url = externalUrl,
                                title = strings.linkSlowTitle,
                                message = strings.linkSlowPolicyMsg,
                                allowForceChrome = true
                            )
                        }
                        is LinkPreflightResult.PageUnavailable -> {
                            policyLinkIssue = PolicyLinkIssueState(
                                doc = doc,
                                url = externalUrl,
                                title = strings.linkSlowTitle,
                                message = strings.linkUnavailablePolicyMsg(result.httpCode),
                                allowForceChrome = true
                            )
                        }
                        LinkPreflightResult.InvalidUrl -> {
                            activePolicyReader = doc
                        }
                    }
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Text(
                    text = strings.shopSettingsTitle,
                    style = MaterialTheme.typography.headlineMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = strings.shopSettingsSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Langue (15 langues), Partage & Commentaires Play Store
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            Icon(Icons.Filled.Language, contentDescription = null, tint = GoldBurnished)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.communityCardTitle, style = MaterialTheme.typography.titleLarge)
                        }
                        Surface(
                            color = GoldBright.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "${langState.currentLanguage.regionTag} • ${langState.currentLanguage.nativeName}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = SapphireDeep,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = strings.communityCardSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        onClick = {
                            audio?.playClick()
                            onOpenLanguagePicker()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("settings_language_button")
                    ) {
                        Icon(Icons.Filled.Language, contentDescription = null, tint = GoldBurnished)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("${strings.changeLanguageBtn} (${langState.currentLanguage.nativeName})")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                audio?.playClick()
                                onShareGame()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SapphireDeep,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("settings_share_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.shareGameBtn, maxLines = 1)
                        }

                        Button(
                            onClick = {
                                audio?.playGain()
                                onRatePlayStore()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldBright,
                                contentColor = SapphireDeep
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("settings_rate_playstore_button")
                        ) {
                            Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.ratePlayStoreBtn, maxLines = 1, fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            audio?.playClick()
                            onSendEmailFeedback()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_email_feedback_button")
                    ) {
                        Icon(Icons.Filled.Email, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.sendFeedbackEmailBtn)
                    }

                    OutlinedButton(
                        onClick = {
                            audio?.playClick()
                            CommunityActions.copyShareLink(context, strings, onShowFeedback)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_copy_share_url_button")
                    ) {
                        Text(strings.copyLinkBtn)
                    }
                }
            }
        }

        // Premium Pass Vies Illimitées : 48h (1,99 $) & 1 Semaine (5,00 $)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SapphireDeep),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.AllInclusive, contentDescription = null, tint = GoldBright, modifier = Modifier.size(30.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = strings.passCardTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = GoldBright
                                )
                                Text(
                                    text = strings.passCardSubtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFFD2DCEB)
                                )
                            }
                        }
                    }

                    if (isUnlimited) {
                        Surface(
                            color = EmeraldBuilt.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = strings.passActiveTime(formatDurationHoursMinutes(profile.unlimitedLivesUntilMs - now)),
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        Button(
                            onClick = {
                                audio?.playClick()
                                pendingPassDurationMs = UserProfile.UNLIMITED_PASS_48H_DURATION_MS
                                pendingPassLabel = strings.pass48hBtn
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldBright,
                                contentColor = SapphireDeep
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("shop_buy_pass_48h_button")
                        ) {
                            Text(strings.pass48hBtn, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                audio?.playClick()
                                pendingPassDurationMs = UserProfile.UNLIMITED_PASS_WEEK_DURATION_MS
                                pendingPassLabel = strings.passWeekBtn
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldBuilt,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("shop_buy_pass_week_button")
                        ) {
                            Text(strings.passWeekBtn, fontWeight = FontWeight.Bold)
                        }

                        Text(
                            text = strings.passPreviewNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFB8C6DB)
                        )
                    }
                }
            }
        }

        // Boutique d'Atelier (Vies chères + Boosters + Recharge auto)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.ShoppingBag, contentDescription = null, tint = GoldBurnished)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.shopCardTitle, style = MaterialTheme.typography.titleLarge)
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = when {
                                    isUnlimited -> strings.unlimitedActiveRetryMsg
                                    effectiveLives >= UserProfile.MAX_LIVES -> strings.shopCardSubtitle
                                    else -> strings.nextLifeTimerLine(formatDurationMmSs(nextLifeMs))
                                },
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    ShopRow(
                        icon = Icons.Filled.Favorite,
                        iconTint = RubyHeart,
                        title = strings.shop1LifeTitle,
                        subtitle = strings.shop1LifeDesc,
                        cost = 12_000L,
                        ptsUnit = strings.ptsUnit,
                        canAfford = !isUnlimited && profile.points >= 12_000L && effectiveLives < 5L,
                        onBuy = { onPurchaseItem(12_000L, 1L, 0L, 0L, strings.shop1LifeTitle) },
                        tag = "shop_buy_life"
                    )

                    ShopRow(
                        icon = Icons.Filled.Favorite,
                        iconTint = RubyHeart,
                        title = strings.shop3LivesTitle,
                        subtitle = strings.shop3LivesDesc,
                        cost = 45_000L,
                        ptsUnit = strings.ptsUnit,
                        canAfford = !isUnlimited && profile.points >= 45_000L && missingLives > 0L,
                        onBuy = { onPurchaseItem(45_000L, missingLives.coerceAtLeast(1L), 0L, 0L, strings.shop3LivesTitle) },
                        tag = "shop_buy_full_lives"
                    )

                    ShopRow(
                        icon = Icons.Filled.Lightbulb,
                        iconTint = GoldBurnished,
                        title = strings.shop3HintsTitle,
                        subtitle = strings.shop3HintsDesc,
                        cost = 4_400L,
                        ptsUnit = strings.ptsUnit,
                        canAfford = profile.points >= 4_400L,
                        onBuy = { onPurchaseItem(4_400L, 0L, 3L, 0L, strings.shop3HintsTitle) },
                        tag = "shop_buy_hints"
                    )

                    ShopRow(
                        icon = Icons.Filled.AddCircle,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = strings.shop2MovesTitle,
                        subtitle = strings.shop2MovesDesc,
                        cost = 4_000L,
                        ptsUnit = strings.ptsUnit,
                        canAfford = profile.points >= 4_000L,
                        onBuy = { onPurchaseItem(4_000L, 0L, 0L, 2L, strings.shop2MovesTitle) },
                        tag = "shop_buy_moves"
                    )

                    OutlinedButton(
                        onClick = onOpenWheel,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("shop_open_wheel_button")
                    ) {
                        Icon(Icons.Filled.Casino, contentDescription = null, tint = GoldBurnished)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.dailyWheelTitle)
                    }
                }
            }
        }

        // Politiques du Jeu & Export PDF + Liens Chrome
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Gavel, contentDescription = null, tint = GoldBurnished)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.policiesTitle, style = MaterialTheme.typography.titleLarge)
                    }

                    Text(
                        text = strings.policiesDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        color = GoldBright.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = strings.officialWebsiteTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = GamePolicies.DEFAULT_SITE_BASE_URL,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                textDecoration = TextDecoration.Underline,
                                modifier = Modifier
                                    .clickable(enabled = checkingPolicyId == null) {
                                        openPolicySafely(
                                            GamePolicies.documents.first(),
                                            GamePolicies.DEFAULT_SITE_BASE_URL,
                                            "official_site"
                                        )
                                    }
                                    .padding(vertical = 2.dp)
                            )
                            val isCheckingMainSite = checkingPolicyId == "official_site"
                            Button(
                                onClick = {
                                    audio?.playClick()
                                    openPolicySafely(
                                        GamePolicies.documents.first(),
                                        GamePolicies.DEFAULT_SITE_BASE_URL,
                                        "official_site"
                                    )
                                },
                                enabled = checkingPolicyId == null,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = GoldBurnished,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("open_official_website_button")
                            ) {
                                if (isCheckingMainSite) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.checkingLinkBtn, maxLines = 1)
                                } else {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.openOfficialWebsiteBtn, maxLines = 1, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    GamePolicies.documents.forEach { doc ->
                        val externalUrl = GamePolicies.resolvedExternalUrl(context, doc)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(doc.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = doc.shortDescription,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = externalUrl,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    textDecoration = TextDecoration.Underline,
                                    modifier = Modifier
                                        .clickable(enabled = checkingPolicyId == null) {
                                            openPolicySafely(doc, externalUrl, doc.id)
                                        }
                                        .padding(top = 4.dp, bottom = 2.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { activePolicyReader = doc },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(strings.readInAppBtn)
                                    }
                                    val isCheckingThis = checkingPolicyId == doc.id
                                    Button(
                                        onClick = { openPolicySafely(doc, externalUrl, doc.id) },
                                        enabled = checkingPolicyId == null,
                                        colors = ButtonDefaults.buttonColors(containerColor = SapphireDeep, contentColor = Color.White),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("policy_chrome_${doc.id}")
                                    ) {
                                        if (isCheckingThis) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.checkingLinkBtn, maxLines = 1)
                                        } else {
                                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.openChromeBtn, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            audio?.playClick()
                            runCatching {
                                activePdfPreviewFile = GamePolicies.exportPoliciesPdf(context)
                            }.onFailure {
                                onShowFeedback(strings.playStoreFallbackMsg)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldBurnished,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("export_policies_pdf_button")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.previewSharePdfBtn)
                    }
                }
            }
        }

        // Musiques Variées & Effets Sonores
        if (audio != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = GoldBurnished)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.audioCardTitle, style = MaterialTheme.typography.titleLarge)
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = strings.nowPlayingLine(audioState.currentlyPlayingTrack.title),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = audioState.currentlyPlayingTrack.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = { audio.nextMusicTrack() },
                                        modifier = Modifier.testTag("next_music_track_button")
                                    ) {
                                        Icon(Icons.Filled.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(strings.nextTrackBtn)
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = strings.volumeStatusLine(audioState.systemVolumePercent, audioState.isMediaPlaying),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (audioState.systemVolumePercent == 0) RubyHeart else EmeraldBuilt,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = { audio.raiseDeviceVolumeAndTestGain() },
                                        modifier = Modifier.testTag("test_audio_volume_button")
                                    ) {
                                        Icon(Icons.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(strings.testSoundBtn)
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(strings.bgMusicLabel, style = MaterialTheme.typography.titleMedium)
                                    Text(strings.bgMusicDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Switch(
                                checked = audioState.musicEnabled,
                                onCheckedChange = { audio.setMusicEnabled(it) },
                                modifier = Modifier.testTag("toggle_music")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(strings.sfxLabel, style = MaterialTheme.typography.titleMedium)
                                    Text(strings.sfxDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Switch(
                                checked = audioState.sfxEnabled,
                                onCheckedChange = { audio.setSfxEnabled(it) },
                                modifier = Modifier.testTag("toggle_sfx")
                            )
                        }

                        if (voice != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(strings.voiceLabel, style = MaterialTheme.typography.titleMedium)
                                        Text(strings.voiceDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Switch(
                                    checked = voiceEnabled,
                                    onCheckedChange = { voice.setVoiceEnabled(it, langState.currentLanguage) },
                                    modifier = Modifier.testTag("toggle_voice")
                                )
                            }
                        }

                        Text(strings.chooseTrackLabel, style = MaterialTheme.typography.titleMedium)
                        MusicTrackChoice.entries.forEach { track ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                RadioButton(
                                    selected = audioState.selectedTrackChoice == track,
                                    onClick = { audio.selectMusicTrack(track) }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(track.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(track.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Notifications Séduisantes & Rappels (5 types)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = GoldBurnished)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.notificationsCardTitle, style = MaterialTheme.typography.titleLarge)
                    }

                    Text(
                        text = strings.notificationsCardSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.notificationsMasterLabel,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = notifState.masterEnabled && notifState.permissionGranted,
                            onCheckedChange = { checked ->
                                audio?.playClick()
                                if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !AtelierNotificationManager.hasNotificationPermission(context)
                                ) {
                                    runCatching {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                } else {
                                    AtelierNotificationManager.setMasterEnabled(context, checked)
                                    if (checked) {
                                        AtelierNotificationManager.scheduleSmartReminders(context, profile, now)
                                    }
                                }
                            },
                            modifier = Modifier.testTag("notifications_master_switch")
                        )
                    }

                    if (notifState.masterEnabled) {
                        val notifTypes = listOf(
                            AtelierNotificationType.LIVES_FULL to strings.notifLivesLabel,
                            AtelierNotificationType.DAILY_WHEEL to strings.notifWheelLabel,
                            AtelierNotificationType.BOSS_CHALLENGE to strings.notifBossLabel,
                            AtelierNotificationType.MISS_YOU_FLIRT to strings.notifFlirtLabel,
                            AtelierNotificationType.EVENING_CHEST to strings.notifChestLabel
                        )
                        notifTypes.forEach { (type, label) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = notifState.isTypeEnabled(type),
                                    onCheckedChange = { enabled ->
                                        audio?.playClick()
                                        AtelierNotificationManager.setTypeEnabled(context, type, enabled)
                                        AtelierNotificationManager.scheduleSmartReminders(context, profile, now)
                                    }
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            audio?.playGain()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !AtelierNotificationManager.hasNotificationPermission(context)
                            ) {
                                pendingTestNotificationAfterPerm = true
                                runCatching {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            } else {
                                AtelierNotificationManager.sendNextSampleNotification(context, profile)
                                onShowFeedback(strings.testNotificationSentMsg)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SapphireDeep,
                            contentColor = GoldBright
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("test_notification_button")
                    ) {
                        Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.testNotificationBtn, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Confort & Accessibilité Senior
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(strings.comfortTitle, style = MaterialTheme.typography.titleLarge)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.FormatSize, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(strings.largeTextTitle, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    strings.largeTextDesc,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = profile.seniorLargeText,
                            onCheckedChange = { checked ->
                                onUpdatePreferences(checked, profile.hapticsEnabled, profile.resolvedThemeMode)
                            },
                            modifier = Modifier.testTag("toggle_large_text")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Vibration, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(strings.hapticsTitle, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    strings.hapticsDesc,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = profile.hapticsEnabled,
                            onCheckedChange = { checked ->
                                onUpdatePreferences(profile.seniorLargeText, checked, profile.resolvedThemeMode)
                            },
                            modifier = Modifier.testTag("toggle_haptics")
                        )
                    }

                    Text(strings.visualThemeTitle, style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val currentTheme = profile.resolvedThemeMode
                        ThemeChip(strings.themeAuto, currentTheme == ThemeMode.AUTO) {
                            onUpdatePreferences(profile.seniorLargeText, profile.hapticsEnabled, ThemeMode.AUTO)
                        }
                        ThemeChip(strings.themeLight, currentTheme == ThemeMode.LIGHT) {
                            onUpdatePreferences(profile.seniorLargeText, profile.hapticsEnabled, ThemeMode.LIGHT)
                        }
                        ThemeChip(strings.themeDark, currentTheme == ThemeMode.DARK) {
                            onUpdatePreferences(profile.seniorLargeText, profile.hapticsEnabled, ThemeMode.DARK)
                        }
                    }
                }
            }
        }

        // Simulated Ads Test Console
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.testAdsTitle, style = MaterialTheme.typography.titleLarge)
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isDeviceOnline) strings.networkOnlineText else strings.networkOfflineText,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }

                    Text(strings.bannerBehaviorLabel, style = MaterialTheme.typography.titleMedium)
                    BannerAdTestMode.entries.forEach { mode ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            RadioButton(
                                selected = bannerTestMode == mode,
                                onClick = { onChangeBannerTestMode(mode) }
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(mode.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    OutlinedButton(
                        onClick = onTestRewardedAd,
                        enabled = !isUnlimited && effectiveLives < 5L,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("test_rewarded_ad_button")
                    ) {
                        Icon(Icons.Filled.PlayCircle, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (!isUnlimited && effectiveLives < 5L) {
                                strings.testVideoAdBtn
                            } else {
                                strings.testVideoAdDisabledBtn
                            }
                        )
                    }
                }
            }
        }
    }

    val chosenDuration = pendingPassDurationMs
    if (chosenDuration != null) {
        AlertDialog(
            onDismissRequest = { pendingPassDurationMs = null },
            icon = {
                Icon(Icons.Filled.AllInclusive, contentDescription = null, tint = GoldBurnished, modifier = Modifier.size(40.dp))
            },
            title = {
                Text(pendingPassLabel)
            },
            text = {
                Text(strings.passPreviewNote)
            },
            confirmButton = {
                Button(
                    onClick = {
                        audio?.playGain()
                        val label = pendingPassLabel
                        pendingPassDurationMs = null
                        onActivateUnlimitedPass(chosenDuration, label)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldBright, contentColor = SapphireDeep),
                    modifier = Modifier.testTag("confirm_test_pass_button")
                ) {
                    Text(pendingPassLabel)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPassDurationMs = null }) {
                    Text(strings.cancelBtn)
                }
            }
        )
    }

    val linkIssue = policyLinkIssue
    if (linkIssue != null) {
        AlertDialog(
            onDismissRequest = { policyLinkIssue = null },
            icon = {
                Icon(
                    imageVector = Icons.Filled.WifiOff,
                    contentDescription = null,
                    tint = GoldBurnished,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(linkIssue.title)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = linkIssue.message,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (linkIssue.allowForceChrome) {
                        TextButton(
                            onClick = {
                                val targetUrl = linkIssue.url
                                policyLinkIssue = null
                                if (!ExternalLinkOpener.openInBrowser(context, targetUrl)) {
                                    onShowFeedback(strings.linkSlowOrBlockedMsg)
                                }
                            },
                            modifier = Modifier.testTag("policy_force_chrome_button")
                        ) {
                            Text(strings.tryChromeAnywayBtn)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val docToOpen = linkIssue.doc
                        policyLinkIssue = null
                        activePolicyReader = docToOpen
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SapphireDeep,
                        contentColor = GoldBright
                    ),
                    modifier = Modifier.testTag("policy_fallback_offline_button")
                ) {
                    Text(strings.readOfflineNowBtn, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { policyLinkIssue = null }) {
                    Text(strings.closeBtn)
                }
            }
        )
    }

    val readerDoc = activePolicyReader
    if (readerDoc != null) {
        Dialog(
            onDismissRequest = { activePolicyReader = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = readerDoc.title,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { activePolicyReader = null }) {
                            Text(strings.closeBtn)
                        }
                    }
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(380.dp)
                            .verticalScroll(rememberScrollState())
                            .testTag("policy_reader_content")
                    ) {
                        Text(
                            text = readerDoc.shortDescription,
                            style = MaterialTheme.typography.titleSmall,
                            color = GoldBurnished,
                            fontWeight = FontWeight.SemiBold
                        )
                        readerDoc.paragraphs.forEach { paragraph ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = paragraph,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val pdfPreviewFile = activePdfPreviewFile
    if (pdfPreviewFile != null) {
        val renderedPages = remember(pdfPreviewFile) {
            runCatching {
                val pfd = ParcelFileDescriptor.open(pdfPreviewFile, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                val bitmaps = mutableListOf<Bitmap>()
                for (i in 0 until renderer.pageCount) {
                    val page = renderer.openPage(i)
                    val bmp = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()
                    bitmaps.add(bmp)
                }
                renderer.close()
                pfd.close()
                bitmaps
            }.getOrDefault(emptyList())
        }

        Dialog(
            onDismissRequest = { activePdfPreviewFile = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Politiques_Atelier_des_Merveilles.pdf", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${renderedPages.size} p.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { activePdfPreviewFile = null }) {
                            Text(strings.closeBtn)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(380.dp)
                            .verticalScroll(rememberScrollState())
                            .background(Color(0xFFE7ECF2), RoundedCornerShape(12.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (renderedPages.isEmpty()) {
                            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                Text(strings.previewSharePdfBtn)
                            }
                        } else {
                            renderedPages.forEachIndexed { idx, bmp ->
                                Text(
                                    "${idx + 1} / ${renderedPages.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SapphireDeep
                                )
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "PDF ${idx + 1}",
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            runCatching {
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    pdfPreviewFile
                                )
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/pdf"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(Intent.EXTRA_SUBJECT, strings.appTitle)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, strings.shareChooserTitle))
                            }.onFailure {
                                onShowFeedback(strings.playStoreFallbackMsg)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldBurnished, contentColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.previewSharePdfBtn)
                    }
                }
            }
        }
    }
}

@Composable
private fun ShopRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    cost: Long,
    ptsUnit: String,
    canAfford: Boolean,
    onBuy: () -> Unit,
    tag: String
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(28.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            val audio = LocalAtelierAudio.current
            Button(
                onClick = {
                    audio?.playGain()
                    onBuy()
                },
                enabled = canAfford,
                colors = ButtonDefaults.buttonColors(containerColor = GoldBurnished, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag(tag)
            ) {
                Text("$cost $ptsUnit")
            }
        }
    }
}

@Composable
private fun ThemeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val audio = LocalAtelierAudio.current
    FilterChip(
        selected = selected,
        onClick = {
            audio?.playClick()
            onClick()
        },
        label = { Text(label) },
        modifier = Modifier.height(48.dp)
    )
}

private data class PolicyLinkIssueState(
    val doc: PolicyDocumentSpec,
    val url: String,
    val title: String,
    val message: String,
    val allowForceChrome: Boolean
)
