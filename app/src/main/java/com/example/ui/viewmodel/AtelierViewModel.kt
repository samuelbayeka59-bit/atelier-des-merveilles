package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AtelierDataSource
import com.example.data.local.DailyChallengeTracker
import com.example.data.local.PuzzleSessionStore
import com.example.data.model.ArchitectRank
import com.example.data.model.BuiltMonument
import com.example.data.model.DailyChallengeSpec
import com.example.data.model.LeaderboardLeague
import com.example.data.model.LeaderboardSnapshot
import com.example.data.model.LevelProgress
import com.example.data.model.MonumentSpec
import com.example.data.model.PuzzleCell
import com.example.data.model.PuzzleEngine
import com.example.data.model.PuzzleLevel
import com.example.data.model.ThemeMode
import com.example.data.model.UserProfile
import com.example.data.model.WheelRewardSpec
import com.example.data.model.WorldCatalog
import com.example.data.network.ConnectivityObserver
import com.example.ui.components.EmoticonMotion
import com.example.ui.components.EmoticonPopupEvent
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class RewardedAdPurpose {
    EXTRA_LIFE,
    WHEEL_SPIN,
    HINT_TOKEN,
    BONUS_MOVES_TOKEN,
    UNDO_PACK
}

data class VictorySummary(
    val levelNumber: Int,
    val isBossLevel: Boolean,
    val isFantasticLevel: Boolean = false,
    val stars: Int,
    val movesUsed: Int,
    val basePoints: Long,
    val efficiencyBonus: Long,
    val crystalBonus: Long,
    val monumentPassiveBonus: Long,
    val totalPointsEarned: Long,
    val diamondsEarned: Long = 0L,
    val crystalsLit: Int,
    val totalCrystals: Int
)

data class PuzzleSessionState(
    val level: PuzzleLevel,
    val cells: List<PuzzleCell>,
    val movesUsed: Int,
    val maxMovesAllowed: Int,
    val undoStack: List<List<PuzzleCell>> = emptyList(),
    val lastHintedIndex: Int? = null,
    val comboStreak: Int = 0,
    val bestComboInRun: Int = 0,
    val victorySummary: VictorySummary? = null,
    val isOutOfMoves: Boolean = false,
    val remainingTimeSeconds: Int = level.timeLimitSeconds,
    val isOutOfTime: Boolean = false,
    val hasRecordedLossForAttempt: Boolean = false,
    val usedHintInRun: Boolean = false
) {
    val remainingMoves: Int get() = (maxMovesAllowed - movesUsed).coerceAtLeast(0)
    val poweredSanctuaries: Int get() = PuzzleEngine.countPoweredSanctuaries(cells)
    val poweredCrystals: Int get() = PuzzleEngine.countPoweredCrystals(cells)
    val mandatoryCrystalsTotal: Int get() = level.initialCells.count { it.isMandatoryCrystal }
    val mandatoryCrystalsLit: Int get() = cells.count { it.isMandatoryCrystal && it.isPowered }
    val hasTimeLimit: Boolean get() = level.timeLimitSeconds > 0
    val isDefeated: Boolean get() = isOutOfMoves || isOutOfTime
}

data class RewardedAdState(
    val isLoading: Boolean = false,
    val isShowing: Boolean = false,
    val pendingRetryLevel: Int? = null,
    val purpose: RewardedAdPurpose = RewardedAdPurpose.EXTRA_LIFE
)

data class AdErrorDialogState(
    val message: String,
    val isOffline: Boolean
)

data class WheelUiState(
    val isDialogVisible: Boolean = false,
    val isSpinning: Boolean = false,
    val targetSegment: WheelRewardSpec? = null,
    val lastRewardWon: WheelRewardSpec? = null,
    val pendingAdSpinUnlocked: Boolean = false
)

data class AtelierDashboardState(
    val profile: UserProfile = UserProfile(),
    val levelProgress: Map<Int, LevelProgress> = emptyMap(),
    val builtMonuments: Map<String, BuiltMonument> = emptyMap(),
    val leaderboard: LeaderboardSnapshot = WorldCatalog.buildLeaderboardSnapshot(UserProfile(), emptyList(), false),
    val nowMs: Long = System.currentTimeMillis()
) {
    val passiveBonusPerLevel: Long
        get() = WorldCatalog.calculateActiveMonumentBonus(builtMonuments)
}

