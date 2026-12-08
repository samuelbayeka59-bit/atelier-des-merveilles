package com.example

import com.example.data.local.PuzzleSessionCodec
import com.example.data.model.PuzzleEngine
import com.example.i18n.AppLanguage
import com.example.ui.components.SplashQuotes
import com.example.ui.viewmodel.PuzzleSessionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionAndSplashTest {

    @Test
    fun `active puzzle session round-trips losslessly with exact remaining moves and undo history`() {
        val level = PuzzleEngine.generateLevel(12)
        val firstTapIdx = level.initialCells.indexOfFirst { it.type.isRotatable && !it.isFixedAnchor }
        assertTrue(firstTapIdx >= 0)

        val afterTap1 = PuzzleEngine.rotateTile(level.gridSize, level.initialCells, firstTapIdx)!!
        val afterTap2 = PuzzleEngine.rotateTile(level.gridSize, afterTap1, firstTapIdx)!!

        val original = PuzzleSessionState(
            level = level,
            cells = afterTap2,
            movesUsed = 2,
            maxMovesAllowed = level.maxMoves,
            undoStack = listOf(level.initialCells, afterTap1),
            lastHintedIndex = firstTapIdx,
            comboStreak = 2,
            bestComboInRun = 3,
            victorySummary = null,
            isOutOfMoves = false,
            remainingTimeSeconds = 115,
            isOutOfTime = false,
            hasRecordedLossForAttempt = false
        )

        val encoded = PuzzleSessionCodec.serialize(original)
        val restored = PuzzleSessionCodec.deserialize(encoded)
        assertNotNull(restored)
        assertEquals(original, restored)
        assertEquals(original.remainingMoves, restored!!.remainingMoves)
        assertEquals(2, restored.undoStack.size)
        assertEquals(115, restored.remainingTimeSeconds)
    }

    @Test
    fun `defeated and fantastic timed sessions preserve defeated flags against free restart`() {
        val level = PuzzleEngine.generateLevel(40_005) // Fantastic mode level with timer
        val exhausted = PuzzleSessionState(
            level = level,
            cells = level.initialCells,
            movesUsed = level.maxMoves,
            maxMovesAllowed = level.maxMoves,
            undoStack = listOf(level.initialCells),
            lastHintedIndex = null,
            comboStreak = 0,
            bestComboInRun = 1,
            victorySummary = null,
            isOutOfMoves = true,
            remainingTimeSeconds = 42,
            isOutOfTime = false,
            hasRecordedLossForAttempt = true
        )

        val restored = PuzzleSessionCodec.deserialize(PuzzleSessionCodec.serialize(exhausted))
        assertNotNull(restored)
        assertTrue(restored!!.isDefeated)
        assertTrue(restored.isOutOfMoves)
        assertTrue(restored.hasRecordedLossForAttempt)
        assertEquals(0, restored.remainingMoves)
        assertEquals(42, restored.remainingTimeSeconds)
    }

    @Test
    fun `corrupt session payload returns null gracefully`() {
        assertNull(PuzzleSessionCodec.deserialize(null))
        assertNull(PuzzleSessionCodec.deserialize(""))
        assertNull(PuzzleSessionCodec.deserialize("INVALID_HEADER\nbad_data"))
    }

    @Test
    fun `splash screen provides at least 20 distinct wellness and brain-training phrases`() {
        val phrases = SplashQuotes.phrasesFr
        assertTrue("Expected >= 20 phrases, found ${phrases.size}", phrases.size >= 20)
        assertEquals("All 20 splash phrases must be distinct", phrases.size, phrases.distinct().size)
        assertTrue(phrases.all { it.isNotBlank() && it.length >= 25 })

        val seen = (0 until phrases.size).map { idx ->
            SplashQuotes.phraseAt(idx, AppLanguage.FR)
        }
        assertEquals(phrases.size, seen.distinct().size)
        assertEquals(phrases.first(), SplashQuotes.phraseAt(phrases.size, AppLanguage.FR))

        // Verify localized quote sets also resolve cleanly for all 20 indices
        listOf(AppLanguage.EN, AppLanguage.ES, AppLanguage.PT, AppLanguage.DE).forEach { lang ->
            val localized = (0 until phrases.size).map { SplashQuotes.phraseAt(it, lang) }
            assertEquals(phrases.size, localized.distinct().size)
        }
    }
}
