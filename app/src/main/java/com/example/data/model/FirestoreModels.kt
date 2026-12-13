package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ThemeMode {
    AUTO,
    LIGHT,
    DARK;

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: DARK
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "Architecte",
    val hasRegisteredPseudo: Boolean = false,
    val currentGameId: String = CURRENT_GAME_ID,
    val currentGameName: String = CURRENT_GAME_NAME,
    val linkedGames: List<String> = emptyList(),
    val points: Long = 250L,
    val totalPointsEarned: Long = 250L,
    val lives: Long = 5L,
    val lastLifeUpdateMs: Long = 0L,
    val unlimitedLivesUntilMs: Long = 0L,
    val hints: Long = 1L,
    val bonusMoves: Long = 1L,
    val undos: Long = DEFAULT_INITIAL_UNDOS,
    val highestUnlockedLevel: Long = 1L,
    val levelsCompletedCount: Long = 0L,
    val gamesWonCount: Long = 0L,
    val gamesLostCount: Long = 0L,
    val totalStars: Long = 0L,
    val monumentsBuiltCount: Long = 0L,
    val adsWatchedCount: Long = 0L,
    val dailyBonusCount: Long = 0L,
    val lastDailyClaimDay: Long = 0L,
    val wheelLastDay: Long = 0L,
    val wheelFreeUsedDay: Long = 0L,
    val wheelExtraAdsToday: Long = 0L,
    val seniorLargeText: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val themeMode: String = ThemeMode.DARK.name,
    val diamonds: Long = 0L,
    val loginStreakDays: Long = 0L,
    val lastLoginStreakDay: Long = 0L,
    val weeklyStreakRewardDay: Long = 0L,
    val bestComboStreak: Long = 0L,
    val fantasticLevelsCompleted: Long = 0L,
    val dailyChallengesCompletedToday: Long = 0L,
    val dailyChallengeDay: Long = 0L,
    val claimedChallengeIds: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val resolvedThemeMode: ThemeMode
        get() = ThemeMode.fromRaw(themeMode)

    @get:Exclude
    val gamesPlayedCount: Long
        get() = (gamesWonCount.coerceAtLeast(0L) + gamesLostCount.coerceAtLeast(0L))

    @get:Exclude
    val winRatePercent: Double
        get() = if (gamesPlayedCount <= 0L) 0.0 else (gamesWonCount.coerceAtLeast(0L) * 100.0) / gamesPlayedCount.toDouble()

    fun isUnlimitedLivesActive(nowMs: Long = System.currentTimeMillis()): Boolean =
        unlimitedLivesUntilMs > nowMs

    fun effectiveLives(nowMs: Long = System.currentTimeMillis()): Long {
        if (isUnlimitedLivesActive(nowMs)) return MAX_LIVES
        if (lives >= MAX_LIVES) return MAX_LIVES
        if (lastLifeUpdateMs <= 0L || nowMs <= lastLifeUpdateMs) return lives.coerceIn(0L, MAX_LIVES)
        val recharged = (nowMs - lastLifeUpdateMs) / LIFE_RECHARGE_INTERVAL_MS
        return (lives + recharged).coerceIn(0L, MAX_LIVES)
    }

    fun nextLifeRemainingMs(nowMs: Long = System.currentTimeMillis()): Long {
        if (isUnlimitedLivesActive(nowMs)) return 0L
        val currentEffective = effectiveLives(nowMs)
        if (currentEffective >= MAX_LIVES) return 0L
        if (lastLifeUpdateMs <= 0L || nowMs <= lastLifeUpdateMs) return LIFE_RECHARGE_INTERVAL_MS
        val elapsedInCurrentCycle = (nowMs - lastLifeUpdateMs) % LIFE_RECHARGE_INTERVAL_MS
        return (LIFE_RECHARGE_INTERVAL_MS - elapsedInCurrentCycle).coerceIn(0L, LIFE_RECHARGE_INTERVAL_MS)
    }

    fun wheelAdsUsedToday(todayDay: Long): Int =
        if (wheelLastDay == todayDay) wheelExtraAdsToday.toInt().coerceIn(0, MAX_WHEEL_ADS_PER_DAY) else 0

    fun canSpinWheelFree(todayDay: Long): Boolean = wheelFreeUsedDay < todayDay

    fun canWatchWheelAd(todayDay: Long): Boolean = wheelAdsUsedToday(todayDay) < MAX_WHEEL_ADS_PER_DAY

    fun resolvedClaimedChallengeIds(todayDay: Long): Set<String> {
        if (dailyChallengeDay != todayDay || claimedChallengeIds.isBlank()) return emptySet()
        return claimedChallengeIds.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
    }

    fun currentWeekStreakDay(todayDay: Long): Int {
        if (loginStreakDays <= 0L || lastLoginStreakDay <= 0L) return 0
        if (todayDay - lastLoginStreakDay > 1L) return 0
        if (lastLoginStreakDay < todayDay && (loginStreakDays % 7L == 0L)) return 0
        val dayInCycle = ((loginStreakDays - 1L) % 7L).toInt() + 1
        return dayInCycle.coerceIn(1, 7)
    }

    fun currentWeekNumber(todayDay: Long): Int {
        if (loginStreakDays <= 0L || lastLoginStreakDay <= 0L) return 1
        if (todayDay - lastLoginStreakDay > 1L) return 1
        if (lastLoginStreakDay < todayDay && (loginStreakDays % 7L == 0L)) {
            return (loginStreakDays / 7L).toInt() + 1
        }
        return ((loginStreakDays - 1L) / 7L).toInt() + 1
    }

    companion object {
        const val CURRENT_GAME_ID = "atelier_des_merveilles"
        const val CURRENT_GAME_NAME = "Atelier des Merveilles"
        const val MAX_LIVES = 5L
        const val LIFE_RECHARGE_INTERVAL_MS = 60L * 60L * 1000L // 1 heure
        const val UNLIMITED_PASS_48H_DURATION_MS = 48L * 60L * 60L * 1000L // 48 heures
        const val UNLIMITED_PASS_WEEK_DURATION_MS = 7L * 24L * 60L * 60L * 1000L // 1 semaine
        const val MAX_WHEEL_ADS_PER_DAY = 5
        const val MAX_LEVEL_REWARD_POINTS = 700L
        const val PRICE_HINT_POINTS = 8_500L
        const val PRICE_BONUS_MOVES_POINTS = 7_500L
        const val PRICE_LIFE_1_DIAMONDS = 500L
        const val PRICE_LIVES_3_DIAMONDS = 1_300L
        const val PRICE_PASS_48H_DIAMONDS = 2_500L
        const val PRICE_HINT_DIAMONDS = 300L
        const val PRICE_BONUS_MOVES_DIAMONDS = 250L
        const val DEFAULT_INITIAL_UNDOS = 30L
        const val UNDOS_REWARD_PER_AD = 2L
        const val WEEKLY_STREAK_BONUS_DIAMONDS = 25L
    }
}

