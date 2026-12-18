package com.example.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import android.util.TypedValue
import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unity3d.services.banners.BannerErrorInfo
import com.unity3d.services.banners.BannerView
import com.unity3d.services.banners.UnityBannerSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

object AdMediationController {

    private const val TAG = "AtelierAdMediation"

    private val _bannerStatus = MutableStateFlow(
        if (UnityAdController.isConfigured) {
            "Initialisation pub Unity Ads & Start.io..."
        } else {
            "Initialisation pub Start.io..."
        }
    )
    val bannerStatus: StateFlow<String> = _bannerStatus.asStateFlow()

    private val _bannerRetryTrigger = MutableStateFlow(0)
    val bannerRetryTrigger: StateFlow<Int> = _bannerRetryTrigger.asStateFlow()

    private var activeFallbackJob: Job? = null

    internal fun updateBannerStatus(status: String) {
        _bannerStatus.value = status
    }

    fun initialize(context: Context) {
        val appCtx = context.applicationContext
        if (UnityAdController.isConfigured) {
            UnityAdController.initialize(appCtx)
        }
        StartIoAdController.initialize(appCtx)
    }

    fun onNetworkBecameOnline(context: Context) {
        val appCtx = context.applicationContext
        if (UnityAdController.isConfigured) {
            UnityAdController.onNetworkBecameOnline(appCtx)
        }
        StartIoAdController.onNetworkBecameOnline(appCtx)
        requestBannerRetry()
    }

    fun requestBannerRetry() {
        _bannerRetryTrigger.value += 1
        StartIoAdController.requestBannerRetry()
    }

    fun cancelPendingShow() {
        activeFallbackJob?.cancel()
        activeFallbackJob = null
        UnityAdController.cancelPendingShow()
        StartIoAdController.cancelPendingShow()
    }

    fun showRewardedAd(
        activity: Activity,
        scope: CoroutineScope,
        onAdOpened: () -> Unit,
        onUserEarnedReward: () -> Unit,
        onDismissedWithoutReward: () -> Unit,
        onUnavailable: () -> Unit
    ) {
        cancelPendingShow()
        val appCtx = activity.applicationContext

        if (!UnityAdController.isConfigured) {
            StartIoAdController.showRewardedAd(
                activity = activity,
                scope = scope,
                onAdOpened = onAdOpened,
                onUserEarnedReward = onUserEarnedReward,
                onDismissedWithoutReward = onDismissedWithoutReward,
                onUnavailable = onUnavailable
            )
            return
        }

        // Priority 1: Unity Ads already loaded
        if (UnityAdController.hasReadyRewardedAd()) {
            UnityAdController.showRewardedAd(
                activity = activity,
                scope = scope,
                onAdOpened = onAdOpened,
                onUserEarnedReward = onUserEarnedReward,
                onDismissedWithoutReward = onDismissedWithoutReward,
                onUnavailable = {
                    // Instant fallback if Start.io has an ad cached
                    if (StartIoAdController.hasReadyRewardedAd()) {
                        StartIoAdController.showRewardedAd(
                            activity = activity,
                            scope = scope,
                            onAdOpened = onAdOpened,
                            onUserEarnedReward = onUserEarnedReward,
                            onDismissedWithoutReward = onDismissedWithoutReward,
                            onUnavailable = onUnavailable
                        )
                    } else {
                        onUnavailable()
                    }
                }
            )
            return
        }

        // Priority 2: Start.io already cached while Unity fills in background
        if (StartIoAdController.hasReadyRewardedAd()) {
            UnityAdController.preloadRewardedAd(appCtx)
            StartIoAdController.showRewardedAd(
                activity = activity,
                scope = scope,
                onAdOpened = onAdOpened,
                onUserEarnedReward = onUserEarnedReward,
                onDismissedWithoutReward = onDismissedWithoutReward,
                onUnavailable = onUnavailable
            )
            return
        }

        // Priority 3: Warm Start.io concurrently while trying Unity Ads first (7s window -> fallback Start.io)
        StartIoAdController.preloadRewardedAd(appCtx)
        var handedOffToStartIo = false

        UnityAdController.showRewardedAd(
            activity = activity,
            scope = scope,
            waitTimeoutMs = 7_000L,
            onAdOpened = onAdOpened,
            onUserEarnedReward = onUserEarnedReward,
            onDismissedWithoutReward = onDismissedWithoutReward,
            onUnavailable = {
                if (!handedOffToStartIo) {
                    handedOffToStartIo = true
                    Log.d(TAG, "Unity Ads unavailable/no-fill, cascading to Start.io")
                    activeFallbackJob = scope.launch(Dispatchers.Main) {
                        StartIoAdController.showRewardedAd(
                            activity = activity,
                            scope = scope,
                            onAdOpened = onAdOpened,
                            onUserEarnedReward = onUserEarnedReward,
                            onDismissedWithoutReward = onDismissedWithoutReward,
                            onUnavailable = onUnavailable
                        )
                    }
                }
            }
        )
    }
}

