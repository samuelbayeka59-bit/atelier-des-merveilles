package com.example.data.model

import kotlin.math.abs
import kotlin.random.Random

enum class Direction(val dRow: Int, val dCol: Int) {
    UP(-1, 0),
    RIGHT(0, 1),
    DOWN(1, 0),
    LEFT(0, -1);

    fun opposite(): Direction = when (this) {
        UP -> DOWN
        RIGHT -> LEFT
        DOWN -> UP
        LEFT -> RIGHT
    }

    fun rotateCW(steps: Int): Direction {
        val values = entries
        return values[(ordinal + (steps % 4) + 4) % 4]
    }
}

enum class TileType {
    EMPTY,
    SOURCE,
    SANCTUARY,
    STRAIGHT,
    CORNER,
    TEE,
    CROSS,
    OBSTACLE;

    fun baseConnections(): Set<Direction> = when (this) {
        EMPTY, OBSTACLE -> emptySet()
        SOURCE, SANCTUARY, CROSS -> setOf(Direction.UP, Direction.RIGHT, Direction.DOWN, Direction.LEFT)
        STRAIGHT -> setOf(Direction.UP, Direction.DOWN)
        CORNER -> setOf(Direction.UP, Direction.RIGHT)
        TEE -> setOf(Direction.UP, Direction.RIGHT, Direction.DOWN)
    }

    fun connectionsAt(rotation: Int): Set<Direction> {
        if (this == EMPTY || this == OBSTACLE) return emptySet()
        if (this == SOURCE || this == SANCTUARY || this == CROSS) return baseConnections()
        val r = ((rotation % 4) + 4) % 4
        return baseConnections().map { it.rotateCW(r) }.toSet()
    }

    val isRotatable: Boolean
        get() = this == STRAIGHT || this == CORNER || this == TEE
}

data class PuzzleCell(
    val row: Int,
    val col: Int,
    val type: TileType,
    val rotation: Int,
    val solvedRotation: Int,
    val isLocked: Boolean = false,
    val isPartOfSolution: Boolean = false,
    val hasCrystal: Boolean = false,
    val isPowered: Boolean = false,
    val isMandatoryCrystal: Boolean = false,
    val isFixedAnchor: Boolean = false
) {
    fun connections(): Set<Direction> = type.connectionsAt(rotation)
}

data class PuzzleLevel(
    val levelNumber: Int,
    val worldNumber: Int,
    val isBossLevel: Boolean,
    val isFantasticLevel: Boolean = false,
    val title: String,
    val gridSize: Int,
    val parMoves: Int,
    val maxMoves: Int,
    val baseRewardPoints: Long,
    val sanctuaryCount: Int,
    val crystalCount: Int,
    val timeLimitSeconds: Int = 0,
    val initialCells: List<PuzzleCell>
)

object PuzzleEngine {

    private data class Coord(val r: Int, val c: Int)

    private data class LabyrinthBlueprint(
        val source: Coord,
        val sanctuaries: List<Coord>,
        val treeNodes: Set<Coord>,
        val adj: Map<Coord, Set<Direction>>,
        val obstacles: Set<Coord>,
        val straightShields: Set<Coord>,
        val decoys: Set<Coord>,
        val decoyComponents: List<DecoyComponent>,
        val teeCount: Int,
        val maxStraightRun: Int,
        val qualityScore: Int
    )

    private data class DecoyComponent(
        val anchor: Coord?,
        val cells: Set<Coord>,
        val pipeMap: Map<Coord, Pair<TileType, Int>>
    )

    fun generateLevel(levelNumber: Int): PuzzleLevel {
        val clampedLevel = levelNumber.coerceIn(1, WorldCatalog.TOTAL_LEVELS)
        val worldNumber = WorldCatalog.worldForLevel(clampedLevel).number
        val isBoss = WorldCatalog.isBossLevel(clampedLevel)
        val isFantastic = WorldCatalog.isFantasticLevel(clampedLevel)

        // Level 1: interactive finger-guided onboarding (5x5, approachable start, +5 moves margin)
        if (clampedLevel == 1) {
            return generateOnboardingLevel(clampedLevel, worldNumber)
        }

        if (isFantastic) {
            val fantasticIndex = clampedLevel - WorldCatalog.FANTASTIC_START_LEVEL + 1
            val fGridSize = if (fantasticIndex <= 2_000) 11 else 12
            val fSanctuaries = 6
            val fMinTreeNodes = if (fGridSize == 11) 38 else 43
            val fMinMoves = if (isBoss) {
                if (fGridSize == 11) 56 else 64
            } else {
                if (fGridSize == 11) 58 else 66
            }
            val fCrystalTarget = when {
                fantasticIndex <= 2_500 -> 3
                fantasticIndex <= 6_000 -> 4
                fantasticIndex <= 8_500 -> 5
                else -> 6
            }
            val fFixedAnchors = if (fantasticIndex <= 4_000) 2 else 3
            return generateProLabyrinthLevel(
                clampedLevel = clampedLevel,
                worldNumber = worldNumber,
                isBoss = isBoss,
                isFantastic = true,
                gridSize = fGridSize,
                targetSanctuaries = fSanctuaries,
                minTreeNodes = fMinTreeNodes,
                maxObstacles = 0,
                minMoves = fMinMoves,
                moveMargin = if (isBoss) 1 else 0,
                mandatoryCrystalTarget = fCrystalTarget,
                fixedAnchorTarget = fFixedAnchors
            )
        }

        if (isBoss) {
            // Boss of World W prepares the player for World W+1 normal levels:
            // Boss W keeps moveMargin = 1 with deep winding labyrinths and multi-trap deception!
            val bossIndex = (clampedLevel / WorldCatalog.LEVELS_PER_WORLD).coerceAtLeast(1)
            val bossGridSize: Int
            val bossSanctuaries: Int
            val bossMinTreeNodes: Int
            val bossMinMoves: Int
            when {
                bossIndex == 1 -> {
                    bossGridSize = 8
                    bossSanctuaries = 5
                    bossMinTreeNodes = 22
                    bossMinMoves = 33
                }
                bossIndex <= 4 -> {
                    bossGridSize = 9
                    bossSanctuaries = 5
                    bossMinTreeNodes = 27
                    bossMinMoves = 40 + (bossIndex - 2) * 2
                }
                bossIndex <= 24 -> {
                    bossGridSize = 10
                    bossSanctuaries = 5
                    bossMinTreeNodes = 32
                    bossMinMoves = 46 + (bossIndex - 5) / 4
                }
                bossIndex <= 119 -> {
                    bossGridSize = 11
                    bossSanctuaries = 5
                    bossMinTreeNodes = 37
                    bossMinMoves = 54 + (bossIndex - 25) / 16
                }
                else -> {
                    bossGridSize = 12
                    bossSanctuaries = 6
                    bossMinTreeNodes = 42
                    bossMinMoves = 62 + ((bossIndex - 120) / 100).coerceAtMost(8)
                }
            }
            return generateProLabyrinthLevel(
                clampedLevel = clampedLevel,
                worldNumber = worldNumber,
                isBoss = true,
                isFantastic = false,
                gridSize = bossGridSize,
                targetSanctuaries = bossSanctuaries,
                minTreeNodes = bossMinTreeNodes,
                maxObstacles = 0,
                minMoves = bossMinMoves,
                moveMargin = 1,
                mandatoryCrystalTarget = 0,
                fixedAnchorTarget = 0
            )
        }

        // Progressive campaign difficulty (Worlds 1..800):
        // High tree density, winding routes, and deceptive Sanctuary traps require minutes of deep deduction.
        val gridSize: Int
        val targetSanctuaries: Int
        val minTreeNodes: Int
        val minMoves: Int
        val moveMargin: Int

        when {
            clampedLevel <= 3 -> {
                gridSize = 5
                targetSanctuaries = 3
                minTreeNodes = 10
                minMoves = 13
                moveMargin = 4
            }
            clampedLevel <= 9 -> {
                gridSize = 6
                targetSanctuaries = 3
                minTreeNodes = 14
                minMoves = 18
                moveMargin = 4
            }
            clampedLevel <= 24 -> {
                gridSize = 7
                targetSanctuaries = 4
                minTreeNodes = 18
                minMoves = 25
                moveMargin = 3
            }
            clampedLevel < 50 -> {
                gridSize = 8
                targetSanctuaries = 4
                minTreeNodes = 22
                minMoves = 32
                moveMargin = 3
            }
            worldNumber == 2 -> {
                gridSize = 8
                targetSanctuaries = 5
                minTreeNodes = 23
                minMoves = 35
                moveMargin = 3
            }
            worldNumber <= 5 -> {
                gridSize = 9
                targetSanctuaries = 5
                minTreeNodes = 28
                minMoves = 42
                moveMargin = 3
            }
            worldNumber <= 25 -> {
                gridSize = 10
                targetSanctuaries = 5
                minTreeNodes = 32
                minMoves = 48
                moveMargin = 2
            }
            worldNumber <= 120 -> {
                gridSize = 11
                targetSanctuaries = 6
                minTreeNodes = 38
                minMoves = 56
                moveMargin = 2
            }
            else -> {
                gridSize = 12
                targetSanctuaries = 6
                minTreeNodes = 43
                minMoves = 64
                moveMargin = 2
            }
        }

        return generateProLabyrinthLevel(
            clampedLevel = clampedLevel,
            worldNumber = worldNumber,
            isBoss = false,
            isFantastic = false,
            gridSize = gridSize,
            targetSanctuaries = targetSanctuaries,
            minTreeNodes = minTreeNodes,
            maxObstacles = 0,
            minMoves = minMoves,
            moveMargin = moveMargin,
            mandatoryCrystalTarget = 0,
            fixedAnchorTarget = 0
        )
    }

    private fun generateOnboardingLevel(clampedLevel: Int, worldNumber: Int): PuzzleLevel {
        val gridSize = 5
        val bp = findBestLabyrinthBlueprint(
            seedBase = clampedLevel * 104729L + 7919L,
            gridSize = gridSize,
            targetSanctuaries = 2,
            minTreeNodes = 8,
            maxObstacles = 0,
            minMoves = 7,
            isBoss = false,
            maxAttempts = 48
        )
        return materializeLevel(
            clampedLevel = clampedLevel,
            worldNumber = worldNumber,
            isBoss = false,
            isFantastic = false,
            gridSize = gridSize,
            bp = bp,
            minMoves = 7,
            moveMargin = 5,
            isGuidedLevel1 = true,
            mandatoryCrystalTarget = 0,
            fixedAnchorTarget = 0
        )
    }

    private fun generateProLabyrinthLevel(
        clampedLevel: Int,
        worldNumber: Int,
        isBoss: Boolean,
        isFantastic: Boolean,
        gridSize: Int,
        targetSanctuaries: Int,
        minTreeNodes: Int,
        maxObstacles: Int,
        minMoves: Int,
        moveMargin: Int,
        mandatoryCrystalTarget: Int,
        fixedAnchorTarget: Int
    ): PuzzleLevel {
        val maxAttempts = when {
            gridSize >= 11 -> 24
            gridSize >= 9 -> 22
            isBoss || gridSize >= 8 -> 20
            else -> 18
        }
        val bp = findBestLabyrinthBlueprint(
            seedBase = clampedLevel * 104729L + 7919L,
            gridSize = gridSize,
            targetSanctuaries = targetSanctuaries,
            minTreeNodes = minTreeNodes,
            maxObstacles = maxObstacles,
            minMoves = minMoves,
            isBoss = isBoss || isFantastic,
            maxAttempts = maxAttempts
        )
        return materializeLevel(
            clampedLevel = clampedLevel,
            worldNumber = worldNumber,
            isBoss = isBoss,
            isFantastic = isFantastic,
            gridSize = gridSize,
            bp = bp,
            minMoves = minMoves,
            moveMargin = moveMargin,
            isGuidedLevel1 = false,
            mandatoryCrystalTarget = mandatoryCrystalTarget,
            fixedAnchorTarget = fixedAnchorTarget
        )
    }

    internal var lastDebugStats: String = ""

    private fun findBestLabyrinthBlueprint(
        seedBase: Long,
        gridSize: Int,
        targetSanctuaries: Int,
        minTreeNodes: Int,
        maxObstacles: Int,
        minMoves: Int,
        isBoss: Boolean,
        maxAttempts: Int
    ): LabyrinthBlueprint {
        var bestBlueprint: LabyrinthBlueprint? = null
        val desiredTees = if (isBoss || gridSize >= 8) 3 else if (targetSanctuaries >= 3) 2 else 1
        val requiredPossibleMoves = if (isBoss) minMoves else (minMoves - 2).coerceAtLeast(0)
        val counts = IntArray(8)

        // Pass 1: Deep winding trees (uses strict pinch first, then relaxes & repairs with STRAIGHT shields)
        val pass1Cap = maxAttempts.coerceAtMost(16)
        for (attempt in 0 until pass1Cap) {
            val rng = Random(seedBase + attempt * 4999L)
            val candidate = tryBuildLabyrinthBlueprint(
                gridSize = gridSize,
                targetSanctuaries = targetSanctuaries,
                minTreeNodes = minTreeNodes,
                maxObstaclesHardCap = maxObstacles,
                minTeeCount = if (isBoss || gridSize >= 7) 2 else 1,
                minPossibleMoves = requiredPossibleMoves,
                useOppositeBranching = (attempt % 2 == 0),
                useEdgeAnchoredSource = (attempt % 3 == 1),
                strictPinchGuard = (attempt < pass1Cap / 4),
                allowZeroObstacleRepair = (attempt >= pass1Cap / 4),
                debugCounts = counts,
                rng = rng
            ) ?: continue

            if (bestBlueprint == null || candidate.qualityScore > bestBlueprint.qualityScore) {
                bestBlueprint = candidate
            }

            if (attempt >= 4 &&
                candidate.obstacles.isEmpty() &&
                candidate.sanctuaries.size >= targetSanctuaries &&
                candidate.teeCount >= desiredTees &&
                candidate.maxStraightRun <= 3 &&
                candidate.treeNodes.size >= minTreeNodes
            ) {
                return bestBlueprint
            }
        }

        // Pass 2: Constructive Incremental Exact-Oracle builder (verifies passesAllStraightCheck at every step!)
        if (bestBlueprint == null || bestBlueprint.obstacles.isNotEmpty() || bestBlueprint.sanctuaries.size < targetSanctuaries) {
            val minRequiredForGrid = 1 + targetSanctuaries + (if (gridSize <= 5) 5 else 8)
            val targetNodes = minTreeNodes.coerceAtLeast(minRequiredForGrid)
            val requiredTees = if (isBoss || gridSize >= 7) 2 else if (targetSanctuaries >= 3) 1 else 0
            for (rescue in 0 until 12) {
                val rng = Random(seedBase + (maxAttempts + rescue) * 7919L)
                val candidate = tryBuildIncrementalUniqueTree(
                    gridSize = gridSize,
                    targetSanctuaries = targetSanctuaries,
                    minTreeNodes = targetNodes,
                    minTeeCount = requiredTees,
                    minPossibleMoves = requiredPossibleMoves,
                    rng = rng
                ) ?: continue
                if (bestBlueprint == null ||
                    bestBlueprint.obstacles.isNotEmpty() ||
                    candidate.sanctuaries.size > bestBlueprint.sanctuaries.size ||
                    (candidate.sanctuaries.size == bestBlueprint.sanctuaries.size && candidate.qualityScore > bestBlueprint.qualityScore)
                ) {
                    bestBlueprint = candidate
                }
                if (rescue >= 2 &&
                    candidate.obstacles.isEmpty() &&
                    candidate.sanctuaries.size >= targetSanctuaries &&
                    candidate.teeCount >= desiredTees
                ) {
                    return bestBlueprint
                }
            }
        }

        lastDebugStats = "leaves=${counts[0]},nodes=${counts[1]},deg=${counts[2]},movesTee=${counts[3]},pass1Obs=${counts[4]},allStrFail=${counts[5]},sealDecoyCap=${counts[7]}"
        return bestBlueprint?.takeIf { it.obstacles.isEmpty() }
            ?: buildGuaranteedMultiBranchBlueprint(gridSize, targetSanctuaries, minMoves, Random(seedBase))
    }

