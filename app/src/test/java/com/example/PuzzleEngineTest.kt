package com.example

import com.example.data.model.BuiltMonument
import com.example.data.model.Direction
import com.example.data.model.LeaderboardEntry
import com.example.data.model.PuzzleCell
import com.example.data.model.PuzzleEngine
import com.example.data.model.TileType
import com.example.data.model.UserProfile
import com.example.data.model.WorldCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
                "Level $levelNum must have 0 obstacles",
                0,
                level.initialCells.count { it.type == TileType.OBSTACLE }
            )
            assertEquals(
                "Level $levelNum must have 0 empty cells",
                0,
                level.initialCells.count { it.type == TileType.EMPTY }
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
    fun `monuments build in strict order and bonuses replace rather than stack`() {
        val m1 = WorldCatalog.monuments[0]
        val m2 = WorldCatalog.monuments[1]
        val m3 = WorldCatalog.monuments[2]

        // Order locking checks
        val emptyBuilt = emptyMap<String, BuiltMonument>()
        assertTrue(WorldCatalog.isMonumentUnlocked(m1, emptyBuilt))
        assertFalse(WorldCatalog.isMonumentUnlocked(m2, emptyBuilt))
        assertEquals(m1.id, WorldCatalog.nextBuildableMonument(emptyBuilt)?.id)
        assertEquals(0L, WorldCatalog.calculateActiveMonumentBonus(emptyBuilt))

        val m1Tier2 = mapOf(m1.id to BuiltMonument(id = m1.id, monumentId = m1.id, worldNumber = 1, tier = 2L))
        assertFalse("Monument 2 must remain locked while Monument 1 is tier 2", WorldCatalog.isMonumentUnlocked(m2, m1Tier2))
        assertEquals(40L, WorldCatalog.calculateActiveMonumentBonus(m1Tier2))

        val m1Done = mapOf(m1.id to BuiltMonument(id = m1.id, monumentId = m1.id, worldNumber = 1, tier = 3L))
        assertTrue("Monument 2 unlocks once Monument 1 hits tier 3", WorldCatalog.isMonumentUnlocked(m2, m1Done))
        assertFalse("Monument 3 stays locked until Monument 2 finishes", WorldCatalog.isMonumentUnlocked(m3, m1Done))
        assertEquals(60L, WorldCatalog.calculateActiveMonumentBonus(m1Done))

        // Completing Monument 2 sets bonus to 90 (NOT 60 + 90)
        val m1AndM2Done = m1Done + (m2.id to BuiltMonument(id = m2.id, monumentId = m2.id, worldNumber = 1, tier = 3L))
        assertEquals(90L, WorldCatalog.calculateActiveMonumentBonus(m1AndM2Done))
        assertEquals(m3.id, WorldCatalog.nextBuildableMonument(m1AndM2Done)?.id)

        // All 310 monuments strictly increase tier-by-tier and stay far below 10,000 pts/level even when all completed
        var prevMax = 0L
        for (spec in WorldCatalog.monuments) {
            val t1 = spec.bonusForTier(1)
            val t2 = spec.bonusForTier(2)
            val t3 = spec.bonusForTier(3)
            assertTrue("${spec.id} tier 1 ($t1) must exceed previous monument max ($prevMax)", t1 > prevMax)
            assertTrue("${spec.id} tiers must strictly increase ($t1 < $t2 < $t3)", t1 < t2 && t2 < t3)
            prevMax = t3
        }
        val allBuilt = WorldCatalog.monuments.associate {
            it.id to BuiltMonument(id = it.id, monumentId = it.id, worldNumber = it.worldNumber.toLong(), tier = 3L)
        }
        val endgameBonus = WorldCatalog.calculateActiveMonumentBonus(allBuilt)
        assertTrue("Endgame bonus ($endgameBonus) must stay reasonable and < 10,000 pts/level", endgameBonus in 1000L until 10_000L)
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
            userId = "nx_player_samuel",
            displayName = "Samuel",
            totalPointsEarned = 350L,
            highestUnlockedLevel = 12L
        )
        val realPlayers = (1..115).map { idx ->
            LeaderboardEntry(
                userId = "nx_player_$idx",
                displayName = "Joueur $idx",
                totalPointsEarned = 10_000L - idx * 50L,
                highestUnlockedLevel = (120 - idx).toLong(),
                levelsCompletedCount = (119 - idx).toLong(),
                totalStars = ((119 - idx) * 2).toLong()
            )
        }
        val snapshot = WorldCatalog.buildLeaderboardSnapshot(lowScoreProfile, realPlayers, isCloudMode = false)
        assertEquals(100, snapshot.topHundred.size)
        assertEquals(116, snapshot.totalParticipantsCount)
        assertEquals(116, snapshot.currentUserRow.rank)
        assertEquals("Samuel", snapshot.currentUserRow.displayName)
        assertTrue(snapshot.topHundred.none { it.userId.startsWith("league_bot_") })
    }

    @Test
    fun `easy intro scales up progressively and boss levels grow larger with exact moves`() {
        val lvl1 = PuzzleEngine.generateLevel(1)
        assertEquals(5, lvl1.gridSize)
        assertEquals(2, lvl1.sanctuaryCount)
        assertEquals(lvl1.parMoves + 4, lvl1.maxMoves)

        val lvl3 = PuzzleEngine.generateLevel(3)
        assertEquals(5, lvl3.gridSize)
        assertEquals(lvl3.parMoves + 2, lvl3.maxMoves)

        val lvl6 = PuzzleEngine.generateLevel(6)
        assertEquals(6, lvl6.gridSize)
        assertEquals(lvl6.parMoves + 2, lvl6.maxMoves)

        val lvl10 = PuzzleEngine.generateLevel(10)
        assertEquals(1, lvl10.worldNumber)
        assertEquals(7, lvl10.gridSize)
        assertEquals(lvl10.parMoves + 1, lvl10.maxMoves)
        assertEquals(0, lvl10.crystalCount)

        val w2 = PuzzleEngine.generateLevel(55)
        assertEquals(2, w2.worldNumber)
        assertEquals(8, w2.gridSize)
        assertEquals(w2.parMoves + 1, w2.maxMoves)
        assertEquals(0, w2.crystalCount)

        val boss50 = PuzzleEngine.generateLevel(50)
        assertTrue(boss50.isBossLevel)
        assertEquals(9, boss50.gridSize)
        assertEquals(boss50.parMoves, boss50.maxMoves)
        assertEquals(0, boss50.crystalCount)
        assertTrue("Boss 50 must require >= 30 exact moves (got ${boss50.maxMoves})", boss50.maxMoves >= 30)

        val boss150 = PuzzleEngine.generateLevel(150)
        assertEquals(10, boss150.gridSize)
        assertEquals(boss150.parMoves, boss150.maxMoves)
        assertTrue("Boss 150 must require >= 34 exact moves (got ${boss150.maxMoves}, tees=${boss150.initialCells.count { it.isPartOfSolution && it.type == TileType.TEE }}, sol=${boss150.initialCells.count { it.isPartOfSolution }}, stats=${PuzzleEngine.lastDebugStats})", boss150.maxMoves >= 34)

        val boss300 = PuzzleEngine.generateLevel(300)
        assertEquals(11, boss300.gridSize)
        assertEquals(5, boss300.sanctuaryCount)
        assertEquals(boss300.parMoves, boss300.maxMoves)
        assertTrue("Boss 300 must require >= 38 exact moves (got ${boss300.maxMoves})", boss300.maxMoves >= 38)

        val boss650 = PuzzleEngine.generateLevel(650)
        assertEquals(12, boss650.gridSize)
        assertEquals(boss650.parMoves, boss650.maxMoves)
        assertTrue("Boss 650 must require >= 42 exact moves (got ${boss650.maxMoves})", boss650.maxMoves >= 42)

        val boss1500 = PuzzleEngine.generateLevel(1500)
        assertEquals(12, boss1500.gridSize)
        assertEquals(6, boss1500.sanctuaryCount)
        assertEquals(boss1500.parMoves, boss1500.maxMoves)
        assertTrue("Boss 1500 must require >= 46 exact moves (got ${boss1500.maxMoves})", boss1500.maxMoves >= 46)
    }

    @Test
    fun `all 100 boss levels and hard normal levels have unique paths, zero obstacles, zero empty cells, and dense decoy networks`() {
        val sampleHardLevels = (3..50).toList() + (51..WorldCatalog.TOTAL_LEVELS step 7).toList() + (50..WorldCatalog.TOTAL_LEVELS step 50).toList()
        for (levelNum in sampleHardLevels.distinct()) {
            val level = PuzzleEngine.generateLevel(levelNum)
            val expectedMargin = when {
                level.isBossLevel -> 0
                levelNum == 1 -> 4
                levelNum <= 9 -> 2
                else -> 1
            }
            assertEquals(level.parMoves + expectedMargin, level.maxMoves)
            assertEquals(0, level.crystalCount)
            assertEquals(
                "Level $levelNum must have 0 pre-lit sanctuaries at start",
                0,
                PuzzleEngine.countPoweredSanctuaries(level.initialCells)
            )

            val emptyCount = level.initialCells.count { it.type == TileType.EMPTY }
            assertEquals("Level $levelNum must have 0 empty cells", 0, emptyCount)

            val obstacleCount = level.initialCells.count { it.type == TileType.OBSTACLE }
            assertEquals("Level $levelNum must have 0 obstacles", 0, obstacleCount)

            val decoyPipeCount = level.initialCells.count { !it.isPartOfSolution && it.type.isRotatable }
            assertTrue(
                "Level $levelNum must fill all non-path tiles with realistic rotatable decoys (decoys=$decoyPipeCount)",
                decoyPipeCount >= level.gridSize
            )

            if (level.isBossLevel) {
                val bossIndex = levelNum / 50
                val expectedGridSize = when {
                    bossIndex <= 2 -> 9
                    bossIndex <= 5 -> 10
                    bossIndex <= 12 -> 11
                    else -> 12
                }
                assertEquals("Boss $levelNum grid size", expectedGridSize, level.gridSize)
                assertTrue("Boss $levelNum should require >= 30 exact moves", level.maxMoves >= 30)
                val teeSolutionCount = level.initialCells.count {
                    it.isPartOfSolution && it.type == TileType.TEE
                }
                assertTrue("Boss $levelNum must fork via TEE junctions (got $teeSolutionCount)", teeSolutionCount >= 2)
            }

            assertTrue(
                "Level $levelNum sanity check: all-rotations reachability must reach all sanctuaries",
                areAllSanctuariesReachableUnderAnyRotation(level.gridSize, level.initialCells, cutIdx = -1)
            )

            val intermediateSolutionIndices = level.initialCells.indices.filter { idx ->
                val c = level.initialCells[idx]
                c.isPartOfSolution &&
                    c.type != TileType.SOURCE &&
                    c.type != TileType.SANCTUARY
            }
            val minIntermediate = if (level.gridSize <= 5) 5 else 8
            assertTrue(
                "Level $levelNum must have substantial path (got ${intermediateSolutionIndices.size}, sol=${level.initialCells.count { it.isPartOfSolution }}, maxMoves=${level.maxMoves})",
                intermediateSolutionIndices.size >= minIntermediate
            )

            for (cutIdx in intermediateSolutionIndices) {
                assertFalse(
                    "Level $levelNum has an alternate path bypassing solution tile index $cutIdx!",
                    areAllSanctuariesReachableUnderAnyRotation(level.gridSize, level.initialCells, cutIdx = cutIdx)
                )
            }
        }
    }

    @Test
    fun `level 1 interactive finger guide solves level 1 step by step in exact parMoves`() {
        val level1 = PuzzleEngine.generateLevel(1)
        assertEquals(5, level1.gridSize)
        assertEquals(level1.parMoves + 4, level1.maxMoves)

        var cells = level1.initialCells
        var taps = 0
        while (!PuzzleEngine.isSolved(cells)) {
            val nextIdx = PuzzleEngine.nextGuidedTileIndex(level1.gridSize, cells)
            assertNotNull("Finger guide must always return a tile before Level 1 is solved (tap $taps)", nextIdx)
            cells = PuzzleEngine.rotateTile(level1.gridSize, cells, nextIdx!!)!!
            taps++
            assertTrue("Finger guide exceeded maxMoves ($taps > ${level1.maxMoves})", taps <= level1.maxMoves)
        }

        assertEquals("Finger guide should solve Level 1 in exact parMoves", level1.parMoves, taps)
        assertNull("Finger guide must disappear once Level 1 is solved", PuzzleEngine.nextGuidedTileIndex(level1.gridSize, cells))
    }

    /**
     * Adversarial reachability proof across all possible tile rotations:
     * - CORNER / TEE / CROSS / SOURCE / SANCTUARY are allowed to connect any subset of their 4 sides.
     * - STRAIGHT tiles can only connect UP<->DOWN (vertical channel) OR LEFT<->RIGHT (horizontal channel),
     *   never orthogonal corners.
     * - OBSTACLE, EMPTY, and cutIdx block all flow.
     */
    private fun areAllSanctuariesReachableUnderAnyRotation(
        gridSize: Int,
        cells: List<PuzzleCell>,
        cutIdx: Int
    ): Boolean {
        val sourceIdx = cells.indexOfFirst { it.type == TileType.SOURCE }
        if (sourceIdx == -1 || sourceIdx == cutIdx) return false

        // State id encodes (cellIdx * 2 + channel), where:
        // channel 0 = vertical / omnidirectional; channel 1 = horizontal (only distinct for STRAIGHT).
        fun channelFor(idx: Int, incomingDir: Direction): Int {
            return if (cells[idx].type == TileType.STRAIGHT) {
                if (incomingDir == Direction.UP || incomingDir == Direction.DOWN) 0 else 1
            } else 0
        }

        fun allowedExitDirs(idx: Int, channel: Int): List<Direction> {
            return when (cells[idx].type) {
                TileType.OBSTACLE, TileType.EMPTY -> emptyList()
                TileType.STRAIGHT -> if (channel == 0) {
                    listOf(Direction.UP, Direction.DOWN)
                } else {
                    listOf(Direction.LEFT, Direction.RIGHT)
                }
                else -> Direction.entries
            }
        }

        val visited = BooleanArray(cells.size * 2)
        val queue = ArrayDeque<Int>()
        visited[sourceIdx * 2] = true
        queue.add(sourceIdx * 2)

        while (queue.isNotEmpty()) {
            val state = queue.removeFirst()
            val idx = state / 2
            val channel = state % 2
            if (idx == cutIdx) continue

            val cell = cells[idx]
            for (dir in allowedExitDirs(idx, channel)) {
                val nr = cell.row + dir.dRow
                val nc = cell.col + dir.dCol
                if (nr !in 0 until gridSize || nc !in 0 until gridSize) continue
                val nIdx = nr * gridSize + nc
                if (nIdx == cutIdx) continue
                val nType = cells[nIdx].type
                if (nType == TileType.OBSTACLE || nType == TileType.EMPTY) continue

                val nextChan = channelFor(nIdx, dir.opposite())
                val nextState = nIdx * 2 + nextChan
                if (!visited[nextState]) {
                    visited[nextState] = true
                    queue.add(nextState)
                }
            }
        }

        return cells.indices.filter { cells[it].type == TileType.SANCTUARY }.all { sIdx ->
            visited[sIdx * 2] || visited[sIdx * 2 + 1]
        }
    }
}
