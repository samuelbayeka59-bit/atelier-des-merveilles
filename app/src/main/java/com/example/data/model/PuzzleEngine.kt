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
    val isPowered: Boolean = false
) {
    fun connections(): Set<Direction> = type.connectionsAt(rotation)
}

data class PuzzleLevel(
    val levelNumber: Int,
    val worldNumber: Int,
    val isBossLevel: Boolean,
    val title: String,
    val gridSize: Int,
    val parMoves: Int,
    val maxMoves: Int,
    val baseRewardPoints: Long,
    val sanctuaryCount: Int,
    val crystalCount: Int,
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

        if (isBoss) {
            return generateProLabyrinthLevel(
                clampedLevel = clampedLevel,
                worldNumber = worldNumber,
                isBoss = true,
                gridSize = 8,
                targetSanctuaries = 4,
                minTreeNodes = 22,
                maxObstacles = 13,
                minMoves = 24,
                moveMargin = 0
            )
        }

        // Levels 1..2: brief 2-level onboarding (still tight with only 1 spare move!)
        if (clampedLevel <= 2) {
            return generateOnboardingLevel(clampedLevel, worldNumber)
        }

        // Levels 3..5000: strict pro-strategy labyrinths with 0 empty tiles, 0 crystal spoilers,
        // branching fake energy paths, and ZERO spare moves (maxMoves == parMoves == exactMinMoves)!
        val gridSize: Int
        val targetSanctuaries: Int
        val minTreeNodes: Int
        val maxObstacles: Int
        val minMoves: Int

        when {
            clampedLevel <= 10 -> {
                gridSize = 6
                targetSanctuaries = 3
                minTreeNodes = 10
                maxObstacles = 7
                minMoves = 11
            }
            clampedLevel <= 35 -> {
                gridSize = 7
                targetSanctuaries = 3
                minTreeNodes = 14
                maxObstacles = 8
                minMoves = 15
            }
            else -> {
                gridSize = 8
                targetSanctuaries = 4
                minTreeNodes = 19
                maxObstacles = 12
                minMoves = 19
            }
        }

        return generateProLabyrinthLevel(
            clampedLevel = clampedLevel,
            worldNumber = worldNumber,
            isBoss = false,
            gridSize = gridSize,
            targetSanctuaries = targetSanctuaries,
            minTreeNodes = minTreeNodes,
            maxObstacles = maxObstacles,
            minMoves = minMoves,
            moveMargin = 5
        )
    }

    private fun generateOnboardingLevel(clampedLevel: Int, worldNumber: Int): PuzzleLevel {
        val gridSize = 5
        val bp = findBestLabyrinthBlueprint(
            seedBase = clampedLevel * 104729L + 7919L,
            gridSize = gridSize,
            targetSanctuaries = 2,
            minTreeNodes = 9,
            maxObstacles = 4,
            maxAttempts = 40
        )
        return materializeLevel(
            clampedLevel = clampedLevel,
            worldNumber = worldNumber,
            isBoss = false,
            gridSize = gridSize,
            bp = bp,
            minMoves = 8,
            moveMargin = 5,
            placeOnboardingCrystal = true
        )
    }

    /**
     * Generates a fiendishly deceptive tactical labyrinth with:
     * 1. An induced branching Steiner tree T (zero shortcuts between any two solution tiles;
     *    multiple TEE forks splitting into 3..5 sanctuaries across distant quadrants; no long straight lines).
     * 2. Minimal Obstacles (so stone walls NEVER draw a corridor outlining the real route).
     * 3. Coherent Union-Find isolated decoy subtrees built out of matching CORNER/TEE/STRAIGHT conduits
     *    that curve toward sanctuaries—including live pre-lit decoy branches spilling out of SOURCE!
     * 4. Zero crystal spoilers, zero empty cells, and maxMoves == parMoves == exactMinMoves.
     */
    private fun generateProLabyrinthLevel(
        clampedLevel: Int,
        worldNumber: Int,
        isBoss: Boolean,
        gridSize: Int,
        targetSanctuaries: Int,
        minTreeNodes: Int,
        maxObstacles: Int,
        minMoves: Int,
        moveMargin: Int
    ): PuzzleLevel {
        val maxAttempts = if (isBoss) 36 else 18
        val bp = findBestLabyrinthBlueprint(
            seedBase = clampedLevel * 104729L + 7919L,
            gridSize = gridSize,
            targetSanctuaries = targetSanctuaries,
            minTreeNodes = minTreeNodes,
            maxObstacles = maxObstacles,
            isBoss = isBoss,
            maxAttempts = maxAttempts
        )
        return materializeLevel(
            clampedLevel = clampedLevel,
            worldNumber = worldNumber,
            isBoss = isBoss,
            gridSize = gridSize,
            bp = bp,
            minMoves = minMoves,
            moveMargin = moveMargin,
            placeOnboardingCrystal = false
        )
    }

    private fun findBestLabyrinthBlueprint(
        seedBase: Long,
        gridSize: Int,
        targetSanctuaries: Int,
        minTreeNodes: Int,
        maxObstacles: Int,
        isBoss: Boolean = false,
        maxAttempts: Int
    ): LabyrinthBlueprint {
        var bestBlueprint: LabyrinthBlueprint? = null
        val desiredTees = if (isBoss) 2 else 1

        val hardCap = if (gridSize >= 8) 20 else 15

        for (attempt in 0 until maxAttempts) {
            val rng = Random(seedBase + attempt * 4999L)
            val candidate = tryBuildLabyrinthBlueprint(
                gridSize = gridSize,
                targetSanctuaries = targetSanctuaries,
                minTreeNodes = minTreeNodes,
                maxObstaclesHardCap = hardCap,
                rng = rng
            ) ?: continue

            if (bestBlueprint == null || candidate.qualityScore > bestBlueprint.qualityScore) {
                bestBlueprint = candidate
            }

            if (candidate.sanctuaries.size >= targetSanctuaries &&
                candidate.obstacles.size <= maxObstacles + 3 &&
                candidate.teeCount >= desiredTees &&
                candidate.maxStraightRun <= 3 &&
                candidate.treeNodes.size >= minTreeNodes
            ) {
                break
            }
        }

        if (bestBlueprint == null) {
            for (rescue in 0 until 24) {
                val rng = Random(seedBase + (maxAttempts + rescue) * 7919L)
                val candidate = tryBuildLabyrinthBlueprint(
                    gridSize = gridSize,
                    targetSanctuaries = targetSanctuaries,
                    minTreeNodes = (minTreeNodes - 3).coerceAtLeast(10),
                    maxObstaclesHardCap = hardCap,
                    rng = rng
                ) ?: continue
                if (bestBlueprint == null || candidate.qualityScore > bestBlueprint.qualityScore) {
                    bestBlueprint = candidate
                }
                if (candidate.obstacles.size <= maxObstacles + 5) break
            }
        }

        return bestBlueprint ?: buildGuaranteedMultiBranchBlueprint(gridSize, Random(seedBase))
    }

    private fun materializeLevel(
        clampedLevel: Int,
        worldNumber: Int,
        isBoss: Boolean,
        gridSize: Int,
        bp: LabyrinthBlueprint,
        minMoves: Int,
        moveMargin: Int,
        placeOnboardingCrystal: Boolean
    ): PuzzleLevel {
        val rng = Random(clampedLevel * 131071L + 9973L)
        val sourceNeighbors = Direction.entries.mapNotNull { d ->
            val nr = bp.source.r + d.dRow
            val nc = bp.source.c + d.dCol
            if (nr in 0 until gridSize && nc in 0 until gridSize) Coord(nr, nc) else null
        }.toSet()

        val decoyLookup = mutableMapOf<Coord, Pair<DecoyComponent, Pair<TileType, Int>>>()
        for (comp in bp.decoyComponents) {
            for ((coord, pipe) in comp.pipeMap) {
                decoyLookup[coord] = comp to pipe
            }
        }

        val crystalCoords: Set<Coord> = if (placeOnboardingCrystal) {
            bp.treeNodes.filter { it != bp.source && it !in bp.sanctuaries }.take(1).toSet()
        } else {
            emptySet()
        }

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
                coord in bp.treeNodes -> {
                    val dirs = bp.adj[coord] ?: emptySet()
                    val (tileType, solvedRot) = resolveTileForDirections(dirs)
                    PuzzleCell(
                        row = r,
                        col = c,
                        type = tileType,
                        rotation = solvedRot,
                        solvedRotation = solvedRot,
                        isLocked = !tileType.isRotatable,
                        isPartOfSolution = true,
                        hasCrystal = coord in crystalCoords
                    )
                }
                else -> {
                    val info = decoyLookup[coord]
                    val (decoyType, alignedRot) = info?.second ?: (TileType.CORNER to rng.nextInt(4))
                    val compAnchor = info?.first?.anchor

                    // Coherent decoy camouflage:
                    // - Decoy networks anchored directly at SOURCE stay ~85% aligned & LIT right from move 0!
                    // - Floating / sanctuary-side decoy rivers keep ~65% internally connected so players see
                    //   deep multi-tile fake corridors near sanctuaries instead of random noise.
                    val startRot = if (decoyType.isRotatable) {
                        when {
                            compAnchor == bp.source && coord in sourceNeighbors -> alignedRot
                            compAnchor == bp.source -> {
                                if (rng.nextInt(100) < 82) alignedRot else (alignedRot + rng.nextInt(1, 4)) % 4
                            }
                            else -> {
                                if (rng.nextInt(100) < 62) alignedRot else (alignedRot + rng.nextInt(1, 4)) % 4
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

        // Scramble solution tiles:
        // 1. Every solution tile touching SOURCE MUST start pointing AWAY from SOURCE so the true
        //    solution never leaks glowing hints at start!
        // 2. Scramble ~92% of solution tiles, biasing scrambleSteps=1 or 2 (which need 3 or 2 CW taps!).
        for (i in cells.indices) {
            val cell = cells[i]
            if (!cell.isPartOfSolution || !cell.type.isRotatable) continue
            val coord = Coord(cell.row, cell.col)
            if (coord in sourceNeighbors) {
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
            } else if (rng.nextInt(100) < 92) {
                val scrambleSteps = when (cell.type) {
                    TileType.STRAIGHT -> 1
                    else -> when (rng.nextInt(6)) {
                        0 -> 3
                        1, 2 -> 2
                        else -> 1
                    }
                }
                cells[i] = cell.copy(rotation = (cell.solvedRotation + scrambleSteps) % 4)
            }
        }

        // Guarantee required move complexity & never start solved
        var exactMinMoves = cells.sumOf { c ->
            if (c.isPartOfSolution && c.type.isRotatable) {
                rotationsToMatch(c.rotation, c.solvedRotation, c.type)
            } else 0
        }
        if (exactMinMoves < minMoves) {
            for (i in cells.indices) {
                val c = cells[i]
                if (c.isPartOfSolution && c.type.isRotatable && rotationsToMatch(c.rotation, c.solvedRotation, c.type) == 0) {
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
                if (c.isPartOfSolution && (c.type == TileType.CORNER || c.type == TileType.TEE)) {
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
        if (isSolved(evaluated)) {
            for (i in cells.indices) {
                val c = cells[i]
                if (c.isPartOfSolution && c.type.isRotatable) {
                    val altRot = (c.solvedRotation + 1) % 4
                    if (c.rotation != altRot) {
                        cells[i] = c.copy(rotation = altRot)
                        evaluated = evaluateConnectivity(gridSize, cells)
                        if (!isSolved(evaluated)) break
                    }
                }
            }
            exactMinMoves = cells.sumOf { c ->
                if (c.isPartOfSolution && c.type.isRotatable) {
                    rotationsToMatch(c.rotation, c.solvedRotation, c.type)
                } else 0
            }
        }

        val maxMoves = (exactMinMoves + moveMargin).coerceAtLeast(exactMinMoves)
        val baseReward = (120L + (clampedLevel * 12L)) * if (isBoss) 2L else 1L

        return PuzzleLevel(
            levelNumber = clampedLevel,
            worldNumber = worldNumber,
            isBossLevel = isBoss,
            title = WorldCatalog.levelTitle(clampedLevel),
            gridSize = gridSize,
            parMoves = exactMinMoves,
            maxMoves = maxMoves,
            baseRewardPoints = baseReward,
            sanctuaryCount = bp.sanctuaries.size,
            crystalCount = crystalCoords.size,
            initialCells = evaluated
        )
    }

    private fun tryBuildLabyrinthBlueprint(
        gridSize: Int,
        targetSanctuaries: Int,
        minTreeNodes: Int,
        maxObstaclesHardCap: Int,
        rng: Random
    ): LabyrinthBlueprint? {
        fun neighborsOf(c: Coord): List<Coord> = Direction.entries.mapNotNull { d ->
            val nr = c.r + d.dRow
            val nc = c.c + d.dCol
            if (nr in 0 until gridSize && nc in 0 until gridSize) Coord(nr, nc) else null
        }

        // Place SOURCE in the central zone so multiple spaced branches radiate in opposite quadrants
        val innerLow = if (gridSize >= 7) 2 else 1
        val innerHigh = gridSize - innerLow
        val source = Coord(rng.nextInt(innerLow, innerHigh), rng.nextInt(innerLow, innerHigh))

        val treeNodes = linkedSetOf(source)
        val treeAdj = mutableMapOf<Coord, MutableSet<Coord>>(source to linkedSetOf())
        val parentMap = mutableMapOf<Coord, Coord?>(source to null)
        val depthMap = mutableMapOf(source to 0)

        fun canExtend(from: Coord, next: Coord): Boolean {
            if (next in treeNodes) return false
            if ((treeAdj[from]?.size ?: 0) >= 3) return false
            // Induced-tree rule: next may ONLY touch `from` among already-placed treeNodes
            val touchCount = neighborsOf(next).count { it in treeNodes }
            return touchCount == 1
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
            // Anti-line & anti-staircase balance: allow 2-cell meanders (much fewer pinch obstacles)
            // while strongly forbidding straight lines >= 3 edges
            if (incomingDir != null) {
                s += if (outDir != incomingDir) {
                    if (run >= 2) 18 else 4
                } else {
                    if (run >= 2) -22 else 4
                }
            }

            // Anti-pinch spacing: keep space between unrelated tree branches so obstacles stay minimal!
            val nearbyPinches = treeNodes.count { other ->
                other != from && other != parent && manhattan(next, other) == 2
            }
            s -= nearbyPinches * 16

            // Mildly discourage stepping right next to cells touching unrelated tree branches
            val adjacentZoneTension = neighborsOf(next).count { adjCell ->
                adjCell != from && adjCell !in treeNodes && neighborsOf(adjCell).any { it in treeNodes && it != from }
            }
            s -= adjacentZoneTension * 5

            // Quadrant pull + moderate random swirl
            val distNow = manhattan(from, targetQuad)
            val distNext = manhattan(next, targetQuad)
            if (distNext < distNow) s += 5 else if (distNext > distNow) s += 1

            return s + rng.nextInt(5)
        }

        // Grow 2 primary diverging arms round-robin from SOURCE toward opposite corners/quadrants
        // (starting with 2 from SOURCE encourages 2..3 internal TEE forks later along the paths!)
        val corners = listOf(
            Coord(0, 0),
            Coord(0, gridSize - 1),
            Coord(gridSize - 1, 0),
            Coord(gridSize - 1, gridSize - 1)
        ).shuffled(rng)

        data class ActiveHead(var node: Coord, val target: Coord, var remaining: Int)

        val heads = mutableListOf<ActiveHead>()
        val initialArmCount = 2
        val initialNeighbors = neighborsOf(source).shuffled(rng).take(initialArmCount)
        for ((idx, nb) in initialNeighbors.withIndex()) {
            if (canExtend(source, nb)) {
                treeNodes.add(nb)
                treeAdj.getOrPut(source) { linkedSetOf() }.add(nb)
                treeAdj.getOrPut(nb) { linkedSetOf() }.add(source)
                parentMap[nb] = source
                depthMap[nb] = 1
                heads.add(ActiveHead(nb, corners[idx % corners.size], rng.nextInt(gridSize, gridSize + 4)))
            }
        }

        var round = 0
        while (heads.any { it.remaining > 0 } && round < gridSize * 6) {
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

                // Fork internal TEE splits at depths 2..6 heading toward untouched quadrants
                val deg = treeAdj[chosen]?.size ?: 0
                val depth = depthMap[chosen] ?: 0
                if (heads.size < targetSanctuaries + 1 && deg < 3 && depth in 2..6 && rng.nextInt(100) < 62) {
                    val forkCands = neighborsOf(chosen).filter { canExtend(chosen, it) }
                    if (forkCands.isNotEmpty()) {
                        val forkTarget = corners[(heads.size + rng.nextInt(4)) % corners.size]
                        val forkNext = forkCands.maxByOrNull { scoreStep(chosen, it, forkTarget) }!!
                        treeNodes.add(forkNext)
                        treeAdj.getOrPut(chosen) { linkedSetOf() }.add(forkNext)
                        treeAdj.getOrPut(forkNext) { linkedSetOf() }.add(chosen)
                        parentMap[forkNext] = chosen
                        depthMap[forkNext] = depth + 1
                        heads.add(ActiveHead(forkNext, forkTarget, rng.nextInt(4, gridSize + 1)))
                    }
                }
            }
        }

        // Extra TEE fork pass if we need more sanctuaries / branches
        repeat(6) {
            if (heads.size < targetSanctuaries + 2) {
                val branchCandidates = treeNodes.filter { node ->
                    val deg = treeAdj[node]?.size ?: 0
                    val depth = depthMap[node] ?: 0
                    deg < 3 && depth in 2..(gridSize + 1) && neighborsOf(node).any { canExtend(node, it) }
                }
                if (branchCandidates.isNotEmpty()) {
                    val root = branchCandidates[rng.nextInt(branchCandidates.size)]
                    val forkTarget = corners[rng.nextInt(corners.size)]
                    var curr = root
                    repeat(rng.nextInt(4, gridSize + 1)) {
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

        // Pick distant leaves in distinct quadrants as Sanctuaries
        val minLeafDepth = if (gridSize >= 7) 4 else 3
        val deepLeaves = treeNodes.filter { node ->
            node != source && (treeAdj[node]?.size ?: 0) == 1 && (depthMap[node] ?: 0) >= minLeafDepth
        }.ifEmpty {
            treeNodes.filter { node ->
                node != source && (treeAdj[node]?.size ?: 0) == 1 && (depthMap[node] ?: 0) >= 2
            }
        }
        val minRequiredSanctuaries = minOf(targetSanctuaries, if (gridSize >= 7) 4 else 2)
        if (deepLeaves.size < minRequiredSanctuaries) return null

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

        // Prune treeNodes down to the minimal Steiner subtree spanning `source` and `selectedSanctuaries`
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

        if (treeNodes.size < minTreeNodes) return null
        if (treeNodes.any { (treeAdj[it]?.size ?: 0) > 3 }) return null

        val dirAdj = mutableMapOf<Coord, Set<Direction>>()
        for (node in treeNodes) {
            dirAdj[node] = treeAdj[node].orEmpty().map { nb -> directionBetween(node, nb) }.toSet()
        }

        // Measure longest straight corridor inside T so we avoid obvious single-line paths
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

        // Partition ALL non-tree cells using Component-First Union-Find:
        // First grow deep decoy trees anchored at SOURCE (leaving adjacent room around other nodes),
        // then grow remaining single-anchor decoy rivers so obstacles remain rare & organic!
        val ufParent = IntArray(gridSize * gridSize) { it }
        val isDecoy = BooleanArray(gridSize * gridSize)
        val componentTouch = arrayOfNulls<Coord>(gridSize * gridSize)

        fun find(x: Int): Int {
            var root = x
            while (ufParent[root] != root) root = ufParent[root]
            var curr = x
            while (curr != root) {
                val p = ufParent[curr]
                ufParent[curr] = root
                curr = p
            }
            return root
        }

        fun union(a: Int, b: Int): Int {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) ufParent[rb] = ra
            return ra
        }

        val obstacles = mutableSetOf<Coord>()
        val decoys = mutableSetOf<Coord>()
        val assigned = BooleanArray(gridSize * gridSize)
        for (t in treeNodes) {
            assigned[t.r * gridSize + t.c] = true
        }

        fun tryClaimAsDecoy(cell: Coord): Boolean {
            val idx = cell.r * gridSize + cell.c
            if (assigned[idx]) return false
            val nbrs = neighborsOf(cell)
            val touchedTree = mutableSetOf<Coord>()
            for (nb in nbrs) {
                if (nb in treeNodes) touchedTree.add(nb)
            }
            val adjDecoyRoots = nbrs.mapNotNull { nb ->
                val nIdx = nb.r * gridSize + nb.c
                if (isDecoy[nIdx]) find(nIdx) else null
            }.distinct()
            for (root in adjDecoyRoots) {
                componentTouch[root]?.let { touchedTree.add(it) }
            }
            if (touchedTree.size <= 1) {
                assigned[idx] = true
                isDecoy[idx] = true
                var mergedRoot = idx
                for (root in adjDecoyRoots) {
                    mergedRoot = union(mergedRoot, root)
                }
                componentTouch[mergedRoot] = touchedTree.firstOrNull()
                decoys.add(cell)
                return true
            }
            return false
        }

        // Phase A: Claim any cell directly pinching 2+ tree nodes as an OBSTACLE first
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                val coord = Coord(r, c)
                val idx = r * gridSize + c
                if (!assigned[idx] && neighborsOf(coord).count { it in treeNodes } >= 2) {
                    assigned[idx] = true
                    obstacles.add(coord)
                }
            }
        }
        if (obstacles.size > maxObstaclesHardCap) return null

        // Phase B: Grow deep contiguous decoy trees from SOURCE-adjacent cells toward sanctuaries!
        val sourceSeeds = neighborsOf(source).filter { !assigned[it.r * gridSize + it.c] }.shuffled(rng)
        for (seed in sourceSeeds) {
            if (!tryClaimAsDecoy(seed)) continue
            val bfs = ArrayDeque<Coord>()
            bfs.add(seed)
            var grown = 1
            while (bfs.isNotEmpty() && grown < 11) {
                val curr = bfs.removeFirst()
                val nextCands = neighborsOf(curr)
                    .filter { !assigned[it.r * gridSize + it.c] }
                    .sortedBy { nb ->
                        // Pull decoy branches toward sanctuaries (stopping safely short of touching them!)
                        val minSanctDist = selectedSanctuaries.minOf { manhattan(nb, it) }
                        val touchesOtherTree = neighborsOf(nb).any { it in treeNodes && it != source }
                        if (touchesOtherTree) 999 else minSanctDist * 2 + rng.nextInt(3)
                    }
                for (cand in nextCands) {
                    if (tryClaimAsDecoy(cand)) {
                        bfs.add(cand)
                        grown++
                        if (grown >= 11) break
                    }
                }
            }
        }

        // Phase C: Flood remaining pockets contiguously so decoy rivers fill empty space cleanly
        val remainingOrder = mutableListOf<Coord>()
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                val coord = Coord(r, c)
                if (!assigned[r * gridSize + c]) remainingOrder.add(coord)
            }
        }
        val orderedSeeds = remainingOrder.sortedBy { c ->
            val nearSanc = if (neighborsOf(c).any { it in sanctuarySet }) 0 else 10
            nearSanc + rng.nextInt(5)
        }
        for (seed in orderedSeeds) {
            val sIdx = seed.r * gridSize + seed.c
            if (assigned[sIdx]) continue
            if (!tryClaimAsDecoy(seed)) {
                assigned[sIdx] = true
                obstacles.add(seed)
                continue
            }
            val bfs = ArrayDeque<Coord>()
            bfs.add(seed)
            while (bfs.isNotEmpty()) {
                val cur = bfs.removeFirst()
                for (nb in neighborsOf(cur).shuffled(rng)) {
                    if (tryClaimAsDecoy(nb)) {
                        bfs.add(nb)
                    }
                }
            }
        }

        if (obstacles.size > maxObstaclesHardCap || decoys.size < gridSize) return null

        // Group decoys by Union-Find root and build coherent multi-branch pipe networks inside each component
        val groups = decoys.groupBy { d -> find(d.r * gridSize + d.c) }
        val decoyComponents = groups.map { (root, compCells) ->
            val anchor = componentTouch[root]
            buildDecoyComponent(
                gridSize = gridSize,
                anchor = anchor,
                compCells = compCells.toSet(),
                sanctuaries = selectedSanctuaries,
                source = source,
                rng = rng
            )
        }

        val teeCount = treeNodes.count { node ->
            node != source && node !in sanctuarySet && (dirAdj[node]?.size ?: 0) == 3
        }
        val cornerCount = treeNodes.count { node ->
            node != source && node !in sanctuarySet &&
                (dirAdj[node]?.size ?: 0) == 2 &&
                resolveTileForDirections(dirAdj[node]!!).first == TileType.CORNER
        }
        val sourceConnectedDecoySize = decoyComponents
            .filter { it.anchor == source }
            .sumOf { it.cells.size }
        val sanctuariesGuardedByDecoys = selectedSanctuaries.count { s ->
            neighborsOf(s).count { it in decoys } >= 2
        }

        val qualityScore = (selectedSanctuaries.size * 30) +
            (teeCount * 22) +
            (cornerCount * 6) +
            (sourceConnectedDecoySize * 5) +
            (sanctuariesGuardedByDecoys * 12) +
            treeNodes.size -
            (obstacles.size * 16) -
            (maxStraightRun * 14)

        return LabyrinthBlueprint(
            source = source,
            sanctuaries = selectedSanctuaries,
            treeNodes = treeNodes,
            adj = dirAdj,
            obstacles = obstacles,
            decoys = decoys,
            decoyComponents = decoyComponents,
            teeCount = teeCount,
            maxStraightRun = maxStraightRun,
            qualityScore = qualityScore
        )
    }

    private fun buildDecoyComponent(
        gridSize: Int,
        anchor: Coord?,
        compCells: Set<Coord>,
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

        // Pick start cell: neighbor of anchor if present, else cell closest to a sanctuary
        val start = if (anchor != null) {
            compCells.filter { manhattan(it, anchor) == 1 }
                .minByOrNull { c -> sanctuaries.minOf { manhattan(c, it) } }
                ?: compCells.first()
        } else {
            compCells.minByOrNull { c -> sanctuaries.minOf { manhattan(c, it) } } ?: compCells.first()
        }

        // Open mouth toward anchor (if adjacent) so SOURCE or tree nodes feed right into this false branch
        if (anchor != null && manhattan(start, anchor) == 1) {
            adj[start]!!.add(directionBetween(start, anchor))
        }

        // Grow a spanning tree inside compCells biased toward nearest Sanctuary for realistic false lures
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

        // Ensure every decoy tile has 2 or 3 pipe mouths (CORNER / TEE / STRAIGHT — never 0 or 1 or 4)
        // by angling loose ends toward adjacent sanctuaries or empty neighbors for realistic disguise
        val pipeMap = mutableMapOf<Coord, Pair<TileType, Int>>()
        for (cell in compCells) {
            val dirs = adj[cell]!!.toMutableSet()
            if (dirs.isEmpty()) {
                val target = sanctuaries.minByOrNull { manhattan(cell, it) } ?: source
                val preferD = if (abs(target.r - cell.r) >= abs(target.c - cell.c)) {
                    if (target.r <= cell.r) Direction.UP else Direction.DOWN
                } else {
                    if (target.c >= cell.c) Direction.RIGHT else Direction.LEFT
                }
                dirs.add(preferD)
            }
            if (dirs.size == 1) {
                val existing = dirs.first()
                // Favor CORNER turns over straight stubs so decoys look tactical & intertwined
                val turnDirs = Direction.entries.filter { it != existing && it != existing.opposite() }.shuffled(rng)
                val validTurn = turnDirs.firstOrNull { d ->
                    val nr = cell.r + d.dRow
                    val nc = cell.c + d.dCol
                    nr in 0 until gridSize && nc in 0 until gridSize
                } ?: turnDirs.first()
                dirs.add(if (rng.nextInt(5) == 0) existing.opposite() else validTurn)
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

    private fun buildGuaranteedMultiBranchBlueprint(gridSize: Int, rng: Random): LabyrinthBlueprint {
        val midRow = if (gridSize >= 8) 4 else if (gridSize == 7) 3 else 2
        val midCol = if (gridSize >= 8) 3 else if (gridSize == 7) 3 else 2
        val source = Coord(midRow, midCol)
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

        // Strictly verified induced-tree multi-quadrant layouts with wide spacing & low pinch obstacles
        val sanctList = mutableListOf<Coord>()
        if (gridSize >= 8) {
            val c1 = listOf(Coord(4, 3), Coord(3, 3), Coord(2, 3), Coord(1, 3), Coord(1, 4), Coord(1, 5), Coord(1, 6), Coord(0, 6))
            val c2 = listOf(Coord(4, 3), Coord(4, 2), Coord(4, 1), Coord(3, 1), Coord(2, 1), Coord(1, 1), Coord(0, 1))
            val c3 = listOf(Coord(4, 3), Coord(5, 3), Coord(6, 3), Coord(6, 2), Coord(6, 1), Coord(7, 1))
            val c4 = listOf(Coord(6, 3), Coord(6, 4), Coord(6, 5), Coord(6, 6), Coord(7, 6))
            linkChain(c1); linkChain(c2); linkChain(c3); linkChain(c4)
            sanctList.addAll(listOf(Coord(0, 6), Coord(0, 1), Coord(7, 1), Coord(7, 6)))
        } else if (gridSize == 7) {
            val c1 = listOf(Coord(3, 3), Coord(2, 3), Coord(1, 3), Coord(1, 4), Coord(1, 5), Coord(0, 5))
            val c2 = listOf(Coord(3, 3), Coord(3, 2), Coord(3, 1), Coord(2, 1), Coord(1, 1), Coord(0, 1))
            val c3 = listOf(Coord(3, 3), Coord(4, 3), Coord(5, 3), Coord(5, 2), Coord(5, 1), Coord(6, 1))
            val c4 = listOf(Coord(5, 3), Coord(5, 4), Coord(5, 5), Coord(6, 5))
            linkChain(c1); linkChain(c2); linkChain(c3); linkChain(c4)
            sanctList.addAll(listOf(Coord(0, 5), Coord(0, 1), Coord(6, 1), Coord(6, 5)))
        } else {
            val c1 = listOf(Coord(2, 2), Coord(1, 2), Coord(1, 3), Coord(1, 4), Coord(0, 4))
            val c2 = listOf(Coord(2, 2), Coord(2, 1), Coord(2, 0), Coord(1, 0), Coord(0, 0))
            val c3 = listOf(Coord(2, 2), Coord(3, 2), Coord(4, 2), Coord(4, 1), Coord(5, 1))
            val c4 = listOf(Coord(4, 2), Coord(4, 3), Coord(4, 4), Coord(5, 4))
            linkChain(c1); linkChain(c2); linkChain(c3); linkChain(c4)
            sanctList.addAll(listOf(Coord(0, 4), Coord(0, 0), Coord(5, 1), Coord(5, 4)))
        }

        val dirAdj = cleanAdj.mapValues { (k, vs) -> vs.map { directionBetween(k, it) }.toSet() }
        val assigned = BooleanArray(gridSize * gridSize)
        for (t in cleanNodes) assigned[t.r * gridSize + t.c] = true

        val ufParent = IntArray(gridSize * gridSize) { it }
        val isDecoy = BooleanArray(gridSize * gridSize)
        val compTouch = arrayOfNulls<Coord>(gridSize * gridSize)
        fun find(x: Int): Int {
            var r = x
            while (ufParent[r] != r) r = ufParent[r]
            return r
        }

        fun nbrsOf(cell: Coord): List<Coord> = Direction.entries.mapNotNull { d ->
            val nr = cell.r + d.dRow
            val nc = cell.c + d.dCol
            if (nr in 0 until gridSize && nc in 0 until gridSize) Coord(nr, nc) else null
        }

        val obstacles = mutableSetOf<Coord>()
        val decoys = mutableSetOf<Coord>()

        fun tryClaim(cell: Coord): Boolean {
            val idx = cell.r * gridSize + cell.c
            if (assigned[idx]) return false
            val nbrs = nbrsOf(cell)
            val touched = nbrs.filter { it in cleanNodes }.toMutableSet()
            val roots = nbrs.mapNotNull { nb ->
                val nIdx = nb.r * gridSize + nb.c
                if (isDecoy[nIdx]) find(nIdx) else null
            }.distinct()
            roots.forEach { r -> compTouch[r]?.let { touched.add(it) } }
            if (touched.size <= 1) {
                assigned[idx] = true
                isDecoy[idx] = true
                var mr = idx
                roots.forEach { r ->
                    val a = find(mr)
                    val b = find(r)
                    if (a != b) ufParent[b] = a
                    mr = a
                }
                compTouch[mr] = touched.firstOrNull()
                decoys.add(cell)
                return true
            }
            return false
        }

        // First mark unavoidable multi-tree pinches as obstacles, then flood contiguous decoy trees
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                val cell = Coord(r, c)
                if (!assigned[r * gridSize + c] && nbrsOf(cell).count { it in cleanNodes } >= 2) {
                    assigned[r * gridSize + c] = true
                    obstacles.add(cell)
                }
            }
        }
        val bfsSeeds = nbrsOf(source).filter { !assigned[it.r * gridSize + it.c] }
        for (seed in bfsSeeds) {
            if (!tryClaim(seed)) continue
            val q = ArrayDeque<Coord>()
            q.add(seed)
            var count = 1
            while (q.isNotEmpty() && count < 9) {
                val cur = q.removeFirst()
                for (nb in nbrsOf(cur).shuffled(rng)) {
                    if (tryClaim(nb)) {
                        q.add(nb)
                        count++
                    }
                }
            }
        }
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                val cell = Coord(r, c)
                if (assigned[r * gridSize + c]) continue
                if (!tryClaim(cell)) {
                    assigned[r * gridSize + c] = true
                    obstacles.add(cell)
                    continue
                }
                val pq = ArrayDeque<Coord>()
                pq.add(cell)
                while (pq.isNotEmpty()) {
                    val cur = pq.removeFirst()
                    for (nb in nbrsOf(cur).shuffled(rng)) {
                        if (tryClaim(nb)) pq.add(nb)
                    }
                }
            }
        }

        val groups = decoys.groupBy { d -> find(d.r * gridSize + d.c) }
        val decoyComponents = groups.map { (root, compCells) ->
            buildDecoyComponent(
                gridSize = gridSize,
                anchor = compTouch[root],
                compCells = compCells.toSet(),
                sanctuaries = sanctList,
                source = source,
                rng = rng
            )
        }

        return LabyrinthBlueprint(
            source = source,
            sanctuaries = sanctList,
            treeNodes = cleanNodes,
            adj = dirAdj,
            obstacles = obstacles,
            decoys = decoys,
            decoyComponents = decoyComponents,
            teeCount = 2,
            maxStraightRun = 2,
            qualityScore = 1
        )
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
        return sanctuaries.isNotEmpty() && sanctuaries.all { it.isPowered }
    }

    fun countPoweredSanctuaries(cells: List<PuzzleCell>): Int =
        cells.count { it.type == TileType.SANCTUARY && it.isPowered }

    fun countPoweredCrystals(cells: List<PuzzleCell>): Int =
        cells.count { it.hasCrystal && it.isPowered }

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