    private fun materializeLevel(
        clampedLevel: Int,
        worldNumber: Int,
        isBoss: Boolean,
        isFantastic: Boolean,
        gridSize: Int,
        bp: LabyrinthBlueprint,
        minMoves: Int,
        moveMargin: Int,
        isGuidedLevel1: Boolean,
        mandatoryCrystalTarget: Int,
        fixedAnchorTarget: Int
    ): PuzzleLevel {
        val rng = Random(clampedLevel * 131071L + 9973L)
        val sourceNeighbors = Direction.entries.mapNotNull { d ->
            val nr = bp.source.r + d.dRow
            val nc = bp.source.c + d.dCol
            if (nr in 0 until gridSize && nc in 0 until gridSize) Coord(nr, nc) else null
        }.toSet()

        // Fantastic Mode unique mechanics:
        // 1. Fixed Arcane Anchors: 2-3 intermediate solution conduits are pre-aligned and sealed in obsidian runes.
        // 2. Mandatory Arcane Crystal Relays: 3-6 solution nodes hold energy crystals that must ALL be powered!
        val intermediateSolutionCoords = bp.treeNodes
            .filter { it != bp.source && it !in bp.sanctuaries && it !in sourceNeighbors }
            .shuffled(rng)
        val fixedAnchorCoords: Set<Coord> = if (isFantastic && fixedAnchorTarget > 0) {
            intermediateSolutionCoords
                .filter { coord ->
                    val dirs = bp.adj[coord] ?: emptySet()
                    resolveTileForDirections(dirs).first.isRotatable
                }
                .take(fixedAnchorTarget)
                .toSet()
        } else {
            emptySet()
        }
        val mandatoryCrystalCoords: Set<Coord> = if (isFantastic && mandatoryCrystalTarget > 0) {
            intermediateSolutionCoords
                .filter { it !in fixedAnchorCoords }
                .ifEmpty { intermediateSolutionCoords }
                .take(mandatoryCrystalTarget)
                .toSet()
        } else {
            emptySet()
        }

        val decoyLookup = mutableMapOf<Coord, Pair<DecoyComponent, Pair<TileType, Int>>>()
        for (comp in bp.decoyComponents) {
            for ((coord, pipe) in comp.pipeMap) {
                decoyLookup[coord] = comp to pipe
            }
        }

        // Never give away a free solved SOURCE arm on real puzzles (levels >= 2)!
        val sourceSolutionArmToLight: Coord? = null

        val cells = MutableList(gridSize * gridSize) { idx ->
            val r = idx / gridSize
            val c = idx % gridSize
            val coord = Coord(r, c)
            when {
                coord == bp.source -> PuzzleCell(
                    row = r, col = c, type = TileType.SOURCE,
                    rotation = 0, solvedRotation = 0, isLocked = true,
                    isPartOfSolution = true
                )
                coord in bp.sanctuaries -> PuzzleCell(
                    row = r, col = c, type = TileType.SANCTUARY,
                    rotation = 0, solvedRotation = 0, isLocked = true,
                    isPartOfSolution = true
                )
                coord in bp.obstacles -> PuzzleCell(
                    row = r, col = c, type = TileType.OBSTACLE,
                    rotation = 0, solvedRotation = 0, isLocked = true,
                    isPartOfSolution = false
                )
                coord in bp.straightShields -> {
                    // Orthogonal L-corner decoy: rendered as a real rotatable STRAIGHT conduit
                    // (can NEVER connect two orthogonal sides, zero obstacle giveaway!)
                    PuzzleCell(
                        row = r,
                        col = c,
                        type = TileType.STRAIGHT,
                        rotation = rng.nextInt(2),
                        solvedRotation = 0,
                        isLocked = false,
                        isPartOfSolution = false,
                        hasCrystal = false
                    )
                }
                coord in bp.treeNodes -> {
                    val dirs = bp.adj[coord] ?: emptySet()
                    val (tileType, solvedRot) = resolveTileForDirections(dirs)
                    val isAnchor = coord in fixedAnchorCoords
                    val isCrystal = coord in mandatoryCrystalCoords
                    PuzzleCell(
                        row = r,
                        col = c,
                        type = tileType,
                        rotation = solvedRot,
                        solvedRotation = solvedRot,
                        isLocked = !tileType.isRotatable || isAnchor,
                        isPartOfSolution = true,
                        hasCrystal = isCrystal,
                        isMandatoryCrystal = isCrystal,
                        isFixedAnchor = isAnchor
                    )
                }
                else -> {
                    val info = decoyLookup[coord]
                    val (decoyType, alignedRot) = info?.second ?: (TileType.CORNER to rng.nextInt(4))
                    val compAnchor = info?.first?.anchor

                    val hardDecoys = clampedLevel >= 2
                    val startRot = if (decoyType.isRotatable) {
                        when {
                            compAnchor == bp.source && coord in sourceNeighbors -> {
                                val pct = if (hardDecoys) 78 else 55
                                if (rng.nextInt(100) < pct) alignedRot else (alignedRot + rng.nextInt(1, 4)) % 4
                            }
                            compAnchor == bp.source -> {
                                val pct = if (hardDecoys) 68 else 42
                                if (rng.nextInt(100) < pct) alignedRot else (alignedRot + rng.nextInt(1, 4)) % 4
                            }
                            else -> {
                                val pct = if (hardDecoys) 46 else 24
                                if (rng.nextInt(100) < pct) alignedRot else (alignedRot + rng.nextInt(1, 4)) % 4
                            }
                        }
                    } else 0

                    PuzzleCell(
                        row = r,
                        col = c,
                        type = decoyType,
                        rotation = startRot,
                        solvedRotation = alignedRot,
                        isLocked = !decoyType.isRotatable,
                        isPartOfSolution = false,
                        hasCrystal = false
                    )
                }
            }
        }

        // Scramble non-locked rotatable solution tiles aggressively to force multi-minute deduction
        val scrambleChance = if (isGuidedLevel1) 90 else 98
        for (i in cells.indices) {
            val cell = cells[i]
            if (!cell.isPartOfSolution || !cell.type.isRotatable || cell.isLocked) continue
            val coord = Coord(cell.row, cell.col)
            if (coord in sourceNeighbors) {
                if (coord == sourceSolutionArmToLight) {
                    cells[i] = cell.copy(rotation = cell.solvedRotation)
                } else {
                    val dirToSource = directionBetween(coord, bp.source)
                    val disconnectedRots = (0..3).filter { r ->
                        r != cell.solvedRotation && dirToSource !in cell.type.connectionsAt(r)
                    }
                    val chosen = if (disconnectedRots.isNotEmpty()) {
                        disconnectedRots.maxByOrNull { rotationsToMatch(it, cell.solvedRotation, cell.type) }!!
                    } else {
                        (cell.solvedRotation + 1) % 4
                    }
                    cells[i] = cell.copy(rotation = chosen)
                }
            } else if (rng.nextInt(100) < scrambleChance) {
                val scrambleSteps = when (cell.type) {
                    TileType.STRAIGHT -> 1
                    else -> if (!isGuidedLevel1) {
                        when (rng.nextInt(6)) {
                            0, 1, 2 -> 1 // 3 CW taps required!
                            3, 4 -> 2    // 2 CW taps required!
                            else -> 3    // 1 CW tap required
                        }
                    } else {
                        when (rng.nextInt(6)) {
                            0 -> 3
                            1, 2 -> 2
                            else -> 1
                        }
                    }
                }
                cells[i] = cell.copy(rotation = (cell.solvedRotation + scrambleSteps) % 4)
            }
        }

        if (clampedLevel >= 2 && !isGuidedLevel1) {
            val desiredTraps = when {
                gridSize <= 5 -> 1
                gridSize <= 7 -> 2
                gridSize <= 9 -> 3
                else -> 4
            }
            injectDeceptiveSanctuaryRoutes(
                gridSize = gridSize,
                bp = bp,
                cells = cells,
                targetTrapCount = desiredTraps
            )
        }

        // Guarantee required move complexity & ensure puzzle NEVER starts solved
        var exactMinMoves = cells.sumOf { c ->
            if (c.isPartOfSolution && c.type.isRotatable && !c.isLocked) {
                rotationsToMatch(c.rotation, c.solvedRotation, c.type)
            } else 0
        }
        if (exactMinMoves < minMoves) {
            for (i in cells.indices) {
                val c = cells[i]
                if (c.isPartOfSolution && c.type.isRotatable && !c.isLocked &&
                    rotationsToMatch(c.rotation, c.solvedRotation, c.type) == 0
                ) {
                    val steps = 1 // 1 CW step for STRAIGHT, 3 CW taps needed for CORNER/TEE!
                    cells[i] = c.copy(rotation = (c.solvedRotation + steps) % 4)
                    exactMinMoves += rotationsToMatch(cells[i].rotation, c.solvedRotation, c.type)
                    if (exactMinMoves >= minMoves) break
                }
            }
        }
        if (exactMinMoves < minMoves) {
            for (i in cells.indices) {
                val c = cells[i]
                if (c.isPartOfSolution && !c.isLocked && (c.type == TileType.CORNER || c.type == TileType.TEE)) {
                    val curNeed = rotationsToMatch(c.rotation, c.solvedRotation, c.type)
                    if (curNeed < 3) {
                        val newRot = (c.solvedRotation + 1) % 4
                        cells[i] = c.copy(rotation = newRot)
                        exactMinMoves += (3 - curNeed)
                        if (exactMinMoves >= minMoves) break
                    }
                }
            }
        }

        var evaluated = evaluateConnectivity(gridSize, cells)
        var disconnectPass = 0
        while ((countPoweredSanctuaries(evaluated) > 0 ||
                (mandatoryCrystalCoords.isNotEmpty() && countPoweredCrystals(evaluated) == mandatoryCrystalCoords.size)) &&
            disconnectPass++ < 10
        ) {
            var changed = false
            for (sIdx in evaluated.indices) {
                val sCell = evaluated[sIdx]
                if (sCell.type != TileType.SANCTUARY || !sCell.isPowered) continue
                for (dir in Direction.entries) {
                    val nr = sCell.row + dir.dRow
                    val nc = sCell.col + dir.dCol
                    if (nr !in 0 until gridSize || nc !in 0 until gridSize) continue
                    val nIdx = nr * gridSize + nc
                    val nb = cells[nIdx]
                    if (nb.type.isRotatable && !nb.isLocked && dir.opposite() in nb.connections()) {
                        val currentCount = countPoweredSanctuaries(evaluated)
                        val bestRot = (0..3)
                            .filter { it != nb.rotation }
                            .minWithOrNull(
                                compareBy<Int> { r ->
                                    cells[nIdx] = nb.copy(rotation = r)
                                    countPoweredSanctuaries(evaluateConnectivity(gridSize, cells))
                                }.thenBy { r ->
                                    if (dir.opposite() in nb.type.connectionsAt(r)) 1 else 0
                                }.thenByDescending { r ->
                                    if (nb.isPartOfSolution) rotationsToMatch(r, nb.solvedRotation, nb.type) else 0
                                }
                            )
                        cells[nIdx] = nb
                        if (bestRot != null) {
                            cells[nIdx] = nb.copy(rotation = bestRot)
                            val nextEval = evaluateConnectivity(gridSize, cells)
                            if (countPoweredSanctuaries(nextEval) < currentCount || dir.opposite() !in nb.type.connectionsAt(bestRot)) {
                                evaluated = nextEval
                                changed = true
                                break
                            } else {
                                cells[nIdx] = nb
                            }
                        }
                    }
                }
                if (countPoweredSanctuaries(evaluated) == 0) break
            }
            if (!changed) {
                val currentLit = countPoweredSanctuaries(evaluated)
                val currentCrystals = countPoweredCrystals(evaluated)
                val litSancts = evaluated.filter { it.type == TileType.SANCTUARY && it.isPowered }
                val candidates = evaluated.indices
                    .filter { idx ->
                        val c = evaluated[idx]
                        c.isPowered && c.type.isRotatable && !c.isLocked
                    }
                    .sortedBy { idx ->
                        val c = evaluated[idx]
                        litSancts.minOfOrNull { s -> abs(c.row - s.row) + abs(c.col - s.col) } ?: 99
                    }
                for (cIdx in candidates) {
                    val orig = cells[cIdx]
                    val bestRot = (0..3)
                        .filter { it != orig.rotation }
                        .minWithOrNull(
                            compareBy<Int> { r ->
                                cells[cIdx] = orig.copy(rotation = r)
                                countPoweredSanctuaries(evaluateConnectivity(gridSize, cells))
                            }.thenBy { r ->
                                cells[cIdx] = orig.copy(rotation = r)
                                countPoweredCrystals(evaluateConnectivity(gridSize, cells))
                            }.thenByDescending { r ->
                                if (orig.isPartOfSolution) rotationsToMatch(r, orig.solvedRotation, orig.type) else 0
                            }
                        )
                    cells[cIdx] = orig
                    if (bestRot != null) {
                        cells[cIdx] = orig.copy(rotation = bestRot)
                        val nextEval = evaluateConnectivity(gridSize, cells)
                        if (countPoweredSanctuaries(nextEval) < currentLit ||
                            (currentLit == 0 && countPoweredCrystals(nextEval) < currentCrystals)
                        ) {
                            evaluated = nextEval
                            changed = true
                            break
                        } else {
                            cells[cIdx] = orig
                        }
                    }
                }
            }
            if (!changed) break
        }
        exactMinMoves = cells.sumOf { c ->
            if (c.isPartOfSolution && c.type.isRotatable && !c.isLocked) {
                rotationsToMatch(c.rotation, c.solvedRotation, c.type)
            } else 0
        }
        if (isSolved(evaluated)) {
            for (i in cells.indices) {
                val c = cells[i]
                if (c.isPartOfSolution && c.type.isRotatable && !c.isLocked) {
                    val altRot = (c.solvedRotation + 1) % 4
                    if (c.rotation != altRot) {
                        cells[i] = c.copy(rotation = altRot)
                        evaluated = evaluateConnectivity(gridSize, cells)
                        if (!isSolved(evaluated)) break
                    }
                }
            }
            exactMinMoves = cells.sumOf { c ->
                if (c.isPartOfSolution && c.type.isRotatable && !c.isLocked) {
                    rotationsToMatch(c.rotation, c.solvedRotation, c.type)
                } else 0
            }
        }

        val maxMoves = (exactMinMoves + moveMargin).coerceAtLeast(exactMinMoves)
        // Strictly calibrated level base reward so total points (base + bonuses <= 700 pts max!)
        val scaledWorldBase = 120L + ((worldNumber - 1L).coerceIn(0L, 999L) * 210L) / 999L
        val baseReward = when {
            isBoss && isFantastic -> 440L
            isFantastic -> 340L
            isBoss -> (scaledWorldBase + 100L).coerceAtMost(430L)
            else -> scaledWorldBase.coerceAtMost(330L)
        }
        val fantasticTimeLimit = if (isFantastic) {
            val baseSeconds = if (gridSize <= 11) 180 else 210
            val bossExtra = if (isBoss) 30 else 0
            maxOf(baseSeconds + bossExtra, exactMinMoves * 3 + 30 + bossExtra).coerceAtMost(300)
        } else {
            0
        }

        return PuzzleLevel(
            levelNumber = clampedLevel,
            worldNumber = worldNumber,
            isBossLevel = isBoss,
            isFantasticLevel = isFantastic,
            title = WorldCatalog.levelTitle(clampedLevel),
            gridSize = gridSize,
            parMoves = exactMinMoves,
            maxMoves = maxMoves,
            baseRewardPoints = baseReward,
            sanctuaryCount = bp.sanctuaries.size,
            crystalCount = evaluated.count { it.hasCrystal },
            timeLimitSeconds = fantasticTimeLimit,
            initialCells = evaluated
        )
    }

