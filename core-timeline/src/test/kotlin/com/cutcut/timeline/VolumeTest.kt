package com.cutcut.timeline

import com.cutcut.model.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.*

class VolumeTest {
    private fun project() = CutCutProject("p", "Volume", FrameRate(1000, 1), 1080, 1920,
        listOf(Track("main", TrackKind.VIDEO, listOf(
            Clip("video", "content://video", 0, 2000),
            Clip("image", "content://image", 2000, 3000, mediaType = MediaType.IMAGE)
        ))))

    @Test fun clampAndRejectNonfiniteAndImageEdits() {
        assertEquals(0f, Timeline.setVolume(project(), "main", "video", -1f).tracks[0].clips[0].volume)
        assertEquals(2f, Timeline.setVolume(project(), "main", "video", 3f).tracks[0].clips[0].volume)
        assertFailsWith<IllegalArgumentException> { Timeline.setVolume(project(), "main", "video", Float.NaN) }
        assertFailsWith<IllegalArgumentException> { Timeline.setVolume(project(), "main", "image", 1.5f) }
        assertFailsWith<IllegalArgumentException> { Timeline.toggleMute(project(), "main", "image") }
    }

    @Test fun splitPreservesVolumeAndMute() {
        var p = Timeline.setVolume(project(), "main", "video", 1.5f)
        p = Timeline.toggleMute(p, "main", "video")
        val clips = Timeline.split(p, "main", "video", 1000, "right").tracks[0].clips
        assertEquals(listOf(1.5f, 1.5f), clips.take(2).map { it.volume })
        assertTrue(clips[0].isMuted && clips[1].isMuted)
    }

    @Test fun undoRedoAndSerialization() {
        val history = UndoManager(project())
        history.execute { Timeline.setVolume(it, "main", "video", 1.75f) }
        history.execute { Timeline.toggleMute(it, "main", "video") }
        val edited = history.current
        assertEquals(edited, Json.decodeFromString<CutCutProject>(Json.encodeToString(edited)))
        assertTrue(history.undo()); assertFalse(history.current.tracks[0].clips[0].isMuted)
        assertTrue(history.undo()); assertEquals(1f, history.current.tracks[0].clips[0].volume)
        assertTrue(history.redo()); assertTrue(history.redo()); assertEquals(edited, history.current)
    }

    @Test fun oldJsonDefaultsToUnityAndUnmuted() {
        val old = """{"id":"p","name":"Old","frameRate":{"numerator":1000,"denominator":1},"width":1080,"height":1920,"tracks":[{"id":"main","kind":"VIDEO","clips":[{"id":"v","sourceUri":"content://v","start":0,"duration":1000}]}]}"""
        val clip = Json.decodeFromString<CutCutProject>(old).tracks.single().clips.single()
        assertEquals(1f, clip.volume)
        assertFalse(clip.isMuted)
    }
}
