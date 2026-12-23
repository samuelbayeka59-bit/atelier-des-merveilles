package com.example.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.IUnityAdsLoadListener
import com.unity3d.ads.IUnityAdsShowListener
import com.unity3d.ads.UnityAds
import com.unity3d.ads.UnityAdsShowOptions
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

object UnityAdController {

    private const val TAG = "AtelierUnityAds"

    private val adScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, err ->
            Log.w(TAG, "Unity Ads async error", err)
        }
    )

    val gameId: String
        get() = BuildConfig.UNITY_GAME_ID.trim()

    val isConfigured: Boolean
        get() = gameId.isNotEmpty()

    private val rewardedPlacement: String
        get() = BuildConfig.UNITY_REWARDED_PLACEMENT.trim().ifEmpty { "BP_Rewarded_Android" }

    private val interstitialPlacement: String
        get() = BuildConfig.UNITY_INTERSTITIAL_PLACEMENT.trim().ifEmpty { "BP_Interstitial_Android" }

    val bannerPlacement: String
        get() = BuildConfig.UNITY_BANNER_PLACEMENT.trim().ifEmpty { "BP_Banner_Android" }

    private val placementFallbackChain: List<String>
        get() = listOf(rewardedPlacement, interstitialPlacement)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    private var isInitializing = false
    private var initStartedAtMs: Long = 0L
    private var initWatchdogJob: Job? = null
    private const val INIT_TIMEOUT_MS = 25_000L
    private val _isSdkReady = MutableStateFlow(false)
    val isSdkReady: StateFlow<Boolean> = _isSdkReady.asStateFlow()

    @Volatile
    var lastRewardedErrorMessage: String? = null
        private set

    @Volatile
    var lastBannerErrorMessage: String? = null
        private set

    @Volatile
    var lastInterstitialErrorMessage: String? = null
        private set

    private var readyPlacementId: String? = null
    private var isLoadingRewarded = false
    private var loadingStartedAtMs: Long = 0L
    private var pendingWaitJob: Job? = null
    private val pendingLoadedCallbacks = mutableListOf<() -> Unit>()
    private val pendingFailedCallbacks = mutableListOf<() -> Unit>()

    private var readyInterstitialPlacementId: String? = null
    private var isLoadingInterstitial = false
    private var interstitialRetryJob: Job? = null
    private var interstitialRetryCount = 0
    private var lastInterstitialShownAtMs: Long = 0L
    private const val INTERSTITIAL_COOLDOWN_MS = 60_000L
    private const val INTERSTITIAL_RETRY_DELAY_MS = 20_000L

    val rewardedPlacementName: String
        get() = rewardedPlacement

    val interstitialPlacementName: String
        get() = interstitialPlacement

    @Volatile
    var lastInitErrorMessage: String? = null
        private set

    fun diagnosticsSummary(): String {
        val bannerPart = lastBannerErrorMessage?.takeIf { it.isNotBlank() } ?: "OK / En attente"
        val interPart = when {
            !readyInterstitialPlacementId.isNullOrBlank() -> "Prête"
            isLoadingInterstitial -> "Chargement..."
            !lastInterstitialErrorMessage.isNullOrBlank() -> lastInterstitialErrorMessage
            else -> "En attente"
        }
        val rewardPart = when {
            !readyPlacementId.isNullOrBlank() -> "Prête"
            isLoadingRewarded -> "Chargement..."
            !lastRewardedErrorMessage.isNullOrBlank() -> lastRewardedErrorMessage
            else -> "En attente"
        }
        val sdkText = if (_isSdkReady.value || UnityAds.isInitialized) {
            "Prêt (${UnityAds.version})"
        } else {
            lastInitErrorMessage?.let { "Échec: $it" } ?: "Non initialisé"
        }
        return "SDK=$sdkText | ID=$gameId (test=${BuildConfig.UNITY_TEST_MODE})\n" +
            "Bannière ($bannerPlacement): $bannerPart\n" +
            "Interstitielle ($interstitialPlacement): $interPart\n" +
            "Récompensée ($rewardedPlacement): $rewardPart"
    }

    fun forceReloadAll(context: Context) {
        val appCtx = context.applicationContext
        interstitialRetryJob?.cancel()
        interstitialRetryJob = null
        interstitialRetryCount = 0
        if (!_isSdkReady.value && !UnityAds.isInitialized) {
            initialize(appCtx)
        } else {
            _isSdkReady.value = true
            preloadRewardedAd(appCtx)
            preloadInterstitialAd(appCtx)
        }
    }

    fun hasReadyRewardedAd(): Boolean =
        isConfigured && _isSdkReady.value && !readyPlacementId.isNullOrBlank()

    fun hasReadyInterstitialAd(): Boolean =
        isConfigured && _isSdkReady.value && !readyInterstitialPlacementId.isNullOrBlank()

    fun initialize(context: Context) {
        if (!isConfigured) return
        val appCtx = context.applicationContext
        if (UnityAds.isInitialized) {
            initWatchdogJob?.cancel()
            initWatchdogJob = null
            _isSdkReady.value = true
            isInitializing = false
            if (!hasReadyRewardedAd()) {
                preloadRewardedAd(appCtx)
            }
            if (!hasReadyInterstitialAd()) {
                preloadInterstitialAd(appCtx)
            }
            return
        }
        if (_isSdkReady.value) return
        val nowMs = System.currentTimeMillis()
        if (isInitializing && nowMs - initStartedAtMs in 0L until INIT_TIMEOUT_MS) {
            return
        }

        isInitializing = true
        initStartedAtMs = nowMs
        initWatchdogJob?.cancel()
        initWatchdogJob = adScope.launch(Dispatchers.Main) {
            delay(INIT_TIMEOUT_MS)
            if (UnityAds.isInitialized) {
                isInitializing = false
                _isSdkReady.value = true
                lastInitErrorMessage = null
                preloadRewardedAd(appCtx)
                preloadInterstitialAd(appCtx)
            } else if (isInitializing) {
                isInitializing = false
                lastInitErrorMessage = "Délai d'initialisation dépassé"
                Log.w(TAG, "Unity Ads init timed out after ${INIT_TIMEOUT_MS}ms; resetting lock for retry")
                dispatchPreloadFailure()
            }
        }
        runCatching {
            UnityAds.initialize(
                appCtx,
                gameId,
                BuildConfig.UNITY_TEST_MODE,
                object : IUnityAdsInitializationListener {
                    override fun onInitializationComplete() {
                        initWatchdogJob?.cancel()
                        initWatchdogJob = null
                        isInitializing = false
                        _isSdkReady.value = true
                        lastInitErrorMessage = null
                        Log.d(
                            TAG,
                            "Unity Ads init complete (sdk=${UnityAds.version}, gameId=$gameId, testMode=${BuildConfig.UNITY_TEST_MODE})"
                        )
                        adScope.launch(Dispatchers.Main) {
                            preloadRewardedAd(appCtx)
                            preloadInterstitialAd(appCtx)
                        }
                    }

                    override fun onInitializationFailed(
                        error: UnityAds.UnityAdsInitializationError,
                        message: String
                    ) {
                        initWatchdogJob?.cancel()
                        initWatchdogJob = null
                        isInitializing = false
                        _isSdkReady.value = false
                        lastInitErrorMessage = "[$error]: $message"
                        lastRewardedErrorMessage = "Unity init [$error]: $message"
                        Log.w(TAG, "Unity Ads init failed: [$error] $message")
                        adScope.launch(Dispatchers.Main) {
                            dispatchPreloadFailure()
                        }
                    }
                }
            )
        }.onFailure { err ->
            initWatchdogJob?.cancel()
            initWatchdogJob = null
            isInitializing = false
            _isSdkReady.value = false
            lastInitErrorMessage = err.message ?: err::class.simpleName
            lastRewardedErrorMessage = "Unity init exception: ${err.message ?: err::class.simpleName}"
            Log.w(TAG, "Unity Ads initialize threw", err)
            dispatchPreloadFailure()
        }
    }

    fun onNetworkBecameOnline(context: Context) {
        if (!isConfigured) return
        val appCtx = context.applicationContext
        if (!_isSdkReady.value && !UnityAds.isInitialized) {
            initialize(appCtx)
        } else {
            adScope.launch(Dispatchers.Main) {
                if (!hasReadyRewardedAd()) {
                    preloadRewardedAd(appCtx)
                }
                if (!hasReadyInterstitialAd()) {
                    preloadInterstitialAd(appCtx)
                }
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
        if (!isConfigured) {
            onFailed?.invoke()
            return
        }
        if (hasReadyRewardedAd()) {
            onLoaded?.invoke()
            return
        }

        onLoaded?.let { pendingLoadedCallbacks.add(it) }
        onFailed?.let { pendingFailedCallbacks.add(it) }

        val appCtx = context.applicationContext
        if (!_isSdkReady.value && !UnityAds.isInitialized) {
            initialize(appCtx)
            return
        }
        if (UnityAds.isInitialized && !_isSdkReady.value) {
            _isSdkReady.value = true
        }

        val elapsedSinceStart = System.currentTimeMillis() - loadingStartedAtMs
        if (isLoadingRewarded && elapsedSinceStart in 0L..16_000L) {
            return
        }

        val chain = placementFallbackChain
        if (chain.isEmpty()) {
            dispatchPreloadFailure()
            return
        }

        loadingStartedAtMs = System.currentTimeMillis()
        lastRewardedErrorMessage = null
        loadPlacementWithFallback(appCtx = appCtx, placements = chain, index = 0)
    }

    private fun loadPlacementWithFallback(
        appCtx: Context,
        placements: List<String>,
        index: Int
    ) {
        if (index >= placements.size) {
            isLoadingRewarded = false
            readyPlacementId = null
            dispatchPreloadFailure()
            return
        }

        val placementId = placements[index]
        isLoadingRewarded = true
        readyPlacementId = null

        runCatching {
            UnityAds.load(
                placementId,
                object : IUnityAdsLoadListener {
                    override fun onUnityAdsAdLoaded(loadedPlacementId: String) {
                        adScope.launch(Dispatchers.Main) {
                            isLoadingRewarded = false
                            readyPlacementId = loadedPlacementId.ifBlank { placementId }
                            lastRewardedErrorMessage = null
                            dispatchPreloadSuccess()
                        }
                    }

                    override fun onUnityAdsFailedToLoad(
                        failedPlacementId: String,
                        error: UnityAds.UnityAdsLoadError,
                        message: String
                    ) {
                        adScope.launch(Dispatchers.Main) {
                            lastRewardedErrorMessage = "$placementId [$error]: $message"
                            Log.w(TAG, "Unity load failed ($placementId): [$error] $message")
                            if (index + 1 < placements.size) {
                                loadPlacementWithFallback(
                                    appCtx = appCtx,
                                    placements = placements,
                                    index = index + 1
                                )
                            } else {
                                isLoadingRewarded = false
                                readyPlacementId = null
                                dispatchPreloadFailure()
                            }
                        }
                    }
                }
            )
        }.onFailure { err ->
            lastRewardedErrorMessage = "$placementId: ${err.message ?: err::class.simpleName}"
            Log.w(TAG, "UnityAds.load($placementId) threw", err)
            if (index + 1 < placements.size) {
                loadPlacementWithFallback(appCtx = appCtx, placements = placements, index = index + 1)
            } else {
                isLoadingRewarded = false
                readyPlacementId = null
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
        waitTimeoutMs: Long = 8_000L,
        onAdOpened: () -> Unit,
        onUserEarnedReward: () -> Unit,
        onDismissedWithoutReward: () -> Unit,
        onUnavailable: () -> Unit
    ) {
        if (!isConfigured) {
            onUnavailable()
            return
        }

        pendingWaitJob?.cancel()
        val ready = readyPlacementId
        if (_isSdkReady.value && !ready.isNullOrBlank()) {
            presentAd(
                activity = activity,
                placementId = ready,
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
                    val loadedPlacement = readyPlacementId
                    if (!loadedPlacement.isNullOrBlank()) {
                        settled = true
                        pendingWaitJob?.cancel()
                        presentAd(
                            activity = activity,
                            placementId = loadedPlacement,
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
            delay(waitTimeoutMs)
            if (!settled) {
                val loadedPlacement = readyPlacementId
                settled = true
                if (!loadedPlacement.isNullOrBlank()) {
                    presentAd(
                        activity = activity,
                        placementId = loadedPlacement,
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

    private fun presentAd(
        activity: Activity,
        placementId: String,
        onAdOpened: () -> Unit,
        onUserEarnedReward: () -> Unit,
        onDismissedWithoutReward: () -> Unit,
        onUnavailable: () -> Unit
    ) {
        val appCtx = activity.applicationContext
        readyPlacementId = null
        var opened = false
        var finished = false
        val isStrictRewardedPlacement = placementId.equals(rewardedPlacement, ignoreCase = true)

        runCatching {
            UnityAds.show(
                activity,
                placementId,
                UnityAdsShowOptions(),
                object : IUnityAdsShowListener {
                    override fun onUnityAdsShowFailure(
                        failedPlacementId: String,
                        error: UnityAds.UnityAdsShowError,
                        message: String
                    ) {
                        adScope.launch(Dispatchers.Main) {
                            if (finished) return@launch
                            finished = true
                            lastRewardedErrorMessage = "$placementId show [$error]: $message"
                            Log.w(TAG, "Unity show failed ($placementId): [$error] $message")
                            preloadRewardedAd(appCtx)
                            onUnavailable()
                        }
                    }

                    override fun onUnityAdsShowStart(startedPlacementId: String) {
                        adScope.launch(Dispatchers.Main) {
                            if (!opened) {
                                opened = true
                                onAdOpened()
                            }
                        }
                    }

                    override fun onUnityAdsShowClick(clickedPlacementId: String) = Unit

                    override fun onUnityAdsShowComplete(
                        completedPlacementId: String,
                        state: UnityAds.UnityAdsShowCompletionState
                    ) {
                        adScope.launch(Dispatchers.Main) {
                            if (finished) return@launch
                            finished = true
                            preloadRewardedAd(appCtx)
                            val rewardGranted = when {
                                state == UnityAds.UnityAdsShowCompletionState.COMPLETED -> true
                                !isStrictRewardedPlacement && opened -> true
                                else -> false
                            }
                            if (rewardGranted) {
                                onUserEarnedReward()
                            } else {
                                onDismissedWithoutReward()
                            }
                        }
                    }
                }
            )
        }.onFailure { err ->
            if (!finished) {
                finished = true
                lastRewardedErrorMessage = "$placementId show exception: ${err.message}"
                Log.w(TAG, "UnityAds.show($placementId) threw", err)
                preloadRewardedAd(appCtx)
                onUnavailable()
            }
        }
    }

    fun preloadInterstitialAd(context: Context) {
        if (!isConfigured || !_isSdkReady.value) return
        if (!readyInterstitialPlacementId.isNullOrBlank() || isLoadingInterstitial) return
        val placementId = interstitialPlacement
        if (placementId.isBlank()) return

        val appCtx = context.applicationContext
        interstitialRetryJob?.cancel()
        interstitialRetryJob = null
        isLoadingInterstitial = true
        runCatching {
            UnityAds.load(
                placementId,
                object : IUnityAdsLoadListener {
                    override fun onUnityAdsAdLoaded(loadedPlacementId: String) {
                        adScope.launch(Dispatchers.Main) {
                            isLoadingInterstitial = false
                            interstitialRetryCount = 0
                            readyInterstitialPlacementId = loadedPlacementId.ifBlank { placementId }
                            lastInterstitialErrorMessage = null
                            Log.d(TAG, "Unity interstitial preloaded: $readyInterstitialPlacementId")
                        }
                    }

                    override fun onUnityAdsFailedToLoad(
                        failedPlacementId: String,
                        error: UnityAds.UnityAdsLoadError,
                        message: String
                    ) {
                        adScope.launch(Dispatchers.Main) {
                            isLoadingInterstitial = false
                            readyInterstitialPlacementId = null
                            lastInterstitialErrorMessage = "[$error]: $message"
                            Log.w(TAG, "Unity interstitial preload failed ($placementId): [$error] $message")
                            scheduleInterstitialRetry(appCtx)
                        }
                    }
                }
            )
        }.onFailure { err ->
            isLoadingInterstitial = false
            readyInterstitialPlacementId = null
            lastInterstitialErrorMessage = err.message ?: err::class.simpleName
            Log.w(TAG, "Unity interstitial load threw", err)
            scheduleInterstitialRetry(appCtx)
        }
    }

    private fun scheduleInterstitialRetry(appCtx: Context) {
        if (interstitialRetryJob?.isActive == true) return
        val delayMs = (INTERSTITIAL_RETRY_DELAY_MS * (interstitialRetryCount.coerceAtMost(3) + 1))
        interstitialRetryCount = (interstitialRetryCount + 1).coerceAtMost(5)
        interstitialRetryJob = adScope.launch(Dispatchers.Main) {
            delay(delayMs)
            if (isConfigured && _isSdkReady.value && readyInterstitialPlacementId.isNullOrBlank()) {
                preloadInterstitialAd(appCtx)
            }
        }
    }

    fun showInterstitialIfReady(
        activity: Activity,
        onAdOpened: () -> Unit = {},
        onAdClosed: () -> Unit = {}
    ): Boolean {
        if (!isConfigured || !_isSdkReady.value) return false
        val now = System.currentTimeMillis()
        if (now - lastInterstitialShownAtMs < INTERSTITIAL_COOLDOWN_MS) return false

        val placementId = readyInterstitialPlacementId
        if (placementId.isNullOrBlank()) {
            preloadInterstitialAd(activity.applicationContext)
            return false
        }

        val appCtx = activity.applicationContext
        readyInterstitialPlacementId = null
        lastInterstitialShownAtMs = now
        var finished = false

        val launched = runCatching {
            UnityAds.show(
                activity,
                placementId,
                UnityAdsShowOptions(),
                object : IUnityAdsShowListener {
                    override fun onUnityAdsShowFailure(
                        failedPlacementId: String,
                        error: UnityAds.UnityAdsShowError,
                        message: String
                    ) {
                        adScope.launch(Dispatchers.Main) {
                            if (finished) return@launch
                            finished = true
                            Log.w(TAG, "Unity interstitial show failed ($placementId): [$error] $message")
                            preloadInterstitialAd(appCtx)
                            onAdClosed()
                        }
                    }

                    override fun onUnityAdsShowStart(startedPlacementId: String) {
                        adScope.launch(Dispatchers.Main) { onAdOpened() }
                    }

                    override fun onUnityAdsShowClick(clickedPlacementId: String) = Unit

                    override fun onUnityAdsShowComplete(
                        completedPlacementId: String,
                        state: UnityAds.UnityAdsShowCompletionState
                    ) {
                        adScope.launch(Dispatchers.Main) {
                            if (finished) return@launch
                            finished = true
                            preloadInterstitialAd(appCtx)
                            onAdClosed()
                        }
                    }
                }
            )
            true
        }.getOrElse { err ->
            Log.w(TAG, "UnityAds.show interstitial threw", err)
            preloadInterstitialAd(appCtx)
            false
        }

        return launched
    }

    internal fun updateBannerError(reason: String?) {
        lastBannerErrorMessage = reason
    }
}
