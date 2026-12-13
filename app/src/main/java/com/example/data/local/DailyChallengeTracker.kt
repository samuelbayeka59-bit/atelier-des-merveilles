package com.example.data.local

import android.content.Context
import com.example.data.model.DailyChallengeMetric
import com.example.data.model.WorldCatalog
import java.util.concurrent.TimeUnit

data class ChallengeProgressToday(
    val threeStarWins: Int = 0,
    val wins: Int = 0,
    val sanctuariesLit: Int = 0,
    val crystalsLit: Int = 0,
    val noHintWins: Int = 0,
    val hardBonusWins: Int = 0,
    val starsEarned: Int = 0,
    val bestCombo: Int = 0
)

class DailyChallengeTracker(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun currentEpochDay(): Long = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis())

    fun readToday(userId: String, day: Long = currentEpochDay()): ChallengeProgressToday {
        val keyPrefix = "${userId.ifBlank { "local" }}_$day"
        return ChallengeProgressToday(
            threeStarWins = prefs.getInt("${keyPrefix}_3star", 0),
            wins = prefs.getInt("${keyPrefix}_wins", 0),
            sanctuariesLit = prefs.getInt("${keyPrefix}_sanc", 0),
            crystalsLit = prefs.getInt("${keyPrefix}_cryst", 0),
            noHintWins = prefs.getInt("${keyPrefix}_nohint", 0),
            hardBonusWins = prefs.getInt("${keyPrefix}_hard", 0),
            starsEarned = prefs.getInt("${keyPrefix}_stars", 0),
            bestCombo = prefs.getInt("${keyPrefix}_combo", 0)
        )
    }

    fun recordWin(
        userId: String,
        starsEarned: Int,
        sanctuariesLitCount: Int,
        crystalsLitCount: Int = 0,
        bestComboInRun: Int = 0,
        usedHintInRun: Boolean = false,
        isBossOrFantastic: Boolean = false,
        day: Long = currentEpochDay()
    ): ChallengeProgressToday {
        val keyPrefix = "${userId.ifBlank { "local" }}_$day"
        val cur = readToday(userId, day)
        val updated = ChallengeProgressToday(
            threeStarWins = cur.threeStarWins + if (starsEarned >= 3) 1 else 0,
            wins = cur.wins + 1,
            sanctuariesLit = cur.sanctuariesLit + sanctuariesLitCount.coerceAtLeast(1),
            crystalsLit = cur.crystalsLit + crystalsLitCount.coerceAtLeast(0),
            noHintWins = cur.noHintWins + if (!usedHintInRun) 1 else 0,
            hardBonusWins = cur.hardBonusWins + if (isBossOrFantastic) 5 else 1,
            starsEarned = cur.starsEarned + starsEarned.coerceIn(1, 3),
            bestCombo = maxOf(cur.bestCombo, bestComboInRun.coerceAtLeast(0))
        )
        prefs.edit()
            .putInt("${keyPrefix}_3star", updated.threeStarWins)
            .putInt("${keyPrefix}_wins", updated.wins)
            .putInt("${keyPrefix}_sanc", updated.sanctuariesLit)
            .putInt("${keyPrefix}_cryst", updated.crystalsLit)
            .putInt("${keyPrefix}_nohint", updated.noHintWins)
            .putInt("${keyPrefix}_hard", updated.hardBonusWins)
            .putInt("${keyPrefix}_stars", updated.starsEarned)
            .putInt("${keyPrefix}_combo", updated.bestCombo)
            .apply()
        return updated
    }

    fun progressMap(
        progress: ChallengeProgressToday,
        day: Long = currentEpochDay()
    ): Map<String, Int> {
        val specs = WorldCatalog.dailyChallengesForDay(day)
        return specs.associate { spec ->
            val value = when (spec.metric) {
                DailyChallengeMetric.WINS -> progress.wins
                DailyChallengeMetric.THREE_STARS -> progress.threeStarWins
                DailyChallengeMetric.SANCTUARIES -> progress.sanctuariesLit
                DailyChallengeMetric.CRYSTALS -> progress.crystalsLit
                DailyChallengeMetric.NO_HINT_WINS -> progress.noHintWins
                DailyChallengeMetric.HARD_BONUS_WINS -> progress.hardBonusWins
                DailyChallengeMetric.STARS_EARNED -> progress.starsEarned
                DailyChallengeMetric.BEST_COMBO -> progress.bestCombo
            }
            spec.id to value
        }
    }

    private companion object {
        const val PREFS_NAME = "atelier_daily_challenges"
    }
}
