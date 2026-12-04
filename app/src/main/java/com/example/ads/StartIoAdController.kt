package com.example.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.view.View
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.startapp.sdk.ads.banner.Banner
import com.startapp.sdk.ads.banner.BannerListener
import com.startapp.sdk.adsbase.Ad
import com.startapp.sdk.adsbase.StartAppAd
import com.startapp.sdk.adsbase.StartAppSDK
import com.startapp.sdk.adsbase.adlisteners.AdDisplayListener
import com.startapp.sdk.adsbase.adlisteners.AdEventListener
import com.startapp.sdk.adsbase.adlisteners.VideoListener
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

object StartIoAdController {

    private const val TAG = "AtelierStartIo"
    private val adScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, err ->
            Log.w(TAG, "Start.io async error", err)
        }
    )

    private var isInitialized = false
    private val _isSdkReady = MutableStateFlow(false)
    val isSdkReady: StateFlow<Boolean> = _isSdkReady.asStateFlow()

    private val _bannerStatus = MutableStateFlow("Initialisation pub Start.io...")
    val bannerStatus: StateFlow<String> = _bannerStatus.asStateFlow()

    private val _bannerRetryTrigger = MutableStateFlow(0)
    val bannerRetryTrigger: StateFlow<Int> = _bannerRetryTrigger.asStateFlow()

    private var rewardedAd: StartAppAd? = null
    private var isRewardedReady = false
    private var isLoadingRewarded = false
    private var pendingWaitJob: Job? = null

    internal fun updateBannerStatus(status: String) {
        _bannerStatus.value = status
    }

    fun requestBannerRetry() {
        _bannerRetryTrigger.value += 1
    }

    fun onNetworkBecameOnline(context: Context) {
        val appCtx = context.applicationContext
        if (!isInitialized) {
            initialize(appCtx)
        }
        requestBannerRetry()
        adScope.launch(Dispatchers.Main) {
            preloadRewardedAd(appCtx)
        }
    }

    fun initialize(context: Context) {
        val appCtx = context.applicationContext
        if (isInitialized) return
        isInitialized = true
        adScope.launch(Dispatchers.Main) {
            delay(120L)
            runCatching {
                StartAppAd.disableSplash()
                StartAppSDK.initParams(appCtx, BuildConfig.STARTIO_APP_ID)
                    .setReturnAdsEnabled(false)
                    .setCallback {
                        _isSdkReady.value = true
                        adScope.launch(Dispatchers.Main) {
                            preloadRewardedAd(appCtx)
                        }
                    }
                    .init()
                _isSdkReady.value = true
                preloadRewardedAd(appCtx)
            }.onFailure { err ->
                isInitialized = false
                Log.w(TAG, "Start.io initialization unavailable", err)
            }
        }
    }

    fun preloadRewardedAd(
        context: Context,
        onLoaded: (() -> Unit)? = null,
        onFailed: (() -> Unit)? = null
    ) {
        if (rewardedAd != null && isRewardedReady) {
            onLoaded?.invoke()
            return
        }
        if (isLoadingRewarded) return

        val appCtx = context.applicationContext
        if (!isInitialized) {
            initialize(appCtx)
        }

        isLoadingRewarded = true
        isRewardedReady = false
        runCatching {
            val adInstance = StartAppAd(appCtx)
            rewardedAd = adInstance
            adInstance.loadAd(
                StartAppAd.AdMode.REWARDED_VIDEO,
                object : AdEventListener {
                    override fun onReceiveAd(ad: Ad) {
                        isLoadingRewarded = false
                        isRewardedReady = true
                        onLoaded?.invoke()
                    }

                    override fun onFailedToReceiveAd(ad: Ad?) {
                        isLoadingRewarded = false
                        isRewardedReady = false
                        if (rewardedAd === adInstance) {
                            rewardedAd = null
                        }
                        Log.w(TAG, "Start.io rewarded ad failed to load: ${ad?.errorMessage}")
                        onFailed?.invoke()
                    }
                }
            )
        }.onFailure { err ->
            isLoadingRewarded = false
            isRewardedReady = false
            rewardedAd = null
            Log.w(TAG, "StartAppAd.loadAd failed", err)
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
        if (readyAd != null && isRewardedReady) {
            presentRewardedAd(
                appContext = activity.applicationContext,
                ad = readyAd,
                onAdOpened = onAdOpened,
                onUserEarnedReward = onUserEarnedReward,
                onDismissedWithoutReward = onDismissedWithoutReward,
                onUnavailable = onUnavailable
            )
            return
        }

        var settled = false
        preloadRewardedAd(
            context = activity.applicationContext,
            onLoaded = {
                if (!settled) {
                    val freshAd = rewardedAd
                    if (freshAd != null && isRewardedReady) {
                        settled = true
                        pendingWaitJob?.cancel()
                        presentRewardedAd(
                            appContext = activity.applicationContext,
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
            delay(12_000L)
            if (!settled) {
                val loadedNow = rewardedAd
                settled = true
                if (loadedNow != null && isRewardedReady) {
                    presentRewardedAd(
                        appContext = activity.applicationContext,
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
        appContext: Context,
        ad: StartAppAd,
        onAdOpened: () -> Unit,
        onUserEarnedReward: () -> Unit,
        onDismissedWithoutReward: () -> Unit,
        onUnavailable: () -> Unit
    ) {
        rewardedAd = null
        isRewardedReady = false
        var earned = false
        var opened = false
        var finished = false

        ad.setVideoListener(
            VideoListener {
                if (!earned) {
                    earned = true
                    onUserEarnedReward()
                }
            }
        )

        val shown = runCatching {
            ad.showAd(
                object : AdDisplayListener {
                    override fun adHidden(hiddenAd: Ad) {
                        if (finished) return
                        finished = true
                        preloadRewardedAd(appContext)
                        if (!earned) {
                            onDismissedWithoutReward()
                        }
                    }

                    override fun adDisplayed(displayedAd: Ad) {
                        if (!opened) {
                            opened = true
                            onAdOpened()
                        }
                    }

                    override fun adClicked(clickedAd: Ad) = Unit

                    override fun adNotDisplayed(notDisplayedAd: Ad) {
                        if (finished) return
                        finished = true
                        preloadRewardedAd(appContext)
                        onUnavailable()
                    }
                }
            )
        }.getOrElse { err ->
            Log.w(TAG, "Error showing Start.io rewarded ad", err)
            false
        }

        if (!shown && !finished) {
            finished = true
            preloadRewardedAd(appContext)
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
    val sdkReady by StartIoAdController.isSdkReady.collectAsStateWithLifecycle()
    val manualRetryTrigger by StartIoAdController.bannerRetryTrigger.collectAsStateWithLifecycle()
    var adLoaded by remember { mutableStateOf(false) }
    var awaitingRetry by remember { mutableStateOf(false) }
    var retryAttempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(visible) {
        if (visible && !adLoaded) {
            awaitingRetry = false
            retryAttempt = 0
        } else if (!visible) {
            adLoaded = false
            StartIoAdController.updateBannerStatus("En attente de réseau")
        }
    }

    LaunchedEffect(manualRetryTrigger) {
        if (manualRetryTrigger > 0 && visible && !adLoaded) {
            awaitingRetry = false
            retryAttempt = 0
        }
    }

    LaunchedEffect(visible, sdkReady, awaitingRetry, retryAttempt) {
        if (visible && sdkReady && awaitingRetry) {
            val backoffMs = when {
                retryAttempt <= 1 -> 4_000L
                retryAttempt == 2 -> 8_000L
                retryAttempt == 3 -> 15_000L
                else -> 25_000L
            }
            delay(backoffMs)
            retryAttempt += 1
            awaitingRetry = false
        }
    }

    if (visible && sdkReady && !awaitingRetry) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .testTag("startio_banner_container"),
            contentAlignment = Alignment.Center
        ) {
            val widthDp = maxWidth.value.toInt().coerceIn(320, 728)
            val bannerHeightDp = if (widthDp >= 728) 90.dp else 50.dp
            val bannerHeightPxDp = if (widthDp >= 728) 90 else 50

            val bannerView = remember(hostContext, widthDp, retryAttempt, manualRetryTrigger) {
                runCatching {
                    Banner(hostContext).apply {
                        setBannerListener(
                            object : BannerListener {
                                override fun onReceiveAd(banner: View?) {
                                    adLoaded = true
                                    awaitingRetry = false
                                    StartIoAdController.updateBannerStatus("Bannière Start.io active")
                                }

                                override fun onFailedToReceiveAd(banner: View?) {
                                    Log.w("AtelierStartIo", "Start.io banner failed to receive ad (attempt $retryAttempt)")
                                    StartIoAdController.updateBannerStatus("Recherche de bannière Start.io...")
                                    adLoaded = false
                                    awaitingRetry = true
                                }

                                override fun onImpression(banner: View?) = Unit

                                override fun onClick(banner: View?) = Unit
                            }
                        )
                    }
                }.getOrNull()
            }

            LaunchedEffect(bannerView, visible, sdkReady, awaitingRetry) {
                if (bannerView != null && visible && sdkReady && !awaitingRetry && !adLoaded) {
                    StartIoAdController.updateBannerStatus("Chargement bannière Start.io...")
                    bannerView.post {
                        runCatching {
                            bannerView.showBanner()
                            bannerView.loadAd(widthDp, bannerHeightPxDp)
                        }
                    }
                }
            }

            DisposableEffect(lifecycleOwner, bannerView) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> runCatching { bannerView?.showBanner() }
                        Lifecycle.Event.ON_PAUSE -> runCatching { bannerView?.hideBanner() }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    runCatching { bannerView?.hideBanner() }
                }
            }

            if (bannerView != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(bannerHeightDp)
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
}
