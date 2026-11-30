package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AtelierDataSource
import com.example.data.model.BuiltMonument
import com.example.data.model.LeaderboardEntry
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

enum class BannerAdTestMode(val label: String) {
    FOLLOW_NETWORK("Automatique (selon connexion)"),
    FORCE_ONLINE("Simuler En Ligne (Bannière active)"),
    FORCE_OFFLINE("Simuler Hors-Ligne (Sans bannière)")
}

enum class RewardedAdPurpose {
    EXTRA_LIFE,
    WHEEL_SPIN,
    HINT_TOKEN,
    BONUS_MOVES_TOKEN
}

data class VictorySummary(
    val levelNumber: Int,
    val isBossLevel: Boolean,
    val stars: Int,
    val movesUsed: Int,
    val basePoints: Long,
    val efficiencyBonus: Long,
    val crystalBonus: Long,
    val monumentPassiveBonus: Long,
    val totalPointsEarned: Long,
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
    val victorySummary: VictorySummary? = null,
    val isOutOfMoves: Boolean = false,
    val hasRecordedLossForAttempt: Boolean = false
) {
    val remainingMoves: Int get() = (maxMovesAllowed - movesUsed).coerceAtLeast(0)
    val poweredSanctuaries: Int get() = PuzzleEngine.countPoweredSanctuaries(cells)
    val poweredCrystals: Int get() = PuzzleEngine.countPoweredCrystals(cells)
}

data class RewardedAdState(
    val isShowing: Boolean = false,
    val secondsRemaining: Int = 10,
    val isRewardReady: Boolean = false,
    val pendingRetryLevel: Int? = null,
    val purpose: RewardedAdPurpose = RewardedAdPurpose.EXTRA_LIFE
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
        get() = builtMonuments.values.sumOf { built ->
            val spec = WorldCatalog.monumentById(built.monumentId)
            (spec?.passiveBonusPerLevel ?: 0L) * built.tier
        }
}

