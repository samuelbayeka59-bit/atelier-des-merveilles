package com.example.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.startapp.sdk.ads.banner.Banner
import com.startapp.sdk.ads.banner.BannerBase
import com.startapp.sdk.ads.banner.BannerListener
import com.startapp.sdk.adsbase.Ad
import com.startapp.sdk.adsbase.StartAppAd
import com.startapp.sdk.adsbase.StartAppSDK
import com.startapp.sdk.adsbase.adlisteners.AdDisplayListener
import com.startapp.sdk.adsbase.adlisteners.AdEventListener
import com.startapp.sdk.adsbase.adlisteners.VideoListener
import com.startapp.sdk.adsbase.model.AdPreferences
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
    private var hasRemoteSdkCallback = false
    private val _isSdkReady = MutableStateFlow(false)
    val isSdkReady: StateFlow<Boolean> = _isSdkReady.asStateFlow()

    private val _bannerStatus = MutableStateFlow("Initialisation pub Start.io...")
    val bannerStatus: StateFlow<String> = _bannerStatus.asStateFlow()

    private val _bannerRetryTrigger = MutableStateFlow(0)
    val bannerRetryTrigger: StateFlow<Int> = _bannerRetryTrigger.asStateFlow()

    @Volatile
    var lastRewardedErrorMessage: String? = null
        private set

    @Volatile
    var lastBannerErrorMessage: String? = null
        private set

    private var rewardedAd: StartAppAd? = null
    private var loadedAdMode: StartAppAd.AdMode? = null
    private var isRewardedReady = false
    private var isLoadingRewarded = false
    private var loadingStartedAtMs: Long = 0L
    private val pendingLoadedCallbacks = mutableListOf<() -> Unit>()
    private val pendingFailedCallbacks = mutableListOf<() -> Unit>()
    private var pendingWaitJob: Job? = null

    fun hasReadyRewardedAd(): Boolean = rewardedAd != null && isRewardedReady

    internal fun updateBannerStatus(status: String) {
        _bannerStatus.value = status
    }

    internal fun updateBannerError(reason: String?) {
        lastBannerErrorMessage = reason
    }

    fun requestBannerRetry() {
        _bannerRetryTrigger.value += 1
    }

    fun onNetworkBecameOnline(context: Context) {
        val appCtx = context.applicationContext
        if (!isInitialized) {
            initialize(appCtx)
            return
        }
        if (!hasRemoteSdkCallback) {
            runCatching {
                StartAppSDK.initParams(appCtx, BuildConfig.STARTIO_APP_ID)
                    .setReturnAdsEnabled(false)
                    .setCallback {
                        hasRemoteSdkCallback = true
                        _isSdkReady.value = true
                        adScope.launch(Dispatchers.Main) {
                            requestBannerRetry()
                            preloadRewardedAd(appCtx)
                        }
                    }
                    .init()
                StartAppSDK.startNewSession(appCtx)
            }
        }
        if (_isSdkReady.value) {
            requestBannerRetry()
            adScope.launch(Dispatchers.Main) {
                preloadRewardedAd(appCtx)
            }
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
                        hasRemoteSdkCallback = true
                        val becameReadyNow = !_isSdkReady.value
                        _isSdkReady.value = true
                        adScope.launch(Dispatchers.Main) {
                            if (becameReadyNow) {
                                requestBannerRetry()
                            }
                            if (becameReadyNow || !hasReadyRewardedAd()) {
                                preloadRewardedAd(appCtx)
                            }
                        }
                    }
                    .init()

                // Safety net in case the SDK callback completes synchronously or offline at startup
                delay(2500L)
                if (!_isSdkReady.value) {
                    _isSdkReady.value = true
                    requestBannerRetry()
                    preloadRewardedAd(appCtx)
                }
            }.onFailure { err ->
                isInitialized = false
                Log.w(TAG, "Start.io initialization unavailable", err)
            }
        }
    }

    private fun dispatchPreloadSuccess() {
        val callbacks = pendingLoadedCallbacks.toList()
        pendingLoadedCallbacks.clear()
        pendingFailedCallbacks.clear()
        callbacks.forEach { runCatching { it() } }
    }

    private fun dispatchPreloadFailure() {
        val callbacks = pendingFailedCallbacks.toList()
        pendingLoadedCallbacks.clear()
        pendingFailedCallbacks.clear()
        callbacks.forEach { runCatching { it() } }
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
        onLoaded?.let { pendingLoadedCallbacks.add(it) }
        onFailed?.let { pendingFailedCallbacks.add(it) }

        val elapsedSinceStart = System.currentTimeMillis() - loadingStartedAtMs
        if (isLoadingRewarded && elapsedSinceStart in 0L..18_000L) {
            return
        }

        val appCtx = context.applicationContext
        if (!isInitialized) {
            initialize(appCtx)
        }

        loadingStartedAtMs = System.currentTimeMillis()
        lastRewardedErrorMessage = null
        val modes = listOf(
            StartAppAd.AdMode.REWARDED_VIDEO,
            StartAppAd.AdMode.VIDEO,
            StartAppAd.AdMode.AUTOMATIC,
            StartAppAd.AdMode.FULLPAGE
        )
        loadWithModeFallback(
            adContext = context,
            appCtx = appCtx,
            modes = modes,
            modeIndex = 0
        )
    }

    private fun loadWithModeFallback(
        adContext: Context,
        appCtx: Context,
        modes: List<StartAppAd.AdMode>,
        modeIndex: Int
    ) {
        if (modeIndex >= modes.size) {
            isLoadingRewarded = false
            isRewardedReady = false
            rewardedAd = null
            loadedAdMode = null
            dispatchPreloadFailure()
            return
        }

        val targetMode = modes[modeIndex]
        isLoadingRewarded = true
        isRewardedReady = false
        runCatching {
            val adInstance = StartAppAd(adContext)
            rewardedAd = adInstance
            loadedAdMode = targetMode
            adInstance.loadAd(
                targetMode,
                AdPreferences(),
                object : AdEventListener {
                    override fun onReceiveAd(ad: Ad) {
                        isLoadingRewarded = false
                        isRewardedReady = true
                        loadedAdMode = targetMode
                        lastRewardedErrorMessage = null
                        dispatchPreloadSuccess()
                    }

                    override fun onFailedToReceiveAd(ad: Ad?) {
                        val reason = ad?.errorMessage?.takeIf { it.isNotBlank() }
                        if (reason != null) {
                            lastRewardedErrorMessage = "$targetMode: $reason"
                        }
                        Log.w(TAG, "Start.io ad mode $targetMode failed: $reason")
                        if (rewardedAd === adInstance) {
                            rewardedAd = null
                            loadedAdMode = null
                        }
                        if (modeIndex + 1 < modes.size) {
                            loadWithModeFallback(
                                adContext = adContext,
                                appCtx = appCtx,
                                modes = modes,
                                modeIndex = modeIndex + 1
                            )
                        } else {
                            isLoadingRewarded = false
                            isRewardedReady = false
                            dispatchPreloadFailure()
                        }
                    }
                }
            )
        }.onFailure { err ->
            lastRewardedErrorMessage = "$targetMode: ${err.message ?: err::class.simpleName}"
            Log.w(TAG, "StartAppAd.loadAd($targetMode) failed", err)
            if (modeIndex + 1 < modes.size) {
                loadWithModeFallback(
                    adContext = adContext,
                    appCtx = appCtx,
                    modes = modes,
                    modeIndex = modeIndex + 1
                )
            } else {
                isLoadingRewarded = false
                isRewardedReady = false
                rewardedAd = null
                loadedAdMode = null
                dispatchPreloadFailure()
            }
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
                adMode = loadedAdMode ?: StartAppAd.AdMode.REWARDED_VIDEO,
                onAdOpened = onAdOpened,
                onUserEarnedReward = onUserEarnedReward,
                onDismissedWithoutReward = onDismissedWithoutReward,
                onUnavailable = onUnavailable
            )
            return
        }

        var settled = false
        preloadRewardedAd(
            context = activity,
            onLoaded = {
                if (!settled) {
                    val freshAd = rewardedAd
                    if (freshAd != null && isRewardedReady) {
                        settled = true
                        pendingWaitJob?.cancel()
                        presentRewardedAd(
                            appContext = activity.applicationContext,
                            ad = freshAd,
                            adMode = loadedAdMode ?: StartAppAd.AdMode.REWARDED_VIDEO,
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
            delay(14_000L)
            if (!settled) {
                val loadedNow = rewardedAd
                settled = true
                if (loadedNow != null && isRewardedReady) {
                    presentRewardedAd(
                        appContext = activity.applicationContext,
                        ad = loadedNow,
                        adMode = loadedAdMode ?: StartAppAd.AdMode.REWARDED_VIDEO,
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
        adMode: StartAppAd.AdMode,
        onAdOpened: () -> Unit,
        onUserEarnedReward: () -> Unit,
        onDismissedWithoutReward: () -> Unit,
        onUnavailable: () -> Unit
    ) {
        rewardedAd = null
        loadedAdMode = null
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
                        if (!earned && adMode != StartAppAd.AdMode.REWARDED_VIDEO && opened) {
                            earned = true
                            onUserEarnedReward()
                        } else if (!earned) {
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
internal fun StartIoBannerSlot(
    visible: Boolean,
    onAdLoadedChanged: (Boolean) -> Unit,
    onBannerFailed: (String?) -> Unit,
    modifier: Modifier = Modifier,
    slotTag: String = "bottom",
    updateGlobalStatus: Boolean = true
) {
    val context = LocalContext.current
    val hostContext = remember(context) { context.findActivity() ?: context }
    val lifecycleOwner = LocalLifecycleOwner.current
    val sdkReady by StartIoAdController.isSdkReady.collectAsStateWithLifecycle()
    var adLoaded by remember(slotTag) { mutableStateOf(false) }

    if (!visible || !sdkReady) return

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .testTag("startio_banner_container_$slotTag"),
        contentAlignment = Alignment.Center
    ) {
        val isTablet = maxWidth >= 728.dp
        val bannerWidthDp = if (isTablet) 728 else 320
        val bannerHeightDp = if (isTablet) 90.dp else 50.dp
        val bannerHeightPxDp = if (isTablet) 90 else 50

        val density = hostContext.resources.displayMetrics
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

        val bannerView = remember(hostContext, bannerWidthDp, slotTag) {
            runCatching {
                Banner(hostContext).apply {
                    layoutParams = ViewGroup.LayoutParams(widthPx, heightPx)
                    setBannerListener(
                        object : BannerListener {
                            override fun onReceiveAd(banner: View?) {
                                Log.d("AtelierStartIo", "Start.io banner[$slotTag] LOADED")
                                adLoaded = true
                                runCatching { (banner as? Banner)?.showBanner() }
                                if (updateGlobalStatus) {
                                    StartIoAdController.updateBannerError(null)
                                    StartIoAdController.updateBannerStatus("Bannière Start.io active")
                                }
                                onAdLoadedChanged(true)
                            }

                            override fun onFailedToReceiveAd(banner: View?) {
                                val reason = (banner as? BannerBase)?.errorMessage?.takeIf { it.isNotBlank() }
                                Log.w("AtelierStartIo", "Start.io banner[$slotTag] failed: $reason")
                                adLoaded = false
                                if (updateGlobalStatus) {
                                    StartIoAdController.updateBannerError(reason)
                                    StartIoAdController.updateBannerStatus(
                                        if (reason != null) "Start.io: $reason" else "Bannière indisponible"
                                    )
                                }
                                onAdLoadedChanged(false)
                                onBannerFailed(reason)
                            }

                            override fun onImpression(banner: View?) {
                                Log.d("AtelierStartIo", "Start.io banner[$slotTag] IMPRESSION")
                            }

                            override fun onClick(banner: View?) = Unit
                        }
                    )
                }
            }.getOrNull()
        }

        // Trigger a single clean load once the AndroidView is attached to the window
        LaunchedEffect(bannerView) {
            if (bannerView != null) {
                bannerView.post {
                    runCatching {
                        bannerView.loadAd(bannerWidthDp, bannerHeightPxDp)
                    }
                }
            }
        }

        // Timeout fallback so the mediator can switch cleanly to Unity if Start.io stalls
        LaunchedEffect(bannerView, adLoaded) {
            if (bannerView != null && !adLoaded) {
                delay(10_000L)
                if (!adLoaded) {
                    Log.w("AtelierStartIo", "Start.io banner[$slotTag] timed out waiting for fill")
                    onBannerFailed("timeout")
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

