@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.markdowneditor

import app.shufang.reader.shufang.feature.markdowneditor.hyphen.HyphenEditSnapshot
import app.shufang.reader.shufang.feature.markdowneditor.hyphen.HyphenHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HyphenHistoryTest {

    private fun snap(text: String, cursor: Int = text.length) = HyphenEditSnapshot(text, cursor, cursor)

    @Test
    fun undoAndRedoRoundTrip() {
        val history = HyphenHistory(debounceMillis = 500, clock = { 0L })
        val s0 = snap("")
        val s1 = snap("a")
        history.recordBeforeChange(s0, force = true)
        assertEquals(s0, history.undo(s1))
        assertFalse(history.canUndo)
        assertTrue(history.canRedo)
        assertEquals(s1, history.redo(s0))
        assertTrue(history.canUndo)
        assertFalse(history.canRedo)
    }

    @Test
    fun emptyStacksReturnNull() {
        val history = HyphenHistory()
        assertNull(history.undo(snap("x")))
        assertNull(history.redo(snap("x")))
    }

    @Test
    fun debounceCollapsesTypingAndPauseStartsNewStep() {
        var now = 0L
        val history = HyphenHistory(debounceMillis = 500, clock = { now })
        val initial = snap("")
        val afterA = snap("a")
        val afterAB = snap("ab")
        val afterABC = snap("abc")

        history.recordBeforeChange(initial)
        assertEquals(1, history.undoSize)

        now = 100L
        history.recordBeforeChange(afterA)
        assertEquals(1, history.undoSize)

        now = 300L
        history.recordBeforeChange(afterAB)
        assertEquals(1, history.undoSize)

        now = 1000L // 700ms since the last keystroke
        history.recordBeforeChange(afterABC)
        assertEquals(2, history.undoSize)
    }

    @Test
    fun forcedRecordsAlwaysCreateAStep() {
        var now = 0L
        val history = HyphenHistory(debounceMillis = 500, clock = { now })
        history.recordBeforeChange(snap("0"), force = true)
        now = 10L
        history.recordBeforeChange(snap("1"), force = true)
        now = 20L
        history.recordBeforeChange(snap("2"), force = true)
        assertEquals(3, history.undoSize)
    }

    @Test
    fun duplicateSnapshotIsNotStacked() {
        val history = HyphenHistory()
        history.recordBeforeChange(snap("same"), force = true)
        history.recordBeforeChange(snap("same"), force = true)
        assertEquals(1, history.undoSize)
    }

    @Test
    fun maxHistorySizeDropsOldest() {
        val history = HyphenHistory(maxHistorySize = 3, debounceMillis = 0, clock = { 0L })
        for (i in 0..4) history.recordBeforeChange(snap("s$i"), force = true)
        assertEquals(3, history.undoSize)
        assertEquals(snap("s4"), history.undo(snap("s5")))
        assertEquals(snap("s3"), history.undo(snap("s4")))
        assertEquals(snap("s2"), history.undo(snap("s3")))
        assertNull(history.undo(snap("s2")))
    }

    @Test
    fun clearRedoEmptiesRedoStack() {
        val history = HyphenHistory(clock = { 0L })
        history.recordBeforeChange(snap("a"), force = true)
        history.undo(snap("ab"))
        assertTrue(history.canRedo)
        history.clearRedo()
        assertFalse(history.canRedo)
    }

    @Test
    fun snapshotNormalizesReversedAndOutOfBoundsSelection() {
        val reversed = HyphenEditSnapshot("abc", 5, -2).normalized()
        assertEquals(0, reversed.selectionStart)
        assertEquals(3, reversed.selectionEnd)
    }
}
