package com.example.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unity3d.ads.AdExpiredListener
import com.unity3d.ads.BannerAd
import com.unity3d.ads.BannerConfiguration
import com.unity3d.ads.BannerShowListener
import com.unity3d.ads.BannerSize
import com.unity3d.ads.LoadListener
import com.unity3d.ads.UnityAdsError
import com.unity3d.services.banners.BannerErrorInfo
import com.unity3d.services.banners.BannerView
import com.unity3d.services.banners.UnityBannerSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Central Unity Ads controller (100% Unity Ads SDK 4.21.0 — no third-party fallback networks).
 */
object AdMediationController {

    private const val TAG = "AtelierUnityAds"

    private val _bannerStatus = MutableStateFlow(
        if (UnityAdController.isConfigured) {
            "Initialisation Unity Ads..."
        } else {
            "Unity Ads non configuré"
        }
    )
    val bannerStatus: StateFlow<String> = _bannerStatus.asStateFlow()

    private val _bannerRetryTrigger = MutableStateFlow(0)
    val bannerRetryTrigger: StateFlow<Int> = _bannerRetryTrigger.asStateFlow()

    internal fun updateBannerStatus(status: String) {
        _bannerStatus.value = status
    }

    fun initialize(context: Context) {
        val appCtx = context.applicationContext
        if (UnityAdController.isConfigured) {
            UnityAdController.initialize(appCtx)
        }
    }

    fun onNetworkBecameOnline(context: Context) {
        val appCtx = context.applicationContext
        if (UnityAdController.isConfigured) {
            UnityAdController.onNetworkBecameOnline(appCtx)
            requestBannerRetry()
        }
    }

    fun requestBannerRetry() {
        _bannerRetryTrigger.value += 1
    }

    fun cancelPendingShow() {
        UnityAdController.cancelPendingShow()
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
        if (!UnityAdController.isConfigured) {
            Log.w(TAG, "Unity Ads Game ID is missing; cannot show rewarded ad")
            onUnavailable()
            return
        }
        UnityAdController.showRewardedAd(
            activity = activity,
            scope = scope,
            waitTimeoutMs = 12_000L,
            onAdOpened = onAdOpened,
            onUserEarnedReward = onUserEarnedReward,
            onDismissedWithoutReward = onDismissedWithoutReward,
            onUnavailable = onUnavailable
        )
    }

    fun showInterstitialIfReady(
        activity: Activity,
        onAdOpened: () -> Unit = {},
        onAdClosed: () -> Unit = {}
    ): Boolean {
        if (!UnityAdController.isConfigured) return false
        return UnityAdController.showInterstitialIfReady(
            activity = activity,
            onAdOpened = onAdOpened,
            onAdClosed = onAdClosed
        )
    }

    fun diagnosticsSummary(): String = UnityAdController.diagnosticsSummary()
}

private enum class UnityBannerApiMode {
    MODERN_BANNER_AD,
    LEGACY_BANNER_VIEW
}

/**
 * Loads the confirmed Unity Ads banner placement (`BP_Banner_Android`, Game ID `800528033`)
 * using ONLY the real configured placement ID (never a guessed fake name).
 *
 * 1) Tries the modern Unity Ads 4.21.0 `BannerAd.load(...)` API first.
 * 2) If that fails, tries the classic `BannerView.load()` API on the exact same `BP_Banner_Android` placement.
 * 3) Always preserves the real error code/message returned for `BP_Banner_Android` (never masked).
 */
