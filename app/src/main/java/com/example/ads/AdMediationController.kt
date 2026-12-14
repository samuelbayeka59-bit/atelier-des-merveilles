package com.example.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.layout.layout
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
    modifier: Modifier = Modifier
) {
    val unityConfigured = UnityAdController.isConfigured
    val unitySdkReady by UnityAdController.isSdkReady.collectAsStateWithLifecycle()
    val startIoSdkReady by StartIoAdController.isSdkReady.collectAsStateWithLifecycle()
    val manualRetryTrigger by AdMediationController.bannerRetryTrigger.collectAsStateWithLifecycle()

    var unityLoaded by remember { mutableStateOf(false) }
    var unityAttemptFailed by remember { mutableStateOf(false) }
    var fallbackArmed by remember { mutableStateOf(!unityConfigured) }
    var startIoLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(visible, unityConfigured, manualRetryTrigger) {
        if (!visible) {
            unityLoaded = false
            startIoLoaded = false
            unityAttemptFailed = false
            fallbackArmed = !unityConfigured
            AdMediationController.updateBannerStatus("En attente de réseau")
        } else if (!unityConfigured) {
            fallbackArmed = true
        } else {
            unityAttemptFailed = false
            fallbackArmed = false
            delay(5_500L)
            if (!unityLoaded) {
                fallbackArmed = true
            }
        }
    }

    if (!visible) return

    val showUnityBanner = unityConfigured && unitySdkReady
    val showStartIoFallback = (!unityConfigured || fallbackArmed || unityAttemptFailed) && startIoSdkReady

    Box(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mediated_banner_container"),
        contentAlignment = Alignment.Center
    ) {
        if (showUnityBanner) {
            UnityBannerSlot(
                visible = visible && unitySdkReady,
                manualRetryTrigger = manualRetryTrigger,
                isDisplayed = unityLoaded,
                onAdLoadedChanged = { loaded ->
                    unityLoaded = loaded
                    if (loaded) {
                        unityAttemptFailed = false
                        AdMediationController.updateBannerStatus("Bannière Unity Ads active")
                    }
                },
                onBannerFailed = { reason ->
                    unityLoaded = false
                    unityAttemptFailed = true
                    if (!startIoLoaded) {
                        AdMediationController.updateBannerStatus(
                            if (!reason.isNullOrBlank()) "Unity indisponible ($reason)" else "Bascule Start.io..."
                        )
                    }
                }
            )
        }

        if (showStartIoFallback) {
            StartIoBannerSlot(
                visible = visible && startIoSdkReady,
                isDisplayed = !unityLoaded && startIoLoaded,
                onAdLoadedChanged = { loaded ->
                    startIoLoaded = loaded
                    if (loaded && !unityLoaded) {
                        AdMediationController.updateBannerStatus("Bannière Start.io active")
                    }
                },
                onBannerFailed = { reason ->
                    startIoLoaded = false
                    if (!unityLoaded) {
                        AdMediationController.updateBannerStatus(
                            if (!reason.isNullOrBlank()) "Bannière indisponible ($reason)" else "Recherche de bannière..."
                        )
                    }
                }
            )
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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hostActivity = remember(context) { context.findActivity() }
    if (hostActivity == null) return

    var awaitingRetry by remember { mutableStateOf(false) }
    var retryAttempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(visible, awaitingRetry, retryAttempt) {
        if (visible && awaitingRetry) {
            val backoffMs = when {
                retryAttempt <= 1 -> 6_000L
                retryAttempt == 2 -> 12_000L
                retryAttempt == 3 -> 22_000L
                else -> 40_000L
            }
            delay(backoffMs)
            retryAttempt += 1
            awaitingRetry = false
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .testTag("unity_banner_container"),
        contentAlignment = Alignment.Center
    ) {
        val widthDp = maxWidth.value.toInt().coerceIn(320, 728)
        val bannerHeightDp = if (widthDp >= 728) 90.dp else 50.dp
        val bannerHeightPxDp = if (widthDp >= 728) 90 else 50

        val bannerView = remember(hostActivity, widthDp) {
            runCatching {
                BannerView(
                    hostActivity,
                    UnityAdController.bannerPlacement,
                    UnityBannerSize(widthDp, bannerHeightPxDp)
                ).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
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
                            Log.w("AtelierUnityAds", "Unity banner failed (attempt $retryAttempt): $reason")
                            onAdLoadedChanged(false)
                            onBannerFailed(reason)
                            awaitingRetry = true
                        }

                        override fun onBannerClick(bannerAdView: BannerView) = Unit
                    }
                }
            }.getOrNull()
        }

        LaunchedEffect(bannerView, manualRetryTrigger, retryAttempt) {
            if (bannerView != null && !isDisplayed) {
                AdMediationController.updateBannerStatus("Chargement bannière Unity Ads...")
                runCatching { bannerView.load() }
            }
        }

        LaunchedEffect(bannerView, isDisplayed, awaitingRetry) {
            if (bannerView != null && !isDisplayed && !awaitingRetry) {
                delay(7_500L)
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
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(bannerHeightDp)
                    .alpha(if (isDisplayed) 1f else 0f)
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val displayedHeight = if (isDisplayed) placeable.height else 0
                        layout(placeable.width, displayedHeight) {
                            if (isDisplayed) {
                                placeable.placeRelative(0, 0)
                            }
                        }
                    }
            ) {
                AndroidView(
                    factory = { bannerView },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(bannerHeightDp)
                )
            }
        }
    }
}
