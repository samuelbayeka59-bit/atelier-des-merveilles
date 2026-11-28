package com.example

import com.example.data.model.PuzzleEngine
import com.example.data.model.UserProfile
import com.example.data.model.WorldCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PuzzleEngineTest {

    @Test
    fun `all 5000 levels generate cleanly and are 100 percent solvable within maxMoves`() {
        for (levelNum in 1..WorldCatalog.TOTAL_LEVELS) {
            val level = PuzzleEngine.generateLevel(levelNum)
            assertEquals(levelNum, level.levelNumber)
            assertEquals(levelNum % 50 == 0, level.isBossLevel)
            assertFalse("Level $levelNum should not start already solved", PuzzleEngine.isSolved(level.initialCells))

            var cells = level.initialCells
            var movesUsed = 0
            for (idx in cells.indices) {
                val cell = cells[idx]
                if (cell.isPartOfSolution && cell.type.isRotatable) {
                    val turns = PuzzleEngine.rotationsToMatch(cell.rotation, cell.solvedRotation, cell.type)
                    repeat(turns) {
                        cells = PuzzleEngine.rotateTile(level.gridSize, cells, idx)!!
                        movesUsed++
                    }
                }
            }

            assertTrue("Level $levelNum must be solved after aligning solution tiles", PuzzleEngine.isSolved(cells))
            assertTrue(
                "Level $levelNum movesUsed ($movesUsed) must be <= maxMoves (${level.maxMoves})",
                movesUsed <= level.maxMoves
            )
            assertEquals(
                "Level $levelNum should light all sanctuaries",
                level.sanctuaryCount,
                PuzzleEngine.countPoweredSanctuaries(cells)
            )
        }
    }

    @Test
    fun `world catalog has 100 worlds, boss milestones, and monuments per world`() {
        assertEquals(100, WorldCatalog.worlds.size)
        assertEquals(5_000, WorldCatalog.TOTAL_LEVELS)
        assertTrue(WorldCatalog.monuments.size >= 300)
        for (w in 1..100) {
            assertTrue(WorldCatalog.monumentsForWorld(w).size >= 3)
        }
        assertTrue(WorldCatalog.isBossLevel(50))
        assertTrue(WorldCatalog.isBossLevel(100))
        assertTrue(WorldCatalog.isBossLevel(5_000))
        assertFalse(WorldCatalog.isBossLevel(49))
    }

    @Test
    fun `one hour life recharge and 48h or 1 week unlimited passes compute accurately`() {
        val t0 = 1_000_000_000L
        val profile = UserProfile(
            lives = 1L,
            lastLifeUpdateMs = t0,
            unlimitedLivesUntilMs = 0L
        )
        assertEquals(1L, profile.effectiveLives(t0 + 59 * 60_000L))
        assertEquals(60_000L, profile.nextLifeRemainingMs(t0 + 59 * 60_000L))
        assertEquals(2L, profile.effectiveLives(t0 + 60 * 60_000L))
        assertEquals(5L, profile.effectiveLives(t0 + 240 * 60_000L))

        val pass48hProfile = profile.copy(unlimitedLivesUntilMs = t0 + UserProfile.UNLIMITED_PASS_48H_DURATION_MS)
        assertTrue(pass48hProfile.isUnlimitedLivesActive(t0 + 47L * 3_600_000L))
        assertFalse(pass48hProfile.isUnlimitedLivesActive(t0 + 49L * 3_600_000L))
        assertEquals(5L, pass48hProfile.effectiveLives(t0 + 1_000L))
        assertEquals(0L, pass48hProfile.nextLifeRemainingMs(t0 + 1_000L))

        val passWeekProfile = profile.copy(unlimitedLivesUntilMs = t0 + UserProfile.UNLIMITED_PASS_WEEK_DURATION_MS)
        assertTrue(passWeekProfile.isUnlimitedLivesActive(t0 + 6L * 24L * 3_600_000L))
        assertFalse(passWeekProfile.isUnlimitedLivesActive(t0 + 8L * 24L * 3_600_000L))
    }

    @Test
    fun `fortune wheel favors small prizes much more often than jackpot`() {
        val rng = Random(42)
        val counts = IntArray(WorldCatalog.wheelSegments.size)
        repeat(2000) {
            val seg = WorldCatalog.spinWeightedWheel(rng)
            counts[seg.index]++
        }
        assertTrue("Small +50 pts should occur far more than jackpot", counts[0] > counts[7] * 5)
    }

    @Test
    fun `leaderboard snapshot shows top 100 plus player rank when outside top 100`() {
        val lowScoreProfile = UserProfile(
            userId = "player_test",
            displayName = "Samuel",
            totalPointsEarned = 350L,
            highestUnlockedLevel = 12L
        )
        val snapshot = WorldCatalog.buildLeaderboardSnapshot(lowScoreProfile, emptyList(), isCloudMode = false)
        assertEquals(100, snapshot.topHundred.size)
        assertTrue(snapshot.currentUserRow.rank > 100)
        assertEquals("Samuel", snapshot.currentUserRow.displayName)
    }

    @Test
    fun `normal levels grant 5 extra moves above par while boss levels require exact moves`() {
        val lvl1 = PuzzleEngine.generateLevel(1)
        assertEquals(5, lvl1.gridSize)
        assertEquals(lvl1.parMoves + 5, lvl1.maxMoves)

        val w1 = PuzzleEngine.generateLevel(10)
        assertEquals(1, w1.worldNumber)
        assertEquals(6, w1.gridSize)
        assertEquals(w1.parMoves + 5, w1.maxMoves)
        assertEquals(0, w1.crystalCount)

        val w2 = PuzzleEngine.generateLevel(55)
        assertEquals(2, w2.worldNumber)
        assertEquals(8, w2.gridSize)
        assertEquals(w2.parMoves + 5, w2.maxMoves)
        assertEquals(0, w2.crystalCount)

        val boss50 = PuzzleEngine.generateLevel(50)
        assertTrue(boss50.isBossLevel)
        assertEquals(8, boss50.gridSize)
        assertEquals(boss50.parMoves, boss50.maxMoves)
        assertEquals(0, boss50.crystalCount)
        assertTrue("Boss 50 must require >= 24 exact moves", boss50.maxMoves >= 24)
    }

    @Test
    fun `all 100 boss levels and hard normal levels have unique paths, zero empty cells, low obstacles, and multi-branching forks`() {
        val sampleHardLevels = (3..50).toList() + (51..WorldCatalog.TOTAL_LEVELS step 7).toList() + (50..WorldCatalog.TOTAL_LEVELS step 50).toList()
        for (levelNum in sampleHardLevels.distinct()) {
            val level = PuzzleEngine.generateLevel(levelNum)
            if (level.isBossLevel) {
                assertEquals(level.parMoves, level.maxMoves)
            } else {
                assertEquals(level.parMoves + 5, level.maxMoves)
            }
            assertEquals(0, level.crystalCount)
            assertEquals(
                "Level $levelNum must have 0 pre-lit sanctuaries at start",
                0,
                PuzzleEngine.countPoweredSanctuaries(level.initialCells)
            )

            val emptyCount = level.initialCells.count { it.type == com.example.data.model.TileType.EMPTY }
            assertEquals("Level $levelNum must have 0 empty cells", 0, emptyCount)

            val obstacleCount = level.initialCells.count { it.type == com.example.data.model.TileType.OBSTACLE }
            assertTrue(
                "Level $levelNum has too many obstacles ($obstacleCount) that would reveal the corridor",
                obstacleCount <= if (level.gridSize >= 8) 20 else 15
            )

            if (level.isBossLevel) {
                assertEquals(8, level.gridSize)
                assertTrue("Boss $levelNum should require >= 24 exact moves", level.maxMoves >= 24)
                val teeSolutionCount = level.initialCells.count {
                    it.isPartOfSolution && it.type == com.example.data.model.TileType.TEE
                }
                assertTrue("Boss $levelNum must fork via TEE junctions (got $teeSolutionCount)", teeSolutionCount >= 2)
            }

            // Adversarial uniqueness proof:
            // Upgrade EVERY non-obstacle cell (both solution and decoy pipes) to 4-way CROSS,
            // then remove each intermediate solution cell one by one and prove the puzzle becomes UNSOLVABLE.
            val allCrossBoard = level.initialCells.map { cell ->
                when (cell.type) {
                    com.example.data.model.TileType.SOURCE,
                    com.example.data.model.TileType.SANCTUARY,
                    com.example.data.model.TileType.OBSTACLE -> cell
                    else -> cell.copy(type = com.example.data.model.TileType.CROSS, rotation = 0)
                }
            }
            assertTrue(
                "Level $levelNum sanity check: all-CROSS board must be solved",
                PuzzleEngine.isSolved(PuzzleEngine.evaluateConnectivity(level.gridSize, allCrossBoard))
            )

            val intermediateSolutionIndices = level.initialCells.indices.filter { idx ->
                val c = level.initialCells[idx]
                c.isPartOfSolution &&
                    c.type != com.example.data.model.TileType.SOURCE &&
                    c.type != com.example.data.model.TileType.SANCTUARY
            }
            assertTrue("Level $levelNum must have substantial path", intermediateSolutionIndices.size >= 8)

            for (cutIdx in intermediateSolutionIndices) {
                val severedBoard = allCrossBoard.toMutableList()
                severedBoard[cutIdx] = severedBoard[cutIdx].copy(type = com.example.data.model.TileType.EMPTY)
                val evaluated = PuzzleEngine.evaluateConnectivity(level.gridSize, severedBoard)
                assertFalse(
                    "Level $levelNum has an alternate path bypassing solution tile index $cutIdx!",
                    PuzzleEngine.isSolved(evaluated)
                )
            }
        }
    }
}
