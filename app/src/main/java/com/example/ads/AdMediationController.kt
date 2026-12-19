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

private enum class BannerNetwork {
    UNITY,
    STARTIO
}

@Composable
fun AtelierBannerAd(
    visible: Boolean,
    modifier: Modifier = Modifier,
    slotTag: String = "bottom",
    preferStartIoFirst: Boolean = false,
    updateGlobalStatus: Boolean = true
) {
    val unityConfigured = UnityAdController.isConfigured
    val unitySdkReady by UnityAdController.isSdkReady.collectAsStateWithLifecycle()
    val startIoSdkReady by StartIoAdController.isSdkReady.collectAsStateWithLifecycle()
    val manualRetryTrigger by AdMediationController.bannerRetryTrigger.collectAsStateWithLifecycle()

    val defaultPrimary = remember(preferStartIoFirst, unityConfigured) {
        when {
            !unityConfigured -> BannerNetwork.STARTIO
            preferStartIoFirst -> BannerNetwork.STARTIO
            else -> BannerNetwork.UNITY
        }
    }

    var activeNetwork by remember(slotTag, defaultPrimary) { mutableStateOf(defaultPrimary) }
    var mountedNetwork by remember(slotTag) { mutableStateOf<BannerNetwork?>(null) }
    var activeLoaded by remember(slotTag) { mutableStateOf(false) }
    var cycleAttempt by remember(slotTag) { mutableIntStateOf(0) }
    var awaitingRetry by remember(slotTag) { mutableStateOf(false) }
    var triedUnityThisCycle by remember(slotTag) { mutableStateOf(false) }
    var triedStartIoThisCycle by remember(slotTag) { mutableStateOf(false) }
    var lastHandledRetryTrigger by remember(slotTag) { mutableIntStateOf(manualRetryTrigger) }

    val canUseUnity = unityConfigured && unitySdkReady
    val canUseStartIo = startIoSdkReady

    LaunchedEffect(visible, manualRetryTrigger) {
        if (!visible) {
            activeLoaded = false
            awaitingRetry = false
            mountedNetwork = null
            triedUnityThisCycle = false
            triedStartIoThisCycle = false
            lastHandledRetryTrigger = manualRetryTrigger
            if (updateGlobalStatus) {
                AdMediationController.updateBannerStatus("En attente de réseau")
            }
        } else if (manualRetryTrigger != lastHandledRetryTrigger) {
            lastHandledRetryTrigger = manualRetryTrigger
            // Never tear down an already displayed banner on a background retry signal
            if (!activeLoaded) {
                awaitingRetry = false
                mountedNetwork = null
                triedUnityThisCycle = false
                triedStartIoThisCycle = false
                cycleAttempt += 1
            }
        }
    }

    // Automatic silent retry when neither network filled this cycle
    LaunchedEffect(visible, awaitingRetry, cycleAttempt) {
        if (visible && awaitingRetry) {
            delay(20_000L)
            activeLoaded = false
            mountedNetwork = null
            triedUnityThisCycle = false
            triedStartIoThisCycle = false
            activeNetwork = if (activeNetwork == BannerNetwork.UNITY && canUseStartIo) {
                BannerNetwork.STARTIO
            } else if (unityConfigured) {
                BannerNetwork.UNITY
            } else {
                BannerNetwork.STARTIO
            }
            cycleAttempt += 1
            awaitingRetry = false
        }
    }

    if (!visible) return

    // Choose the single active network without swapping out an already mounted/loaded view
    val chosenNetwork: BannerNetwork? = when {
        awaitingRetry -> null
        mountedNetwork == BannerNetwork.UNITY && canUseUnity -> BannerNetwork.UNITY
        mountedNetwork == BannerNetwork.STARTIO && canUseStartIo -> BannerNetwork.STARTIO
        else -> when (activeNetwork) {
            BannerNetwork.UNITY -> when {
                canUseUnity && !triedUnityThisCycle -> BannerNetwork.UNITY
                canUseStartIo && !triedStartIoThisCycle -> BannerNetwork.STARTIO
                else -> null
            }
            BannerNetwork.STARTIO -> when {
                canUseStartIo && !triedStartIoThisCycle -> BannerNetwork.STARTIO
                canUseUnity && !triedUnityThisCycle -> BannerNetwork.UNITY
                else -> null
            }
        }
    }

    LaunchedEffect(chosenNetwork, awaitingRetry) {
        if (!awaitingRetry && chosenNetwork != null && mountedNetwork != chosenNetwork) {
            mountedNetwork = chosenNetwork
            activeNetwork = chosenNetwork
        }
    }

    val currentCycle = cycleAttempt

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mediated_banner_container_$slotTag"),
        contentAlignment = Alignment.Center
    ) {
        val bannerHeightDp = if (maxWidth >= 728.dp) 90.dp else 50.dp

        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = if (activeLoaded) 1.dp else 0.dp,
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
                when (chosenNetwork) {
                    BannerNetwork.UNITY -> {
                        UnityBannerSlot(
                            visible = visible && canUseUnity,
                            cycleAttempt = currentCycle,
                            slotTag = slotTag,
                            onAdLoadedChanged = { loaded ->
                                if (cycleAttempt != currentCycle) return@UnityBannerSlot
                                activeLoaded = loaded
                                if (loaded) {
                                    awaitingRetry = false
                                    if (updateGlobalStatus) {
                                        AdMediationController.updateBannerStatus("Bannière Unity Ads active")
                                    }
                                }
                            },
                            onBannerFailed = { reason ->
                                if (cycleAttempt != currentCycle || awaitingRetry) return@UnityBannerSlot
                                activeLoaded = false
                                triedUnityThisCycle = true
                                mountedNetwork = null
                                if (canUseStartIo && !triedStartIoThisCycle) {
                                    Log.d("AtelierAdMediation", "Banner[$slotTag] Unity failed ($reason), switching cleanly to Start.io")
                                    activeNetwork = BannerNetwork.STARTIO
                                    cycleAttempt += 1
                                } else {
                                    if (updateGlobalStatus) {
                                        AdMediationController.updateBannerStatus(
                                            if (!reason.isNullOrBlank()) "Unity: $reason" else "Bannière indisponible"
                                        )
                                    }
                                    awaitingRetry = true
                                }
                            }
                        )
                    }

                    BannerNetwork.STARTIO -> {
                        StartIoBannerSlot(
                            visible = visible && canUseStartIo,
                            slotTag = "${slotTag}_c$currentCycle",
                            updateGlobalStatus = updateGlobalStatus,
                            onAdLoadedChanged = { loaded ->
                                if (cycleAttempt != currentCycle) return@StartIoBannerSlot
                                activeLoaded = loaded
                                if (loaded) {
                                    awaitingRetry = false
                                    if (updateGlobalStatus) {
                                        AdMediationController.updateBannerStatus("Bannière Start.io active")
                                    }
                                }
                            },
                            onBannerFailed = { reason ->
                                if (cycleAttempt != currentCycle || awaitingRetry) return@StartIoBannerSlot
                                activeLoaded = false
                                triedStartIoThisCycle = true
                                mountedNetwork = null
                                if (canUseUnity && !triedUnityThisCycle) {
                                    Log.d("AtelierAdMediation", "Banner[$slotTag] Start.io failed ($reason), switching cleanly to Unity Ads")
                                    activeNetwork = BannerNetwork.UNITY
                                    cycleAttempt += 1
                                } else {
                                    if (updateGlobalStatus) {
                                        AdMediationController.updateBannerStatus(
                                            if (!reason.isNullOrBlank()) "Start.io: $reason" else "Bannière indisponible"
                                        )
                                    }
                                    awaitingRetry = true
                                }
                            }
                        )
                    }

                    null -> Unit
                }
            }
        }
    }
}