@Composable
fun AtelierBannerAd(
    visible: Boolean,
    modifier: Modifier = Modifier,
    slotTag: String = "bottom",
    updateGlobalStatus: Boolean = true
) {
    val unityConfigured = UnityAdController.isConfigured
    val unitySdkReady by UnityAdController.isSdkReady.collectAsStateWithLifecycle()
    val startIoSdkReady by StartIoAdController.isSdkReady.collectAsStateWithLifecycle()
    val manualRetryTrigger by AdMediationController.bannerRetryTrigger.collectAsStateWithLifecycle()

    var unityLoaded by remember(slotTag) { mutableStateOf(false) }
    var startIoLoaded by remember(slotTag) { mutableStateOf(false) }

    LaunchedEffect(visible, unityConfigured, manualRetryTrigger) {
        if (!visible) {
            unityLoaded = false
            startIoLoaded = false
            if (updateGlobalStatus) {
                AdMediationController.updateBannerStatus("En attente de réseau")
            }
        }
    }

    if (!visible) return

    val showUnityBanner = unityConfigured && unitySdkReady
    val showStartIoFallback = startIoSdkReady

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mediated_banner_container_$slotTag"),
        contentAlignment = Alignment.Center
    ) {
        val bannerHeightDp = if (maxWidth >= 728.dp) 90.dp else 50.dp
        val hasAnyLoaded = unityLoaded || startIoLoaded

        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = if (hasAnyLoaded) 1.dp else 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(bannerHeightDp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(bannerHeightDp),
                contentAlignment = Alignment.Center
            ) {
                if (showUnityBanner) {
                    UnityBannerSlot(
                        visible = visible && unitySdkReady,
                        manualRetryTrigger = manualRetryTrigger,
                        isDisplayed = unityLoaded,
                        slotTag = slotTag,
                        onAdLoadedChanged = { loaded ->
                            unityLoaded = loaded
                            if (loaded && updateGlobalStatus) {
                                AdMediationController.updateBannerStatus("Bannière Unity Ads active")
                            }
                        },
                        onBannerFailed = { reason ->
                            unityLoaded = false
                            if (!startIoLoaded && updateGlobalStatus) {
                                AdMediationController.updateBannerStatus(
                                    if (!reason.isNullOrBlank()) "Unity indisponible ($reason)" else "Recherche de bannière..."
                                )
                            }
                        }
                    )
                }

                if (showStartIoFallback) {
                    StartIoBannerSlot(
                        visible = visible && startIoSdkReady,
                        isDisplayed = !unityLoaded && startIoLoaded,
                        slotTag = slotTag,
                        updateGlobalStatus = updateGlobalStatus,
                        onAdLoadedChanged = { loaded ->
                            startIoLoaded = loaded
                            if (loaded && !unityLoaded && updateGlobalStatus) {
                                AdMediationController.updateBannerStatus("Bannière Start.io active")
                            }
                        },
                        onBannerFailed = { reason ->
                            startIoLoaded = false
                            if (!unityLoaded && updateGlobalStatus) {
                                AdMediationController.updateBannerStatus(
                                    if (!reason.isNullOrBlank()) "Bannière indisponible ($reason)" else "Recherche de bannière..."
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun UnityBannerSlot(
    visible: Boolean,
    manualRetryTrigger: Int,
    isDisplayed: Boolean,
    onAdLoadedChanged: (Boolean) -> Unit,
    onBannerFailed: (String?) -> Unit,
    modifier: Modifier = Modifier,
    slotTag: String = "bottom"
) {
    val context = LocalContext.current
    val hostActivity = remember(context) { context.findActivity() }
    if (hostActivity == null) return

    var awaitingRetry by remember(slotTag) { mutableStateOf(false) }
    var retryAttempt by remember(slotTag) { mutableIntStateOf(0) }

    LaunchedEffect(visible, awaitingRetry, retryAttempt) {
        if (visible && awaitingRetry) {
            val backoffMs = when {
                retryAttempt <= 1 -> 8_000L
                retryAttempt == 2 -> 15_000L
                retryAttempt == 3 -> 25_000L
                else -> 45_000L
            }
            delay(backoffMs)
            retryAttempt += 1
            awaitingRetry = false
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .testTag("unity_banner_container_$slotTag"),
        contentAlignment = Alignment.Center
    ) {
        val isTablet = maxWidth >= 728.dp
        val bannerWidthDp = if (isTablet) 728 else 320
        val bannerHeightDp = if (isTablet) 90.dp else 50.dp
        val bannerHeightPxDp = if (isTablet) 90 else 50

        val density = hostActivity.resources.displayMetrics
        val widthPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            bannerWidthDp.toFloat(),
            density
        ).toInt()
        val heightPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            bannerHeightPxDp.toFloat(),
            density
        ).toInt()

        val bannerView = remember(hostActivity, bannerWidthDp, retryAttempt, slotTag) {
            runCatching {
                BannerView(
                    hostActivity,
                    UnityAdController.bannerPlacement,
                    UnityBannerSize(bannerWidthDp, bannerHeightPxDp)
                ).apply {
                    layoutParams = ViewGroup.LayoutParams(widthPx, heightPx)
                    listener = object : BannerView.Listener() {
                        override fun onBannerLoaded(bannerAdView: BannerView) {
                            awaitingRetry = false
                            UnityAdController.updateBannerError(null)
                            onAdLoadedChanged(true)
                        }

                        override fun onBannerFailedToLoad(
                            bannerAdView: BannerView,
                            errorInfo: BannerErrorInfo
                        ) {
                            val reason = errorInfo.errorMessage?.takeIf { it.isNotBlank() }
                            UnityAdController.updateBannerError(reason)
                            Log.w("AtelierUnityAds", "Unity banner[$slotTag] failed (attempt $retryAttempt): $reason")
                            onAdLoadedChanged(false)
                            onBannerFailed(reason)
                            awaitingRetry = true
                        }

                        override fun onBannerClick(bannerAdView: BannerView) = Unit
                    }
                }
            }.getOrNull()
        }

        // Post load() so AndroidView is attached and measured at full 320x50/728x90 before requesting ad
        LaunchedEffect(bannerView, manualRetryTrigger) {
            if (bannerView != null && !isDisplayed) {
                bannerView.post {
                    runCatching { bannerView.load() }
                }
            }
        }

        LaunchedEffect(bannerView, isDisplayed, awaitingRetry) {
            if (bannerView != null && !isDisplayed && !awaitingRetry) {
                delay(12_000L)
                if (!isDisplayed && !awaitingRetry) {
                    awaitingRetry = true
                }
            }
        }

        DisposableEffect(bannerView) {
            onDispose {
                runCatching { bannerView?.destroy() }
            }
        }

        if (bannerView != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(bannerHeightDp)
                    .alpha(if (isDisplayed) 1f else 0.01f),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { bannerView },
                    modifier = Modifier
                        .width(bannerWidthDp.dp)
                        .height(bannerHeightDp)
                )
            }
        }
    }
}

/**
 * Compact second banner slot for the center of the main Home screen.
 * Uses the real standard banner format (320x50 phone / 728x90 tablet) with Unity Ads & Start.io
 * loaded concurrently — no spinner text, no retry button, and minimal vertical footprint.
 */
@Composable
fun AtelierSquareBannerAd(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    if (!visible) return

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_compact_banner_card")
    ) {
        AtelierBannerAd(
            visible = visible,
            slotTag = "home_center",
            updateGlobalStatus = false,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        )
    }
}

