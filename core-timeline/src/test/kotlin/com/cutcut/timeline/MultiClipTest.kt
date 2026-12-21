package com.cutcut.timeline

import com.cutcut.model.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.*

class MultiClipTest {
    private fun project() = CutCutProject("p", "Edit", FrameRate(1000, 1), 1080, 1920,
        listOf(Track("main", TrackKind.VIDEO, listOf(Clip("a", "content://a", 0, 1000, 200), Clip("b", "content://b", 1000, 500)))))

    @Test fun splitSecondClipThenRippleDelete() {
        val split = Timeline.split(project(), "main", "b", 1200, "c")
        assertEquals(listOf(0L, 1000L, 1200L), split.tracks[0].clips.map { it.start })
        assertEquals(200L, split.tracks[0].clips[2].sourceIn)
        val result = Timeline.rippleDelete(split, "main", "b")
        assertEquals(listOf("a", "c"), result.tracks[0].clips.map { it.id })
        assertEquals(1000L, result.tracks[0].clips[1].start)
    }

    @Test fun rippleTrimShiftsFollowingClipAndSource() {
        val result = Timeline.rippleTrim(project(), "main", "a", 100, 700)
        val clips = result.tracks[0].clips
        assertEquals(600L, clips[0].duration)
        assertEquals(300L, clips[0].sourceIn)
        assertEquals(600L, clips[1].start)
        assertFailsWith<IllegalArgumentException> { Timeline.rippleTrim(project(), "main", "a", 1, 1001) }
    }

    @Test fun reorderAndAppendMaintainContiguousRanges() {
        val appended = Timeline.append(project(), "main", Clip("c", "content://c", 99, 200))
        val moved = Timeline.move(appended, "main", "c", -1)
        assertEquals(listOf("a", "c", "b"), moved.tracks[0].clips.map { it.id })
        assertEquals(listOf(0L, 1000L, 1200L), moved.tracks[0].clips.map { it.start })
        assertFailsWith<IllegalArgumentException> { Timeline.move(moved, "main", "a", -1) }
    }

    @Test fun historyAndJsonRoundTrip() {
        val initial = project()
        val history = UndoManager(initial)
        history.execute { Timeline.move(it, "main", "b", -1) }
        val encoded = Json.encodeToString(history.current)
        assertEquals(history.current, Json.decodeFromString<CutCutProject>(encoded))
        assertTrue(history.undo())
        assertEquals(initial, history.current)
        assertTrue(history.redo())
        assertEquals("b", history.current.tracks[0].clips[0].id)
    }
}
