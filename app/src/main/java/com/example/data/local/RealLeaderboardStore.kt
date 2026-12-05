package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.LeaderboardEntry
import com.example.data.model.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistent offline + online real-player leaderboard cache.
 * Never stores or emits invented bots/fake names; only real players who played
 * locally (Compte Nexus / guest) or were fetched from real cloud players.
 */
class RealLeaderboardStore(context: Context) {

    companion object {
        private const val PREFS_NAME = "atelier_real_leaderboard_v1"
        private const val KEY_ENTRIES_JSON = "real_entries_json"
        private const val FAKE_BOT_PREFIX = "league_bot_"
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    private val _entries = MutableStateFlow(loadEntriesInternal())
    val entries: StateFlow<List<LeaderboardEntry>> = _entries.asStateFlow()

    fun upsertFromProfile(profile: UserProfile) {
        val uid = profile.userId.ifBlank { return }
        if (uid.startsWith(FAKE_BOT_PREFIX)) return
        upsertEntry(
            LeaderboardEntry(
                id = uid,
                userId = uid,
                displayName = profile.displayName.ifBlank { "Architecte" }.take(60),
                totalPointsEarned = profile.totalPointsEarned.coerceAtLeast(0L),
                highestUnlockedLevel = profile.highestUnlockedLevel.coerceAtLeast(1L),
                levelsCompletedCount = profile.levelsCompletedCount.coerceAtLeast(0L),
                totalStars = profile.totalStars.coerceAtLeast(0L),
                gamesWonCount = profile.gamesWonCount.coerceAtLeast(0L),
                gamesLostCount = profile.gamesLostCount.coerceAtLeast(0L)
            )
        )
    }

    fun upsertEntry(entry: LeaderboardEntry) {
        val uid = entry.userId.ifBlank { return }
        if (uid.startsWith(FAKE_BOT_PREFIX)) return
        synchronized(lock) {
            val current = loadEntriesInternal().toMutableList()
            val idx = current.indexOfFirst { it.userId == uid }
            if (idx >= 0) {
                current[idx] = entry.copy(id = uid)
            } else {
                current.add(entry.copy(id = uid))
            }
            val sorted = sortEntries(current)
            saveEntriesInternal(sorted)
            _entries.value = sorted
        }
    }

    fun removeEntry(userId: String) {
        if (userId.isBlank()) return
        synchronized(lock) {
            val current = loadEntriesInternal()
            val filtered = current.filterNot { it.userId == userId }
            if (filtered.size != current.size) {
                saveEntriesInternal(filtered)
                _entries.value = filtered
            }
        }
    }

    fun mergeCloudEntries(cloudEntries: List<LeaderboardEntry>) {
        val valid = cloudEntries.filter { it.userId.isNotBlank() && !it.userId.startsWith(FAKE_BOT_PREFIX) }
        if (valid.isEmpty()) return
        synchronized(lock) {
            val map = loadEntriesInternal().associateBy { it.userId }.toMutableMap()
            valid.forEach { incoming ->
                val existing = map[incoming.userId]
                if (existing == null ||
                    incoming.totalPointsEarned >= existing.totalPointsEarned ||
                    incoming.gamesPlayedCount > existing.gamesPlayedCount
                ) {
                    map[incoming.userId] = incoming.copy(
                        id = incoming.userId,
                        gamesWonCount = maxOf(incoming.gamesWonCount, existing?.gamesWonCount ?: 0L),
                        gamesLostCount = maxOf(incoming.gamesLostCount, existing?.gamesLostCount ?: 0L)
                    )
                }
            }
            val sorted = sortEntries(map.values.toList())
            saveEntriesInternal(sorted)
            _entries.value = sorted
        }
    }

    private fun sortEntries(list: List<LeaderboardEntry>): List<LeaderboardEntry> =
        list.sortedWith(
            compareByDescending<LeaderboardEntry> { it.totalPointsEarned }
                .thenByDescending { it.levelsCompletedCount }
                .thenByDescending { it.totalStars }
                .thenBy { it.userId }
        )

    private fun loadEntriesInternal(): List<LeaderboardEntry> {
        val raw = prefs.getString(KEY_ENTRIES_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val uid = obj.optString("userId", "")
                    if (uid.isNotBlank() && !uid.startsWith(FAKE_BOT_PREFIX)) {
                        add(
                            LeaderboardEntry(
                                id = uid,
                                userId = uid,
                                displayName = obj.optString("displayName", "Architecte"),
                                totalPointsEarned = obj.optLong("totalPointsEarned", 0L).coerceAtLeast(0L),
                                highestUnlockedLevel = obj.optLong("highestUnlockedLevel", 1L).coerceAtLeast(1L),
                                levelsCompletedCount = obj.optLong("levelsCompletedCount", 0L).coerceAtLeast(0L),
                                totalStars = obj.optLong("totalStars", 0L).coerceAtLeast(0L),
                                gamesWonCount = obj.optLong("gamesWonCount", 0L).coerceAtLeast(0L),
                                gamesLostCount = obj.optLong("gamesLostCount", 0L).coerceAtLeast(0L)
                            )
                        )
                    }
                }
            }.let { sortEntries(it) }
        }.getOrElse { emptyList() }
    }

    private fun saveEntriesInternal(list: List<LeaderboardEntry>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(JSONObject().apply {
                put("userId", item.userId)
                put("displayName", item.displayName)
                put("totalPointsEarned", item.totalPointsEarned)
                put("highestUnlockedLevel", item.highestUnlockedLevel)
                put("levelsCompletedCount", item.levelsCompletedCount)
                put("totalStars", item.totalStars)
                put("gamesWonCount", item.gamesWonCount)
                put("gamesLostCount", item.gamesLostCount)
            })
        }
        prefs.edit().putString(KEY_ENTRIES_JSON, arr.toString()).apply()
    }
}
