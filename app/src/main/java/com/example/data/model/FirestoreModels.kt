package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties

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
    val displayName: String = "Architecte",
    val hasRegisteredPseudo: Boolean = false,
    val points: Long = 250L,
    val totalPointsEarned: Long = 250L,
    val lives: Long = 5L,
    val lastLifeUpdateMs: Long = 0L,
    val unlimitedLivesUntilMs: Long = 0L,
    val hints: Long = 1L,
    val bonusMoves: Long = 1L,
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
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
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

    companion object {
        const val MAX_LIVES = 5L
        const val LIFE_RECHARGE_INTERVAL_MS = 60L * 60L * 1000L // 1 heure
        const val UNLIMITED_PASS_48H_DURATION_MS = 48L * 60L * 60L * 1000L // 48 heures
        const val UNLIMITED_PASS_WEEK_DURATION_MS = 7L * 24L * 60L * 60L * 1000L // 1 semaine
        const val MAX_WHEEL_ADS_PER_DAY = 5
    }
}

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
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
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
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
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
    val updatedAt: Timestamp? = null
)