class AtelierViewModel(
    private val dataSource: AtelierDataSource,
    connectivityObserver: ConnectivityObserver,
    private val currentUserId: String,
    private val displayNameHint: String?,
    private val isCloudMode: Boolean = false
) : ViewModel() {

    private companion object {
        const val TAG = "AtelierVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val AD_DURATION_SECONDS = 10
    }

    val isDeviceOnline: StateFlow<Boolean> = connectivityObserver.observeIsOnline()
        .catch { emit(false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), true)

    private val _bannerTestMode = MutableStateFlow(BannerAdTestMode.FOLLOW_NETWORK)
    val bannerTestMode: StateFlow<BannerAdTestMode> = _bannerTestMode.asStateFlow()

    val shouldShowBannerAd: StateFlow<Boolean> = combine(isDeviceOnline, _bannerTestMode) { online, mode ->
        when (mode) {
            BannerAdTestMode.FOLLOW_NETWORK -> online
            BannerAdTestMode.FORCE_ONLINE -> true
            BannerAdTestMode.FORCE_OFFLINE -> false
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), true)

    private val _nowMs = MutableStateFlow(System.currentTimeMillis())
    val nowMs: StateFlow<Long> = _nowMs.asStateFlow()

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
        val progressMap = progressList.associateBy { it.levelNumber.toInt() }
        val monumentMap = monumentsList.associateBy { it.monumentId }
        val leaderboardSnapshot = WorldCatalog.buildLeaderboardSnapshot(
            profile = safeProfile,
            cloudEntries = cloudLeaderboard,
            isCloudMode = isCloudMode
        )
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

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private var adCountdownJob: Job? = null
    private var levelLoadJob: Job? = null
    private var lastSyncedLivesStamp: Long = -1L

    init {
        viewModelScope.launch {
            dataSource.ensureProfileExists(displayNameHint)
                .onFailure { err ->
                    Log.w(TAG, "Profile initialization failed", err)
                }
        }
        // 1-second clock for live 1-hour life recharge timer and unlimited pass countdown
        viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val now = System.currentTimeMillis()
                _nowMs.value = now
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

    fun setBannerTestMode(mode: BannerAdTestMode) {
        _bannerTestMode.value = mode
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
        val now = System.currentTimeMillis()
        val effectiveLives = currentDash.profile.effectiveLives(now)
        if (!currentDash.profile.isUnlimitedLivesActive(now) && effectiveLives <= 0L) {
            _outOfLivesPromptLevel.value = levelNumber
            return false
        }
        levelLoadJob?.cancel()
        levelLoadJob = viewModelScope.launch {
            val level = withContext(Dispatchers.Default) {
                PuzzleEngine.generateLevel(levelNumber)
            }
            _puzzleSession.value = PuzzleSessionState(
                level = level,
                cells = level.initialCells,
                movesUsed = 0,
                maxMovesAllowed = level.maxMoves
            )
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
        val targetLevel = session.level.levelNumber
        levelLoadJob?.cancel()
        levelLoadJob = viewModelScope.launch {
            val freshLevel = withContext(Dispatchers.Default) {
                PuzzleEngine.generateLevel(targetLevel)
            }
            _puzzleSession.value = PuzzleSessionState(
                level = freshLevel,
                cells = freshLevel.initialCells,
                movesUsed = 0,
                maxMovesAllowed = freshLevel.maxMoves
            )
        }
    }

    fun closePuzzleSession() {
        levelLoadJob?.cancel()
        _puzzleSession.value = null
    }

    fun tapTile(index: Int) {
        val session = _puzzleSession.value ?: return
        if (session.victorySummary != null || session.isOutOfMoves) return
        if (session.remainingMoves <= 0) return

        val rotatedCells = PuzzleEngine.rotateTile(session.level.gridSize, session.cells, index) ?: return
        val nextMoves = session.movesUsed + 1
        val updatedUndo = (session.undoStack + listOf(session.cells)).takeLast(3)

        val updatedSession = session.copy(
            cells = rotatedCells,
            movesUsed = nextMoves,
            undoStack = updatedUndo,
            lastHintedIndex = null
        )

        if (PuzzleEngine.isSolved(rotatedCells)) {
            finalizeVictory(updatedSession)
        } else if (nextMoves >= session.maxMovesAllowed) {
            val shouldRecordLoss = !session.hasRecordedLossForAttempt
            _puzzleSession.value = updatedSession.copy(
                isOutOfMoves = true,
                hasRecordedLossForAttempt = true
            )
            val currentDash = (dashboardState.value as? UiState.Success)?.data
            if (currentDash != null && shouldRecordLoss) {
                viewModelScope.launch {
                    dataSource.recordLevelLoss(currentDash.profile, System.currentTimeMillis())
                }
            }
        } else {
            _puzzleSession.value = updatedSession
        }
    }

    fun undoLastMove() {
        val session = _puzzleSession.value ?: return
        if (session.victorySummary != null || session.isOutOfMoves) return
        val prev = session.undoStack.lastOrNull() ?: return
        _puzzleSession.value = session.copy(
            cells = prev,
            movesUsed = (session.movesUsed - 1).coerceAtLeast(0),
            undoStack = session.undoStack.dropLast(1)
        )
    }

    fun useHint() {
        val session = _puzzleSession.value ?: return
        if (session.victorySummary != null || session.isOutOfMoves) return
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
                        lastHintedIndex = hintedIdx
                    )
                    if (PuzzleEngine.isSolved(newCells)) {
                        finalizeVictory(updated)
                    } else {
                        _puzzleSession.value = updated
                    }
                }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage ?: "Impossible d'utiliser l'indice"
                }
        }
    }

    fun useBonusMove() {
        val session = _puzzleSession.value ?: return
        if (session.victorySummary != null) return
        val currentDash = (dashboardState.value as? UiState.Success)?.data ?: return
        if (currentDash.profile.bonusMoves <= 0L) {
            _outOfBonusMovesPrompt.value = true
            return
        }
        viewModelScope.launch {
            dataSource.consumeBonusMoveToken(currentDash.profile.bonusMoves)
                .onSuccess {
                    _puzzleSession.value = session.copy(
                        maxMovesAllowed = session.maxMovesAllowed + 4,
                        isOutOfMoves = false,
                        hasRecordedLossForAttempt = false
                    )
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
        val totalEarned = level.baseRewardPoints + efficiencyBonus + crystalBonus + passiveBonus

        val summary = VictorySummary(
            levelNumber = level.levelNumber,
            isBossLevel = level.isBossLevel,
            stars = stars,
            movesUsed = session.movesUsed,
            basePoints = level.baseRewardPoints,
            efficiencyBonus = efficiencyBonus,
            crystalBonus = crystalBonus,
            monumentPassiveBonus = passiveBonus,
            totalPointsEarned = totalEarned,
            crystalsLit = crystalsLit,
            totalCrystals = level.crystalCount
        )
        _puzzleSession.value = session.copy(victorySummary = summary)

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
                    newTotalStars = totalStars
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
        _outOfLivesPromptLevel.value = null
        adCountdownJob?.cancel()
        _rewardedAdState.value = RewardedAdState(
            isShowing = true,
            secondsRemaining = AD_DURATION_SECONDS,
            isRewardReady = false,
            pendingRetryLevel = pendingRetryLevel,
            purpose = purpose
        )
        adCountdownJob = viewModelScope.launch {
            for (sec in (AD_DURATION_SECONDS - 1) downTo 0) {
                delay(1000L)
                _rewardedAdState.value = _rewardedAdState.value.copy(
                    secondsRemaining = sec,
                    isRewardReady = sec == 0
                )
            }
        }
    }

    fun claimRewardedAdReward() {
        val adState = _rewardedAdState.value
        if (!adState.isRewardReady) return
        val currentDash = (dashboardState.value as? UiState.Success)?.data ?: return
        val pendingLevel = adState.pendingRetryLevel
        val purpose = adState.purpose
        adCountdownJob?.cancel()
        _rewardedAdState.value = RewardedAdState(isShowing = false)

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
                    }
                    .onFailure {
                        _feedbackMessage.value = it.localizedMessage ?: "Erreur lors de l'attribution du jeton."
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
                        _puzzleSession.value = PuzzleSessionState(
                            level = freshLevel,
                            cells = freshLevel.initialCells,
                            movesUsed = 0,
                            maxMovesAllowed = freshLevel.maxMoves
                        )
                    }
                }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage ?: "Erreur lors de l'attribution de la vie."
                }
        }
    }

    fun cancelRewardedAd() {
        adCountdownJob?.cancel()
        _rewardedAdState.value = RewardedAdState(isShowing = false)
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

    fun activateTestUnlimitedPass(durationMs: Long, label: String) {
        val expiresAt = System.currentTimeMillis() + durationMs
        viewModelScope.launch {
            dataSource.activateUnlimitedLivesPass(expiresAt)
                .onSuccess {
                    _feedbackMessage.value = "$label activé !"
                }
                .onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Impossible d'activer le pass."
                }
        }
    }

    fun buildOrUpgradeMonument(spec: MonumentSpec) {
        val currentDash = (dashboardState.value as? UiState.Success)?.data ?: return
        val existing = currentDash.builtMonuments[spec.id]
        val currentTier = existing?.tier?.toInt() ?: 0
        if (currentTier >= 3) {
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

        viewModelScope.launch {
            dataSource.buildOrUpgradeMonument(
                spec = spec,
                existingMonument = existing,
                currentProfile = currentDash.profile,
                newTotalMonumentsCount = nextBuiltCount
            ).onSuccess {
                val action = if (existing == null) "construit" else "amélioré"
                _feedbackMessage.value = "${spec.name} $action ! (+${spec.passiveBonusPerLevel} pts/niveau)"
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

    fun purchaseShopItem(cost: Long, addLives: Long = 0L, addHints: Long = 0L, addBonusMoves: Long = 0L, label: String) {
        val currentDash = (dashboardState.value as? UiState.Success)?.data ?: return
        val now = System.currentTimeMillis()
        if (addLives > 0L && (currentDash.profile.isUnlimitedLivesActive(now) || currentDash.profile.effectiveLives(now) >= UserProfile.MAX_LIVES)) {
            _feedbackMessage.value = "Vos vies sont déjà au maximum !"
            return
        }
        if (currentDash.profile.points < cost) {
            _feedbackMessage.value = "Points insuffisants (${currentDash.profile.points} / $cost pts)."
            return
        }
        viewModelScope.launch {
            dataSource.purchaseShopItem(currentDash.profile, cost, addLives, addHints, addBonusMoves, now)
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
        super.onCleared()
        adCountdownJob?.cancel()
        levelLoadJob?.cancel()
    }
}
