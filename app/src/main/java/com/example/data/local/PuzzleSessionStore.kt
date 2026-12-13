package com.example.data.local

import android.content.Context
import com.example.data.model.PuzzleCell
import com.example.data.model.PuzzleLevel
import com.example.data.model.TileType
import com.example.ui.viewmodel.PuzzleSessionState

/**
 * Pure-Kotlin lossless serializer for [PuzzleSessionState].
 * Keeps zero Android framework dependencies so active-game anti-cheat persistence
 * can be verified directly on the JVM.
 */
object PuzzleSessionCodec {
    private const val HEADER = "ATELIER_SESSION_V1"
    private const val MAX_GRID_SIZE = 24
    private const val MAX_UNDO_FRAMES = 10

    fun serialize(session: PuzzleSessionState): String {
        val level = session.level
        val sb = StringBuilder(2048)
        sb.append(HEADER).append('\n')
        sb.append(
            listOf(
                level.levelNumber,
                level.worldNumber,
                if (level.isBossLevel) 1 else 0,
                if (level.isFantasticLevel) 1 else 0,
                encodeText(level.title),
                level.gridSize,
                level.parMoves,
                level.maxMoves,
                level.baseRewardPoints,
                level.sanctuaryCount,
                level.crystalCount,
                level.timeLimitSeconds
            ).joinToString("|")
        ).append('\n')

        sb.append(
            listOf(
                session.movesUsed,
                session.maxMovesAllowed,
                session.lastHintedIndex ?: -1,
                session.comboStreak,
                session.bestComboInRun,
                if (session.isOutOfMoves) 1 else 0,
                session.remainingTimeSeconds,
                if (session.isOutOfTime) 1 else 0,
                if (session.hasRecordedLossForAttempt) 1 else 0,
                if (session.usedHintInRun) 1 else 0
            ).joinToString("|")
        ).append('\n')

        appendCellsLine(sb, level.initialCells)
        appendCellsLine(sb, session.cells)

        val frames = session.undoStack.takeLast(MAX_UNDO_FRAMES)
        sb.append(frames.size).append('\n')
        for (frame in frames) {
            appendCellsLine(sb, frame)
        }
        return sb.toString()
    }

    fun deserialize(raw: String?): PuzzleSessionState? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val lines = raw.split('\n').filter { it.isNotEmpty() }
            if (lines.size < 6 || lines[0] != HEADER) return null

            val lvlParts = lines[1].split('|')
            if (lvlParts.size < 12) return null
            val levelNumber = lvlParts[0].toInt()
            val worldNumber = lvlParts[1].toInt()
            val isBoss = lvlParts[2].toInt() == 1
            val isFantastic = lvlParts[3].toInt() == 1
            val title = decodeText(lvlParts[4])
            val gridSize = lvlParts[5].toInt()
            val parMoves = lvlParts[6].toInt()
            val maxMoves = lvlParts[7].toInt()
            val baseRewardPoints = lvlParts[8].toLong()
            val sanctuaryCount = lvlParts[9].toInt()
            val crystalCount = lvlParts[10].toInt()
            val timeLimitSeconds = lvlParts[11].toInt()

            if (gridSize !in 2..MAX_GRID_SIZE) return null
            val expectedCellCount = gridSize * gridSize

            val sessParts = lines[2].split('|')
            if (sessParts.size < 9) return null
            val movesUsed = sessParts[0].toInt().coerceAtLeast(0)
            val maxMovesAllowed = sessParts[1].toInt().coerceAtLeast(1)
            val hintedIdx = sessParts[2].toInt().let { if (it >= 0) it else null }
            val comboStreak = sessParts[3].toInt().coerceAtLeast(0)
            val bestCombo = sessParts[4].toInt().coerceAtLeast(0)
            val isOutOfMoves = sessParts[5].toInt() == 1
            val remainingTimeSeconds = sessParts[6].toInt().coerceAtLeast(0)
            val isOutOfTime = sessParts[7].toInt() == 1
            val hasRecordedLoss = sessParts[8].toInt() == 1
            val usedHintInRun = sessParts.getOrNull(9)?.toIntOrNull() == 1

            val initialCells = parseCellsLine(lines[3], expectedCellCount) ?: return null
            val currentCells = parseCellsLine(lines[4], expectedCellCount) ?: return null

