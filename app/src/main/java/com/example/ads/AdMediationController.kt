package com.example.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import android.util.TypedValue
import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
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
    var startIoLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(visible, unityConfigured, manualRetryTrigger) {
        if (!visible) {
            unityLoaded = false
            startIoLoaded = false
            AdMediationController.updateBannerStatus("En attente de réseau")
        }
    }

    if (!visible) return

    val showUnityBanner = unityConfigured && unitySdkReady
    val showStartIoFallback = startIoSdkReady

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
                        AdMediationController.updateBannerStatus("Bannière Unity Ads active")
                    }
                },
                onBannerFailed = { reason ->
                    unityLoaded = false
                    if (!startIoLoaded) {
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

        val bannerView = remember(hostActivity, bannerWidthDp, retryAttempt) {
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

        LaunchedEffect(bannerView, manualRetryTrigger) {
            if (bannerView != null && !isDisplayed) {
                AdMediationController.updateBannerStatus("Chargement bannière Unity Ads...")
                runCatching { bannerView.load() }
            }
        }

        LaunchedEffect(bannerView, isDisplayed, awaitingRetry) {
            if (bannerView != null && !isDisplayed && !awaitingRetry) {
                delay(8_500L)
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
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val displayedHeight = if (isDisplayed) placeable.height else 1
                        layout(placeable.width, displayedHeight) {
                            placeable.placeRelative(0, 0)
                        }
                    }
                    .clipToBounds()
                    .alpha(if (isDisplayed) 1f else 0.01f)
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

/**
 * Dedicated square / Medium Rectangle (300x250) ad placement for the center of the Home screen.
 * Loads Unity Ads MREC (300x250) and Start.io MREC (300x250) concurrently inside a visible
 * framed card so both SDKs have real full-size laid-out bounds right from startup.
 */
@Composable
fun AtelierSquareBannerAd(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val unityConfigured = UnityAdController.isConfigured
    val unitySdkReady by UnityAdController.isSdkReady.collectAsStateWithLifecycle()
    val startIoSdkReady by StartIoAdController.isSdkReady.collectAsStateWithLifecycle()
    val manualRetryTrigger by AdMediationController.bannerRetryTrigger.collectAsStateWithLifecycle()

    var unityLoaded by remember { mutableStateOf(false) }
    var startIoLoaded by remember { mutableStateOf(false) }
    var unityFailed by remember { mutableStateOf(false) }
    var startIoFailed by remember { mutableStateOf(false) }

    LaunchedEffect(visible, manualRetryTrigger) {
        if (!visible) {
            unityLoaded = false
            startIoLoaded = false
            unityFailed = false
            startIoFailed = false
        } else {
            unityFailed = false
            startIoFailed = false
        }
    }

    if (!visible) return

    val hasAnyLoaded = unityLoaded || startIoLoaded
    val showUnityMrec = unityConfigured && unitySdkReady
    val showStartIoMrec = startIoSdkReady
    val bothFailed = (!showUnityMrec || unityFailed) && (!showStartIoMrec || startIoFailed) && !hasAnyLoaded

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_square_banner_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Text(
                    text = "PUBLICITÉ",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        letterSpacing = 1.2.sp
                    ),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
            Box(
                modifier = Modifier
                    .width(300.dp)
                    .height(250.dp),
                contentAlignment = Alignment.Center
            ) {
                if (!hasAnyLoaded) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        if (bothFailed) {
                            Text(
                                text = "Annonce en attente de diffusion",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            OutlinedButton(
                                onClick = {
                                    unityFailed = false
                                    startIoFailed = false
                                    AdMediationController.requestBannerRetry()
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("retry_square_banner_button")
                            ) {
                                Text("Réessayer")
                            }
                        } else {
                            CircularProgressIndicator(
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(30.dp)
                            )
                            Text(
                                text = "Chargement de l'espace publicitaire...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                if (showUnityMrec) {
                    UnityMrecSlot(
                        visible = visible && unitySdkReady,
                        manualRetryTrigger = manualRetryTrigger,
                        isDisplayed = unityLoaded,
                        onAdLoadedChanged = { loaded ->
                            unityLoaded = loaded
                            if (loaded) unityFailed = false
                        },
                        onAdFailed = {
                            unityLoaded = false
                            unityFailed = true
                        }
                    )
                }
                if (showStartIoMrec) {
                    StartIoMrecSlot(
                        visible = visible && startIoSdkReady,
                        isDisplayed = !unityLoaded && startIoLoaded,
                        onAdLoadedChanged = { loaded ->
                            startIoLoaded = loaded
                            if (loaded) startIoFailed = false
                        },
                        onBannerFailed = {
                            startIoLoaded = false
                            startIoFailed = true
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun UnityMrecSlot(
    visible: Boolean,
    manualRetryTrigger: Int,
    isDisplayed: Boolean,
    onAdLoadedChanged: (Boolean) -> Unit,
    onAdFailed: () -> Unit,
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
                retryAttempt <= 1 -> 7_000L
                retryAttempt == 2 -> 14_000L
                retryAttempt == 3 -> 24_000L
                else -> 42_000L
            }
            delay(backoffMs)
            retryAttempt += 1
            awaitingRetry = false
        }
    }

    val mrecWidthDp = 300
    val mrecHeightDp = 250
    val density = hostActivity.resources.displayMetrics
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

    val bannerView = remember(hostActivity, retryAttempt) {
        runCatching {
            BannerView(
                hostActivity,
                UnityAdController.bannerPlacement,
                UnityBannerSize(mrecWidthDp, mrecHeightDp)
            ).apply {
                layoutParams = ViewGroup.LayoutParams(widthPx, heightPx)
                listener = object : BannerView.Listener() {
                    override fun onBannerLoaded(bannerAdView: BannerView) {
                        awaitingRetry = false
                        onAdLoadedChanged(true)
                    }

                    override fun onBannerFailedToLoad(
                        bannerAdView: BannerView,
                        errorInfo: BannerErrorInfo
                    ) {
                        Log.w(
                            "AtelierUnityAds",
                            "Unity MREC failed (attempt $retryAttempt): ${errorInfo.errorMessage}"
                        )
                        onAdLoadedChanged(false)
                        onAdFailed()
                        awaitingRetry = true
                    }

                    override fun onBannerClick(bannerAdView: BannerView) = Unit
                }
            }
        }.getOrNull()
    }

    LaunchedEffect(bannerView, manualRetryTrigger) {
        if (bannerView != null && !isDisplayed) {
            runCatching { bannerView.load() }
        }
    }

    LaunchedEffect(bannerView, isDisplayed, awaitingRetry) {
        if (bannerView != null && !isDisplayed && !awaitingRetry) {
            delay(9_000L)
            if (!isDisplayed && !awaitingRetry) {
                onAdFailed()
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
            modifier = modifier
                .width(mrecWidthDp.dp)
                .height(mrecHeightDp.dp)
                .clipToBounds()
                .alpha(if (isDisplayed) 1f else 0.01f)
                .testTag("unity_mrec_container"),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { bannerView },
                modifier = Modifier
                    .width(mrecWidthDp.dp)
                    .height(mrecHeightDp.dp)
            )
        }
    }
}

