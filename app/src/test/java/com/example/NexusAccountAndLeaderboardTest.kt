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
}
