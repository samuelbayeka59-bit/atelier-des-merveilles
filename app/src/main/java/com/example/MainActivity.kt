package com.example

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.graphics.Color
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ads.AdMediationController
import com.example.ads.findActivity
import com.example.audio.AtelierAudioManager
import com.example.audio.AtelierVoiceCoach
import com.example.audio.LocalAtelierAudio
import com.example.audio.LocalAtelierVoice
import com.example.data.AtelierDataSource
import com.example.data.firebase.GameRepository
import com.example.data.local.DailyChallengeTracker
import com.example.data.local.LocalGameRepository
import com.example.data.local.PuzzleSessionStore
import com.example.data.local.RealLeaderboardStore
import com.example.data.model.ThemeMode
import com.example.data.network.ConnectivityObserver
import com.example.i18n.AppLanguage
import com.example.i18n.LanguageManager
import com.example.i18n.LanguageState
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAtelierStrings
import com.example.i18n.stringsForLanguage
import com.example.nexus.NexusAccountManager
import com.example.nexus.NexusAccountSummary
import com.example.notifications.AtelierNotificationManager
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.signOut
import com.example.ui.components.AdMobBannerBar
import com.example.ui.components.AdUnavailableAlertDialog
import com.example.ui.components.AtelierTopHudBar
import com.example.ui.components.BrandSplashScreen
import com.example.ui.components.CloudSaveReminderBanner
import com.example.ui.components.ChristmasSnowAndGlitterOverlay
import com.example.ui.components.ChristmasStringLightsBar
import com.example.ui.components.FortuneWheelDialog
import com.example.ui.components.LanguageSelectionDialog
import com.example.ui.components.LeaguePromotionDialog
import com.example.ui.components.OfficialStoreRequiredScreen
import com.example.ui.components.OutOfBonusMovesDialog
import com.example.ui.components.OutOfHintsDialog
import com.example.ui.components.OutOfLivesDialog
import com.example.ui.components.OutOfUndosDialog
import com.example.ui.components.PseudoRegistrationDialog
import com.example.ui.components.RankUpCrownDialog
import com.example.ui.components.RewardedAdLoadingOverlay
import com.example.ui.screens.AtelierHomeScreen
import com.example.ui.screens.BuilderWorkshopScreen
import com.example.ui.screens.PremiumSettingsAndShopScreen
import com.example.ui.screens.ProfileAndTrophiesScreen
import com.example.ui.screens.PuzzlePlayScreen
import com.example.ui.screens.WorldMapScreen
import com.example.ui.theme.AtelierTheme
import com.example.ui.theme.GoldBright
import com.example.ui.theme.SapphireDeep
import com.example.ui.viewmodel.AtelierDashboardState
import com.example.ui.viewmodel.AtelierViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.AppUpdateChecker
import com.example.util.AvailableAppUpdate
import com.example.util.CommunityActions
import com.example.util.ExternalLinkOpener
import com.example.util.LinkPreflightResult
import com.example.util.StoreDistributionHelper
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private fun safeNavigate(
    navController: NavHostController,
    route: String,
    restoreTab: Boolean = false
) {
    runCatching {
        if (restoreTab) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        } else {
            navController.navigate(route) {
                launchSingleTop = true
            }
        }
    }
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        AtelierApplication.markUiStarted()
        super.onCreate(savedInstanceState)
        runCatching { enableEdgeToEdge() }
        val safeMode = AtelierApplication.isSafeModeEnabled(this)
        setContent {
            AppContent(safeMode = safeMode)
        }
    }
}

private fun safeAuthStateFlow(context: Context): Flow<FirebaseUser?> {
    val firebaseAvailable = runCatching {
        FirebaseApp.getApps(context.applicationContext).isNotEmpty() ||
            FirebaseApp.initializeApp(context.applicationContext) != null
    }.getOrDefault(false)
    if (!firebaseAvailable) return flowOf(null)
    val auth = runCatching { Firebase.auth }.getOrNull() ?: return flowOf(null)
    return callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }
}