    /**
     * Builds up to [targetTrapCount] false-friend routes from a 2-port CORNER solution anchor
     * through decoy tiles to a Sanctuary. Taking that path genuinely lights the Sanctuary,
     * but turning the CORNER anchor toward the decoy cuts off at least one other required Sanctuary.
     * Seals sideways decoy leaks around the bridge using STRAIGHT tiles so zero unintended bypasses are created.
     */
    private fun injectDeceptiveSanctuaryRoutes(
        gridSize: Int,
        bp: LabyrinthBlueprint,
        cells: MutableList<PuzzleCell>,
        targetTrapCount: Int
    ) {
        if (targetTrapCount <= 0 || bp.sanctuaries.size < 2) return

        val sanctuarySet = bp.sanctuaries.toSet()
        val parentMap = mutableMapOf<Coord, Coord?>()
        val bfsOrder = mutableListOf<Coord>()
        val q = ArrayDeque<Coord>()
        parentMap[bp.source] = null
        q.add(bp.source)
        while (q.isNotEmpty()) {
            val cur = q.removeFirst()
            bfsOrder.add(cur)
            for (dir in bp.adj[cur].orEmpty()) {
                val nb = Coord(cur.r + dir.dRow, cur.c + dir.dCol)
                if (nb in bp.treeNodes && nb !in parentMap) {
                    parentMap[nb] = cur
                    q.add(nb)
                }
            }
        }

        val downstreamSanctuaries = mutableMapOf<Coord, MutableSet<Coord>>()
        for (node in bfsOrder.asReversed()) {
            val set = mutableSetOf<Coord>()
            if (node in sanctuarySet) set.add(node)
            for (dir in bp.adj[node].orEmpty()) {
                val nb = Coord(node.r + dir.dRow, node.c + dir.dCol)
                if (parentMap[nb] == node) {
                    set.addAll(downstreamSanctuaries[nb].orEmpty())
                }
            }
            downstreamSanctuaries[node] = set
        }

        val usedTrapCells = mutableSetOf<Coord>()
        val trappedSanctuaries = mutableSetOf<Coord>()
        val maxBridgeLen = if (gridSize >= 8) 9 else 7
        var created = 0

        for (anchor in bfsOrder) {
            if (created >= targetTrapCount) break
            if (anchor == bp.source || anchor in sanctuarySet) continue
            val anchorIdx = anchor.r * gridSize + anchor.c
            val anchorCell = cells[anchorIdx]
            if (!anchorCell.isPartOfSolution || anchorCell.isLocked || anchorCell.type != TileType.CORNER) continue

            val parent = parentMap[anchor] ?: continue
            val dParent = directionBetween(anchor, parent)
            val anchorDirs = bp.adj[anchor].orEmpty()
            val dChild = anchorDirs.firstOrNull { it != dParent } ?: continue
            val dTrap = dChild.opposite()
            val startCell = Coord(anchor.r + dTrap.dRow, anchor.c + dTrap.dCol)
            if (startCell.r !in 0 until gridSize || startCell.c !in 0 until gridSize) continue
            if (startCell in bp.treeNodes || startCell in bp.obstacles || startCell in usedTrapCells) continue

            val anchorDownstream = downstreamSanctuaries[anchor].orEmpty()
            if (anchorDownstream.isEmpty()) continue

            val candidateTargets = bp.sanctuaries.filter { s ->
                s !in trappedSanctuaries && (s !in anchorDownstream || anchorDownstream.size >= 2)
            }
            if (candidateTargets.isEmpty()) continue

            var chosenPath: List<Coord>? = null
            var chosenSanctuary: Coord? = null

            for (targetSanctuary in candidateTargets) {
                val visited = mutableSetOf(startCell)
                val prevMap = mutableMapOf<Coord, Coord?>(startCell to null)
                val pathQ = ArrayDeque<Coord>()
                pathQ.add(startCell)

                while (pathQ.isNotEmpty() && chosenPath == null) {
                    val cur = pathQ.removeFirst()
                    val treeNeighbors = Direction.entries.mapNotNull { d ->
                        val nr = cur.r + d.dRow
                        val nc = cur.c + d.dCol
                        if (nr in 0 until gridSize && nc in 0 until gridSize) {
                            val nb = Coord(nr, nc)
                            if (nb in bp.treeNodes) nb else null
                        } else null
                    }.toSet()

                    val touchesTarget = targetSanctuary in treeNeighbors
                    val allowedNeighbors = when {
                        cur == startCell && touchesTarget -> setOf(anchor, targetSanctuary)
                        cur == startCell -> setOf(anchor)
                        touchesTarget -> setOf(targetSanctuary)
                        else -> emptySet()
                    }
                    if (!treeNeighbors.all { it in allowedNeighbors }) continue

                    if (touchesTarget) {
                        val path = mutableListOf<Coord>()
                        var p: Coord? = cur
                        while (p != null) {
                            path.add(p)
                            p = prevMap[p]
                        }
                        path.reverse()
                        if (path.size in 1..maxBridgeLen) {
                            chosenPath = path
                            chosenSanctuary = targetSanctuary
                        }
                        break
                    }

                    if (treeNeighbors.any { it != anchor && cur != startCell }) continue

                    var depth = 0
                    var walk: Coord? = cur
                    while (walk != null) {
                        depth++
                        walk = prevMap[walk]
                    }
                    if (depth >= maxBridgeLen) continue

                    for (d in Direction.entries) {
                        val nr = cur.r + d.dRow
                        val nc = cur.c + d.dCol
                        if (nr !in 0 until gridSize || nc !in 0 until gridSize) continue
                        val nxt = Coord(nr, nc)
                        if (nxt in visited || nxt in bp.treeNodes || nxt in bp.obstacles || nxt in usedTrapCells) continue
                        visited.add(nxt)
                        prevMap[nxt] = cur
                        pathQ.add(nxt)
                    }
                }
                if (chosenPath != null) break
            }

            val bridge = chosenPath ?: continue
            val targetSanctuary = chosenSanctuary ?: continue
            val bridgeSet = bridge.toSet()

            // Collect bridge cells + off-bridge sideways neighbors that need STRAIGHT orientation sealing
            val modifiedBackup = mutableMapOf<Int, PuzzleCell>()
            for (i in bridge.indices) {
                val c = bridge[i]
                val idx = c.r * gridSize + c.c
                modifiedBackup[idx] = cells[idx]
                val inDir = if (i == 0) directionBetween(c, anchor) else directionBetween(c, bridge[i - 1])
                val outDir = if (i == bridge.lastIndex) directionBetween(c, targetSanctuary) else directionBetween(c, bridge[i + 1])
                val (trapType, alignedRot) = resolveTileForDirections(setOf(inDir, outDir))
                // First trap starts pre-aligned so turning anchor lights the false sanctuary right away!
                // Subsequent traps start 0 or 1 tap away so decoy discovery stays rich across the level.
                val startRot = when {
                    created == 0 -> alignedRot
                    i == bridge.lastIndex -> (alignedRot + 3) % 4
                    else -> alignedRot
                }
                cells[idx] = PuzzleCell(
                    row = c.r,
                    col = c.c,
                    type = trapType,
                    rotation = startRot,
                    solvedRotation = alignedRot,
                    isLocked = false,
                    isPartOfSolution = false,
                    hasCrystal = false
                )
            }

            // Seal non-port neighbors of CORNER bridge cells with perpendicular STRAIGHT pipes
            // so energy entering a CORNER bridge tile can never bleed sideways into another treeNode!
            var sealFailed = false
            val bridgePortMap = mutableMapOf<Coord, Set<Direction>>()
            for (i in bridge.indices) {
                val c = bridge[i]
                val inDir = if (i == 0) directionBetween(c, anchor) else directionBetween(c, bridge[i - 1])
                val outDir = if (i == bridge.lastIndex) directionBetween(c, targetSanctuary) else directionBetween(c, bridge[i + 1])
                val portDirs = setOf(inDir, outDir)
                bridgePortMap[c] = portDirs
                val cType = cells[c.r * gridSize + c.c].type
                if (cType == TileType.STRAIGHT) continue
                for (d in Direction.entries) {
                    if (d in portDirs) continue
                    val nr = c.r + d.dRow
                    val nc = c.c + d.dCol
                    if (nr !in 0 until gridSize || nc !in 0 until gridSize) continue
                    val nb = Coord(nr, nc)
                    if (nb in bridgeSet || nb == anchor || nb == targetSanctuary) continue
                    if (nb in bp.treeNodes) {
                        val sDirs = bp.adj[nb].orEmpty()
                        val sType = resolveTileForDirections(sDirs).first
                        if (sType != TileType.STRAIGHT || d.opposite() in sDirs) {
                            sealFailed = true
                            break
                        }
                        continue
                    }
                    if (nb in usedTrapCells) {
                        sealFailed = true
                        break
                    }
                    val nIdx = nb.r * gridSize + nb.c
                    if (cells[nIdx].type != TileType.STRAIGHT) {
                        modifiedBackup.putIfAbsent(nIdx, cells[nIdx])
                        val perpDirs = setOf(d.rotateCW(1), d.rotateCW(3))
                        val (_, perpRot) = resolveTileForDirections(perpDirs)
                        cells[nIdx] = PuzzleCell(
                            row = nb.r,
                            col = nb.c,
                            type = TileType.STRAIGHT,
                            rotation = perpRot,
                            solvedRotation = perpRot,
                            isLocked = false,
                            isPartOfSolution = false,
                            hasCrystal = false
                        )
                    }
                }
                if (sealFailed) break
            }

            val decoyLeft = cells.count { !it.isPartOfSolution && it.type.isRotatable }
            if (sealFailed ||
                decoyLeft < gridSize ||
                !isBridgeStrictlyIsolatedToAnchorAndTarget(gridSize, bp, cells, bridge, bridgePortMap, anchor, targetSanctuary) ||
                !passesCornerPortUniquenessOracle(gridSize, cells)
            ) {
                for ((idx, oldCell) in modifiedBackup) {
                    cells[idx] = oldCell
                }
                continue
            }

            // Bias anchor rotation so player discovers the tempting false route CW right before the true turn!
            val (_, trapAnchorRot) = resolveTileForDirections(setOf(dParent, dTrap))
            val preTrapRot = (trapAnchorRot + 3) % 4
            if (preTrapRot != anchorCell.solvedRotation) {
                cells[anchorIdx] = anchorCell.copy(rotation = preTrapRot)
            }

            usedTrapCells.addAll(bridge)
            trappedSanctuaries.add(targetSanctuary)
            created++
        }
    }

    private fun passesCornerPortUniquenessOracle(
        gridSize: Int,
        cells: List<PuzzleCell>
    ): Boolean {
        val sourceIdx = cells.indexOfFirst { it.type == TileType.SOURCE }
        if (sourceIdx == -1) return false
        val sanctIndices = cells.indices.filter { cells[it].type == TileType.SANCTUARY }
        if (sanctIndices.isEmpty()) return false
        val intermediateIndices = cells.indices.filter { idx ->
            val c = cells[idx]
            c.isPartOfSolution && c.type != TileType.SOURCE && c.type != TileType.SANCTUARY
        }
        val cornerAnchors = intermediateIndices.filter { cells[it].type == TileType.CORNER }
        for (cutIdx in intermediateIndices) {
            if (canReachAllSanctuariesOracle(gridSize, cells, sourceIdx, sanctIndices, cutIdx, -1, 0)) {
                val blocked = cornerAnchors.any { anchorIdx ->
                    anchorIdx != cutIdx && (0..3).none { rot ->
                        canReachAllSanctuariesOracle(gridSize, cells, sourceIdx, sanctIndices, cutIdx, anchorIdx, rot)
                    }
                }
                if (!blocked) return false
            }
        }
        return true
    }

