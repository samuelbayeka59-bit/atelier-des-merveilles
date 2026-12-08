package com.example

import com.example.data.model.WorldCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RankProgressionTest {

    @Test
    fun `800 ranks exist with unique non-blank titles and contiguous thresholds`() {
        val ranks = WorldCatalog.allRanks()
        assertEquals(800, ranks.size)
        assertEquals(800, WorldCatalog.totalRanksCount)
        assertEquals(0L, ranks.first().minPoints)
        assertNull(ranks.last().nextPoints)

        val uniqueTitles = HashSet<String>(ranks.size)
        for (i in ranks.indices) {
            val rank = ranks[i]
            assertEquals(i + 1, rank.tierNumber)
            assertTrue("Rank title blank at tier ${rank.tierNumber}", rank.title.isNotBlank())
            assertTrue("Duplicate rank title '${rank.title}' at tier ${rank.tierNumber}", uniqueTitles.add(rank.title))

            if (i < ranks.lastIndex) {
                val next = ranks[i + 1]
                assertEquals(
                    "Contiguous nextPoints mismatch at tier ${rank.tierNumber}",
                    next.minPoints,
                    rank.nextPoints
                )
            }
        }
        assertTrue(
            "Top rank threshold (${ranks.last().minPoints}) should span near 50,000-level endgame",
            ranks.last().minPoints >= 30_000_000L
        )
    }

    @Test
    fun `every rank gap stays within 50 to 100 levels worth of points`() {
        val ranks = WorldCatalog.allRanks()
        for (i in 0 until ranks.lastIndex) {
            val tier = i + 1
            val delta = ranks[i + 1].minPoints - ranks[i].minPoints
            assertTrue("Tier $tier delta ($delta) must be >= 12,000 pts (~50 early levels)", delta >= 12_000L)
            assertTrue("Tier $tier delta ($delta) must be <= 56,000 pts (<= 100 endgame levels)", delta <= 56_000L)

            if (tier <= 10) {
                assertTrue("Early Tier $tier delta ($delta) around worlds 1-5 should stay <= 21,000 pts", delta <= 21_000L)
            }
        }
    }

    @Test
    fun `rankForPoints binary search and nextRankFor handle boundaries accurately`() {
        val ranks = WorldCatalog.allRanks()
        assertEquals(1, WorldCatalog.rankForPoints(-100L).tierNumber)
        assertEquals(1, WorldCatalog.rankForPoints(0L).tierNumber)
        assertEquals(1, WorldCatalog.rankForPoints(11_999L).tierNumber)
        assertEquals(2, WorldCatalog.rankForPoints(12_000L).tierNumber)

        val samplePtsAtLevel223 = 72_000L
        val rankAt223 = WorldCatalog.rankForPoints(samplePtsAtLevel223)
        val nextAt223 = WorldCatalog.nextRankFor(rankAt223)!!
        val gapAt223 = nextAt223.minPoints - rankAt223.minPoints
        assertTrue("Rank gap around level 223 ($gapAt223) must be ~50-70 levels (~16k-20k pts)", gapAt223 in 15_000L..22_000L)

        for (sampleIdx in listOf(0, 1, 9, 50, 250, 580, ranks.lastIndex)) {
            val target = ranks[sampleIdx]
            assertEquals(target, WorldCatalog.rankForPoints(target.minPoints))
            if (sampleIdx > 0) {
                assertEquals(ranks[sampleIdx - 1], WorldCatalog.rankForPoints(target.minPoints - 1L))
            }
            assertEquals(ranks.getOrNull(sampleIdx + 1), WorldCatalog.nextRankFor(target))
        }

        val extremeRank = WorldCatalog.rankForPoints(99_999_999L)
        assertEquals(800, extremeRank.tierNumber)
        assertNull(WorldCatalog.nextRankFor(extremeRank))
    }
}
