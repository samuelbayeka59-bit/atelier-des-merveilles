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
}