    private fun canReachAllSanctuariesOracle(
        gridSize: Int,
        cells: List<PuzzleCell>,
        sourceIdx: Int,
        sanctIndices: List<Int>,
        cutIdx: Int,
        fixedAnchorIdx: Int,
        fixedAnchorRot: Int
    ): Boolean {
        if (sourceIdx == cutIdx) return false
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
            val exitDirs = if (idx == fixedAnchorIdx) {
                cell.type.connectionsAt(fixedAnchorRot)
            } else {
                when (cell.type) {
                    TileType.OBSTACLE, TileType.EMPTY, TileType.SANCTUARY -> emptyList()
                    TileType.STRAIGHT -> if (channel == 0) {
                        listOf(Direction.UP, Direction.DOWN)
                    } else {
                        listOf(Direction.LEFT, Direction.RIGHT)
                    }
                    else -> Direction.entries
                }
            }
            for (dir in exitDirs) {
                val nr = cell.row + dir.dRow
                val nc = cell.col + dir.dCol
                if (nr !in 0 until gridSize || nc !in 0 until gridSize) continue
                val nIdx = nr * gridSize + nc
                if (nIdx == cutIdx) continue
                val nCell = cells[nIdx]
                if (nCell.type == TileType.OBSTACLE || nCell.type == TileType.EMPTY) continue
                if (nIdx == fixedAnchorIdx && dir.opposite() !in nCell.type.connectionsAt(fixedAnchorRot)) continue
                val nextChan = if (nCell.type == TileType.STRAIGHT) {
                    if (dir.opposite() == Direction.UP || dir.opposite() == Direction.DOWN) 0 else 1
                } else 0
                val nextState = nIdx * 2 + nextChan
                if (!visited[nextState]) {
                    visited[nextState] = true
                    queue.add(nextState)
                }
            }
        }
        return sanctIndices.all { sIdx -> visited[sIdx * 2] || visited[sIdx * 2 + 1] }
    }

    private fun isBridgeStrictlyIsolatedToAnchorAndTarget(
        gridSize: Int,
        bp: LabyrinthBlueprint,
        cells: List<PuzzleCell>,
        bridge: List<Coord>,
        bridgePortMap: Map<Coord, Set<Direction>>,
        anchor: Coord,
        targetSanctuary: Coord
    ): Boolean {
        val totalStates = gridSize * gridSize * 2
        val visited = BooleanArray(totalStates)
        val queue = ArrayDeque<Int>()
        for (c in bridge) {
            val idx = c.r * gridSize + c.c
            if (cells[idx].type == TileType.STRAIGHT) {
                val pDirs = bridgePortMap[c].orEmpty()
                val ch = if (Direction.UP in pDirs || Direction.DOWN in pDirs) 0 else 1
                val st = idx * 2 + ch
                if (!visited[st]) {
                    visited[st] = true
                    queue.add(st)
                }
            } else {
                val st = idx * 2
                if (!visited[st]) {
                    visited[st] = true
                    queue.add(st)
                }
            }
        }
        val touchedTreeNodes = mutableSetOf<Coord>()
        while (queue.isNotEmpty()) {
            val state = queue.removeFirst()
            val idx = state / 2
            val channel = state % 2
            val cell = cells[idx]
            val coord = Coord(cell.row, cell.col)
            if (coord in bp.treeNodes) {
                touchedTreeNodes.add(coord)
                continue
            }
            val exitDirs = when (cell.type) {
                TileType.OBSTACLE, TileType.EMPTY, TileType.SANCTUARY -> emptyList()
                TileType.STRAIGHT -> if (channel == 0) {
                    listOf(Direction.UP, Direction.DOWN)
                } else {
                    listOf(Direction.LEFT, Direction.RIGHT)
                }
                else -> Direction.entries
            }
            for (dir in exitDirs) {
                val nr = cell.row + dir.dRow
                val nc = cell.col + dir.dCol
                if (nr !in 0 until gridSize || nc !in 0 until gridSize) continue
                val nIdx = nr * gridSize + nc
                val nCell = cells[nIdx]
                if (nCell.type == TileType.OBSTACLE || nCell.type == TileType.EMPTY) continue
                if (Coord(nr, nc) in bp.treeNodes && nCell.type == TileType.STRAIGHT) {
                    // Tree STRAIGHT only leaks along its solved axis!
                    val axis = bp.adj[Coord(nr, nc)].orEmpty()
                    if (dir.opposite() !in axis) continue
                }
                val nextChan = if (nCell.type == TileType.STRAIGHT) {
                    if (dir.opposite() == Direction.UP || dir.opposite() == Direction.DOWN) 0 else 1
                } else 0
                val nextState = nIdx * 2 + nextChan
                if (!visited[nextState]) {
                    visited[nextState] = true
                    queue.add(nextState)
                }
            }
        }
        return touchedTreeNodes == setOf(anchor, targetSanctuary)
    }

    private fun tryBuildLabyrinthBlueprint(
        gridSize: Int,
        targetSanctuaries: Int,
        minTreeNodes: Int,
        maxObstaclesHardCap: Int,
        minTeeCount: Int = 0,
        minPossibleMoves: Int = 0,
        useOppositeBranching: Boolean = true,
        useEdgeAnchoredSource: Boolean = false,
        strictPinchGuard: Boolean = true,
        allowZeroObstacleRepair: Boolean = false,
        debugCounts: IntArray? = null,
        rng: Random
    ): LabyrinthBlueprint? {
        fun neighborsOf(c: Coord): List<Coord> = Direction.entries.mapNotNull { d ->
            val nr = c.r + d.dRow
            val nc = c.c + d.dCol
            if (nr in 0 until gridSize && nc in 0 until gridSize) Coord(nr, nc) else null
        }

        val source = if (useEdgeAnchoredSource) {
            val edgePool = listOf(
                Coord(0, gridSize / 2),
                Coord(gridSize - 1, gridSize / 2),
                Coord(gridSize / 2, 0),
                Coord(gridSize / 2, gridSize - 1),
                Coord(1, gridSize / 2),
                Coord(gridSize / 2, 1)
            )
            edgePool[rng.nextInt(edgePool.size)]
        } else {
            val innerLow = if (gridSize >= 7) 2 else 1
            val innerHigh = gridSize - innerLow
            Coord(rng.nextInt(innerLow, innerHigh), rng.nextInt(innerLow, innerHigh))
        }

        val treeNodes = linkedSetOf(source)
        val treeAdj = mutableMapOf<Coord, MutableSet<Coord>>(source to linkedSetOf())
        val parentMap = mutableMapOf<Coord, Coord?>(source to null)
        val depthMap = mutableMapOf(source to 0)

        fun createsLocalPinch(cand: Coord, strictCornerShields: Boolean): Boolean {
            for (p in neighborsOf(cand)) {
                if (p in treeNodes) continue
                val tDirs = Direction.entries.filter { d ->
                    val nr = p.r + d.dRow
                    val nc = p.c + d.dCol
                    if (nr !in 0 until gridSize || nc !in 0 until gridSize) false
                    else {
                        val nb = Coord(nr, nc)
                        nb in treeNodes || nb == cand
                    }
                }
                // Always forbid 3-way and opposite-side pinches: those are 100% unsealable with 0 obstacles
                if (tDirs.size >= 3) return true
                if (tDirs.size == 2) {
                    val d1 = tDirs[0]
                    val d2 = tDirs[1]
                    if (d1 == d2.opposite()) return true
                    if (strictCornerShields) {
                        val o1 = Coord(p.r + d1.opposite().dRow, p.c + d1.opposite().dCol)
                        val o2 = Coord(p.r + d2.opposite().dRow, p.c + d2.opposite().dCol)
                        for (opp in listOf(o1, o2)) {
                            if (opp.r in 0 until gridSize && opp.c in 0 until gridSize &&
                                opp !in treeNodes && opp != cand
                            ) {
                                val oppTreeCount = neighborsOf(opp).count { it in treeNodes || it == cand }
                                if (oppTreeCount >= 2) return true
                            }
                        }
                    }
                }
            }
            return false
        }

        fun canExtend(from: Coord, next: Coord): Boolean {
            if (next in treeNodes) return false
            if ((treeAdj[from]?.size ?: 0) >= 3) return false
            val touchCount = neighborsOf(next).count { it in treeNodes }
            if (touchCount != 1) return false
            if (createsLocalPinch(next, strictCornerShields = strictPinchGuard)) return false
            return true
        }

        fun straightRunAt(curr: Coord): Int {
            var run = 0
            var node: Coord? = curr
            var prevDir: Direction? = null
            while (node != null) {
                val p = parentMap[node] ?: break
                val dir = directionBetween(p, node)
                if (prevDir == null) {
                    prevDir = dir
                    run = 1
                } else if (dir == prevDir) {
                    run++
                } else {
                    break
                }
                node = p
            }
            return run
        }

        fun scoreStep(from: Coord, next: Coord, targetQuad: Coord): Int {
            val parent = parentMap[from]
            val incomingDir = if (parent != null) directionBetween(parent, from) else null
            val outDir = directionBetween(from, next)
            val run = straightRunAt(from)

            var s = 0
            if (incomingDir != null) {
                s += if (outDir != incomingDir) {
                    if (run >= 2) 18 else 8
                } else {
                    if (run >= 2) -24 else 4
                }
            }

            // Strongly forbid opposite-side pinches (same row or same col at distance 2 across an empty cell)
            // and 3-way pinches because only those require stone obstacles!
            val oppositePinches = neighborsOf(next).count { pinchCell ->
                pinchCell != from && pinchCell !in treeNodes &&
                    neighborsOf(pinchCell).any { other ->
                        other in treeNodes && other != next &&
                            (other.r == next.r || other.c == next.c)
                    }
            }
            s -= oppositePinches * 52

            val threeWayPinches = neighborsOf(next).count { pinchCell ->
                pinchCell != from && pinchCell !in treeNodes &&
                    neighborsOf(pinchCell).count { it in treeNodes } >= 2
            }
            s -= threeWayPinches * 36

            // Strongly penalize unobstructed full-grid row/col sightlines to non-adjacent tree nodes
            // so branches don't face each other across gaps and become unsealable under 0 obstacles
            val stepDir = directionBetween(from, next)
            var lineOfSightHits = 0
            for (d in Direction.entries) {
                if (d == stepDir.opposite()) continue
                for (dist in 2 until gridSize) {
                    val cr = next.r + d.dRow * dist
                    val cc = next.c + d.dCol * dist
                    if (cr !in 0 until gridSize || cc !in 0 until gridSize) break
                    val probe = Coord(cr, cc)
                    if (probe in treeNodes) {
                        lineOfSightHits++
                        break
                    }
                }
            }
            s -= lineOfSightHits * 42

            // Diagonal corner adjacency is much safer because STRAIGHT decoy shields handle it cleanly
            val diagonalCornerPinches = neighborsOf(next).count { pinchCell ->
                pinchCell != from && pinchCell !in treeNodes &&
                    neighborsOf(pinchCell).any { other ->
                        other in treeNodes && other != next &&
                            other.r != next.r && other.c != next.c
                    }
            }
            s -= diagonalCornerPinches * 6

            val distNow = manhattan(from, targetQuad)
            val distNext = manhattan(next, targetQuad)
            if (distNext < distNow) s += 5 else if (distNext > distNow) s += 1

            // Prefer growing 1 cell inside the grid edge so the outer rim becomes 0-obstacle valveShield decoys
            val onEdge = next.r == 0 || next.r == gridSize - 1 || next.c == 0 || next.c == gridSize - 1
            val insetRim = next.r == 1 || next.r == gridSize - 2 || next.c == 1 || next.c == gridSize - 2
            if (onEdge) s -= 6 else if (insetRim) s += 6

            return s + rng.nextInt(5)
        }

        val corners = if (useOppositeBranching) {
            val firstCorner = Coord(
                if (rng.nextBoolean()) 0 else gridSize - 1,
                if (rng.nextBoolean()) 0 else gridSize - 1
            )
            val oppCorner = Coord(gridSize - 1 - firstCorner.r, gridSize - 1 - firstCorner.c)
            val diagCornerA = Coord(firstCorner.r, oppCorner.c)
            val diagCornerB = Coord(oppCorner.r, firstCorner.c)
            listOf(firstCorner, oppCorner, diagCornerA, diagCornerB)
        } else {
            listOf(
                Coord(0, 0),
                Coord(0, gridSize - 1),
                Coord(gridSize - 1, 0),
                Coord(gridSize - 1, gridSize - 1)
            ).shuffled(rng)
        }

        data class ActiveHead(var node: Coord, val target: Coord, var remaining: Int)

        val heads = mutableListOf<ActiveHead>()
        val initialNeighbors = if (useOppositeBranching) {
            val firstDir = Direction.entries.shuffled(rng).firstOrNull { d ->
                val nr = source.r + d.dRow
                val nc = source.c + d.dCol
                nr in 0 until gridSize && nc in 0 until gridSize
            }
            buildList {
                if (firstDir != null) {
                    add(Coord(source.r + firstDir.dRow, source.c + firstDir.dCol))
                    val oppDir = firstDir.opposite()
                    val or = source.r + oppDir.dRow
                    val oc = source.c + oppDir.dCol
                    if (or in 0 until gridSize && oc in 0 until gridSize) {
                        add(Coord(or, oc))
                    } else {
                        neighborsOf(source).firstOrNull { it !in this }?.let { add(it) }
                    }
                }
            }
        } else {
            neighborsOf(source).shuffled(rng).take(2)
        }
        for ((idx, nb) in initialNeighbors.withIndex()) {
            if (canExtend(source, nb)) {
                treeNodes.add(nb)
                treeAdj.getOrPut(source) { linkedSetOf() }.add(nb)
                treeAdj.getOrPut(nb) { linkedSetOf() }.add(source)
                parentMap[nb] = source
                depthMap[nb] = 1
                heads.add(ActiveHead(nb, corners[idx % corners.size], rng.nextInt(gridSize + 2, gridSize * 2 + 2)))
            }
        }

        var round = 0
        while (heads.any { it.remaining > 0 } && round < gridSize * 10) {
            round++
            for (head in heads.toList()) {
                if (head.remaining <= 0) continue
                val cands = neighborsOf(head.node).filter { canExtend(head.node, it) }
                if (cands.isEmpty()) {
                    head.remaining = 0
                    continue
                }
                val chosen = cands.maxByOrNull { scoreStep(head.node, it, head.target) }!!
                treeNodes.add(chosen)
                treeAdj.getOrPut(head.node) { linkedSetOf() }.add(chosen)
                treeAdj.getOrPut(chosen) { linkedSetOf() }.add(head.node)
                parentMap[chosen] = head.node
                depthMap[chosen] = (depthMap[head.node] ?: 0) + 1
                head.node = chosen
                head.remaining--

                val deg = treeAdj[chosen]?.size ?: 0
                val depth = depthMap[chosen] ?: 0
                if (heads.size < targetSanctuaries + 6 && deg < 3 && depth in 2..(gridSize * 2) && rng.nextInt(100) < 72) {
                    val forkCands = neighborsOf(chosen).filter { canExtend(chosen, it) }
                    if (forkCands.isNotEmpty()) {
                        val forkTarget = corners[(heads.size + rng.nextInt(4)) % corners.size]
                        val forkNext = forkCands.maxByOrNull { scoreStep(chosen, it, forkTarget) }!!
                        treeNodes.add(forkNext)
                        treeAdj.getOrPut(chosen) { linkedSetOf() }.add(forkNext)
                        treeAdj.getOrPut(forkNext) { linkedSetOf() }.add(chosen)
                        parentMap[forkNext] = chosen
                        depthMap[forkNext] = depth + 1
                        heads.add(ActiveHead(forkNext, forkTarget, rng.nextInt(5, gridSize * 2 + 4)))
                    }
                }
            }
        }

        repeat(if (gridSize >= 8 || targetSanctuaries >= 3) 24 else 16) {
            val leafCount = treeNodes.count { it != source && (treeAdj[it]?.size ?: 0) == 1 }
            if (leafCount < targetSanctuaries || treeNodes.size < minTreeNodes + 2) {
                val branchCandidates = treeNodes.filter { node ->
                    val deg = treeAdj[node]?.size ?: 0
                    val depth = depthMap[node] ?: 0
                    deg < 3 && depth in 2..(gridSize * 2 + 4) && neighborsOf(node).any { canExtend(node, it) }
                }
                if (branchCandidates.isNotEmpty()) {
                    val root = branchCandidates[rng.nextInt(branchCandidates.size)]
                    val forkTarget = corners[rng.nextInt(corners.size)]
                    var curr = root
                    repeat(rng.nextInt(5, gridSize * 2 + 2)) {
                        val cands = neighborsOf(curr).filter { canExtend(curr, it) }
                        if (cands.isEmpty()) return@repeat
                        val chosen = cands.maxByOrNull { scoreStep(curr, it, forkTarget) }!!
                        treeNodes.add(chosen)
                        treeAdj.getOrPut(curr) { linkedSetOf() }.add(chosen)
                        treeAdj.getOrPut(chosen) { linkedSetOf() }.add(curr)
                        parentMap[chosen] = curr
                        depthMap[chosen] = (depthMap[curr] ?: 0) + 1
                        curr = chosen
                    }
                }
            }
        }

        val minLeafDepth = if (gridSize >= 9) 5 else if (gridSize >= 7) 4 else 3
        val deepLeaves = treeNodes.filter { node ->
            node != source && (treeAdj[node]?.size ?: 0) == 1 && (depthMap[node] ?: 0) >= minLeafDepth
        }.ifEmpty {
            treeNodes.filter { node ->
                node != source && (treeAdj[node]?.size ?: 0) == 1 && (depthMap[node] ?: 0) >= 2
            }
        }
        val minRequiredSanctuaries = targetSanctuaries
        if (deepLeaves.size < minRequiredSanctuaries) {
            debugCounts?.let { it[0]++ }
            return null
        }

        val selectedSanctuaries = mutableListOf<Coord>()
        val remainingLeaves = deepLeaves.toMutableList()
        while (selectedSanctuaries.size < targetSanctuaries && remainingLeaves.isNotEmpty()) {
            val bestLeaf = remainingLeaves.maxByOrNull { leaf ->
                val d = depthMap[leaf] ?: 0
                val minSpread = if (selectedSanctuaries.isEmpty()) 0 else selectedSanctuaries.minOf { manhattan(it, leaf) }
                (d * 2) + (minSpread * 4) + rng.nextInt(2)
            }!!
            selectedSanctuaries.add(bestLeaf)
            remainingLeaves.remove(bestLeaf)
        }

        val sanctuarySet = selectedSanctuaries.toSet()
        var pruned = true
        while (pruned) {
            pruned = false
            val toDrop = treeNodes.filter { node ->
                node != source && node !in sanctuarySet && (treeAdj[node]?.size ?: 0) <= 1
            }
            if (toDrop.isNotEmpty()) {
                pruned = true
                for (dead in toDrop) {
                    treeNodes.remove(dead)
                    val nbrs = treeAdj.remove(dead).orEmpty()
                    for (nb in nbrs) {
                        treeAdj[nb]?.remove(dead)
                    }
                }
            }
        }

        if (treeNodes.size < minTreeNodes) {
            debugCounts?.let { it[1]++ }
            return null
        }
        if (treeNodes.any { (treeAdj[it]?.size ?: 0) > 3 }) {
            debugCounts?.let { it[2]++ }
            return null
        }

        val dirAdj = mutableMapOf<Coord, Set<Direction>>()
        for (node in treeNodes) {
            dirAdj[node] = treeAdj[node].orEmpty().map { nb -> directionBetween(node, nb) }.toSet()
        }

        var maxStraightRun = 0
        for (node in treeNodes) {
            val dirs = dirAdj[node].orEmpty()
            for (d in dirs) {
                var run = 0
                var curr = node
                while (true) {
                    val nxt = Coord(curr.r + d.dRow, curr.c + d.dCol)
                    if (nxt in treeNodes && d.opposite() in dirAdj[nxt].orEmpty()) {
                        run++
                        curr = nxt
                    } else break
                }
                if (run > maxStraightRun) maxStraightRun = run
            }
        }

        val teeCount = treeNodes.count { node ->
            node != source && node !in sanctuarySet && (dirAdj[node]?.size ?: 0) == 3
        }
        val cornerCount = treeNodes.count { node ->
            node != source && node !in sanctuarySet &&
                (dirAdj[node]?.size ?: 0) == 2 &&
                resolveTileForDirections(dirAdj[node]!!).first == TileType.CORNER
        }
        val intermediateCount = treeNodes.count { it != source && it !in sanctuarySet }
        val straightCount = (intermediateCount - teeCount - cornerCount).coerceAtLeast(0)
        val maxPossibleMoves = (teeCount + cornerCount) * 3 + straightCount
        if (teeCount < minTeeCount || maxPossibleMoves < minPossibleMoves) {
            debugCounts?.let { it[3]++ }
            return null
        }

        // Fast exact 0-obstacle theoretical check BEFORE expensive pocket partitioning:
        // If even ALL non-tree tiles being STRAIGHT allows a bypass, reject in <0.05ms!
        if (maxObstaclesHardCap == 0 && !passesAllStraightCheck(gridSize, source, selectedSanctuaries, treeNodes, dirAdj)) {
            debugCounts?.let { it[5]++ }
            return null
        }

        val rawPartition = partitionDecoyPockets(
            gridSize = gridSize,
            source = source,
            sanctuaries = selectedSanctuaries,
            treeNodes = treeNodes,
            treeAdj = treeAdj,
            rng = rng
        )
        val partition = if (rawPartition.obstacles.isEmpty()) {
            rawPartition
        } else if (allowZeroObstacleRepair && maxObstaclesHardCap == 0 && rawPartition.obstacles.size <= gridSize * 4) {
            trySealZeroObstacles(
                gridSize = gridSize,
                source = source,
                sanctuaries = selectedSanctuaries,
                treeNodes = treeNodes,
                dirAdj = dirAdj,
                partition = rawPartition,
                debugCounts = debugCounts
            ) ?: return null
        } else {
            debugCounts?.let { it[4]++ }
            return null
        }

        val obstacles = partition.obstacles
        val straightShields = partition.straightShields
        val decoys = partition.decoys
        val decoyComponents = partition.decoyComponents

        if (obstacles.size > maxObstaclesHardCap ||
            decoys.size < maxOf(3, gridSize / 2) ||
            (decoys.size + straightShields.size) < gridSize
        ) {
            debugCounts?.let { it[6]++ }
            return null
        }
        val sourceConnectedDecoySize = decoyComponents
            .filter { it.anchor == source }
            .sumOf { it.cells.size }
        val sanctuariesGuardedByDecoys = selectedSanctuaries.count { s ->
            neighborsOf(s).count { it in decoys || it in straightShields } >= 2
        }

        val qualityScore = (selectedSanctuaries.size * 30) +
            (teeCount * 24) +
            (cornerCount * 6) +
            (sourceConnectedDecoySize * 5) +
            (sanctuariesGuardedByDecoys * 16) +
            treeNodes.size -
            (obstacles.size * 40) -
            (maxStraightRun * 14)

        return LabyrinthBlueprint(
            source = source,
            sanctuaries = selectedSanctuaries,
            treeNodes = treeNodes,
            adj = dirAdj,
            obstacles = obstacles,
            straightShields = straightShields,
            decoys = decoys,
            decoyComponents = decoyComponents,
            teeCount = teeCount,
            maxStraightRun = maxStraightRun,
            qualityScore = qualityScore
        )
    }

    private data class PartitionResult(
        val obstacles: Set<Coord>,
        val straightShields: Set<Coord>,
        val decoys: Set<Coord>,
        val decoyComponents: List<DecoyComponent>
    )

    private fun partitionDecoyPockets(
        gridSize: Int,
        source: Coord,
        sanctuaries: List<Coord>,
        treeNodes: Set<Coord>,
        treeAdj: Map<Coord, Set<Coord>>,
        rng: Random
    ): PartitionResult {
        val sanctuarySet = sanctuaries.toSet()
        fun neighborsOf(cell: Coord): List<Coord> = Direction.entries.mapNotNull { d ->
            val nr = cell.r + d.dRow
            val nc = cell.c + d.dCol
            if (nr in 0 until gridSize && nc in 0 until gridSize) Coord(nr, nc) else null
        }

        // Identify STRAIGHT solution tiles and their active flow axis.
        // Under any rotation, a STRAIGHT tile NEVER turns 90 deg: flow entering perpendicular
        // to its solution axis passes straight across to the opposite side without touching T!
        val straightTreeAxis = mutableMapOf<Coord, Set<Direction>>()
        for (node in treeNodes) {
            if (node == source || node in sanctuarySet) continue
            val nbrs = treeAdj[node].orEmpty()
            if (nbrs.size == 2) {
                val dirs = nbrs.map { directionBetween(node, it) }.toSet()
                val (tileType, _) = resolveTileForDirections(dirs)
                if (tileType == TileType.STRAIGHT) {
                    straightTreeAxis[node] = dirs
                }
            }
        }

        val obstacles = mutableSetOf<Coord>()
        val cornerShields = mutableSetOf<Coord>()
        val valveShields = mutableSetOf<Coord>()
        val valveShieldDir = mutableMapOf<Coord, Direction>()
        val shieldAxes = mutableMapOf<Coord, Pair<Direction, Direction>>()
        val assigned = BooleanArray(gridSize * gridSize)
        for (t in treeNodes) {
            assigned[t.r * gridSize + t.c] = true
        }

        // Phase A: Classify cells directly adjacent to >= 2 leaking tree connections
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                val coord = Coord(r, c)
                val idx = r * gridSize + c
                if (assigned[idx]) continue
                val tDirs = Direction.entries.filter { d ->
                    val nr = r + d.dRow
                    val nc = c + d.dCol
                    if (nr !in 0 until gridSize || nc !in 0 until gridSize) false
                    else {
                        val nb = Coord(nr, nc)
                        if (nb !in treeNodes) false
                        else {
                            val sAxis = straightTreeAxis[nb]
                            // If nb is a STRAIGHT in T whose axis is perpendicular to d.opposite(),
                            // nb does NOT leak T into coord!
                            sAxis == null || d.opposite() in sAxis
                        }
                    }
                }
                if (tDirs.size >= 3) {
                    assigned[idx] = true
                    obstacles.add(coord)
                } else if (tDirs.size == 2) {
                    val d1 = tDirs[0]
                    val d2 = tDirs[1]
                    if (d1 == d2.opposite()) {
                        assigned[idx] = true
                        obstacles.add(coord)
                    } else {
                        val o1Coord = Coord(r + d1.opposite().dRow, c + d1.opposite().dCol)
                        val o2Coord = Coord(r + d2.opposite().dRow, c + d2.opposite().dCol)
                        if (o1Coord in cornerShields || o2Coord in cornerShields) {
                            assigned[idx] = true
                            obstacles.add(coord)
                        } else {
                            assigned[idx] = true
                            cornerShields.add(coord)
                            shieldAxes[coord] = d1 to d2
                        }
                    }
                }
            }
        }

        // Follow STRAIGHT-only relays (across perpendicular STRAIGHT treeNodes or cornerShields)
        // to see whether a step from `fromCell` in `dir` hits a leaking treeNode or another pocket cell.
        fun traceChannel(fromCell: Coord, dir: Direction): Pair<Coord?, Boolean> {
            var cur = Coord(fromCell.r + dir.dRow, fromCell.c + dir.dCol)
            var stepDir = dir
            var steps = 0
            while (cur.r in 0 until gridSize && cur.c in 0 until gridSize && steps++ < gridSize * 2) {
                if (cur in obstacles) return null to false
                if (cur in cornerShields) {
                    val (d1, d2) = shieldAxes[cur]!!
                    val enterFrom = stepDir.opposite()
                    if (enterFrom == d1.opposite()) {
                        return Coord(cur.r + d1.dRow, cur.c + d1.dCol) to true
                    } else if (enterFrom == d2.opposite()) {
                        return Coord(cur.r + d2.dRow, cur.c + d2.dCol) to true
                    } else {
                        return null to false
                    }
                }
                if (cur in treeNodes) {
                    val sAxis = straightTreeAxis[cur]
                    return if (sAxis != null && stepDir.opposite() !in sAxis) {
                        // Crosses STRAIGHT tree tile perpendicularly without leaking into T!
                        cur = Coord(cur.r + stepDir.dRow, cur.c + stepDir.dCol)
                        continue
                    } else {
                        cur to true
                    }
                }
                if (cur in valveShields) {
                    val dT = valveShieldDir[cur]!!
                    if (stepDir.opposite() == dT || stepDir.opposite() == dT.opposite()) {
                        return null to false
                    }
                    cur = Coord(cur.r + stepDir.dRow, cur.c + stepDir.dCol)
                    continue
                }
                return cur to false
            }
            return null to false
        }

        fun directTreeContactsOf(cell: Coord): Set<Coord> {
            val contacts = mutableSetOf<Coord>()
            for (d in Direction.entries) {
                val (target, isTree) = traceChannel(cell, d)
                if (isTree && target != null) {
                    contacts.add(target)
                }
            }
            return contacts
        }

        fun isLeakingTreeContact(cell: Coord, fromDirTowardCell: Direction): Boolean {
            if (cell !in treeNodes) return false
            val sAxis = straightTreeAxis[cell]
            return sAxis == null || fromDirTowardCell in sAxis
        }

        fun tryMakeValveShield(cutCell: Coord, blockedTreeNode: Coord): Boolean {
            val directTreeDirs = Direction.entries.filter { d ->
                val nr = cutCell.r + d.dRow
                val nc = cutCell.c + d.dCol
                if (nr !in 0 until gridSize || nc !in 0 until gridSize) false
                else isLeakingTreeContact(Coord(nr, nc), d.opposite())
            }
            if (directTreeDirs.size != 1) return false
            val dT = directTreeDirs[0]
            if (Coord(cutCell.r + dT.dRow, cutCell.c + dT.dCol) != blockedTreeNode) return false

            val dOpp = dT.opposite()
            val perp1 = dT.rotateCW(1)
            val perp2 = dT.rotateCW(3)
            val maxRayLen = gridSize

            // Walk a straight 1..maxRayLen ray in direction dOpp until hitting OOB or obstacle
            val ray = mutableListOf<Coord>()
            var cur = cutCell
            var sealed = false
            while (ray.size < maxRayLen) {
                if (cur.r !in 0 until gridSize || cur.c !in 0 until gridSize || cur in obstacles) {
                    sealed = true
                    break
                }
                if (cur in cornerShields || cur in treeNodes) {
                    sealed = false
                    break
                }
                if (cur in valveShields) {
                    val nextAfter = Coord(cur.r + dOpp.dRow, cur.c + dOpp.dCol)
                    sealed = valveShieldDir[cur] == dT ||
                        nextAfter.r !in 0 until gridSize ||
                        nextAfter.c !in 0 until gridSize
                    break
                }

                // Perpendicular neighbors of cur: if either side is OOB, the orthogonal axis is dead-ended!
                val c1 = Coord(cur.r + perp1.dRow, cur.c + perp1.dCol)
                val c2 = Coord(cur.r + perp2.dRow, cur.c + perp2.dCol)
                val c1In = c1.r in 0 until gridSize && c1.c in 0 until gridSize
                val c2In = c2.r in 0 until gridSize && c2.c in 0 until gridSize
                var perpSafe = true
                if (c1In && c2In) {
                    for (pc in listOf(c1, c2)) {
                        if (pc in cornerShields) {
                            perpSafe = false
                            break
                        }
                        val dirToPc = directionBetween(cur, pc)
                        if (isLeakingTreeContact(pc, dirToPc.opposite())) {
                            perpSafe = false
                            break
                        }
                        if (pc in valveShields && valveShieldDir[pc] != dT) {
                            perpSafe = false
                            break
                        }
                    }
                }
                if (!perpSafe) {
                    sealed = false
                    break
                }

                ray.add(cur)
                cur = Coord(cur.r + dOpp.dRow, cur.c + dOpp.dCol)
                if (cur.r !in 0 until gridSize || cur.c !in 0 until gridSize || cur in obstacles) {
                    sealed = true
                    break
                }
            }
            if (!sealed || ray.isEmpty()) return false

            for (rCell in ray) {
                assigned[rCell.r * gridSize + rCell.c] = true
                valveShields.add(rCell)
                valveShieldDir[rCell] = dT
            }
            return true
        }

        // Phase B: Partition unassigned pockets cleanly so each pocket touches <= 1 tree node (or 2 adjacent tree nodes)
        val finalComponents = mutableListOf<Pair<Coord?, Set<Coord>>>()
        var safetyIter = gridSize * gridSize + 4
        while (safetyIter-- > 0) {
            finalComponents.clear()
            val visited = BooleanArray(gridSize * gridSize)
            var splitPerformed = false

            for (r in 0 until gridSize) {
                for (c in 0 until gridSize) {
                    val startIdx = r * gridSize + c
                    if (assigned[startIdx] || visited[startIdx]) continue
                    val comp = linkedSetOf<Coord>()
                    val q = ArrayDeque<Coord>()
                    val start = Coord(r, c)
                    visited[startIdx] = true
                    q.add(start)
                    while (q.isNotEmpty()) {
                        val curr = q.removeFirst()
                        comp.add(curr)
                        for (d in Direction.entries) {
                            val (target, isTree) = traceChannel(curr, d)
                            if (!isTree && target != null) {
                                val tIdx = target.r * gridSize + target.c
                                if (!assigned[tIdx] && !visited[tIdx]) {
                                    visited[tIdx] = true
                                    q.add(target)
                                }
                            }
                        }
                    }

                    val touchToBorder = mutableMapOf<Coord, MutableSet<Coord>>()
                    for (cell in comp) {
                        for (t in directTreeContactsOf(cell)) {
                            touchToBorder.getOrPut(t) { linkedSetOf() }.add(cell)
                        }
                    }

                    val isShortcutFreePocket = when (touchToBorder.size) {
                        0, 1 -> true
                        2 -> {
                            val keys = touchToBorder.keys.toList()
                            val a = keys[0]
                            val b = keys[1]
                            b in treeAdj[a].orEmpty()
                        }
                        else -> false
                    }

                    if (isShortcutFreePocket) {
                        val anchor = when {
                            source in touchToBorder -> source
                            else -> touchToBorder.keys.firstOrNull { it !in sanctuarySet } ?: touchToBorder.keys.firstOrNull()
                        }
                        finalComponents.add(anchor to comp)
                    } else {
                        // Step 1: Always check EVERY tree contact on this pocket for a 0-obstacle valveShield ray first!
                        val sortedTouches = touchToBorder.entries.sortedBy { (t, border) ->
                            val keepWeight = when {
                                t == source -> 3
                                t in sanctuarySet -> 2
                                else -> 0
                            }
                            border.size * 4 + keepWeight
                        }
                        var placedValve = false
                        for ((t, border) in sortedTouches) {
                            val candSorted = border.sortedBy { cand ->
                                val dT = Direction.entries.firstOrNull { d ->
                                    val nr = cand.r + d.dRow
                                    val nc = cand.c + d.dCol
                                    nr in 0 until gridSize && nc in 0 until gridSize && Coord(nr, nc) == t
                                }
                                val dOpp = dT?.opposite()
                                // Prefer shortest distance to grid boundary
                                when (dOpp) {
                                    Direction.UP -> cand.r
                                    Direction.DOWN -> (gridSize - 1) - cand.r
                                    Direction.LEFT -> cand.c
                                    Direction.RIGHT -> (gridSize - 1) - cand.c
                                    null -> 99
                                }
                            }
                            if (candSorted.any { cand -> tryMakeValveShield(cand, t) }) {
                                placedValve = true
                                break
                            }
                        }
                        if (!placedValve) {
                            val dropT = sortedTouches.first().key
                            val candidates = touchToBorder[dropT]!!
                            var bestArtCut: Coord? = null
                            if (candidates.size >= 2 && comp.size in 3..64) {
                                var bestMaxSubContacts = touchToBorder.size
                                for (art in comp) {
                                    val subVisited = HashSet<Coord>(comp.size)
                                    subVisited.add(art)
                                    var worstContacts = 0
                                    var splitsCleanly = false
                                    for (seed in comp) {
                                        if (seed in subVisited) continue
                                        val subQ = ArrayDeque<Coord>()
                                        val subContacts = mutableSetOf<Coord>()
                                        subVisited.add(seed)
                                        subQ.add(seed)
                                        while (subQ.isNotEmpty()) {
                                            val cur = subQ.removeFirst()
                                            subContacts.addAll(directTreeContactsOf(cur))
                                            for (d in Direction.entries) {
                                                val (target, isTree) = traceChannel(cur, d)
                                                if (!isTree && target != null && target in comp && target !in subVisited) {
                                                    subVisited.add(target)
                                                    subQ.add(target)
                                                }
                                            }
                                        }
                                        if (subContacts.size > worstContacts) worstContacts = subContacts.size
                                        splitsCleanly = true
                                    }
                                    if (splitsCleanly && worstContacts < bestMaxSubContacts) {
                                        bestMaxSubContacts = worstContacts
                                        bestArtCut = art
                                    }
                                }
                            }

                            val cutCell = bestArtCut ?: candidates.minByOrNull { cand ->
                                neighborsOf(cand).count { !assigned[it.r * gridSize + it.c] }
                            }!!
                            assigned[cutCell.r * gridSize + cutCell.c] = true
                            obstacles.add(cutCell)
                        }
                        splitPerformed = true
                        break
                    }
                }
                if (splitPerformed) break
            }
            if (!splitPerformed) break
        }

        val allDecoys = mutableSetOf<Coord>()
        val decoyComponents = finalComponents.map { (anchor, compCells) ->
            allDecoys.addAll(compCells)
            buildDecoyComponent(
                gridSize = gridSize,
                anchor = anchor,
                compCells = compCells,
                obstacles = obstacles,
                sanctuaries = sanctuaries,
                source = source,
                rng = rng
            )
        }
        val allShields = (cornerShields + valveShields).toSet()
        return PartitionResult(
            obstacles = obstacles,
            straightShields = allShields,
            decoys = allDecoys,
            decoyComponents = decoyComponents
        )
    }

    private fun buildDecoyComponent(
        gridSize: Int,
        anchor: Coord?,
        compCells: Set<Coord>,
        obstacles: Set<Coord>,
        sanctuaries: List<Coord>,
        source: Coord,
        rng: Random
    ): DecoyComponent {
        fun compNeighbors(c: Coord): List<Coord> = Direction.entries.mapNotNull { d ->
            val nr = c.r + d.dRow
            val nc = c.c + d.dCol
            val nb = Coord(nr, nc)
            if (nr in 0 until gridSize && nc in 0 until gridSize && nb in compCells) nb else null
        }

        val adj = mutableMapOf<Coord, MutableSet<Direction>>()
        for (c in compCells) adj[c] = mutableSetOf()

        val start = if (anchor != null) {
            compCells.filter { manhattan(it, anchor) == 1 }
                .minByOrNull { c -> sanctuaries.minOf { manhattan(c, it) } }
                ?: compCells.first()
        } else {
            compCells.minByOrNull { c -> sanctuaries.minOf { manhattan(c, it) } } ?: compCells.first()
        }

        if (anchor != null && manhattan(start, anchor) == 1) {
            adj[start]!!.add(directionBetween(start, anchor))
        }

        val visited = mutableSetOf(start)
        fun dfs(curr: Coord) {
            val nbrs = compNeighbors(curr).sortedBy { nb ->
                val minSanct = sanctuaries.minOf { manhattan(nb, it) }
                minSanct + rng.nextInt(4)
            }
            for (nb in nbrs) {
                if (nb !in visited && (adj[curr]?.size ?: 0) < 3) {
                    visited.add(nb)
                    val d = directionBetween(curr, nb)
                    adj[curr]!!.add(d)
                    adj[nb]!!.add(d.opposite())
                    dfs(nb)
                }
            }
        }
        dfs(start)

        // Make sure every decoy tile points only at valid in-grid non-obstacle cells so fake branches
        // blend seamlessly into neighboring pipes, sanctuaries, and source
        val pipeMap = mutableMapOf<Coord, Pair<TileType, Int>>()
        for (cell in compCells) {
            val dirs = adj[cell]!!.toMutableSet()
            val validDirs = Direction.entries.filter { d ->
                val nr = cell.r + d.dRow
                val nc = cell.c + d.dCol
                nr in 0 until gridSize && nc in 0 until gridSize && Coord(nr, nc) !in obstacles
            }

            if (dirs.isEmpty()) {
                val target = sanctuaries.minByOrNull { manhattan(cell, it) } ?: source
                val best = validDirs.minByOrNull { d ->
                    val nxt = Coord(cell.r + d.dRow, cell.c + d.dCol)
                    manhattan(nxt, target)
                } ?: Direction.UP
                dirs.add(best)
            }
            if (dirs.size == 1) {
                val existing = dirs.first()
                val turnDirs = validDirs.filter { it != existing && it != existing.opposite() }.shuffled(rng)
                val oppDir = validDirs.firstOrNull { it == existing.opposite() }
                val picked = when {
                    turnDirs.isNotEmpty() && rng.nextInt(5) != 0 -> turnDirs.first()
                    oppDir != null -> oppDir
                    turnDirs.isNotEmpty() -> turnDirs.first()
                    else -> Direction.entries.first { it != existing && it != existing.opposite() }
                }
                dirs.add(picked)
            }
            if (dirs.size == 2 && validDirs.size >= 3 && rng.nextInt(100) < 32) {
                val extra = validDirs.firstOrNull { it !in dirs }
                if (extra != null) dirs.add(extra)
            }
            while (dirs.size > 3) {
                dirs.remove(dirs.last())
            }
            pipeMap[cell] = resolveTileForDirections(dirs)
        }

        return DecoyComponent(
            anchor = anchor,
            cells = compCells,
            pipeMap = pipeMap
        )
    }

    /**
     * Converts any leftover obstacle placeholders into normal rotatable STRAIGHT tiles and
     * runs the exact adversarial reachability check to convert turning bottleneck decoys
     * into STRAIGHT tiles until 0 bypasses exist for every intermediate solution tile.
     */
    private fun passesAllStraightCheck(
        gridSize: Int,
        source: Coord,
        sanctuaries: List<Coord>,
        treeNodes: Set<Coord>,
        dirAdj: Map<Coord, Set<Direction>>
    ): Boolean {
        val typesArr = Array(gridSize * gridSize) { TileType.STRAIGHT }
        val isSolution = BooleanArray(gridSize * gridSize)
        val sourceIdx = source.r * gridSize + source.c
        val sanctIndices = sanctuaries.map { it.r * gridSize + it.c }.toSet()

        for (node in treeNodes) {
            val idx = node.r * gridSize + node.c
            isSolution[idx] = true
            typesArr[idx] = when (node) {
                source -> TileType.SOURCE
                in sanctuaries -> TileType.SANCTUARY
                else -> resolveTileForDirections(dirAdj[node].orEmpty()).first
            }
        }
        val intermediateIndices = (0 until gridSize * gridSize).filter { idx ->
            isSolution[idx] && idx != sourceIdx && idx !in sanctIndices
        }
        for (cutIdx in intermediateIndices) {
            if (scoreCutWitness(gridSize, sourceIdx, sanctIndices, isSolution, typesArr, cutIdx).first != null) {
                return false
            }
        }
        return true
    }

    private fun scoreCutWitness(
        gridSize: Int,
        sourceIdx: Int,
        sanctIndices: Set<Int>,
        isSolution: BooleanArray,
        typesArr: Array<TileType>,
        cutIdx: Int
    ): Pair<List<Int>?, Int> {
        val totalStates = typesArr.size * 2
        val visited = BooleanArray(totalStates)
        val parent = IntArray(totalStates) { -1 }
        val q = ArrayDeque<Int>()
        visited[sourceIdx * 2] = true
        q.add(sourceIdx * 2)
        var visitedCount = 1

        while (q.isNotEmpty()) {
            val state = q.removeFirst()
            val idx = state / 2
            val channel = state % 2
            if (idx == cutIdx) continue
            val r = idx / gridSize
            val c = idx % gridSize
            val exitDirs = when (typesArr[idx]) {
                TileType.OBSTACLE, TileType.EMPTY -> emptyList()
                TileType.STRAIGHT -> if (channel == 0) {
                    listOf(Direction.UP, Direction.DOWN)
                } else {
                    listOf(Direction.LEFT, Direction.RIGHT)
                }
                else -> Direction.entries
            }
            for (d in exitDirs) {
                val nr = r + d.dRow
                val nc = c + d.dCol
                if (nr !in 0 until gridSize || nc !in 0 until gridSize) continue
                val nIdx = nr * gridSize + nc
                if (nIdx == cutIdx) continue
                val nType = typesArr[nIdx]
                if (nType == TileType.OBSTACLE || nType == TileType.EMPTY) continue
                val nextChan = if (nType == TileType.STRAIGHT) {
                    if (d.opposite() == Direction.UP || d.opposite() == Direction.DOWN) 0 else 1
                } else 0
                val nextState = nIdx * 2 + nextChan
                if (!visited[nextState]) {
                    visited[nextState] = true
                    parent[nextState] = state
                    q.add(nextState)
                    visitedCount++
                }
            }
        }

        val reachableSancts = sanctIndices.count { sIdx -> visited[sIdx * 2] || visited[sIdx * 2 + 1] }
        if (reachableSancts < sanctIndices.size) return null to (reachableSancts * 1000 + visitedCount)

        val decoyCandidates = linkedSetOf<Int>()
        for (sIdx in sanctIndices) {
            var cur = if (visited[sIdx * 2]) sIdx * 2 else sIdx * 2 + 1
            while (cur != -1) {
                val cellIdx = cur / 2
                if (!isSolution[cellIdx] && typesArr[cellIdx] != TileType.STRAIGHT) {
                    decoyCandidates.add(cellIdx)
                }
                cur = parent[cur]
            }
        }
        return decoyCandidates.toList() to (reachableSancts * 1000 + visitedCount)
    }

    /**
     * Converts any leftover obstacle placeholders into normal rotatable STRAIGHT tiles and
     * runs the exact adversarial reachability check to convert turning bottleneck decoys
     * into STRAIGHT tiles until 0 bypasses exist for every intermediate solution tile.
     */
    private fun trySealZeroObstacles(
        gridSize: Int,
        source: Coord,
        sanctuaries: List<Coord>,
        treeNodes: Set<Coord>,
        dirAdj: Map<Coord, Set<Direction>>,
        partition: PartitionResult,
        debugCounts: IntArray? = null
    ): PartitionResult? {
        val shieldSet = (partition.straightShields + partition.obstacles).toMutableSet()
        val tileTypes = Array(gridSize * gridSize) { TileType.CORNER }
        val isSolution = BooleanArray(gridSize * gridSize)

        val sourceIdx = source.r * gridSize + source.c
        val sanctIndices = sanctuaries.map { it.r * gridSize + it.c }.toSet()

        for (node in treeNodes) {
            val idx = node.r * gridSize + node.c
            isSolution[idx] = true
            tileTypes[idx] = when (node) {
                source -> TileType.SOURCE
                in sanctuaries -> TileType.SANCTUARY
                else -> resolveTileForDirections(dirAdj[node].orEmpty()).first
            }
        }
        val intermediateIndices = (0 until gridSize * gridSize).filter { idx ->
            isSolution[idx] && idx != sourceIdx && idx !in sanctIndices
        }

        // Populate rich decoy types from partition
        for (s in shieldSet) {
            tileTypes[s.r * gridSize + s.c] = TileType.STRAIGHT
        }
        for (comp in partition.decoyComponents) {
            for ((cell, pipe) in comp.pipeMap) {
                val idx = cell.r * gridSize + cell.c
                if (cell !in shieldSet && !isSolution[idx]) {
                    tileTypes[idx] = pipe.first
                }
            }
        }

        // Monotonic forward sweep: guaranteed to converge because passesAllStraightCheck already passed!
        var checkPos = 0
        while (checkPos < intermediateIndices.size) {
            val failingCutIdx = intermediateIndices[checkPos]
            val (witness, _) = scoreCutWitness(gridSize, sourceIdx, sanctIndices, isSolution, tileTypes, failingCutIdx)
            if (witness == null) {
                checkPos++
                continue
            }
            if (witness.isEmpty()) {
                debugCounts?.let { it[5]++ }
                return null
            }

            val prioritized = witness.sortedBy { idx ->
                val r = idx / gridSize
                val c = idx % gridSize
                val touchesSolution = Direction.entries.any { d ->
                    val nr = r + d.dRow
                    val nc = c + d.dCol
                    nr in 0 until gridSize && nc in 0 until gridSize && isSolution[nr * gridSize + nc]
                }
                val onEdge = r == 0 || r == gridSize - 1 || c == 0 || c == gridSize - 1
                when {
                    touchesSolution && onEdge -> 0
                    touchesSolution -> 1
                    onEdge -> 2
                    else -> 3
                }
            }.take(8)

            var chosenIdx = prioritized.first()
            var bestScore = Int.MAX_VALUE
            for (candIdx in prioritized) {
                val prevType = tileTypes[candIdx]
                tileTypes[candIdx] = TileType.STRAIGHT
                val (afterWitness, afterScore) = scoreCutWitness(gridSize, sourceIdx, sanctIndices, isSolution, tileTypes, failingCutIdx)
                tileTypes[candIdx] = prevType
                if (afterWitness == null) {
                    chosenIdx = candIdx
                    break
                }
                if (afterScore < bestScore) {
                    bestScore = afterScore
                    chosenIdx = candIdx
                }
            }
            tileTypes[chosenIdx] = TileType.STRAIGHT
            shieldSet.add(Coord(chosenIdx / gridSize, chosenIdx % gridSize))
        }

        val updatedDecoys = linkedSetOf<Coord>()
        val updatedComponents = partition.decoyComponents.mapNotNull { comp ->
            val keptCells = comp.cells.filter { it !in shieldSet }.toSet()
            if (keptCells.isEmpty()) null
            else {
                updatedDecoys.addAll(keptCells)
                comp.copy(
                    cells = keptCells,
                    pipeMap = comp.pipeMap.filterKeys { it in keptCells }
                )
            }
        }
        return if (updatedDecoys.size < maxOf(3, gridSize / 2)) {
            debugCounts?.let { it[7]++ }
            null
        } else PartitionResult(
            obstacles = emptySet(),
            straightShields = shieldSet,
            decoys = updatedDecoys,
            decoyComponents = updatedComponents
        )
    }

    /**
     * Builds a dense, multi-corner unique-path spanning tree incrementally by checking
     * `passesAllStraightCheck` after every 1..3-step extension/fork, guaranteeing that
     * every generated tree can be 100% sealed with ZERO stone obstacles and ZERO bypasses.
     */
    private fun tryBuildIncrementalUniqueTree(
        gridSize: Int,
        targetSanctuaries: Int,
        minTreeNodes: Int,
        minTeeCount: Int,
        minPossibleMoves: Int,
        rng: Random
    ): LabyrinthBlueprint? {
        fun neighborsOf(c: Coord): List<Coord> = Direction.entries.mapNotNull { d ->
            val nr = c.r + d.dRow
            val nc = c.c + d.dCol
            if (nr in 0 until gridSize && nc in 0 until gridSize) Coord(nr, nc) else null
        }

        val source = if (rng.nextInt(3) == 0) {
            val edgePool = listOf(
                Coord(0, gridSize / 2),
                Coord(gridSize - 1, gridSize / 2),
                Coord(gridSize / 2, 0),
                Coord(gridSize / 2, gridSize - 1)
            )
            edgePool[rng.nextInt(edgePool.size)]
        } else {
            val low = if (gridSize >= 7) 2 else 1
            val high = gridSize - low
            Coord(rng.nextInt(low, high), rng.nextInt(low, high))
        }

        val treeNodes = linkedSetOf(source)
        val treeAdj = mutableMapOf<Coord, MutableSet<Coord>>(source to linkedSetOf())

        fun createsOppositePinch(currTree: Set<Coord>, cand: Coord): Boolean {
            for (p in neighborsOf(cand)) {
                if (p in currTree) continue
                val tDirs = Direction.entries.filter { d ->
                    val nr = p.r + d.dRow
                    val nc = p.c + d.dCol
                    if (nr !in 0 until gridSize || nc !in 0 until gridSize) false
                    else {
                        val nb = Coord(nr, nc)
                        nb in currTree || nb == cand
                    }
                }
                if (tDirs.size >= 3) return true
                if (tDirs.size == 2 && tDirs[0] == tDirs[1].opposite()) return true
            }
            return false
        }

        fun tryCommitChain(root: Coord, chain: List<Coord>): Boolean {
            if (chain.isEmpty()) return false
            if ((treeAdj[root]?.size ?: 0) >= 3) return false

            val addedEdges = mutableListOf<Pair<Coord, Coord>>()
            var prev = root
            for (step in chain) {
                if (step.r !in 0 until gridSize || step.c !in 0 until gridSize) {
                    for ((u, v) in addedEdges) {
                        treeAdj[u]?.remove(v)
                        treeAdj[v]?.remove(u)
                    }
                    for (s in addedEdges) treeNodes.remove(s.second)
                    return false
                }
                if (step in treeNodes || neighborsOf(step).count { it in treeNodes } != 1 || createsOppositePinch(treeNodes, step)) {
                    for ((u, v) in addedEdges) {
                        treeAdj[u]?.remove(v)
                        treeAdj[v]?.remove(u)
                    }
                    for (s in addedEdges) treeNodes.remove(s.second)
                    return false
                }
                treeNodes.add(step)
                treeAdj.getOrPut(prev) { linkedSetOf() }.add(step)
                treeAdj.getOrPut(step) { linkedSetOf() }.add(prev)
                addedEdges.add(prev to step)
                prev = step
            }

            val currentLeaves = treeNodes.filter { it != source && (treeAdj[it]?.size ?: 0) == 1 }
            val dirAdj = treeNodes.associateWith { n ->
                treeAdj[n].orEmpty().map { nb -> directionBetween(n, nb) }.toSet()
            }
            val valid = currentLeaves.size <= 1 ||
                passesAllStraightCheck(gridSize, source, currentLeaves, treeNodes, dirAdj)

            if (!valid) {
                for ((u, v) in addedEdges) {
                    treeAdj[u]?.remove(v)
                    treeAdj[v]?.remove(u)
                }
                for (s in addedEdges) {
                    treeNodes.remove(s.second)
                    treeAdj.remove(s.second)
                }
                return false
            }
            return true
        }

        fun generateCandidateChains(root: Coord, preferCornerTurns: Boolean): List<List<Coord>> {
            val chains = mutableListOf<List<Coord>>()
            val dirs = Direction.entries.shuffled(rng)
            val corner2 = mutableListOf<List<Coord>>()
            val zTurn3 = mutableListOf<List<Coord>>()
            val jump2 = mutableListOf<List<Coord>>()
            val jump3 = mutableListOf<List<Coord>>()
            val single1 = mutableListOf<List<Coord>>()

            for (d1 in dirs) {
                val p1 = Coord(root.r + d1.dRow, root.c + d1.dCol)
                if (p1.r !in 0 until gridSize || p1.c !in 0 until gridSize || p1 in treeNodes) continue
                single1.add(listOf(p1))

                val p2Str = Coord(p1.r + d1.dRow, p1.c + d1.dCol)
                if (p2Str.r in 0 until gridSize && p2Str.c in 0 until gridSize && p2Str !in treeNodes) {
                    jump2.add(listOf(p1, p2Str))
                    for (perp in listOf(d1.rotateCW(1), d1.rotateCW(3)).shuffled(rng)) {
                        val p3Turn = Coord(p2Str.r + perp.dRow, p2Str.c + perp.dCol)
                        if (p3Turn.r in 0 until gridSize && p3Turn.c in 0 until gridSize && p3Turn !in treeNodes) {
                            jump3.add(listOf(p1, p2Str, p3Turn))
                        }
                    }
                    val p3Str = Coord(p2Str.r + d1.dRow, p2Str.c + d1.dCol)
                    if (p3Str.r in 0 until gridSize && p3Str.c in 0 until gridSize && p3Str !in treeNodes) {
                        jump3.add(listOf(p1, p2Str, p3Str))
                    }
                }

                for (perp in listOf(d1.rotateCW(1), d1.rotateCW(3)).shuffled(rng)) {
                    val p2Turn = Coord(p1.r + perp.dRow, p1.c + perp.dCol)
                    if (p2Turn.r in 0 until gridSize && p2Turn.c in 0 until gridSize && p2Turn !in treeNodes) {
                        corner2.add(listOf(p1, p2Turn))
                        val p3Z = Coord(p2Turn.r + d1.dRow, p2Turn.c + d1.dCol)
                        if (p3Z.r in 0 until gridSize && p3Z.c in 0 until gridSize && p3Z !in treeNodes) {
                            zTurn3.add(listOf(p1, p2Turn, p3Z))
                        }
                        val p3C = Coord(p2Turn.r + perp.dRow, p2Turn.c + perp.dCol)
                        if (p3C.r in 0 until gridSize && p3C.c in 0 until gridSize && p3C !in treeNodes) {
                            zTurn3.add(listOf(p1, p2Turn, p3C))
                        }
                    }
                }
            }
            if (preferCornerTurns) {
                chains.addAll(zTurn3)
                chains.addAll(corner2)
                chains.addAll(jump3)
                chains.addAll(jump2)
                chains.addAll(single1)
            } else {
                chains.addAll(corner2)
                chains.addAll(jump2)
                chains.addAll(single1)
                chains.addAll(jump3)
                chains.addAll(zTurn3)
            }
            return chains
        }

        // Seed 2 initial arms from source with >= 2 cells each so no sanctuary starts adjacent to SOURCE
        val firstDirs = Direction.entries.shuffled(rng)
        var initialArms = 0
        for (d in firstDirs) {
            val p1 = Coord(source.r + d.dRow, source.c + d.dCol)
            val p2 = Coord(p1.r + d.dRow, p1.c + d.dCol)
            val perp = if (rng.nextBoolean()) d.rotateCW(1) else d.rotateCW(3)
            val p2Turn = Coord(p1.r + perp.dRow, p1.c + perp.dCol)
            if (tryCommitChain(source, listOf(p1, p2Turn)) ||
                tryCommitChain(source, listOf(p1, p2))
            ) {
                initialArms++
                if (initialArms >= 2) break
            }
        }
        if (initialArms == 0) return null

        fun computeMetrics(): Triple<Int, Int, Int> {
            val sanctSet = treeNodes.filter { it != source && (treeAdj[it]?.size ?: 0) == 1 }.toSet()
            var tees = 0
            var corners = 0
            var straights = 0
            for (n in treeNodes) {
                if (n == source || n in sanctSet) continue
                val dirs = treeAdj[n].orEmpty().map { nb -> directionBetween(n, nb) }.toSet()
                when (resolveTileForDirections(dirs).first) {
                    TileType.TEE -> tees++
                    TileType.CORNER -> corners++
                    TileType.STRAIGHT -> straights++
                    else -> {}
                }
            }
            val possibleMoves = (tees + corners) * 3 + straights
            return Triple(tees, possibleMoves, sanctSet.size)
        }

        val maxSteps = gridSize * 12
        var stagnation = 0
        for (iter in 0 until maxSteps) {
            val (tees, possibleMoves, leafCount) = computeMetrics()
            val hasSourceAdjLeaf = treeNodes.any { n ->
                n != source && (treeAdj[n]?.size ?: 0) == 1 && source in treeAdj[n].orEmpty()
            }
            if (!hasSourceAdjLeaf &&
                leafCount >= targetSanctuaries &&
                treeNodes.size >= minTreeNodes &&
                tees >= minTeeCount &&
                possibleMoves >= minPossibleMoves
            ) {
                break
            }

            val needFork = leafCount < targetSanctuaries && (
                (treeNodes.size >= minTreeNodes / 2 && iter % 2 == 0) ||
                    rng.nextInt(100) < 42
                )

            var progressed = false
            if (needFork) {
                val forkCandidates = treeNodes.filter { n ->
                    n != source && (treeAdj[n]?.size ?: 0) == 2
                }.shuffled(rng) + if ((treeAdj[source]?.size ?: 0) < 2) listOf(source) else emptyList()

                for (root in forkCandidates) {
                    val chains = generateCandidateChains(root, preferCornerTurns = true)
                    for (chain in chains) {
                        if (root == source && chain.size < 2) continue
                        if (tryCommitChain(root, chain)) {
                            progressed = true
                            break
                        }
                    }
                    if (progressed) break
                }
            }

            if (!progressed) {
                val leafCandidates = treeNodes.filter { n ->
                    n != source && (treeAdj[n]?.size ?: 0) == 1
                }.sortedBy { n ->
                    if (source in treeAdj[n].orEmpty()) 0 else 1
                }
                val prioritizedLeaves = leafCandidates.takeWhile { source in treeAdj[it].orEmpty() } +
                    leafCandidates.dropWhile { source in treeAdj[it].orEmpty() }.shuffled(rng)
                for (leaf in prioritizedLeaves) {
                    val chains = generateCandidateChains(leaf, preferCornerTurns = true)
                    for (chain in chains) {
                        if (tryCommitChain(leaf, chain)) {
                            progressed = true
                            break
                        }
                    }
                    if (progressed) break
                }
            }

            if (!progressed) {
                if (++stagnation >= 4) break
            } else {
                stagnation = 0
            }
        }

        val finalLeaves = treeNodes.filter { n ->
            n != source && (treeAdj[n]?.size ?: 0) == 1 && source !in treeAdj[n].orEmpty()
        }
        if (finalLeaves.size < targetSanctuaries) return null

        val selectedSanctuaries = if (finalLeaves.size == targetSanctuaries) {
            finalLeaves
        } else {
            finalLeaves.take(targetSanctuaries)
        }
        val sanctuarySet = selectedSanctuaries.toSet()

        // Prune any extra branches if finalLeaves > targetSanctuaries
        var pruned = true
        while (pruned) {
            pruned = false
            val toDrop = treeNodes.filter { n -> n != source && n !in sanctuarySet && (treeAdj[n]?.size ?: 0) <= 1 }
            if (toDrop.isNotEmpty()) {
                pruned = true
                for (dead in toDrop) {
                    treeNodes.remove(dead)
                    val nbrs = treeAdj.remove(dead).orEmpty()
                    for (nb in nbrs) treeAdj[nb]?.remove(dead)
                }
            }
        }

        if (treeNodes.size < minTreeNodes) return null
        if (treeNodes.any { (treeAdj[it]?.size ?: 0) > 3 }) return null

        val dirAdj = treeNodes.associateWith { n ->
            treeAdj[n].orEmpty().map { nb -> directionBetween(n, nb) }.toSet()
        }
        val teeCount = treeNodes.count { n -> n != source && n !in sanctuarySet && (dirAdj[n]?.size ?: 0) == 3 }
        val cornerCount = treeNodes.count { n ->
            n != source && n !in sanctuarySet &&
                (dirAdj[n]?.size ?: 0) == 2 &&
                resolveTileForDirections(dirAdj[n]!!).first == TileType.CORNER
        }
        val intermediateCount = treeNodes.count { it != source && it !in sanctuarySet }
        val straightCount = (intermediateCount - teeCount - cornerCount).coerceAtLeast(0)
        val maxPossibleMoves = (teeCount + cornerCount) * 3 + straightCount
        if (teeCount < minTeeCount || maxPossibleMoves < minPossibleMoves) return null

        if (!passesAllStraightCheck(gridSize, source, selectedSanctuaries, treeNodes, dirAdj)) return null

        val rawPartition = partitionDecoyPockets(
            gridSize = gridSize,
            source = source,
            sanctuaries = selectedSanctuaries,
            treeNodes = treeNodes,
            treeAdj = treeAdj,
            rng = rng
        )
        val partition = if (rawPartition.obstacles.isEmpty()) {
            rawPartition
        } else {
            trySealZeroObstacles(
                gridSize = gridSize,
                source = source,
                sanctuaries = selectedSanctuaries,
                treeNodes = treeNodes,
                dirAdj = dirAdj,
                partition = rawPartition
            ) ?: return null
        }

        if (partition.obstacles.isNotEmpty() ||
            partition.decoys.size < maxOf(3, gridSize / 2) ||
            (partition.decoys.size + partition.straightShields.size) < gridSize
        ) return null

        val sourceDecoySize = partition.decoyComponents.filter { it.anchor == source }.sumOf { it.cells.size }
        val qualityScore = (selectedSanctuaries.size * 30) +
            (teeCount * 24) +
            (cornerCount * 10) +
            (sourceDecoySize * 5) +
            treeNodes.size

        return LabyrinthBlueprint(
            source = source,
            sanctuaries = selectedSanctuaries,
            treeNodes = treeNodes,
            adj = dirAdj,
            obstacles = emptySet(),
            straightShields = partition.straightShields,
            decoys = partition.decoys,
            decoyComponents = partition.decoyComponents,
            teeCount = teeCount,
            maxStraightRun = 3,
            qualityScore = qualityScore
        )
    }

    private fun buildGuaranteedMultiBranchBlueprint(
        gridSize: Int,
        targetSanctuaries: Int,
        minMoves: Int,
        rng: Random
    ): LabyrinthBlueprint {
        val minRequiredNodes = (gridSize * 2).coerceAtLeast(1 + targetSanctuaries + (if (gridSize <= 5) 5 else 8))
        for (attempt in 0 until 24) {
            val candidate = tryBuildIncrementalUniqueTree(
                gridSize = gridSize,
                targetSanctuaries = targetSanctuaries,
                minTreeNodes = minRequiredNodes,
                minTeeCount = if (gridSize >= 7) 2 else if (targetSanctuaries >= 3) 1 else 0,
                minPossibleMoves = minMoves,
                rng = Random(gridSize * 999983L + attempt * 7919L + rng.nextInt(1000))
            )
            if (candidate != null && candidate.obstacles.isEmpty()) {
                return candidate
            }
        }

        // Deterministic 0-obstacle border-anchored cross-comb blueprint valid for ANY gridSize 5..12
        val midR = gridSize / 2
        val midC = gridSize / 2
        val source = Coord(midR, 0)
        val cleanAdj = mutableMapOf<Coord, MutableSet<Coord>>()
        val cleanNodes = linkedSetOf(source)
        fun linkChain(chain: List<Coord>) {
            for (i in 0 until chain.size - 1) {
                val a = chain[i]
                val b = chain[i + 1]
                cleanNodes.add(a)
                cleanNodes.add(b)
                cleanAdj.getOrPut(a) { linkedSetOf() }.add(b)
                cleanAdj.getOrPut(b) { linkedSetOf() }.add(a)
            }
        }
        linkChain((0..gridSize - 1).map { c -> Coord(midR, c) })
        linkChain((midR downTo 0).map { r -> Coord(r, midC) })
        val sanctList = mutableListOf(Coord(0, midC), Coord(midR, gridSize - 1))
        if (targetSanctuaries >= 3) {
            val downC = (midC - 1).coerceAtLeast(1)
            linkChain((midR..gridSize - 1).map { r -> Coord(r, downC) })
            sanctList.add(Coord(gridSize - 1, downC))
        }
        if (targetSanctuaries >= 4 && gridSize >= 6) {
            val rightUpC = (midC + 1).coerceAtMost(gridSize - 2)
            linkChain((midR downTo 0).map { r -> Coord(r, rightUpC) })
            sanctList.add(Coord(0, rightUpC))
        }
        if (targetSanctuaries >= 5 && gridSize >= 8) {
            val rightDownC = (midC + 2).coerceAtMost(gridSize - 2)
            linkChain((midR..gridSize - 1).map { r -> Coord(r, rightDownC) })
            sanctList.add(Coord(gridSize - 1, rightDownC))
        }
        if (targetSanctuaries >= 6 && gridSize >= 10) {
            val leftUpC = (midC - 2).coerceAtLeast(1)
            linkChain((midR downTo 0).map { r -> Coord(r, leftUpC) })
            sanctList.add(Coord(0, leftUpC))
        }

        val dirAdj = cleanAdj.mapValues { (k, vs) -> vs.map { directionBetween(k, it) }.toSet() }
        val rawPart = partitionDecoyPockets(
            gridSize = gridSize,
            source = source,
            sanctuaries = sanctList,
            treeNodes = cleanNodes,
            treeAdj = cleanAdj,
            rng = rng
        )
        val partition = if (rawPart.obstacles.isEmpty()) {
            rawPart
        } else {
            trySealZeroObstacles(gridSize, source, sanctList, cleanNodes, dirAdj, rawPart)
                ?: PartitionResult(
                    obstacles = emptySet(),
                    straightShields = rawPart.straightShields + rawPart.obstacles,
                    decoys = rawPart.decoys,
                    decoyComponents = rawPart.decoyComponents
                )
        }

        return LabyrinthBlueprint(
            source = source,
            sanctuaries = sanctList,
            treeNodes = cleanNodes,
            adj = dirAdj,
            obstacles = partition.obstacles,
            straightShields = partition.straightShields,
            decoys = partition.decoys,
            decoyComponents = partition.decoyComponents,
            teeCount = sanctList.size - 1,
            maxStraightRun = gridSize / 2,
            qualityScore = 1
        )
    }

    /**
     * Returns the next tile index along the golden beam from SOURCE that needs rotating
     * so interactive Level 1 finger guidance can lead the player step-by-step to completion.
     */
    fun nextGuidedTileIndex(gridSize: Int, cells: List<PuzzleCell>): Int? {
        if (isSolved(cells)) return null
        val sourceIdx = cells.indexOfFirst { it.type == TileType.SOURCE }
        if (sourceIdx == -1) return null

        val dist = IntArray(cells.size) { Int.MAX_VALUE }
        val queue = ArrayDeque<Int>()
        dist[sourceIdx] = 0
        queue.add(sourceIdx)

        while (queue.isNotEmpty()) {
            val idx = queue.removeFirst()
            val cell = cells[idx]
            val solvedDirs = cell.type.connectionsAt(cell.solvedRotation)
            for (dir in solvedDirs) {
                val nr = cell.row + dir.dRow
                val nc = cell.col + dir.dCol
                if (nr in 0 until gridSize && nc in 0 until gridSize) {
                    val nIdx = nr * gridSize + nc
                    val neighbor = cells[nIdx]
                    if (dist[nIdx] == Int.MAX_VALUE &&
                        neighbor.isPartOfSolution &&
                        dir.opposite() in neighbor.type.connectionsAt(neighbor.solvedRotation)
                    ) {
                        dist[nIdx] = dist[idx] + 1
                        queue.add(nIdx)
                    }
                }
            }
        }

        return cells.indices
            .filter { idx ->
                val c = cells[idx]
                c.isPartOfSolution &&
                    c.type.isRotatable &&
                    !c.isLocked &&
                    rotationsToMatch(c.rotation, c.solvedRotation, c.type) > 0
            }
            .minByOrNull { idx -> dist[idx] }
    }

    fun evaluateConnectivity(gridSize: Int, cells: List<PuzzleCell>): List<PuzzleCell> {
        val sourceIdx = cells.indexOfFirst { it.type == TileType.SOURCE }
        if (sourceIdx == -1) return cells

        val powered = BooleanArray(cells.size)
        val queue = ArrayDeque<Int>()
        powered[sourceIdx] = true
        queue.add(sourceIdx)

        while (queue.isNotEmpty()) {
            val idx = queue.removeFirst()
            val cell = cells[idx]
            // Sanctuaries receive and absorb energy as destination endpoints without forwarding back out.
            if (cell.type == TileType.SANCTUARY) continue
            val conns = cell.connections()
            for (dir in conns) {
                val nr = cell.row + dir.dRow
                val nc = cell.col + dir.dCol
                if (nr in 0 until gridSize && nc in 0 until gridSize) {
                    val nIdx = nr * gridSize + nc
                    val neighbor = cells[nIdx]
                    if (!powered[nIdx] && dir.opposite() in neighbor.connections()) {
                        powered[nIdx] = true
                        queue.add(nIdx)
                    }
                }
            }
        }

        return cells.mapIndexed { idx, cell ->
            cell.copy(isPowered = powered[idx])
        }
    }

    fun isSolved(cells: List<PuzzleCell>): Boolean {
        val sanctuaries = cells.filter { it.type == TileType.SANCTUARY }
        if (sanctuaries.isEmpty() || !sanctuaries.all { it.isPowered }) return false
        val mandatoryCrystals = cells.filter { it.isMandatoryCrystal }
        return mandatoryCrystals.all { it.isPowered }
    }

    fun countPoweredSanctuaries(cells: List<PuzzleCell>): Int =
        cells.count { it.type == TileType.SANCTUARY && it.isPowered }

    fun countPoweredCrystals(cells: List<PuzzleCell>): Int =
        cells.count { (it.hasCrystal || it.isMandatoryCrystal) && it.isPowered }

    fun rotateTile(gridSize: Int, cells: List<PuzzleCell>, index: Int): List<PuzzleCell>? {
        val target = cells.getOrNull(index) ?: return null
        if (!target.type.isRotatable || target.isLocked) return null
        val updated = cells.toMutableList()
        updated[index] = target.copy(rotation = (target.rotation + 1) % 4)
        return evaluateConnectivity(gridSize, updated)
    }

    fun applyHint(gridSize: Int, cells: List<PuzzleCell>): Pair<List<PuzzleCell>, Int>? {
        val mismatchIdx = cells.indexOfFirst { cell ->
            cell.isPartOfSolution &&
                cell.type.isRotatable &&
                !cell.isLocked &&
                rotationsToMatch(cell.rotation, cell.solvedRotation, cell.type) > 0
        }
        if (mismatchIdx == -1) return null
        val target = cells[mismatchIdx]
        val updated = cells.toMutableList()
        updated[mismatchIdx] = target.copy(
            rotation = target.solvedRotation,
            isLocked = true
        )
        return evaluateConnectivity(gridSize, updated) to mismatchIdx
    }

    fun rotationsToMatch(current: Int, solved: Int, type: TileType): Int {
        return when (type) {
            TileType.STRAIGHT -> if ((current % 2) == (solved % 2)) 0 else 1
            TileType.CORNER, TileType.TEE -> ((solved - current) % 4 + 4) % 4
            else -> 0
        }
    }

    private fun resolveTileForDirections(dirs: Set<Direction>): Pair<TileType, Int> {
        for (type in listOf(TileType.STRAIGHT, TileType.CORNER, TileType.TEE, TileType.CROSS)) {
            for (rot in 0..3) {
                if (type.connectionsAt(rot) == dirs) {
                    return type to rot
                }
            }
        }
        return TileType.CROSS to 0
    }

    private fun manhattan(a: Coord, b: Coord): Int = abs(a.r - b.r) + abs(a.c - b.c)

    private fun directionBetween(from: Coord, to: Coord): Direction = when {
        to.r < from.r -> Direction.UP
        to.c > from.c -> Direction.RIGHT
        to.r > from.r -> Direction.DOWN
        else -> Direction.LEFT
    }
}
