package com.example.data

import com.example.data.model.BuiltMonument
import com.example.data.model.LeaderboardEntry
import com.example.data.model.LevelProgress
import com.example.data.model.MonumentSpec
import com.example.data.model.ThemeMode
import com.example.data.model.UserProfile
import com.example.data.model.WheelRewardSpec
import kotlinx.coroutines.flow.Flow

interface AtelierDataSource {
    fun observeProfile(): Flow<UserProfile?>
    fun observeLevelProgress(): Flow<List<LevelProgress>>
    fun observeBuiltMonuments(): Flow<List<BuiltMonument>>
    fun observeLeaderboard(): Flow<List<LeaderboardEntry>>

    suspend fun ensureProfileExists(displayNameHint: String?): Result<Unit>

    suspend fun registerDisplayName(displayName: String): Result<Unit>

    suspend fun syncRechargedLives(newLives: Long, newLastUpdateMs: Long): Result<Unit>

    suspend fun recordLevelCompletion(
        levelNumber: Int,
        worldNumber: Int,
        starsEarned: Int,
        scoreEarned: Long,
        movesUsed: Int,
        existingProgress: LevelProgress?,
        currentProfile: UserProfile,
        allLevelsCompletedCount: Int,
        newTotalStars: Int
    ): Result<Unit>

    suspend fun recordLevelLoss(currentProfile: UserProfile, nowMs: Long): Result<Unit>
    suspend fun grantRewardedAdLife(currentProfile: UserProfile, nowMs: Long): Result<Unit>
    suspend fun grantRewardedAdHint(currentProfile: UserProfile): Result<Unit>
    suspend fun grantRewardedAdBonusMoves(currentProfile: UserProfile): Result<Unit>
    suspend fun activateUnlimitedLivesPass(expiresAtMs: Long): Result<Unit>
    suspend fun consumeHintToken(currentHints: Long): Result<Unit>
    suspend fun consumeBonusMoveToken(currentMoves: Long): Result<Unit>

    suspend fun buildOrUpgradeMonument(
        spec: MonumentSpec,
        existingMonument: BuiltMonument?,
        currentProfile: UserProfile,
        newTotalMonumentsCount: Int
    ): Result<Unit>

    suspend fun claimDailyBonus(currentProfile: UserProfile, todayEpochDay: Long): Result<Unit>

    suspend fun claimWheelSpinReward(
        currentProfile: UserProfile,
        reward: WheelRewardSpec,
        usedRewardedAd: Boolean,
        todayEpochDay: Long,
        nowMs: Long
    ): Result<Unit>

    suspend fun purchaseShopItem(
        currentProfile: UserProfile,
        costPoints: Long,
        addLives: Long = 0L,
        addHints: Long = 0L,
        addBonusMoves: Long = 0L,
        nowMs: Long = System.currentTimeMillis()
    ): Result<Unit>

    suspend fun updatePreferences(
        seniorLargeText: Boolean,
        hapticsEnabled: Boolean,
        themeMode: ThemeMode
    ): Result<Unit>
}
