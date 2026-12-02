package com.example.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

object AdMobController {

    private const val TAG = "AtelierAdMob"
    private val adScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, err ->
            Log.w(TAG, "AdMob async error", err)
        }
    )
    private var isInitialized = false
    private val _isSdkReady = MutableStateFlow(false)
    val isSdkReady: StateFlow<Boolean> = _isSdkReady.asStateFlow()
    private val _bannerStatus = MutableStateFlow("Initialisation pub...")
    val bannerStatus: StateFlow<String> = _bannerStatus.asStateFlow()
    private val _bannerRetryTrigger = MutableStateFlow(0)
    val bannerRetryTrigger: StateFlow<Int> = _bannerRetryTrigger.asStateFlow()
    private var rewardedAd: RewardedAd? = null
    private var isLoadingRewarded = false
    private var pendingWaitJob: Job? = null

    internal fun updateBannerStatus(status: String) {
        _bannerStatus.value = status
    }

    fun requestBannerRetry() {
        _bannerRetryTrigger.value += 1
    }

    fun initialize(context: Context) {
        val appCtx = context.applicationContext
        if (isInitialized) return
        isInitialized = true
        adScope.launch(Dispatchers.Main) {
            delay(200L)
            runCatching {
                MobileAds.initialize(appCtx) {
                    _isSdkReady.value = true
                    adScope.launch(Dispatchers.Main) {
                        preloadRewardedAd(appCtx)
                    }
                }
            }.onFailure { err ->
                isInitialized = false
                Log.w(TAG, "MobileAds initialization unavailable", err)
            }
        }
    }

    fun preloadRewardedAd(
        context: Context,
        onLoaded: (() -> Unit)? = null,
        onFailed: (() -> Unit)? = null
    ) {
        if (rewardedAd != null) {
            onLoaded?.invoke()
            return
        }
        if (isLoadingRewarded) return

        val appCtx = context.applicationContext
        isLoadingRewarded = true
        runCatching {
            val request = AdRequest.Builder().build()
            RewardedAd.load(
                appCtx,
                BuildConfig.ADMOB_REWARDED_UNIT_ID,
                request,
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        isLoadingRewarded = false
                        rewardedAd = ad
                        onLoaded?.invoke()
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        isLoadingRewarded = false
                        rewardedAd = null
                        Log.w(TAG, "Rewarded ad failed to load: ${error.message}")
                        onFailed?.invoke()
                    }
                }
            )
        }.onFailure { err ->
            isLoadingRewarded = false
            Log.w(TAG, "RewardedAd.load failed", err)
            onFailed?.invoke()
        }
    }

    fun cancelPendingShow() {
        pendingWaitJob?.cancel()
        pendingWaitJob = null
    }

    fun showRewardedAd(
        activity: Activity,
        scope: CoroutineScope,
        onAdOpened: () -> Unit,
        onUserEarnedReward: () -> Unit,
        onDismissedWithoutReward: () -> Unit,
        onUnavailable: () -> Unit
    ) {
        pendingWaitJob?.cancel()
        val readyAd = rewardedAd
        if (readyAd != null) {
            presentRewardedAd(
                activity = activity,
                ad = readyAd,
                onAdOpened = onAdOpened,
                onUserEarnedReward = onUserEarnedReward,
                onDismissedWithoutReward = onDismissedWithoutReward,
                onUnavailable = onUnavailable
            )
            return
        }

        // Précharge immédiate et attente courte avec spinner de chargement
        var settled = false
        preloadRewardedAd(
            context = activity.applicationContext,
            onLoaded = {
                if (!settled) {
                    val freshAd = rewardedAd
                    if (freshAd != null) {
                        settled = true
                        pendingWaitJob?.cancel()
                        presentRewardedAd(
                            activity = activity,
                            ad = freshAd,
                            onAdOpened = onAdOpened,
                            onUserEarnedReward = onUserEarnedReward,
                            onDismissedWithoutReward = onDismissedWithoutReward,
                            onUnavailable = onUnavailable
                        )
                    }
                }
            },
            onFailed = {
                if (!settled) {
                    settled = true
                    pendingWaitJob?.cancel()
                    onUnavailable()
                }
            }
        )

        pendingWaitJob = scope.launch(Dispatchers.Main) {
            delay(8000L)
            if (!settled) {
                val loadedNow = rewardedAd
                settled = true
                if (loadedNow != null) {
                    presentRewardedAd(
                        activity = activity,
                        ad = loadedNow,
                        onAdOpened = onAdOpened,
                        onUserEarnedReward = onUserEarnedReward,
                        onDismissedWithoutReward = onDismissedWithoutReward,
                        onUnavailable = onUnavailable
                    )
                } else {
                    onUnavailable()
                }
            }
        }
    }

    private fun presentRewardedAd(
        activity: Activity,
        ad: RewardedAd,
        onAdOpened: () -> Unit,
        onUserEarnedReward: () -> Unit,
        onDismissedWithoutReward: () -> Unit,
        onUnavailable: () -> Unit
    ) {
        rewardedAd = null
        var earned = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                onAdOpened()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                Log.w(TAG, "Failed to show rewarded ad: ${adError.message}")
                preloadRewardedAd(activity.applicationContext)
                onUnavailable()
            }

            override fun onAdDismissedFullScreenContent() {
                preloadRewardedAd(activity.applicationContext)
                if (!earned) {
                    onDismissedWithoutReward()
                }
            }
        }

        runCatching {
            ad.show(activity) { _ ->
                earned = true
                onUserEarnedReward()
            }
        }.onFailure { err ->
            Log.w(TAG, "Error showing rewarded ad", err)
            preloadRewardedAd(activity.applicationContext)
            onUnavailable()
        }
    }
}

