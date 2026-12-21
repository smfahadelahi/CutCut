package com.cutcut.timeline

import com.cutcut.model.*
import kotlin.test.*

class TimelineTest {
    private fun project(locked: Boolean = false) = CutCutProject(
        "project", "Test", FrameRate(30, 1), 1080, 1920,
        listOf(Track("video", TrackKind.VIDEO, listOf(
            Clip("a", "content://a", 10, 20, 5), Clip("b", "content://b", 35, 10)
        ), locked = locked))
    )

    @Test fun splitPreservesSourceAndTimeline() {
        val clips = Timeline.split(project(), "video", "a", 18, "right").tracks.single().clips
        assertEquals(Clip("a", "content://a", 10, 8, 5), clips[0])
        assertEquals(Clip("right", "content://a", 18, 12, 13), clips[1])
        assertFailsWith<IllegalArgumentException> { Timeline.split(project(), "video", "a", 10, "right") }
        assertFailsWith<IllegalArgumentException> { Timeline.split(project(), "video", "a", 30, "right") }
        assertFailsWith<IllegalArgumentException> { Timeline.split(project(), "video", "a", 18, "b") }
    }

    @Test fun trimAndRippleAreFrameAccurate() {
        val trimmed = Timeline.trim(project(), "video", "a", 12, 25).tracks.single().clips.first()
        assertEquals(Clip("a", "content://a", 12, 13, 7), trimmed)
        val remaining = Timeline.rippleDelete(project(), "video", "a").tracks.single().clips.single()
        assertEquals(15L, remaining.start)
        assertFailsWith<IllegalArgumentException> { Timeline.trim(project(), "video", "a", 9, 25) }
        assertFailsWith<IllegalArgumentException> { Timeline.trim(project(), "video", "a", 12, 12) }
    }

    @Test fun lockedAndInvalidOperationsDoNotChangeHistory() {
        val history = UndoManager(project(locked = true))
        assertFailsWith<IllegalArgumentException> { history.execute { Timeline.rippleDelete(it, "video", "a") } }
        assertFalse(history.canUndo)
        assertFalse(history.undo())
    }

    @Test fun undoRedoAndBranching() {
        val initial = project()
        val history = UndoManager(initial)
        history.execute { Timeline.rippleDelete(it, "video", "a") }
        val edited = history.current
        assertTrue(history.undo())
        assertEquals(initial, history.current)
        assertTrue(history.redo())
        assertEquals(edited, history.current)
        assertTrue(history.undo())
        history.execute { Timeline.trim(it, "video", "a", 11, 30) }
        assertFalse(history.canRedo)
        history.execute { it }
        assertTrue(history.undo())
        assertFalse(history.canUndo)
    }

    @Test fun modelRejectsOverlapAndOverflow() {
        assertFailsWith<IllegalArgumentException> { Track("t", TrackKind.VIDEO, listOf(
            Clip("a", "x", 0, 5), Clip("b", "y", 4, 2))) }
        assertFailsWith<ArithmeticException> { Clip("a", "x", Long.MAX_VALUE, 1) }
    }
}
