package com.example.data.local

import android.content.Context
import java.util.concurrent.TimeUnit

data class ChallengeProgressToday(
    val threeStarWins: Int = 0,
    val wins: Int = 0,
    val sanctuariesLit: Int = 0,
    val hardBonusWins: Int = 0
)

class DailyChallengeTracker(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun currentEpochDay(): Long = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis())

    fun readToday(userId: String): ChallengeProgressToday {
        val day = currentEpochDay()
        val keyPrefix = "${userId.ifBlank { "local" }}_$day"
        return ChallengeProgressToday(
            threeStarWins = prefs.getInt("${keyPrefix}_3star", 0),
            wins = prefs.getInt("${keyPrefix}_wins", 0),
            sanctuariesLit = prefs.getInt("${keyPrefix}_sanc", 0),
            hardBonusWins = prefs.getInt("${keyPrefix}_hard", 0)
        )
    }

    fun recordWin(
        userId: String,
        starsEarned: Int,
        sanctuariesLitCount: Int,
        isBossOrFantastic: Boolean
    ): ChallengeProgressToday {
        val day = currentEpochDay()
        val keyPrefix = "${userId.ifBlank { "local" }}_$day"
        val cur = readToday(userId)
        val updated = ChallengeProgressToday(
            threeStarWins = cur.threeStarWins + if (starsEarned >= 3) 1 else 0,
            wins = cur.wins + 1,
            sanctuariesLit = cur.sanctuariesLit + sanctuariesLitCount.coerceAtLeast(1),
            hardBonusWins = cur.hardBonusWins + if (isBossOrFantastic) 5 else 1
        )
        prefs.edit()
            .putInt("${keyPrefix}_3star", updated.threeStarWins)
            .putInt("${keyPrefix}_wins", updated.wins)
            .putInt("${keyPrefix}_sanc", updated.sanctuariesLit)
            .putInt("${keyPrefix}_hard", updated.hardBonusWins)
            .apply()
        return updated
    }

    fun progressMap(progress: ChallengeProgressToday): Map<String, Int> = mapOf(
        "ch_three_stars_1" to progress.threeStarWins,
        "ch_wins_3" to progress.wins,
        "ch_sanctuaries_12" to progress.sanctuariesLit,
        "ch_wins_5" to progress.hardBonusWins
    )

    private companion object {
        const val PREFS_NAME = "atelier_daily_challenges"
    }
}