            val undoCount = lines[5].toInt().coerceIn(0, MAX_UNDO_FRAMES)
            val undoFrames = ArrayList<List<PuzzleCell>>(undoCount)
            for (i in 0 until undoCount) {
                val lineIdx = 6 + i
                if (lineIdx >= lines.size) return null
                val frame = parseCellsLine(lines[lineIdx], expectedCellCount) ?: return null
                undoFrames.add(frame)
            }

            val level = PuzzleLevel(
                levelNumber = levelNumber,
                worldNumber = worldNumber,
                isBossLevel = isBoss,
                isFantasticLevel = isFantastic,
                title = title,
                gridSize = gridSize,
                parMoves = parMoves,
                maxMoves = maxMoves,
                baseRewardPoints = baseRewardPoints,
                sanctuaryCount = sanctuaryCount,
                crystalCount = crystalCount,
                timeLimitSeconds = timeLimitSeconds,
                initialCells = initialCells
            )

            PuzzleSessionState(
                level = level,
                cells = currentCells,
                movesUsed = movesUsed,
                maxMovesAllowed = maxMovesAllowed,
                undoStack = undoFrames,
                lastHintedIndex = hintedIdx?.takeIf { it in currentCells.indices },
                comboStreak = comboStreak,
                bestComboInRun = bestCombo,
                victorySummary = null,
                isOutOfMoves = isOutOfMoves,
                remainingTimeSeconds = remainingTimeSeconds,
                isOutOfTime = isOutOfTime,
                hasRecordedLossForAttempt = hasRecordedLoss,
                usedHintInRun = usedHintInRun
            )
        }.getOrNull()
    }

    private fun appendCellsLine(sb: StringBuilder, cells: List<PuzzleCell>) {
        for (i in cells.indices) {
            if (i > 0) sb.append(';')
            val cell = cells[i]
            val flags =
                (if (cell.isLocked) 1 else 0) or
                    (if (cell.isPartOfSolution) 2 else 0) or
                    (if (cell.hasCrystal) 4 else 0) or
                    (if (cell.isPowered) 8 else 0) or
                    (if (cell.isMandatoryCrystal) 16 else 0) or
                    (if (cell.isFixedAnchor) 32 else 0)
            sb.append(cell.row).append(',')
                .append(cell.col).append(',')
                .append(cell.type.ordinal).append(',')
                .append(cell.rotation).append(',')
                .append(cell.solvedRotation).append(',')
                .append(flags)
        }
        sb.append('\n')
    }

    private fun parseCellsLine(line: String, expectedCount: Int): List<PuzzleCell>? {
        val rawCells = line.split(';')
        if (rawCells.size != expectedCount) return null
        val out = ArrayList<PuzzleCell>(expectedCount)
        val tileTypes = TileType.entries
        for (item in rawCells) {
            val parts = item.split(',')
            if (parts.size != 6) return null
            val row = parts[0].toInt()
            val col = parts[1].toInt()
            val typeOrd = parts[2].toInt()
            val tileType = tileTypes.getOrNull(typeOrd) ?: return null
            val rotation = parts[3].toInt()
            val solvedRotation = parts[4].toInt()
            val flags = parts[5].toInt()
            out.add(
                PuzzleCell(
                    row = row,
                    col = col,
                    type = tileType,
                    rotation = rotation,
                    solvedRotation = solvedRotation,
                    isLocked = (flags and 1) != 0,
                    isPartOfSolution = (flags and 2) != 0,
                    hasCrystal = (flags and 4) != 0,
                    isPowered = (flags and 8) != 0,
                    isMandatoryCrystal = (flags and 16) != 0,
                    isFixedAnchor = (flags and 32) != 0
                )
            )
        }
        return out
    }

    private fun encodeText(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            when (ch) {
                '%' -> sb.append("%25")
                '|' -> sb.append("%7C")
                '\n' -> sb.append("%0A")
                '\r' -> sb.append("%0D")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun decodeText(encoded: String): String {
        val sb = StringBuilder(encoded.length)
        var i = 0
        while (i < encoded.length) {
            if (encoded[i] == '%' && i + 2 < encoded.length) {
                when (encoded.substring(i, i + 3)) {
                    "%25" -> { sb.append('%'); i += 3; continue }
                    "%7C" -> { sb.append('|'); i += 3; continue }
                    "%0A" -> { sb.append('\n'); i += 3; continue }
                    "%0D" -> { sb.append('\r'); i += 3; continue }
                }
            }
            sb.append(encoded[i])
            i++
        }
        return sb.toString()
    }
}

/**
 * Durable per-account storage for in-progress puzzle boards.
 * Preserves exact tile rotations, remaining moves, undo stack, and countdown timer across
 * back-navigation, app backgrounding, and process termination so levels cannot be reset for free.
 */
class PuzzleSessionStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    fun saveSession(
        userId: String,
        session: PuzzleSessionState,
        commit: Boolean = false
    ) {
        if (session.victorySummary != null) {
            clearSession(userId, session.level.levelNumber, commit = commit)
            return
        }
        val levelNum = session.level.levelNumber
        val encoded = PuzzleSessionCodec.serialize(session)
        synchronized(lock) {
            val levelKey = sessionKey(userId, levelNum)
            val indexKey = indexKey(userId)
            val existingOrder = readOrderedLevelsLocked(indexKey)
                .filter { it != levelNum }
                .toMutableList()
            existingOrder.add(0, levelNum)

            val editor = prefs.edit()
                .putString(levelKey, encoded)
                .putInt(summaryKey(userId, levelNum), session.remainingMoves)

            while (existingOrder.size > MAX_SAVED_LEVELS_PER_USER) {
                val dropped = existingOrder.removeAt(existingOrder.lastIndex)
                editor.remove(sessionKey(userId, dropped))
                editor.remove(summaryKey(userId, dropped))
            }
            editor.putString(indexKey, existingOrder.joinToString(","))
            if (commit) {
                editor.commit()
            } else {
                editor.apply()
            }
        }
    }

    fun loadSession(userId: String, levelNumber: Int): PuzzleSessionState? {
        synchronized(lock) {
            val raw = prefs.getString(sessionKey(userId, levelNumber), null) ?: return null
            val restored = PuzzleSessionCodec.deserialize(raw)
            if (restored == null) {
                prefs.edit()
                    .remove(sessionKey(userId, levelNumber))
                    .remove(summaryKey(userId, levelNumber))
                    .apply()
            }
            return restored
        }
    }

    fun clearSession(
        userId: String,
        levelNumber: Int,
        commit: Boolean = true
    ) {
        synchronized(lock) {
            val idxKey = indexKey(userId)
            val updated = readOrderedLevelsLocked(idxKey).filter { it != levelNumber }
            val editor = prefs.edit()
                .remove(sessionKey(userId, levelNumber))
                .remove(summaryKey(userId, levelNumber))
                .putString(idxKey, updated.joinToString(","))
            if (commit) {
                editor.commit()
            } else {
                editor.apply()
            }
        }
    }

    fun getSavedRemainingMovesMap(userId: String): Map<Int, Int> {
        synchronized(lock) {
            val levels = readOrderedLevelsLocked(indexKey(userId))
            if (levels.isEmpty()) return emptyMap()
            val out = LinkedHashMap<Int, Int>(levels.size)
            for (lvl in levels) {
                val sumKey = summaryKey(userId, lvl)
                if (prefs.contains(sumKey)) {
                    out[lvl] = prefs.getInt(sumKey, 0)
                }
            }
            return out
        }
    }

    private fun readOrderedLevelsLocked(indexKey: String): List<Int> {
        val raw = prefs.getString(indexKey, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(',').mapNotNull { it.trim().toIntOrNull() }
    }

    private fun sanitize(userId: String): String =
        userId.replace(Regex("[^a-zA-Z0-9_-]"), "_")

    private fun sessionKey(userId: String, levelNumber: Int): String =
        "sess_${sanitize(userId)}_$levelNumber"

    private fun summaryKey(userId: String, levelNumber: Int): String =
        "rem_${sanitize(userId)}_$levelNumber"

    private fun indexKey(userId: String): String =
        "idx_${sanitize(userId)}"

    private companion object {
        const val PREFS_NAME = "atelier_active_puzzle_v1"
        const val MAX_SAVED_LEVELS_PER_USER = 25
    }
}
