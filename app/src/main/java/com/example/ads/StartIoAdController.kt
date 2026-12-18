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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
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
import com.startapp.sdk.ads.banner.Mrec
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
                            if (becameReadyNow || !hasReadyRewardedAd()) {
                                requestBannerRetry()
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
    isDisplayed: Boolean,
    onAdLoadedChanged: (Boolean) -> Unit,
    onBannerFailed: (String?) -> Unit,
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
        if (!visible) {
            adLoaded = false
            awaitingRetry = false
            onAdLoadedChanged(false)
            StartIoAdController.updateBannerStatus("En attente de réseau")
        }
    }

    LaunchedEffect(visible, sdkReady, awaitingRetry, retryAttempt) {
        if (visible && sdkReady && awaitingRetry) {
            val backoffMs = when {
                retryAttempt <= 1 -> 5_000L
                retryAttempt == 2 -> 10_000L
                retryAttempt == 3 -> 20_000L
                else -> 35_000L
            }
            delay(backoffMs)
            retryAttempt += 1
            awaitingRetry = false
        }
    }

    if (visible && sdkReady) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .testTag("startio_banner_container"),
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

            val bannerView = remember(hostContext, bannerWidthDp) {
                runCatching {
                    Banner(hostContext).apply {
                        layoutParams = ViewGroup.LayoutParams(widthPx, heightPx)
                        setBannerListener(
                            object : BannerListener {
                                override fun onReceiveAd(banner: View?) {
                                    adLoaded = true
                                    awaitingRetry = false
                                    StartIoAdController.updateBannerError(null)
                                    StartIoAdController.updateBannerStatus("Bannière Start.io active")
                                    onAdLoadedChanged(true)
                                }

                                override fun onFailedToReceiveAd(banner: View?) {
                                    val reason = (banner as? BannerBase)?.errorMessage?.takeIf { it.isNotBlank() }
                                    StartIoAdController.updateBannerError(reason)
                                    Log.w("AtelierStartIo", "Start.io banner failed (attempt $retryAttempt): $reason")
                                    StartIoAdController.updateBannerStatus(
                                        if (reason != null) "Bannière indisponible ($reason)" else "Recherche de bannière Start.io..."
                                    )
                                    adLoaded = false
                                    awaitingRetry = true
                                    onAdLoadedChanged(false)
                                    onBannerFailed(reason)
                                }

                                override fun onImpression(banner: View?) = Unit

                                override fun onClick(banner: View?) = Unit
                            }
                        )
                    }
                }.getOrNull()
            }

            // Load banner immediately on mount and on explicit retry without gating on retryAttempt > 0
            LaunchedEffect(bannerView, manualRetryTrigger, retryAttempt) {
                if (bannerView != null && !adLoaded) {
                    StartIoAdController.updateBannerStatus("Chargement bannière Start.io...")
                    bannerView.post {
                        runCatching {
                            bannerView.showBanner()
                            bannerView.loadAd(bannerWidthDp, bannerHeightPxDp)
                        }
                    }
                }
            }

            // Watchdog in case initial attach load stalls silently without firing a listener callback
            LaunchedEffect(bannerView, adLoaded, awaitingRetry) {
                if (bannerView != null && !adLoaded && !awaitingRetry) {
                    delay(8_500L)
                    if (!adLoaded && !awaitingRetry) {
                        awaitingRetry = true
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
                val actuallyVisible = adLoaded && isDisplayed
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            val displayedHeight = if (actuallyVisible) placeable.height else 1
                            layout(placeable.width, displayedHeight) {
                                placeable.placeRelative(0, 0)
                            }
                        }
                        .clipToBounds()
                        .alpha(if (actuallyVisible) 1f else 0.01f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(bannerHeightDp),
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
    }
}

@Composable
internal fun StartIoMrecSlot(
    visible: Boolean,
    isDisplayed: Boolean,
    onAdLoadedChanged: (Boolean) -> Unit,
    onBannerFailed: (String?) -> Unit,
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
        if (!visible) {
            adLoaded = false
            awaitingRetry = false
            onAdLoadedChanged(false)
        }
    }

    LaunchedEffect(visible, sdkReady, awaitingRetry, retryAttempt) {
        if (visible && sdkReady && awaitingRetry) {
            val backoffMs = when {
                retryAttempt <= 1 -> 6_000L
                retryAttempt == 2 -> 12_000L
                retryAttempt == 3 -> 24_000L
                else -> 40_000L
            }
            delay(backoffMs)
            retryAttempt += 1
            awaitingRetry = false
        }
    }

    if (visible && sdkReady) {
        val mrecWidthDp = 300
        val mrecHeightDp = 250
        val density = hostContext.resources.displayMetrics
        val widthPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            mrecWidthDp.toFloat(),
            density
        ).toInt()
        val heightPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            mrecHeightDp.toFloat(),
            density
        ).toInt()

        val mrecView = remember(hostContext) {
            runCatching {
                Mrec(hostContext).apply {
                    layoutParams = ViewGroup.LayoutParams(widthPx, heightPx)
                    setBannerListener(
                        object : BannerListener {
                            override fun onReceiveAd(banner: View?) {
                                adLoaded = true
                                awaitingRetry = false
                                onAdLoadedChanged(true)
                            }

                            override fun onFailedToReceiveAd(banner: View?) {
                                val reason = (banner as? BannerBase)?.errorMessage?.takeIf { it.isNotBlank() }
                                Log.w("AtelierStartIo", "Start.io MREC failed (attempt $retryAttempt): $reason")
                                adLoaded = false
                                awaitingRetry = true
                                onAdLoadedChanged(false)
                                onBannerFailed(reason)
                            }

                            override fun onImpression(banner: View?) = Unit

                            override fun onClick(banner: View?) = Unit
                        }
                    )
                }
            }.getOrNull()
        }

        LaunchedEffect(mrecView, manualRetryTrigger, retryAttempt) {
            if (mrecView != null && !adLoaded) {
                mrecView.post {
                    runCatching {
                        mrecView.showBanner()
                        mrecView.loadAd(mrecWidthDp, mrecHeightDp)
                    }
                }
            }
        }

        LaunchedEffect(mrecView, adLoaded, awaitingRetry) {
            if (mrecView != null && !adLoaded && !awaitingRetry) {
                delay(9_000L)
                if (!adLoaded && !awaitingRetry) {
                    onBannerFailed(null)
                    awaitingRetry = true
                }
            }
        }

        DisposableEffect(lifecycleOwner, mrecView) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> runCatching { mrecView?.showBanner() }
                    Lifecycle.Event.ON_PAUSE -> runCatching { mrecView?.hideBanner() }
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                runCatching { mrecView?.hideBanner() }
            }
        }

        if (mrecView != null) {
            val actuallyVisible = adLoaded && isDisplayed
            Box(
                modifier = modifier
                    .width(mrecWidthDp.dp)
                    .height(mrecHeightDp.dp)
                    .clipToBounds()
                    .alpha(if (actuallyVisible) 1f else 0.01f)
                    .testTag("startio_mrec_container"),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { mrecView },
                    modifier = Modifier
                        .width(mrecWidthDp.dp)
                        .height(mrecHeightDp.dp)
                )
            }
        }
    }
}

