@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.timemachine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** M3 #42：阅读位置撤回「时光机」核心 —— 环形栈 / 多步撤回重做 / 近邻去重 / 容量上限。 */
class ReadingPositionHistoryTest {
    private fun pos(page: Int, chapter: Int = 0): ReadingPosition =
        ReadingPosition(chapterIndex = chapter, pageIndex = page)

    @Test
    fun initialStateHasNoUndoOrRedo() {
        val history = ReadingPositionHistory()
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
        assertEquals(0, history.undoDepth)
        assertEquals(0, history.redoDepth)
        assertNull(history.nextUndo)
        assertNull(history.nextRedo)
        assertNull(history.undo())
        assertNull(history.redo())
        assertNull(history.current)
    }

    @Test
    fun defaultCapacityIsTwenty() {
        assertEquals(20, ReadingPositionHistory.DEFAULT_CAPACITY)
        assertEquals(20, ReadingPositionHistory().capacity)
    }

    @Test
    fun singleJumpCanUndoBackAndRedoForward() {
        val history = ReadingPositionHistory()
        val from = pos(page = 3)
        val to = pos(page = 18)
        assertTrue(history.pushJump(from, to))
        assertTrue(history.canUndo)
        assertFalse(history.canRedo)
        assertEquals(1, history.undoDepth)
        assertEquals(from, history.nextUndo)
        assertEquals(to, history.current)

        val undone = history.undo()
        assertEquals(from, undone)
        assertFalse(history.canUndo)
        assertTrue(history.canRedo)
        assertEquals(to, history.nextRedo)
        assertEquals(from, history.current)

        val redone = history.redo()
        assertEquals(to, redone)
        assertTrue(history.canUndo)
        assertFalse(history.canRedo)
        assertEquals(to, history.current)
        assertEquals(from, history.undo())
        assertTrue(history.canRedo)
        assertEquals(from, history.current)
    }

    @Test
    fun multiStepUndoWalksBackInReverseOrderAndRedoRestoresForward() {
        val history = ReadingPositionHistory()
        val p0 = pos(0)
        val p1 = pos(5)
        val p2 = pos(12, chapter = 1)
        val p3 = pos(40, chapter = 2)
        val p4 = pos(80, chapter = 3)
        history.pushJump(p0, p1)
        history.pushJump(p1, p2)
        history.pushJump(p2, p3)
        history.pushJump(p3, p4)
        assertEquals(4, history.undoDepth)
        assertEquals(listOf(p0, p1, p2, p3), history.undoHistory())

        assertEquals(p3, history.undo())
        assertEquals(p2, history.undo())
        assertEquals(p1, history.undo())
        assertEquals(p0, history.undo())
        assertFalse(history.canUndo)
        assertEquals(4, history.redoDepth)
        assertEquals(listOf(p4, p3, p2, p1), history.redoHistory())

        assertEquals(p1, history.redo())
        assertEquals(p2, history.redo())
        assertEquals(p3, history.redo())
        assertEquals(p4, history.redo())
        assertFalse(history.canRedo)
        assertNull(history.redo())
        assertEquals(p4, history.current)
    }

    @Test
    fun ringStackKeepsOnlyNewestTwentySteps() {
        val history = ReadingPositionHistory()
        val total = 25
        for (index in 0 until total) {
            history.pushJump(pos(index), pos(index + 50))
        }
        assertEquals(20, history.undoDepth)
        assertEquals(20, history.undoHistory().size)
        // The five oldest origins (0..4) were overwritten by the ring stack.
        assertEquals(5, history.undoHistory().first().pageIndex)

        val undone = (0 until 20).map { history.undo()?.pageIndex }
        assertEquals((24 downTo 5).toList(), undone)
        assertFalse(history.canUndo)
        assertNull(history.undo())
        // After walking all 20 steps back, redo restores the newest 20 destinations.
        assertEquals(20, history.redoDepth)
        assertEquals(pos(6), history.nextRedo)
    }

    @Test
    fun ringStackReusesFreedSlotsAfterPop() {
        val history = ReadingPositionHistory(capacity = 3)
        history.pushJump(pos(0), pos(10))
        history.pushJump(pos(10), pos(20))
        history.pushJump(pos(20), pos(30))
        assertEquals(3, history.undoDepth)
        assertEquals(pos(20), history.undo())
        history.pushJump(pos(20), pos(40))
        assertEquals(3, history.undoDepth)
        assertEquals(listOf(pos(0), pos(10), pos(20)), history.undoHistory())
        assertEquals(pos(20), history.undo())
        assertEquals(pos(10), history.undo())
        assertEquals(pos(0), history.undo())
        assertFalse(history.canUndo)
    }

    @Test
    fun nearIdenticalPositionsAreNotRecorded() {
        val history = ReadingPositionHistory()
        // Same page explicitly.
        assertFalse(history.pushJump(pos(7), pos(7)))
        assertFalse(history.canUndo)
        // Adjacent page turn (within default pageTolerance = 1).
        assertFalse(history.pushJump(pos(7), pos(8)))
        assertFalse(history.pushJump(pos(7), pos(6)))
        assertFalse(history.canUndo)
        // Two pages away counts as a real jump.
        assertTrue(history.pushJump(pos(7), pos(9)))
        assertTrue(history.canUndo)
        assertEquals(1, history.undoDepth)
    }

