package com.example

import com.example.data.model.UserProfile
import com.example.ui.components.formatWinPercentage
import org.junit.Assert.assertEquals
import org.junit.Test

class MatchStatsTest {

    @Test
    fun `empty profile has zero played won lost and zero percent`() {
        val profile = UserProfile()
        assertEquals(0L, profile.gamesPlayedCount)
        assertEquals(0L, profile.gamesWonCount)
        assertEquals(0L, profile.gamesLostCount)
        assertEquals(0.0, profile.winRatePercent, 0.001)
        assertEquals("0 %", formatWinPercentage(profile))
    }

    @Test
    fun `replaying same level twice counts two wins and two played games at 100 percent`() {
        val profile = UserProfile(
            levelsCompletedCount = 1L,
            gamesWonCount = 2L,
            gamesLostCount = 0L
        )
        assertEquals(2L, profile.gamesPlayedCount)
        assertEquals(100.0, profile.winRatePercent, 0.001)
        assertEquals("100 %", formatWinPercentage(profile))
    }

    @Test
    fun `wins and losses sum to played games and calculate exact win rate`() {
        val profile = UserProfile(
            gamesWonCount = 3L,
            gamesLostCount = 1L
        )
        assertEquals(4L, profile.gamesPlayedCount)
        assertEquals(75.0, profile.winRatePercent, 0.001)
        assertEquals("75 %", formatWinPercentage(profile))
    }
}