@Composable
fun AtelierBannerAd(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hostContext = remember(context) { context.findActivity() ?: context }
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val sdkReady by AdMobController.isSdkReady.collectAsStateWithLifecycle()
    val manualRetryTrigger by AdMobController.bannerRetryTrigger.collectAsStateWithLifecycle()
    var adLoaded by remember { mutableStateOf(false) }
    var awaitingRetry by remember { mutableStateOf(false) }
    var retryAttempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(visible) {
        if (visible && !adLoaded) {
            awaitingRetry = false
            retryAttempt = 0
        }
    }

    LaunchedEffect(manualRetryTrigger) {
        if (manualRetryTrigger > 0 && visible && !adLoaded) {
            awaitingRetry = false
            retryAttempt = 0
        }
    }

    LaunchedEffect(visible, sdkReady, awaitingRetry, retryAttempt) {
        if (visible && sdkReady && awaitingRetry && retryAttempt < 5) {
            delay(12_000L)
            retryAttempt += 1
            awaitingRetry = false
        }
    }

    if (visible && sdkReady && !awaitingRetry) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .testTag("admob_banner_container"),
            contentAlignment = Alignment.Center
        ) {
            val widthDp = maxWidth.value.toInt().coerceIn(320, 728)
            val adaptiveSize = remember(hostContext, widthDp) {
                runCatching {
                    AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(hostContext, widthDp)
                }.getOrDefault(AdSize.BANNER)
            }
            val bannerHeightDp = remember(hostContext, adaptiveSize, density) {
                val px = runCatching { adaptiveSize.getHeightInPixels(hostContext) }.getOrDefault(0)
                if (px > 0) {
                    with(density) { px.toDp() }.coerceIn(50.dp, 90.dp)
                } else {
                    adaptiveSize.height.coerceIn(50, 90).dp
                }
            }
            val adView = remember(hostContext, widthDp) {
                runCatching {
                    AdView(hostContext).apply {
                        adUnitId = BuildConfig.ADMOB_BANNER_UNIT_ID
                        setAdSize(adaptiveSize)
                        adListener = object : AdListener() {
                            override fun onAdLoaded() {
                                adLoaded = true
                                awaitingRetry = false
                                AdMobController.updateBannerStatus("Bannière active")
                            }

                            override fun onAdFailedToLoad(error: LoadAdError) {
                                Log.w("AtelierAdMob", "Banner ad failed to load (${error.code}): ${error.message}")
                                AdMobController.updateBannerStatus("Bannière (${error.code}): ${error.message}")
                                adLoaded = false
                                awaitingRetry = true
                            }
                        }
                    }
                }.getOrNull()
            }

            LaunchedEffect(adView, visible, sdkReady, awaitingRetry, retryAttempt, manualRetryTrigger) {
                if (adView != null && visible && sdkReady && !awaitingRetry && !adLoaded) {
                    AdMobController.updateBannerStatus("Chargement bannière...")
                    adView.post {
                        if (!adLoaded) {
                            runCatching { adView.loadAd(AdRequest.Builder().build()) }
                        }
                    }
                }
            }

            DisposableEffect(lifecycleOwner, adView) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> runCatching { adView?.resume() }
                        Lifecycle.Event.ON_PAUSE -> runCatching { adView?.pause() }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    runCatching { adView?.destroy() }
                }
            }

            if (adView != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(bannerHeightDp)
                ) {
                    AndroidView(
                        factory = { adView },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(bannerHeightDp)
                    )
                }
            }
        }
    }
}