    @Test
    fun nearCharacterOffsetsAreDeduplicatedWithinTolerance() {
        val history = ReadingPositionHistory()
        val origin = ReadingPosition(chapterIndex = 2, characterOffset = 1000)
        assertFalse(history.pushJump(origin, ReadingPosition(chapterIndex = 2, characterOffset = 1064)))
        assertFalse(history.pushJump(origin, ReadingPosition(chapterIndex = 2, characterOffset = 936)))
        assertFalse(history.canUndo)
        assertTrue(history.pushJump(origin, ReadingPosition(chapterIndex = 2, characterOffset = 1065)))
        assertTrue(history.canUndo)
    }

    @Test
    fun nearChapterFractionsAreDeduplicatedWithinTolerance() {
        val history = ReadingPositionHistory()
        val origin = ReadingPosition(chapterIndex = 0, chapterFraction = 0.5f)
        assertFalse(history.pushJump(origin, ReadingPosition(chapterIndex = 0, chapterFraction = 0.51f)))
        assertFalse(history.pushJump(origin, ReadingPosition(chapterIndex = 0, chapterFraction = 0.49f)))
        assertFalse(history.canUndo)
        assertTrue(history.pushJump(origin, ReadingPosition(chapterIndex = 0, chapterFraction = 0.52f)))
        assertTrue(history.canUndo)
    }

    @Test
    fun differentChaptersAreNeverNearEvenWithSamePage() {
        val history = ReadingPositionHistory()
        assertTrue(history.pushJump(pos(0, chapter = 0), pos(0, chapter = 1)))
        assertEquals(1, history.undoDepth)
    }

    @Test
    fun repeatedConsecutiveOriginIsStoredOnce() {
        val history = ReadingPositionHistory()
        val origin = pos(4)
        assertTrue(history.pushJump(origin, pos(20)))
        // A stale duplicate origin (same near location) should not create a second step.
        assertTrue(history.pushJump(pos(4), pos(30)))
        assertEquals(1, history.undoDepth)
        assertEquals(origin, history.undo())
        assertFalse(history.canUndo)
    }

    @Test
    fun newJumpAfterUndoClearsRedoBranch() {
        val history = ReadingPositionHistory()
        history.pushJump(pos(0), pos(10))
        history.pushJump(pos(10), pos(20))
        assertEquals(pos(10), history.undo())
        assertTrue(history.canRedo)
        history.pushJump(pos(10), pos(50))
        assertFalse(history.canRedo)
        assertEquals(0, history.redoDepth)
        assertEquals(2, history.undoDepth)
        assertEquals(pos(10), history.undo())
        assertEquals(pos(0), history.undo())
    }

    @Test
    fun clearResetsUndoRedoAndCurrent() {
        val history = ReadingPositionHistory()
        history.pushJump(pos(0), pos(10))
        history.pushJump(pos(10), pos(20))
        history.undo()
        history.clear()
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
        assertNull(history.current)
        assertNull(history.nextUndo)
        assertNull(history.nextRedo)
    }

    @Test
    fun nearJumpStillUpdatesCurrentPosition() {
        val history = ReadingPositionHistory()
        val to = pos(8)
        assertFalse(history.pushJump(pos(7), to))
        assertEquals(to, history.current)
    }

    @Test
    fun customProximityToleranceIsRespected() {
        val strict = ReadingPositionHistory(proximity = PositionProximity(pageTolerance = 0))
        assertTrue(strict.pushJump(pos(3), pos(4)))
        val loose = ReadingPositionHistory(proximity = PositionProximity(pageTolerance = 2))
        assertFalse(loose.pushJump(pos(3), pos(5)))
        assertTrue(loose.pushJump(pos(3), pos(6)))
    }

    @Test
    fun invalidCapacityIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { PositionRingStack<Int>(0) }
        assertThrows(IllegalArgumentException::class.java) { ReadingPositionHistory(capacity = -1) }
    }

    @Test
    fun proximityPrefersFractionThenCharacterThenPage() {
        val proximity = PositionProximity()
        // When both sides expose fractions, fraction decides even if page indices differ wildly.
        assertTrue(
            proximity.isNear(
                ReadingPosition(chapterIndex = 0, pageIndex = 2, chapterFraction = 0.30f),
                ReadingPosition(chapterIndex = 0, pageIndex = 90, chapterFraction = 0.305f)
            )
        )
        assertFalse(
            proximity.isNear(
                ReadingPosition(chapterIndex = 0, pageIndex = 2, chapterFraction = 0.30f),
                ReadingPosition(chapterIndex = 0, pageIndex = 2, chapterFraction = 0.50f)
            )
        )
        // Character offsets win over page indices when both exist.
        assertFalse(
            proximity.isNear(
                ReadingPosition(chapterIndex = 0, pageIndex = 1, characterOffset = 100),
                ReadingPosition(chapterIndex = 0, pageIndex = 1, characterOffset = 500)
            )
        )
        // Falling back to page index when the other precision is missing.
        assertTrue(proximity.isNear(pos(3), ReadingPosition(chapterIndex = 0, pageIndex = 4, characterOffset = 50)))
    }
}