class AtelierViewModel(
    private val dataSource: AtelierDataSource,
    private val connectivityObserver: ConnectivityObserver,
    private val currentUserId: String,
    private val displayNameHint: String?,
    private val isCloudMode: Boolean = false,
    private val challengeTracker: DailyChallengeTracker? = null,
    private val sessionStore: PuzzleSessionStore? = null,
    private val appContext: Context? = null
) : ViewModel() {

    private companion object {
        const val TAG = "AtelierVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val GROWTH_PREFS = "atelier_growth_prefs_v1"
        const val KEY_WINS_COUNT = "wins_count_v1"
        const val HOLIDAY_PREFS = "atelier_holiday_gifts_v1"
        const val KEY_CHRISTMAS_CLAIMED_DAY = "christmas_gift_claimed_day"
    }

    val isDeviceOnline: StateFlow<Boolean> = connectivityObserver.observeIsOnline()
        .catch { emit(false) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            connectivityObserver.hasUsableTransport()
        )

    val shouldShowBannerAd: StateFlow<Boolean> = isDeviceOnline
        .let { onlineFlow ->
            kotlinx.coroutines.flow.flow {
                onlineFlow.collect { online ->
                    emit(online || connectivityObserver.hasUsableTransport())
                }
            }.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                connectivityObserver.hasUsableTransport()
            )
        }

    private val _adErrorDialogState = MutableStateFlow<AdErrorDialogState?>(null)
    val adErrorDialogState: StateFlow<AdErrorDialogState?> = _adErrorDialogState.asStateFlow()

    fun refreshConnectivity() {
        connectivityObserver.refresh()
    }

    suspend fun verifyRealInternetNow(): Boolean =
        connectivityObserver.verifyCurrentlyOnline(forceRefresh = true)

    fun isCurrentlyOnlineNow(): Boolean {
        val online = connectivityObserver.isLastConfirmedOnline()
        connectivityObserver.refresh()
        return online
    }

    fun dismissAdErrorDialog() {
        _adErrorDialogState.value = null
    }

    private val _nowMs = MutableStateFlow(System.currentTimeMillis())
    val nowMs: StateFlow<Long> = _nowMs.asStateFlow()

    private val _rankUpEvent = MutableStateFlow<ArchitectRank?>(null)
    val rankUpEvent: StateFlow<ArchitectRank?> = _rankUpEvent.asStateFlow()

    private val _leaguePromotionEvent = MutableStateFlow<LeaderboardLeague?>(null)
    val leaguePromotionEvent: StateFlow<LeaderboardLeague?> = _leaguePromotionEvent.asStateFlow()

    private var lastObservedRankTier: Int? = null
    private var lastObservedLeagueIndex: Int? = null

    val dashboardState: StateFlow<UiState<AtelierDashboardState>> = combine(
        dataSource.observeProfile(),
        dataSource.observeLevelProgress(),
        dataSource.observeBuiltMonuments(),
        dataSource.observeLeaderboard()
    ) { profile, progressList, monumentsList, cloudLeaderboard ->
        val safeProfile = profile ?: UserProfile(
            userId = currentUserId,
            displayName = displayNameHint ?: "Architecte"
        )
        val newRank = WorldCatalog.rankForPoints(safeProfile.totalPointsEarned)
        val prevTier = lastObservedRankTier
        if (prevTier == null) {
            lastObservedRankTier = newRank.tierNumber
        } else if (newRank.tierNumber > prevTier && safeProfile.levelsCompletedCount > 0L) {
            lastObservedRankTier = newRank.tierNumber
            _rankUpEvent.value = newRank
        } else if (newRank.tierNumber < prevTier) {
            lastObservedRankTier = newRank.tierNumber
        }

        val progressMap = progressList.associateBy { it.levelNumber.toInt() }
        val monumentMap = monumentsList.associateBy { it.monumentId }
        val leaderboardSnapshot = WorldCatalog.buildLeaderboardSnapshot(
            profile = safeProfile,
            cloudEntries = cloudLeaderboard,
            isCloudMode = isCloudMode
        )
        val newLeague = leaderboardSnapshot.league
        val prevLeagueIdx = lastObservedLeagueIndex
        if (prevLeagueIdx == null) {
            lastObservedLeagueIndex = newLeague.index
        } else if (newLeague.index > prevLeagueIdx && safeProfile.levelsCompletedCount > 0L) {
            lastObservedLeagueIndex = newLeague.index
            _leaguePromotionEvent.value = newLeague
        } else if (newLeague.index < prevLeagueIdx) {
            lastObservedLeagueIndex = newLeague.index
        }
        UiState.Success(
            AtelierDashboardState(
                profile = safeProfile,
                levelProgress = progressMap,
                builtMonuments = monumentMap,
                leaderboard = leaderboardSnapshot
            )
        ) as UiState<AtelierDashboardState>
    }
        .flowOn(Dispatchers.Default)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing atelier state", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Erreur de synchronisation Cloud"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private val _puzzleSession = MutableStateFlow<PuzzleSessionState?>(null)
    val puzzleSession: StateFlow<PuzzleSessionState?> = _puzzleSession.asStateFlow()

    private val _savedRemainingMoves = MutableStateFlow(
        sessionStore?.getSavedRemainingMovesMap(currentUserId) ?: emptyMap()
    )
    val savedRemainingMoves: StateFlow<Map<Int, Int>> = _savedRemainingMoves.asStateFlow()

    private val _emoticonEvent = MutableStateFlow<EmoticonPopupEvent?>(null)
    val emoticonEvent: StateFlow<EmoticonPopupEvent?> = _emoticonEvent.asStateFlow()

    private val _dailyChallengeProgress = MutableStateFlow(
        challengeTracker?.let {
            val today = it.currentEpochDay()
            it.progressMap(it.readToday(currentUserId, today), today)
        } ?: emptyMap()
    )
    val dailyChallengeProgress: StateFlow<Map<String, Int>> = _dailyChallengeProgress.asStateFlow()

    private val _rewardedAdState = MutableStateFlow(RewardedAdState())
    val rewardedAdState: StateFlow<RewardedAdState> = _rewardedAdState.asStateFlow()

    private val _wheelState = MutableStateFlow(WheelUiState())
    val wheelState: StateFlow<WheelUiState> = _wheelState.asStateFlow()

    private val _outOfLivesPromptLevel = MutableStateFlow<Int?>(null)
    val outOfLivesPromptLevel: StateFlow<Int?> = _outOfLivesPromptLevel.asStateFlow()

    private val _outOfHintsPrompt = MutableStateFlow(false)
    val outOfHintsPrompt: StateFlow<Boolean> = _outOfHintsPrompt.asStateFlow()

    private val _outOfBonusMovesPrompt = MutableStateFlow(false)
    val outOfBonusMovesPrompt: StateFlow<Boolean> = _outOfBonusMovesPrompt.asStateFlow()

    private val _outOfUndosPrompt = MutableStateFlow(false)
    val outOfUndosPrompt: StateFlow<Boolean> = _outOfUndosPrompt.asStateFlow()

    private val _showNexusPromptEvent = MutableStateFlow(false)
    val showNexusPromptEvent: StateFlow<Boolean> = _showNexusPromptEvent.asStateFlow()

    private val _pendingInterstitialEvent = MutableStateFlow(false)
    val pendingInterstitialEvent: StateFlow<Boolean> = _pendingInterstitialEvent.asStateFlow()

    private val _christmasGiftClaimedToday = MutableStateFlow(
        readChristmasGiftClaimedDay() >= (System.currentTimeMillis() / 86_400_000L)
    )
    val christmasGiftClaimedToday: StateFlow<Boolean> = _christmasGiftClaimedToday.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private var levelLoadJob: Job? = null
    private var emoticonDismissJob: Job? = null
    private var emoticonSeqCounter: Long = 0L
    private var lastSyncedLivesStamp: Long = -1L
    private var streakSyncAttemptedDay: Long = -1L
    private var lastTrackedEpochDay: Long = System.currentTimeMillis() / 86_400_000L
    private var sessionWinsCount: Int = readPersistedWinsCount()
    @Volatile
    private var isAppInForeground: Boolean = true

    private fun readPersistedWinsCount(): Int {
        val ctx = appContext ?: return 0
        return runCatching {
            ctx.getSharedPreferences(GROWTH_PREFS, Context.MODE_PRIVATE)
                .getInt(KEY_WINS_COUNT, 0)
        }.getOrDefault(0)
    }

    private fun writePersistedWinsCount(value: Int) {
        val ctx = appContext ?: return
        runCatching {
            ctx.getSharedPreferences(GROWTH_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_WINS_COUNT, value)
                .apply()
        }
    }

    private fun readChristmasGiftClaimedDay(): Long {
        val ctx = appContext ?: return -1L
        return runCatching {
            ctx.getSharedPreferences(HOLIDAY_PREFS, Context.MODE_PRIVATE)
                .getLong(KEY_CHRISTMAS_CLAIMED_DAY, -1L)
        }.getOrDefault(-1L)
    }

    private fun writeChristmasGiftClaimedDay(day: Long) {
        val ctx = appContext ?: return
        runCatching {
            ctx.getSharedPreferences(HOLIDAY_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_CHRISTMAS_CLAIMED_DAY, day)
                .apply()
        }
    }

    fun dismissNexusPrompt() {
        _showNexusPromptEvent.value = false
    }

    fun consumePendingInterstitial(): Boolean {
        val shouldShow = _pendingInterstitialEvent.value
        _pendingInterstitialEvent.value = false
        return shouldShow
    }

    fun setAppInForeground(inForeground: Boolean) {
        isAppInForeground = inForeground
        if (!inForeground) {
            persistActiveSessionImmediate()
        }
    }

    fun persistActiveSessionImmediate() {
        val current = _puzzleSession.value ?: return
        if (current.victorySummary == null) {
            saveActiveSession(current, commit = true)
        }
    }

    private fun saveActiveSession(session: PuzzleSessionState, commit: Boolean) {
        val store = sessionStore ?: return
        store.saveSession(currentUserId, session, commit = commit)
        _savedRemainingMoves.value = store.getSavedRemainingMovesMap(currentUserId)
    }

    private fun clearSavedSession(levelNumber: Int) {
        val store = sessionStore ?: return
        store.clearSession(currentUserId, levelNumber, commit = true)
        _savedRemainingMoves.value = store.getSavedRemainingMovesMap(currentUserId)
    }

    init {
        viewModelScope.launch {
            dataSource.ensureProfileExists(displayNameHint)
                .onFailure { err ->
                    Log.w(TAG, "Profile initialization failed", err)
                }
        }
        // 1-second clock for live 1-hour life recharge timer, unlimited pass countdown & Fantastic Mode timer
        viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val now = System.currentTimeMillis()
                _nowMs.value = now
                val todayDay = now / 86_400_000L
                if (todayDay != lastTrackedEpochDay) {
                    lastTrackedEpochDay = todayDay
                    refreshDailyStateForNewDay(todayDay)
                }

                val activeSession = _puzzleSession.value
                if (activeSession != null &&
                    activeSession.hasTimeLimit &&
                    activeSession.victorySummary == null &&
                    !activeSession.isDefeated &&
                    isAppInForeground &&
                    !_rewardedAdState.value.isLoading &&
                    !_rewardedAdState.value.isShowing
                ) {
                    val nextSec = (activeSession.remainingTimeSeconds - 1).coerceAtLeast(0)
                    if (nextSec == 20) {
                        emitEmoticon("⏳", "20s restantes !", tier = 4, accentHex = 0xFFFF758F, motion = EmoticonMotion.WOBBLE)
                    }
                    if (nextSec <= 0) {
                        emitEmoticon("⏰", "Temps écoulé !", tier = 4, accentHex = 0xFFFF6B6B, motion = EmoticonMotion.WOBBLE)
                        val shouldRecordLoss = !activeSession.hasRecordedLossForAttempt
                        val timedOutSession = activeSession.copy(
                            remainingTimeSeconds = 0,
                            isOutOfTime = true,
                            hasRecordedLossForAttempt = true
                        )
                        _puzzleSession.value = timedOutSession
                        saveActiveSession(timedOutSession, commit = true)
                        val currentDash = (dashboardState.value as? UiState.Success)?.data
                        if (currentDash != null && shouldRecordLoss) {
                            dataSource.recordLevelLoss(currentDash.profile, now)
                        }
                    } else {
                        val tickedSession = activeSession.copy(remainingTimeSeconds = nextSec)
                        _puzzleSession.value = tickedSession
                        saveActiveSession(tickedSession, commit = false)
                    }
                }

                val dash = (dashboardState.value as? UiState.Success)?.data ?: continue
                val p = dash.profile
                val effective = p.effectiveLives(now)
                if (effective > p.lives && lastSyncedLivesStamp != effective) {
                    lastSyncedLivesStamp = effective
                    val nextTs = if (effective >= UserProfile.MAX_LIVES) {
                        0L
                    } else {
                        val gained = effective - p.lives
                        p.lastLifeUpdateMs + gained * UserProfile.LIFE_RECHARGE_INTERVAL_MS
                    }
                    dataSource.syncRechargedLives(effective, nextTs)
                } else if (effective == p.lives) {
                    lastSyncedLivesStamp = -1L
                }
            }
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun clearEmoticon() {
        emoticonDismissJob?.cancel()
        _emoticonEvent.value = null
    }

    fun dismissRankUpEvent() {
        _rankUpEvent.value = null
    }

    fun dismissLeaguePromotionEvent() {
        _leaguePromotionEvent.value = null
    }

    fun refreshDailyStateForNewDay(todayDay: Long = System.currentTimeMillis() / 86_400_000L) {
        lastTrackedEpochDay = todayDay
        challengeTracker?.let { tracker ->
            _dailyChallengeProgress.value = tracker.progressMap(
                tracker.readToday(currentUserId, todayDay),
                todayDay
            )
        }
        streakSyncAttemptedDay = -1L
        _christmasGiftClaimedToday.value = readChristmasGiftClaimedDay() >= todayDay
        checkDailyOnlineStreak()
    }

    private fun emitEmoticon(
        emoji: String,
        label: String,
        tier: Int,
        accentHex: Long,
        motion: EmoticonMotion = EmoticonMotion.BOUNCE
    ) {
        emoticonDismissJob?.cancel()
        emoticonSeqCounter += 1L
        _emoticonEvent.value = EmoticonPopupEvent(
            id = emoticonSeqCounter,
            emoji = emoji,
            label = label,
            tier = tier,
            accentHex = accentHex,
            motion = motion
        )
        emoticonDismissJob = viewModelScope.launch {
            delay(1850L)
            _emoticonEvent.value = null
        }
    }

    fun checkDailyOnlineStreak() {
        val dash = (dashboardState.value as? UiState.Success)?.data ?: return
        val todayDay = System.currentTimeMillis() / 86_400_000L
        if (dash.profile.lastLoginStreakDay == todayDay || streakSyncAttemptedDay == todayDay) return
        streakSyncAttemptedDay = todayDay
        viewModelScope.launch {
            if (!connectivityObserver.verifyCurrentlyOnline(forceRefresh = false)) {
                streakSyncAttemptedDay = -1L
                return@launch
            }
            dataSource.recordDailyOnlineStreak(dash.profile, todayDay)
                .onSuccess { diamondsWon ->
                    if (diamondsWon > 0L) {
                        _feedbackMessage.value = "Série de 7 jours en ligne réussie : +$diamondsWon 💎 !"
                    }
                }
                .onFailure {
                    streakSyncAttemptedDay = -1L
                }
        }
    }

    fun claimDailyChallenge(spec: DailyChallengeSpec) {
        val dash = (dashboardState.value as? UiState.Success)?.data ?: return
        val todayDay = System.currentTimeMillis() / 86_400_000L
        val claimedToday = dash.profile.resolvedClaimedChallengeIds(todayDay)
        if (spec.id in claimedToday) {
            _feedbackMessage.value = "Ce défi a déjà été réclamé aujourd'hui."
            return
        }
        val progressVal = _dailyChallengeProgress.value[spec.id] ?: 0
        if (progressVal < spec.targetCount) {
            _feedbackMessage.value = "Complétez l'objectif (${progressVal}/${spec.targetCount}) avant de réclamer !"
            return
        }
        viewModelScope.launch {
            dataSource.claimDailyChallenge(
                currentProfile = dash.profile,
                challengeId = spec.id,
                rewardDiamonds = spec.rewardDiamonds,
                todayEpochDay = todayDay
            ).onSuccess {
                _feedbackMessage.value = "+${spec.rewardDiamonds} 💎 gagnés (${spec.title}) !"
            }.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Impossible de réclamer ce défi."
            }
        }
    }

    fun dismissOutOfLivesPrompt() {
        _outOfLivesPromptLevel.value = null
    }

    fun dismissOutOfHintsPrompt() {
        _outOfHintsPrompt.value = false
    }

    fun startRewardedAdForHint() {
        _outOfHintsPrompt.value = false
        startRewardedAd(purpose = RewardedAdPurpose.HINT_TOKEN)
    }

    fun dismissOutOfBonusMovesPrompt() {
        _outOfBonusMovesPrompt.value = false
    }

    fun startRewardedAdForBonusMoves() {
        _outOfBonusMovesPrompt.value = false
        startRewardedAd(purpose = RewardedAdPurpose.BONUS_MOVES_TOKEN)
    }

    fun dismissOutOfUndosPrompt() {
        _outOfUndosPrompt.value = false
    }

    fun startRewardedAdForUndos() {
        _outOfUndosPrompt.value = false
        startRewardedAd(purpose = RewardedAdPurpose.UNDO_PACK)
    }

    fun registerPseudo(pseudo: String) {
        viewModelScope.launch {
            dataSource.registerDisplayName(pseudo)
                .onSuccess {
                    _feedbackMessage.value = "Bienvenue dans l'Atelier, ${pseudo.trim()} !"
                }
                .onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Nom invalide (2 caractères min)."
                }
        }
    }

    fun requestStartLevel(levelNumber: Int): Boolean {
        val currentDash = (dashboardState.value as? UiState.Success)?.data ?: return false
        val savedAttempt = sessionStore?.loadSession(currentUserId, levelNumber)
        if (savedAttempt != null) {
            clearEmoticon()
            levelLoadJob?.cancel()
            _puzzleSession.value = savedAttempt
            return true
        }
        val now = System.currentTimeMillis()
        val effectiveLives = currentDash.profile.effectiveLives(now)
        if (!currentDash.profile.isUnlimitedLivesActive(now) && effectiveLives <= 0L) {
            _outOfLivesPromptLevel.value = levelNumber
            return false
        }
        clearEmoticon()
        levelLoadJob?.cancel()
        levelLoadJob = viewModelScope.launch {
            val level = withContext(Dispatchers.Default) {
                PuzzleEngine.generateLevel(levelNumber)
            }
            val freshSession = PuzzleSessionState(
                level = level,
                cells = level.initialCells,
                movesUsed = 0,
                maxMovesAllowed = level.maxMoves
            )
            _puzzleSession.value = freshSession
            saveActiveSession(freshSession, commit = true)
        }
        return true
    }

    fun retryCurrentLevel() {
        val session = _puzzleSession.value ?: return
        val currentDash = (dashboardState.value as? UiState.Success)?.data ?: return
        val now = System.currentTimeMillis()
        val effectiveLives = currentDash.profile.effectiveLives(now)
        if (!currentDash.profile.isUnlimitedLivesActive(now) && effectiveLives <= 0L) {
            _outOfLivesPromptLevel.value = session.level.levelNumber
            return
        }
        clearEmoticon()
        val targetLevel = session.level.levelNumber
        levelLoadJob?.cancel()
        levelLoadJob = viewModelScope.launch {
            val freshLevel = withContext(Dispatchers.Default) {
                PuzzleEngine.generateLevel(targetLevel)
            }
            val freshSession = PuzzleSessionState(
                level = freshLevel,
                cells = freshLevel.initialCells,
                movesUsed = 0,
                maxMovesAllowed = freshLevel.maxMoves
            )
            _puzzleSession.value = freshSession
            saveActiveSession(freshSession, commit = true)
        }
    }

    fun closePuzzleSession() {
        levelLoadJob?.cancel()
        persistActiveSessionImmediate()
        clearEmoticon()
        _puzzleSession.value = null
    }

    fun tapTile(index: Int) {
        val session = _puzzleSession.value ?: return
        if (session.victorySummary != null || session.isDefeated) return
        if (session.remainingMoves <= 0) return

        val prevSanctuaries = session.poweredSanctuaries
        val prevMandatoryCrystals = session.mandatoryCrystalsLit
        val prevPoweredCount = session.cells.count { it.isPowered }

        val rotatedCells = PuzzleEngine.rotateTile(session.level.gridSize, session.cells, index) ?: return
        val nextMoves = session.movesUsed + 1
        val updatedUndo = (session.undoStack + listOf(session.cells)).takeLast(10)

        val newSanctuaries = PuzzleEngine.countPoweredSanctuaries(rotatedCells)
        val newMandatoryCrystals = rotatedCells.count { it.isMandatoryCrystal && it.isPowered }
        val newPoweredCount = rotatedCells.count { it.isPowered }
        val powerJump = newPoweredCount - prevPoweredCount

        val madeMeaningfulProgress = newSanctuaries > prevSanctuaries ||
            newMandatoryCrystals > prevMandatoryCrystals ||
            powerJump >= 2
        val nextCombo = if (madeMeaningfulProgress) session.comboStreak + 1 else 0
        val nextBestCombo = maxOf(session.bestComboInRun, nextCombo)

        val updatedSession = session.copy(
            cells = rotatedCells,
            movesUsed = nextMoves,
            undoStack = updatedUndo,
            lastHintedIndex = null,
            comboStreak = nextCombo,
            bestComboInRun = nextBestCombo
        )

        if (PuzzleEngine.isSolved(rotatedCells)) {
            when {
                session.level.isBossLevel ->
                    emitEmoticon("👑", "Boss Terrassé !", tier = 5, accentHex = 0xFFF2CB63, motion = EmoticonMotion.CELEBRATE)
                nextCombo >= 3 ->
                    emitEmoticon("🥳", "Triomphe Royal !", tier = 5, accentHex = 0xFFF2CB63, motion = EmoticonMotion.CELEBRATE)
                else ->
                    emitEmoticon("🤩", "Légendaire !", tier = 5, accentHex = 0xFFF2CB63, motion = EmoticonMotion.CELEBRATE)
            }
            finalizeVictory(updatedSession)
        } else if (nextMoves >= session.maxMovesAllowed) {
            emitEmoticon("😅", "Oups ! Plus de coups", tier = 4, accentHex = 0xFFFF6B6B, motion = EmoticonMotion.WOBBLE)
            val shouldRecordLoss = !session.hasRecordedLossForAttempt
            val lostSession = updatedSession.copy(
                isOutOfMoves = true,
                hasRecordedLossForAttempt = true
            )
            _puzzleSession.value = lostSession
            saveActiveSession(lostSession, commit = true)
            val currentDash = (dashboardState.value as? UiState.Success)?.data
            if (currentDash != null && shouldRecordLoss) {
                viewModelScope.launch {
                    dataSource.recordLevelLoss(currentDash.profile, System.currentTimeMillis())
                }
            }
        } else {
            _puzzleSession.value = updatedSession
            saveActiveSession(updatedSession, commit = false)
            when {
                nextCombo >= 4 || newSanctuaries >= prevSanctuaries + 2 -> {
                    val reaction = when (nextCombo % 3) {
                        0 -> Triple("🤯", "Génial x$nextCombo !", EmoticonMotion.CELEBRATE)
                        1 -> Triple("🏆", "Incroyable x$nextCombo !", EmoticonMotion.CELEBRATE)
                        else -> Triple("🙌", "Bravissimo x$nextCombo !", EmoticonMotion.CLAP)
                    }
                    emitEmoticon(reaction.first, reaction.second, tier = 3, accentHex = 0xFFFFD166, motion = reaction.third)
                }
                newMandatoryCrystals > prevMandatoryCrystals ->
                    emitEmoticon("💎", "Relais Cristal !", tier = 2, accentHex = 0xFF38BDF8, motion = EmoticonMotion.BOUNCE)
                newSanctuaries > prevSanctuaries -> {
                    val reaction = when ((newSanctuaries + nextMoves) % 4) {
                        0 -> Triple("👏", "Bravo ! Sanctuaire", EmoticonMotion.CLAP)
                        1 -> Triple("🔥", "Sanctuaire illuminé !", EmoticonMotion.BOUNCE)
                        2 -> Triple("🙌", "Superbe lumière !", EmoticonMotion.CLAP)
                        else -> Triple("🎯", "En plein dans le mille !", EmoticonMotion.BOUNCE)
                    }
                    emitEmoticon(reaction.first, reaction.second, tier = 2, accentHex = 0xFFFF9F1C, motion = reaction.third)
                }
                powerJump >= 4 -> {
                    val reaction = when (nextMoves % 3) {
                        0 -> Triple("👏", "Magnifique !", EmoticonMotion.CLAP)
                        1 -> Triple("⚡", "Éclair de génie !", EmoticonMotion.BOUNCE)
                        else -> Triple("💪", "Puissant !", EmoticonMotion.CLAP)
                    }
                    emitEmoticon(reaction.first, reaction.second, tier = 1, accentHex = 0xFF00F5D4, motion = reaction.third)
                }
                updatedSession.remainingMoves == 1 ->
                    emitEmoticon("😱", "Dernier coup !", tier = 4, accentHex = 0xFFFF758F, motion = EmoticonMotion.WOBBLE)
                updatedSession.remainingMoves == 2 ->
                    emitEmoticon("😰", "Attention, 2 coups !", tier = 4, accentHex = 0xFFFF9F1C, motion = EmoticonMotion.WOBBLE)
                powerJump >= 2 -> {
                    val reaction = when (nextMoves % 4) {
                        0 -> Triple("👏", "Bien joué !", EmoticonMotion.CLAP)
                        1 -> Triple("😎", "Maîtrise !", EmoticonMotion.PULSE)
                        2 -> Triple("🌟", "Lumineux !", EmoticonMotion.BOUNCE)
                        else -> Triple("✨", "Joli coup !", EmoticonMotion.PULSE)
                    }
                    emitEmoticon(reaction.first, reaction.second, tier = 0, accentHex = 0xFF38BDF8, motion = reaction.third)
                }
                nextMoves % 5 == 0 ->
                    emitEmoticon("🤔", "Réfléchissons bien...", tier = 0, accentHex = 0xFFA8DADC, motion = EmoticonMotion.WOBBLE)
            }
        }
    }

    fun undoLastMove() {
        val session = _puzzleSession.value ?: return
        if (session.victorySummary != null || session.isDefeated) return
        val prev = session.undoStack.lastOrNull() ?: return
        val currentDash = (dashboardState.value as? UiState.Success)?.data ?: return
        if (currentDash.profile.undos <= 0L) {
            _outOfUndosPrompt.value = true
            return
        }
        viewModelScope.launch {
            dataSource.consumeUndoToken(currentDash.profile.undos)
                .onSuccess {
                    val undone = session.copy(
                        cells = prev,
                        movesUsed = (session.movesUsed - 1).coerceAtLeast(0),
                        undoStack = session.undoStack.dropLast(1)
                    )
                    _puzzleSession.value = undone
                    saveActiveSession(undone, commit = true)
                    emitEmoticon("⏪", "Coup rendu !", tier = 1, accentHex = 0xFF38BDF8, motion = EmoticonMotion.PULSE)
                }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage ?: "Impossible d'annuler ce coup."
                }
        }
    }

    fun useHint() {
        val session = _puzzleSession.value ?: return
        if (session.victorySummary != null || session.isDefeated) return
        val currentDash = (dashboardState.value as? UiState.Success)?.data ?: return
        if (currentDash.profile.hints <= 0L) {
            _outOfHintsPrompt.value = true
            return
        }
        val hintResult = PuzzleEngine.applyHint(session.level.gridSize, session.cells)
        if (hintResult == null) {
            _feedbackMessage.value = "Toutes les pièces clés sont déjà bien orientées !"
            return
        }
        val (newCells, hintedIdx) = hintResult
        viewModelScope.launch {
            dataSource.consumeHintToken(currentDash.profile.hints)
                .onSuccess {
                    val updated = session.copy(
                        cells = newCells,
                        lastHintedIndex = hintedIdx,
                        usedHintInRun = true
                    )
                    if (PuzzleEngine.isSolved(newCells)) {
                        finalizeVictory(updated)
                    } else {
                        _puzzleSession.value = updated
                        saveActiveSession(updated, commit = true)
                    }
                }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage ?: "Impossible d'utiliser l'indice"
                }
        }
    }

    fun useBonusMove() {
        val session = _puzzleSession.value ?: return
        if (session.victorySummary != null || session.isOutOfTime) return
        val currentDash = (dashboardState.value as? UiState.Success)?.data ?: return
        if (currentDash.profile.bonusMoves <= 0L) {
            _outOfBonusMovesPrompt.value = true
            return
        }
        viewModelScope.launch {
            dataSource.consumeBonusMoveToken(currentDash.profile.bonusMoves)
                .onSuccess {
                    val boosted = session.copy(
                        maxMovesAllowed = session.maxMovesAllowed + 4,
                        isOutOfMoves = false,
                        hasRecordedLossForAttempt = false
                    )
                    _puzzleSession.value = boosted
                    saveActiveSession(boosted, commit = true)
                    _feedbackMessage.value = "+4 coups accordés !"
                }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage ?: "Erreur lors de l'ajout de coups"
                }
        }
    }

    private fun finalizeVictory(session: PuzzleSessionState) {
        val currentDash = (dashboardState.value as? UiState.Success)?.data
        val level = session.level
        val stars = when {
            level.isBossLevel || session.movesUsed <= level.parMoves -> 3
            session.movesUsed <= (level.parMoves + 2).coerceAtMost(level.maxMoves - 1) -> 2
            else -> 1
        }
        val remainingMoves = (session.maxMovesAllowed - session.movesUsed).coerceAtLeast(0)
        val efficiencyBonus = remainingMoves * 25L
        val crystalsLit = PuzzleEngine.countPoweredCrystals(session.cells)
        val crystalBonus = crystalsLit * 60L
        val passiveBonus = currentDash?.passiveBonusPerLevel ?: 0L
        val rawTotal = level.baseRewardPoints + efficiencyBonus + crystalBonus + passiveBonus
        val totalEarned = rawTotal.coerceAtMost(UserProfile.MAX_LEVEL_REWARD_POINTS)

        // Strict diamond payout between 1 and 7 based on stars, level tier, and Fantastic/Boss status
        val diamondsEarned = (
            stars.toLong() +
                (if (level.isBossLevel) 2L else 0L) +
                (if (level.isFantasticLevel) 2L else 0L)
            ).coerceIn(1L, 7L)

        val summary = VictorySummary(
            levelNumber = level.levelNumber,
            isBossLevel = level.isBossLevel,
            isFantasticLevel = level.isFantasticLevel,
            stars = stars,
            movesUsed = session.movesUsed,
            basePoints = level.baseRewardPoints.coerceAtMost(UserProfile.MAX_LEVEL_REWARD_POINTS),
            efficiencyBonus = efficiencyBonus,
            crystalBonus = crystalBonus,
            monumentPassiveBonus = passiveBonus,
            totalPointsEarned = totalEarned,
            diamondsEarned = diamondsEarned,
            crystalsLit = crystalsLit,
            totalCrystals = level.crystalCount
        )
        _puzzleSession.value = session.copy(victorySummary = summary)
        clearSavedSession(level.levelNumber)

        // Every 3 games won: queue an interstitial ad (when leaving victory) and invite guests to create a Nexus account
        sessionWinsCount += 1
        writePersistedWinsCount(sessionWinsCount)
        if (sessionWinsCount % 3 == 0) {
            _pendingInterstitialEvent.value = true
            if (!isCloudMode) {
                _showNexusPromptEvent.value = true
            }
        }

        challengeTracker?.let { tracker ->
            val todayDay = tracker.currentEpochDay()
            val updatedToday = tracker.recordWin(
                userId = currentUserId,
                starsEarned = stars,
                sanctuariesLitCount = level.sanctuaryCount,
                crystalsLitCount = crystalsLit,
                bestComboInRun = session.bestComboInRun,
                usedHintInRun = session.usedHintInRun,
                isBossOrFantastic = level.isBossLevel || level.isFantasticLevel,
                day = todayDay
            )
            _dailyChallengeProgress.value = tracker.progressMap(updatedToday, todayDay)
        }

        if (currentDash != null) {
            val existing = currentDash.levelProgress[level.levelNumber]
            val updatedProgressMap = currentDash.levelProgress.toMutableMap()
            val mergedStars = maxOf(existing?.stars ?: 0L, stars.toLong())
            updatedProgressMap[level.levelNumber] = LevelProgress(
                userId = currentUserId,
                levelNumber = level.levelNumber.toLong(),
                worldNumber = level.worldNumber.toLong(),
                stars = mergedStars,
                bestScore = maxOf(existing?.bestScore ?: 0L, totalEarned),
                bestMovesUsed = session.movesUsed.toLong(),
                completed = true
            )
            val completedCount = updatedProgressMap.values.count { it.completed }
            val totalStars = updatedProgressMap.values.sumOf { it.stars.toInt() }

            viewModelScope.launch {
                dataSource.recordLevelCompletion(
                    levelNumber = level.levelNumber,
                    worldNumber = level.worldNumber,
                    starsEarned = stars,
                    scoreEarned = totalEarned,
                    movesUsed = session.movesUsed,
                    existingProgress = existing,
                    currentProfile = currentDash.profile,
                    allLevelsCompletedCount = completedCount,
                    newTotalStars = totalStars,
                    diamondsEarned = diamondsEarned,
                    bestComboInRun = session.bestComboInRun,
                    isFantasticLevel = level.isFantasticLevel
                ).onFailure {
                    _feedbackMessage.value = "Progression enregistrée localement (synchronisation en attente)."
                }
            }
        }
    }

    fun startRewardedAd(
        pendingRetryLevel: Int? = null,
        purpose: RewardedAdPurpose = RewardedAdPurpose.EXTRA_LIFE
    ) {
        val currentDash = (dashboardState.value as? UiState.Success)?.data
        val now = System.currentTimeMillis()
        if (purpose == RewardedAdPurpose.EXTRA_LIFE && currentDash != null && currentDash.profile.effectiveLives(now) >= UserProfile.MAX_LIVES) {
            _feedbackMessage.value = "Vos vies sont déjà au maximum (5/5) !"
            return
        }
        if (purpose == RewardedAdPurpose.WHEEL_SPIN && currentDash != null) {
            val todayDay = now / 86_400_000L
            if (!currentDash.profile.canWatchWheelAd(todayDay)) {
                _feedbackMessage.value = "Vous avez déjà utilisé vos 5 tours publicitaires aujourd'hui !"
                return
            }
        }
        if (_rewardedAdState.value.isLoading || _rewardedAdState.value.isShowing) {
            return
        }
        _outOfLivesPromptLevel.value = null
        _rewardedAdState.value = RewardedAdState(
            isLoading = true,
            isShowing = false,
            pendingRetryLevel = pendingRetryLevel,
            purpose = purpose
        )
    }

    fun onRealRewardedAdStarted() {
        _rewardedAdState.value = _rewardedAdState.value.copy(
            isLoading = false,
            isShowing = true
        )
    }

    fun onRealRewardedAdEarned() {
        val adState = _rewardedAdState.value
        val currentDash = (dashboardState.value as? UiState.Success)?.data
        val pendingLevel = adState.pendingRetryLevel
        val purpose = adState.purpose
        _rewardedAdState.value = RewardedAdState()
        if (currentDash == null) return

        if (purpose == RewardedAdPurpose.WHEEL_SPIN) {
            _wheelState.value = _wheelState.value.copy(
                isDialogVisible = true,
                pendingAdSpinUnlocked = true,
                lastRewardWon = null
            )
            _feedbackMessage.value = "Tour supplémentaire débloqué ! Faites tourner la Roue !"
            return
        }

        if (purpose == RewardedAdPurpose.HINT_TOKEN) {
            viewModelScope.launch {
                dataSource.grantRewardedAdHint(currentDash.profile)
                    .onSuccess {
                        _feedbackMessage.value = "+1 Indice obtenu ! Bon jeu !"
                    }
                    .onFailure {
                        _feedbackMessage.value = it.localizedMessage ?: "Erreur lors de l'attribution de l'indice."
                    }
            }
            return
        }

        if (purpose == RewardedAdPurpose.BONUS_MOVES_TOKEN) {
            viewModelScope.launch {
                dataSource.grantRewardedAdBonusMoves(currentDash.profile)
                    .onSuccess {
                        _feedbackMessage.value = "+1 Jeton (+4 coups) obtenu ! Bon jeu !"
                        emitEmoticon("💪", "+4 Coups !", tier = 2, accentHex = 0xFF00F5D4, motion = EmoticonMotion.CLAP)
                    }
                    .onFailure {
                        _feedbackMessage.value = it.localizedMessage ?: "Erreur lors de l'attribution du jeton."
                    }
            }
            return
        }

        if (purpose == RewardedAdPurpose.UNDO_PACK) {
            _outOfUndosPrompt.value = false
            viewModelScope.launch {
                dataSource.grantRewardedAdUndos(
                    currentProfile = currentDash.profile,
                    count = UserProfile.UNDOS_REWARD_PER_AD,
                    adsWatchedDelta = 1L
                )
                    .onSuccess {
                        _feedbackMessage.value = "+2 Annulations débloquées ! Bon jeu !"
                        emitEmoticon("🙌", "+2 Annulations !", tier = 3, accentHex = 0xFF00F5D4, motion = EmoticonMotion.CLAP)
                    }
                    .onFailure {
                        _feedbackMessage.value = it.localizedMessage ?: "Erreur lors de l'attribution des annulations."
                    }
            }
            return
        }

        viewModelScope.launch {
            dataSource.grantRewardedAdLife(currentDash.profile, System.currentTimeMillis())
                .onSuccess {
                    _feedbackMessage.value = "+1 Vie obtenue ! Bon jeu !"
                    if (pendingLevel != null) {
                        val freshLevel = withContext(Dispatchers.Default) {
                            PuzzleEngine.generateLevel(pendingLevel)
                        }
                        val freshSession = PuzzleSessionState(
                            level = freshLevel,
                            cells = freshLevel.initialCells,
                            movesUsed = 0,
                            maxMovesAllowed = freshLevel.maxMoves
                        )
                        _puzzleSession.value = freshSession
                        saveActiveSession(freshSession, commit = true)
                    }
                }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage ?: "Erreur lors de l'attribution de la vie."
                }
        }
    }

    fun onRealRewardedAdDismissedWithoutReward(message: String) {
        val dismissedPurpose = _rewardedAdState.value.purpose
        _rewardedAdState.value = RewardedAdState()
        _feedbackMessage.value = message
        if (dismissedPurpose == RewardedAdPurpose.UNDO_PACK) {
            _outOfUndosPrompt.value = true
        }
    }

    fun onRealRewardedAdUnavailable(message: String, isOffline: Boolean) {
        _rewardedAdState.value = RewardedAdState()
        connectivityObserver.refresh()
        _adErrorDialogState.value = AdErrorDialogState(message = message, isOffline = isOffline)
    }

    fun cancelRewardedAd() {
        _rewardedAdState.value = RewardedAdState()
    }

    // Daily Fortune Wheel
    fun openFortuneWheel() {
        _wheelState.value = _wheelState.value.copy(isDialogVisible = true, lastRewardWon = null)
    }

    fun closeFortuneWheel() {
        if (_wheelState.value.isSpinning) return
        _wheelState.value = _wheelState.value.copy(isDialogVisible = false, lastRewardWon = null)
    }

    fun triggerWheelSpin() {
        val currentDash = (dashboardState.value as? UiState.Success)?.data ?: return
        if (_wheelState.value.isSpinning) return
        val now = System.currentTimeMillis()
        val todayDay = now / 86_400_000L
        val profile = currentDash.profile
        val usedAd = !profile.canSpinWheelFree(todayDay)

        if (usedAd && !_wheelState.value.pendingAdSpinUnlocked) {
            if (!profile.canWatchWheelAd(todayDay)) {
                _feedbackMessage.value = "Tous les tours du jour (1 gratuit + 5 pubs) ont été utilisés. Revenez demain !"
                return
            }
            startRewardedAd(purpose = RewardedAdPurpose.WHEEL_SPIN)
            return
        }

        val reward = WorldCatalog.spinWeightedWheel()
        _wheelState.value = _wheelState.value.copy(
            isSpinning = true,
            targetSegment = reward,
            lastRewardWon = null
        )

        viewModelScope.launch {
            delay(2800L) // matches wheel rotation animation duration
            dataSource.claimWheelSpinReward(
                currentProfile = profile,
                reward = reward,
                usedRewardedAd = usedAd,
                todayEpochDay = todayDay,
                nowMs = System.currentTimeMillis()
            ).onSuccess {
                _wheelState.value = _wheelState.value.copy(
                    isSpinning = false,
                    lastRewardWon = reward,
                    pendingAdSpinUnlocked = false
                )
            }.onFailure { err ->
                _wheelState.value = _wheelState.value.copy(isSpinning = false)
                _feedbackMessage.value = err.localizedMessage ?: "Impossible d'enregistrer le gain."
            }
        }
    }

    fun buildOrUpgradeMonument(spec: MonumentSpec) {
        val currentDash = (dashboardState.value as? UiState.Success)?.data ?: return
        val prevSpec = WorldCatalog.previousMonument(spec)
        if (prevSpec != null) {
            val prevTier = currentDash.builtMonuments[prevSpec.id]?.tier?.toInt() ?: 0
            if (prevTier < WorldCatalog.MAX_MONUMENT_TIER) {
                _feedbackMessage.value =
                    "Terminez d'abord « ${prevSpec.name} » (Monde ${prevSpec.worldNumber}, palier $prevTier/3) pour débloquer ce monument."
                return
            }
        }
        val existing = currentDash.builtMonuments[spec.id]
        val currentTier = existing?.tier?.toInt() ?: 0
        if (currentTier >= WorldCatalog.MAX_MONUMENT_TIER) {
            _feedbackMessage.value = "${spec.name} rayonne déjà au niveau maximal !"
            return
        }
        val cost = spec.costForNextTier(currentTier)
        if (currentDash.profile.points < cost) {
            _feedbackMessage.value = "Il vous manque ${cost - currentDash.profile.points} pts pour cet ouvrage."
            return
        }
        val nextBuiltCount = if (existing == null) {
            currentDash.builtMonuments.size + 1
        } else {
            currentDash.builtMonuments.size
        }
        val isCompletingTier3 = (currentTier + 1) >= WorldCatalog.MAX_MONUMENT_TIER
        val diamondsBonus = if (isCompletingTier3) spec.completionDiamonds else 0L

        viewModelScope.launch {
            dataSource.buildOrUpgradeMonument(
                spec = spec,
                existingMonument = existing,
                currentProfile = currentDash.profile,
                newTotalMonumentsCount = nextBuiltCount,
                diamondsBonusOnComplete = diamondsBonus
            ).onSuccess {
                val action = if (existing == null) "construit" else "amélioré"
                val newBonus = spec.bonusForTier(currentTier + 1)
                val diamondMsg = if (diamondsBonus > 0L) " (+$diamondsBonus 💎)" else ""
                _feedbackMessage.value = "${spec.name} $action !$diamondMsg Bonus actif : +$newBonus pts/niveau"
            }.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Impossible de construire ce monument."
            }
        }
    }

    fun claimDailyBonus() {
        val currentDash = (dashboardState.value as? UiState.Success)?.data ?: return
        val todayDay = System.currentTimeMillis() / 86_400_000L
        if (currentDash.profile.lastDailyClaimDay >= todayDay) {
            _feedbackMessage.value = "Vous avez déjà ouvert votre coffre aujourd'hui. Revenez demain !"
            return
        }
        viewModelScope.launch {
            dataSource.claimDailyBonus(currentDash.profile, todayDay)
                .onSuccess {
                    _feedbackMessage.value = "Coffre quotidien ouvert : +250 pts et +1 Indice !"
                }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage ?: "Coffre indisponible pour le moment."
                }
        }
    }

    fun claimChristmasGift() {
        val currentDash = (dashboardState.value as? UiState.Success)?.data ?: return
        val now = System.currentTimeMillis()
        val todayDay = now / 86_400_000L
        if (readChristmasGiftClaimedDay() >= todayDay || _christmasGiftClaimedToday.value) {
            _christmasGiftClaimedToday.value = true
            _feedbackMessage.value = "Cadeau de Noël déjà ouvert aujourd'hui. Revenez demain !"
            return
        }
        viewModelScope.launch {
            dataSource.claimChristmasGift(currentDash.profile, now)
                .onSuccess {
                    writeChristmasGiftClaimedDay(todayDay)
                    _christmasGiftClaimedToday.value = true
                    emitEmoticon("🎄", "Joyeux Noël !", tier = 5, accentHex = 0xFFFFD700, motion = EmoticonMotion.BOUNCE)
                    _feedbackMessage.value = "Cadeau de Noël ouvert : +250 pts, +15 💎, +2 indices, +2 jetons, +2 annulations et +1 vie !"
                }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage ?: "Impossible d'ouvrir le cadeau pour le moment."
                }
        }
    }

    fun purchaseShopItem(
        costPoints: Long = 0L,
        costDiamonds: Long = 0L,
        addLives: Long = 0L,
        addHints: Long = 0L,
        addBonusMoves: Long = 0L,
        unlimitedDurationMs: Long = 0L,
        label: String
    ) {
        val currentDash = (dashboardState.value as? UiState.Success)?.data ?: return
        val now = System.currentTimeMillis()
        if (addLives > 0L && (currentDash.profile.isUnlimitedLivesActive(now) || currentDash.profile.effectiveLives(now) >= UserProfile.MAX_LIVES)) {
            _feedbackMessage.value = "Vos vies sont déjà au maximum !"
            return
        }
        if (costPoints > 0L && currentDash.profile.points < costPoints) {
            _feedbackMessage.value = "Points insuffisants (${currentDash.profile.points} / $costPoints pts)."
            return
        }
        if (costDiamonds > 0L && currentDash.profile.diamonds < costDiamonds) {
            _feedbackMessage.value = "Diamants insuffisants (${currentDash.profile.diamonds} / $costDiamonds 💎)."
            return
        }
        viewModelScope.launch {
            dataSource.purchaseShopItem(
                currentProfile = currentDash.profile,
                costPoints = costPoints,
                costDiamonds = costDiamonds,
                addLives = addLives,
                addHints = addHints,
                addBonusMoves = addBonusMoves,
                unlimitedDurationMs = unlimitedDurationMs,
                nowMs = now
            )
                .onSuccess {
                    _feedbackMessage.value = "$label ajouté à votre atelier !"
                }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage ?: "Achat impossible."
                }
        }
    }

    fun updatePreferences(seniorLargeText: Boolean, hapticsEnabled: Boolean, themeMode: ThemeMode) {
        viewModelScope.launch {
            dataSource.updatePreferences(seniorLargeText, hapticsEnabled, themeMode)
                .onFailure {
                    _feedbackMessage.value = "Impossible d'enregistrer les préférences."
                }
        }
    }

    override fun onCleared() {
        persistActiveSessionImmediate()
        super.onCleared()
        levelLoadJob?.cancel()
        emoticonDismissJob?.cancel()
    }
}