@Composable
private fun UnityBannerSlot(
    visible: Boolean,
    cycleAttempt: Int,
    onAdLoadedChanged: (Boolean) -> Unit,
    onBannerFailed: (String?) -> Unit,
    modifier: Modifier = Modifier,
    slotTag: String = "bottom"
) {
    val context = LocalContext.current
    val hostActivity = remember(context) { context.findActivity() }
    if (hostActivity == null || !visible) return

    var adLoaded by remember(slotTag, cycleAttempt) { mutableStateOf(false) }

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

        val bannerView = remember(hostActivity, bannerWidthDp, slotTag, cycleAttempt) {
            runCatching {
                BannerView(
                    hostActivity,
                    UnityAdController.bannerPlacement,
                    UnityBannerSize(bannerWidthDp, bannerHeightPxDp)
                ).apply {
                    layoutParams = ViewGroup.LayoutParams(widthPx, heightPx)
                    listener = object : BannerView.Listener() {
                        override fun onBannerLoaded(bannerAdView: BannerView) {
                            Log.d("AtelierUnityAds", "Unity banner[$slotTag] LOADED")
                            adLoaded = true
                            UnityAdController.updateBannerError(null)
                            onAdLoadedChanged(true)
                        }

                        override fun onBannerFailedToLoad(
                            bannerAdView: BannerView,
                            errorInfo: BannerErrorInfo
                        ) {
                            val reason = errorInfo.errorMessage?.takeIf { it.isNotBlank() }
                            UnityAdController.updateBannerError(reason)
                            Log.w("AtelierUnityAds", "Unity banner[$slotTag] failed: $reason")
                            adLoaded = false
                            onAdLoadedChanged(false)
                            onBannerFailed(reason)
                        }

                        override fun onBannerClick(bannerAdView: BannerView) = Unit
                    }
                }
            }.getOrNull()
        }

        // Load once attached to the window at full 320x50/728x90 unclipped bounds
        LaunchedEffect(bannerView) {
            if (bannerView != null) {
                bannerView.post {
                    runCatching { bannerView.load() }
                }
            }
        }

        // Fallback timeout if Unity doesn't respond in 10s so Start.io gets its turn cleanly
        LaunchedEffect(bannerView, adLoaded) {
            if (bannerView != null && !adLoaded) {
                delay(10_000L)
                if (!adLoaded) {
                    Log.w("AtelierUnityAds", "Unity banner[$slotTag] timed out waiting for fill")
                    onBannerFailed("timeout")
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
                    .alpha(1f),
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
 * Prioritizes Start.io while the bottom bar prioritizes Unity Ads so both ad networks
 * actively fill independent, unobstructed 320x50 (728x90 tablet) placements.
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
            preferStartIoFirst = true,
            updateGlobalStatus = false,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        )
    }
}