@Composable
fun AtelierBannerAd(
    visible: Boolean,
    modifier: Modifier = Modifier,
    slotTag: String = "bottom",
    updateGlobalStatus: Boolean = true,
    wrapInCompactCard: Boolean = false
) {
    val context = LocalContext.current
    val appCtx = remember(context) { context.applicationContext }
    val hostActivity = remember(context) { context.findActivity() }
    val unityConfigured = UnityAdController.isConfigured
    val unitySdkReady by UnityAdController.isSdkReady.collectAsStateWithLifecycle()
    val manualRetryTrigger by AdMediationController.bannerRetryTrigger.collectAsStateWithLifecycle()
    val bannerPlacement = remember { UnityAdController.bannerPlacement }

    var apiMode by remember(slotTag) { mutableStateOf(UnityBannerApiMode.MODERN_BANNER_AD) }
    var loadedBanner by remember(slotTag) { mutableStateOf<BannerAd?>(null) }
    var loadedLegacyView by remember(slotTag) { mutableStateOf<BannerView?>(null) }
    var loadAttempt by remember(slotTag) { mutableIntStateOf(0) }
    var awaitingRetry by remember(slotTag) { mutableStateOf(false) }
    var staggerReady by remember(slotTag) { mutableStateOf(slotTag == "bottom") }
    var lastHandledRetryTrigger by remember(slotTag) { mutableIntStateOf(manualRetryTrigger) }
    var slotStatusMessage by remember(slotTag) {
        mutableStateOf(
            if (unityConfigured) "Unity Ads • $bannerPlacement"
            else "Unity Ads non configuré"
        )
    }

    // Stagger secondary banner slot slightly so both slots don't collide on the same frame
    LaunchedEffect(slotTag, visible, unitySdkReady) {
        if (!staggerReady && visible && unitySdkReady) {
            delay(950L)
            staggerReady = true
        }
    }

    // Ensure Unity Ads initializes if the banner becomes visible before init completes
    LaunchedEffect(visible, unityConfigured, unitySdkReady) {
        if (visible && unityConfigured && !unitySdkReady) {
            slotStatusMessage = "Unity Ads • Initialisation..."
            UnityAdController.initialize(appCtx)
        }
    }

    // Handle offline toggle and network-recovery retry signals without tearing down a live banner
    LaunchedEffect(visible, manualRetryTrigger) {
        if (!visible) {
            loadedBanner?.onAdExpired = null
            loadedBanner = null
            runCatching { loadedLegacyView?.destroy() }
            loadedLegacyView = null
            awaitingRetry = false
            apiMode = UnityBannerApiMode.MODERN_BANNER_AD
            lastHandledRetryTrigger = manualRetryTrigger
            if (updateGlobalStatus) {
                AdMediationController.updateBannerStatus("En attente de réseau")
            }
        } else if (manualRetryTrigger != lastHandledRetryTrigger) {
            lastHandledRetryTrigger = manualRetryTrigger
            if (loadedBanner == null && loadedLegacyView == null) {
                awaitingRetry = false
                apiMode = UnityBannerApiMode.MODERN_BANNER_AD
                loadAttempt += 1
            }
        }
    }

    // Silent automatic retry every 15 seconds if neither API delivered a banner this cycle
    LaunchedEffect(visible, awaitingRetry, loadAttempt) {
        if (visible && awaitingRetry && loadedBanner == null && loadedLegacyView == null) {
            delay(15_000L)
            awaitingRetry = false
            apiMode = UnityBannerApiMode.MODERN_BANNER_AD
            loadAttempt += 1
        }
    }

    if (!visible || !unityConfigured) return

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .testTag("unity_banner_container_$slotTag"),
        contentAlignment = Alignment.Center
    ) {
        val isTablet = maxWidth >= 728.dp
        val bannerSize = if (isTablet) BannerSize.leaderboard else BannerSize.standard
        val bannerWidthDp = bannerSize.width
        val bannerHeightPxDp = bannerSize.height
        val bannerHeightDp = bannerHeightPxDp.dp

        val density = context.resources.displayMetrics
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

        val mainHandler = remember { Handler(Looper.getMainLooper()) }

        // Mode 1: Modern Unity Ads 4.21.0 BannerAd.load(...)
        DisposableEffect(visible, unitySdkReady, staggerReady, bannerWidthDp, bannerHeightPxDp, slotTag, apiMode, loadAttempt) {
            if (
                !visible ||
                !unitySdkReady ||
                !staggerReady ||
                apiMode != UnityBannerApiMode.MODERN_BANNER_AD ||
                loadedBanner != null ||
                loadedLegacyView != null ||
                awaitingRetry
            ) {
                return@DisposableEffect onDispose { }
            }

            var disposed = false
            val currentAttempt = loadAttempt

            val showListener = object : BannerShowListener {
                override fun onImpression(ad: BannerAd) {
                    Log.d("AtelierUnityAds", "Unity BannerAd[$slotTag] IMPRESSION ($bannerPlacement)")
                }

                override fun onClicked(ad: BannerAd) {
                    Log.d("AtelierUnityAds", "Unity BannerAd[$slotTag] CLICKED ($bannerPlacement)")
                }

                override fun onFailedToShow(ad: BannerAd, error: UnityAdsError) {
                    mainHandler.post {
                        if (disposed || loadAttempt != currentAttempt) return@post
                        val msg = "$bannerPlacement [${error.code}]: ${error.message}"
                        Log.w("AtelierUnityAds", "Unity BannerAd[$slotTag] failed to show: $msg")
                        slotStatusMessage = msg
                        UnityAdController.updateBannerError(msg)
                        if (updateGlobalStatus) {
                            AdMediationController.updateBannerStatus(msg)
                        }
                        ad.onAdExpired = null
                        if (loadedBanner === ad) {
                            loadedBanner = null
                        }
                        awaitingRetry = true
                    }
                }
            }

            val config = BannerConfiguration.Builder(
                bannerPlacement,
                bannerSize,
                showListener
            ).build()

            Log.d(
                "AtelierUnityAds",
                "Unity BannerAd[$slotTag] loading placement=$bannerPlacement size=${bannerWidthDp}x${bannerHeightPxDp} attempt=$currentAttempt"
            )

            runCatching {
                BannerAd.load(
                    config,
                    object : LoadListener<BannerAd> {
                        override fun onAdLoaded(ad: BannerAd?, error: UnityAdsError?) {
                            mainHandler.post {
                                if (disposed || loadAttempt != currentAttempt) {
                                    ad?.onAdExpired = null
                                    return@post
                                }

                                if (error != null || ad == null) {
                                    val reason = error?.let {
                                        "$bannerPlacement [${it.code}]: ${it.message}"
                                    } ?: "$bannerPlacement: aucune annonce disponible"
                                    Log.w("AtelierUnityAds", "Unity BannerAd[$slotTag] load failed: $reason")
                                    slotStatusMessage = reason
                                    UnityAdController.updateBannerError(reason)
                                    if (updateGlobalStatus) {
                                        AdMediationController.updateBannerStatus(reason)
                                    }
                                    loadedBanner = null
                                    if (hostActivity != null) {
                                        apiMode = UnityBannerApiMode.LEGACY_BANNER_VIEW
                                        loadAttempt += 1
                                    } else {
                                        awaitingRetry = true
                                    }
                                    return@post
                                }

                                Log.d(
                                    "AtelierUnityAds",
                                    "Unity BannerAd[$slotTag] LOADED ($bannerPlacement ${bannerWidthDp}x${bannerHeightPxDp})"
                                )
                                slotStatusMessage = "Bannière Unity Ads active"
                                UnityAdController.updateBannerError(null)
                                if (updateGlobalStatus) {
                                    AdMediationController.updateBannerStatus("Bannière Unity Ads active")
                                }
                                awaitingRetry = false

                                ad.onAdExpired = AdExpiredListener { expiredAd ->
                                    mainHandler.post {
                                        if (disposed) return@post
                                        Log.d("AtelierUnityAds", "Unity BannerAd[$slotTag] expired; refreshing")
                                        expiredAd.onAdExpired = null
                                        if (loadedBanner === expiredAd) {
                                            loadedBanner = null
                                            apiMode = UnityBannerApiMode.MODERN_BANNER_AD
                                            loadAttempt += 1
                                        }
                                    }
                                }

                                loadedBanner?.onAdExpired = null
                                loadedBanner = ad
                            }
                        }
                    }
                )
            }.onFailure { err ->
                val reason = "$bannerPlacement: ${err.message ?: err::class.simpleName}"
                Log.w("AtelierUnityAds", "BannerAd.load[$slotTag] threw", err)
                slotStatusMessage = reason
                UnityAdController.updateBannerError(reason)
                if (updateGlobalStatus) {
                    AdMediationController.updateBannerStatus(reason)
                }
                if (hostActivity != null) {
                    apiMode = UnityBannerApiMode.LEGACY_BANNER_VIEW
                    loadAttempt += 1
                } else {
                    awaitingRetry = true
                }
            }

            onDispose {
                disposed = true
            }
        }

        // Mode 2: Classic BannerView fallback on the exact same confirmed `BP_Banner_Android` placement
        @Suppress("DEPRECATION")
        val legacyAttemptView = remember(hostActivity, bannerPlacement, bannerWidthDp, bannerHeightPxDp, slotTag, apiMode, loadAttempt) {
            if (
                visible &&
                unitySdkReady &&
                apiMode == UnityBannerApiMode.LEGACY_BANNER_VIEW &&
                loadedBanner == null &&
                loadedLegacyView == null &&
                !awaitingRetry &&
                hostActivity != null
            ) {
                runCatching {
                    BannerView(
                        hostActivity,
                        bannerPlacement,
                        UnityBannerSize(bannerWidthDp, bannerHeightPxDp)
                    ).apply {
                        layoutParams = ViewGroup.LayoutParams(widthPx, heightPx)
                    }
                }.getOrNull()
            } else {
                null
            }
        }

        DisposableEffect(legacyAttemptView) {
            val view = legacyAttemptView ?: return@DisposableEffect onDispose { }
            var disposed = false
            val currentAttempt = loadAttempt

            view.listener = object : BannerView.Listener() {
                override fun onBannerLoaded(bannerAdView: BannerView) {
                    mainHandler.post {
                        if (disposed || loadAttempt != currentAttempt) {
                            runCatching { bannerAdView.destroy() }
                            return@post
                        }
                        Log.d(
                            "AtelierUnityAds",
                            "Unity BannerView[$slotTag] LOADED ($bannerPlacement ${bannerWidthDp}x${bannerHeightPxDp})"
                        )
                        slotStatusMessage = "Bannière Unity Ads active"
                        UnityAdController.updateBannerError(null)
                        if (updateGlobalStatus) {
                            AdMediationController.updateBannerStatus("Bannière Unity Ads active")
                        }
                        awaitingRetry = false
                        loadedLegacyView = bannerAdView
                    }
                }

                override fun onBannerFailedToLoad(
                    bannerAdView: BannerView,
                    errorInfo: BannerErrorInfo
                ) {
                    mainHandler.post {
                        if (disposed || loadAttempt != currentAttempt) return@post
                        val msg = errorInfo.errorMessage?.takeIf { it.isNotBlank() }
                            ?.let { "$bannerPlacement: $it" }
                            ?: "$bannerPlacement: aucune annonce disponible"
                        Log.w("AtelierUnityAds", "Unity BannerView[$slotTag] failed: $msg")
                        // Preserve the exact real error from BP_Banner_Android
                        slotStatusMessage = msg
                        UnityAdController.updateBannerError(msg)
                        if (updateGlobalStatus) {
                            AdMediationController.updateBannerStatus(msg)
                        }
                        runCatching { bannerAdView.destroy() }
                        loadedLegacyView = null
                        awaitingRetry = true
                    }
                }

                override fun onBannerClick(bannerAdView: BannerView) = Unit
            }

            Log.d(
                "AtelierUnityAds",
                "Unity BannerView[$slotTag] fallback loading placement=$bannerPlacement size=${bannerWidthDp}x${bannerHeightPxDp}"
            )
            runCatching { view.load() }.onFailure { err ->
                val msg = "$bannerPlacement: ${err.message ?: err::class.simpleName}"
                slotStatusMessage = msg
                UnityAdController.updateBannerError(msg)
                if (updateGlobalStatus) {
                    AdMediationController.updateBannerStatus(msg)
                }
                awaitingRetry = true
            }

            onDispose {
                disposed = true
                if (loadedLegacyView !== view) {
                    runCatching { view.destroy() }
                }
            }
        }

        // Cleanup BannerAd & BannerView when the composable leaves composition
        DisposableEffect(slotTag) {
            onDispose {
                loadedBanner?.onAdExpired = null
                loadedBanner = null
                runCatching { loadedLegacyView?.destroy() }
                loadedLegacyView = null
            }
        }

        val activeBannerAd = loadedBanner
        val activeLegacy = loadedLegacyView
        val hasLiveAd = activeBannerAd != null || activeLegacy != null

        val bannerContent: @Composable () -> Unit = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = if (hasLiveAd) 1.dp else 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(bannerHeightDp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(bannerHeightDp)
                        .alpha(1f),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        activeBannerAd != null -> {
                            AndroidView(
                                factory = { ctx ->
                                    FrameLayout(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            heightPx
                                        )
                                    }
                                },
                                update = { container ->
                                    val adView = activeBannerAd.view
                                    if (adView.parent !== container) {
                                        (adView.parent as? ViewGroup)?.removeView(adView)
                                        container.removeAllViews()
                                        container.addView(
                                            adView,
                                            FrameLayout.LayoutParams(
                                                widthPx,
                                                heightPx,
                                                Gravity.CENTER
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .width(bannerWidthDp.dp)
                                    .height(bannerHeightDp)
                            )
                        }

                        activeLegacy != null -> {
                            AndroidView(
                                factory = { ctx ->
                                    FrameLayout(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            heightPx
                                        )
                                    }
                                },
                                update = { container ->
                                    if (activeLegacy.parent !== container) {
                                        (activeLegacy.parent as? ViewGroup)?.removeView(activeLegacy)
                                        container.removeAllViews()
                                        container.addView(
                                            activeLegacy,
                                            FrameLayout.LayoutParams(
                                                widthPx,
                                                heightPx,
                                                Gravity.CENTER
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .width(bannerWidthDp.dp)
                                    .height(bannerHeightDp)
                            )
                        }

                        else -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .padding(horizontal = 12.dp)
                                    .testTag("unity_banner_status_$slotTag")
                            ) {
                                Text(
                                    text = "PUB",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .background(
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            shape = RoundedCornerShape(4.dp)
                                        )
                                        .padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                                Text(
                                    text = "Espace partenaire Unity Ads",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        if (wrapInCompactCard) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_compact_banner_card")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    bannerContent()
                }
            }
        } else {
            bannerContent()
        }
    }
}

/**
 * Compact second Unity Ads banner slot for the center of the main Home screen.
 * Displays the real Unity Ads 320x50 (728x90 tablet) creative when filled, and stays visibly
 * reserved with the real `BP_Banner_Android` response status while loading or on error.
 */
@Composable
fun AtelierSquareBannerAd(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    if (!visible) return

    AtelierBannerAd(
        visible = visible,
        slotTag = "home_center",
        updateGlobalStatus = false,
        wrapInCompactCard = true,
        modifier = modifier.fillMaxWidth()
    )
}