@Composable
fun AppContent(safeMode: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val languageManager = remember(context) { LanguageManager(context) }
    val languageState by languageManager.state.collectAsStateWithLifecycle()
    val atelierStrings = remember(languageState.currentLanguage) {
        stringsForLanguage(languageState.currentLanguage)
    }
    val layoutDirection = if (languageState.currentLanguage.isRtl) {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }

    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }
    val initialFirebaseUser = remember(context) {
        runCatching {
            if (FirebaseApp.getApps(context.applicationContext).isNotEmpty() ||
                FirebaseApp.initializeApp(context.applicationContext) != null
            ) {
                Firebase.auth.currentUser
            } else {
                null
            }
        }.getOrNull()
    }
    val authFlow = remember(context) { safeAuthStateFlow(context) }
    val firebaseUser by authFlow.collectAsStateWithLifecycle(initialValue = initialFirebaseUser)

    val visitorPrefs = remember(context) {
        context.applicationContext.getSharedPreferences("atelier_visitor_mode_v1", Context.MODE_PRIVATE)
    }
    var visitorModeChosen by rememberSaveable {
        mutableStateOf(visitorPrefs.getBoolean("visitor_mode_active", false))
    }
    var pendingNexusDisplayName by rememberSaveable { mutableStateOf<String?>(null) }
    var showCloudAuthModal by rememberSaveable { mutableStateOf(false) }
    var showBrandSplash by rememberSaveable { mutableStateOf(!safeMode) }

    LaunchedEffect(Unit) {
        if (firebaseUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    visitorModeChosen = false
                    visitorPrefs.edit().putBoolean("visitor_mode_active", false).apply()
                    showCloudAuthModal = false
                },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val blockedForOfficialStore = remember(context) {
        StoreDistributionHelper.shouldBlockForOfficialStore(context)
    }

    CompositionLocalProvider(
        LocalAppLanguage provides languageState,
        LocalAtelierStrings provides atelierStrings,
        LocalLayoutDirection provides layoutDirection
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (blockedForOfficialStore) {
                val priorityStoreName = remember(context) {
                    StoreDistributionHelper.resolvePriorityStoreLabel(context)
                }
                AtelierTheme {
                    OfficialStoreRequiredScreen(
                        storeName = priorityStoreName,
                        onOpenStore = { StoreDistributionHelper.openPriorityStore(context) }
                    )
                }
            } else {
                val activeFirebaseUser = firebaseUser
                val isVisitorActive = activeFirebaseUser == null && visitorModeChosen
                val shouldShowAuth = (activeFirebaseUser == null && !isVisitorActive) || showCloudAuthModal
                if (shouldShowAuth) {
                    AtelierTheme {
                        AuthScreen(
                            onNexusAuthSuccess = { nameHint ->
                                if (!nameHint.isNullOrBlank()) {
                                    pendingNexusDisplayName = nameHint
                                }
                                visitorModeChosen = false
                                visitorPrefs.edit().putBoolean("visitor_mode_active", false).apply()
                                showCloudAuthModal = false
                            },
                            onContinueAsVisitor = if (activeFirebaseUser == null && !isVisitorActive) {
                                {
                                    visitorModeChosen = true
                                    visitorPrefs.edit().putBoolean("visitor_mode_active", true).apply()
                                    showCloudAuthModal = false
                                }
                            } else {
                                null
                            },
                            onDismissModal = if (activeFirebaseUser != null || isVisitorActive) {
                                { showCloudAuthModal = false }
                            } else {
                                null
                            }
                        )
                    }
                } else {
                    val isCloudSession = activeFirebaseUser != null
                    val sessionId = activeFirebaseUser?.uid ?: NexusAccountManager.GUEST_SESSION_ID
                    val displayNameHint = if (isCloudSession) {
                        pendingNexusDisplayName
                            ?: activeFirebaseUser?.displayName?.takeIf { it.isNotBlank() }
                            ?: "Architecte"
                    } else {
                        "Visiteur"
                    }
                    val cloudEmail = activeFirebaseUser?.email

                    key("${sessionId}_$isCloudSession") {
                        AtelierAppSession(
                            currentUserId = sessionId,
                            displayNameHint = displayNameHint,
                            cloudEmail = cloudEmail,
                            isCloudMode = isCloudSession,
                            nexusAccount = null,
                            languageState = languageState,
                            onSelectLanguage = { lang, confirmed ->
                                languageManager.selectLanguage(lang, markConfirmed = confirmed)
                            },
                            onConfirmLanguage = {
                                languageManager.confirmCurrentLanguage()
                            },
                            onUpdateNexusDisplayName = {},
                            onSignOutNexus = {
                                visitorModeChosen = false
                                visitorPrefs.edit().putBoolean("visitor_mode_active", false).apply()
                                signOut(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onSignOutComplete = {
                                        pendingNexusDisplayName = null
                                        showCloudAuthModal = false
                                    }
                                )
                            },
                            onOpenAuthScreen = { showCloudAuthModal = true },
                            safeMode = safeMode,
                            isSplashVisible = showBrandSplash
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = showBrandSplash,
                exit = fadeOut(animationSpec = tween(durationMillis = 350))
            ) {
                AtelierTheme {
                    BrandSplashScreen(
                        durationMillis = 5000,
                        onSplashFinished = { showBrandSplash = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun AtelierAppSession(
    currentUserId: String,
    displayNameHint: String?,
    cloudEmail: String?,
    isCloudMode: Boolean,
    nexusAccount: NexusAccountSummary?,
    languageState: LanguageState,
    onSelectLanguage: (AppLanguage, Boolean) -> Unit,
    onConfirmLanguage: () -> Unit,
    onUpdateNexusDisplayName: (String) -> Unit,
    onSignOutNexus: () -> Unit,
    onOpenAuthScreen: () -> Unit,
    safeMode: Boolean = false,
    isSplashVisible: Boolean = false
) {
    val viewModel: AtelierViewModel = viewModel(
        key = "${currentUserId}_$isCloudMode",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY manquant"
                }
                val dataSource: AtelierDataSource = if (isCloudMode) {
                    GameRepository(app)
                } else {
                    LocalGameRepository(
                        context = app,
                        accountId = currentUserId,
                        realLeaderboardStore = RealLeaderboardStore(app)
                    )
                }
                AtelierViewModel(
                    dataSource = dataSource,
                    connectivityObserver = ConnectivityObserver(app),
                    currentUserId = currentUserId,
                    displayNameHint = displayNameHint,
                    isCloudMode = isCloudMode,
                    challengeTracker = DailyChallengeTracker(app),
                    sessionStore = PuzzleSessionStore(app),
                    appContext = app
                )
            }
        }
    )

    val dashboardUiState by viewModel.dashboardState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isDeviceOnline.collectAsStateWithLifecycle()
    val shouldShowBannerAd by viewModel.shouldShowBannerAd.collectAsStateWithLifecycle()
    val puzzleSession by viewModel.puzzleSession.collectAsStateWithLifecycle()
    val savedRemainingMoves by viewModel.savedRemainingMoves.collectAsStateWithLifecycle()
    val emoticonEvent by viewModel.emoticonEvent.collectAsStateWithLifecycle()
    val rankUpEvent by viewModel.rankUpEvent.collectAsStateWithLifecycle()
    val leaguePromotionEvent by viewModel.leaguePromotionEvent.collectAsStateWithLifecycle()
    val dailyChallengeProgress by viewModel.dailyChallengeProgress.collectAsStateWithLifecycle()
    val rewardedAdState by viewModel.rewardedAdState.collectAsStateWithLifecycle()
    val adErrorDialogState by viewModel.adErrorDialogState.collectAsStateWithLifecycle()
    val wheelState by viewModel.wheelState.collectAsStateWithLifecycle()
    val outOfLivesLevel by viewModel.outOfLivesPromptLevel.collectAsStateWithLifecycle()
    val showOutOfHintsPrompt by viewModel.outOfHintsPrompt.collectAsStateWithLifecycle()
    val showOutOfBonusMovesPrompt by viewModel.outOfBonusMovesPrompt.collectAsStateWithLifecycle()
    val showOutOfUndosPrompt by viewModel.outOfUndosPrompt.collectAsStateWithLifecycle()
    val showNexusPromptEvent by viewModel.showNexusPromptEvent.collectAsStateWithLifecycle()
    val christmasGiftClaimedToday by viewModel.christmasGiftClaimedToday.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    val currentDash = (dashboardUiState as? UiState.Success)?.data
    val themeMode = currentDash?.profile?.resolvedThemeMode ?: ThemeMode.DARK
    val seniorLargeText = currentDash?.profile?.seniorLargeText ?: false

    val strings = LocalAtelierStrings.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val audioManager = remember(context) { AtelierAudioManager(context) }
    val voiceCoach = remember(context, safeMode) { AtelierVoiceCoach(context, enableTts = !safeMode) }
    val audioSettings by audioManager.settings.collectAsStateWithLifecycle()
    val isVoiceActive by voiceCoach.isVoiceActive.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    var showLanguagePickerDialog by rememberSaveable { mutableStateOf(false) }
    var availableAppUpdate by remember { mutableStateOf<AvailableAppUpdate?>(null) }
    var isUpdateInProgress by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf("Préparation de la mise à jour...") }
    var activeUpdateJob by remember { mutableStateOf<Job?>(null) }
    var showWhatsNewDialog by remember {
        mutableStateOf(
            runCatching {
                val prefs = context.getSharedPreferences("atelier_release_notes_v1", Context.MODE_PRIVATE)
                prefs.getInt("last_seen_changelog_version_code", 0) < BuildConfig.VERSION_CODE
            }.getOrDefault(false)
        )
    }

    val maybeShowPendingInterstitial: (() -> Unit) -> Unit = { then ->
        val activity = context.findActivity()
        if (!safeMode && isOnline && activity != null && viewModel.consumePendingInterstitial()) {
            val shown = AdMediationController.showInterstitialIfReady(
                activity = activity,
                onAdOpened = { audioManager.setDuckedForAd(true) },
                onAdClosed = {
                    audioManager.setDuckedForAd(false)
                    then()
                }
            )
            if (!shown) {
                then()
            }
        } else {
            then()
        }
    }

    val appTabs = remember(strings) {
        listOf(
            NavTab("home", strings.tabHome, Icons.Filled.Home, Icons.Outlined.Home),
            NavTab("worlds", strings.tabWorlds, Icons.Filled.Explore, Icons.Outlined.Explore),
            NavTab("builder", strings.tabBuilder, Icons.Filled.AccountBalance, Icons.Outlined.AccountBalance),
            NavTab("profile", strings.tabLeaderboard, Icons.Filled.EmojiEvents, Icons.Outlined.EmojiEvents),
            NavTab("settings", strings.tabShop, Icons.Filled.Settings, Icons.Outlined.Settings)
        )
    }

    val showToastFeedback: (String) -> Unit = { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        AtelierNotificationManager.loadState(context)
        val dash = (dashboardUiState as? UiState.Success)?.data
        if (granted && dash != null) {
            AtelierNotificationManager.scheduleSmartReminders(context, dash.profile, System.currentTimeMillis())
        }
    }

    LaunchedEffect(Unit) {
        if (!safeMode) {
            delay(120L)
            AdMediationController.initialize(context)
        }
        AtelierNotificationManager.ensureChannels(context)
        AtelierNotificationManager.loadState(context)
    }

    LaunchedEffect(isOnline, safeMode) {
        if (isOnline && !safeMode) {
            AdMediationController.onNetworkBecameOnline(context)
            val update = AppUpdateChecker.checkForUpdate(context)
            if (update != null) {
                availableAppUpdate = update
            }
        }
    }

    LaunchedEffect(isOnline, currentDash?.profile?.userId) {
        if (isOnline && currentDash != null) {
            viewModel.checkDailyOnlineStreak()
        }
    }

    LaunchedEffect(rewardedAdState.isLoading) {
        if (rewardedAdState.isLoading) {
            val activity = context.findActivity()
            val hasNet = viewModel.verifyRealInternetNow()
            if (activity == null || !hasNet) {
                viewModel.onRealRewardedAdUnavailable(
                    message = strings.adUnavailableMsg,
                    isOffline = !hasNet
                )
            } else {
                AdMediationController.showRewardedAd(
                    activity = activity,
                    scope = scope,
                    onAdOpened = { viewModel.onRealRewardedAdStarted() },
                    onUserEarnedReward = { viewModel.onRealRewardedAdEarned() },
                    onDismissedWithoutReward = { viewModel.onRealRewardedAdDismissedWithoutReward(strings.adClosedEarlyMsg) },
                    onUnavailable = {
                        scope.launch {
                            val stillOnline = viewModel.verifyRealInternetNow()
                            viewModel.onRealRewardedAdUnavailable(
                                message = if (stillOnline) strings.adNoFillMsg else strings.adUnavailableMsg,
                                isOffline = !stillOnline
                            )
                        }
                    }
                )
            }
        }
    }

    LaunchedEffect(
        isSplashVisible,
        languageState.hasSelectedLanguage,
        currentDash?.profile?.hasRegisteredPseudo
    ) {
        if (isSplashVisible) return@LaunchedEffect
        val dash = currentDash ?: return@LaunchedEffect
        if (languageState.hasSelectedLanguage && dash.profile.hasRegisteredPseudo) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !AtelierNotificationManager.hasNotificationPermission(context)
            ) {
                val prefs = context.applicationContext.getSharedPreferences(
                    "atelier_notification_prefs",
                    Context.MODE_PRIVATE
                )
                if (!prefs.getBoolean("has_prompted_permission", false)) {
                    prefs.edit().putBoolean("has_prompted_permission", true).apply()
                    runCatching {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            } else {
                AtelierNotificationManager.scheduleSmartReminders(context, dash.profile, System.currentTimeMillis())
            }
        }
    }

    val latestIsOnline by rememberUpdatedState(isOnline)
    val latestSafeMode by rememberUpdatedState(safeMode)

    DisposableEffect(lifecycleOwner, audioManager) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    viewModel.setAppInForeground(false)
                    audioManager.onAppPause()
                    val dash = (dashboardUiState as? UiState.Success)?.data
                    if (dash != null) {
                        AtelierNotificationManager.scheduleSmartReminders(context, dash.profile, System.currentTimeMillis())
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    viewModel.persistActiveSessionImmediate()
                }
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.setAppInForeground(true)
                    audioManager.onAppResume()
                    AtelierNotificationManager.loadState(context)
                    viewModel.refreshConnectivity()
                    if (!latestSafeMode && latestIsOnline) {
                        AdMediationController.onNetworkBecameOnline(context)
                    }
                    viewModel.refreshDailyStateForNewDay()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            audioManager.release()
            voiceCoach.release()
        }
    }

    LaunchedEffect(languageState.currentLanguage) {
        voiceCoach.updateLanguage(languageState.currentLanguage)
    }

    LaunchedEffect(
        puzzleSession?.level?.levelNumber,
        puzzleSession?.level?.isBossLevel,
        currentDestination?.route
    ) {
        delay(250L)
        audioManager.updateMusicContext(
            activeLevel = puzzleSession?.level?.levelNumber,
            isBossLevel = puzzleSession?.level?.isBossLevel == true,
            activeTabRoute = currentDestination?.route
        )
    }

    LaunchedEffect(rewardedAdState.isShowing) {
        audioManager.setDuckedForAd(rewardedAdState.isShowing)
    }

    LaunchedEffect(isVoiceActive) {
        audioManager.setVoiceDucking(isVoiceActive)
    }

    LaunchedEffect(feedbackMessage) {
        val msg = feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearFeedback()
    }

    CompositionLocalProvider(
        LocalAtelierAudio provides audioManager,
        LocalAtelierVoice provides voiceCoach
    ) {
    AtelierTheme(
        themeMode = themeMode,
        seniorLargeText = seniorLargeText
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 840.dp

            Scaffold(
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    if (currentDash != null) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AtelierTopHudBar(
                                profile = currentDash.profile,
                                nowMs = System.currentTimeMillis(),
                                nowMsFlow = viewModel.nowMs,
                                isOnline = isOnline,
                                showBannerActive = shouldShowBannerAd,
                                musicEnabled = audioSettings.musicEnabled,
                                onToggleMusic = { audioManager.toggleMusicEnabled() },
                                onWatchAdForLife = { viewModel.startRewardedAd() },
                                onOnlineClick = {
                                    scope.launch {
                                        val liveOnline = viewModel.verifyRealInternetNow()
                                        if (liveOnline) {
                                            AdMediationController.requestBannerRetry()
                                        }
                                        showToastFeedback(
                                            if (liveOnline) AdMediationController.diagnosticsSummary() else strings.offlineLabel
                                        )
                                    }
                                },
                                modifier = Modifier.statusBarsPadding()
                            )
                            CloudSaveReminderBanner(
                                isCloudMode = isCloudMode,
                                isOnline = isOnline,
                                onConnectClick = onOpenAuthScreen
                            )
                            ChristmasStringLightsBar(
                                visible = !safeMode && audioSettings.christmasModeEnabled && puzzleSession == null
                            )
                        }
                    }
                },
                bottomBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    ) {
                        AdMobBannerBar(
                            visible = !safeMode && shouldShowBannerAd
                        )
                        if (!useNavRail && puzzleSession == null) {
                            NavigationBar(
                                windowInsets = WindowInsets(0, 0, 0, 0)
                            ) {
                                appTabs.forEach { tab ->
                                    val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            audioManager.playClick()
                                            safeNavigate(navController, tab.route, restoreTab = true)
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = tab.label,
                                                maxLines = 1,
                                                softWrap = false,
                                                fontSize = 10.sp
                                            )
                                        },
                                        modifier = Modifier.testTag("nav_tab_${tab.route}")
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail && puzzleSession == null) {
                        NavigationRail(modifier = Modifier.fillMaxHeight()) {
                            appTabs.forEach { tab ->
                                val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        audioManager.playClick()
                                        safeNavigate(navController, tab.route, restoreTab = true)
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                    ) {
                        when (val ui = dashboardUiState) {
                            UiState.Loading -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        CircularProgressIndicator()
                                        Text(
                                            text = strings.appTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            modifier = Modifier.padding(top = 16.dp)
                                        )
                                    }
                                }
                            }

                            is UiState.Error -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = ui.message,
                                            style = MaterialTheme.typography.bodyLarge,
                                            textAlign = TextAlign.Center
                                        )
                                        Button(
                                            onClick = onOpenAuthScreen,
                                            modifier = Modifier.padding(top = 16.dp)
                                        ) {
                                            Text(strings.connectGoogleBtn)
                                        }
                                    }
                                }
                            }

                            is UiState.Success -> {
                                val dash: AtelierDashboardState = ui.data
                                val activePuzzle = puzzleSession
                                if (activePuzzle != null) {
                                    PuzzlePlayScreen(
                                        session = activePuzzle,
                                        profile = dash.profile,
                                        nowMs = System.currentTimeMillis(),
                                        nowMsFlow = viewModel.nowMs,
                                        emoticonEvent = emoticonEvent,
                                        onTapTile = { idx -> viewModel.tapTile(idx) },
                                        onUndo = { viewModel.undoLastMove() },
                                        onHint = { viewModel.useHint() },
                                        onBonusMove = { viewModel.useBonusMove() },
                                        onRetry = { viewModel.retryCurrentLevel() },
                                        onNextLevel = { nextLvl ->
                                            maybeShowPendingInterstitial {
                                                viewModel.requestStartLevel(nextLvl)
                                            }
                                        },
                                        onWatchAdForLife = { pendingLvl -> viewModel.startRewardedAd(pendingLvl) },
                                        onWatchAdForBonusMoves = { viewModel.startRewardedAdForBonusMoves() },
                                        onOpenBuilder = {
                                            maybeShowPendingInterstitial {
                                                viewModel.closePuzzleSession()
                                                safeNavigate(navController, "builder")
                                            }
                                        },
                                        onExit = {
                                            maybeShowPendingInterstitial {
                                                viewModel.closePuzzleSession()
                                            }
                                        }
                                    )
                                } else {
                                    NavHost(
                                        navController = navController,
                                        startDestination = "home"
                                    ) {
                                        composable("home") {
                                            AtelierHomeScreen(
                                                state = dash,
                                                isOnline = isOnline,
                                                showSquareBannerAd = !safeMode && shouldShowBannerAd,
                                                christmasGiftClaimedToday = christmasGiftClaimedToday,
                                                onClaimChristmasGift = { viewModel.claimChristmasGift() },
                                                dailyChallengeProgress = dailyChallengeProgress,
                                                onClaimDailyChallenge = { spec -> viewModel.claimDailyChallenge(spec) },
                                                savedRemainingMoves = savedRemainingMoves,
                                                nowMsFlow = viewModel.nowMs,
                                                onPlayLevel = { lvl -> viewModel.requestStartLevel(lvl) },
                                                onOpenWorlds = {
                                                    safeNavigate(navController, "worlds")
                                                },
                                                onOpenBuilder = {
                                                    safeNavigate(navController, "builder")
                                                },
                                                onOpenLeaderboard = {
                                                    safeNavigate(navController, "profile")
                                                },
                                                onOpenWheel = { viewModel.openFortuneWheel() },
                                                onClaimDailyBonus = { viewModel.claimDailyBonus() },
                                                onOpenLanguagePicker = { showLanguagePickerDialog = true },
                                                onShareGame = {
                                                    CommunityActions.shareGame(context, strings, showToastFeedback)
                                                },
                                                onRateStore = {
                                                    CommunityActions.openPriorityStoreReview(context, scope, strings, showToastFeedback)
                                                }
                                            )
                                        }
                                        composable("worlds") {
                                            WorldMapScreen(
                                                state = dash,
                                                savedRemainingMoves = savedRemainingMoves,
                                                onSelectLevel = { lvl -> viewModel.requestStartLevel(lvl) }
                                            )
                                        }
                                        composable("builder") {
                                            BuilderWorkshopScreen(
                                                state = dash,
                                                onBuildMonument = { spec -> viewModel.buildOrUpgradeMonument(spec) }
                                            )
                                        }
                                        composable("profile") {
                                            ProfileAndTrophiesScreen(
                                                state = dash,
                                                cloudEmail = cloudEmail,
                                                isCloudMode = isCloudMode,
                                                nexusAccount = nexusAccount,
                                                onRenamePseudo = { newName ->
                                                    viewModel.registerPseudo(newName)
                                                    onUpdateNexusDisplayName(newName)
                                                },
                                                onSignOutNexus = onSignOutNexus,
                                                onOpenNexusAuth = onOpenAuthScreen
                                            )
                                        }
                                        composable("settings") {
                                            PremiumSettingsAndShopScreen(
                                                state = dash,
                                                nowMsFlow = viewModel.nowMs,
                                                onOpenWheel = { viewModel.openFortuneWheel() },
                                                onPurchaseItem = { costPoints, costDiamonds, lives, hints, moves, unlimitedMs, label ->
                                                    viewModel.purchaseShopItem(
                                                        costPoints = costPoints,
                                                        costDiamonds = costDiamonds,
                                                        addLives = lives,
                                                        addHints = hints,
                                                        addBonusMoves = moves,
                                                        unlimitedDurationMs = unlimitedMs,
                                                        label = label
                                                    )
                                                },
                                                onUpdatePreferences = { large, haptics, theme ->
                                                    viewModel.updatePreferences(large, haptics, theme)
                                                },
                                                onShowFeedback = showToastFeedback,
                                                onOpenLanguagePicker = { showLanguagePickerDialog = true },
                                                onShareGame = {
                                                    CommunityActions.shareGame(context, strings, showToastFeedback)
                                                },
                                                onRateStore = {
                                                    CommunityActions.openPriorityStoreReview(context, scope, strings, showToastFeedback)
                                                },
                                                onSendEmailFeedback = {
                                                    CommunityActions.sendFeedbackEmail(context, strings, showToastFeedback)
                                                },
                                                onCheckUpdates = {
                                                    activeUpdateJob?.cancel()
                                                    isUpdateInProgress = true
                                                    updateStatusText = "Recherche de la dernière version sur GitHub..."
                                                    activeUpdateJob = scope.launch {
                                                        try {
                                                            val update = AppUpdateChecker.checkForUpdate(context)
                                                            isUpdateInProgress = false
                                                            if (update != null) {
                                                                availableAppUpdate = update
                                                            } else if (!viewModel.verifyRealInternetNow()) {
                                                                showToastFeedback("Activez le Wi-Fi ou les données mobiles avec accès Internet pour vérifier les mises à jour.")
                                                            } else {
                                                                showToastFeedback("Votre jeu est déjà à jour (v${BuildConfig.VERSION_NAME}).")
                                                            }
                                                        } catch (_: kotlinx.coroutines.CancellationException) {
                                                            isUpdateInProgress = false
                                                        } catch (_: Exception) {
                                                            isUpdateInProgress = false
                                                            showToastFeedback("Impossible de vérifier la mise à jour pour le moment.")
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            ChristmasSnowAndGlitterOverlay(
                visible = !safeMode &&
                    audioSettings.christmasModeEnabled &&
                    currentDash != null &&
                    languageState.hasSelectedLanguage &&
                    currentDash.profile.hasRegisteredPseudo,
                modifier = Modifier.fillMaxSize()
            )

            if (!languageState.hasSelectedLanguage || showLanguagePickerDialog) {
                LanguageSelectionDialog(
                    currentLanguage = languageState.currentLanguage,
                    isDismissible = languageState.hasSelectedLanguage,
                    onSelectLanguage = { lang ->
                        onSelectLanguage(lang, languageState.hasSelectedLanguage)
                    },
                    onConfirm = {
                        onConfirmLanguage()
                        showLanguagePickerDialog = false
                    },
                    onDismiss = {
                        if (languageState.hasSelectedLanguage) {
                            showLanguagePickerDialog = false
                        }
                    }
                )
            }

            if (currentDash != null && languageState.hasSelectedLanguage && !currentDash.profile.hasRegisteredPseudo) {
                PseudoRegistrationDialog(
                    initialName = currentDash.profile.displayName,
                    isDismissible = false,
                    onConfirmPseudo = { pseudo ->
                        viewModel.registerPseudo(pseudo)
                        onUpdateNexusDisplayName(pseudo)
                    }
                )
            }

            if (currentDash != null) {
                FortuneWheelDialog(
                    wheelState = wheelState,
                    profile = currentDash.profile,
                    onSpinClick = { viewModel.triggerWheelSpin() },
                    onDismiss = { viewModel.closeFortuneWheel() }
                )
            }

            if (outOfLivesLevel != null) {
                OutOfLivesDialog(
                    nextLifeRemainingMs = currentDash?.profile?.nextLifeRemainingMs(System.currentTimeMillis()) ?: 0L,
                    profile = currentDash?.profile,
                    nowMsFlow = viewModel.nowMs,
                    onWatchAd = { viewModel.startRewardedAd(outOfLivesLevel) },
                    onOpenShop = {
                        viewModel.dismissOutOfLivesPrompt()
                        viewModel.closePuzzleSession()
                        safeNavigate(navController, "settings")
                    },
                    onDismiss = { viewModel.dismissOutOfLivesPrompt() }
                )
            }

            if (showOutOfHintsPrompt) {
                OutOfHintsDialog(
                    onWatchAd = { viewModel.startRewardedAdForHint() },
                    onDismiss = { viewModel.dismissOutOfHintsPrompt() }
                )
            }

            if (showOutOfBonusMovesPrompt) {
                OutOfBonusMovesDialog(
                    onWatchAd = { viewModel.startRewardedAdForBonusMoves() },
                    onDismiss = { viewModel.dismissOutOfBonusMovesPrompt() }
                )
            }

            if (showOutOfUndosPrompt) {
                OutOfUndosDialog(
                    onWatchAd = { viewModel.startRewardedAdForUndos() },
                    onDismiss = { viewModel.dismissOutOfUndosPrompt() }
                )
            }

            RewardedAdLoadingOverlay(
                adState = rewardedAdState,
                onCancel = {
                    AdMediationController.cancelPendingShow()
                    viewModel.cancelRewardedAd()
                }
            )

            val adErrState = adErrorDialogState
            if (adErrState != null) {
                AdUnavailableAlertDialog(
                    title = if (adErrState.isOffline) strings.adErrorDialogTitle else strings.adNoFillTitle,
                    message = adErrState.message,
                    okLabel = strings.okReady,
                    isOffline = adErrState.isOffline,
                    onDismiss = { viewModel.dismissAdErrorDialog() }
                )
            }

            val leaguePromo = leaguePromotionEvent
            val rankUp = rankUpEvent
            if (leaguePromo != null) {
                LeaguePromotionDialog(
                    league = leaguePromo,
                    onViewLeaderboard = {
                        viewModel.dismissLeaguePromotionEvent()
                        viewModel.closePuzzleSession()
                        safeNavigate(navController, "profile", restoreTab = true)
                    },
                    onDismiss = { viewModel.dismissLeaguePromotionEvent() }
                )
            } else if (rankUp != null) {
                RankUpCrownDialog(
                    rank = rankUp,
                    onDismiss = { viewModel.dismissRankUpEvent() }
                )
            }

            if (showNexusPromptEvent &&
                !isCloudMode &&
                !isSplashVisible &&
                puzzleSession?.victorySummary == null &&
                leaguePromo == null &&
                rankUp == null
            ) {
                AlertDialog(
                    onDismissRequest = { viewModel.dismissNexusPrompt() },
                    title = { Text("Rejoignez la famille Nexus !") },
                    text = {
                        Text(
                            "Bravo pour vos 3 victoires ! Créez votre Compte Nexus gratuit pour sauvegarder vos points, vos monuments et entrer dans le Classement mondial."
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                viewModel.dismissNexusPrompt()
                                onOpenAuthScreen()
                            },
                            modifier = Modifier.testTag("nexus_prompt_signup_button")
                        ) {
                            Text("Créer mon compte Nexus")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { viewModel.dismissNexusPrompt() },
                            modifier = Modifier.testTag("nexus_prompt_later_button")
                        ) {
                            Text("Plus tard")
                        }
                    }
                )
            }

            if (showWhatsNewDialog &&
                !isSplashVisible &&
                languageState.hasSelectedLanguage &&
                currentDash?.profile?.hasRegisteredPseudo == true &&
                availableAppUpdate == null &&
                !showNexusPromptEvent &&
                puzzleSession == null
            ) {
                val markSeen: () -> Unit = {
                    showWhatsNewDialog = false
                    runCatching {
                        context.getSharedPreferences("atelier_release_notes_v1", Context.MODE_PRIVATE)
                            .edit()
                            .putInt("last_seen_changelog_version_code", BuildConfig.VERSION_CODE)
                            .apply()
                    }
                }
                AlertDialog(
                    onDismissRequest = markSeen,
                    title = { Text("🎄 Nouveautés v${BuildConfig.VERSION_NAME}") },
                    text = {
                        Text(
                            "• Cadeaux de Noël quotidiens : ouvrez votre coffre festif sur l'accueil (+250 pts, +15 diamants, indices, jetons, annulations & vie).\n" +
                                "• Bannières Unity Ads 4.21 optimisées et interstitielles légères tous les 3 niveaux.\n" +
                                "• Invitation Compte Nexus après 3 victoires & détection intelligente des comptes existants.\n" +
                                "• Onglet Classement ajusté pour une lisibilité parfaite."
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = markSeen,
                            modifier = Modifier.testTag("whats_new_ok_button")
                        ) {
                            Text("Super, jouer !")
                        }
                    }
                )
            }

            val pendingUpdate = availableAppUpdate
            if (pendingUpdate != null && !isSplashVisible && !isUpdateInProgress) {
                AlertDialog(
                    onDismissRequest = { availableAppUpdate = null },
                    title = { Text("Mise à jour v${pendingUpdate.latestVersionName} disponible") },
                    text = {
                        val baseNotes = pendingUpdate.releaseNotes.ifBlank {
                            "Une nouvelle version d'Atelier des Merveilles est prête."
                        }
                        val fullMessage = if (pendingUpdate.isDirectGitHubApk) {
                            "$baseNotes\n\nAppuyez sur Télécharger pour lancer la mise à jour directe depuis GitHub."
                        } else {
                            baseNotes
                        }
                        Text(fullMessage)
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                val target = pendingUpdate.downloadUrl
                                val isGitHub = pendingUpdate.isDirectGitHubApk
                                availableAppUpdate = null
                                activeUpdateJob?.cancel()
                                isUpdateInProgress = true
                                updateStatusText = if (isGitHub) {
                                    "Connexion à GitHub pour la version v${pendingUpdate.latestVersionName}..."
                                } else {
                                    "Préparation de la mise à jour v${pendingUpdate.latestVersionName}..."
                                }
                                activeUpdateJob = scope.launch {
                                    try {
                                        if (isGitHub) {
                                            val reachability = ExternalLinkOpener.checkUrlReachable(target, timeoutMs = 4000)
                                            if (reachability is LinkPreflightResult.PageUnavailable && reachability.httpCode >= 400) {
                                                isUpdateInProgress = false
                                                showToastFeedback("Le fichier GitHub n'est pas encore accessible (code ${reachability.httpCode}).")
                                                return@launch
                                            }
                                            updateStatusText = "Ouverture du téléchargement GitHub..."
                                            delay(450L)
                                        } else {
                                            delay(350L)
                                        }
                                        val opened = ExternalLinkOpener.openInBrowser(context, target)
                                        isUpdateInProgress = false
                                        if (!opened) {
                                            showToastFeedback("Impossible d'ouvrir le lien de mise à jour sur cet appareil.")
                                        }
                                    } catch (_: kotlinx.coroutines.CancellationException) {
                                        isUpdateInProgress = false
                                    } catch (_: Exception) {
                                        isUpdateInProgress = false
                                        showToastFeedback("Erreur lors de l'ouverture de la mise à jour.")
                                    }
                                }
                            }
                        ) {
                            Text(if (pendingUpdate.isDirectGitHubApk) "Télécharger (GitHub)" else "Mettre à jour")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { availableAppUpdate = null }) {
                            Text("Plus tard")
                        }
                    }
                )
            }

            if (isUpdateInProgress) {
                Dialog(
                    onDismissRequest = {
                        activeUpdateJob?.cancel()
                        isUpdateInProgress = false
                    },
                    properties = DialogProperties(
                        dismissOnBackPress = true,
                        dismissOnClickOutside = false,
                        usePlatformDefaultWidth = false
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = SapphireDeep),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 380.dp)
                                .testTag("update_progress_dialog")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 26.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = GoldBright,
                                    strokeWidth = 4.5.dp,
                                    modifier = Modifier
                                        .size(54.dp)
                                        .testTag("update_progress_circle")
                                )
                                Text(
                                    text = "Mise à jour en cours",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = GoldBright,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = updateStatusText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFFD2DCEB),
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                OutlinedButton(
                                    onClick = {
                                        activeUpdateJob?.cancel()
                                        isUpdateInProgress = false
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = Color(0xFFD2DCEB)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("cancel_update_progress_button")
                                ) {
                                    Text("Annuler")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
}