@Keep
@IgnoreExtraProperties
data class GameProgressSummary(
    @DocumentId val id: String = "",
    val userId: String = "",
    val gameId: String = UserProfile.CURRENT_GAME_ID,
    val gameName: String = UserProfile.CURRENT_GAME_NAME,
    val email: String = "",
    val displayName: String = "Architecte",
    val points: Long = 0L,
    val totalPointsEarned: Long = 0L,
    val highestUnlockedLevel: Long = 1L,
    val levelsCompletedCount: Long = 0L,
    val totalStars: Long = 0L,
    val monumentsBuiltCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LevelProgress(
    @DocumentId val id: String = "",
    val userId: String = "",
    val levelNumber: Long = 1L,
    val worldNumber: Long = 1L,
    val stars: Long = 0L,
    val bestScore: Long = 0L,
    val bestMovesUsed: Long = 0L,
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BuiltMonument(
    @DocumentId val id: String = "",
    val userId: String = "",
    val monumentId: String = "",
    val worldNumber: Long = 1L,
    val tier: Long = 1L,
    val pointsInvested: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Architecte",
    val totalPointsEarned: Long = 0L,
    val highestUnlockedLevel: Long = 1L,
    val levelsCompletedCount: Long = 0L,
    val totalStars: Long = 0L,
    val gamesWonCount: Long = 0L,
    val gamesLostCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val gamesPlayedCount: Long
        get() = (gamesWonCount.coerceAtLeast(0L) + gamesLostCount.coerceAtLeast(0L))

    @get:Exclude
    val winRatePercent: Double
        get() = if (gamesPlayedCount <= 0L) 0.0 else (gamesWonCount.coerceAtLeast(0L) * 100.0) / gamesPlayedCount.toDouble()
}
