package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.data.AtelierDataSource
import com.example.data.model.BuiltMonument
import com.example.data.model.LeaderboardEntry
import com.example.data.model.LevelProgress
import com.example.data.model.MonumentSpec
import com.example.data.model.ThemeMode
import com.example.data.model.UserProfile
import com.example.data.model.WheelRewardSpec
import com.example.data.model.WorldCatalog
import com.example.nexus.NexusAccountManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

class LocalGameRepository(
    context: Context,
    private val accountId: String = NexusAccountManager.GUEST_SESSION_ID,
    private val realLeaderboardStore: RealLeaderboardStore = RealLeaderboardStore(context)
) : AtelierDataSource {

    private val prefsName: String = NexusAccountManager.sanitizeAccountPrefsName(accountId)
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private val pendingUndoSyncKey: String = "has_pending_undo_sync_v1"
    private val mutex = Mutex()

    private val isVisitorMode: Boolean = accountId == NexusAccountManager.GUEST_SESSION_ID
    private val _profile = MutableStateFlow<UserProfile?>(loadProfile())
    private val _levels = MutableStateFlow<List<LevelProgress>>(loadLevels())
    private val _monuments = MutableStateFlow<List<BuiltMonument>>(loadMonuments())

    init {
        if (isVisitorMode) {
            realLeaderboardStore.removeEntry(NexusAccountManager.GUEST_SESSION_ID)
        } else {
            _profile.value?.let { existing ->
                realLeaderboardStore.upsertFromProfile(existing)
            }
        }
    }

    private fun syncLeaderboardIfEligible(profile: UserProfile) {
        if (isVisitorMode) {
            realLeaderboardStore.removeEntry(NexusAccountManager.GUEST_SESSION_ID)
        } else {
            realLeaderboardStore.upsertFromProfile(profile)
        }
    }

    override fun observeProfile(): Flow<UserProfile?> = _profile.asStateFlow()
    override fun observeLevelProgress(): Flow<List<LevelProgress>> = _levels.asStateFlow()
    override fun observeBuiltMonuments(): Flow<List<BuiltMonument>> = _monuments.asStateFlow()
    override fun observeLeaderboard(): Flow<List<LeaderboardEntry>> = realLeaderboardStore.entries

    override suspend fun ensureProfileExists(displayNameHint: String?): Result<Unit> = mutex.withLock {
        val current = _profile.value
        if (current == null) {
            val safeName = displayNameHint?.trim()?.takeIf { it.isNotBlank() }
                ?: if (isVisitorMode) "Visiteur" else "Architecte"
            val initial = UserProfile(
                id = accountId,
                userId = accountId,
                displayName = safeName,
                hasRegisteredPseudo = true,
                points = 250L,
                totalPointsEarned = 250L,
                lives = UserProfile.MAX_LIVES,
                lastLifeUpdateMs = 0L,
                unlimitedLivesUntilMs = 0L,
                hints = 3L,
                bonusMoves = 2L,
                undos = UserProfile.DEFAULT_INITIAL_UNDOS,
                highestUnlockedLevel = 1L
            )
            saveProfile(initial)
            _profile.value = initial
            syncLeaderboardIfEligible(initial)
        } else {
            syncLeaderboardIfEligible(current)
        }
        Result.success(Unit)
    }

    override suspend fun registerDisplayName(displayName: String): Result<Unit> = mutex.withLock {
        val clean = displayName.trim().take(40)
        if (clean.length < 2) {
            return@withLock Result.failure(IllegalArgumentException("Veuillez saisir au moins 2 caractères."))
        }
        val base = _profile.value ?: UserProfile(id = accountId, userId = accountId)
        val updated = base.copy(
            id = accountId,
            userId = accountId,
            displayName = clean,
            hasRegisteredPseudo = true
        )
        saveProfile(updated)
        _profile.value = updated
        syncLeaderboardIfEligible(updated)
        Result.success(Unit)
    }

    override suspend fun syncRechargedLives(newLives: Long, newLastUpdateMs: Long): Result<Unit> = mutex.withLock {
        val base = _profile.value ?: return@withLock Result.success(Unit)
        val clampedLives = newLives.coerceIn(0L, UserProfile.MAX_LIVES)
        val updated = base.copy(
            lives = clampedLives,
            lastLifeUpdateMs = if (clampedLives >= UserProfile.MAX_LIVES) 0L else newLastUpdateMs
        )
        saveProfile(updated)
        _profile.value = updated
        Result.success(Unit)
    }

    override suspend fun recordLevelCompletion(
        levelNumber: Int,
        worldNumber: Int,
        starsEarned: Int,
        scoreEarned: Long,
        movesUsed: Int,
        existingProgress: LevelProgress?,
        currentProfile: UserProfile,
        allLevelsCompletedCount: Int,
        newTotalStars: Int,
        diamondsEarned: Long,
        bestComboInRun: Int,
        isFantasticLevel: Boolean
    ): Result<Unit> = mutex.withLock {
        val currentList = _levels.value.toMutableList()
        val idx = currentList.indexOfFirst { it.levelNumber.toInt() == levelNumber }
        val clampedStars = starsEarned.coerceIn(1, 3).toLong()
        val safeMoves = movesUsed.coerceIn(0, 2000).toLong()

        val updatedLevel = if (existingProgress == null) {
            LevelProgress(
                id = "level_$levelNumber",
                userId = accountId,
                levelNumber = levelNumber.toLong(),
                worldNumber = worldNumber.toLong(),
                stars = clampedStars,
                bestScore = scoreEarned,
                bestMovesUsed = safeMoves,
                completed = true
            )
        } else {
            existingProgress.copy(
                stars = maxOf(existingProgress.stars, clampedStars),
                bestScore = maxOf(existingProgress.bestScore, scoreEarned),
                bestMovesUsed = if (existingProgress.bestMovesUsed == 0L) safeMoves else minOf(existingProgress.bestMovesUsed, safeMoves),
                completed = true
            )
        }
        if (idx >= 0) currentList[idx] = updatedLevel else currentList.add(updatedLevel)
        saveLevels(currentList)
        _levels.value = currentList

        val base = _profile.value ?: currentProfile
        val nextUnlocked = maxOf(
            base.highestUnlockedLevel,
            (levelNumber + 1).coerceAtMost(WorldCatalog.TOTAL_LEVELS).toLong()
        )
        val newDiamonds = (base.diamonds + diamondsEarned.coerceAtLeast(0L)).coerceAtMost(100_000_000L)
        val newComboBest = maxOf(base.bestComboStreak, bestComboInRun.toLong()).coerceAtMost(1_000_000L)
        val newFantasticCompleted = if (isFantasticLevel && existingProgress?.completed != true) {
            (base.fantasticLevelsCompleted + 1L).coerceAtMost(10_000L)
        } else {
            base.fantasticLevelsCompleted
        }
        val updatedProfile = base.copy(
            id = accountId,
            userId = accountId,
            points = (base.points + scoreEarned).coerceAtMost(1_000_000_000L),
            totalPointsEarned = (base.totalPointsEarned + scoreEarned).coerceAtMost(1_000_000_000L),
            highestUnlockedLevel = nextUnlocked,
            levelsCompletedCount = allLevelsCompletedCount.coerceIn(0, WorldCatalog.TOTAL_LEVELS).toLong(),
            gamesWonCount = (base.gamesWonCount + 1L).coerceAtMost(100_000_000L),
            totalStars = newTotalStars.coerceIn(0, WorldCatalog.TOTAL_MAX_STARS).toLong(),
            diamonds = newDiamonds,
            bestComboStreak = newComboBest,
            fantasticLevelsCompleted = newFantasticCompleted
        )
        saveProfile(updatedProfile)
        _profile.value = updatedProfile
        syncLeaderboardIfEligible(updatedProfile)
        Result.success(Unit)
    }

    override suspend fun recordLevelLoss(currentProfile: UserProfile, nowMs: Long): Result<Unit> = mutex.withLock {
        val base = _profile.value ?: currentProfile
        val nextLost = (base.gamesLostCount + 1L).coerceAtMost(100_000_000L)
        if (base.isUnlimitedLivesActive(nowMs)) {
            val updated = base.copy(gamesLostCount = nextLost)
            saveProfile(updated)
            _profile.value = updated
            syncLeaderboardIfEligible(updated)
            return@withLock Result.success(Unit)
        }
        val effective = base.effectiveLives(nowMs)
        val nextLives = (effective - 1L).coerceIn(0L, UserProfile.MAX_LIVES)
        val nextTimestamp = when {
            nextLives >= UserProfile.MAX_LIVES -> 0L
            base.lastLifeUpdateMs <= 0L -> nowMs
            effective > base.lives -> {
                val gained = effective - base.lives
                base.lastLifeUpdateMs + gained * UserProfile.LIFE_RECHARGE_INTERVAL_MS
            }
            else -> base.lastLifeUpdateMs
        }
        val updated = base.copy(
            lives = nextLives,
            lastLifeUpdateMs = nextTimestamp,
            gamesLostCount = nextLost
        )
        saveProfile(updated)
        _profile.value = updated
        syncLeaderboardIfEligible(updated)
        Result.success(Unit)
    }

    fun getCachedProfileSnapshot(): UserProfile? = _profile.value

    fun getCachedLevelsSnapshot(): List<LevelProgress> = _levels.value

    fun getCachedMonumentsSnapshot(): List<BuiltMonument> = _monuments.value

    fun hasPendingUndoSync(): Boolean = prefs.getBoolean(pendingUndoSyncKey, false)

    fun markPendingUndoSync() {
        prefs.edit().putBoolean(pendingUndoSyncKey, true).commit()
    }

    fun clearPendingUndoSync() {
        prefs.edit().putBoolean(pendingUndoSyncKey, false).commit()
    }

    suspend fun mirrorCloudProfile(profile: UserProfile) = mutex.withLock {
        val normalized = profile.copy(id = accountId, userId = accountId)
        saveProfile(normalized)
        _profile.value = normalized
        syncLeaderboardIfEligible(normalized)
    }

    suspend fun mirrorCloudLevels(levels: List<LevelProgress>) = mutex.withLock {
        saveLevels(levels)
        _levels.value = levels
    }

    suspend fun mirrorCloudMonuments(monuments: List<BuiltMonument>) = mutex.withLock {
        saveMonuments(monuments)
        _monuments.value = monuments
    }

    override suspend fun grantRewardedAdLife(currentProfile: UserProfile, nowMs: Long): Result<Unit> = mutex.withLock {
        val base = _profile.value ?: currentProfile
        val effective = base.effectiveLives(nowMs)
        val nextLives = (effective + 1L).coerceIn(0L, UserProfile.MAX_LIVES)
        val updated = base.copy(
            lives = nextLives,
            lastLifeUpdateMs = if (nextLives >= UserProfile.MAX_LIVES) 0L else if (base.lastLifeUpdateMs > 0L) base.lastLifeUpdateMs else nowMs,
            adsWatchedCount = (base.adsWatchedCount + 1L).coerceAtMost(10_000_000L)
        )
        saveProfile(updated)
        _profile.value = updated
        Result.success(Unit)
    }

    override suspend fun grantRewardedAdHint(currentProfile: UserProfile): Result<Unit> = mutex.withLock {
        val base = _profile.value ?: currentProfile
        val updated = base.copy(
            hints = (base.hints + 1L).coerceAtMost(99999L),
            adsWatchedCount = (base.adsWatchedCount + 1L).coerceAtMost(10_000_000L)
        )
        saveProfile(updated)
        _profile.value = updated
        Result.success(Unit)
    }

    override suspend fun grantRewardedAdBonusMoves(currentProfile: UserProfile): Result<Unit> = mutex.withLock {
        val base = _profile.value ?: currentProfile
        val updated = base.copy(
            bonusMoves = (base.bonusMoves + 1L).coerceAtMost(99999L),
            adsWatchedCount = (base.adsWatchedCount + 1L).coerceAtMost(10_000_000L)
        )
        saveProfile(updated)
        _profile.value = updated
        Result.success(Unit)
    }

    override suspend fun grantRewardedAdUndos(
        currentProfile: UserProfile,
        count: Long,
        adsWatchedDelta: Long
    ): Result<Unit> = mutex.withLock {
        grantRewardedAdUndosAndGetProfileLocked(currentProfile, count, adsWatchedDelta)
        Result.success(Unit)
    }

    suspend fun grantRewardedAdUndosAndGetProfile(
        currentProfile: UserProfile,
        count: Long,
        adsWatchedDelta: Long
    ): UserProfile = mutex.withLock {
        grantRewardedAdUndosAndGetProfileLocked(currentProfile, count, adsWatchedDelta)
    }

    private fun grantRewardedAdUndosAndGetProfileLocked(
        currentProfile: UserProfile,
        count: Long,
        adsWatchedDelta: Long
    ): UserProfile {
        val base = _profile.value ?: currentProfile
        val updated = base.copy(
            undos = (base.undos + count.coerceAtLeast(1L)).coerceAtMost(99999L),
            adsWatchedCount = (base.adsWatchedCount + adsWatchedDelta.coerceAtLeast(1L)).coerceAtMost(10_000_000L)
        )
        prefs.edit().putBoolean(pendingUndoSyncKey, true).commit()
        saveProfile(updated)
        _profile.value = updated
        return updated
    }

    override suspend fun activateUnlimitedLivesPass(expiresAtMs: Long): Result<Unit> = mutex.withLock {
        val base = _profile.value ?: UserProfile(id = accountId, userId = accountId)
        val updated = base.copy(
            lives = UserProfile.MAX_LIVES,
            lastLifeUpdateMs = 0L,
            unlimitedLivesUntilMs = expiresAtMs
        )
        saveProfile(updated)
        _profile.value = updated
        Result.success(Unit)
    }

    override suspend fun consumeHintToken(currentHints: Long): Result<Unit> = mutex.withLock {
        val base = _profile.value ?: return@withLock Result.success(Unit)
        val updated = base.copy(hints = (base.hints - 1L).coerceAtLeast(0L))
        saveProfile(updated)
        _profile.value = updated
        Result.success(Unit)
    }

    override suspend fun consumeBonusMoveToken(currentMoves: Long): Result<Unit> = mutex.withLock {
        val base = _profile.value ?: return@withLock Result.success(Unit)
        val updated = base.copy(bonusMoves = (base.bonusMoves - 1L).coerceAtLeast(0L))
        saveProfile(updated)
        _profile.value = updated
        Result.success(Unit)
    }

    override suspend fun consumeUndoToken(currentUndos: Long): Result<Unit> = mutex.withLock {
        val updated = consumeUndoTokenAndGetProfileLocked(currentUndos)
            ?: return@withLock Result.failure(IllegalStateException("Plus d'annulations disponibles."))
        _profile.value = updated
        Result.success(Unit)
    }

    suspend fun consumeUndoTokenAndGetProfile(fallbackUndos: Long): UserProfile? = mutex.withLock {
        consumeUndoTokenAndGetProfileLocked(fallbackUndos)
    }

    private fun consumeUndoTokenAndGetProfileLocked(fallbackUndos: Long): UserProfile? {
        val base = _profile.value ?: UserProfile(
            id = accountId,
            userId = accountId,
            undos = fallbackUndos.coerceAtLeast(0L)
        )
        if (base.undos <= 0L) return null
        val updated = base.copy(undos = (base.undos - 1L).coerceAtLeast(0L))
        prefs.edit().putBoolean(pendingUndoSyncKey, true).commit()
        saveProfile(updated)
        _profile.value = updated
        return updated
    }

    override suspend fun buildOrUpgradeMonument(
        spec: MonumentSpec,
        existingMonument: BuiltMonument?,
        currentProfile: UserProfile,
        newTotalMonumentsCount: Int,
        diamondsBonusOnComplete: Long
    ): Result<Unit> = mutex.withLock {
        val base = _profile.value ?: currentProfile
        val currentList = _monuments.value.toMutableList()
        val prevSpec = WorldCatalog.previousMonument(spec)
        if (prevSpec != null) {
            val prevTier = currentList.firstOrNull { it.monumentId == prevSpec.id }?.tier ?: 0L
            if (prevTier < WorldCatalog.MAX_MONUMENT_TIER.toLong()) {
                return@withLock Result.failure(
                    IllegalStateException("Terminez d'abord « ${prevSpec.name} » au niveau maximal.")
                )
            }
        }
        val currentTier = existingMonument?.tier?.toInt() ?: 0
        if (currentTier >= WorldCatalog.MAX_MONUMENT_TIER) {
            return@withLock Result.failure(IllegalStateException("Ce monument est déjà au niveau maximal."))
        }
        val cost = spec.costForNextTier(currentTier)
        if (base.points < cost) {
            return@withLock Result.failure(IllegalStateException("Points insuffisants pour construire ce monument."))
        }
        val idx = currentList.indexOfFirst { it.monumentId == spec.id }
        val nextTier = (currentTier + 1).coerceIn(1, 3).toLong()
        val updatedMonument = if (existingMonument == null) {
            BuiltMonument(
                id = spec.id,
                userId = accountId,
                monumentId = spec.id,
                worldNumber = spec.worldNumber.toLong(),
                tier = nextTier,
                pointsInvested = cost
            )
        } else {
            existingMonument.copy(
                tier = nextTier,
                pointsInvested = existingMonument.pointsInvested + cost
            )
        }
        if (idx >= 0) currentList[idx] = updatedMonument else currentList.add(updatedMonument)
        saveMonuments(currentList)
        _monuments.value = currentList

        val bonusDiamonds = if (nextTier.toInt() >= WorldCatalog.MAX_MONUMENT_TIER) {
            diamondsBonusOnComplete.coerceAtLeast(0L)
        } else 0L

        val updatedProfile = base.copy(
            points = (base.points - cost).coerceAtLeast(0L),
            monumentsBuiltCount = newTotalMonumentsCount.coerceIn(0, 5000).toLong(),
            diamonds = (base.diamonds + bonusDiamonds).coerceAtMost(100_000_000L)
        )
        saveProfile(updatedProfile)
        _profile.value = updatedProfile
        Result.success(Unit)
    }

    override suspend fun claimDailyBonus(currentProfile: UserProfile, todayEpochDay: Long): Result<Unit> = mutex.withLock {
        val base = _profile.value ?: currentProfile
        if (base.lastDailyClaimDay >= todayEpochDay) {
            return@withLock Result.failure(IllegalStateException("Coffre quotidien déjà récupéré aujourd'hui."))
        }
        val updated = base.copy(
            id = accountId,
            userId = accountId,
            points = (base.points + 250L).coerceAtMost(1_000_000_000L),
            totalPointsEarned = (base.totalPointsEarned + 250L).coerceAtMost(1_000_000_000L),
            hints = (base.hints + 1L).coerceAtMost(99999L),
            dailyBonusCount = (base.dailyBonusCount + 1L).coerceAtMost(1_000_000L),
            lastDailyClaimDay = todayEpochDay
        )
        saveProfile(updated)
        _profile.value = updated
        syncLeaderboardIfEligible(updated)
        Result.success(Unit)
    }

    override suspend fun claimChristmasGift(currentProfile: UserProfile, nowMs: Long): Result<Unit> = mutex.withLock {
        val base = _profile.value ?: currentProfile
        val effectiveLives = base.effectiveLives(nowMs)
        val nextLives = (effectiveLives + 1L).coerceIn(0L, UserProfile.MAX_LIVES)
        val updated = base.copy(
            id = accountId,
            userId = accountId,
            points = (base.points + 250L).coerceAtMost(1_000_000_000L),
            totalPointsEarned = (base.totalPointsEarned + 250L).coerceAtMost(1_000_000_000L),
            diamonds = (base.diamonds + 15L).coerceAtMost(100_000_000L),
            hints = (base.hints + 2L).coerceAtMost(99999L),
            bonusMoves = (base.bonusMoves + 2L).coerceAtMost(99999L),
            undos = (base.undos + 2L).coerceAtMost(99999L),
            lives = nextLives,
            lastLifeUpdateMs = if (nextLives >= UserProfile.MAX_LIVES) 0L else base.lastLifeUpdateMs
        )
        saveProfile(updated)
        _profile.value = updated
        syncLeaderboardIfEligible(updated)
        Result.success(Unit)
    }

    override suspend fun claimWheelSpinReward(
        currentProfile: UserProfile,
        reward: WheelRewardSpec,
        usedRewardedAd: Boolean,
        todayEpochDay: Long,
        nowMs: Long
    ): Result<Unit> = mutex.withLock {
        val base = _profile.value ?: currentProfile
        val currentAdsToday = base.wheelAdsUsedToday(todayEpochDay)
        if (!usedRewardedAd && !base.canSpinWheelFree(todayEpochDay)) {
            return@withLock Result.failure(IllegalStateException("Tour gratuit déjà utilisé aujourd'hui."))
        }
        if (usedRewardedAd && currentAdsToday >= UserProfile.MAX_WHEEL_ADS_PER_DAY) {
            return@withLock Result.failure(IllegalStateException("Limite de 5 tours publicitaires atteinte pour aujourd'hui."))
        }

        val effectiveLives = base.effectiveLives(nowMs)
        val nextLives = (effectiveLives + reward.addLives).coerceIn(0L, UserProfile.MAX_LIVES)
        val updated = base.copy(
            id = accountId,
            userId = accountId,
            points = (base.points + reward.addPoints).coerceAtMost(1_000_000_000L),
            totalPointsEarned = (base.totalPointsEarned + reward.addPoints).coerceAtMost(1_000_000_000L),
            lives = nextLives,
            lastLifeUpdateMs = if (nextLives >= UserProfile.MAX_LIVES) 0L else base.lastLifeUpdateMs,
            hints = (base.hints + reward.addHints).coerceAtMost(99999L),
            bonusMoves = (base.bonusMoves + reward.addBonusMoves).coerceAtMost(99999L),
            adsWatchedCount = base.adsWatchedCount + if (usedRewardedAd) 1L else 0L,
            wheelLastDay = todayEpochDay,
            wheelFreeUsedDay = if (!usedRewardedAd) todayEpochDay else base.wheelFreeUsedDay,
            wheelExtraAdsToday = if (usedRewardedAd) (currentAdsToday + 1).toLong() else currentAdsToday.toLong()
        )
        saveProfile(updated)
        _profile.value = updated
        if (reward.addPoints > 0L) {
            syncLeaderboardIfEligible(updated)
        }
        Result.success(Unit)
    }

    override suspend fun purchaseShopItem(
        currentProfile: UserProfile,
        costPoints: Long,
        costDiamonds: Long,
        addLives: Long,
        addHints: Long,
        addBonusMoves: Long,
        unlimitedDurationMs: Long,
        nowMs: Long
    ): Result<Unit> = mutex.withLock {
        val base = _profile.value ?: currentProfile
        if (costPoints > 0L && base.points < costPoints) {
            return@withLock Result.failure(IllegalStateException("Points insuffisants."))
        }
        if (costDiamonds > 0L && base.diamonds < costDiamonds) {
            return@withLock Result.failure(IllegalStateException("Diamants insuffisants."))
        }
        val effectiveLives = base.effectiveLives(nowMs)
        val nextLives = if (unlimitedDurationMs > 0L) {
            UserProfile.MAX_LIVES
        } else {
            (effectiveLives + addLives).coerceIn(0L, UserProfile.MAX_LIVES)
        }
        val nextUnlimitedUntil = if (unlimitedDurationMs > 0L) {
            maxOf(nowMs, base.unlimitedLivesUntilMs) + unlimitedDurationMs
        } else {
            base.unlimitedLivesUntilMs
        }
        val updated = base.copy(
            points = (base.points - costPoints.coerceAtLeast(0L)).coerceAtLeast(0L),
            diamonds = (base.diamonds - costDiamonds.coerceAtLeast(0L)).coerceAtLeast(0L),
            lives = nextLives,
            lastLifeUpdateMs = if (nextLives >= UserProfile.MAX_LIVES) 0L else base.lastLifeUpdateMs,
            unlimitedLivesUntilMs = nextUnlimitedUntil,
            hints = (base.hints + addHints).coerceIn(0L, 99999L),
            bonusMoves = (base.bonusMoves + addBonusMoves).coerceIn(0L, 99999L)
        )
        saveProfile(updated)
        _profile.value = updated
        Result.success(Unit)
    }

    override suspend fun recordDailyOnlineStreak(
        currentProfile: UserProfile,
        todayEpochDay: Long
    ): Result<Long> = mutex.withLock {
        val base = _profile.value ?: currentProfile
        if (base.lastLoginStreakDay >= todayEpochDay) {
            return@withLock Result.success(0L)
        }
        val isConsecutive = (todayEpochDay - base.lastLoginStreakDay) == 1L
        val nextStreak = if (isConsecutive) {
            (base.loginStreakDays + 1L).coerceAtMost(100_000L)
        } else {
            1L
        }
        val completedWeek = nextStreak >= 7L && (nextStreak % 7L == 0L) && base.weeklyStreakRewardDay < todayEpochDay
        val diamondsReward = if (completedWeek) UserProfile.WEEKLY_STREAK_BONUS_DIAMONDS else 0L
        val updated = base.copy(
            loginStreakDays = nextStreak,
            lastLoginStreakDay = todayEpochDay,
            weeklyStreakRewardDay = if (completedWeek) todayEpochDay else base.weeklyStreakRewardDay,
            diamonds = (base.diamonds + diamondsReward).coerceAtMost(100_000_000L)
        )
        saveProfile(updated)
        _profile.value = updated
        Result.success(diamondsReward)
    }

    override suspend fun claimDailyChallenge(
        currentProfile: UserProfile,
        challengeId: String,
        rewardDiamonds: Long,
        todayEpochDay: Long
    ): Result<Unit> = mutex.withLock {
        val base = _profile.value ?: currentProfile
        val existingSet = base.resolvedClaimedChallengeIds(todayEpochDay)
        if (challengeId in existingSet) {
            return@withLock Result.failure(IllegalStateException("Défi déjà réclamé aujourd'hui."))
        }
        val updatedSet = (existingSet + challengeId).joinToString(",").take(230)
        val updated = base.copy(
            diamonds = (base.diamonds + rewardDiamonds.coerceAtLeast(0L)).coerceAtMost(100_000_000L),
            dailyChallengeDay = todayEpochDay,
            claimedChallengeIds = updatedSet,
            dailyChallengesCompletedToday = ((existingSet.size + 1).coerceAtMost(20)).toLong()
        )
        saveProfile(updated)
        _profile.value = updated
        Result.success(Unit)
    }

    override suspend fun updatePreferences(
        seniorLargeText: Boolean,
        hapticsEnabled: Boolean,
        themeMode: ThemeMode
    ): Result<Unit> = mutex.withLock {
        val base = _profile.value ?: UserProfile(id = accountId, userId = accountId)
        val updated = base.copy(
            seniorLargeText = seniorLargeText,
            hapticsEnabled = hapticsEnabled,
            themeMode = themeMode.name
        )
        saveProfile(updated)
        _profile.value = updated
        Result.success(Unit)
    }

    private fun saveProfile(profile: UserProfile) {
        val obj = JSONObject().apply {
            put("displayName", profile.displayName)
            put("hasRegisteredPseudo", profile.hasRegisteredPseudo)
            put("points", profile.points)
            put("totalPointsEarned", profile.totalPointsEarned)
            put("lives", profile.lives)
            put("lastLifeUpdateMs", profile.lastLifeUpdateMs)
            put("unlimitedLivesUntilMs", profile.unlimitedLivesUntilMs)
            put("hints", profile.hints)
            put("bonusMoves", profile.bonusMoves)
            put("undos", profile.undos)
            put("highestUnlockedLevel", profile.highestUnlockedLevel)
            put("levelsCompletedCount", profile.levelsCompletedCount)
            put("gamesWonCount", profile.gamesWonCount)
            put("gamesLostCount", profile.gamesLostCount)
            put("totalStars", profile.totalStars)
            put("monumentsBuiltCount", profile.monumentsBuiltCount)
            put("adsWatchedCount", profile.adsWatchedCount)
            put("dailyBonusCount", profile.dailyBonusCount)
            put("lastDailyClaimDay", profile.lastDailyClaimDay)
            put("wheelLastDay", profile.wheelLastDay)
            put("wheelFreeUsedDay", profile.wheelFreeUsedDay)
            put("wheelExtraAdsToday", profile.wheelExtraAdsToday)
            put("seniorLargeText", profile.seniorLargeText)
            put("hapticsEnabled", profile.hapticsEnabled)
            put("themeMode", profile.themeMode)
            put("diamonds", profile.diamonds)
            put("loginStreakDays", profile.loginStreakDays)
            put("lastLoginStreakDay", profile.lastLoginStreakDay)
            put("weeklyStreakRewardDay", profile.weeklyStreakRewardDay)
            put("bestComboStreak", profile.bestComboStreak)
            put("fantasticLevelsCompleted", profile.fantasticLevelsCompleted)
            put("dailyChallengesCompletedToday", profile.dailyChallengesCompletedToday)
            put("dailyChallengeDay", profile.dailyChallengeDay)
            put("claimedChallengeIds", profile.claimedChallengeIds)
        }
        prefs.edit().putString("profile_json", obj.toString()).commit()
    }

    private fun loadProfile(): UserProfile? {
        val raw = prefs.getString("profile_json", null) ?: return null
        return try {
            val obj = JSONObject(raw)
            val storedTheme = obj.optString("themeMode", ThemeMode.DARK.name)
            val migratedDark = prefs.getBoolean("default_dark_theme_v1", false)
            val resolvedStoredTheme = if (!migratedDark && storedTheme == ThemeMode.AUTO.name) {
                obj.put("themeMode", ThemeMode.DARK.name)
                prefs.edit()
                    .putString("profile_json", obj.toString())
                    .putBoolean("default_dark_theme_v1", true)
                    .apply()
                ThemeMode.DARK.name
            } else {
                if (!migratedDark) {
                    prefs.edit().putBoolean("default_dark_theme_v1", true).apply()
                }
                storedTheme
            }
            val completedCount = obj.optLong("levelsCompletedCount", 0L)
            val storedWins = if (obj.has("gamesWonCount")) {
                obj.optLong("gamesWonCount", 0L).coerceAtLeast(0L)
            } else {
                completedCount.coerceAtLeast(0L)
            }
            val storedLosses = obj.optLong("gamesLostCount", 0L).coerceAtLeast(0L)
            UserProfile(
                id = accountId,
                userId = accountId,
                displayName = obj.optString("displayName", "Architecte"),
                hasRegisteredPseudo = obj.optBoolean("hasRegisteredPseudo", false),
                points = obj.optLong("points", 250L),
                totalPointsEarned = obj.optLong("totalPointsEarned", 250L),
                lives = obj.optLong("lives", 5L),
                lastLifeUpdateMs = obj.optLong("lastLifeUpdateMs", 0L),
                unlimitedLivesUntilMs = obj.optLong("unlimitedLivesUntilMs", 0L),
                hints = obj.optLong("hints", 3L),
                bonusMoves = obj.optLong("bonusMoves", 2L),
                undos = obj.optLong("undos", UserProfile.DEFAULT_INITIAL_UNDOS),
                highestUnlockedLevel = obj.optLong("highestUnlockedLevel", 1L),
                levelsCompletedCount = completedCount,
                gamesWonCount = storedWins,
                gamesLostCount = storedLosses,
                totalStars = obj.optLong("totalStars", 0L),
                monumentsBuiltCount = obj.optLong("monumentsBuiltCount", 0L),
                adsWatchedCount = obj.optLong("adsWatchedCount", 0L),
                dailyBonusCount = obj.optLong("dailyBonusCount", 0L),
                lastDailyClaimDay = obj.optLong("lastDailyClaimDay", 0L),
                wheelLastDay = obj.optLong("wheelLastDay", 0L),
                wheelFreeUsedDay = obj.optLong("wheelFreeUsedDay", 0L),
                wheelExtraAdsToday = obj.optLong("wheelExtraAdsToday", 0L),
                seniorLargeText = obj.optBoolean("seniorLargeText", false),
                hapticsEnabled = obj.optBoolean("hapticsEnabled", true),
                themeMode = resolvedStoredTheme,
                diamonds = obj.optLong("diamonds", 0L),
                loginStreakDays = obj.optLong("loginStreakDays", 0L),
                lastLoginStreakDay = obj.optLong("lastLoginStreakDay", 0L),
                weeklyStreakRewardDay = obj.optLong("weeklyStreakRewardDay", 0L),
                bestComboStreak = obj.optLong("bestComboStreak", 0L),
                fantasticLevelsCompleted = obj.optLong("fantasticLevelsCompleted", 0L),
                dailyChallengesCompletedToday = obj.optLong("dailyChallengesCompletedToday", 0L),
                dailyChallengeDay = obj.optLong("dailyChallengeDay", 0L),
                claimedChallengeIds = obj.optString("claimedChallengeIds", "")
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun saveLevels(list: List<LevelProgress>) {
        val arr = JSONArray()
        list.forEach { lvl ->
            arr.put(JSONObject().apply {
                put("levelNumber", lvl.levelNumber)
                put("worldNumber", lvl.worldNumber)
                put("stars", lvl.stars)
                put("bestScore", lvl.bestScore)
                put("bestMovesUsed", lvl.bestMovesUsed)
                put("completed", lvl.completed)
            })
        }
        prefs.edit().putString("levels_json", arr.toString()).apply()
    }

    private fun loadLevels(): List<LevelProgress> {
        val raw = prefs.getString("levels_json", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val lvl = obj.optLong("levelNumber", 1L)
                    add(
                        LevelProgress(
                            id = "level_$lvl",
                            userId = accountId,
                            levelNumber = lvl,
                            worldNumber = obj.optLong("worldNumber", 1L),
                            stars = obj.optLong("stars", 0L),
                            bestScore = obj.optLong("bestScore", 0L),
                            bestMovesUsed = obj.optLong("bestMovesUsed", 0L),
                            completed = obj.optBoolean("completed", false)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveMonuments(list: List<BuiltMonument>) {
        val arr = JSONArray()
        list.forEach { mon ->
            arr.put(JSONObject().apply {
                put("monumentId", mon.monumentId)
                put("worldNumber", mon.worldNumber)
                put("tier", mon.tier)
                put("pointsInvested", mon.pointsInvested)
            })
        }
        prefs.edit().putString("monuments_json", arr.toString()).apply()
    }

    private fun loadMonuments(): List<BuiltMonument> {
        val raw = prefs.getString("monuments_json", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.optString("monumentId", "")
                    if (id.isNotEmpty()) {
                        add(
                            BuiltMonument(
                                id = id,
                                userId = accountId,
                                monumentId = id,
                                worldNumber = obj.optLong("worldNumber", 1L),
                                tier = obj.optLong("tier", 1L),
                                pointsInvested = obj.optLong("pointsInvested", 0L)
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
