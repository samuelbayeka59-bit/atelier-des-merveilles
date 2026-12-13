package com.example

import com.example.data.model.LeaderboardEntry
import com.example.data.model.UserProfile
import com.example.data.model.WorldCatalog
import com.example.nexus.NexusPasswordHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NexusAccountAndLeaderboardTest {

    @Test
    fun `nexus password hashing verifies exact password and rejects wrong password`() {
        val salt = NexusPasswordHasher.generateSalt()
        val hash = NexusPasswordHasher.hashPassword("MonSecret2026", salt)
        assertTrue(NexusPasswordHasher.verifyPassword("MonSecret2026", salt, hash))
        assertFalse(NexusPasswordHasher.verifyPassword("MauvaisMot", salt, hash))
        assertFalse(NexusPasswordHasher.verifyPassword("", salt, hash))
    }

    @Test
    fun `real leaderboard excludes fake bots and ranks multiple real players accurately`() {
        val samuel = UserProfile(
            userId = "nx_samuel",
            displayName = "Samuel",
            totalPointsEarned = 1522L,
            highestUnlockedLevel = 7L,
            levelsCompletedCount = 6L,
            totalStars = 17L
        )
        val others = listOf(
            LeaderboardEntry(
                userId = "nx_amina",
                displayName = "Amina",
                totalPointsEarned = 2400L,
                highestUnlockedLevel = 12L,
                levelsCompletedCount = 11L,
                totalStars = 30L
            ),
            LeaderboardEntry(
                userId = "league_bot_1",
                displayName = "Faux Joueur",
                totalPointsEarned = 999999L,
                highestUnlockedLevel = 5000L
            ),
            LeaderboardEntry(
                userId = "nx_kevin",
                displayName = "Kévin",
                totalPointsEarned = 650L,
                highestUnlockedLevel = 3L,
                levelsCompletedCount = 2L,
                totalStars = 6L
            )
        )

        val snap = WorldCatalog.buildLeaderboardSnapshot(samuel, others, isCloudMode = false)
        assertEquals(3, snap.totalParticipantsCount)
        assertEquals(listOf("Amina", "Samuel", "Kévin"), snap.topHundred.map { it.displayName })
        assertEquals(2, snap.currentUserRow.rank)
        assertTrue(snap.topHundred.none { it.userId.startsWith("league_bot_") })
    }

    @Test
    fun `visitor mode is excluded from leaderboard entries and rank`() {
        val visitor = UserProfile(
            userId = "local_player",
            displayName = "Visiteur",
            totalPointsEarned = 5000L,
            highestUnlockedLevel = 15L
        )
        val cloudPlayers = listOf(
            LeaderboardEntry(
                userId = "uid_amina",
                displayName = "Amina",
                totalPointsEarned = 2400L,
                highestUnlockedLevel = 12L
            )
        )

        val snap = WorldCatalog.buildLeaderboardSnapshot(visitor, cloudPlayers, isCloudMode = false)
        assertEquals(1, snap.totalParticipantsCount)
        assertEquals(listOf("Amina"), snap.topHundred.map { it.displayName })
        assertEquals(0, snap.currentUserRow.rank)
        assertFalse(snap.currentUserRow.isCurrentUser)
    }

    @Test
    fun `leaderboard snapshot carries exact win percentage for each player`() {
        val samuel = UserProfile(
            userId = "nx_samuel",
            displayName = "Samuel",
            totalPointsEarned = 1800L,
            highestUnlockedLevel = 8L,
            gamesWonCount = 3L,
            gamesLostCount = 1L
        )
        val cloudOthers = listOf(
            LeaderboardEntry(
                userId = "nx_amina",
                displayName = "Amina",
                totalPointsEarned = 2500L,
                highestUnlockedLevel = 12L,
                gamesWonCount = 9L,
                gamesLostCount = 1L
            ),
            LeaderboardEntry(
                userId = "nx_marc",
                displayName = "Marc",
                totalPointsEarned = 400L,
                highestUnlockedLevel = 2L,
                gamesWonCount = 0L,
                gamesLostCount = 0L
            )
        )

        val snap = WorldCatalog.buildLeaderboardSnapshot(samuel, cloudOthers, isCloudMode = true)
        assertEquals(3, snap.topHundred.size)
        val aminaRow = snap.topHundred[0]
        val samuelRow = snap.topHundred[1]
        val marcRow = snap.topHundred[2]
        assertEquals(90.0, aminaRow.winRatePercent, 0.001)
        assertEquals(75.0, samuelRow.winRatePercent, 0.001)
        assertEquals(0.0, marcRow.winRatePercent, 0.001)
        assertEquals(75.0, snap.currentUserRow.winRatePercent, 0.001)
    }

    @Test
    fun `leaderboard separates players into themed leagues every 80 levels without disclosing rule`() {
        val bronzeLeague = WorldCatalog.leagueForLevel(80)
        val silverLeague = WorldCatalog.leagueForLevel(81)
        val goldLeague = WorldCatalog.leagueForLevel(161)

        assertEquals(0, bronzeLeague.index)
        assertEquals("Ligue de Bronze", bronzeLeague.title)
        assertEquals(1, silverLeague.index)
        assertEquals("Ligue d'Argent", silverLeague.title)
        assertEquals(2, goldLeague.index)
        assertEquals("Ligue d'Or", goldLeague.title)

        // Ensure league titles & mottos never leak the 80-level rule
        for (lvl in listOf(1, 80, 81, 161, 241, 401, 801, 1201)) {
            val l = WorldCatalog.leagueForLevel(lvl)
            assertFalse("League title leaked 80", l.title.contains("80"))
            assertFalse("League motto leaked 80", l.motto.contains("80"))
        }

        val goldPlayer = UserProfile(
            userId = "nx_gold",
            displayName = "Orfé",
            totalPointsEarned = 35_000L,
            highestUnlockedLevel = 175L
        )
        val mixedPlayers = listOf(
            LeaderboardEntry(
                userId = "nx_bronze_1",
                displayName = "Benoît",
                totalPointsEarned = 90_000L,
                highestUnlockedLevel = 45L
            ),
            LeaderboardEntry(
                userId = "nx_silver_1",
                displayName = "Sylvie",
                totalPointsEarned = 50_000L,
                highestUnlockedLevel = 120L
            ),
            LeaderboardEntry(
                userId = "nx_gold_rival",
                displayName = "Amina",
                totalPointsEarned = 42_000L,
                highestUnlockedLevel = 210L
            )
        )

        val snap = WorldCatalog.buildLeaderboardSnapshot(goldPlayer, mixedPlayers, isCloudMode = true)
        assertEquals("Ligue d'Or", snap.league.title)
        assertEquals(2, snap.totalParticipantsCount)
        assertEquals(listOf("Amina", "Orfé"), snap.topHundred.map { it.displayName })
        assertEquals(2, snap.currentUserRow.rank)
    }

    @Test
    fun `daily challenges rotate across days and include 10-level endurance challenges`() {
        val day0 = WorldCatalog.dailyChallengesForDay(20_800L)
        val day1 = WorldCatalog.dailyChallengesForDay(20_801L)
        val day2 = WorldCatalog.dailyChallengesForDay(20_802L)

        assertEquals(4, day0.size)
        assertEquals(4, day1.size)
        assertTrue("Consecutive days must rotate challenges", day0.map { it.id } != day1.map { it.id })
        assertTrue("Day 2 must rotate challenges", day1.map { it.id } != day2.map { it.id })

        val weekPoolIds = (20_800L..20_810L).flatMap { d -> WorldCatalog.dailyChallengesForDay(d) }
        assertTrue(
            "Rotating daily challenges must sometimes require 10 levels",
            weekPoolIds.any { it.targetCount == 10 }
        )
    }

    @Test
    fun `weekly login streak restarts cleanly after day 7`() {
        val day7 = 20_800L
        val endOfWeek1 = UserProfile(loginStreakDays = 7L, lastLoginStreakDay = day7)
        assertEquals(7, endOfWeek1.currentWeekStreakDay(day7))
        assertEquals(1, endOfWeek1.currentWeekNumber(day7))

        // At start of day 8 before today's check-in, weekly tracker resets to 0/7 (Week 2)
        assertEquals(0, endOfWeek1.currentWeekStreakDay(day7 + 1L))
        assertEquals(2, endOfWeek1.currentWeekNumber(day7 + 1L))

        // After checking in on day 8 (loginStreakDays = 8), it displays 1/7 (Week 2)
        val day8Checked = UserProfile(loginStreakDays = 8L, lastLoginStreakDay = day7 + 1L)
        assertEquals(1, day8Checked.currentWeekStreakDay(day7 + 1L))
        assertEquals(2, day8Checked.currentWeekNumber(day7 + 1L))

        // Day 14 displays 7/7 (Week 2)
        val day14Checked = UserProfile(loginStreakDays = 14L, lastLoginStreakDay = day7 + 7L)
        assertEquals(7, day14Checked.currentWeekStreakDay(day7 + 7L))
        assertEquals(2, day14Checked.currentWeekNumber(day7 + 7L))
    }
}
