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

    fun generateLevel(levelNumber: Int): PuzzleLevel {
        val clampedLevel = levelNumber.coerceIn(1, WorldCatalog.TOTAL_LEVELS)
        val worldNumber = WorldCatalog.worldForLevel(clampedLevel).number
        val isBoss = WorldCatalog.isBossLevel(clampedLevel)

        if (isBoss) {
            return generateBossLevel(clampedLevel, worldNumber)
        }

        val gridSize = when {
            worldNumber >= 5 -> 8
            worldNumber >= 2 -> 7
            clampedLevel <= 5 -> 4
            clampedLevel <= 25 -> 5
            else -> 6
        }

        val sanctuaryTargetCount = when {
            isBoss -> 5
            worldNumber >= 5 -> 5
            worldNumber >= 2 -> 4
            clampedLevel <= 2 -> 1
            clampedLevel <= 25 -> 2
            else -> 3
        }

        val obstacleTargetCount = when {
            isBoss -> (5 + (worldNumber / 10)).coerceAtMost(8)
            worldNumber >= 40 -> 7
            worldNumber >= 11 -> 6
            worldNumber >= 3 -> 5
            worldNumber == 2 -> 4
            clampedLevel <= 4 -> 0
            clampedLevel <= 15 -> 1
            else -> 2
        }

        val crystalTargetCount = when {
            isBoss -> 4
            clampedLevel <= 2 -> 1
            clampedLevel <= 25 -> 2
            else -> 3
        }

        val rng = Random(clampedLevel * 104729L + 7919L)

        val source = when {
            clampedLevel == 1 -> Coord(1, 0)
            clampedLevel <= 4 -> Coord(0, 0)
            else -> Coord(rng.nextInt(gridSize), rng.nextInt(gridSize))
        }

        val sanctuaries = mutableListOf<Coord>()
        val candidates = mutableListOf<Coord>()
        val minDist = if (isBoss || worldNumber >= 2) 3 else 2
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                val coord = Coord(r, c)
                if (coord != source && manhattan(coord, source) >= minDist) {
                    candidates.add(coord)
                }
            }
        }
        candidates.shuffle(rng)
        if (isBoss || worldNumber >= 2) {
            val ranked = candidates.map { it to (manhattan(it, source) + rng.nextInt(3)) }
                .sortedByDescending { it.second }
                .map { it.first }
            candidates.clear()
            candidates.addAll(ranked)
        }
        for (c in candidates) {
            if (sanctuaries.size >= sanctuaryTargetCount) break
            if (sanctuaries.none { manhattan(it, c) < 2 }) {
                sanctuaries.add(c)
            }
        }
        if (sanctuaries.isEmpty()) {
            sanctuaries.add(Coord(gridSize - 1, gridSize - 1))
        }

        val obstacles = mutableSetOf<Coord>()
        val obstaclePool = candidates.filter { it !in sanctuaries }.shuffled(rng)
        for (obs in obstaclePool) {
            if (obstacles.size >= obstacleTargetCount) break
            obstacles.add(obs)
            if (!allReachable(gridSize, source, sanctuaries, obstacles)) {
                obstacles.remove(obs)
            }
        }

        val parentMap = mutableMapOf<Coord, Coord?>()
        val childrenMap = mutableMapOf<Coord, MutableList<Coord>>()
        val visited = mutableSetOf<Coord>()

        fun dfs(curr: Coord) {
            visited.add(curr)
            val dirs = Direction.entries.shuffled(rng).let { shuffled ->
                if (isBoss || worldNumber >= 2) {
                    // Bias twisting perimeter routes for harder multi-turn paths
                    shuffled.map { d ->
                        val nr = curr.r + d.dRow
                        val nc = curr.c + d.dCol
                        val edgeBonus = if (nr == 0 || nr == gridSize - 1 || nc == 0 || nc == gridSize - 1) 2 else 0
                        d to (edgeBonus + rng.nextInt(3))
                    }.sortedByDescending { it.second }.map { it.first }
                } else {
                    shuffled
                }
            }
            for (d in dirs) {
                val next = Coord(curr.r + d.dRow, curr.c + d.dCol)
                if (next.r in 0 until gridSize && next.c in 0 until gridSize &&
                    next !in obstacles && next !in visited
                ) {
                    val existingDeg = (if (parentMap[curr] != null) 1 else 0) + (childrenMap[curr]?.size ?: 0)
                    if (curr != source && existingDeg >= 3) continue
                    parentMap[next] = curr
                    childrenMap.getOrPut(curr) { mutableListOf() }.add(next)
                    dfs(next)
                }
            }
        }

        parentMap[source] = null
        dfs(source)

        if (!sanctuaries.all { it in visited }) {
            parentMap.clear()
            childrenMap.clear()
            visited.clear()
            val queue = ArrayDeque<Coord>()
            queue.add(source)
            visited.add(source)
            parentMap[source] = null
            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                for (d in Direction.entries.shuffled(rng)) {
                    val next = Coord(curr.r + d.dRow, curr.c + d.dCol)
                    if (next.r in 0 until gridSize && next.c in 0 until gridSize &&
                        next !in obstacles && next !in visited
                    ) {
                        visited.add(next)
                        parentMap[next] = curr
                        childrenMap.getOrPut(curr) { mutableListOf() }.add(next)
                        queue.add(next)
                    }
                }
            }
        }

        val requiredNodes = mutableSetOf<Coord>()
        val edgeMap = mutableMapOf<Coord, MutableSet<Direction>>()
        requiredNodes.add(source)

        for (s in sanctuaries) {
            var curr: Coord? = s
            while (curr != null) {
                requiredNodes.add(curr)
                val p = parentMap[curr]
                if (p != null) {
                    val dirFromP = directionBetween(p, curr)
                    val dirToP = dirFromP.opposite()
                    edgeMap.getOrPut(p) { mutableSetOf() }.add(dirFromP)
                    edgeMap.getOrPut(curr) { mutableSetOf() }.add(dirToP)
                }
                curr = p
            }
        }

        val pathIntermediates = requiredNodes.filter { it != source && it !in sanctuaries }.shuffled(rng)
        val crystalCoords = pathIntermediates.take(crystalTargetCount).toSet()

        val cells = MutableList(gridSize * gridSize) { idx ->
            val r = idx / gridSize
            val c = idx % gridSize
            val coord = Coord(r, c)
            when {
                coord == source -> PuzzleCell(
                    row = r, col = c, type = TileType.SOURCE,
                    rotation = 0, solvedRotation = 0, isLocked = true,
                    isPartOfSolution = true
                )
                coord in sanctuaries -> PuzzleCell(
                    row = r, col = c, type = TileType.SANCTUARY,
                    rotation = 0, solvedRotation = 0, isLocked = true,
                    isPartOfSolution = true
                )
                coord in obstacles -> PuzzleCell(
                    row = r, col = c, type = TileType.OBSTACLE,
                    rotation = 0, solvedRotation = 0, isLocked = true,
                    isPartOfSolution = false
                )
                coord in requiredNodes -> {
                    val dirs = edgeMap[coord] ?: emptySet()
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
                    val decoyType = if (isBoss || worldNumber >= 2) {
                        // Zero empty tiles on World 2+ and Ghost Bosses: dense deceptive mirage network!
                        when (rng.nextInt(12)) {
                            0, 1, 2, 3, 4 -> TileType.TEE
                            5, 6, 7, 8 -> TileType.CORNER
                            9, 10 -> TileType.STRAIGHT
                            else -> TileType.CROSS
                        }
                    } else {
                        when (rng.nextInt(10)) {
                            0, 1, 2, 3 -> TileType.CORNER
                            4, 5, 6 -> TileType.STRAIGHT
                            7, 8 -> TileType.TEE
                            else -> TileType.EMPTY
                        }
                    }
                    val rot = if (decoyType.isRotatable) rng.nextInt(4) else 0
                    PuzzleCell(
                        row = r, col = c, type = decoyType,
                        rotation = rot, solvedRotation = rot,
                        isLocked = !decoyType.isRotatable,
                        isPartOfSolution = false
                    )
                }
            }
        }

        val isTough = isBoss || worldNumber >= 2
        for (i in cells.indices) {
            val cell = cells[i]
            if (cell.isPartOfSolution && cell.type.isRotatable) {
                val scrambleSteps = when (cell.type) {
                    TileType.STRAIGHT -> if (isTough || rng.nextBoolean()) 1 else 0
                    else -> if (isTough) {
                        // On tough worlds & Ghost Bosses, require 1..3 steps and favor 2..3 CW turns
                        when (rng.nextInt(5)) {
                            0 -> 1
                            1, 2 -> 2
                            else -> 3
                        }
                    } else {
                        rng.nextInt(1, 4)
                    }
                }
                val newRot = (cell.solvedRotation + scrambleSteps) % 4
                cells[i] = cell.copy(rotation = newRot)
            }
        }

        var currentMinMoves = cells.sumOf { c ->
            if (c.isPartOfSolution && c.type.isRotatable) {
                rotationsToMatch(c.rotation, c.solvedRotation, c.type)
            } else 0
        }
        if (currentMinMoves < 3) {
            for (i in cells.indices) {
                val cell = cells[i]
                if (cell.isPartOfSolution && cell.type.isRotatable && rotationsToMatch(cell.rotation, cell.solvedRotation, cell.type) == 0) {
                    val newRot = (cell.solvedRotation + 1) % 4
                    cells[i] = cell.copy(rotation = newRot)
                    currentMinMoves += rotationsToMatch(newRot, cell.solvedRotation, cell.type)
                    if (currentMinMoves >= 3) break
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
        }
        if (isSolved(evaluated)) {
            for (i in cells.indices) {
                val c = cells[i]
                if (!c.isPartOfSolution && c.type != TileType.OBSTACLE && c.type != TileType.EMPTY) {
                    cells[i] = c.copy(type = TileType.EMPTY, rotation = 0, solvedRotation = 0, isLocked = true)
                }
            }
            evaluated = evaluateConnectivity(gridSize, cells)
        }

        val exactMinMoves = cells.sumOf { c ->
            if (c.isPartOfSolution && c.type.isRotatable) {
                rotationsToMatch(c.rotation, c.solvedRotation, c.type)
            } else 0
        }

        // World 1 is welcoming; Worlds 2..3 leave only 1 spare move; Worlds 4..100 & Ghost Bosses leave ZERO spare moves!
        val moveMargin = when {
            isBoss -> 0
            worldNumber >= 4 -> 0
            worldNumber >= 2 -> 1
            clampedLevel <= 5 -> 6
            clampedLevel <= 20 -> 4
            else -> 3
        }
        val parMoves = exactMinMoves + if (isBoss || worldNumber >= 2) 0 else 1
        val maxMoves = (exactMinMoves + moveMargin).coerceAtLeast(exactMinMoves)
        val baseReward = (120L + (clampedLevel * 12L)) * if (isBoss) 2L else 1L

        return PuzzleLevel(
            levelNumber = clampedLevel,
            worldNumber = worldNumber,
            isBossLevel = isBoss,
            title = WorldCatalog.levelTitle(clampedLevel),
            gridSize = gridSize,
            parMoves = parMoves,
            maxMoves = maxMoves,
            baseRewardPoints = baseReward,
            sanctuaryCount = sanctuaries.size,
            crystalCount = crystalCoords.size,
            initialCells = evaluated
        )
    }

    private data class BossBlueprint(
        val source: Coord,
        val sanctuaries: List<Coord>,
        val treeNodes: Set<Coord>,
        val adj: Map<Coord, Set<Direction>>,
        val obstacles: Set<Coord>,
        val decoys: Set<Coord>,
        val qualityScore: Int
    )

    /**
     * Generates a fiendishly deceptive 8x8 Boss puzzle with:
     * 1. An induced tree T (zero shortcuts between any two solution tiles; max degree 3 so every
     *    rotatable tile has a unique orientation; every leaf of T is a Sanctuary).
     * 2. Union-Find isolated decoy pipe clusters: each decoy cluster touches at most ONE node of T,
     *    making it mathematically impossible for any alternate path to exist anywhere on the board.
     * 3. Zero crystal spoilers, zero empty cells, and maxMoves == parMoves == exactMinMoves.
     */
    private fun generateBossLevel(clampedLevel: Int, worldNumber: Int): PuzzleLevel {
        val gridSize = 8
        var bestBlueprint: BossBlueprint? = null

        for (attempt in 0 until 80) {
            val rng = Random(clampedLevel * 104729L + 7919L + attempt * 4999L)
            val candidate = tryBuildBossBlueprint(gridSize, rng) ?: continue
            if (bestBlueprint == null || candidate.qualityScore > bestBlueprint.qualityScore) {
                bestBlueprint = candidate
            }
            if (candidate.sanctuaries.size >= 4 &&
                candidate.treeNodes.size >= 24 &&
                candidate.obstacles.size <= 18 &&
                candidate.decoys.size >= 20
            ) {
                break
            }
        }

        val bp = bestBlueprint ?: buildGuaranteedSpiralBossBlueprint(gridSize, Random(clampedLevel * 104729L + 7919L))
        val rng = Random(clampedLevel * 131071L + 9973L)
        val sourceNeighbors = Direction.entries.mapNotNull { d ->
            val nr = bp.source.r + d.dRow
            val nc = bp.source.c + d.dCol
            if (nr in 0 until gridSize && nc in 0 until gridSize) Coord(nr, nc) else null
        }.toSet()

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
                        hasCrystal = false
                    )
                }
                else -> {
                    // Use the exact same rotatable pipe shapes (CORNER, TEE, STRAIGHT) so decoys are indistinguishable
                    val decoyType = when (rng.nextInt(10)) {
                        0, 1, 2, 3 -> TileType.CORNER
                        4, 5, 6, 7 -> TileType.TEE
                        else -> TileType.STRAIGHT
                    }
                    var rot = rng.nextInt(4)
                    // Frequently point a decoy touching SOURCE toward SOURCE to create an illuminated fake trap
                    if (coord in sourceNeighbors && rng.nextInt(3) != 0) {
                        val dirToSource = directionBetween(coord, bp.source)
                        val matchingRots = (0..3).filter { dirToSource in decoyType.connectionsAt(it) }
                        if (matchingRots.isNotEmpty()) {
                            rot = matchingRots[rng.nextInt(matchingRots.size)]
                        }
                    }
                    PuzzleCell(
                        row = r, col = c, type = decoyType,
                        rotation = rot, solvedRotation = rot,
                        isLocked = false,
                        isPartOfSolution = false,
                        hasCrystal = false
                    )
                }
            }
        }

        // Scramble solution tiles: always scramble source-adjacent tiles, and ~85% of remaining tiles
        // so players cannot blindly assume every single path tile needs tapping.
        for (i in cells.indices) {
            val cell = cells[i]
            if (cell.isPartOfSolution && cell.type.isRotatable) {
                val coord = Coord(cell.row, cell.col)
                val mustScramble = coord in sourceNeighbors || rng.nextInt(100) < 86
                if (mustScramble) {
                    val scrambleSteps = when (cell.type) {
                        TileType.STRAIGHT -> 1
                        else -> when (rng.nextInt(6)) {
                            0 -> 1
                            1, 2 -> 2
                            else -> 3
                        }
                    }
                    cells[i] = cell.copy(rotation = (cell.solvedRotation + scrambleSteps) % 4)
                }
            }
        }

        // Guarantee minimum move complexity (>= 20 moves on Boss levels)
        var exactMinMoves = cells.sumOf { c ->
            if (c.isPartOfSolution && c.type.isRotatable) {
                rotationsToMatch(c.rotation, c.solvedRotation, c.type)
            } else 0
        }
        if (exactMinMoves < 20) {
            for (i in cells.indices) {
                val c = cells[i]
                if (c.isPartOfSolution && c.type.isRotatable && rotationsToMatch(c.rotation, c.solvedRotation, c.type) == 0) {
                    val steps = if (c.type == TileType.STRAIGHT) 1 else 2
                    cells[i] = c.copy(rotation = (c.solvedRotation + steps) % 4)
                    exactMinMoves += rotationsToMatch(cells[i].rotation, c.solvedRotation, c.type)
                    if (exactMinMoves >= 20) break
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

        val baseReward = (120L + (clampedLevel * 12L)) * 2L

        return PuzzleLevel(
            levelNumber = clampedLevel,
            worldNumber = worldNumber,
            isBossLevel = true,
            title = WorldCatalog.levelTitle(clampedLevel),
            gridSize = gridSize,
            parMoves = exactMinMoves,
            maxMoves = exactMinMoves,
            baseRewardPoints = baseReward,
            sanctuaryCount = bp.sanctuaries.size,
            crystalCount = 0,
            initialCells = evaluated
        )
    }

    private fun tryBuildBossBlueprint(gridSize: Int, rng: Random): BossBlueprint? {
        fun neighborsOf(c: Coord): List<Coord> = Direction.entries.mapNotNull { d ->
            val nr = c.r + d.dRow
            val nc = c.c + d.dCol
            if (nr in 0 until gridSize && nc in 0 until gridSize) Coord(nr, nc) else null
        }

        val source = Coord(rng.nextInt(gridSize), rng.nextInt(gridSize))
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

        fun growArm(start: Coord, maxSteps: Int) {
            var curr = start
            repeat(maxSteps) {
                val parent = parentMap[curr]
                val incomingDir = if (parent != null) directionBetween(parent, curr) else null
                val candidates = neighborsOf(curr).filter { canExtend(curr, it) }
                if (candidates.isEmpty()) return

                val scored = candidates.map { next ->
                    val outDir = directionBetween(curr, next)
                    val turnBonus = if (incomingDir != null && outDir != incomingDir) 4 else 0
                    // Warnsdorff heuristic: prefer cells with fewer future induced exits to pack a tight labyrinth
                    val futureExits = neighborsOf(next).count { nn ->
                        nn != curr && nn !in treeNodes && neighborsOf(nn).none { it in treeNodes }
                    }
                    val tightnessBonus = (4 - futureExits).coerceAtLeast(0) * 2
                    next to (turnBonus + tightnessBonus + rng.nextInt(3))
                }.sortedByDescending { it.second }

                val chosen = scored.first().first
                treeNodes.add(chosen)
                treeAdj.getOrPut(curr) { linkedSetOf() }.add(chosen)
                treeAdj.getOrPut(chosen) { linkedSetOf() }.add(curr)
                parentMap[chosen] = curr
                depthMap[chosen] = (depthMap[curr] ?: 0) + 1
                curr = chosen
            }
        }

        // Grow main long serpent spine
        growArm(source, 20)

        // Grow secondary branches off internal nodes (and source) to create 4-5 twisted arms
        repeat(8) {
            val branchCandidates = treeNodes.filter { node ->
                val deg = treeAdj[node]?.size ?: 0
                val depth = depthMap[node] ?: 0
                deg < 3 && (node == source || depth in 1..15) &&
                    neighborsOf(node).any { canExtend(node, it) }
            }
            if (branchCandidates.isNotEmpty()) {
                val root = if (it == 0 && (treeAdj[source]?.size ?: 0) < 2) {
                    source
                } else {
                    branchCandidates[rng.nextInt(branchCandidates.size)]
                }
                growArm(root, rng.nextInt(5, 11))
            }
        }

        // Select up to 4 deep leaves as Sanctuaries (minimum depth 4, fallback 3)
        val deepLeaves = treeNodes.filter { node ->
            node != source && (treeAdj[node]?.size ?: 0) == 1 && (depthMap[node] ?: 0) >= 4
        }.ifEmpty {
            treeNodes.filter { node ->
                node != source && (treeAdj[node]?.size ?: 0) == 1 && (depthMap[node] ?: 0) >= 3
            }
        }
        if (deepLeaves.size < 3) return null

        val targetSanctuaries = minOf(4, deepLeaves.size)
        val selectedSanctuaries = mutableListOf<Coord>()
        val remainingLeaves = deepLeaves.toMutableList()
        while (selectedSanctuaries.size < targetSanctuaries && remainingLeaves.isNotEmpty()) {
            val scoredLeaf = remainingLeaves.map { leaf ->
                val d = depthMap[leaf] ?: 0
                val minSpread = if (selectedSanctuaries.isEmpty()) 0 else selectedSanctuaries.minOf { manhattan(it, leaf) }
                leaf to (d * 2 + minSpread * 2 + rng.nextInt(2))
            }.maxByOrNull { it.second }!!.first
            selectedSanctuaries.add(scoredLeaf)
            remainingLeaves.remove(scoredLeaf)
        }

        // Prune treeNodes to the minimal Steiner subtree spanning `source` and `selectedSanctuaries`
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

        if (treeNodes.size < 18) return null
        if (treeNodes.any { (treeAdj[it]?.size ?: 0) > 3 }) return null

        val dirAdj = mutableMapOf<Coord, Set<Direction>>()
        for (node in treeNodes) {
            val dirs = treeAdj[node].orEmpty().map { nb -> directionBetween(node, nb) }.toSet()
            dirAdj[node] = dirs
        }

        // Partition all non-tree cells using Union-Find so NO decoy cluster touches >= 2 nodes of T
        val nonTreeCells = mutableListOf<Coord>()
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                val coord = Coord(r, c)
                if (coord !in treeNodes) nonTreeCells.add(coord)
            }
        }

        val sanctuaryAdj = nonTreeCells.filter { c -> neighborsOf(c).any { it in sanctuarySet } }.shuffled(rng)
        val sourceAdj = nonTreeCells.filter { c -> c !in sanctuaryAdj && source in neighborsOf(c) }.shuffled(rng)
        val treeAdjCells = nonTreeCells.filter { c ->
            c !in sanctuaryAdj && c !in sourceAdj && neighborsOf(c).any { it in treeNodes }
        }.shuffled(rng)
        val outerCells = nonTreeCells.filter { c ->
            c !in sanctuaryAdj && c !in sourceAdj && c !in treeAdjCells
        }.shuffled(rng)

        val orderedRest = sanctuaryAdj + sourceAdj + treeAdjCells + outerCells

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

        for (cell in orderedRest) {
            val idx = cell.r * gridSize + cell.c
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
                isDecoy[idx] = true
                var mergedRoot = idx
                for (root in adjDecoyRoots) {
                    mergedRoot = union(mergedRoot, root)
                }
                componentTouch[mergedRoot] = touchedTree.firstOrNull()
                decoys.add(cell)
            } else {
                obstacles.add(cell)
            }
        }

        if (obstacles.size > 26 || decoys.size < 14) return null

        val cornerOrTeeCount = treeNodes.count { node ->
            node != source && node !in sanctuarySet && (dirAdj[node]?.size ?: 0) >= 2 &&
                resolveTileForDirections(dirAdj[node]!!).first != TileType.STRAIGHT
        }
        val sanctuariesSurroundedByDecoys = selectedSanctuaries.count { s ->
            neighborsOf(s).count { it in decoys } >= 2
        }

        val qualityScore = (selectedSanctuaries.size * 25) +
            treeNodes.size +
            (cornerOrTeeCount * 2) +
            (sanctuariesSurroundedByDecoys * 10) +
            decoys.size -
            (obstacles.size * 2)

        return BossBlueprint(
            source = source,
            sanctuaries = selectedSanctuaries,
            treeNodes = treeNodes,
            adj = dirAdj,
            obstacles = obstacles,
            decoys = decoys,
            qualityScore = qualityScore
        )
    }

    private fun buildGuaranteedSpiralBossBlueprint(gridSize: Int, rng: Random): BossBlueprint {
        val source = Coord(0, 0)
        val cleanAdj = mutableMapOf<Coord, MutableSet<Coord>>()
        fun clink(a: Coord, b: Coord) {
            cleanAdj.getOrPut(a) { linkedSetOf() }.add(b)
            cleanAdj.getOrPut(b) { linkedSetOf() }.add(a)
        }
        val arm1 = listOf(Coord(0, 0), Coord(0, 1), Coord(0, 2), Coord(0, 3), Coord(0, 4), Coord(0, 5), Coord(0, 6), Coord(1, 6), Coord(2, 6), Coord(3, 6), Coord(4, 6), Coord(5, 6), Coord(6, 6))
        for (i in 0 until arm1.size - 1) clink(arm1[i], arm1[i + 1])
        val arm2 = listOf(Coord(0, 0), Coord(1, 0), Coord(2, 0), Coord(2, 1), Coord(2, 2), Coord(2, 3), Coord(2, 4), Coord(3, 4), Coord(4, 4), Coord(5, 4), Coord(6, 4), Coord(6, 3), Coord(6, 2), Coord(6, 1))
        for (i in 0 until arm2.size - 1) clink(arm2[i], arm2[i + 1])
        val arm3 = listOf(Coord(4, 4), Coord(4, 3), Coord(4, 2), Coord(4, 1))
        for (i in 0 until arm3.size - 1) clink(arm3[i], arm3[i + 1])
        val cleanNodes = (arm1 + arm2 + arm3).toSet()

        val cleanSanctuaries = listOf(Coord(6, 6), Coord(6, 1), Coord(4, 1))
        val dirAdj = cleanAdj.mapValues { (k, vs) -> vs.map { directionBetween(k, it) }.toSet() }
        val nonTree = (0 until gridSize).flatMap { r -> (0 until gridSize).map { c -> Coord(r, c) } }
            .filter { it !in cleanNodes }
            .shuffled(rng)
        // Conservative isolation: any cell touching >= 2 treeNodes or adjacent to another nonTree cell touching a different treeNode -> OBSTACLE
        val ufParent = IntArray(gridSize * gridSize) { it }
        val isDecoy = BooleanArray(gridSize * gridSize)
        val compTouch = arrayOfNulls<Coord>(gridSize * gridSize)
        fun find(x: Int): Int {
            var r = x
            while (ufParent[r] != r) r = ufParent[r]
            return r
        }
        val obstacles = mutableSetOf<Coord>()
        val decoys = mutableSetOf<Coord>()
        for (cell in nonTree) {
            val idx = cell.r * gridSize + cell.c
            val nbrs = Direction.entries.mapNotNull { d ->
                val nr = cell.r + d.dRow
                val nc = cell.c + d.dCol
                if (nr in 0 until gridSize && nc in 0 until gridSize) Coord(nr, nc) else null
            }
            val touched = nbrs.filter { it in cleanNodes }.toMutableSet()
            val roots = nbrs.mapNotNull { nb ->
                val nIdx = nb.r * gridSize + nb.c
                if (isDecoy[nIdx]) find(nIdx) else null
            }.distinct()
            roots.forEach { r -> compTouch[r]?.let { touched.add(it) } }
            if (touched.size <= 1) {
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
            } else {
                obstacles.add(cell)
            }
        }
        return BossBlueprint(
            source = source,
            sanctuaries = cleanSanctuaries,
            treeNodes = cleanNodes,
            adj = dirAdj,
            obstacles = obstacles,
            decoys = decoys,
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

    private fun allReachable(
        gridSize: Int,
        source: Coord,
        targets: List<Coord>,
        obstacles: Set<Coord>
    ): Boolean {
        val visited = mutableSetOf<Coord>()
        val queue = ArrayDeque<Coord>()
        queue.add(source)
        visited.add(source)
        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            for (d in Direction.entries) {
                val next = Coord(curr.r + d.dRow, curr.c + d.dCol)
                if (next.r in 0 until gridSize && next.c in 0 until gridSize &&
                    next !in obstacles && next !in visited
                ) {
                    visited.add(next)
                    queue.add(next)
                }
            }
        }
        return targets.all { it in visited }
    }

    private fun manhattan(a: Coord, b: Coord): Int = abs(a.r - b.r) + abs(a.c - b.c)

    private fun directionBetween(from: Coord, to: Coord): Direction = when {
        to.r < from.r -> Direction.UP
        to.c > from.c -> Direction.RIGHT
        to.r > from.r -> Direction.DOWN
        else -> Direction.LEFT
    }
}
